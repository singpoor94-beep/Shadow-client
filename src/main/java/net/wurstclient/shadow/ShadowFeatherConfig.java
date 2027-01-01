package net.wurstclient.shadow;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

import org.lwjgl.glfw.GLFW;

public final class ShadowFeatherConfig
{
	public static final int PROFILE_MAX_FPS = 0;
	public static final int PROFILE_BALANCED = 1;
	public static final int PROFILE_CLEAN = 2;
	public static final int PROFILE_CUSTOM = 3;

	public static final int[] ACCENT_PRESETS = {0xEEF2FA, 0x72C4FF, 0xFF5A6E,
		0xA97BFF, 0x56E8A6, 0xF5C242};
	public static final String[] ACCENT_NAMES = {"Silver White", "Ice Blue",
		"Crimson", "Void Violet", "Emerald", "Solar Gold"};

	private static final Path CONFIG_DIR = Path.of("config", "shadow-client");
	private static final Path CONFIG_FILE =
		CONFIG_DIR.resolve("feather.properties");

	private static boolean loaded;

	// Hub Menu Key (default Right Shift = 344)
	public static int menuKey = GLFW.GLFW_KEY_RIGHT_SHIFT;

	// PvP HUD
	public static boolean pvpHudEnabled = true;
	public static boolean showKeystrokes = true;
	public static boolean showTargetHud = true;
	public static boolean showArmorHud = true;
	public static boolean showPotions = true;
	public static boolean showStats = true;
	public static boolean showCombatPills = true;
	public static boolean showSprintPill = true;
	public static boolean dimOnElytraHud = true;
	public static int accentIndex = 0;
	public static float hudOpacity = 0.80F;

	// FreeLook (Hold-to-Look in FIRST PERSON by default, no forced third person)
	public static boolean freeLookEnabled = true;
	public static int freeLookKey = GLFW.GLFW_KEY_LEFT_ALT;
	public static boolean freeLookThirdPerson = false;
	public static boolean freeLookInvertPitch = false;
	public static boolean freeLookSmoothReturn = true;

	// Smooth Zoom
	public static boolean smoothZoomEnabled = true;
	public static float smoothZoomSpeed = 12.0F;

	// GPU Smooth Motion Blur
	public static boolean motionBlurEnabled = true;
	public static float motionBlurStrength = 0.55F; // 0.15 .. 1.00
	public static float motionBlurSmoothness = 0.72F; // 0.25 .. 0.92
	public static float motionBlurThreshold = 1.6F; // 0.4 .. 5.0 deg/frame
	public static boolean motionBlurRadialMove = true;

	// ShadowOptimizer v2 (FPS & Anti-Lag Engine)
	public static boolean optimizerEnabled = true;
	public static int fpsProfile = PROFILE_MAX_FPS;
	public static boolean smartEntityCulling = true;
	public static int entityCullDistance = 48;
	public static int pvpSafePlayerRadius = 20;
	public static boolean cullDroppedItems = true;
	public static int itemCullDistance = 18;
	public static boolean pvpParticleLimiter = true;
	public static boolean hideEntityShadows = true;
	public static boolean adaptiveFps = true;
	public static int targetFps = 60;
	public static boolean menuSmokeAnimation = true;
	public static float smokeDensity = 0.85F;

	private ShadowFeatherConfig()
	{
	}

	public static void ensureLoaded()
	{
		if(loaded)
			return;
		loaded = true;
		load();
	}

	public static int getAccentRgb()
	{
		ensureLoaded();
		int idx = Math.max(0, Math.min(ACCENT_PRESETS.length - 1, accentIndex));
		return ACCENT_PRESETS[idx];
	}

	public static String getAccentName()
	{
		ensureLoaded();
		int idx = Math.max(0, Math.min(ACCENT_NAMES.length - 1, accentIndex));
		return ACCENT_NAMES[idx];
	}

	public static String getProfileName()
	{
		ensureLoaded();
		return switch(fpsProfile)
		{
			case PROFILE_MAX_FPS -> "Max FPS (PvP)";
			case PROFILE_BALANCED -> "Balanced";
			case PROFILE_CLEAN -> "Clean Visuals";
			default -> "Custom";
		};
	}

	public static String keyName(int key)
	{
		if(key <= 0)
			return "NONE";
		return switch(key)
		{
			case GLFW.GLFW_KEY_LEFT_ALT -> "L-ALT";
			case GLFW.GLFW_KEY_RIGHT_ALT -> "R-ALT";
			case GLFW.GLFW_KEY_LEFT_SHIFT -> "L-SHIFT";
			case GLFW.GLFW_KEY_RIGHT_SHIFT -> "R-SHIFT";
			case GLFW.GLFW_KEY_LEFT_CONTROL -> "L-CTRL";
			case GLFW.GLFW_KEY_RIGHT_CONTROL -> "R-CTRL";
			case GLFW.GLFW_KEY_TAB -> "TAB";
			case GLFW.GLFW_KEY_CAPS_LOCK -> "CAPS";
			case GLFW.GLFW_KEY_GRAVE_ACCENT -> "GRAVE";
			case GLFW.GLFW_KEY_SPACE -> "SPACE";
			default -> {
				if(key >= GLFW.GLFW_KEY_A && key <= GLFW.GLFW_KEY_Z)
					yield String.valueOf((char)('A' + (key - GLFW.GLFW_KEY_A)));
				if(key >= GLFW.GLFW_KEY_0 && key <= GLFW.GLFW_KEY_9)
					yield String.valueOf((char)('0' + (key - GLFW.GLFW_KEY_0)));
				if(key >= GLFW.GLFW_KEY_F1 && key <= GLFW.GLFW_KEY_F12)
					yield "F" + (1 + (key - GLFW.GLFW_KEY_F1));
				String n = GLFW.glfwGetKeyName(key, 0);
				yield n != null && !n.isEmpty() ? n.toUpperCase()
					: ("KEY " + key);
			}
		};
	}

	public static void load()
	{
		if(!Files.isRegularFile(CONFIG_FILE))
			return;
		Properties p = new Properties();
		try(InputStream in = Files.newInputStream(CONFIG_FILE))
		{
			p.load(in);
			menuKey = getInt(p, "menuKey", menuKey);
			pvpHudEnabled = getBool(p, "pvpHudEnabled", pvpHudEnabled);
			showKeystrokes = getBool(p, "showKeystrokes", showKeystrokes);
			showTargetHud = getBool(p, "showTargetHud", showTargetHud);
			showArmorHud = getBool(p, "showArmorHud", showArmorHud);
			showPotions = getBool(p, "showPotions", showPotions);
			showStats = getBool(p, "showStats", showStats);
			showCombatPills = getBool(p, "showCombatPills", showCombatPills);
			showSprintPill = getBool(p, "showSprintPill", showSprintPill);
			dimOnElytraHud = getBool(p, "dimOnElytraHud", dimOnElytraHud);
			accentIndex = getInt(p, "accentIndex", accentIndex);
			hudOpacity = getFloat(p, "hudOpacity", hudOpacity);

			freeLookEnabled = getBool(p, "freeLookEnabled", freeLookEnabled);
			freeLookKey = getInt(p, "freeLookKey", freeLookKey);
			freeLookThirdPerson =
				getBool(p, "freeLookThirdPerson", freeLookThirdPerson);
			freeLookInvertPitch =
				getBool(p, "freeLookInvertPitch", freeLookInvertPitch);
			freeLookSmoothReturn =
				getBool(p, "freeLookSmoothReturn", freeLookSmoothReturn);

			smoothZoomEnabled =
				getBool(p, "smoothZoomEnabled", smoothZoomEnabled);
			smoothZoomSpeed = getFloat(p, "smoothZoomSpeed", smoothZoomSpeed);

			motionBlurEnabled =
				getBool(p, "motionBlurEnabled", motionBlurEnabled);
			motionBlurStrength =
				getFloat(p, "motionBlurStrength", motionBlurStrength);
			motionBlurSmoothness =
				getFloat(p, "motionBlurSmoothness", motionBlurSmoothness);
			motionBlurThreshold =
				getFloat(p, "motionBlurThreshold", motionBlurThreshold);
			motionBlurRadialMove =
				getBool(p, "motionBlurRadialMove", motionBlurRadialMove);

			optimizerEnabled = getBool(p, "optimizerEnabled", optimizerEnabled);
			fpsProfile = getInt(p, "fpsProfile", fpsProfile);
			smartEntityCulling =
				getBool(p, "smartEntityCulling", smartEntityCulling);
			entityCullDistance =
				getInt(p, "entityCullDistance", entityCullDistance);
			pvpSafePlayerRadius =
				getInt(p, "pvpSafePlayerRadius", pvpSafePlayerRadius);
			cullDroppedItems = getBool(p, "cullDroppedItems", cullDroppedItems);
			itemCullDistance = getInt(p, "itemCullDistance", itemCullDistance);
			pvpParticleLimiter =
				getBool(p, "pvpParticleLimiter", pvpParticleLimiter);
			hideEntityShadows =
				getBool(p, "hideEntityShadows", hideEntityShadows);
			adaptiveFps = getBool(p, "adaptiveFps", adaptiveFps);
			targetFps = getInt(p, "targetFps", targetFps);
			menuSmokeAnimation =
				getBool(p, "menuSmokeAnimation", menuSmokeAnimation);
			smokeDensity = getFloat(p, "smokeDensity", smokeDensity);
		}catch(Exception ignored)
		{
		}
	}

	public static void save()
	{
		try
		{
			Files.createDirectories(CONFIG_DIR);
			Properties p = new Properties();
			p.setProperty("menuKey", Integer.toString(menuKey));
			p.setProperty("pvpHudEnabled", Boolean.toString(pvpHudEnabled));
			p.setProperty("showKeystrokes", Boolean.toString(showKeystrokes));
			p.setProperty("showTargetHud", Boolean.toString(showTargetHud));
			p.setProperty("showArmorHud", Boolean.toString(showArmorHud));
			p.setProperty("showPotions", Boolean.toString(showPotions));
			p.setProperty("showStats", Boolean.toString(showStats));
			p.setProperty("showCombatPills", Boolean.toString(showCombatPills));
			p.setProperty("showSprintPill", Boolean.toString(showSprintPill));
			p.setProperty("dimOnElytraHud", Boolean.toString(dimOnElytraHud));
			p.setProperty("accentIndex", Integer.toString(accentIndex));
			p.setProperty("hudOpacity", Float.toString(hudOpacity));

			p.setProperty("freeLookEnabled", Boolean.toString(freeLookEnabled));
			p.setProperty("freeLookKey", Integer.toString(freeLookKey));
			p.setProperty("freeLookThirdPerson",
				Boolean.toString(freeLookThirdPerson));
			p.setProperty("freeLookInvertPitch",
				Boolean.toString(freeLookInvertPitch));
			p.setProperty("freeLookSmoothReturn",
				Boolean.toString(freeLookSmoothReturn));

			p.setProperty("smoothZoomEnabled",
				Boolean.toString(smoothZoomEnabled));
			p.setProperty("smoothZoomSpeed", Float.toString(smoothZoomSpeed));

			p.setProperty("motionBlurEnabled",
				Boolean.toString(motionBlurEnabled));
			p.setProperty("motionBlurStrength",
				Float.toString(motionBlurStrength));
			p.setProperty("motionBlurSmoothness",
				Float.toString(motionBlurSmoothness));
			p.setProperty("motionBlurThreshold",
				Float.toString(motionBlurThreshold));
			p.setProperty("motionBlurRadialMove",
				Boolean.toString(motionBlurRadialMove));

			p.setProperty("optimizerEnabled",
				Boolean.toString(optimizerEnabled));
			p.setProperty("fpsProfile", Integer.toString(fpsProfile));
			p.setProperty("smartEntityCulling",
				Boolean.toString(smartEntityCulling));
			p.setProperty("entityCullDistance",
				Integer.toString(entityCullDistance));
			p.setProperty("pvpSafePlayerRadius",
				Integer.toString(pvpSafePlayerRadius));
			p.setProperty("cullDroppedItems",
				Boolean.toString(cullDroppedItems));
			p.setProperty("itemCullDistance",
				Integer.toString(itemCullDistance));
			p.setProperty("pvpParticleLimiter",
				Boolean.toString(pvpParticleLimiter));
			p.setProperty("hideEntityShadows",
				Boolean.toString(hideEntityShadows));
			p.setProperty("adaptiveFps", Boolean.toString(adaptiveFps));
			p.setProperty("targetFps", Integer.toString(targetFps));
			p.setProperty("menuSmokeAnimation",
				Boolean.toString(menuSmokeAnimation));
			p.setProperty("smokeDensity", Float.toString(smokeDensity));

			try(OutputStream out = Files.newOutputStream(CONFIG_FILE))
			{
				p.store(out, "Shadow Client v2.0.0 Feather Hub Config");
			}
		}catch(Exception ignored)
		{
		}
	}

	private static boolean getBool(Properties p, String k, boolean def)
	{
		String v = p.getProperty(k);
		return v == null ? def : Boolean.parseBoolean(v);
	}

	private static int getInt(Properties p, String k, int def)
	{
		try
		{
			String v = p.getProperty(k);
			return v == null ? def : Integer.parseInt(v);
		}catch(Exception e)
		{
			return def;
		}
	}

	private static float getFloat(Properties p, String k, float def)
	{
		try
		{
			String v = p.getProperty(k);
			return v == null ? def : Float.parseFloat(v);
		}catch(Exception e)
		{
			return def;
		}
	}
}
