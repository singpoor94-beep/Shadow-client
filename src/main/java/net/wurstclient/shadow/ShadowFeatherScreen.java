package net.wurstclient.shadow;

import java.lang.reflect.Method;
import java.util.Locale;

import org.lwjgl.glfw.GLFW;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.wurstclient.WurstClient;
import net.wurstclient.hack.HackList;
import net.wurstclient.util.ShadowFonts;

public final class ShadowFeatherScreen extends Screen
{
	private static final Identifier PANEL_TEX = Identifier
		.fromNamespaceAndPath("wurst", "textures/shadow/ui/panel_glass.png");
	private static final Identifier CARD_TEX = Identifier
		.fromNamespaceAndPath("wurst", "textures/shadow/ui/card_dark.png");
	private static final Identifier CARD_HOVER_TEX = Identifier
		.fromNamespaceAndPath("wurst", "textures/shadow/ui/card_hover.png");
	private static final Identifier PILL_TEX = Identifier
		.fromNamespaceAndPath("wurst", "textures/shadow/ui/btn_pill.png");
	private static final Identifier PILL_ACTIVE_TEX = Identifier
		.fromNamespaceAndPath("wurst", "textures/shadow/ui/btn_pill_active.png");
	private static final Identifier TOGGLE_ON = Identifier
		.fromNamespaceAndPath("wurst", "textures/shadow/ui/toggle_on.png");
	private static final Identifier TOGGLE_OFF = Identifier
		.fromNamespaceAndPath("wurst", "textures/shadow/ui/toggle_off.png");
	private static final Identifier LOGO_TEX =
		Identifier.fromNamespaceAndPath("wurst", "shadow_logo.png");

	private static final String[] NAV_TABS = {"MODS", "HUD EDITOR",
		"COSMETICS", "PERFORMANCE", "PRESETS"};

	private final Screen parent;
	private int tab; // 0=Mods, 3=Performance, 4=Presets (1/2 jump to screens)
	private String configModId; // null = mod grid, otherwise config panel for mod
	private int listeningBind; // 0=none, 1=FreeLook key, 2=Menu key

	public ShadowFeatherScreen(Screen parent)
	{
		super(Component.literal("Shadow Menu"));
		this.parent = parent;
		ShadowFeatherConfig.ensureLoaded();
		ShadowFeatherRuntime.ensureRegistered();
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX,
		int mouseY, float partialTick)
	{
		g.fill(0, 0, this.width, this.height, 0x88040508);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX,
		int mouseY, float partialTick)
	{
		g.fill(0, 0, this.width, this.height, 0x77040508);

		int pw = Math.min(540, this.width - 28);
		int ph = Math.min(312, this.height - 28);
		int px = (this.width - pw) / 2;
		int py = (this.height - ph) / 2;

		// Smooth anti-aliased dark glass main frame
		blitTex(g, PANEL_TEX, px, py, pw, ph);

		// Left Feather-style sidebar
		int sideW = 114;
		g.fill(px + sideW, py + 12, px + sideW + 1, py + ph - 12, 0x22FFFFFF);

		// Top-left brand mark
		blitTex(g, LOGO_TEX, px + 14, py + 13, 22, 22);
		drawClean(g, "SHADOW", px + 42, py + 15, 0xFFFFFFFF);
		drawClean(g, "v" + WurstClient.VERSION, px + 42, py + 26, 0xFF8B92A4);

		// Sidebar navigation pills
		for(int i = 0; i < NAV_TABS.length; i++)
		{
			int bx = px + 10;
			int by = py + 50 + i * 28;
			boolean active = (i == tab && configModId == null);
			boolean hover = isIn(mouseX, mouseY, bx, by, sideW - 20, 22);
			blitTex(g, active ? PILL_ACTIVE_TEX
				: (hover ? CARD_HOVER_TEX : PILL_TEX), bx, by, sideW - 20, 22);
			drawClean(g, NAV_TABS[i], bx + 10, by + 7,
				active ? 0xFF0A0B0F : (hover ? 0xFFFFFFFF : 0xFFC8CEDB));
		}

		// Bottom-left Menu Keybind pill
		String menuKeyLbl = listeningBind == 2 ? "PRESS KEY..."
			: ("KEY: " + ShadowFeatherConfig.keyName(ShadowFeatherConfig.menuKey));
		int mkY = py + ph - 32;
		blitTex(g, listeningBind == 2 ? PILL_ACTIVE_TEX : PILL_TEX, px + 10,
			mkY, sideW - 20, 20);
		drawCleanCentered(g, menuKeyLbl, px + 10, mkY + 6, sideW - 20,
			listeningBind == 2 ? 0xFF0A0B0F : 0xFFB8C0D0);

		// Content area
		int cx = px + sideW + 14;
		int cy = py + 14;
		int cw = pw - sideW - 28;
		int ch = ph - 28;

		// Top-right Close button
		int closeX = px + pw - 28;
		int closeY = py + 10;
		boolean closeHover = isIn(mouseX, mouseY, closeX, closeY, 18, 18);
		blitTex(g, closeHover ? CARD_HOVER_TEX : PILL_TEX, closeX, closeY, 18,
			18);
		drawCleanCentered(g, "X", closeX, closeY + 5, 18,
			closeHover ? 0xFFFFFFFF : 0xFFB8C0D0);

		if(configModId != null)
			renderModConfig(g, cx, cy, cw, ch, mouseX, mouseY);
		else if(tab == 0)
			renderModsGrid(g, cx, cy, cw, ch, mouseX, mouseY);
		else if(tab == 3)
			renderPerformanceTab(g, cx, cy, cw, ch, mouseX, mouseY);
		else if(tab == 4)
			renderPresetsTab(g, cx, cy, cw, ch, mouseX, mouseY);
	}

	private void renderModsGrid(GuiGraphicsExtractor g, int x, int y, int w,
		int h, int mx, int my)
	{
		drawClean(g, "SHADOW MODS", x, y + 2, 0xFFFFFFFF);
		drawClean(g, "Click card to toggle  •  Click CONFIG to customize", x,
			y + 15, 0xFF8C93A6);

		HackList hax = WurstClient.INSTANCE.getHax();
		boolean noFire = hax != null && hax.noFireOverlayHack.isEnabled();
		boolean noHurt = hax != null && hax.noHurtcamHack.isEnabled();

		Object[][] mods = {
			{"pvp_hud", "PvP HUD", "Keystrokes, Target, Armor, Potions",
				ShadowFeatherConfig.pvpHudEnabled, true},
			{"freelook", "FreeLook", "Hold " + ShadowFeatherConfig
				.keyName(ShadowFeatherConfig.freeLookKey) + " • First-Person",
				ShadowFeatherConfig.freeLookEnabled, true},
			{"motion_blur", "Motion Blur",
				"GPU Smooth • "
					+ Math.round(ShadowFeatherConfig.motionBlurStrength * 100)
					+ "%",
				ShadowFeatherConfig.motionBlurEnabled, true},
			{"smooth_zoom", "Smooth Zoom",
				String.format(Locale.US, "Speed %.0f • Cinematic",
					ShadowFeatherConfig.smoothZoomSpeed),
				ShadowFeatherConfig.smoothZoomEnabled, true},
			{"no_fire", "Low / No Fire", "Clear screen during fire PvP", noFire,
				false},
			{"no_hurt", "No HurtCam", "Removes screen shake on hit", noHurt,
				false}};

		int cols = 2;
		int gap = 10;
		int cardW = (w - gap) / cols;
		int cardH = 68;
		int startY = y + 32;

		for(int i = 0; i < mods.length; i++)
		{
			int col = i % cols;
			int row = i / cols;
			int bx = x + col * (cardW + gap);
			int by = startY + row * (cardH + gap);
			String title = (String)mods[i][1];
			String desc = (String)mods[i][2];
			boolean enabled = (Boolean)mods[i][3];
			boolean hasCfg = (Boolean)mods[i][4];
			boolean hover = isIn(mx, my, bx, by, cardW, cardH);

			blitTex(g, hover ? CARD_HOVER_TEX : CARD_TEX, bx, by, cardW, cardH);
			drawClean(g, title, bx + 12, by + 10, 0xFFFFFFFF);
			drawClean(g, trim(desc, cardW - 24), bx + 12, by + 23, 0xFF949CB0);

			// Smooth anti-aliased toggle pill
			blitTex(g, enabled ? TOGGLE_ON : TOGGLE_OFF, bx + 12, by + 42, 34,
				17);

			if(hasCfg)
			{
				int cfgX = bx + cardW - 64;
				int cfgY = by + 42;
				boolean cfgH = isIn(mx, my, cfgX, cfgY, 52, 17);
				blitTex(g, cfgH ? PILL_ACTIVE_TEX : PILL_TEX, cfgX, cfgY, 52,
					17);
				drawCleanCentered(g, "CONFIG", cfgX, cfgY + 4, 52,
					cfgH ? 0xFF0A0B0F : 0xFFD0D6E4);
			}
		}
	}

	private void renderModConfig(GuiGraphicsExtractor g, int x, int y, int w,
		int h, int mx, int my)
	{
		boolean backH = isIn(mx, my, x, y, 64, 19);
		blitTex(g, backH ? PILL_ACTIVE_TEX : PILL_TEX, x, y, 64, 19);
		drawCleanCentered(g, "< BACK", x, y + 5, 64,
			backH ? 0xFF0A0B0F : 0xFFD6DCE8);

		String title = switch(configModId)
		{
			case "pvp_hud" -> "PVP HUD SETTINGS";
			case "freelook" -> "FREELOOK SETTINGS (FIRST-PERSON HOLD)";
			case "motion_blur" -> "SMOOTH MOTION BLUR SETTINGS";
			case "smooth_zoom" -> "SMOOTH ZOOM SETTINGS";
			default -> "SETTINGS";
		};
		drawClean(g, title, x + 74, y + 5, 0xFFFFFFFF);

		int ry = y + 30;
		int rowH = 26;

		if("pvp_hud".equals(configModId))
		{
			drawToggleRow(g, x, ry, w, "Keystrokes + L/R CPS",
				ShadowFeatherConfig.showKeystrokes, mx, my);
			drawToggleRow(g, x, ry + rowH, w,
				"Target HUD (Shield Stun + Mace Lethal)",
				ShadowFeatherConfig.showTargetHud, mx, my);
			drawToggleRow(g, x, ry + rowH * 2, w, "Armor & Totem Counter",
				ShadowFeatherConfig.showArmorHud, mx, my);
			drawToggleRow(g, x, ry + rowH * 3, w, "Potion Status (<=20s Warn)",
				ShadowFeatherConfig.showPotions, mx, my);
			drawToggleRow(g, x, ry + rowH * 4, w, "FPS & Ping Pill",
				ShadowFeatherConfig.showStats, mx, my);
			drawToggleRow(g, x, ry + rowH * 5, w, "Combo & Reach Pill",
				ShadowFeatherConfig.showCombatPills, mx, my);
			drawToggleRow(g, x, ry + rowH * 6, w, "ToggleSprint Pill",
				ShadowFeatherConfig.showSprintPill, mx, my);
			drawCycleRow(g, x, ry + rowH * 7, w, "Accent Color",
				ShadowFeatherConfig.getAccentName(), mx, my);
			drawCycleRow(g, x, ry + rowH * 8, w, "Card Opacity",
				Math.round(ShadowFeatherConfig.hudOpacity * 100) + "%", mx, my);
		}else if("freelook".equals(configModId))
		{
			drawToggleRow(g, x, ry, w, "Enable Hold-to-FreeLook",
				ShadowFeatherConfig.freeLookEnabled, mx, my);
			String keyTxt = listeningBind == 1 ? "PRESS ANY KEY..."
				: ShadowFeatherConfig.keyName(ShadowFeatherConfig.freeLookKey);
			drawCycleRow(g, x, ry + rowH, w, "Hold Keybind", keyTxt, mx, my);
			drawToggleRow(g, x, ry + rowH * 2, w,
				"First-Person Mode (No Third Person)",
				!ShadowFeatherConfig.freeLookThirdPerson, mx, my);
			drawToggleRow(g, x, ry + rowH * 3, w,
				"Smooth Return on Release",
				ShadowFeatherConfig.freeLookSmoothReturn, mx, my);
			drawToggleRow(g, x, ry + rowH * 4, w, "Invert Vertical Pitch",
				ShadowFeatherConfig.freeLookInvertPitch, mx, my);
		}else if("motion_blur".equals(configModId))
		{
			drawToggleRow(g, x, ry, w, "Enable GPU Motion Blur",
				ShadowFeatherConfig.motionBlurEnabled, mx, my);
			drawCycleRow(g, x, ry + rowH, w, "Blur Strength",
				Math.round(ShadowFeatherConfig.motionBlurStrength * 100) + "%",
				mx, my);
			drawCycleRow(g, x, ry + rowH * 2, w, "Trail Smoothness",
				Math.round(ShadowFeatherConfig.motionBlurSmoothness * 100) + "%",
				mx, my);
			drawCycleRow(g, x, ry + rowH * 3, w, "Turn Speed Threshold",
				String.format(Locale.US, "%.1f deg",
					ShadowFeatherConfig.motionBlurThreshold),
				mx, my);
			drawToggleRow(g, x, ry + rowH * 4, w,
				"Radial Sprint / Elytra Speed Blur",
				ShadowFeatherConfig.motionBlurRadialMove, mx, my);
		}else if("smooth_zoom".equals(configModId))
		{
			drawToggleRow(g, x, ry, w, "Enable Smooth Zoom",
				ShadowFeatherConfig.smoothZoomEnabled, mx, my);
			drawCycleRow(g, x, ry + rowH, w, "Zoom Ease Speed",
				String.format(Locale.US, "%.0f",
					ShadowFeatherConfig.smoothZoomSpeed),
				mx, my);
		}
	}

	private void renderPerformanceTab(GuiGraphicsExtractor g, int x, int y,
		int w, int h, int mx, int my)
	{
		drawClean(g, "FPS & ANTI-LAG ENGINE (SHADOWOPTIMIZER v2)", x, y + 2,
			0xFFFFFFFF);
		drawClean(g, "Reduces lag while keeping combat players & crits sharp",
			x, y + 15, 0xFF8C93A6);

		int ry = y + 32;
		int rowH = 26;
		drawToggleRow(g, x, ry, w, "Enable FPS Optimizer",
			ShadowFeatherConfig.optimizerEnabled, mx, my);
		drawCycleRow(g, x, ry + rowH, w, "FPS Profile",
			ShadowFeatherConfig.getProfileName(), mx, my);
		drawToggleRow(g, x, ry + rowH * 2, w,
			"Smart Entity Culling (20m PvP Safe)",
			ShadowFeatherConfig.smartEntityCulling, mx, my);
		drawToggleRow(g, x, ry + rowH * 3, w,
			"Cull Distant Items & XP Orbs",
			ShadowFeatherConfig.cullDroppedItems, mx, my);
		drawToggleRow(g, x, ry + rowH * 4, w,
			"PvP Particle Limiter (Keeps Crits & Totems)",
			ShadowFeatherConfig.pvpParticleLimiter, mx, my);
		drawToggleRow(g, x, ry + rowH * 5, w,
			"Disable Entity Ground Shadows",
			ShadowFeatherConfig.hideEntityShadows, mx, my);
		drawToggleRow(g, x, ry + rowH * 6, w, "Adaptive FPS Guard",
			ShadowFeatherConfig.adaptiveFps, mx, my);
		drawToggleRow(g, x, ry + rowH * 7, w, "Main Menu Volumetric Smoke",
			ShadowFeatherConfig.menuSmokeAnimation, mx, my);
	}

	private void renderPresetsTab(GuiGraphicsExtractor g, int x, int y, int w,
		int h, int mx, int my)
	{
		drawClean(g, "1-CLICK SERVER PRESETS", x, y + 2, 0xFFFFFFFF);
		drawClean(g,
			"Instantly tunes combat timing, visuals, and Max FPS for each server",
			x, y + 15, 0xFF8C93A6);

		String[][] presets = {
			{"WATERMC MACE",
				"Max FPS + AutoMace + AutoElytra + AimAssist + ShieldStun + AutoTotem"},
			{"STRICT SERVER",
				"Max FPS + Safe combat timings + AntiBan (AutoTotem OFF)"},
			{"CPVP (CRYSTAL)",
				"Max FPS + AutoTotem + PrePot + AimAssist + ShieldStun"},
			{"LEGIT / VISUALS ONLY",
				"Balanced FPS + PvP HUD + ElytraHUD + Cosmetics (all combat OFF)"}};

		int ry = y + 34;
		for(int i = 0; i < presets.length; i++)
		{
			int cy = ry + i * 56;
			boolean hover = isIn(mx, my, x, cy, w, 48);
			blitTex(g, hover ? CARD_HOVER_TEX : CARD_TEX, x, cy, w, 48);
			drawClean(g, presets[i][0], x + 14, cy + 10, 0xFFFFFFFF);
			drawClean(g, trim(presets[i][1], w - 98), x + 14, cy + 25,
				0xFF98A0B4);

			int bx = x + w - 74;
			int by = cy + 14;
			blitTex(g, hover ? PILL_ACTIVE_TEX : PILL_TEX, bx, by, 62, 20);
			drawCleanCentered(g, "APPLY", bx, by + 6, 62,
				hover ? 0xFF0A0B0F : 0xFFD8DEE9);
		}
	}

	private void drawToggleRow(GuiGraphicsExtractor g, int x, int y, int w,
		String label, boolean value, int mx, int my)
	{
		boolean hover = isIn(mx, my, x, y, w, 22);
		blitTex(g, hover ? CARD_HOVER_TEX : CARD_TEX, x, y, w, 22);
		drawClean(g, label, x + 10, y + 7, 0xFFEAEFF8);
		blitTex(g, value ? TOGGLE_ON : TOGGLE_OFF, x + w - 42, y + 3, 32, 16);
	}

	private void drawCycleRow(GuiGraphicsExtractor g, int x, int y, int w,
		String label, String valText, int mx, int my)
	{
		boolean hover = isIn(mx, my, x, y, w, 22);
		blitTex(g, hover ? CARD_HOVER_TEX : CARD_TEX, x, y, w, 22);
		drawClean(g, label, x + 10, y + 7, 0xFFEAEFF8);
		int pillW = Math.max(66, textW(valText) + 18);
		blitTex(g, hover ? PILL_ACTIVE_TEX : PILL_TEX, x + w - pillW - 6,
			y + 3, pillW, 16);
		drawCleanCentered(g, valText, x + w - pillW - 6, y + 7, pillW,
			hover ? 0xFF0A0B0F : 0xFFFFFFFF);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick)
	{
		if(event.button() != 0)
			return super.mouseClicked(event, doubleClick);

		double mx = event.x();
		double my = event.y();
		int pw = Math.min(540, this.width - 28);
		int ph = Math.min(312, this.height - 28);
		int px = (this.width - pw) / 2;
		int py = (this.height - ph) / 2;
		int sideW = 114;

		// Close X
		if(isIn(mx, my, px + pw - 28, py + 10, 18, 18))
		{
			onClose();
			return true;
		}

		// Sidebar tabs
		for(int i = 0; i < NAV_TABS.length; i++)
		{
			int bx = px + 10;
			int by = py + 50 + i * 28;
			if(isIn(mx, my, bx, by, sideW - 20, 22))
			{
				listeningBind = 0;
				if(i == 1)
				{
					ShadowFeatherConfig.pvpHudEnabled = true;
					ShadowFeatherConfig.save();
					if(this.minecraft != null)
						this.minecraft.gui
							.setScreen(new ShadowHudEditorScreen(this));
					return true;
				}
				if(i == 2)
				{
					if(this.minecraft != null)
						this.minecraft.gui
							.setScreen(new ShadowCosmeticsScreen(this, 0));
					return true;
				}
				tab = i;
				configModId = null;
				return true;
			}
		}

		// Bottom-left Menu Keybind
		if(isIn(mx, my, px + 10, py + ph - 32, sideW - 20, 20))
		{
			listeningBind = listeningBind == 2 ? 0 : 2;
			return true;
		}

		int cx = px + sideW + 14;
		int cy = py + 14;
		int cw = pw - sideW - 28;
		int ch = ph - 28;

		if(configModId != null)
			return handleConfigClick(mx, my, cx, cy, cw);
		if(tab == 0)
			return handleModsClick(mx, my, cx, cy, cw);
		if(tab == 3)
			return handlePerfClick(mx, my, cx, cy, cw);
		if(tab == 4)
			return handlePresetsClick(mx, my, cx, cy, cw);

		return super.mouseClicked(event, doubleClick);
	}

	private boolean handleModsClick(double mx, double my, int x, int y, int w)
	{
		String[] ids = {"pvp_hud", "freelook", "motion_blur", "smooth_zoom",
			"no_fire", "no_hurt"};
		boolean[] hasCfg = {true, true, true, true, false, false};

		int cols = 2;
		int gap = 10;
		int cardW = (w - gap) / cols;
		int cardH = 68;
		int startY = y + 32;

		for(int i = 0; i < ids.length; i++)
		{
			int bx = x + (i % cols) * (cardW + gap);
			int by = startY + (i / cols) * (cardH + gap);
			if(!isIn(mx, my, bx, by, cardW, cardH))
				continue;

			if(hasCfg[i] && isIn(mx, my, bx + cardW - 64, by + 42, 52, 17))
			{
				configModId = ids[i];
				listeningBind = 0;
				return true;
			}

			HackList hax = WurstClient.INSTANCE.getHax();
			switch(ids[i])
			{
				case "pvp_hud" -> ShadowFeatherConfig.pvpHudEnabled =
					!ShadowFeatherConfig.pvpHudEnabled;
				case "freelook" -> ShadowFeatherConfig.freeLookEnabled =
					!ShadowFeatherConfig.freeLookEnabled;
				case "motion_blur" -> ShadowFeatherConfig.motionBlurEnabled =
					!ShadowFeatherConfig.motionBlurEnabled;
				case "smooth_zoom" -> ShadowFeatherConfig.smoothZoomEnabled =
					!ShadowFeatherConfig.smoothZoomEnabled;
				case "no_fire" -> {
					if(hax != null)
						hax.noFireOverlayHack
							.setEnabled(!hax.noFireOverlayHack.isEnabled());
				}
				case "no_hurt" -> {
					if(hax != null)
						hax.noHurtcamHack
							.setEnabled(!hax.noHurtcamHack.isEnabled());
				}
			}
			ShadowFeatherConfig.save();
			return true;
		}
		return false;
	}

	private boolean handleConfigClick(double mx, double my, int x, int y, int w)
	{
		if(isIn(mx, my, x, y, 64, 19))
		{
			configModId = null;
			listeningBind = 0;
			return true;
		}

		int ry = y + 30;
		int rowH = 26;
		int row = (int)((my - ry) / rowH);
		if(my < ry || row < 0 || !isIn(mx, my, x, ry + row * rowH, w, 22))
			return false;

		if("pvp_hud".equals(configModId))
		{
			switch(row)
			{
				case 0 -> ShadowFeatherConfig.showKeystrokes =
					!ShadowFeatherConfig.showKeystrokes;
				case 1 -> ShadowFeatherConfig.showTargetHud =
					!ShadowFeatherConfig.showTargetHud;
				case 2 -> ShadowFeatherConfig.showArmorHud =
					!ShadowFeatherConfig.showArmorHud;
				case 3 -> ShadowFeatherConfig.showPotions =
					!ShadowFeatherConfig.showPotions;
				case 4 -> ShadowFeatherConfig.showStats =
					!ShadowFeatherConfig.showStats;
				case 5 -> ShadowFeatherConfig.showCombatPills =
					!ShadowFeatherConfig.showCombatPills;
				case 6 -> ShadowFeatherConfig.showSprintPill =
					!ShadowFeatherConfig.showSprintPill;
				case 7 -> ShadowFeatherConfig.accentIndex =
					(ShadowFeatherConfig.accentIndex + 1)
						% ShadowFeatherConfig.ACCENT_PRESETS.length;
				case 8 -> {
					float o = ShadowFeatherConfig.hudOpacity + 0.15F;
					ShadowFeatherConfig.hudOpacity = o > 0.96F ? 0.35F : o;
				}
				default -> {
					return false;
				}
			}
		}else if("freelook".equals(configModId))
		{
			switch(row)
			{
				case 0 -> ShadowFeatherConfig.freeLookEnabled =
					!ShadowFeatherConfig.freeLookEnabled;
				case 1 -> {
					listeningBind = listeningBind == 1 ? 0 : 1;
					return true;
				}
				case 2 -> ShadowFeatherConfig.freeLookThirdPerson =
					!ShadowFeatherConfig.freeLookThirdPerson;
				case 3 -> ShadowFeatherConfig.freeLookSmoothReturn =
					!ShadowFeatherConfig.freeLookSmoothReturn;
				case 4 -> ShadowFeatherConfig.freeLookInvertPitch =
					!ShadowFeatherConfig.freeLookInvertPitch;
				default -> {
					return false;
				}
			}
		}else if("motion_blur".equals(configModId))
		{
			switch(row)
			{
				case 0 -> ShadowFeatherConfig.motionBlurEnabled =
					!ShadowFeatherConfig.motionBlurEnabled;
				case 1 -> {
					float s = ShadowFeatherConfig.motionBlurStrength + 0.15F;
					ShadowFeatherConfig.motionBlurStrength =
						s > 1.02F ? 0.25F : Math.min(1.0F, s);
				}
				case 2 -> {
					float sm =
						ShadowFeatherConfig.motionBlurSmoothness + 0.12F;
					ShadowFeatherConfig.motionBlurSmoothness =
						sm > 0.92F ? 0.35F : Math.min(0.90F, sm);
				}
				case 3 -> {
					float th = ShadowFeatherConfig.motionBlurThreshold + 0.6F;
					ShadowFeatherConfig.motionBlurThreshold =
						th > 4.2F ? 0.6F : th;
				}
				case 4 -> ShadowFeatherConfig.motionBlurRadialMove =
					!ShadowFeatherConfig.motionBlurRadialMove;
				default -> {
					return false;
				}
			}
		}else if("smooth_zoom".equals(configModId))
		{
			switch(row)
			{
				case 0 -> ShadowFeatherConfig.smoothZoomEnabled =
					!ShadowFeatherConfig.smoothZoomEnabled;
				case 1 -> {
					float sp = ShadowFeatherConfig.smoothZoomSpeed + 4.0F;
					ShadowFeatherConfig.smoothZoomSpeed =
						sp > 24.0F ? 6.0F : sp;
				}
				default -> {
					return false;
				}
			}
		}

		ShadowFeatherConfig.save();
		return true;
	}

	private boolean handlePerfClick(double mx, double my, int x, int y, int w)
	{
		int ry = y + 32;
		int rowH = 26;
		int row = (int)((my - ry) / rowH);
		if(my < ry || row < 0 || !isIn(mx, my, x, ry + row * rowH, w, 22))
			return false;

		switch(row)
		{
			case 0 -> ShadowFeatherConfig.optimizerEnabled =
				!ShadowFeatherConfig.optimizerEnabled;
			case 1 -> ShadowFeatherConfig.fpsProfile =
				(ShadowFeatherConfig.fpsProfile + 1) % 4;
			case 2 -> {
				ShadowFeatherConfig.smartEntityCulling =
					!ShadowFeatherConfig.smartEntityCulling;
				ShadowFeatherConfig.fpsProfile =
					ShadowFeatherConfig.PROFILE_CUSTOM;
			}
			case 3 -> {
				ShadowFeatherConfig.cullDroppedItems =
					!ShadowFeatherConfig.cullDroppedItems;
				ShadowFeatherConfig.fpsProfile =
					ShadowFeatherConfig.PROFILE_CUSTOM;
			}
			case 4 -> {
				ShadowFeatherConfig.pvpParticleLimiter =
					!ShadowFeatherConfig.pvpParticleLimiter;
				ShadowFeatherConfig.fpsProfile =
					ShadowFeatherConfig.PROFILE_CUSTOM;
			}
			case 5 -> {
				ShadowFeatherConfig.hideEntityShadows =
					!ShadowFeatherConfig.hideEntityShadows;
				ShadowFeatherConfig.fpsProfile =
					ShadowFeatherConfig.PROFILE_CUSTOM;
			}
			case 6 -> ShadowFeatherConfig.adaptiveFps =
				!ShadowFeatherConfig.adaptiveFps;
			case 7 -> ShadowFeatherConfig.menuSmokeAnimation =
				!ShadowFeatherConfig.menuSmokeAnimation;
			default -> {
				return false;
			}
		}
		ShadowFeatherConfig.save();
		return true;
	}

	private boolean handlePresetsClick(double mx, double my, int x, int y,
		int w)
	{
		int ry = y + 34;
		for(int i = 0; i < 4; i++)
		{
			int cy = ry + i * 56;
			if(isIn(mx, my, x, cy, w, 48))
			{
				ShadowFeatherRuntime.applyPreset(i);
				return true;
			}
		}
		return false;
	}

	@Override
	public boolean keyPressed(KeyEvent event)
	{
		if(listeningBind != 0)
		{
			int code = extractKeyCode(event);
			if(code > 0)
			{
				if(code != GLFW.GLFW_KEY_ESCAPE)
				{
					if(listeningBind == 1)
						ShadowFeatherConfig.freeLookKey = code;
					else if(listeningBind == 2)
						ShadowFeatherConfig.menuKey = code;
					ShadowFeatherConfig.save();
				}
				listeningBind = 0;
				return true;
			}
		}
		return super.keyPressed(event);
	}

	private static int extractKeyCode(KeyEvent event)
	{
		for(String name : new String[]{"key", "keyCode", "input"})
		{
			try
			{
				Method m = event.getClass().getMethod(name);
				Object v = m.invoke(event);
				if(v instanceof Integer i)
					return i;
			}catch(Throwable ignored)
			{
			}
		}
		return -1;
	}

	@Override
	public void onClose()
	{
		if(listeningBind != 0)
		{
			listeningBind = 0;
			return;
		}
		if(configModId != null)
		{
			configModId = null;
			return;
		}
		ShadowFeatherConfig.save();
		if(this.minecraft != null)
			this.minecraft.gui.setScreen(parent);
	}

	private void drawClean(GuiGraphicsExtractor g, String s, int x, int y,
		int col)
	{
		g.text(this.font, ShadowFonts.clean(s), x, y, col);
	}

	private void drawCleanCentered(GuiGraphicsExtractor g, String s, int x,
		int y, int w, int col)
	{
		int tw = textW(s);
		g.text(this.font, ShadowFonts.clean(s), x + (w - tw) / 2, y, col);
	}

	private int textW(String s)
	{
		return ShadowFonts.cleanWidth(this.font, s);
	}

	private String trim(String text, int maxW)
	{
		if(textW(text) <= maxW)
			return text;
		String out = text;
		while(out.length() > 3 && textW(out + "..") > maxW)
			out = out.substring(0, out.length() - 1);
		return out + "..";
	}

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

	private static boolean isIn(double mx, double my, int x, int y, int w,
		int h)
	{
		return mx >= x && mx <= x + w && my >= y && my <= y + h;
	}
}
