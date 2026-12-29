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
import net.wurstclient.mixinterface.IKeyMapping;
import net.wurstclient.settings.CheckboxSetting;
import net.wurstclient.settings.EnumSetting;
import net.wurstclient.settings.SliderSetting;
import net.wurstclient.settings.SliderSetting.ValueDisplay;

@SearchTags({"spear lunge", "spear", "lunge", "spear boost", "spear jab"})
public final class SpearLungeHack extends Hack implements UpdateListener
{
	public enum Mode
	{
		ONE_CLICK("One-Click"),
		REPEAT("Repeat");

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
		"One-Click fires one fast Spear jab lunge and swaps back. Repeat keeps lunging while toggled on.",
		Mode.values(), Mode.ONE_CLICK);

	private final SliderSetting swapBackDelayTicks = new SliderSetting(
		"Swap-Back Delay",
		"Ticks to wait after the jab lunge before returning to your previous slot.",
		2, 1, 6, 1, ValueDisplay.INTEGER.withSuffix("t"));

	private final SliderSetting repeatDelayTicks = new SliderSetting(
		"Repeat Delay", "Ticks between lunges when Mode is set to Repeat.", 6,
		1, 20, 1, ValueDisplay.INTEGER.withSuffix("t"));

	private final CheckboxSetting autoSwapSpear = new CheckboxSetting(
		"Auto Swap Spear", "Automatically selects a hotbar Spear.", true);

	private final CheckboxSetting swapBack = new CheckboxSetting("Swap Back",
		"Restores your previous hotbar slot after lunging.", true);

	private int prevSlot = -1;
	private int stage;
	private int waitTicks;

	public SpearLungeHack()
	{
		super("SpearLunge");
		setCategory(Category.COMBAT);

		addSetting(mode);
		addSetting(swapBackDelayTicks);
		addSetting(repeatDelayTicks);
		addSetting(autoSwapSpear);
		addSetting(swapBack);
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
		int spearSlot = findSpear(inv);
		if(spearSlot == -1)
		{
			setEnabled(false);
			return;
		}

		prevSlot = inv.getSelectedSlot();
		if(autoSwapSpear.isChecked())
			inv.setSelectedSlot(spearSlot);

		if(!inv.getItem(inv.getSelectedSlot()).is(ItemTags.SPEARS))
		{
			setEnabled(false);
			return;
		}

		IKeyMapping.get(MC.options.keyAttack).simulatePress(true);
		stage = 1;
		waitTicks = 0;
		EVENTS.add(UpdateListener.class, this);
	}

	@Override
	protected void onDisable()
	{
		EVENTS.remove(UpdateListener.class, this);
		IKeyMapping.get(MC.options.keyAttack).simulatePress(false);
		IKeyMapping.get(MC.options.keyAttack).resetDownState();
		if(mode.getSelected() == Mode.REPEAT && swapBack.isChecked()
			&& MC.player != null && prevSlot >= 0 && prevSlot <= 8)
			MC.player.getInventory().setSelectedSlot(prevSlot);
		prevSlot = -1;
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

		if(mode.getSelected() == Mode.ONE_CLICK)
		{
			if(stage == 1)
			{
				IKeyMapping.get(MC.options.keyAttack).simulatePress(false);
				IKeyMapping.get(MC.options.keyAttack).resetDownState();
				stage = 2;
				waitTicks = Math.max(0, swapBackDelayTicks.getValueI() - 1);
				if(waitTicks == 0)
					finishOneClick();
				return;
			}

			if(stage == 2)
			{
				if(waitTicks-- > 0)
					return;
				finishOneClick();
			}
			return;
		}

		// Repeat mode
		if(stage == 1)
		{
			IKeyMapping.get(MC.options.keyAttack).simulatePress(false);
			IKeyMapping.get(MC.options.keyAttack).resetDownState();
			stage = 0;
			waitTicks = Math.max(1, repeatDelayTicks.getValueI());
			return;
		}

		if(waitTicks-- > 0)
			return;

		Inventory inv = MC.player.getInventory();
		int spearSlot = findSpear(inv);
		if(spearSlot == -1)
			return;

		if(autoSwapSpear.isChecked() && inv.getSelectedSlot() != spearSlot)
			inv.setSelectedSlot(spearSlot);

		if(inv.getItem(inv.getSelectedSlot()).is(ItemTags.SPEARS))
		{
			IKeyMapping.get(MC.options.keyAttack).simulatePress(true);
			stage = 1;
		}
	}

	private void finishOneClick()
	{
		if(swapBack.isChecked() && MC.player != null && prevSlot >= 0
			&& prevSlot <= 8)
			MC.player.getInventory().setSelectedSlot(prevSlot);
		setEnabled(false);
	}

	private int findSpear(Inventory inv)
	{
		for(int i = 0; i <= 8; i++)
			if(inv.getItem(i).is(ItemTags.SPEARS))
				return i;
		return -1;
	}
}
