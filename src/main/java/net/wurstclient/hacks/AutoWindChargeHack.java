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
import net.wurstclient.settings.CheckboxSetting;
import net.wurstclient.settings.SliderSetting;
import net.wurstclient.settings.SliderSetting.ValueDisplay;

@SearchTags({"auto wind charge", "wind charge", "windcharge", "wc"})
public final class AutoWindChargeHack extends Hack implements UpdateListener
{
	private final CheckboxSetting lookDown = new CheckboxSetting("Look Down",
		"Temporarily pitches down before throwing for instant wind-charge jumps.",
		false);

	private final SliderSetting swapBackDelayTicks = new SliderSetting(
		"Swap-Back Delay",
		"Ticks to wait after using Wind Charge before returning to your previous slot.",
		1, 0, 5, 1, ValueDisplay.INTEGER.withSuffix("t"));

	private final CheckboxSetting restorePitch = new CheckboxSetting(
		"Restore Pitch", "Restores your previous pitch after throwing.", true);

	private int prevSlot = -1;
	private float prevPitch;
	private int waitTicks;
	private boolean active;

	public AutoWindChargeHack()
	{
		super("AutoWindCharge");
		setCategory(Category.COMBAT);

		addSetting(lookDown);
		addSetting(swapBackDelayTicks);
		addSetting(restorePitch);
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
		int slot = findWindCharge(inv);
		if(slot == -1)
		{
			setEnabled(false);
			return;
		}

		prevSlot = inv.getSelectedSlot();
		prevPitch = MC.player.getXRot();
		if(lookDown.isChecked())
			MC.player.setXRot(90.0F);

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
		if(lookDown.isChecked() && restorePitch.isChecked())
			MC.player.setXRot(prevPitch);

		setEnabled(false);
	}

	private int findWindCharge(Inventory inv)
	{
		for(int i = 0; i <= 8; i++)
			if(inv.getItem(i).is(Items.WIND_CHARGE))
				return i;
		return -1;
	}
}
