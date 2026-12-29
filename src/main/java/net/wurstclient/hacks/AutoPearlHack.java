/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.hacks;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Items;
import net.wurstclient.Category;
import net.wurstclient.SearchTags;
import net.wurstclient.events.UpdateListener;
import net.wurstclient.hack.Hack;
import net.wurstclient.settings.SliderSetting;
import net.wurstclient.settings.SliderSetting.ValueDisplay;

@SearchTags({"auto pearl", "ender pearl", "pearl throw", "pearl"})
public final class AutoPearlHack extends Hack implements UpdateListener
{
	private final SliderSetting swapBackDelayTicks = new SliderSetting(
		"Swap-Back Delay",
		"Ticks to wait after throwing an Ender Pearl before returning to your previous slot.",
		1, 0, 5, 1, ValueDisplay.INTEGER.withSuffix("t"));

	private int prevSlot = -1;
	private int waitTicks;
	private boolean active;

	public AutoPearlHack()
	{
		super("AutoPearl");
		setCategory(Category.COMBAT);

		addSetting(swapBackDelayTicks);
	}

	@Override
	protected void onEnable()
	{
		if(MC.player == null || MC.gameMode == null)
		{
			setEnabled(false);
			return;
		}

		Inventory inv = MC.player.getInventory();
		int slot = findPearl(inv);
		if(slot == -1)
		{
			setEnabled(false);
			return;
		}

		prevSlot = inv.getSelectedSlot();
		inv.setSelectedSlot(slot);
		IMC.getGameMode().rightClickItem();
		waitTicks = Math.max(0, swapBackDelayTicks.getValueI());
		active = true;
		EVENTS.add(UpdateListener.class, this);
	}

	@Override
	protected void onDisable()
	{
		EVENTS.remove(UpdateListener.class, this);
		active = false;
	}

	@Override
	public void onUpdate()
	{
		if(!active || MC.player == null)
		{
			setEnabled(false);
			return;
		}

		if(waitTicks-- > 0)
			return;

		if(prevSlot >= 0 && prevSlot <= 8)
			MC.player.getInventory().setSelectedSlot(prevSlot);

		setEnabled(false);
	}

	private int findPearl(Inventory inv)
	{
		for(int i = 0; i <= 8; i++)
			if(inv.getItem(i).is(Items.ENDER_PEARL))
				return i;
		return -1;
	}
}
