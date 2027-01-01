/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;

import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.wurstclient.WurstClient;
import net.wurstclient.altmanager.screens.AltManagerScreen;
import net.wurstclient.hacks.ShadowOptimizerHack;
import net.wurstclient.shadow.ShadowCosmeticsManager;
import net.wurstclient.shadow.ShadowCosmeticsScreen;

@Mixin(TitleScreen.class)
public abstract class TitleScreenMixin extends Screen
{
	@Unique
	private static final Identifier SHADOW_LOGO =
		Identifier.fromNamespaceAndPath("wurst", "shadow_logo.png");

	@Unique
	private static final String[] MENU_ITEMS = {"SINGLEPLAYER", "MULTIPLAYER",
		"COSMETICS", "ALT MANAGER", "OPTIONS", "QUIT GAME"};

	@Unique
	private static final int MAX_SMOKE = 64;

	@Unique
	private final float[] smokeX = new float[MAX_SMOKE];
	@Unique
	private final float[] smokeY = new float[MAX_SMOKE];
	@Unique
	private final float[] smokeSpeed = new float[MAX_SMOKE];
	@Unique
	private final float[] smokeRadius = new float[MAX_SMOKE];
	@Unique
	private final float[] smokePhase = new float[MAX_SMOKE];
	@Unique
	private boolean smokeInit;
	@Unique
	private Button vanillaOptionsButton;
	@Unique
	private long lastFrameNs;
	@Unique
	private float smoothFps = 60.0F;
	@Unique
	private final float[] hoverLerp = new float[MENU_ITEMS.length];

	private TitleScreenMixin(Component title)
	{
		super(title);
	}

	@Inject(method = "init()V", at = @At("TAIL"))
	private void onInitTail(CallbackInfo ci)
	{
		if(!WurstClient.INSTANCE.isEnabled())
			return;

		vanillaOptionsButton = null;
		for(AbstractWidget widget : Screens.getWidgets(this))
		{
			if(widget instanceof Button btn
				&& btn.getMessage().getString().equals(I18n.get("menu.options")))
			{
				vanillaOptionsButton = btn;
				break;
			}
		}

		clearWidgets();
		initSmokeIfNeeded();
	}

	@Inject(
		method = "extractBackground(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF)V",
		at = @At("HEAD"),
		cancellable = true)
	private void onExtractBackground(GuiGraphicsExtractor graphics, int mouseX,
		int mouseY, float partialTick, CallbackInfo ci)
	{
		if(!WurstClient.INSTANCE.isEnabled())
			return;

		graphics.fill(0, 0, this.width, this.height, 0xFF060608);
		ci.cancel();
	}

	@Inject(
		method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF)V",
		at = @At("HEAD"),
		cancellable = true)
	private void onExtractRenderState(GuiGraphicsExtractor graphics, int mouseX,
		int mouseY, float partialTick, CallbackInfo ci)
	{
		if(!WurstClient.INSTANCE.isEnabled())
			return;

		initSmokeIfNeeded();

		long now = System.nanoTime();
		float dt = lastFrameNs == 0L ? 0.016F
			: Math.min(0.05F, (now - lastFrameNs) / 1_000_000_000.0F);
		lastFrameNs = now;
		if(dt > 0.0005F)
			smoothFps = smoothFps * 0.9F + (1.0F / dt) * 0.1F;

		int w = this.width;
		int h = this.height;

		// 1. Deep obsidian dark gradient backdrop
		int bands = 16;
		for(int i = 0; i < bands; i++)
		{
			int y0 = (h * i) / bands;
			int y1 = (h * (i + 1)) / bands;
			int shade = 6 + (int)(11.0F * i / (float)bands);
			int col = 0xFF000000 | (shade << 16) | (shade << 8)
				| Math.min(255, shade + 4);
			graphics.fill(0, y0, w, y1, col);
		}

		// Subtle left-side dark Feather panel vignette
		int leftPanelW = Math.min(210, Math.max(150, w / 3));
		graphics.fill(0, 0, leftPanelW, h, 0x66040406);
		graphics.fill(leftPanelW, 0, leftPanelW + 1, h, 0x22FFFFFF);

		// 2. Animated rising volumetric dark smoke wisps
		if(ShadowOptimizerHack.isMenuSmokeEnabled())
		{
			int activeSmoke =
				ShadowOptimizerHack.getEffectiveSmokeCount(MAX_SMOKE, smoothFps);
			boolean fast = ShadowOptimizerHack.isFastSmoke(smoothFps);
			float parallaxX = (mouseX / Math.max(1.0F, (float)w) - 0.5F) * 24.0F;
			float parallaxY = (mouseY / Math.max(1.0F, (float)h) - 0.5F) * 12.0F;
			float timeSec = (now % 120_000_000_000L) / 1_000_000_000.0F;

			for(int i = 0; i < activeSmoke; i++)
			{
				smokeY[i] -= smokeSpeed[i] * dt;
				if(smokeY[i] < -0.18F)
				{
					smokeY[i] = 1.15F;
					smokeX[i] = ((i * 0.6180339F + timeSec * 0.03F) % 1.0F);
				}

				float life = Math.max(0.0F, Math.min(1.0F, 1.0F - smokeY[i]));
				float fade = (float)Math.sin(life * Math.PI);
				float sway =
					(float)Math.sin(timeSec * 0.7F + smokePhase[i]) * 26.0F;
				int cx = (int)(smokeX[i] * w + sway + parallaxX * (0.4F + (i % 3) * 0.25F));
				int cy = (int)(smokeY[i] * h + parallaxY * 0.4F);
				int r = (int)(smokeRadius[i] * (0.85F + life * 0.65F));

				int outerA = (int)(fade * 16.0F) & 0xFF;
				if(outerA > 1)
					graphics.fill(cx - r, cy - (int)(r * 0.7F), cx + r,
						cy + (int)(r * 0.7F), (outerA << 24) | 0x9BA2B2);

				if(!fast)
				{
					int r2 = (int)(r * 0.58F);
					int midA = (int)(fade * 22.0F) & 0xFF;
					if(midA > 1)
						graphics.fill(cx - r2, cy - (int)(r2 * 0.75F),
							cx + r2, cy + (int)(r2 * 0.75F),
							(midA << 24) | 0xC6CCD8);
				}
			}
		}

		// 3. Top-left Shadow Brand Crest + Title
		int leftX = Math.max(26, w / 16);
		int logoY = Math.max(28, h / 8);
		try
		{
			graphics.blit(RenderPipelines.GUI_TEXTURED, SHADOW_LOGO, leftX,
				logoY, 0.0F, 0.0F, 34, 34, 34, 34);
		}catch(Throwable ignored)
		{
			graphics.fill(leftX, logoY, leftX + 34, logoY + 34, 0xFF1A1C24);
		}
		graphics.text(this.font, "SHADOW", leftX + 42, logoY + 8, 0xFFFFFFFF);
		graphics.text(this.font, "CLIENT", leftX + 42, logoY + 20, 0xFF8C92A0);
		graphics.fill(leftX, logoY + 42, leftX + 112, logoY + 43, 0x33FFFFFF);

		// 4. Left-aligned Feather-style menu items
		int menuStartY = Math.max(logoY + 62, h / 2 - 64);
		int itemH = 22;
		int itemW = 148;

		for(int i = 0; i < MENU_ITEMS.length; i++)
		{
			int iy = menuStartY + i * itemH;
			boolean hovered =
				mouseX >= leftX - 4 && mouseX <= leftX + itemW
					&& mouseY >= iy && mouseY <= iy + itemH - 2;
			float target = hovered ? 1.0F : 0.0F;
			hoverLerp[i] += (target - hoverLerp[i]) * Math.min(1.0F, dt * 16.0F);
			float hl = hoverLerp[i];

			if(hl > 0.02F)
			{
				int bgA = (int)(hl * 52.0F) & 0xFF;
				int barA = (int)(hl * 255.0F) & 0xFF;
				graphics.fill(leftX - 4, iy, leftX + itemW, iy + itemH - 2,
					(bgA << 24) | 0xFFFFFF);
				graphics.fill(leftX - 4, iy + 2, leftX - 2, iy + itemH - 4,
					(barA << 24) | 0xFFFFFF);
			}

			int slideX = leftX + 4 + Math.round(hl * 5.0F);
			int shade = 165 + Math.round(hl * 90.0F);
			int textCol = 0xFF000000 | (shade << 16) | (shade << 8) | shade;
			graphics.text(this.font, MENU_ITEMS[i], slideX, iy + 6, textCol);
		}

		// 5. Top-right Feather bar: [Player Pill] [Skin Icon] [Cape Icon] [Gear]
		int barY = 14;
		int btnSize = 22;
		int gap = 6;
		int gearX = w - 16 - btnSize;
		int capeX = gearX - gap - btnSize;
		int skinX = capeX - gap - btnSize;

		String username =
			this.minecraft != null && this.minecraft.getUser() != null
				? this.minecraft.getUser().getName() : "Player";
		int pillW = Math.max(76, this.font.width(username) + 30);
		int pillX = skinX - gap - pillW;

		// Player profile pill
		boolean pillHover = isIn(mouseX, mouseY, pillX, barY, pillW, btnSize);
		drawTopBox(graphics, pillX, barY, pillW, btnSize, pillHover);
		// Active Shadow Skin avatar inside pill
		int hx = pillX + 4;
		int hy = barY + 3;
		Identifier activeSkinTex = ShadowCosmeticsManager.getActiveSkinTexture();
		if(activeSkinTex != null)
		{
			try
			{
				graphics.blit(RenderPipelines.GUI_TEXTURED, activeSkinTex,
					hx, hy, 16.0F, 16.0F, 16, 16, 128, 128);
				graphics.blit(RenderPipelines.GUI_TEXTURED, activeSkinTex,
					hx, hy, 80.0F, 16.0F, 16, 16, 128, 128);
			}catch(Throwable ignored)
			{
				graphics.fill(hx, hy, hx + 16, hy + 16, 0xFF2B2E38);
			}
		}else
		{
			graphics.fill(hx + 1, hy + 2, hx + 13, hy + 14, 0xFF2B2E38);
			graphics.fill(hx + 3, hy + 4, hx + 11, hy + 12, 0xFFD9DCE3);
		}
		graphics.text(this.font, username, pillX + 22, barY + 7,
			pillHover ? 0xFFFFFFFF : 0xFFD8DCE6);

		// Skin icon button (head/wardrobe silhouette)
		boolean skinHover = isIn(mouseX, mouseY, skinX, barY, btnSize, btnSize);
		drawTopBox(graphics, skinX, barY, btnSize, btnSize, skinHover);
		int iconCol = skinHover ? 0xFFFFFFFF : 0xFFB8BCC6;
		graphics.fill(skinX + 8, barY + 4, skinX + 14, barY + 10, iconCol);
		graphics.fill(skinX + 5, barY + 11, skinX + 17, barY + 18, iconCol);

		// Cosmetics / Cape icon button (wavy cape silhouette)
		boolean capeHover = isIn(mouseX, mouseY, capeX, barY, btnSize, btnSize);
		drawTopBox(graphics, capeX, barY, btnSize, btnSize, capeHover);
		int capeCol = capeHover ? 0xFFFFFFFF : 0xFFB8BCC6;
		graphics.fill(capeX + 7, barY + 4, capeX + 15, barY + 7, capeCol);
		graphics.fill(capeX + 6, barY + 7, capeX + 16, barY + 13, capeCol);
		graphics.fill(capeX + 5, barY + 13, capeX + 17, barY + 18, capeCol);

		// Options gear button
		boolean gearHover = isIn(mouseX, mouseY, gearX, barY, btnSize, btnSize);
		drawTopBox(graphics, gearX, barY, btnSize, btnSize, gearHover);
		int gearCol = gearHover ? 0xFFFFFFFF : 0xFFB8BCC6;
		graphics.fill(gearX + 9, barY + 4, gearX + 13, barY + 18, gearCol);
		graphics.fill(gearX + 4, barY + 9, gearX + 18, barY + 13, gearCol);
		graphics.fill(gearX + 6, barY + 6, gearX + 16, barY + 16, gearCol);
		graphics.fill(gearX + 9, barY + 9, gearX + 13, barY + 13, 0xFF0E0F14);

		// Hover tooltip label under top-right icons
		if(skinHover)
			graphics.text(this.font, "Skins", skinX - 2, barY + btnSize + 4,
				0xFFD0D4DE);
		else if(capeHover)
			graphics.text(this.font, "Capes", capeX - 2, barY + btnSize + 4,
				0xFFD0D4DE);
		else if(gearHover)
			graphics.text(this.font, "Options", gearX - 14, barY + btnSize + 4,
				0xFFD0D4DE);

		// 6. Footer badges
		String leftBadge = "Shadow " + WurstClient.VERSION + " (MC 26.2)";
		String rightBadge = "DJYTOFC • Shadow Client";
		graphics.text(this.font, leftBadge, 14, h - 16, 0xFF7D828F);
		graphics.text(this.font, rightBadge,
			w - 14 - this.font.width(rightBadge), h - 16, 0xFF5D626E);

		ci.cancel();
	}

	@Inject(
		method = "mouseClicked(Lnet/minecraft/client/input/MouseButtonEvent;Z)Z",
		at = @At("HEAD"),
		cancellable = true)
	private void onMouseClicked(MouseButtonEvent event, boolean doubleClick,
		CallbackInfoReturnable<Boolean> cir)
	{
		if(!WurstClient.INSTANCE.isEnabled() || event.button() != 0
			|| this.minecraft == null)
			return;

		double mx = event.x();
		double my = event.y();
		int w = this.width;
		int h = this.height;

		int leftX = Math.max(26, w / 16);
		int logoY = Math.max(28, h / 8);
		int menuStartY = Math.max(logoY + 62, h / 2 - 64);
		int itemH = 22;
		int itemW = 148;

		for(int i = 0; i < MENU_ITEMS.length; i++)
		{
			int iy = menuStartY + i * itemH;
			if(isIn(mx, my, leftX - 4, iy, itemW + 4, itemH - 2))
			{
				handleMenuAction(i);
				cir.setReturnValue(true);
				return;
			}
		}

		// Top-right bar clicks
		int barY = 14;
		int btnSize = 22;
		int gap = 6;
		int gearX = w - 16 - btnSize;
		int capeX = gearX - gap - btnSize;
		int skinX = capeX - gap - btnSize;
		String username = this.minecraft.getUser() != null
			? this.minecraft.getUser().getName() : "Player";
		int pillW = Math.max(76, this.font.width(username) + 30);
		int pillX = skinX - gap - pillW;

		if(isIn(mx, my, pillX, barY, pillW, btnSize))
		{
			this.minecraft.gui.setScreen(
				new AltManagerScreen(this, WurstClient.INSTANCE.getAltManager()));
			cir.setReturnValue(true);
			return;
		}
		if(isIn(mx, my, skinX, barY, btnSize, btnSize))
		{
			this.minecraft.gui.setScreen(new ShadowCosmeticsScreen(this, 0));
			cir.setReturnValue(true);
			return;
		}
		if(isIn(mx, my, capeX, barY, btnSize, btnSize))
		{
			this.minecraft.gui.setScreen(new ShadowCosmeticsScreen(this, 1));
			cir.setReturnValue(true);
			return;
		}
		if(isIn(mx, my, gearX, barY, btnSize, btnSize))
		{
			openOptionsScreen();
			cir.setReturnValue(true);
			return;
		}
	}

	@Unique
	private void handleMenuAction(int index)
	{
		if(this.minecraft == null)
			return;

		switch(index)
		{
			case 0 -> this.minecraft.gui.setScreen(new SelectWorldScreen(this));
			case 1 -> this.minecraft.gui.setScreen(
				new JoinMultiplayerScreen(this));
			case 2 -> this.minecraft.gui.setScreen(
				new ShadowCosmeticsScreen(this, 0));
			case 3 -> this.minecraft.gui.setScreen(new AltManagerScreen(this,
				WurstClient.INSTANCE.getAltManager()));
			case 4 -> openOptionsScreen();
			case 5 -> this.minecraft.stop();
		}
	}

	@Unique
	private void openOptionsScreen()
	{
		if(this.minecraft == null)
			return;

		// 1. Trigger Mojang's exact vanilla TitleScreen Options button callback
		if(vanillaOptionsButton != null)
		{
			try
			{
				for(Class<?> c = vanillaOptionsButton.getClass(); c != null
					&& c != Object.class; c = c.getSuperclass())
				{
					for(Field f : c.getDeclaredFields())
					{
						if(Button.OnPress.class.isAssignableFrom(f.getType()))
						{
							f.setAccessible(true);
							Button.OnPress handler =
								(Button.OnPress)f.get(vanillaOptionsButton);
							if(handler != null)
							{
								handler.onPress(vanillaOptionsButton);
								return;
							}
						}
					}
				}
			}catch(Throwable ignored)
			{
			}
		}

		// 2. Fallback: match MC 26.2 OptionsScreen constructor dynamically
		try
		{
			for(Constructor<?> ctor : OptionsScreen.class
				.getDeclaredConstructors())
			{
				Class<?>[] types = ctor.getParameterTypes();
				Object[] args = new Object[types.length];
				boolean ok = true;
				for(int i = 0; i < types.length; i++)
				{
					Class<?> t = types[i];
					if(Screen.class.isAssignableFrom(t))
						args[i] = this;
					else if(Options.class.isAssignableFrom(t))
						args[i] = this.minecraft.options;
					else if(Minecraft.class.isAssignableFrom(t))
						args[i] = this.minecraft;
					else if(t == boolean.class || t == Boolean.class)
						args[i] = Boolean.FALSE;
					else if(t == int.class || t == Integer.class)
						args[i] = Integer.valueOf(0);
					else
					{
						ok = false;
						break;
					}
				}
				if(ok)
				{
					ctor.setAccessible(true);
					this.minecraft.gui.setScreen((Screen)ctor.newInstance(args));
					return;
				}
			}
		}catch(Throwable ignored)
		{
		}
	}

	@Unique
	private void drawTopBox(GuiGraphicsExtractor graphics, int x, int y, int w,
		int h, boolean hovered)
	{
		graphics.fill(x - 1, y - 1, x + w + 1, y + h + 1,
			hovered ? 0x66FFFFFF : 0x26FFFFFF);
		graphics.fill(x, y, x + w, y + h,
			hovered ? 0xDD1F222C : 0xCC0D0E13);
	}

	@Unique
	private void initSmokeIfNeeded()
	{
		if(smokeInit)
			return;
		smokeInit = true;
		int seed = 0x5A17D09;
		for(int i = 0; i < MAX_SMOKE; i++)
		{
			seed = seed * 1664525 + 1013904223;
			smokeX[i] = ((seed >>> 8) & 0xFFFF) / 65535.0F;
			seed = seed * 1664525 + 1013904223;
			smokeY[i] = ((seed >>> 8) & 0xFFFF) / 65535.0F * 1.25F;
			seed = seed * 1664525 + 1013904223;
			smokeSpeed[i] = 0.045F + (((seed >>> 8) & 0xFF) / 255.0F) * 0.085F;
			seed = seed * 1664525 + 1013904223;
			smokeRadius[i] = 16.0F + (((seed >>> 8) & 0xFF) / 255.0F) * 34.0F;
			smokePhase[i] = i * 0.73F;
		}
	}

	@Unique
	private static boolean isIn(double mx, double my, int x, int y, int w,
		int h)
	{
		return mx >= x && mx <= x + w && my >= y && my <= y + h;
	}

	/**
	 * Stops the multiplayer button being grayed out if the user's Microsoft
	 * account is parental-control'd or banned from online play.
	 */
	@Inject(
		method = "getMultiplayerDisabledReason()Lnet/minecraft/network/chat/Component;",
		at = @At("HEAD"),
		cancellable = true)
	private void onGetMultiplayerDisabledReason(
		CallbackInfoReturnable<Component> cir)
	{
		cir.setReturnValue(null);
	}
}
