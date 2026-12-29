/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.hacks;

import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.player.Inventory;
import net.wurstclient.Category;
import net.wurstclient.SearchTags;
import net.wurstclient.events.UpdateListener;
import net.wurstclient.hack.Hack;
import net.wurstclient.settings.CheckboxSetting;
import net.wurstclient.settings.SliderSetting;
import net.wurstclient.settings.SliderSetting.ValueDisplay;

@SearchTags({"spear lunge", "spear", "lunge", "spear boost"})
public final class SpearLungeHack extends Hack implements UpdateListener
{
	private final SliderSetting repeatDelayTicks = new SliderSetting(
		"Repeat Delay", "Ticks between lunge/jab inputs while enabled.", 6, 1,
		20, 1, ValueDisplay.INTEGER.withSuffix("t"));

	private final CheckboxSetting autoSwapSpear = new CheckboxSetting(
		"Auto Swap Spear", "Automatically selects a hotbar Spear.", true);

	private final CheckboxSetting swapBack = new CheckboxSetting("Swap Back",
		"Restores your previous hotbar slot when disabled.", true);

	private int prevSlot = -1;
	private int cooldownTicks;

	public SpearLungeHack()
	{
		super("SpearLunge");
		setCategory(Category.COMBAT);

		addSetting(repeatDelayTicks);
		addSetting(autoSwapSpear);
		addSetting(swapBack);
	}

	@Override
	protected void onEnable()
	{
		prevSlot = MC.player == null ? -1
			: MC.player.getInventory().getSelectedSlot();
		cooldownTicks = 0;
		EVENTS.add(UpdateListener.class, this);
	}

	@Override
	protected void onDisable()
	{
		EVENTS.remove(UpdateListener.class, this);
		if(swapBack.isChecked() && MC.player != null && prevSlot >= 0
			&& prevSlot <= 8)
			MC.player.getInventory().setSelectedSlot(prevSlot);
		prevSlot = -1;
	}

	@Override
	public void onUpdate()
	{
		if(MC.player == null || MC.gameMode == null)
			return;

		if(cooldownTicks > 0)
		{
			cooldownTicks--;
			return;
		}

		Inventory inv = MC.player.getInventory();
		int spearSlot = findSpear(inv);
		if(spearSlot == -1)
			return;

		if(autoSwapSpear.isChecked() && inv.getSelectedSlot() != spearSlot)
			inv.setSelectedSlot(spearSlot);

		if(inv.getItem(inv.getSelectedSlot()).is(ItemTags.SPEARS))
		{
			IMC.getGameMode().rightClickItem();
			cooldownTicks = repeatDelayTicks.getValueI();
		}
	}

	private int findSpear(Inventory inv)
	{
		for(int i = 0; i <= 8; i++)
			if(inv.getItem(i).is(ItemTags.SPEARS))
				return i;
		return -1;
	}
}
