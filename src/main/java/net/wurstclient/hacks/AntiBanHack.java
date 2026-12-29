/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.hacks;

import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

import net.wurstclient.Category;
import net.wurstclient.SearchTags;
import net.wurstclient.WurstClient;
import net.wurstclient.events.UpdateListener;
import net.wurstclient.hack.Hack;
import net.wurstclient.settings.CheckboxSetting;
import net.wurstclient.settings.EnumSetting;
import net.wurstclient.settings.SliderSetting;
import net.wurstclient.settings.SliderSetting.ValueDisplay;
import net.wurstclient.util.ChatUtils;

@SearchTags({"anti ban", "antiban", "bypass", "anticheat", "grim", "vulcan",
	"polar"})
public final class AntiBanHack extends Hack implements UpdateListener
{
	public enum ProtectionMode
	{
		STRICT("Strict (Grim/Polar)"),
		BALANCED("Balanced (Vulcan/Matrix)"),
		RELAXED("Relaxed (NCP/Anarchy)");

		private final String name;

		ProtectionMode(String name)
		{
			this.name = name;
		}

		@Override
		public String toString()
		{
			return name;
		}
	}

	private static final Set<String> BLATANT_HACKS = Set.of("Flight",
		"CreativeFlight", "BoatFly", "Jetpack", "Glide", "HighJump", "NoClip",
		"SpeedHack", "Spider", "Step", "Timer", "Killaura", "MultiAura",
		"TPAura", "ClickAura", "MaceDMG", "ArrowDMG", "Kaboom", "Nuker",
		"SpeedNuker", "BunnyHop", "Derp", "HeadRoll", "Tired", "CrashChest",
		"ForceOP");

	private final EnumSetting<ProtectionMode> mode = new EnumSetting<>(
		"Protection Mode",
		"Controls anti-cheat safety limits across AimAssist, AutoMace, AutoElytra, and blatant module guards.",
		ProtectionMode.values(), ProtectionMode.STRICT);

	private final CheckboxSetting blockBlatantHacks = new CheckboxSetting(
		"Block Blatant Modules",
		"Automatically disables high-flag movement and combat modules while Strict Mode is active.",
		true);

	private final CheckboxSetting humanizedJitter = new CheckboxSetting(
		"Humanized Jitter",
		"Adds natural randomized millisecond delays to inventory swaps and attacks.",
		true);

	private final SliderSetting maxJitterMs = new SliderSetting("Max Jitter",
		"Maximum extra randomized delay added to timed actions.", 65, 0, 250, 5,
		ValueDisplay.INTEGER.withSuffix("ms"));

	private final SliderSetting minSwapTicks = new SliderSetting(
		"Min Swap Ticks",
		"Minimum ticks between equipping Elytra/items and sending follow-up action packets.",
		2, 0, 6, 1, ValueDisplay.INTEGER.withSuffix("t"));

	private final SliderSetting safeAimSpeed = new SliderSetting(
		"Safe Aim Speed",
		"Maximum rotation speed allowed while Strict or Balanced mode is enabled.",
		320, 60, 720, 10, ValueDisplay.DEGREES.withSuffix("/s"));

	private final SliderSetting safeReachCap = new SliderSetting(
		"Safe Reach Cap",
		"Maximum melee reach allowed while Strict or Balanced mode is enabled.",
		3.0, 2.8, 4.5, 0.05, ValueDisplay.DECIMAL);

	private final CheckboxSetting pauseInContainers = new CheckboxSetting(
		"Pause in Menus",
		"Blocks automated armor/item swaps and aim updates while a GUI screen is open.",
		true);

	public AntiBanHack()
	{
		super("AntiBan");
		setCategory(Category.OTHER);

		addSetting(mode);
		addSetting(blockBlatantHacks);
		addSetting(humanizedJitter);
		addSetting(maxJitterMs);
		addSetting(minSwapTicks);
		addSetting(safeAimSpeed);
		addSetting(safeReachCap);
		addSetting(pauseInContainers);
	}

	@Override
	protected void onEnable()
	{
		EVENTS.add(UpdateListener.class, this);
		enforceBlatantGuard();
	}

	@Override
	protected void onDisable()
	{
		EVENTS.remove(UpdateListener.class, this);
	}

	@Override
	public void onUpdate()
	{
		enforceBlatantGuard();
	}

	private void enforceBlatantGuard()
	{
		if(mode.getSelected() != ProtectionMode.STRICT
			|| !blockBlatantHacks.isChecked() || WURST.getHax() == null)
			return;

		for(Hack h : WURST.getHax().getAllHax())
		{
			if(h.isEnabled() && BLATANT_HACKS.contains(h.getName()))
			{
				h.setEnabled(false);
				ChatUtils.message(
					"[Shadow AntiBan] Blocked blatant module: " + h.getName());
			}
		}
	}

	private static AntiBanHack getInstance()
	{
		return WurstClient.INSTANCE.getHax() == null ? null
			: WurstClient.INSTANCE.getHax().antiBanHack;
	}

	public static boolean isStrict()
	{
		AntiBanHack h = getInstance();
		return h != null && h.isEnabled()
			&& h.mode.getSelected() == ProtectionMode.STRICT;
	}

	public static long getJitterMs()
	{
		AntiBanHack h = getInstance();
		if(h == null || !h.isEnabled() || !h.humanizedJitter.isChecked())
			return 0L;

		int max = h.maxJitterMs.getValueI();
		if(h.mode.getSelected() == ProtectionMode.RELAXED)
			max /= 2;
		if(max <= 0)
			return 0L;

		ThreadLocalRandom rng = ThreadLocalRandom.current();
		return (rng.nextInt(max + 1) + rng.nextInt(max + 1)) / 2L;
	}

	public static int getMinSwapTicks()
	{
		AntiBanHack h = getInstance();
		if(h == null || !h.isEnabled())
			return 0;

		return switch(h.mode.getSelected())
		{
			case STRICT -> h.minSwapTicks.getValueI();
			case BALANCED -> Math.max(1, h.minSwapTicks.getValueI() / 2);
			case RELAXED -> 0;
		};
	}

	public static double getSafeAimSpeed(double requested)
	{
		AntiBanHack h = getInstance();
		if(h == null || !h.isEnabled()
			|| h.mode.getSelected() == ProtectionMode.RELAXED)
			return requested;

		double cap = h.safeAimSpeed.getValue();
		if(h.mode.getSelected() == ProtectionMode.BALANCED)
			cap *= 1.35;

		return Math.min(requested, cap);
	}

	public static double getSafeReach(double requested)
	{
		AntiBanHack h = getInstance();
		if(h == null || !h.isEnabled()
			|| h.mode.getSelected() == ProtectionMode.RELAXED)
			return requested;

		double cap = h.safeReachCap.getValue();
		if(h.mode.getSelected() == ProtectionMode.BALANCED)
			cap = Math.max(cap, 3.2);

		return Math.min(requested, cap);
	}

	public static boolean shouldPauseInMenus()
	{
		AntiBanHack h = getInstance();
		return h != null && h.isEnabled() && h.pauseInContainers.isChecked();
	}
}
