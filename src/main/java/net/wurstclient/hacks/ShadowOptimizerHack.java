/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.hacks;

import net.wurstclient.Category;
import net.wurstclient.SearchTags;
import net.wurstclient.WurstClient;
import net.wurstclient.hack.Hack;
import net.wurstclient.settings.CheckboxSetting;
import net.wurstclient.settings.SliderSetting;
import net.wurstclient.settings.SliderSetting.ValueDisplay;

@SearchTags({"optimizer", "performance", "fps boost", "shadow perf", "lag"})
public final class ShadowOptimizerHack extends Hack
{
	private final CheckboxSetting adaptiveFps = new CheckboxSetting(
		"Adaptive FPS Guard",
		"Automatically reduces HUD smoke complexity when FPS drops below Target FPS.",
		true);

	private final SliderSetting targetFps = new SliderSetting("Target FPS",
		"FPS threshold used by Adaptive FPS Guard.", 60, 20, 144, 5,
		ValueDisplay.INTEGER.withSuffix(" FPS"));

	private final SliderSetting smokeDensity = new SliderSetting(
		"Smoke Density",
		"Controls Shadow Client watermark smoke particle density (0% disables smoke).",
		1.0, 0.0, 1.0, 0.1, ValueDisplay.PERCENTAGE);

	private final CheckboxSetting fastSmoke = new CheckboxSetting(
		"Fast Smoke Mode",
		"Renders lightweight single-pass smoke particles for maximum FPS.",
		false);

	private final CheckboxSetting visualBoost = new CheckboxSetting(
		"Visual FPS Boost",
		"Automatically enables NoFog and NoVignette while ShadowOptimizer is active.",
		false);

	public ShadowOptimizerHack()
	{
		super("ShadowOptimizer");
		setCategory(Category.OTHER);

		addSetting(adaptiveFps);
		addSetting(targetFps);
		addSetting(smokeDensity);
		addSetting(fastSmoke);
		addSetting(visualBoost);
	}

	@Override
	protected void onEnable()
	{
		if(visualBoost.isChecked())
		{
			setHackEnabledByName("NoFog", true);
			setHackEnabledByName("NoVignette", true);
		}
	}

	private static void setHackEnabledByName(String name, boolean state)
	{
		if(WURST.getHax() == null)
			return;

		for(Hack h : WURST.getHax().getAllHax())
		{
			if(h.getName().equalsIgnoreCase(name))
			{
				h.setEnabled(state);
				return;
			}
		}
	}

	private static ShadowOptimizerHack getInstance()
	{
		return WurstClient.INSTANCE.getHax() == null ? null
			: WurstClient.INSTANCE.getHax().shadowOptimizerHack;
	}

	public static int getEffectiveSmokeCount(int maxCount, float currentFps)
	{
		ShadowOptimizerHack h = getInstance();
		if(h == null || !h.isEnabled())
			return maxCount;

		double density = h.smokeDensity.getValue();
		if(density <= 0.0)
			return 0;

		int count = (int)Math.round(maxCount * density);
		if(h.adaptiveFps.isChecked())
		{
			float target = h.targetFps.getValueF();
			if(currentFps < target * 0.65F)
				count = Math.min(count, maxCount / 4);
			else if(currentFps < target * 0.90F)
				count = Math.min(count, maxCount / 2);
		}

		return Math.max(0, Math.min(maxCount, count));
	}

	public static boolean isFastSmoke(float currentFps)
	{
		ShadowOptimizerHack h = getInstance();
		if(h == null || !h.isEnabled())
			return false;

		if(h.fastSmoke.isChecked())
			return true;

		return h.adaptiveFps.isChecked()
			&& currentFps < h.targetFps.getValueF() * 0.85F;
	}
}
