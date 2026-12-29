/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.hacks;

import java.util.concurrent.ThreadLocalRandom;

import net.wurstclient.Category;
import net.wurstclient.SearchTags;
import net.wurstclient.WurstClient;
import net.wurstclient.hack.Hack;
import net.wurstclient.settings.CheckboxSetting;
import net.wurstclient.settings.SliderSetting;
import net.wurstclient.settings.SliderSetting.ValueDisplay;

@SearchTags({"anti ban", "antiban", "bypass", "anticheat", "grim", "vulcan",
	"polar"})
public final class AntiBanHack extends Hack
{
	private final CheckboxSetting strictMode = new CheckboxSetting(
		"Strict Mode",
		"Enforces server-safe swap tick delays, rotation speed caps, and reach caps for stricter anti-cheats.",
		true);

	private final CheckboxSetting humanizedJitter = new CheckboxSetting(
		"Humanized Jitter",
		"Adds small randomized millisecond delays to inventory swaps and automated actions.",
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
		"Maximum rotation speed allowed while Strict Mode is enabled.", 320, 60,
		720, 10, ValueDisplay.DEGREES.withSuffix("/s"));

	private final SliderSetting safeReachCap = new SliderSetting(
		"Safe Reach Cap",
		"Maximum melee reach allowed while Strict Mode is enabled.", 3.0, 2.8,
		4.5, 0.05, ValueDisplay.DECIMAL);

	private final CheckboxSetting pauseInContainers = new CheckboxSetting(
		"Pause in Menus",
		"Blocks automated armor/item swaps while a GUI screen is open.", true);

	private final CheckboxSetting forceVanillaBrand = new CheckboxSetting(
		"Hide Client Brand",
		"Keeps vanilla brand spoofing active when connected to servers.", true);

	public AntiBanHack()
	{
		super("AntiBan");
		setCategory(Category.OTHER);

		addSetting(strictMode);
		addSetting(humanizedJitter);
		addSetting(maxJitterMs);
		addSetting(minSwapTicks);
		addSetting(safeAimSpeed);
		addSetting(safeReachCap);
		addSetting(pauseInContainers);
		addSetting(forceVanillaBrand);
	}

	private static AntiBanHack getInstance()
	{
		return WurstClient.INSTANCE.getHax() == null ? null
			: WurstClient.INSTANCE.getHax().antiBanHack;
	}

	public static boolean isStrict()
	{
		AntiBanHack h = getInstance();
		return h != null && h.isEnabled() && h.strictMode.isChecked();
	}

	public static long getJitterMs()
	{
		AntiBanHack h = getInstance();
		if(h == null || !h.isEnabled() || !h.humanizedJitter.isChecked())
			return 0L;

		int max = h.maxJitterMs.getValueI();
		if(max <= 0)
			return 0L;

		// Triangular distribution feels more natural than flat uniform random
		ThreadLocalRandom rng = ThreadLocalRandom.current();
		return (rng.nextInt(max + 1) + rng.nextInt(max + 1)) / 2L;
	}

	public static int getMinSwapTicks()
	{
		AntiBanHack h = getInstance();
		if(h == null || !h.isEnabled() || !h.strictMode.isChecked())
			return 0;

		return h.minSwapTicks.getValueI();
	}

	public static double getSafeAimSpeed(double requested)
	{
		AntiBanHack h = getInstance();
		if(h == null || !h.isEnabled() || !h.strictMode.isChecked())
			return requested;

		return Math.min(requested, h.safeAimSpeed.getValue());
	}

	public static double getSafeReach(double requested)
	{
		AntiBanHack h = getInstance();
		if(h == null || !h.isEnabled() || !h.strictMode.isChecked())
			return requested;

		return Math.min(requested, h.safeReachCap.getValue());
	}

	public static boolean shouldPauseInMenus()
	{
		AntiBanHack h = getInstance();
		return h != null && h.isEnabled() && h.pauseInContainers.isChecked();
	}

	public static boolean shouldForceVanillaBrand()
	{
		AntiBanHack h = getInstance();
		return h != null && h.isEnabled() && h.forceVanillaBrand.isChecked();
	}
}
