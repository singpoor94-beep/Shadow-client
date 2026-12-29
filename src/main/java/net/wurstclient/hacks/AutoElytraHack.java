/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.hacks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.wurstclient.Category;
import net.wurstclient.SearchTags;
import net.wurstclient.events.UpdateListener;
import net.wurstclient.hack.Hack;
import net.wurstclient.settings.CheckboxSetting;
import net.wurstclient.settings.SliderSetting;
import net.wurstclient.settings.SliderSetting.ValueDisplay;
import net.wurstclient.util.ShadowArmorUtils;

@SearchTags({"auto elytra", "elytra swap", "chestplate swap", "elytra jump"})
public final class AutoElytraHack extends Hack implements UpdateListener
{
	private final SliderSetting minHeight = new SliderSetting("Min Height",
		"Minimum height above ground required to swap to Elytra and glide when pressing Jump.",
		3.0, 1.0, 15.0, 0.5, ValueDisplay.DECIMAL.withSuffix("m"));

	private final CheckboxSetting allowGroundElytra = new CheckboxSetting(
		"Allow Ground Elytra",
		"Lets you wear an Elytra on the ground to jump and fly. Only swaps back to Chestplate after gliding or landing from a fall.",
		true);

	private final SliderSetting landFallThreshold = new SliderSetting(
		"Land Fall Height",
		"Fall height required to auto-swap Elytra to Chestplate on landing if you did not glide (keeps normal ground jumps safe).",
		2.5, 1.5, 10.0, 0.5, ValueDisplay.DECIMAL.withSuffix("m"));

	private final SliderSetting glideDelayTicks = new SliderSetting(
		"Glide Delay",
		"Ticks to wait after equipping Elytra before sending the glide packet.",
		1, 0, 5, 1, ValueDisplay.INTEGER.withSuffix("t"));

	private final SliderSetting groundSwapDelayMs = new SliderSetting(
		"Ground Swap Delay",
		"Delay after landing before swapping back to a Chestplate.", 0, 0, 500,
		10, ValueDisplay.INTEGER.withSuffix("ms"));

	private final SliderSetting swapCooldownMs = new SliderSetting(
		"Swap Cooldown", "Minimum time between consecutive armor swaps.", 150,
		0, 1000, 10, ValueDisplay.INTEGER.withSuffix("ms"));

	private final CheckboxSetting hotbarOnly = new CheckboxSetting(
		"Hotbar Only",
		"Only searches hotbar slots (0-8) for Elytra and Chestplate.", false);

	private final CheckboxSetting holdJumpTrigger = new CheckboxSetting(
		"Hold Jump",
		"Allows triggering glide while holding Jump instead of requiring a fresh tap.",
		false);

	private final CheckboxSetting onlyWhileFalling = new CheckboxSetting(
		"Only While Falling",
		"Only deploys Elytra when vertical velocity is downward or zero.",
		false);

	private final CheckboxSetting swapInWater = new CheckboxSetting(
		"Swap in Water",
		"Swaps back to Chestplate when landing in water as well as ground.",
		true);

	private final CheckboxSetting autoFirework = new CheckboxSetting(
		"Auto Firework",
		"Automatically boosts once with a hotbar firework rocket right after starting glide.",
		false);

	private final CheckboxSetting skipBrokenElytra = new CheckboxSetting(
		"Skip Broken Elytra",
		"Ignores Elytra with 1 durability left so you keep a usable pair.",
		true);

	private final CheckboxSetting pauseInGui = new CheckboxSetting("Pause in GUI",
		"Does not swap armor while an inventory or container screen is open.",
		true);

	private boolean wasJumpDown;
	private boolean pendingGlide;
	private int glideWaitTicks;
	private boolean pendingFirework;
	private int fireworkWaitTicks;
	private boolean shouldSwapOnLand;
	private double peakAirFallDistance;
	private long groundedSinceMs = -1L;
	private long activeGroundDelayMs;
	private final BlockPos.MutableBlockPos scratchPos =
		new BlockPos.MutableBlockPos();

	public AutoElytraHack()
	{
		super("AutoElytra");
		setCategory(Category.MOVEMENT);

		addSetting(minHeight);
		addSetting(allowGroundElytra);
		addSetting(landFallThreshold);
		addSetting(glideDelayTicks);
		addSetting(groundSwapDelayMs);
		addSetting(swapCooldownMs);
		addSetting(hotbarOnly);
		addSetting(holdJumpTrigger);
		addSetting(onlyWhileFalling);
		addSetting(swapInWater);
		addSetting(autoFirework);
		addSetting(skipBrokenElytra);
		addSetting(pauseInGui);
	}

	@Override
	protected void onEnable()
	{
		wasJumpDown = MC.options.keyJump.isDown();
		pendingGlide = false;
		pendingFirework = false;
		shouldSwapOnLand = false;
		peakAirFallDistance = 0.0;
		groundedSinceMs = -1L;
		EVENTS.add(UpdateListener.class, this);
	}

	@Override
	protected void onDisable()
	{
		EVENTS.remove(UpdateListener.class, this);
		pendingGlide = false;
		pendingFirework = false;
		shouldSwapOnLand = false;
		peakAirFallDistance = 0.0;
		groundedSinceMs = -1L;
	}

	@Override
	public void onUpdate()
	{
		if(MC.player == null || MC.level == null || MC.gameMode == null)
			return;

		boolean jumpDown = MC.options.keyJump.isDown();
		boolean jumpTriggered =
			holdJumpTrigger.isChecked() ? jumpDown : (jumpDown && !wasJumpDown);
		wasJumpDown = jumpDown;

		if(MC.player.getAbilities().flying)
		{
			pendingGlide = false;
			pendingFirework = false;
			shouldSwapOnLand = false;
			peakAirFallDistance = 0.0;
			return;
		}

		if(pendingFirework)
		{
			if(!MC.player.isFallFlying())
			{
				pendingFirework = false;
			}else if(--fireworkWaitTicks <= 0)
			{
				pendingFirework = false;
				fireHotbarRocket();
			}
		}

		if(pendingGlide)
		{
			if(MC.player.onGround() || MC.player.isInWater())
			{
				pendingGlide = false;
			}else if(--glideWaitTicks <= 0)
			{
				pendingGlide = false;
				if(MC.player.canGlide() && !MC.player.isFallFlying())
				{
					sendStartGlide();
					shouldSwapOnLand = true;
					if(autoFirework.isChecked())
					{
						pendingFirework = true;
						fireworkWaitTicks =
							Math.max(1, AntiBanHack.getMinSwapTicks());
					}
				}
			}
			return;
		}

		if((pauseInGui.isChecked() || AntiBanHack.shouldPauseInMenus())
			&& MC.gui.screen() != null)
			return;

		long now = System.currentTimeMillis();
		boolean wearingElytra = ShadowArmorUtils.isWearingElytra();
		boolean onSurface = MC.player.onGround()
			|| (swapInWater.isChecked() && MC.player.isInWater());

		if(!onSurface && wearingElytra)
		{
			if(MC.player.isFallFlying())
				shouldSwapOnLand = true;

			if(MC.player.fallDistance > peakAirFallDistance)
				peakAirFallDistance = MC.player.fallDistance;

			if(peakAirFallDistance >= landFallThreshold.getValue())
				shouldSwapOnLand = true;
		}

		if(onSurface)
		{
			boolean swapAllowed =
				!allowGroundElytra.isChecked() || shouldSwapOnLand;

			if(wearingElytra && swapAllowed)
			{
				if(groundedSinceMs < 0L)
				{
					groundedSinceMs = now;
					activeGroundDelayMs = groundSwapDelayMs.getValueI()
						+ AntiBanHack.getJitterMs();
				}

				if(now - groundedSinceMs >= activeGroundDelayMs
					&& canSwapNow(now))
				{
					int chestSlot = ShadowArmorUtils
						.findBestChestplateSlot(hotbarOnly.isChecked());
					if(chestSlot != -1)
					{
						ShadowArmorUtils.swapWithChestSlot(chestSlot);
						shouldSwapOnLand = false;
						peakAirFallDistance = 0.0;
						groundedSinceMs = -1L;
					}
				}
			}else
			{
				if(!wearingElytra)
					shouldSwapOnLand = false;
				peakAirFallDistance = 0.0;
				groundedSinceMs = -1L;
			}
			return;
		}

		groundedSinceMs = -1L;

		if(!jumpTriggered || MC.player.isFallFlying() || MC.player.isInWater())
			return;

		if(onlyWhileFalling.isChecked()
			&& MC.player.getDeltaMovement().y > 0.0)
			return;

		if(getHeightAboveGround() < minHeight.getValue())
			return;

		if(wearingElytra && MC.player.canGlide())
		{
			sendStartGlide();
			shouldSwapOnLand = true;
			if(autoFirework.isChecked())
			{
				pendingFirework = true;
				fireworkWaitTicks = Math.max(1, AntiBanHack.getMinSwapTicks());
			}
			return;
		}

		if(!canSwapNow(now))
			return;

		int elytraSlot = ShadowArmorUtils.findElytraSlot(hotbarOnly.isChecked(),
			skipBrokenElytra.isChecked());
		if(elytraSlot == -1)
			return;

		ShadowArmorUtils.swapWithChestSlot(elytraSlot);
		shouldSwapOnLand = true;
		int delay = Math.max(glideDelayTicks.getValueI(),
			AntiBanHack.getMinSwapTicks());
		if(delay <= 0 && MC.player.canGlide())
		{
			sendStartGlide();
			if(autoFirework.isChecked())
			{
				pendingFirework = true;
				fireworkWaitTicks = 1;
			}
		}else
		{
			pendingGlide = true;
			glideWaitTicks = Math.max(1, delay);
		}
	}

	private boolean canSwapNow(long now)
	{
		long minCooldown =
			swapCooldownMs.getValueI() + AntiBanHack.getJitterMs();
		return now - ShadowArmorUtils.getLastSwapTimeMs() >= minCooldown;
	}

	private void sendStartGlide()
	{
		ServerboundPlayerCommandPacket packet =
			new ServerboundPlayerCommandPacket(MC.player,
				ServerboundPlayerCommandPacket.Action.START_FALL_FLYING);
		MC.player.connection.send(packet);
	}

	private void fireHotbarRocket()
	{
		Inventory inv = MC.player.getInventory();
		int prevSlot = inv.getSelectedSlot();
		int rocketSlot = -1;
		for(int i = 0; i <= 8; i++)
		{
			if(inv.getItem(i).is(Items.FIREWORK_ROCKET))
			{
				rocketSlot = i;
				break;
			}
		}

		if(rocketSlot == -1)
			return;

		inv.setSelectedSlot(rocketSlot);
		IMC.getGameMode().rightClickItem();
		inv.setSelectedSlot(prevSlot);
	}

	private double getHeightAboveGround()
	{
		double feetY = MC.player.getY();
		AABB box = MC.player.getBoundingBox();
		int scanDepth = (int)Math.ceil(minHeight.getValue()) + 3;
		int startY = (int)Math.floor(feetY);

		double[] xs = {box.minX + 0.05, box.maxX - 0.05};
		double[] zs = {box.minZ + 0.05, box.maxZ - 0.05};

		double minDist = scanDepth;
		for(double x : xs)
		{
			int bx = (int)Math.floor(x);
			for(double z : zs)
			{
				int bz = (int)Math.floor(z);
				for(int dy = 0; dy <= scanDepth; dy++)
				{
					int by = startY - dy;
					scratchPos.set(bx, by, bz);
					BlockState state = MC.level.getBlockState(scratchPos);

					if(swapInWater.isChecked()
						&& !state.getFluidState().isEmpty())
					{
						double dist = feetY - (by + 1.0);
						if(dist >= -0.1 && dist < minDist)
							minDist = Math.max(0.0, dist);
						break;
					}

					VoxelShape shape =
						state.getCollisionShape(MC.level, scratchPos);
					if(!shape.isEmpty())
					{
						double topY = by + shape.max(Direction.Axis.Y);
						if(topY > feetY + 0.1)
							continue;

						double dist = feetY - topY;
						if(dist < minDist)
							minDist = Math.max(0.0, dist);
						break;
					}
				}
			}
		}
		return minDist;
	}
}
