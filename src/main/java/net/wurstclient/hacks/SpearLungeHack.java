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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.wurstclient.Category;
import net.wurstclient.SearchTags;
import net.wurstclient.events.UpdateListener;
import net.wurstclient.hack.Hack;
import net.wurstclient.mixinterface.IKeyMapping;
import net.wurstclient.settings.CheckboxSetting;
import net.wurstclient.settings.EnumSetting;
import net.wurstclient.settings.SliderSetting;
import net.wurstclient.settings.SliderSetting.ValueDisplay;

@SearchTags({"spear lunge", "spear", "lunge", "spear boost", "spear jab",
	"lunge swap"})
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
		"One-Click fires one reliable Spear lunge and swaps back. Repeat chains lunges while toggled on.",
		Mode.values(), Mode.ONE_CLICK);

	private final CheckboxSetting waitFullCooldown = new CheckboxSetting(
		"Wait 100% Cooldown",
		"Waits until the attack meter reaches 100% before jabbing so lunges never whiff on any Spear tier (Wood 13t - Netherite 23t).",
		true);

	private final CheckboxSetting fastLungeSwap = new CheckboxSetting(
		"Fast Lunge Swap",
		"Uses a fast/empty hotbar slot to recharge cooldown in ~5t, then swaps to Spear and jabs immediately (great for fast chaining).",
		false);

	private final CheckboxSetting hungerGuard = new CheckboxSetting(
		"Hunger Guard (>= 7)",
		"Pauses cleanly when Survival hunger drops below 7 food points (3.5 drumsticks) instead of wasting swings.",
		true);

	private final SliderSetting equipDelayTicks = new SliderSetting(
		"Equip Delay",
		"Ticks to hold the Spear after swapping before jabbing (ignored in Fast Lunge Swap).",
		1, 0, 5, 1, ValueDisplay.INTEGER.withSuffix("t"));

	private final SliderSetting swapBackDelayTicks = new SliderSetting(
		"Swap-Back Delay",
		"Ticks to wait after the lunge fires before returning to your previous slot.",
		2, 1, 8, 1, ValueDisplay.INTEGER.withSuffix("t"));

	private final SliderSetting repeatDelayTicks = new SliderSetting(
		"Extra Repeat Delay",
		"Extra pause ticks between lunges in Repeat mode on top of full cooldown recharge.",
		1, 0, 20, 1, ValueDisplay.INTEGER.withSuffix("t"));

	private final CheckboxSetting autoSwapSpear = new CheckboxSetting(
		"Auto Swap Spear",
		"Automatically selects your highest Lunge Spear from hotbar slots 1-9.",
		true);

	private final CheckboxSetting swapBack = new CheckboxSetting("Swap Back",
		"Restores your previous hotbar slot after lunging.", true);

	private static final int STAGE_WAIT_READY = 0;
	private static final int STAGE_WAIT_FIRE = 1;
	private static final int STAGE_SWAP_BACK = 2;

	private int prevSlot = -1;
	private int stage = STAGE_WAIT_READY;
	private int waitTicks;
	private int pressTicks;
	private int blockedTicks;

	public SpearLungeHack()
	{
		super("SpearLunge");
		setCategory(Category.COMBAT);

		addSetting(mode);
		addSetting(waitFullCooldown);
		addSetting(fastLungeSwap);
		addSetting(hungerGuard);
		addSetting(equipDelayTicks);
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
		int spearSlot = findBestSpear(inv);
		if(spearSlot == -1)
		{
			setEnabled(false);
			return;
		}

		prevSlot = inv.getSelectedSlot();
		stage = STAGE_WAIT_READY;
		waitTicks = 0;
		pressTicks = 0;
		blockedTicks = 0;

		if(!fastLungeSwap.isChecked() && autoSwapSpear.isChecked()
			&& prevSlot != spearSlot)
		{
			inv.setSelectedSlot(spearSlot);
			waitTicks = equipDelayTicks.getValueI();
		}

		EVENTS.add(UpdateListener.class, this);
	}

	@Override
	protected void onDisable()
	{
		EVENTS.remove(UpdateListener.class, this);
		releaseAttackKey();

		if(mode.getSelected() == Mode.REPEAT && swapBack.isChecked()
			&& MC.player != null && prevSlot >= 0 && prevSlot <= 8)
		{
			MC.player.getInventory().setSelectedSlot(prevSlot);
		}

		prevSlot = -1;
		stage = STAGE_WAIT_READY;
		waitTicks = 0;
		pressTicks = 0;
		blockedTicks = 0;
	}

	@Override
	public void onUpdate()
	{
		if(MC.player == null || MC.gameMode == null)
		{
			setEnabled(false);
			return;
		}

		// Pause cleanly while an inventory/container screen is open
		if(MC.player.containerMenu != MC.player.inventoryMenu)
		{
			releaseAttackKey();
			if(mode.getSelected() == Mode.ONE_CLICK)
				finishOneClick();
			return;
		}

		Inventory inv = MC.player.getInventory();

		// Stage 1: Verify the jab actually fired before releasing keyAttack
		if(stage == STAGE_WAIT_FIRE)
		{
			pressTicks++;
			boolean jabFired = MC.player.getAttackStrengthScale(0.5F) < 0.85F;
			if(!jabFired && pressTicks < 2)
				return;

			releaseAttackKey();

			if(mode.getSelected() == Mode.ONE_CLICK)
			{
				stage = STAGE_SWAP_BACK;
				waitTicks = Math.max(1, swapBackDelayTicks.getValueI());
				return;
			}

			// Repeat mode: optionally swap to a fast/empty slot for rapid recharge
			if(fastLungeSwap.isChecked())
			{
				int spearSlot = findBestSpear(inv);
				int fastSlot = findFastSwapSlot(inv, spearSlot);
				if(fastSlot != -1 && inv.getSelectedSlot() != fastSlot)
					inv.setSelectedSlot(fastSlot);
			}

			stage = STAGE_WAIT_READY;
			waitTicks = repeatDelayTicks.getValueI();
			blockedTicks = 0;
			return;
		}

		// Stage 2: One-Click swap-back completion
		if(stage == STAGE_SWAP_BACK)
		{
			if(waitTicks-- > 0)
				return;
			finishOneClick();
			return;
		}

		// Stage 0: Wait until hunger, blockers, slot, and 100% cooldown are ready
		if(isLungeBlocked())
		{
			if(mode.getSelected() == Mode.ONE_CLICK && ++blockedTicks > 10)
				finishOneClick();
			return;
		}
		blockedTicks = 0;

		if(hungerGuard.isChecked() && !MC.player.getAbilities().instabuild
			&& MC.player.getFoodData().getFoodLevel() < 7)
		{
			if(mode.getSelected() == Mode.ONE_CLICK)
				finishOneClick();
			return;
		}

		int spearSlot = findBestSpear(inv);
		if(spearSlot == -1)
		{
			finishOneClick();
			return;
		}

		if(waitTicks > 0)
		{
			waitTicks--;
			return;
		}

		// Fast Lunge-Swap path: charge on fast/empty slot, then swap + jab together
		if(fastLungeSwap.isChecked())
		{
			if(waitFullCooldown.isChecked()
				&& MC.player.getAttackStrengthScale(0.5F) < 1.0F)
			{
				if(inv.getSelectedSlot() == spearSlot)
				{
					int fastSlot = findFastSwapSlot(inv, spearSlot);
					if(fastSlot != -1)
						inv.setSelectedSlot(fastSlot);
				}
				return;
			}

			if(autoSwapSpear.isChecked() && inv.getSelectedSlot() != spearSlot)
				inv.setSelectedSlot(spearSlot);

			if(!inv.getItem(inv.getSelectedSlot()).is(ItemTags.SPEARS))
				return;

			fireJab();
			return;
		}

		// Standard reliable path: equip Spear -> wait 100% charge -> fire jab
		if(autoSwapSpear.isChecked() && inv.getSelectedSlot() != spearSlot)
		{
			inv.setSelectedSlot(spearSlot);
			waitTicks = equipDelayTicks.getValueI();
			return;
		}

		if(!inv.getItem(inv.getSelectedSlot()).is(ItemTags.SPEARS))
		{
			if(mode.getSelected() == Mode.ONE_CLICK)
				finishOneClick();
			return;
		}

		if(waitFullCooldown.isChecked()
			&& MC.player.getAttackStrengthScale(0.5F) < 1.0F)
			return;

		fireJab();
	}

	private void fireJab()
	{
		IKeyMapping.get(MC.options.keyAttack).simulatePress(true);
		pressTicks = 0;
		stage = STAGE_WAIT_FIRE;
	}

	private void releaseAttackKey()
	{
		IKeyMapping.get(MC.options.keyAttack).simulatePress(false);
		IKeyMapping.get(MC.options.keyAttack).resetDownState();
	}

	private boolean isLungeBlocked()
	{
		return MC.player.isFallFlying() || MC.player.isInWater()
			|| MC.player.isPassenger() || MC.player.isUsingItem();
	}

	private void finishOneClick()
	{
		releaseAttackKey();
		if(swapBack.isChecked() && MC.player != null && prevSlot >= 0
			&& prevSlot <= 8)
			MC.player.getInventory().setSelectedSlot(prevSlot);
		setEnabled(false);
	}

	private int findBestSpear(Inventory inv)
	{
		int bestSlot = -1;
		int bestLunge = -1;

		for(int i = 0; i <= 8; i++)
		{
			ItemStack stack = inv.getItem(i);
			if(!stack.is(ItemTags.SPEARS))
				continue;

			int lungeLvl = getLungeLevel(stack);
			if(lungeLvl > bestLunge)
			{
				bestLunge = lungeLvl;
				bestSlot = i;
			}
		}
		return bestSlot;
	}

	private int getLungeLevel(ItemStack stack)
	{
		var enchants = EnchantmentHelper.getEnchantmentsForCrafting(stack);
		for(var entry : enchants.entrySet())
		{
			var key = entry.getKey().unwrapKey().orElse(null);
			if(key != null && key.toString().toLowerCase().contains("lunge"))
				return entry.getIntValue();
		}
		return 0;
	}

	private int findFastSwapSlot(Inventory inv, int spearSlot)
	{
		// Prefer an empty hotbar slot (fastest 4.0 attack speed -> 5t recharge)
		for(int i = 0; i <= 8; i++)
			if(i != spearSlot && inv.getItem(i).isEmpty())
				return i;

		if(prevSlot >= 0 && prevSlot <= 8 && prevSlot != spearSlot)
			return prevSlot;

		for(int i = 0; i <= 8; i++)
			if(i != spearSlot && !inv.getItem(i).is(ItemTags.SPEARS))
				return i;

		return -1;
	}
}
