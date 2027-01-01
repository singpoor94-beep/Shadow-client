package net.wurstclient.shadow;

import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.lang.reflect.RecordComponent;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.function.Supplier;

import com.mojang.blaze3d.platform.NativeImage;

import java.util.UUID;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;

public final class ShadowCosmeticsManager
{
	public record SkinEntry(String id, String name, Identifier texture,
		boolean custom, boolean defaultSlim)
	{
	}

	public record CapeEntry(String id, String name, Identifier[] frames)
	{
	}

	public static final int CAPE_FRAME_COUNT = 10;

	private static final Path CONFIG_DIR = Path.of("config", "shadow-client");
	private static final Path CUSTOM_SKINS_DIR = CONFIG_DIR.resolve("skins");
	private static final Path CONFIG_FILE =
		CONFIG_DIR.resolve("cosmetics.properties");

	private static final List<SkinEntry> INBUILT_SKINS = List.of(
		inbuiltSkin("obsidian_shadow", "Obsidian Shadow", false),
		inbuiltSkin("silver_monarch", "Silver Monarch", false),
		inbuiltSkin("ghost_assassin", "Ghost Assassin", true),
		inbuiltSkin("dark_hoodie", "Dark Hoodie", false),
		inbuiltSkin("void_knight", "Void Knight", false),
		inbuiltSkin("crimson_glitch", "Crimson Glitch", true),
		inbuiltSkin("frost_stalker", "Frost Stalker", false),
		inbuiltSkin("neon_phantom", "Neon Phantom", true),
		inbuiltSkin("white_reaper", "White Reaper", false),
		inbuiltSkin("eclipse_warrior", "Eclipse Warrior", false),
		inbuiltSkin("shadow_pro", "Shadow Pro", true),
		inbuiltSkin("cyber_samurai", "Cyber Samurai", false));

	private static final List<CapeEntry> CAPES = List.of(
		cape("shadow_smoke", "Shadow Smoke"),
		cape("shadow_emblem_pro", "Shadow Emblem Pro"),
		cape("obsidian_flame", "Obsidian Flame"),
		cape("crimson_pulse", "Crimson Pulse"),
		cape("blood_moon", "Blood Moon"),
		cape("void_portal", "Void Portal"),
		cape("glitch_static", "Glitch Static"),
		cape("silver_lightning", "Silver Lightning"),
		cape("galaxy_starfield", "Galaxy Starfield"),
		cape("matrix_rain", "Matrix Rain"),
		cape("cyber_grid", "Cyber Grid"),
		cape("frost_aura", "Frost Aura"),
		cape("solar_eclipse", "Solar Eclipse"),
		cape("phantom_mist", "Phantom Mist"),
		cape("dragon_scales", "Dragon Scales"),
		cape("dark_angel", "Dark Angel"),
		cape("emerald_venom", "Emerald Venom"),
		cape("monochrome_wave", "Monochrome Wave"),
		cape("blue_plasma", "Blue Plasma"),
		cape("pure_matte_black", "Pure Matte Black"));

	private static final List<SkinEntry> customSkins = new ArrayList<>();
	private static final Map<String, Identifier> registeredCustomTextures =
		new HashMap<>();

	private static boolean initialized;
	private static String selectedSkinId = "obsidian_shadow";
	private static boolean useCustomSkin = true;
	private static boolean slimArms = false;

	private static String selectedCapeId = "shadow_smoke";
	private static boolean useCape = true;
	private static boolean wavyPhysics = true;
	private static boolean matchElytra = true;
	private static float waveStrength = 1.0F;
	private static float animationSpeed = 1.0F;

	// Lightweight per-frame cache so PlayerSkin override allocates zero objects
	private static PlayerSkin lastOriginalSkin;
	private static Identifier lastAppliedSkinTex;
	private static Identifier lastAppliedCapeTex;
	private static boolean lastAppliedSlim;
	private static boolean lastAppliedElytra;
	private static PlayerSkin cachedResultSkin;

	private ShadowCosmeticsManager()
	{
	}

	private static SkinEntry inbuiltSkin(String id, String name,
		boolean defaultSlim)
	{
		Identifier tex = Identifier.fromNamespaceAndPath("wurst",
			"textures/shadow/skins/" + id + ".png");
		return new SkinEntry(id, name, tex, false, defaultSlim);
	}

	private static CapeEntry cape(String id, String name)
	{
		Identifier[] frames = new Identifier[CAPE_FRAME_COUNT];
		for(int i = 0; i < CAPE_FRAME_COUNT; i++)
		{
			frames[i] = Identifier.fromNamespaceAndPath("wurst",
				"textures/shadow/capes/" + id + "_f" + i + ".png");
		}
		return new CapeEntry(id, name, frames);
	}

	public static void ensureInitialized()
	{
		if(initialized)
			return;
		initialized = true;
		loadConfig();
		reloadCustomSkins();
	}

	public static Path getCustomSkinsDir()
	{
		try
		{
			Files.createDirectories(CUSTOM_SKINS_DIR);
		}catch(Exception ignored)
		{
		}
		return CUSTOM_SKINS_DIR;
	}

	public static List<SkinEntry> getAllSkins()
	{
		ensureInitialized();
		List<SkinEntry> all = new ArrayList<>(INBUILT_SKINS.size() + customSkins.size());
		all.addAll(INBUILT_SKINS);
		all.addAll(customSkins);
		return all;
	}

	public static List<CapeEntry> getAllCapes()
	{
		ensureInitialized();
		return CAPES;
	}

	public static boolean isUsingCustomSkin()
	{
		ensureInitialized();
		return useCustomSkin && getActiveSkinTexture() != null;
	}

	public static String getSelectedSkinId()
	{
		ensureInitialized();
		return selectedSkinId;
	}

	public static boolean isSlimArms()
	{
		ensureInitialized();
		return slimArms;
	}

	public static void setSlimArms(boolean slim)
	{
		ensureInitialized();
		slimArms = slim;
		invalidateSkinCache();
		saveConfig();
	}

	public static void selectSkin(String id)
	{
		ensureInitialized();
		if(id == null || id.isEmpty())
		{
			useCustomSkin = false;
			selectedSkinId = "";
		}else
		{
			useCustomSkin = true;
			selectedSkinId = id;
			for(SkinEntry e : getAllSkins())
			{
				if(e.id().equals(id) && !e.custom())
				{
					slimArms = e.defaultSlim();
					break;
				}
			}
		}
		invalidateSkinCache();
		saveConfig();
	}

	public static Identifier getActiveSkinTexture()
	{
		ensureInitialized();
		if(!useCustomSkin || selectedSkinId == null || selectedSkinId.isEmpty())
			return null;

		for(SkinEntry e : INBUILT_SKINS)
			if(e.id().equals(selectedSkinId))
				return e.texture();

		for(SkinEntry e : customSkins)
			if(e.id().equals(selectedSkinId))
				return e.texture();

		return null;
	}

	public static String getSelectedCapeId()
	{
		ensureInitialized();
		return selectedCapeId;
	}

	public static boolean isCapeEnabled()
	{
		ensureInitialized();
		return useCape && selectedCapeId != null && !selectedCapeId.isEmpty();
	}

	public static void selectCape(String id)
	{
		ensureInitialized();
		if(id == null || id.isEmpty())
		{
			useCape = false;
			selectedCapeId = "";
		}else
		{
			useCape = true;
			selectedCapeId = id;
			ensureCapeModelPartEnabled();
		}
		invalidateSkinCache();
		saveConfig();
	}

	public static boolean isWavyPhysics()
	{
		ensureInitialized();
		return wavyPhysics;
	}

	public static void setWavyPhysics(boolean wavy)
	{
		ensureInitialized();
		wavyPhysics = wavy;
		saveConfig();
	}

	public static boolean isMatchElytra()
	{
		ensureInitialized();
		return matchElytra;
	}

	public static void setMatchElytra(boolean match)
	{
		ensureInitialized();
		matchElytra = match;
		invalidateSkinCache();
		saveConfig();
	}

	public static float getWaveStrength()
	{
		ensureInitialized();
		return waveStrength;
	}

	public static void cycleWaveStrength()
	{
		ensureInitialized();
		if(waveStrength < 0.6F)
			waveStrength = 1.0F;
		else if(waveStrength < 1.3F)
			waveStrength = 1.6F;
		else
			waveStrength = 0.5F;
		saveConfig();
	}

	public static float getAnimationSpeed()
	{
		ensureInitialized();
		return animationSpeed;
	}

	public static void cycleAnimationSpeed()
	{
		ensureInitialized();
		if(animationSpeed < 0.7F)
			animationSpeed = 1.0F;
		else if(animationSpeed < 1.3F)
			animationSpeed = 1.75F;
		else if(animationSpeed < 2.2F)
			animationSpeed = 2.5F;
		else
			animationSpeed = 0.5F;
		saveConfig();
	}

	public static int getCurrentCapeFrameIndex()
	{
		double msPerFrame = 120.0 / Math.max(0.25, animationSpeed);
		return (int)((System.currentTimeMillis() / msPerFrame)
			% CAPE_FRAME_COUNT);
	}

	public static CapeEntry getActiveCapeEntry()
	{
		ensureInitialized();
		if(!isCapeEnabled())
			return null;
		for(CapeEntry c : CAPES)
			if(c.id().equals(selectedCapeId))
				return c;
		return null;
	}

	public static Identifier getActiveCapeFrameTexture()
	{
		CapeEntry entry = getActiveCapeEntry();
		if(entry == null)
			return null;
		return entry.frames()[getCurrentCapeFrameIndex()];
	}

	public static String importSkinFile(Path sourcePng)
	{
		ensureInitialized();
		if(sourcePng == null || !Files.isRegularFile(sourcePng))
			return "File not found.";

		try(InputStream in = Files.newInputStream(sourcePng);
			NativeImage img = NativeImage.read(in))
		{
			int w = img.getWidth();
			int h = img.getHeight();
			if(w != 64 || (h != 64 && h != 32))
				return "Invalid skin size (" + w + "x" + h
					+ "). Need 64x64 or 64x32 PNG.";
		}catch(Exception e)
		{
			return "Could not read PNG file.";
		}

		try
		{
			Files.createDirectories(CUSTOM_SKINS_DIR);
			String rawName = sourcePng.getFileName().toString();
			String base = rawName.replaceAll("(?i)\\.png$", "")
				.replaceAll("[^a-zA-Z0-9_-]", "_");
			if(base.isEmpty())
				base = "custom_skin";
			Path dest = CUSTOM_SKINS_DIR.resolve(base + ".png");
			Files.copy(sourcePng, dest, StandardCopyOption.REPLACE_EXISTING);

			String id = "custom_" + base.toLowerCase();
			Identifier tex = registerPngTexture(id, dest);
			if(tex == null)
				return "Failed to register skin texture.";

			reloadCustomSkins();
			selectSkin(id);
			return "OK: Imported " + base;
		}catch(Exception e)
		{
			return "Import error: " + e.getMessage();
		}
	}

	public static void reloadCustomSkins()
	{
		customSkins.clear();
		try
		{
			Files.createDirectories(CUSTOM_SKINS_DIR);
			try(var stream = Files.list(CUSTOM_SKINS_DIR))
			{
				List<Path> pngs = stream
					.filter(p -> Files.isRegularFile(p)
						&& p.getFileName().toString().toLowerCase()
							.endsWith(".png"))
					.sorted().toList();

				for(Path p : pngs)
				{
					String raw = p.getFileName().toString();
					String label = raw.replaceAll("(?i)\\.png$", "");
					String safe = label.replaceAll("[^a-zA-Z0-9_-]", "_")
						.toLowerCase();
					String id = "custom_" + safe;
					Identifier tex = registerPngTexture(id, p);
					if(tex != null)
						customSkins
							.add(new SkinEntry(id, label, tex, true, false));
				}
			}
		}catch(Exception ignored)
		{
		}
	}

	private static Identifier registerPngTexture(String id, Path file)
	{
		Minecraft mc = Minecraft.getInstance();
		if(mc == null || mc.getTextureManager() == null)
			return null;

		String safePath = "shadow_custom_skin_"
			+ id.replaceAll("[^a-z0-9_/-]", "_");
		Identifier texId = Identifier.fromNamespaceAndPath("wurst", safePath);

		try(InputStream in = Files.newInputStream(file))
		{
			NativeImage image = NativeImage.read(in);
			Object dynTex = createDynamicTexture(safePath, image);
			if(dynTex == null)
			{
				image.close();
				return null;
			}
			if(!registerTextureReflective(mc.getTextureManager(), texId, dynTex))
				return null;

			registeredCustomTextures.put(id, texId);
			return texId;
		}catch(Throwable ignored)
		{
			return registeredCustomTextures.get(id);
		}
	}

	private static Object createDynamicTexture(String label, NativeImage image)
	{
		try
		{
			Class<?> dynCls = Class.forName(
				"net.minecraft.client.renderer.texture.DynamicTexture");
			for(Constructor<?> c : dynCls.getConstructors())
			{
				Class<?>[] t = c.getParameterTypes();
				if(t.length == 2 && Supplier.class.isAssignableFrom(t[0])
					&& NativeImage.class.isAssignableFrom(t[1]))
				{
					Supplier<String> sup = () -> label;
					return c.newInstance(sup, image);
				}
			}
			for(Constructor<?> c : dynCls.getConstructors())
			{
				Class<?>[] t = c.getParameterTypes();
				if(t.length == 1 && NativeImage.class.isAssignableFrom(t[0]))
					return c.newInstance(image);
			}
		}catch(Throwable ignored)
		{
		}
		return null;
	}

	private static boolean registerTextureReflective(Object textureManager,
		Identifier id, Object abstractTexture)
	{
		try
		{
			for(Method m : textureManager.getClass().getMethods())
			{
				if(!m.getName().equals("register"))
					continue;
				Class<?>[] t = m.getParameterTypes();
				if(t.length == 2 && t[0].isInstance(id)
					&& t[1].isInstance(abstractTexture))
				{
					m.invoke(textureManager, id, abstractTexture);
					return true;
				}
			}
		}catch(Throwable ignored)
		{
		}
		return false;
	}

	public static PlayerSkin applyToPlayerSkin(PlayerSkin original)
	{
		if(original == null)
			return null;

		ensureInitialized();

		Identifier skinTex = getActiveSkinTexture();
		Identifier capeTex = getActiveCapeFrameTexture();
		if(skinTex == null && capeTex == null)
			return original;

		if(original == lastOriginalSkin && equalsId(skinTex, lastAppliedSkinTex)
			&& equalsId(capeTex, lastAppliedCapeTex)
			&& slimArms == lastAppliedSlim && matchElytra == lastAppliedElytra
			&& cachedResultSkin != null)
		{
			return cachedResultSkin;
		}

		try
		{
			PlayerSkin built =
				buildModifiedPlayerSkin(original, skinTex, capeTex);
			if(built != null)
			{
				lastOriginalSkin = original;
				lastAppliedSkinTex = skinTex;
				lastAppliedCapeTex = capeTex;
				lastAppliedSlim = slimArms;
				lastAppliedElytra = matchElytra;
				cachedResultSkin = built;
				return built;
			}
		}catch(Throwable ignored)
		{
		}
		return original;
	}

	private static PlayerSkin buildModifiedPlayerSkin(PlayerSkin original,
		Identifier skinTex, Identifier capeTex) throws Exception
	{
		Class<?> skinCls = original.getClass();
		Object origBody = invokeNoArg(original, "body");
		Object origCape = invokeNoArg(original, "cape");
		Object origElytra = invokeNoArg(original, "elytra");
		Object origModel = invokeNoArg(original, "model");
		Object origSecure = invokeNoArg(original, "secure");

		if(origBody == null)
			return original;

		Object newBody = skinTex != null
			? wrapTextureAsset(origBody, skinTex) : origBody;
		Object newCape = capeTex != null
			? wrapTextureAsset(origBody, capeTex) : origCape;
		Object newElytra = (capeTex != null && matchElytra)
			? wrapTextureAsset(origBody, capeTex) : origElytra;
		Object newModel = skinTex != null
			? resolveModelType(slimArms, origModel) : origModel;
		boolean secure = origSecure instanceof Boolean b ? b : true;

		// Build via PlayerSkin record canonical constructor
		for(Constructor<?> ctor : skinCls.getDeclaredConstructors())
		{
			Class<?>[] types = ctor.getParameterTypes();
			if(types.length < 4)
				continue;

			Object[] args = new Object[types.length];
			int assetIndex = 0;
			boolean matched = true;

			for(int i = 0; i < types.length; i++)
			{
				Class<?> t = types[i];
				if(t == boolean.class || t == Boolean.class)
				{
					args[i] = secure;
				}else if(t == PlayerModelType.class
					|| (origModel != null && t.isInstance(origModel)))
				{
					args[i] = newModel;
				}else if(t.isInstance(origBody) || t.isInstance(newBody))
				{
					args[i] = switch(assetIndex++)
					{
						case 0 -> newBody;
						case 1 -> newCape;
						default -> newElytra;
					};
				}else
				{
					matched = false;
					break;
				}
			}

			if(matched)
			{
				ctor.setAccessible(true);
				return (PlayerSkin)ctor.newInstance(args);
			}
		}

		// Fallback via record component names if constructor types differed
		RecordComponent[] comps = skinCls.getRecordComponents();
		if(comps != null && comps.length > 0)
		{
			Class<?>[] paramTypes = Arrays.stream(comps)
				.map(RecordComponent::getType).toArray(Class<?>[]::new);
			Constructor<?> ctor = skinCls.getDeclaredConstructor(paramTypes);
			ctor.setAccessible(true);
			Object[] args = new Object[comps.length];
			for(int i = 0; i < comps.length; i++)
			{
				String n = comps[i].getName().toLowerCase();
				if(n.contains("body") || n.contains("texture"))
					args[i] = newBody;
				else if(n.contains("cape"))
					args[i] = newCape;
				else if(n.contains("elytra"))
					args[i] = newElytra;
				else if(n.contains("model"))
					args[i] = newModel;
				else if(n.contains("secure"))
					args[i] = secure;
				else
					args[i] = comps[i].getAccessor().invoke(original);
			}
			return (PlayerSkin)ctor.newInstance(args);
		}
		return original;
	}

	private static Class<?> cachedResourceTextureClass;

	private static void ensureCapeModelPartEnabled()
	{
		try
		{
			Minecraft mc = Minecraft.getInstance();
			if(mc == null || mc.options == null)
				return;
			Class<?> partCls = Class.forName(
				"net.minecraft.world.entity.player.PlayerModelPart");
			Object capePart = null;
			for(Object c : partCls.getEnumConstants())
			{
				if(c.toString().equalsIgnoreCase("CAPE"))
				{
					capePart = c;
					break;
				}
			}
			if(capePart == null)
				return;
			for(Method m : mc.options.getClass().getMethods())
			{
				Class<?>[] t = m.getParameterTypes();
				if(m.getName().toLowerCase().contains("modelpart")
					&& t.length == 2 && t[0] == partCls
					&& (t[1] == boolean.class || t[1] == Boolean.class))
				{
					m.invoke(mc.options, capePart, Boolean.TRUE);
					break;
				}
			}
		}catch(Throwable ignored)
		{
		}
	}

	private static Class<?> resolveResourceTextureClass(Object fallbackAsset)
	{
		if(cachedResourceTextureClass != null)
			return cachedResourceTextureClass;
		try
		{
			PlayerSkin def = DefaultPlayerSkin.get(
				UUID.nameUUIDFromBytes("ShadowClient".getBytes()));
			Object defBody = invokeNoArg(def, "body");
			if(defBody != null)
			{
				cachedResourceTextureClass = defBody.getClass();
				return cachedResourceTextureClass;
			}
		}catch(Throwable ignored)
		{
		}
		return fallbackAsset.getClass();
	}

	private static Object wrapTextureAsset(Object templateAsset,
		Identifier texturePath) throws Exception
	{
		Class<?> cls = resolveResourceTextureClass(templateAsset);

		// Prefer (Identifier id, Identifier texturePath) so exact path is preserved
		for(Constructor<?> c : cls.getDeclaredConstructors())
		{
			Class<?>[] t = c.getParameterTypes();
			if(t.length == 2 && t[0] == Identifier.class
				&& t[1] == Identifier.class)
			{
				c.setAccessible(true);
				return c.newInstance(texturePath, texturePath);
			}
		}

		// Fallback: single-arg (Identifier)
		for(Constructor<?> c : cls.getDeclaredConstructors())
		{
			Class<?>[] t = c.getParameterTypes();
			if(t.length == 1 && t[0] == Identifier.class)
			{
				c.setAccessible(true);
				return c.newInstance(texturePath);
			}
		}

		// Dynamic interface proxy fallback
		Class<?>[] ifaces = cls.getInterfaces();
		if(ifaces.length > 0)
		{
			return Proxy.newProxyInstance(cls.getClassLoader(), ifaces,
				(proxy, method, args) -> {
					if(method.getReturnType() == Identifier.class)
						return texturePath;
					if(method.getName().equals("toString"))
						return texturePath.toString();
					if(method.getName().equals("hashCode"))
						return texturePath.hashCode();
					if(method.getName().equals("equals") && args != null
						&& args.length == 1)
						return proxy == args[0];
					return null;
				});
		}

		return templateAsset;
	}

	private static Object resolveModelType(boolean slim, Object fallback)
	{
		try
		{
			PlayerModelType[] vals = PlayerModelType.values();
			for(PlayerModelType v : vals)
			{
				String n = v.name().toLowerCase();
				if(slim && n.contains("slim"))
					return v;
				if(!slim && (n.contains("wide") || n.contains("classic")
					|| n.contains("default")))
					return v;
			}
			if(vals.length > 0)
				return vals[0];
		}catch(Throwable ignored)
		{
		}
		return fallback;
	}

	private static Object invokeNoArg(Object target, String name)
	{
		try
		{
			Method m = target.getClass().getMethod(name);
			return m.invoke(target);
		}catch(Throwable ignored)
		{
			return null;
		}
	}

	private static boolean equalsId(Identifier a, Identifier b)
	{
		return a == null ? b == null : a.equals(b);
	}

	private static void invalidateSkinCache()
	{
		lastOriginalSkin = null;
		cachedResultSkin = null;
	}

	private static void loadConfig()
	{
		if(!Files.isRegularFile(CONFIG_FILE))
			return;
		Properties props = new Properties();
		try(InputStream in = Files.newInputStream(CONFIG_FILE))
		{
			props.load(in);
			selectedSkinId =
				props.getProperty("selectedSkinId", "obsidian_shadow");
			useCustomSkin =
				Boolean.parseBoolean(props.getProperty("useCustomSkin", "true"));
			slimArms =
				Boolean.parseBoolean(props.getProperty("slimArms", "false"));
			selectedCapeId =
				props.getProperty("selectedCapeId", "shadow_smoke");
			useCape =
				Boolean.parseBoolean(props.getProperty("useCape", "true"));
			wavyPhysics =
				Boolean.parseBoolean(props.getProperty("wavyPhysics", "true"));
			matchElytra =
				Boolean.parseBoolean(props.getProperty("matchElytra", "true"));
			waveStrength = Float
				.parseFloat(props.getProperty("waveStrength", "1.0"));
			animationSpeed = Float
				.parseFloat(props.getProperty("animationSpeed", "1.0"));
		}catch(Exception ignored)
		{
		}
	}

	private static void saveConfig()
	{
		try
		{
			Files.createDirectories(CONFIG_DIR);
			Properties props = new Properties();
			props.setProperty("selectedSkinId",
				selectedSkinId == null ? "" : selectedSkinId);
			props.setProperty("useCustomSkin", Boolean.toString(useCustomSkin));
			props.setProperty("slimArms", Boolean.toString(slimArms));
			props.setProperty("selectedCapeId",
				selectedCapeId == null ? "" : selectedCapeId);
			props.setProperty("useCape", Boolean.toString(useCape));
			props.setProperty("wavyPhysics", Boolean.toString(wavyPhysics));
			props.setProperty("matchElytra", Boolean.toString(matchElytra));
			props.setProperty("waveStrength", Float.toString(waveStrength));
			props.setProperty("animationSpeed", Float.toString(animationSpeed));
			try(OutputStream out = Files.newOutputStream(CONFIG_FILE))
			{
				props.store(out, "Shadow Client v2.0.0 Cosmetics");
			}
		}catch(Exception ignored)
		{
		}
	}

	public static List<Path> getQuickImportRoots()
	{
		List<Path> roots = new ArrayList<>();
		List<Path> candidates = List.of(
			Path.of("/storage/emulated/0/DCIM"),
			Path.of("/storage/emulated/0/Pictures"),
			Path.of("/storage/emulated/0/Download"),
			getCustomSkinsDir(),
			Path.of(System.getProperty("user.home", "."), "Downloads"),
			Path.of(System.getProperty("user.home", "."), "Pictures"));

		for(Path p : candidates)
		{
			if(Files.isDirectory(p) && !roots.contains(p))
				roots.add(p);
		}
		if(roots.isEmpty())
			roots.add(getCustomSkinsDir());
		return Collections.unmodifiableList(roots);
	}
}
