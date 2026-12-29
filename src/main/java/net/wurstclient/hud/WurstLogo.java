package net.wurstclient.hud;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.wurstclient.WurstClient;
import net.wurstclient.other_features.WurstLogoOtf;

public final class WurstLogo
{
	private static final WurstClient WURST = WurstClient.INSTANCE;

	private static final int PARTICLE_COUNT = 96;
	private static final SmokeParticle[] PARTICLES = new SmokeParticle[PARTICLE_COUNT];
	private static long lastFrameNanos = 0L;
	private static float animTime = 0F;
	private static int rngState = 0x5A17D09;

	// Sharp gothic / evil vector-pixel glyphs for "SHADOW"
	private static final String[][] GLYPHS = {
		{ // S
			"  ##### #",
			" ##   ###",
			"##     ##",
			"##       ",
			" ####    ",
			"   ##### ",
			"      ###",
			"       ##",
			"##     ##",
			"###   ## ",
			"# #####  "
		},
		{ // H
			"###   ###",
			" ##   ## ",
			" ##   ## ",
			" ## # ## ",
			" ####### ",
			" ## # ## ",
			" ##   ## ",
			" ##   ## ",
			" ##   ## ",
			" ##   ## ",
			"###   ###"
		},
		{ // A
			"    #    ",
			"   ###   ",
			"  ## ##  ",
			"  ## ##  ",
			" ##   ## ",
			" ####### ",
			" ## # ## ",
			" ##   ## ",
			"##     ##",
			"##     ##",
			"###   ###"
		},
		{ // D
			"######   ",
			" ## ###  ",
			" ##   ## ",
			" ##    ##",
			" ##    ##",
			" ##    ##",
			" ##    ##",
			" ##    ##",
			" ##   ## ",
			" ## ###  ",
			"######   "
		},
		{ // O
			"  #####  ",
			" ##   ## ",
			"##     ##",
			"##     ##",
			"##     ##",
			"##     ##",
			"##     ##",
			"##     ##",
			"##     ##",
			" ##   ## ",
			"  #####  "
		},
		{ // W
			"###     ###",
			" ##     ## ",
			" ##  #  ## ",
			" ##  #  ## ",
			" ## ### ## ",
			" ## ### ## ",
			" ### # ### ",
			" ###   ### ",
			"  ##   ##  ",
			"  ##   ##  ",
			"  #     #  "
		}
	};

	static
	{
		for(int i = 0; i < PARTICLE_COUNT; i++)
		{
			PARTICLES[i] = new SmokeParticle();
			respawn(PARTICLES[i], true);
		}
	}

	public void render(GuiGraphicsExtractor extractor)
	{
		WurstLogoOtf otf = WURST.getOtfs().wurstLogoOtf;
		if(!otf.isVisible())
			return;

		long now = System.nanoTime();
		float dt = lastFrameNanos == 0L ? 0.016F
			: (now - lastFrameNanos) / 1_000_000_000.0F;
		lastFrameNanos = now;
		if(dt > 0.05F)
			dt = 0.05F;
		animTime += dt;

		int baseX = 10;
		int baseY = 10;

		// 1. Smooth rising volumetric black-smoke plumes
		renderSmoke(extractor, dt, baseX, baseY);

		extractor.guiRenderState.up();

		// 2. Evil gothic "SHADOW" title with monochrome vertical gradient
		renderGothicTitle(extractor, baseX, baseY);

		// 3. Borderless subtitle
		Font font = WurstClient.MC.font;
		String sub = "C L I E N T  v" + WurstClient.VERSION;
		extractor.text(font, sub, baseX + 2, baseY + 25, 0xFFB8B8C4, true);
	}

	private void renderSmoke(GuiGraphicsExtractor extractor, float dt,
		int baseX, int baseY)
	{
		for(int i = 0; i < PARTICLE_COUNT; i++)
		{
			SmokeParticle p = PARTICLES[i];
			p.age += dt;
			if(p.age >= p.maxAge)
				respawn(p, false);

			float progress = p.age / p.maxAge;
			float curl = (float)Math.sin(animTime * p.freq + p.phase)
				* p.turbulence;
			p.x += (p.vx + curl) * dt;
			p.y -= p.vy * dt;

			// Smooth fade-in then cubic fade-out
			float alphaFactor;
			if(progress < 0.18F)
				alphaFactor = progress / 0.18F;
			else
			{
				float t = (progress - 0.18F) / 0.82F;
				alphaFactor = (1.0F - t) * (1.0F - t);
			}

			float radius = p.startSize + (p.endSize - p.startSize) * progress;
			int cx = baseX + Math.round(p.x);
			int cy = baseY + Math.round(p.y);
			int r = Math.max(2, Math.round(radius));

			// Layered soft-alpha quads for smooth misty edges
			int aOuter = clampAlpha(alphaFactor * p.peakAlpha * 0.22F);
			int aMid = clampAlpha(alphaFactor * p.peakAlpha * 0.44F);
			int aInner = clampAlpha(alphaFactor * p.peakAlpha * 0.72F);

			if(aOuter > 2)
				extractor.fill(cx - r, cy - r, cx + r, cy + r,
					(aOuter << 24) | 0x16161C);

			int rMid = Math.max(1, (r * 7) / 10);
			if(aMid > 2)
				extractor.fill(cx - rMid, cy - rMid, cx + rMid, cy + rMid,
					(aMid << 24) | 0x0B0B0F);

			int rIn = Math.max(1, (r * 4) / 10);
			if(aInner > 2)
				extractor.fill(cx - rIn, cy - rIn, cx + rIn, cy + rIn,
					(aInner << 24) | 0x030305);
		}
	}

	private void renderGothicTitle(GuiGraphicsExtractor extractor, int baseX,
		int baseY)
	{
		int scale = 2;
		int cursorX = baseX;
		float pulse = 0.5F + 0.5F * (float)Math.sin(animTime * 2.2F);
		int auraAlpha = 70 + Math.round(pulse * 45);
		int auraColor = (auraAlpha << 24) | 0x050507;

		for(String[] glyph : GLYPHS)
		{
			int rows = glyph.length;
			int cols = glyph[0].length();

			for(int r = 0; r < rows; r++)
			{
				String row = glyph[r];
				// Bright silver-white crown fading to dark obsidian steel
				int shade = 246 - (r * 13);
				int fgColor = 0xFF000000 | (shade << 16) | (shade << 8)
					| Math.min(255, shade + 6);

				for(int c = 0; c < cols; c++)
				{
					if(row.charAt(c) != '#')
						continue;

					int px = cursorX + c * scale;
					int py = baseY + r * scale;

					// Soft dark shadow halo + razor glyph body
					extractor.fill(px - 1, py + 1, px + scale + 2,
						py + scale + 2, auraColor);
					extractor.fill(px, py, px + scale, py + scale, fgColor);
				}
			}

			cursorX += (cols + 2) * scale;
		}
	}

	private static void respawn(SmokeParticle p, boolean randomProgress)
	{
		p.x = nextFloat() * 144.0F - 4.0F;
		p.y = 8.0F + nextFloat() * 20.0F;
		p.vx = (nextFloat() - 0.5F) * 6.0F;
		p.vy = 10.0F + nextFloat() * 16.0F;
		p.startSize = 3.5F + nextFloat() * 3.5F;
		p.endSize = 10.0F + nextFloat() * 8.0F;
		p.maxAge = 1.4F + nextFloat() * 1.6F;
		p.age = randomProgress ? nextFloat() * p.maxAge : 0.0F;
		p.phase = nextFloat() * 6.283185F;
		p.freq = 1.2F + nextFloat() * 1.8F;
		p.turbulence = 4.0F + nextFloat() * 8.0F;
		p.peakAlpha = 140.0F + nextFloat() * 80.0F;
	}

	private static float nextFloat()
	{
		int x = rngState;
		x ^= (x << 13);
		x ^= (x >>> 17);
		x ^= (x << 5);
		rngState = x;
		return (x & 0x7FFFFFFF) / (float)0x7FFFFFFF;
	}

	private static int clampAlpha(float v)
	{
		int a = Math.round(v);
		if(a < 0)
			return 0;
		return Math.min(a, 255);
	}

	private static final class SmokeParticle
	{
		float x, y, vx, vy;
		float startSize, endSize;
		float age, maxAge;
		float phase, freq, turbulence;
		float peakAlpha;
	}
}
