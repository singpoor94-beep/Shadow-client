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
import net.wurstclient.settings.EnumSetting;
import net.wurstclient.settings.SliderSetting;
import net.wurstclient.settings.SliderSetting.ValueDisplay;

@SearchTags({"pearl catch", "pearl wind", "mace pearl", "pearl combo"})
public final class PearlCatchHack extends Hack implements UpdateListener
{
	public enum Mode
	{
		INSTANT("Instant (1t)"),
		FAST("Fast (2t)"),
		LONG("Long (4t)");

		private final String label;

		Mode(String label)
		{
			this.label = label;
		}

		@Override
		public String toString()
		{
			return label;
		}
	}

	private final EnumSetting<Mode> mode = new EnumSetting<>("Mode",
		"Delay preset between throwing the Ender Pearl and the Wind Charge.",
		Mode.values(), Mode.FAST);

	private final SliderSetting extraDelayTicks = new SliderSetting(
		"Extra Delay", "Additional ticks added on top of the selected preset.",
		0, 0, 10, 1, ValueDisplay.INTEGER.withSuffix("t"));

	private int prevSlot = -1;
	private int stage;
	private int waitTicks;

	public PearlCatchHack()
	{
		super("PearlCatch");
		setCategory(Category.COMBAT);

		addSetting(mode);
		addSetting(extraDelayTicks);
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
		int pearlSlot = findItem(inv, Items.ENDER_PEARL);
		int windSlot = findItem(inv, Items.WIND_CHARGE);
		if(pearlSlot == -1 || windSlot == -1)
		{
			setEnabled(false);
			return;
		}

		prevSlot = inv.getSelectedSlot();
		inv.setSelectedSlot(pearlSlot);
		IMC.getGameMode().rightClickItem();

		int baseDelay = switch(mode.getSelected())
		{
			case INSTANT -> 1;
			case FAST -> 2;
			case LONG -> 4;
		};
		waitTicks = baseDelay + extraDelayTicks.getValueI();
		stage = 1;
		EVENTS.add(UpdateListener.class, this);
	}

	@Override
	protected void onDisable()
	{
		EVENTS.remove(UpdateListener.class, this);
		stage = 0;
	}

	@Override
	public void onUpdate()
	{
		if(MC.player == null || MC.gameMode == null)
		{
			setEnabled(false);
			return;
		}

		if(waitTicks-- > 0)
			return;

		Inventory inv = MC.player.getInventory();
		if(stage == 1)
		{
			int windSlot = findItem(inv, Items.WIND_CHARGE);
			if(windSlot != -1)
			{
				inv.setSelectedSlot(windSlot);
				IMC.getGameMode().rightClickItem();
			}
			stage = 2;
			waitTicks = 1;
			return;
		}

		if(prevSlot >= 0 && prevSlot <= 8)
			inv.setSelectedSlot(prevSlot);
		setEnabled(false);
	}

	private int findItem(Inventory inv, net.minecraft.world.item.Item item)
	{
		for(int i = 0; i <= 8; i++)
			if(inv.getItem(i).is(item))
				return i;
		return -1;
	}
}
