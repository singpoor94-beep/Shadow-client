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
import net.wurstclient.mixin.ShadowMinecraftInvoker;
import net.wurstclient.settings.CheckboxSetting;
import net.wurstclient.settings.EnumSetting;
import net.wurstclient.settings.SliderSetting;
import net.wurstclient.settings.SliderSetting.ValueDisplay;

@SearchTags({"spear lunge", "spear", "lunge", "spear boost", "spear jab",
	"instant lunge", "lunge swap"})
public final class SpearLungeHack extends Hack implements UpdateListener
{
	public enum Mode
	{
		ONE_CLICK("One-Click (Instant)"),
		REPEAT("Repeat (Chain)");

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
		"One-Click fires an instant same-tick Spear lunge and swaps back. Repeat chains fast lunges while toggled on.",
		Mode.values(), Mode.ONE_CLICK);

	private final CheckboxSetting waitFullCooldown = new CheckboxSetting(
		"Wait 100% Charge",
		"Fires instantly if your attack bar is 100%. If pressed slightly early, waits the remaining few ticks so it never whiffs.",
		true);

	private final CheckboxSetting fastChargeSwap = new CheckboxSetting(
		"Fast Charge Swap",
		"Recharges attack speed on a fast/empty slot (~5 ticks) then swaps to Spear and lunges on the exact same tick.",
		true);

	private final SliderSetting swapBackDelayTicks = new SliderSetting(
		"Swap-Back Delay",
		"Ticks after firing before swapping back to your previous slot (0t = same-tick instant, 1t = server-safe).",
		1, 0, 6, 1, ValueDisplay.INTEGER.withSuffix("t"));

	private final SliderSetting repeatDelayTicks = new SliderSetting(
		"Repeat Extra Delay",
		"Extra ticks between chained lunges in Repeat mode on top of recharge.",
		1, 0, 20, 1, ValueDisplay.INTEGER.withSuffix("t"));

	private final CheckboxSetting hungerGuard = new CheckboxSetting(
		"Hunger Guard (>= 7)",
		"Prevents wasted swings when Survival hunger drops below 7 food points (3.5 drumsticks).",
		true);

	private final CheckboxSetting autoSwapSpear = new CheckboxSetting(
		"Auto Swap Spear",
		"Automatically uses your highest Lunge Spear from hotbar slots 1-9.",
		true);

	private final CheckboxSetting swapBack = new CheckboxSetting("Swap Back",
		"Restores your previous hotbar slot after lunging.", true);

	private static final int STAGE_WAIT_READY = 0;
	private static final int STAGE_SWAP_BACK = 1;

	private int prevSlot = -1;
	private int stage = STAGE_WAIT_READY;
	private int waitTicks;
	private int blockedTicks;

	public SpearLungeHack()
	{
		super("SpearLunge");
		setCategory(Category.COMBAT);

		addSetting(mode);
		addSetting(waitFullCooldown);
		addSetting(fastChargeSwap);
		addSetting(swapBackDelayTicks);
		addSetting(repeatDelayTicks);
		addSetting(hungerGuard);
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

		if(MC.player.containerMenu != MC.player.inventoryMenu)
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
		blockedTicks = 0;

		// Try true 0-tick instant lunge immediately on activation
		if(canLungeNow() && isChargeReady())
		{
			boolean fired = fireInstantLunge(inv, spearSlot);
			if(fired)
			{
				if(mode.getSelected() == Mode.ONE_CLICK
					&& swapBackDelayTicks.getValueI() == 0)
				{
					finishOneClick();
					return;
				}
				stage = STAGE_SWAP_BACK;
				waitTicks = Math.max(1, swapBackDelayTicks.getValueI());
				EVENTS.add(UpdateListener.class, this);
				return;
			}
		}

		// If pressed slightly early while holding the Spear, hop to fast slot to charge in ~5t
		if(fastChargeSwap.isChecked() && inv.getSelectedSlot() == spearSlot)
		{
			int fastSlot = findFastSwapSlot(inv, spearSlot);
			if(fastSlot != -1)
				inv.setSelectedSlot(fastSlot);
		}

		EVENTS.add(UpdateListener.class, this);
	}

	@Override
	protected void onDisable()
	{
		EVENTS.remove(UpdateListener.class, this);

		if(mode.getSelected() == Mode.REPEAT && swapBack.isChecked()
			&& MC.player != null && prevSlot >= 0 && prevSlot <= 8)
		{
			MC.player.getInventory().setSelectedSlot(prevSlot);
		}

		prevSlot = -1;
		stage = STAGE_WAIT_READY;
		waitTicks = 0;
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

		if(MC.player.containerMenu != MC.player.inventoryMenu)
		{
			if(mode.getSelected() == Mode.ONE_CLICK)
				finishOneClick();
			return;
		}

		Inventory inv = MC.player.getInventory();

		// Stage 1: Post-lunge swap back (One-Click finishes; Repeat hops to fast recharge slot)
		if(stage == STAGE_SWAP_BACK)
		{
			if(--waitTicks > 0)
				return;

			if(mode.getSelected() == Mode.ONE_CLICK)
			{
				finishOneClick();
				return;
			}

			int spearSlot = findBestSpear(inv);
			if(fastChargeSwap.isChecked() && spearSlot != -1)
			{
				int fastSlot = findFastSwapSlot(inv, spearSlot);
				if(fastSlot != -1 && inv.getSelectedSlot() != fastSlot)
					inv.setSelectedSlot(fastSlot);
			}

			stage = STAGE_WAIT_READY;
			waitTicks = repeatDelayTicks.getValueI();
			blockedTicks = 0;
			return;
		}

		// Stage 0: Wait for blockers, extra repeat delay, and 100% attack charge
		if(!canLungeNow())
		{
			if(mode.getSelected() == Mode.ONE_CLICK && ++blockedTicks > 10)
				finishOneClick();
			return;
		}
		blockedTicks = 0;

		if(waitTicks > 0)
		{
			waitTicks--;
			return;
		}

		int spearSlot = findBestSpear(inv);
		if(spearSlot == -1)
		{
			finishOneClick();
			return;
		}

		if(!isChargeReady())
		{
			if(fastChargeSwap.isChecked() && inv.getSelectedSlot() == spearSlot)
			{
				int fastSlot = findFastSwapSlot(inv, spearSlot);
				if(fastSlot != -1)
					inv.setSelectedSlot(fastSlot);
			}
			return;
		}

		// Charge is 100% -> swap to Spear and invoke startAttack() in the exact same tick
		if(fireInstantLunge(inv, spearSlot))
		{
			if(mode.getSelected() == Mode.ONE_CLICK
				&& swapBackDelayTicks.getValueI() == 0)
			{
				finishOneClick();
				return;
			}
			stage = STAGE_SWAP_BACK;
			waitTicks = Math.max(1, swapBackDelayTicks.getValueI());
		}
	}

	private boolean fireInstantLunge(Inventory inv, int spearSlot)
	{
		if(autoSwapSpear.isChecked() && inv.getSelectedSlot() != spearSlot)
			inv.setSelectedSlot(spearSlot);

		if(!inv.getItem(inv.getSelectedSlot()).is(ItemTags.SPEARS))
			return false;

		((ShadowMinecraftInvoker)(Object)MC).shadowStartAttack();
		return true;
	}

	private boolean isChargeReady()
	{
		return !waitFullCooldown.isChecked()
			|| MC.player.getAttackStrengthScale(0.5F) >= 1.0F;
	}

	private boolean canLungeNow()
	{
		if(MC.player.isFallFlying() || MC.player.isInWater()
			|| MC.player.isPassenger() || MC.player.isUsingItem())
			return false;

		if(hungerGuard.isChecked() && !MC.player.getAbilities().instabuild
			&& MC.player.getFoodData().getFoodLevel() < 7)
			return false;

		return true;
	}

	private void finishOneClick()
	{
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
		// Empty slot or non-tool item (Wind Charge, Pearl, Food) charges in ~5 ticks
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
