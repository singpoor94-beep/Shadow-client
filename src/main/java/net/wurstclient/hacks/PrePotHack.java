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
import net.wurstclient.util.InventoryUtils;
import net.wurstclient.util.ItemUtils;

@SearchTags({"pre pot", "prepot", "buff", "auto buff", "potions", "strength",
	"speed", "fire resistance", "inv pot"})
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

	private final CheckboxSetting allowInventoryMacro = new CheckboxSetting(
		"Inventory Macro",
		"If a needed potion is not in your hotbar, swaps it from your main inventory, uses it, and swaps your item back.",
		true);

	private final SliderSetting macroSwapDelayTicks = new SliderSetting(
		"Macro Swap Delay",
		"Ticks to wait after pulling a potion from your inventory before using it.",
		1, 1, 5, 1, ValueDisplay.INTEGER.withSuffix("t"));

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
		"Also drinks normal potions if no splash potion for that effect is available.",
		true);

	private final List<Holder<MobEffect>> queue = new ArrayList<>();
	private int prevSlot = -1;
	private float prevPitch;
	private boolean pitchedDown;
	private int waitTicks;

	// Active drink state
	private Holder<MobEffect> drinkingEffect;
	private int drinkTicks;

	// Active inventory macro state
	private int macroInvSlot = -1;
	private int macroHotbarSlot = -1;
	private int pendingMacroUseSlot = -1;
	private boolean pendingMacroIsSplash;
	private Holder<MobEffect> pendingMacroEffect;
	private boolean needRestoreMacro;

	public PrePotHack()
	{
		super("PrePot");
		setCategory(Category.COMBAT);

		addSetting(useStrength);
		addSetting(useSpeed);
		addSetting(useFireRes);
		addSetting(minDurationSec);
		addSetting(allowInventoryMacro);
		addSetting(macroSwapDelayTicks);
		addSetting(throwDelayTicks);
		addSetting(lookDownSplash);
		addSetting(restorePitch);
		addSetting(allowDrinkables);
	}

	@Override
	protected void onEnable()
	{
		if(MC.player == null || MC.gameMode == null || MC.player.containerMenu != MC.player.inventoryMenu)
		{
			setEnabled(false);
			return;
		}

		queue.clear();
		clearMacroState();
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
			restoreMacroSlotIfNeeded();
			if(prevSlot >= 0 && prevSlot <= 8)
				MC.player.getInventory().setSelectedSlot(prevSlot);
			if(pitchedDown && restorePitch.isChecked())
				MC.player.setXRot(prevPitch);
		}
		queue.clear();
		clearMacroState();
		prevSlot = -1;
		pitchedDown = false;
	}

	private void clearMacroState()
	{
		macroInvSlot = -1;
		macroHotbarSlot = -1;
		pendingMacroUseSlot = -1;
		pendingMacroIsSplash = false;
		pendingMacroEffect = null;
		needRestoreMacro = false;
	}

	private void restoreMacroSlotIfNeeded()
	{
		if(macroInvSlot >= 9 && macroInvSlot <= 35 && macroHotbarSlot >= 0
			&& macroHotbarSlot <= 8 && MC.player.containerMenu == MC.player.inventoryMenu)
		{
			IMC.getGameMode().windowClick_SWAP(
				InventoryUtils.toNetworkSlot(macroInvSlot), macroHotbarSlot);
		}
		macroInvSlot = -1;
		macroHotbarSlot = -1;
		needRestoreMacro = false;
	}

	@Override
	public void onUpdate()
	{
		if(MC.player == null || MC.gameMode == null || MC.player.containerMenu != MC.player.inventoryMenu)
		{
			setEnabled(false);
			return;
		}

		int minTicks = minDurationSec.getValueI() * 20;
		Inventory inv = MC.player.getInventory();

		// 1. Finish drinking if currently drinking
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

		// 2. Restore macro-swapped hotbar item after finishing throw/drink
		if(needRestoreMacro)
		{
			restoreMacroSlotIfNeeded();
			waitTicks = Math.max(1, throwDelayTicks.getValueI());
			return;
		}

		// 3. Use potion that was just pulled from main inventory
		if(pendingMacroUseSlot != -1)
		{
			int slot = pendingMacroUseSlot;
			boolean isSplash = pendingMacroIsSplash;
			Holder<MobEffect> eff = pendingMacroEffect;
			pendingMacroUseSlot = -1;
			pendingMacroEffect = null;

			if(isSplash)
			{
				if(lookDownSplash.isChecked())
				{
					MC.player.setXRot(90.0F);
					pitchedDown = true;
				}
				inv.setSelectedSlot(slot);
				IMC.getGameMode().rightClickItem();
				needRestoreMacro = true;
				waitTicks = 1;
				return;
			}

			if(pitchedDown && restorePitch.isChecked())
			{
				MC.player.setXRot(prevPitch);
				pitchedDown = false;
			}
			inv.setSelectedSlot(slot);
			MC.options.keyUse.setDown(true);
			drinkingEffect = eff;
			drinkTicks = 0;
			needRestoreMacro = true;
			return;
		}

		// 4. Process next needed potion from queue
		while(!queue.isEmpty())
		{
			Holder<MobEffect> next = queue.remove(0);
			if(hasEnoughDuration(next, minTicks))
				continue;

			// Hotbar splash potion first
			int splashHotbar = findPotionRange(inv, 0, 8, Items.SPLASH_POTION,
				next);
			if(splashHotbar != -1)
			{
				if(lookDownSplash.isChecked())
				{
					MC.player.setXRot(90.0F);
					pitchedDown = true;
				}
				inv.setSelectedSlot(splashHotbar);
				IMC.getGameMode().rightClickItem();
				waitTicks = Math.max(1, throwDelayTicks.getValueI());
				return;
			}

			// Main inventory splash potion via macro swap
			if(allowInventoryMacro.isChecked())
			{
				int splashInv = findPotionRange(inv, 9, 35, Items.SPLASH_POTION,
					next);
				if(splashInv != -1)
				{
					startMacroPull(inv, splashInv, true, next);
					return;
				}
			}

			// Drinkable potion fallback (hotbar then main inventory)
			if(allowDrinkables.isChecked())
			{
				int drinkHotbar =
					findPotionRange(inv, 0, 8, Items.POTION, next);
				if(drinkHotbar != -1)
				{
					if(pitchedDown && restorePitch.isChecked())
					{
						MC.player.setXRot(prevPitch);
						pitchedDown = false;
					}
					inv.setSelectedSlot(drinkHotbar);
					MC.options.keyUse.setDown(true);
					drinkingEffect = next;
					drinkTicks = 0;
					return;
				}

				if(allowInventoryMacro.isChecked())
				{
					int drinkInv =
						findPotionRange(inv, 9, 35, Items.POTION, next);
					if(drinkInv != -1)
					{
						startMacroPull(inv, drinkInv, false, next);
						return;
					}
				}
			}
		}

		setEnabled(false);
	}

	private void startMacroPull(Inventory inv, int invSlot, boolean isSplash,
		Holder<MobEffect> effect)
	{
		int targetHotbar = pickMacroHotbarSlot(inv);
		IMC.getGameMode().windowClick_SWAP(
			InventoryUtils.toNetworkSlot(invSlot), targetHotbar);
		macroInvSlot = invSlot;
		macroHotbarSlot = targetHotbar;
		pendingMacroUseSlot = targetHotbar;
		pendingMacroIsSplash = isSplash;
		pendingMacroEffect = effect;
		waitTicks = Math.max(1, macroSwapDelayTicks.getValueI());
	}

	private int pickMacroHotbarSlot(Inventory inv)
	{
		// Prefer an empty hotbar slot first so combat slots stay untouched
		for(int i = 0; i <= 8; i++)
			if(inv.getItem(i).isEmpty())
				return i;
		if(prevSlot >= 0 && prevSlot <= 8)
			return prevSlot;
		return 8;
	}

	private void addIfNeeded(Inventory inv, boolean enabled,
		Holder<MobEffect> effect, int minTicks)
	{
		if(!enabled || hasEnoughDuration(effect, minTicks))
			return;

		int maxSlot = allowInventoryMacro.isChecked() ? 35 : 8;
		if(findPotionRange(inv, 0, maxSlot, Items.SPLASH_POTION, effect) != -1
			|| (allowDrinkables.isChecked()
				&& findPotionRange(inv, 0, maxSlot, Items.POTION, effect) != -1))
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

	private int findPotionRange(Inventory inv, int minSlot, int maxSlot,
		Item potionItem, Holder<MobEffect> effect)
	{
		for(int i = minSlot; i <= maxSlot; i++)
		{
			ItemStack stack = inv.getItem(i);
			if(stack.is(potionItem) && ItemUtils.hasEffect(stack, effect))
				return i;
		}
		return -1;
	}
}
