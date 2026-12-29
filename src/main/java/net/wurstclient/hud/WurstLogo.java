/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.hud;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.wurstclient.WurstClient;
import net.wurstclient.hacks.ShadowOptimizerHack;
import net.wurstclient.other_features.WurstLogoOtf;
import net.wurstclient.util.ShadowFonts;

public final class WurstLogo
{
	private static final WurstClient WURST = WurstClient.INSTANCE;
	private static final Identifier SHADOW_LOGO_TEXTURE =
		Identifier.fromNamespaceAndPath("wurst", "shadow_logo.png");

	private static final int PARTICLE_COUNT = 96;
	private static final SmokeParticle[] PARTICLES = new SmokeParticle[PARTICLE_COUNT];
	private static long lastFrameNanos = 0L;
	private static float animTime = 0F;
	private static float smoothFps = 60.0F;
	private static int rngState = 0x5A17D09;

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
		float rawDt = lastFrameNanos == 0L ? 0.016F
			: (now - lastFrameNanos) / 1_000_000_000.0F;
		lastFrameNanos = now;
		if(rawDt > 0.0005F)
			smoothFps = smoothFps * 0.90F + (1.0F / rawDt) * 0.10F;
		float dt = Math.min(rawDt, 0.05F);
		animTime += dt;

		int baseX = 10;
		int baseY = 10;
		int iconSize = 34;
		boolean showIcon = WURST.getHax() != null
			&& WURST.getHax().clickGuiHack.isShowLogoIcon();
		int textX = showIcon ? baseX + iconSize + 6 : baseX;

		int activeCount =
			ShadowOptimizerHack.getEffectiveSmokeCount(PARTICLE_COUNT, smoothFps);
		boolean fastMode = ShadowOptimizerHack.isFastSmoke(smoothFps);

		if(activeCount > 0)
			renderSmoke(extractor, dt, baseX, baseY, activeCount, fastMode);

		extractor.guiRenderState.up();

		if(showIcon)
			extractor.blit(RenderPipelines.GUI_TEXTURED, SHADOW_LOGO_TEXTURE,
				baseX, baseY - 2, 0.0F, 0.0F, iconSize, iconSize, iconSize,
				iconSize);

		Font font = WurstClient.MC.font;
		if(ShadowFonts.isVectorLogo())
		{
			renderGothicTitle(extractor, textX, baseY, fastMode);
			Component sub = ShadowFonts.ui("C L I E N T  v" + WurstClient.VERSION);
			extractor.text(font, sub, textX + 2, baseY + 25, 0xFFB8B8C4, true);
		}else
		{
			renderTtfTitle(extractor, font, textX, baseY, fastMode);
			Component sub = ShadowFonts.ui("CLIENT  v" + WurstClient.VERSION);
			extractor.text(font, sub, textX + 2, baseY + 24, 0xFFB8B8C4, true);
		}
	}

	private void renderTtfTitle(GuiGraphicsExtractor extractor, Font font,
		int baseX, int baseY, boolean fastMode)
	{
		Component title = ShadowFonts.logo("SHADOW");
		float pulse = 0.5F + 0.5F * (float)Math.sin(animTime * 2.2F);
		int shade = 232 + Math.round(pulse * 22);
		int fgColor =
			0xFF000000 | (shade << 16) | (shade << 8) | Math.min(255, shade + 6);

		extractor.pose().pushMatrix();
		extractor.pose().translate(baseX, baseY);
		extractor.pose().scale(2.3F, 2.3F);

		if(!fastMode)
		{
			extractor.text(font, title, -1, 1, 0xAA040406, false);
			extractor.text(font, title, 1, 1, 0xCC040406, false);
		}
		extractor.text(font, title, 0, 0, fgColor, true);

		extractor.pose().popMatrix();
	}

	private void renderSmoke(GuiGraphicsExtractor extractor, float dt,
		int baseX, int baseY, int activeCount, boolean fastMode)
	{
		for(int i = 0; i < activeCount; i++)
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

			if(fastMode)
			{
				int a = clampAlpha(alphaFactor * p.peakAlpha * 0.45F);
				if(a > 2)
					extractor.fill(cx - r, cy - r, cx + r, cy + r,
						(a << 24) | 0x0A0A0E);
				continue;
			}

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
		int baseY, boolean fastMode)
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
				int shade = 246 - (r * 13);
				int fgColor = 0xFF000000 | (shade << 16) | (shade << 8)
					| Math.min(255, shade + 6);

				for(int c = 0; c < cols; c++)
				{
					if(row.charAt(c) != '#')
						continue;

					int px = cursorX + c * scale;
					int py = baseY + r * scale;

					if(!fastMode)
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
		p.x = nextFloat() * 180.0F - 6.0F;
		p.y = 8.0F + nextFloat() * 22.0F;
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
