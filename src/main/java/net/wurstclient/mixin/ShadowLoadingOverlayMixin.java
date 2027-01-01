package net.wurstclient.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.LoadingOverlay;

@Mixin(LoadingOverlay.class)
public abstract class ShadowLoadingOverlayMixin
{
	@Shadow
	private float currentProgress;

	@Shadow
	private long fadeOutStart;

	@Unique
	private long shadowFadeStartNs = -1L;

	@Unique
	private static final String[][] SHADOW_GLYPHS = {
		// S
		{" ### ", "#   #", "#    ", " ### ", "    #", "#   #", " ### "},
		// H
		{"#   #", "#   #", "#   #", "#####", "#   #", "#   #", "#   #"},
		// A
		{" ### ", "#   #", "#   #", "#####", "#   #", "#   #", "#   #"},
		// D
		{"#### ", "#   #", "#   #", "#   #", "#   #", "#   #", "#### "},
		// O
		{" ### ", "#   #", "#   #", "#   #", "#   #", "#   #", " ### "},
		// W
		{"#   #", "#   #", "#   #", "# # #", "# # #", "## ##", "#   #"}
	};

	@Inject(
		method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF)V",
		at = @At("TAIL"))
	private void onExtractRenderStateTail(GuiGraphicsExtractor graphics,
		int mouseX, int mouseY, float partialTick, CallbackInfo ci)
	{
		float alpha = 1.0F;
		if(fadeOutStart > -1L)
		{
			if(shadowFadeStartNs == -1L)
				shadowFadeStartNs = System.nanoTime();
			float elapsedSec =
				(System.nanoTime() - shadowFadeStartNs) / 1_000_000_000.0F;
			alpha = Math.max(0.0F, Math.min(1.0F, 1.0F - elapsedSec));
		}else
		{
			shadowFadeStartNs = -1L;
		}

		if(alpha <= 0.01F)
			return;

		int w = graphics.guiWidth();
		int h = graphics.guiHeight();
		int bgAlpha = (int)(alpha * 255.0F) & 0xFF;

		// Solid obsidian black splash background (replaces Mojang red)
		graphics.fill(0, 0, w, h, (bgAlpha << 24) | 0x060608);

		// Subtle rising ambient monochrome mist bands
		float t = (System.nanoTime() % 60_000_000_000L) / 1_000_000_000.0F;
		for(int i = 0; i < 14; i++)
		{
			float phase = ((t * (0.08F + (i % 4) * 0.025F)) + i * 0.19F) % 1.0F;
			int sx = (int)(((i * 0.6180339F) % 1.0F) * w
				+ Math.sin(t * 0.7 + i) * 18.0);
			int sy = (int)(h * (1.05F - phase * 0.75F));
			int r = 18 + (i % 4) * 10;
			float fade = (float)Math.sin(phase * Math.PI);
			int sa = (int)(fade * alpha * 22.0F) & 0xFF;
			if(sa > 1)
				graphics.fill(sx - r, sy - r / 2, sx + r, sy + r / 2,
					(sa << 24) | 0x9EA4B0);
		}

		// Centered geometric Shadow crest above wordmark
		int cx = w / 2;
		int cy = h / 2 - 14;
		int crestY = cy - 36;
		int crestColor = (bgAlpha << 24) | 0xE6E8EE;
		int crestInner = (bgAlpha << 24) | 0x101116;
		for(int dy = -10; dy <= 10; dy++)
		{
			int half = 10 - Math.abs(dy);
			graphics.fill(cx - half, crestY + dy, cx + half + 1,
				crestY + dy + 1, crestColor);
		}
		for(int dy = -6; dy <= 6; dy++)
		{
			int half = 6 - Math.abs(dy);
			graphics.fill(cx - half, crestY + dy, cx + half + 1,
				crestY + dy + 1, crestInner);
		}
		graphics.fill(cx - 2, crestY - 2, cx + 3, crestY + 3, crestColor);

		// Crisp vector-pixel "SHADOW" wordmark (immune to early resource reload)
		int px = Math.max(3, Math.min(6, w / 120));
		int glyphW = 5 * px;
		int gap = px * 2;
		int totalW = SHADOW_GLYPHS.length * glyphW
			+ (SHADOW_GLYPHS.length - 1) * gap;
		int startX = cx - totalW / 2;
		int startY = cy - (7 * px) / 2;

		int shadowCol = ((int)(alpha * 110.0F) << 24) | 0x262933;
		int textCol = (bgAlpha << 24) | 0xF5F7FA;

		for(int g = 0; g < SHADOW_GLYPHS.length; g++)
		{
			int gx = startX + g * (glyphW + gap);
			String[] rows = SHADOW_GLYPHS[g];
			for(int r = 0; r < rows.length; r++)
			{
				String row = rows[r];
				for(int c = 0; c < row.length(); c++)
				{
					if(row.charAt(c) == '#')
					{
						int x0 = gx + c * px;
						int y0 = startY + r * px;
						graphics.fill(x0 + 1, y0 + 2, x0 + px + 1, y0 + px + 2,
							shadowCol);
						graphics.fill(x0, y0, x0 + px, y0 + px, textCol);
					}
				}
			}
		}

		// Minimalist slim silver/white progress bar
		int barW = Math.min(260, Math.max(140, w / 3));
		int barH = 6;
		int bx = cx - barW / 2;
		int by = startY + 7 * px + 24;
		float clamped = Math.max(0.0F, Math.min(1.0F, currentProgress));

		int borderCol = ((int)(alpha * 150.0F) << 24) | 0x6C717D;
		int trackCol = ((int)(alpha * 220.0F) << 24) | 0x121319;
		int fillCol = (bgAlpha << 24) | 0xFFFFFF;

		graphics.fill(bx - 1, by - 1, bx + barW + 1, by + barH + 1, borderCol);
		graphics.fill(bx, by, bx + barW, by + barH, trackCol);
		int fillW = Math.round((barW - 2) * clamped);
		if(fillW > 0)
			graphics.fill(bx + 1, by + 1, bx + 1 + fillW, by + barH - 1,
				fillCol);
	}
}
