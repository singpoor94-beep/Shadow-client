package net.wurstclient.mixin;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.wurstclient.WurstClient;
import net.wurstclient.altmanager.screens.AltManagerScreen;
import net.wurstclient.hacks.ShadowOptimizerHack;
import net.wurstclient.shadow.ShadowCosmeticsManager;
import net.wurstclient.shadow.ShadowCosmeticsScreen;
import net.wurstclient.shadow.ShadowFeatherRuntime;
import net.wurstclient.shadow.ShadowFeatherScreen;
import net.wurstclient.util.ShadowFonts;

@Mixin(TitleScreen.class)
public abstract class TitleScreenMixin extends Screen
{
	@Unique
	private static final Identifier SHADOW_LOGO =
		Identifier.fromNamespaceAndPath("wurst", "shadow_logo.png");
	@Unique
	private static final Identifier VIGNETTE_TEX = Identifier
		.fromNamespaceAndPath("wurst", "textures/shadow/ui/menu_vignette.png");
	@Unique
	private static final Identifier PILL_TEX = Identifier
		.fromNamespaceAndPath("wurst", "textures/shadow/ui/btn_pill.png");
	@Unique
	private static final Identifier CARD_HOVER_TEX = Identifier
		.fromNamespaceAndPath("wurst", "textures/shadow/ui/card_hover.png");
	@Unique
	private static final Identifier PAUSE_ICON = Identifier
		.fromNamespaceAndPath("wurst", "textures/shadow/ui/pause_icon.png");
	@Unique
	private static final Identifier PAUSE_ICON_HOVER = Identifier
		.fromNamespaceAndPath("wurst",
			"textures/shadow/ui/pause_icon_hover.png");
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

	@Unique
	private static final String[] MENU_ITEMS = {"SINGLEPLAYER", "MULTIPLAYER",
		"COSMETICS", "SHADOW MENU", "ALT MANAGER", "OPTIONS", "QUIT GAME"};

	@Unique
	private static final int CLOUD_COUNT = 16;
	@Unique
	private final float[] cloudX = new float[CLOUD_COUNT];
	@Unique
	private final float[] cloudY = new float[CLOUD_COUNT];
	@Unique
	private final float[] cloudSpeed = new float[CLOUD_COUNT];
	@Unique
	private final float[] cloudSize = new float[CLOUD_COUNT];
	@Unique
	private final float[] cloudPhase = new float[CLOUD_COUNT];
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

		ShadowFeatherRuntime.ensureRegistered();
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
		graphics.fill(0, 0, this.width, this.height, 0xFF050609);
		ci.cancel();
	}

	@Inject(
		method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF)V",
		at = @At("HEAD"),
		cancellable = true)
	private void onExtractRenderState(GuiGraphicsExtractor g, int mouseX,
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

		// 1. Deep obsidian smooth backdrop
		int bands = 24;
		for(int i = 0; i < bands; i++)
		{
			int y0 = (h * i) / bands;
			int y1 = (h * (i + 1)) / bands;
			int shade = 5 + (int)(11.0F * i / (float)bands);
			int col = 0xFF000000 | (shade << 16) | (shade << 8)
				| Math.min(255, shade + 5);
			g.fill(0, y0, w, y1, col);
		}

		// 2. Real smooth anti-aliased volumetric FBM smoke clouds
		if(ShadowOptimizerHack.isMenuSmokeEnabled())
		{
			int active = ShadowOptimizerHack
				.getEffectiveSmokeCount(CLOUD_COUNT, smoothFps);
			float parX = (mouseX / Math.max(1.0F, (float)w) - 0.5F) * 28.0F;
			float parY = (mouseY / Math.max(1.0F, (float)h) - 0.5F) * 14.0F;
			float timeSec = (now % 180_000_000_000L) / 1_000_000_000.0F;

			for(int i = 0; i < active; i++)
			{
				cloudY[i] -= cloudSpeed[i] * dt;
				if(cloudY[i] < -0.35F)
				{
					cloudY[i] = 1.32F;
					cloudX[i] = ((i * 0.6180339F + timeSec * 0.025F) % 1.0F);
				}

				float sway =
					(float)Math.sin(timeSec * 0.42F + cloudPhase[i]) * 34.0F;
				float depth = 0.45F + (i % 4) * 0.22F;
				int sz = (int)(cloudSize[i]
					* (0.90F + Math.max(0.0F, 1.0F - cloudY[i]) * 0.35F));
				int cx = (int)(cloudX[i] * w + sway + parX * depth);
				int cy = (int)(cloudY[i] * h + parY * depth * 0.5F);

				blitTex(g, SMOKE_TEX[i & 3], cx - sz / 2, cy - sz / 2, sz, sz);
			}
		}

		// 3. Smooth vignette overlay so smoke dissolves seamlessly at edges
		blitTex(g, VIGNETTE_TEX, 0, 0, w, h);

		// 4. Top-left Shadow Brand Crest + Modern TTF Wordmark
		int leftX = Math.max(26, w / 16);
		int logoY = Math.max(26, h / 9);
		blitTex(g, SHADOW_LOGO, leftX, logoY, 34, 34);
		g.text(this.font, ShadowFonts.clean("SHADOW"), leftX + 42, logoY + 7,
			0xFFFFFFFF);
		g.text(this.font, ShadowFonts.clean("CLIENT"), leftX + 42, logoY + 19,
			0xFF8C94A8);

		// 5. Left-aligned Feather menu with smooth hover pills & modern TTF font
		int menuStartY = Math.max(logoY + 56, h / 2 - 74);
		int itemH = 22;
		int itemW = 144;

		for(int i = 0; i < MENU_ITEMS.length; i++)
		{
			int iy = menuStartY + i * itemH;
			boolean hovered = isIn(mouseX, mouseY, leftX - 4, iy, itemW,
				itemH - 2);
			float target = hovered ? 1.0F : 0.0F;
			hoverLerp[i] += (target - hoverLerp[i]) * Math.min(1.0F, dt * 16.0F);
			float hl = hoverLerp[i];

			if(hl > 0.04F)
				blitTex(g, CARD_HOVER_TEX, leftX - 4, iy, itemW, itemH - 2);

			int slideX = leftX + 6 + Math.round(hl * 5.0F);
			int shade = 175 + Math.round(hl * 80.0F);
			int col = 0xFF000000 | (shade << 16) | (shade << 8) | shade;
			g.text(this.font, ShadowFonts.clean(MENU_ITEMS[i]), slideX, iy + 6,
				col);
		}

		// 6. Top-right Feather bar: [Player Pill] [Skin] [Cape] [Shadow Hub]
		int barY = 14;
		int btnSize = 22;
		int gap = 6;
		int hubX = w - 16 - btnSize;
		int capeX = hubX - gap - btnSize;
		int skinX = capeX - gap - btnSize;

		String username =
			this.minecraft != null && this.minecraft.getUser() != null
				? this.minecraft.getUser().getName() : "Player";
		int pillW = Math.max(80,
			ShadowFonts.cleanWidth(this.font, username) + 32);
		int pillX = skinX - gap - pillW;

		boolean pillHover = isIn(mouseX, mouseY, pillX, barY, pillW, btnSize);
		blitTex(g, pillHover ? CARD_HOVER_TEX : PILL_TEX, pillX, barY, pillW,
			btnSize);

		int hx = pillX + 4;
		int hy = barY + 3;
		Identifier activeSkinTex = ShadowCosmeticsManager.getActiveSkinTexture();
		if(activeSkinTex != null)
		{
			try
			{
				g.blit(RenderPipelines.GUI_TEXTURED, activeSkinTex, hx, hy,
					16.0F, 16.0F, 16, 16, 128, 128);
				g.blit(RenderPipelines.GUI_TEXTURED, activeSkinTex, hx, hy,
					80.0F, 16.0F, 16, 16, 128, 128);
			}catch(Throwable ignored)
			{
			}
		}
		g.text(this.font, ShadowFonts.clean(username), pillX + 24, barY + 7,
			pillHover ? 0xFFFFFFFF : 0xFFDCE2EE);

		// Skin icon button
		boolean skinHover = isIn(mouseX, mouseY, skinX, barY, btnSize, btnSize);
		blitTex(g, skinHover ? CARD_HOVER_TEX : PILL_TEX, skinX, barY, btnSize,
			btnSize);
		int sc = skinHover ? 0xFFFFFFFF : 0xFFC2C8D6;
		g.fill(skinX + 8, barY + 4, skinX + 14, barY + 10, sc);
		g.fill(skinX + 5, barY + 11, skinX + 17, barY + 18, sc);

		// Cape icon button
		boolean capeHover = isIn(mouseX, mouseY, capeX, barY, btnSize, btnSize);
		blitTex(g, capeHover ? CARD_HOVER_TEX : PILL_TEX, capeX, barY, btnSize,
			btnSize);
		int cc = capeHover ? 0xFFFFFFFF : 0xFFC2C8D6;
		g.fill(capeX + 7, barY + 4, capeX + 15, barY + 7, cc);
		g.fill(capeX + 6, barY + 7, capeX + 16, barY + 13, cc);
		g.fill(capeX + 5, barY + 13, capeX + 17, barY + 18, cc);

		// Feather/Shadow Hub icon button
		boolean hubHover = isIn(mouseX, mouseY, hubX, barY, btnSize, btnSize);
		blitTex(g, hubHover ? PAUSE_ICON_HOVER : PAUSE_ICON, hubX, barY,
			btnSize, btnSize);

		if(skinHover)
			g.text(this.font, ShadowFonts.clean("Skins"), skinX - 2,
				barY + btnSize + 4, 0xFFD4DAE6);
		else if(capeHover)
			g.text(this.font, ShadowFonts.clean("Capes"), capeX - 2,
				barY + btnSize + 4, 0xFFD4DAE6);
		else if(hubHover)
			g.text(this.font, ShadowFonts.clean("Menu"), hubX - 4,
				barY + btnSize + 4, 0xFFD4DAE6);

		// 7. Smooth modern footer badges
		String leftBadge = "Shadow " + WurstClient.VERSION + "  (MC 26.2)";
		String rightBadge = "DJYTOFC  •  Shadow Client";
		g.text(this.font, ShadowFonts.clean(leftBadge), 14, h - 16, 0xFF838A9B);
		g.text(this.font, ShadowFonts.clean(rightBadge),
			w - 14 - ShadowFonts.cleanWidth(this.font, rightBadge), h - 16,
			0xFF646B7A);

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
		int logoY = Math.max(26, h / 9);
		int menuStartY = Math.max(logoY + 56, h / 2 - 74);
		int itemH = 22;
		int itemW = 144;

		for(int i = 0; i < MENU_ITEMS.length; i++)
		{
			int iy = menuStartY + i * itemH;
			if(isIn(mx, my, leftX - 4, iy, itemW, itemH - 2))
			{
				handleMenuAction(i);
				cir.setReturnValue(true);
				return;
			}
		}

		int barY = 14;
		int btnSize = 22;
		int gap = 6;
		int hubX = w - 16 - btnSize;
		int capeX = hubX - gap - btnSize;
		int skinX = capeX - gap - btnSize;
		String username = this.minecraft.getUser() != null
			? this.minecraft.getUser().getName() : "Player";
		int pillW = Math.max(80,
			ShadowFonts.cleanWidth(this.font, username) + 32);
		int pillX = skinX - gap - pillW;

		if(isIn(mx, my, pillX, barY, pillW, btnSize))
		{
			this.minecraft.gui.setScreen(new AltManagerScreen(this,
				WurstClient.INSTANCE.getAltManager()));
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
		if(isIn(mx, my, hubX, barY, btnSize, btnSize))
		{
			this.minecraft.gui.setScreen(new ShadowFeatherScreen(this));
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
			case 3 -> this.minecraft.gui.setScreen(
				new ShadowFeatherScreen(this));
			case 4 -> this.minecraft.gui.setScreen(new AltManagerScreen(this,
				WurstClient.INSTANCE.getAltManager()));
			case 5 -> openOptionsScreen();
			case 6 -> this.minecraft.stop();
		}
	}

	@Unique
	private void openOptionsScreen()
	{
		if(this.minecraft == null)
			return;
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
	private void initSmokeIfNeeded()
	{
		if(smokeInit)
			return;
		smokeInit = true;
		int seed = 0x5A17D09;
		for(int i = 0; i < CLOUD_COUNT; i++)
		{
			seed = seed * 1664525 + 1013904223;
			cloudX[i] = ((seed >>> 8) & 0xFFFF) / 65535.0F;
			seed = seed * 1664525 + 1013904223;
			cloudY[i] = (((seed >>> 8) & 0xFFFF) / 65535.0F) * 1.55F - 0.25F;
			seed = seed * 1664525 + 1013904223;
			cloudSpeed[i] = 0.032F + (((seed >>> 8) & 0xFF) / 255.0F) * 0.052F;
			seed = seed * 1664525 + 1013904223;
			cloudSize[i] = 170.0F + (((seed >>> 8) & 0xFF) / 255.0F) * 160.0F;
			cloudPhase[i] = i * 0.91F;
		}
	}

	@Unique
	private static void blitTex(GuiGraphicsExtractor g, Identifier tex, int x,
		int y, int w, int h)
	{
		try
		{
			g.blit(RenderPipelines.GUI_TEXTURED, tex, x, y, 0.0F, 0.0F, w, h, w,
				h);
		}catch(Throwable ignored)
		{
		}
	}

	@Unique
	private static boolean isIn(double mx, double my, int x, int y, int w,
		int h)
	{
		return mx >= x && mx <= x + w && my >= y && my <= y + h;
	}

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
