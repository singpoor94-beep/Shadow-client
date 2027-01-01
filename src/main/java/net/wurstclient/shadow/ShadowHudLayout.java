package net.wurstclient.shadow;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;

public final class ShadowHudLayout
{
	public static final String W_KEYSTROKES = "keystrokes";
	public static final String W_TARGET = "target";
	public static final String W_ARMOR = "armor";
	public static final String W_POTIONS = "potions";
	public static final String W_STATS = "stats";
	public static final String W_COMBAT = "combat";
	public static final String W_SPRINT = "sprint";

	public static final String[] ALL_WIDGETS = {W_KEYSTROKES, W_TARGET,
		W_ARMOR, W_POTIONS, W_STATS, W_COMBAT, W_SPRINT};

	private static final Path CONFIG_DIR = Path.of("config", "shadow-client");
	private static final Path HUD_FILE = CONFIG_DIR.resolve("hud.properties");

	private static final Map<String, float[]> pos = new LinkedHashMap<>();
	private static boolean loaded;
	private static float hudScale = 1.0F;

	private ShadowHudLayout()
	{
	}

	public static void ensureLoaded()
	{
		if(loaded)
			return;
		loaded = true;
		resetDefaults(false);
		load();
	}

	public static void resetDefaults(boolean saveNow)
	{
		pos.clear();
		pos.put(W_KEYSTROKES, new float[]{0.02F, 0.04F});
		pos.put(W_STATS, new float[]{0.02F, 0.28F});
		pos.put(W_COMBAT, new float[]{0.02F, 0.36F});
		pos.put(W_SPRINT, new float[]{0.02F, 0.44F});
		pos.put(W_TARGET, new float[]{0.56F, 0.54F});
		pos.put(W_ARMOR, new float[]{0.76F, 0.78F});
		pos.put(W_POTIONS, new float[]{0.76F, 0.04F});
		hudScale = 1.0F;
		if(saveNow)
			save();
	}

	public static int getX(String id, int screenW, int widgetW)
	{
		ensureLoaded();
		float nx = pos.getOrDefault(id, new float[]{0.02F, 0.04F})[0];
		int max = Math.max(0, screenW - widgetW);
		return Math.max(0, Math.min(max, Math.round(nx * max)));
	}

	public static int getY(String id, int screenH, int widgetH)
	{
		ensureLoaded();
		float ny = pos.getOrDefault(id, new float[]{0.02F, 0.04F})[1];
		int max = Math.max(0, screenH - widgetH);
		return Math.max(0, Math.min(max, Math.round(ny * max)));
	}

	public static void setPixelPos(String id, int x, int y, int screenW,
		int screenH, int widgetW, int widgetH)
	{
		ensureLoaded();
		int maxX = Math.max(1, screenW - widgetW);
		int maxY = Math.max(1, screenH - widgetH);
		float nx = Math.max(0.0F, Math.min(1.0F, x / (float)maxX));
		float ny = Math.max(0.0F, Math.min(1.0F, y / (float)maxY));
		pos.put(id, new float[]{nx, ny});
	}

	public static float getScale()
	{
		ensureLoaded();
		return hudScale;
	}

	public static void cycleScale()
	{
		ensureLoaded();
		if(hudScale < 0.9F)
			hudScale = 1.0F;
		else if(hudScale < 1.15F)
			hudScale = 1.2F;
		else
			hudScale = 0.85F;
		save();
	}

	public static String getLabel(String id)
	{
		return switch(id)
		{
			case W_KEYSTROKES -> "Keystrokes + CPS";
			case W_TARGET -> "Target HUD";
			case W_ARMOR -> "Armor & Totems";
			case W_POTIONS -> "Potion Status";
			case W_STATS -> "FPS / Ping";
			case W_COMBAT -> "Combo / Reach";
			case W_SPRINT -> "ToggleSprint";
			default -> id;
		};
	}

	public static void load()
	{
		if(!Files.isRegularFile(HUD_FILE))
			return;
		Properties p = new Properties();
		try(InputStream in = Files.newInputStream(HUD_FILE))
		{
			p.load(in);
			hudScale = Float.parseFloat(p.getProperty("scale", "1.0"));
			for(String id : ALL_WIDGETS)
			{
				String sx = p.getProperty(id + ".x");
				String sy = p.getProperty(id + ".y");
				if(sx != null && sy != null)
				{
					float nx = Math.max(0.0F,
						Math.min(1.0F, Float.parseFloat(sx)));
					float ny = Math.max(0.0F,
						Math.min(1.0F, Float.parseFloat(sy)));
					pos.put(id, new float[]{nx, ny});
				}
			}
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
			p.setProperty("scale", Float.toString(hudScale));
			for(var e : pos.entrySet())
			{
				p.setProperty(e.getKey() + ".x", Float.toString(e.getValue()[0]));
				p.setProperty(e.getKey() + ".y", Float.toString(e.getValue()[1]));
			}
			try(OutputStream out = Files.newOutputStream(HUD_FILE))
			{
				p.store(out, "Shadow Client v2.0.0 HUD Layout");
			}
		}catch(Exception ignored)
		{
		}
	}
}
