/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.hacks;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.wurstclient.Category;
import net.wurstclient.SearchTags;
import net.wurstclient.events.UpdateListener;
import net.wurstclient.hack.Hack;
import net.wurstclient.mixinterface.IKeyMapping;
import net.wurstclient.settings.CheckboxSetting;
import net.wurstclient.settings.SliderSetting;
import net.wurstclient.settings.SliderSetting.ValueDisplay;
import net.wurstclient.util.ItemUtils;

@SearchTags({"pre pot", "prepot", "buff", "auto buff", "potions", "strength",
	"speed", "fire resistance"})
public final class PrePotHack extends Hack implements UpdateListener
{
	private final CheckboxSetting useStrength = new CheckboxSetting("Strength",
		"Use Strength potions when missing or below the minimum duration.",
		true);

	private final CheckboxSetting useSpeed = new CheckboxSetting("Speed",
		"Use Speed potions when missing or below the minimum duration.", true);

	private final CheckboxSetting useFireRes = new CheckboxSetting(
		"Fire Resistance",
		"Use Fire Resistance potions when missing or below the minimum duration.",
		true);

	private final SliderSetting minDurationSec = new SliderSetting(
		"Min Duration",
		"Skips any potion whose active effect still has more than this many seconds left.",
		20, 5, 120, 5, ValueDisplay.INTEGER.withSuffix("s"));

	private final SliderSetting throwDelayTicks = new SliderSetting(
		"Throw Delay", "Ticks to wait between throwing splash potions.", 2, 1,
		10, 1, ValueDisplay.INTEGER.withSuffix("t"));

	private final CheckboxSetting lookDownSplash = new CheckboxSetting(
		"Look Down (Splash)",
		"Pitches straight down when throwing splash potions so they hit immediately.",
		true);

	private final CheckboxSetting restorePitch = new CheckboxSetting(
		"Restore Pitch", "Restores your previous look pitch after potting.",
		true);

	private final CheckboxSetting allowDrinkables = new CheckboxSetting(
		"Allow Drinkables",
		"Also drinks normal potions if no splash potion for that effect is in your hotbar.",
		true);

	private final List<Holder<MobEffect>> queue = new ArrayList<>();
	private int prevSlot = -1;
	private float prevPitch;
	private boolean pitchedDown;
	private int waitTicks;
	private Holder<MobEffect> drinkingEffect;
	private int drinkTicks;

	public PrePotHack()
	{
		super("PrePot");
		setCategory(Category.COMBAT);

		addSetting(useStrength);
		addSetting(useSpeed);
		addSetting(useFireRes);
		addSetting(minDurationSec);
		addSetting(throwDelayTicks);
		addSetting(lookDownSplash);
		addSetting(restorePitch);
		addSetting(allowDrinkables);
	}

	@Override
	protected void onEnable()
	{
		if(MC.player == null || MC.gameMode == null)
		{
			setEnabled(false);
			return;
		}

		queue.clear();
		int minTicks = minDurationSec.getValueI() * 20;
		Inventory inv = MC.player.getInventory();

		addIfNeeded(inv, useStrength.isChecked(), MobEffects.STRENGTH,
			minTicks);
		addIfNeeded(inv, useSpeed.isChecked(), MobEffects.SPEED, minTicks);
		addIfNeeded(inv, useFireRes.isChecked(), MobEffects.FIRE_RESISTANCE,
			minTicks);

		if(queue.isEmpty())
		{
			setEnabled(false);
			return;
		}

		prevSlot = inv.getSelectedSlot();
		prevPitch = MC.player.getXRot();
		pitchedDown = false;
		waitTicks = 0;
		drinkingEffect = null;
		drinkTicks = 0;
		EVENTS.add(UpdateListener.class, this);
	}

	@Override
	protected void onDisable()
	{
		EVENTS.remove(UpdateListener.class, this);
		if(drinkingEffect != null)
		{
			IKeyMapping.get(MC.options.keyUse).resetDownState();
			drinkingEffect = null;
		}
		if(MC.player != null)
		{
			if(prevSlot >= 0 && prevSlot <= 8)
				MC.player.getInventory().setSelectedSlot(prevSlot);
			if(pitchedDown && restorePitch.isChecked())
				MC.player.setXRot(prevPitch);
		}
		queue.clear();
		prevSlot = -1;
		pitchedDown = false;
	}

	@Override
	public void onUpdate()
	{
		if(MC.player == null || MC.gameMode == null)
		{
			setEnabled(false);
			return;
		}

		int minTicks = minDurationSec.getValueI() * 20;
		Inventory inv = MC.player.getInventory();

		if(drinkingEffect != null)
		{
			drinkTicks++;
			if(hasEnoughDuration(drinkingEffect, minTicks) || drinkTicks > 40)
			{
				IKeyMapping.get(MC.options.keyUse).resetDownState();
				drinkingEffect = null;
				drinkTicks = 0;
				waitTicks = 1;
				return;
			}
			MC.options.keyUse.setDown(true);
			return;
		}

		if(waitTicks-- > 0)
			return;

		while(!queue.isEmpty())
		{
			Holder<MobEffect> next = queue.remove(0);
			if(hasEnoughDuration(next, minTicks))
				continue;

			int splashSlot = findPotion(inv, Items.SPLASH_POTION, next);
			if(splashSlot != -1)
			{
				if(lookDownSplash.isChecked())
				{
					MC.player.setXRot(90.0F);
					pitchedDown = true;
				}
				inv.setSelectedSlot(splashSlot);
				IMC.getGameMode().rightClickItem();
				waitTicks = Math.max(1, throwDelayTicks.getValueI());
				return;
			}

			if(allowDrinkables.isChecked())
			{
				int drinkSlot = findPotion(inv, Items.POTION, next);
				if(drinkSlot != -1)
				{
					if(pitchedDown && restorePitch.isChecked())
					{
						MC.player.setXRot(prevPitch);
						pitchedDown = false;
					}
					inv.setSelectedSlot(drinkSlot);
					MC.options.keyUse.setDown(true);
					drinkingEffect = next;
					drinkTicks = 0;
					return;
				}
			}
		}

		setEnabled(false);
	}

	private void addIfNeeded(Inventory inv, boolean enabled,
		Holder<MobEffect> effect, int minTicks)
	{
		if(!enabled || hasEnoughDuration(effect, minTicks))
			return;

		if(findPotion(inv, Items.SPLASH_POTION, effect) != -1
			|| (allowDrinkables.isChecked()
				&& findPotion(inv, Items.POTION, effect) != -1))
			queue.add(effect);
	}

	private boolean hasEnoughDuration(Holder<MobEffect> effect, int minTicks)
	{
		if(MC.player == null)
			return true;
		MobEffectInstance inst = MC.player.getEffect(effect);
		if(inst == null)
			return false;
		int dur = inst.getDuration();
		return dur < 0 || dur > minTicks;
	}

	private int findPotion(Inventory inv, Item potionItem,
		Holder<MobEffect> effect)
	{
		for(int i = 0; i <= 8; i++)
		{
			ItemStack stack = inv.getItem(i);
			if(stack.is(potionItem) && ItemUtils.hasEffect(stack, effect))
				return i;
		}
		return -1;
	}
}
