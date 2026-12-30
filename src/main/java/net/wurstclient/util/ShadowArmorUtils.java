/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.util;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.wurstclient.WurstClient;

public final class ShadowArmorUtils
{
	private static int lastSwappedSlot = -1;
	private static long lastSwapTimeMs = 0L;

	public static int getLastSwappedSlot()
	{
		return lastSwappedSlot;
	}

	public static long getLastSwapTimeMs()
	{
		return lastSwapTimeMs;
	}

	public static boolean isWearingElytra()
	{
		if(WurstClient.MC.player == null)
			return false;

		return WurstClient.MC.player.getItemBySlot(EquipmentSlot.CHEST)
			.is(Items.ELYTRA);
	}

	public static boolean isChestplate(ItemStack stack)
	{
		if(WurstClient.MC.player == null)
			return false;

		return !stack.isEmpty() && !stack.is(Items.ELYTRA)
			&& WurstClient.MC.player.isEquippableInSlot(stack,
				EquipmentSlot.CHEST);
	}

	public static boolean swapWithChestSlot(int invSlot)
	{
		if(WurstClient.MC.player == null || invSlot < 0 || invSlot > 35)
			return false;

		int chestNetSlot = 8 - EquipmentSlot.CHEST.getIndex();
		int targetNetSlot = InventoryUtils.toNetworkSlot(invSlot);
		ItemStack currentChest =
			WurstClient.MC.player.getItemBySlot(EquipmentSlot.CHEST);

		if(invSlot <= 8)
		{
			// Single atomic server packet for hotbar <-> chestplate (no cursor desync)
			WurstClient.IMC.getGameMode().windowClick_SWAP(chestNetSlot, invSlot);
		}else if(currentChest.isEmpty())
		{
			WurstClient.IMC.getGameMode().windowClick_QUICK_MOVE(targetNetSlot);
		}else
		{
			// Exact 3-step in-place swap for main inventory slots 9-35
			WurstClient.IMC.getGameMode().windowClick_PICKUP(targetNetSlot);
			WurstClient.IMC.getGameMode().windowClick_PICKUP(chestNetSlot);
			WurstClient.IMC.getGameMode().windowClick_PICKUP(targetNetSlot);
		}

		lastSwappedSlot = invSlot;
		lastSwapTimeMs = System.currentTimeMillis();
		return true;
	}

	public static int swapWithChestHotbar(int hotbarSlot)
	{
		if(WurstClient.MC.player == null || hotbarSlot < 0 || hotbarSlot > 8)
			return -1;

		Inventory inv = WurstClient.MC.player.getInventory();
		if(inv.getItem(hotbarSlot).isEmpty())
			return -1;

		int prevSlot = inv.getSelectedSlot();
		inv.setSelectedSlot(hotbarSlot);
		WurstClient.IMC.getGameMode().rightClickItem();

		lastSwappedSlot = hotbarSlot;
		lastSwapTimeMs = System.currentTimeMillis();
		return prevSlot;
	}

	public static int findElytraSlot(boolean hotbarOnly, boolean skipBroken)
	{
		if(WurstClient.MC.player == null)
			return -1;

		Inventory inv = WurstClient.MC.player.getInventory();
		int maxSlot = hotbarOnly ? 8 : 35;

		if(lastSwappedSlot >= 0 && lastSwappedSlot <= maxSlot)
		{
			ItemStack cached = inv.getItem(lastSwappedSlot);
			if(isUsableElytra(cached, skipBroken))
				return lastSwappedSlot;
		}

		for(int i = 0; i <= maxSlot; i++)
		{
			if(isUsableElytra(inv.getItem(i), skipBroken))
				return i;
		}
		return -1;
	}

	public static int findBestChestplateSlot(boolean hotbarOnly)
	{
		if(WurstClient.MC.player == null)
			return -1;

		Inventory inv = WurstClient.MC.player.getInventory();
		int maxSlot = hotbarOnly ? 8 : 35;

		if(lastSwappedSlot >= 0 && lastSwappedSlot <= maxSlot)
		{
			ItemStack cached = inv.getItem(lastSwappedSlot);
			if(isChestplate(cached))
				return lastSwappedSlot;
		}

		int bestSlot = -1;
		int bestScore = -1;
		for(int i = 0; i <= maxSlot; i++)
		{
			ItemStack stack = inv.getItem(i);
			if(!isChestplate(stack))
				continue;

			int score = scoreChestplate(stack);
			if(score > bestScore)
			{
				bestScore = score;
				bestSlot = i;
			}
		}
		return bestSlot;
	}

	private static boolean isUsableElytra(ItemStack stack, boolean skipBroken)
	{
		if(!stack.is(Items.ELYTRA))
			return false;

		return !skipBroken || !stack.isDamageableItem()
			|| stack.getDamageValue() < stack.getMaxDamage() - 1;
	}

	private static int scoreChestplate(ItemStack stack)
	{
		Item item = stack.getItem();
		int score = 20;
		if(item == Items.NETHERITE_CHESTPLATE)
			score = 80;
		else if(item == Items.DIAMOND_CHESTPLATE)
			score = 70;
		else if(item == Items.IRON_CHESTPLATE)
			score = 60;
		else if(item == Items.CHAINMAIL_CHESTPLATE)
			score = 50;
		else if(item == Items.GOLDEN_CHESTPLATE)
			score = 40;
		else if(item == Items.LEATHER_CHESTPLATE)
			score = 30;

		if(stack.isEnchanted())
			score += 5;

		return score;
	}
}
