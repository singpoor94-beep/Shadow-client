package net.wurstclient.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.LoadingOverlay;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.wurstclient.util.ShadowFonts;

@Mixin(LoadingOverlay.class)
public abstract class ShadowLoadingOverlayMixin
{
	@Unique
	private static final Identifier CREST_TEX = Identifier
		.fromNamespaceAndPath("wurst", "textures/shadow/ui/splash_crest.png");
	@Unique
	private static final Identifier[] SMOKE_TEX = {
		Identifier.fromNamespaceAndPath("wurst",
			"textures/shadow/ui/smoke_0.png"),
		Identifier.fromNamespaceAndPath("wurst",
			"textures/shadow/ui/smoke_1.png"),
		Identifier.fromNamespaceAndPath("wurst",
			"textures/shadow/ui/smoke_2.png"),
		Identifier.fromNamespaceAndPath("wurst",
			"textures/shadow/ui/smoke_3.png")};

	@Shadow
	private float currentProgress;

	@Shadow
	private long fadeOutStart;

	@Unique
	private long shadowFadeStartNs = -1L;

	@Inject(
		method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF)V",
		at = @At("TAIL"))
	private void onExtractRenderStateTail(GuiGraphicsExtractor g, int mouseX,
		int mouseY, float partialTick, CallbackInfo ci)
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

		int w = g.guiWidth();
		int h = g.guiHeight();
		int bgAlpha = (int)(alpha * 255.0F) & 0xFF;

		// Deep obsidian black background (replaces Mojang red)
		g.fill(0, 0, w, h, (bgAlpha << 24) | 0x050608);

		// Real smooth anti-aliased rising volumetric smoke clouds
		if(alpha > 0.35F)
		{
			float t = (System.nanoTime() % 120_000_000_000L) / 1_000_000_000.0F;
			for(int i = 0; i < 8; i++)
			{
				float phase = ((t * (0.055F + (i % 3) * 0.018F)) + i * 0.13F)
					% 1.0F;
				int sz = 160 + (i % 3) * 56;
				int cx = (int)(((i * 0.6180339F) % 1.0F) * w
					+ Math.sin(t * 0.45 + i * 1.4) * 28.0);
				int cy = (int)((1.12F - phase * 1.24F) * h);
				try
				{
					g.blit(RenderPipelines.GUI_TEXTURED, SMOKE_TEX[i & 3],
						cx - sz / 2, cy - sz / 2, 0.0F, 0.0F, sz, sz, sz, sz);
				}catch(Throwable ignored)
				{
				}
			}
		}

		// Smooth anti-aliased crest & modern TTF title
		int cx = w / 2;
		int cy = h / 2 - 18;
		try
		{
			g.blit(RenderPipelines.GUI_TEXTURED, CREST_TEX, cx - 28, cy - 52,
				0.0F, 0.0F, 56, 56, 56, 56);
		}catch(Throwable ignored)
		{
		}

		Minecraft mc = Minecraft.getInstance();
		if(mc != null && mc.font != null)
		{
			String title = "S H A D O W";
			int tw = ShadowFonts.cleanWidth(mc.font, title);
			g.text(mc.font, ShadowFonts.clean(title), cx - tw / 2, cy + 12,
				(bgAlpha << 24) | 0xF5F7FA);

			String sub = "CLIENT  2.0";
			int sw = ShadowFonts.cleanWidth(mc.font, sub);
			g.text(mc.font, ShadowFonts.clean(sub), cx - sw / 2, cy + 25,
				((int)(alpha * 170.0F) << 24) | 0x9AA2B4);
		}

		// Sleek slim silver/white progress bar
		int barW = Math.min(240, Math.max(140, w / 3));
		int barH = 4;
		int bx = cx - barW / 2;
		int by = cy + 46;
		float clamped = Math.max(0.0F, Math.min(1.0F, currentProgress));

		g.fill(bx, by, bx + barW, by + barH,
			((int)(alpha * 190.0F) << 24) | 0x1A1D26);
		int fillW = Math.round(barW * clamped);
		if(fillW > 0)
			g.fill(bx, by, bx + fillW, by + barH, (bgAlpha << 24) | 0xFFFFFF);
	}
}
