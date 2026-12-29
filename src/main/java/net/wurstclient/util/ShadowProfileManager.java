/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.util;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.wurstclient.WurstClient;
import net.wurstclient.hack.Hack;
import net.wurstclient.util.json.JsonException;

public final class ShadowProfileManager
{
	public enum Preset
	{
		STRICT_PVP("Strict PvP"),
		MACE_DUELS("Mace Duels"),
		ELYTRA_SMP("Elytra SMP"),
		LEGIT_HITBOX("Legit Hitbox");

		private final String label;

		Preset(String label)
		{
			this.label = label;
		}

		@Override
		public String toString()
		{
			return label;
		}
	}

	private static final Gson GSON =
		new GsonBuilder().setPrettyPrinting().create();

	private static Path getProfilesDir() throws IOException
	{
		Path dir = WurstClient.INSTANCE.getWurstFolder()
			.resolve("shadow-profiles");
		Files.createDirectories(dir);
		return dir;
	}

	public static String sanitizeName(String raw)
	{
		if(raw == null)
			return "";
		return raw.trim().replaceAll("[^a-zA-Z0-9_-]", "");
	}

	public static void saveProfile(String rawName)
		throws IOException, JsonException
	{
		String name = sanitizeName(rawName);
		if(name.isEmpty())
			throw new IOException("Profile name is empty or invalid.");

		WurstClient wurst = WurstClient.INSTANCE;
		wurst.saveSettingsProfile("shadow-" + name + ".json");

		JsonObject root = new JsonObject();
		root.addProperty("name", name);
		root.addProperty("client", "Shadow Client " + WurstClient.VERSION);

		JsonArray enabled = new JsonArray();
		for(Hack h : wurst.getHax().getAllHax())
		{
			if(h.isEnabled() && !h.getName().equals("ShadowConfig"))
				enabled.add(h.getName());
		}
		root.add("enabledModules", enabled);

		Path file = getProfilesDir().resolve(name + ".modules.json");
		Files.writeString(file, GSON.toJson(root), StandardCharsets.UTF_8);
	}

	public static void loadProfile(String rawName)
		throws IOException, JsonException
	{
		String name = sanitizeName(rawName);
		if(name.isEmpty())
			throw new IOException("Profile name is empty or invalid.");

		WurstClient wurst = WurstClient.INSTANCE;
		Path file = getProfilesDir().resolve(name + ".modules.json");
		if(!Files.exists(file))
			throw new IOException("Profile '" + name + "' not found.");

		wurst.loadSettingsProfile("shadow-" + name + ".json");

		String json = Files.readString(file, StandardCharsets.UTF_8);
		JsonObject root = JsonParser.parseString(json).getAsJsonObject();
		Set<String> toEnable = new HashSet<>();
		if(root.has("enabledModules") && root.get("enabledModules").isJsonArray())
		{
			for(JsonElement el : root.getAsJsonArray("enabledModules"))
				toEnable.add(el.getAsString());
		}

		for(Hack h : wurst.getHax().getAllHax())
		{
			if(h.getName().equals("ShadowConfig"))
				continue;

			boolean shouldEnable = toEnable.contains(h.getName());
			if(h.isEnabled() != shouldEnable)
				h.setEnabled(shouldEnable);
		}
	}

	public static boolean deleteProfile(String rawName) throws IOException
	{
		String name = sanitizeName(rawName);
		if(name.isEmpty())
			return false;

		Path file = getProfilesDir().resolve(name + ".modules.json");
		return Files.deleteIfExists(file);
	}

	public static List<String> listProfiles() throws IOException
	{
		Path dir = getProfilesDir();
		List<String> names = new ArrayList<>();
		try(Stream<Path> stream = Files.list(dir))
		{
			stream.forEach(p -> {
				String f = p.getFileName().toString();
				if(f.endsWith(".modules.json"))
					names.add(f.substring(0, f.length() - ".modules.json".length()));
			});
		}
		Collections.sort(names);
		return names;
	}

	public static void applyPreset(Preset preset)
	{
		WurstClient wurst = WurstClient.INSTANCE;
		Set<String> enabled = switch(preset)
		{
			case STRICT_PVP -> Set.of("AntiBan", "AimAssist", "AutoMace",
				"AutoElytra", "ShadowOptimizer");
			case MACE_DUELS -> Set.of("AntiBan", "AimAssist", "AutoMace",
				"AutoElytra");
			case ELYTRA_SMP -> Set.of("AntiBan", "AutoElytra",
				"ShadowOptimizer");
			case LEGIT_HITBOX -> Set.of("AntiBan", "AimAssist",
				"ShadowOptimizer");
		};

		for(Hack h : wurst.getHax().getAllHax())
		{
			if(h.getName().equals("ShadowConfig")
				|| h.getName().equals("ClickGUI"))
				continue;

			boolean want = enabled.contains(h.getName());
			if(h.isEnabled() != want)
				h.setEnabled(want);
		}
	}
}
