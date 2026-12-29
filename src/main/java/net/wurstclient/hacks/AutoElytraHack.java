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

@SearchTags({"auto elytra", "elytra swap", "chestplate swap", "elytra jump",
	"hold jump elytra"})
public final class AutoElytraHack extends Hack implements UpdateListener
{
	private final CheckboxSetting holdJumpGlide = new CheckboxSetting(
		"Hold Jump Glide",
		"Hold Jump in mid-air to equip Elytra and glide. Releasing Jump immediately swaps back to your Chestplate.",
		true);

	private final SliderSetting minHeight = new SliderSetting("Min Height",
		"Minimum height above ground before equipping Elytra when holding Jump.",
		1.0, 0.5, 10.0, 0.1, ValueDisplay.DECIMAL.withSuffix("m"));

	private final SliderSetting glideDelayTicks = new SliderSetting(
		"Glide Delay",
		"Ticks to wait after equipping Elytra before sending the glide packet.",
		1, 0, 5, 1, ValueDisplay.INTEGER.withSuffix("t"));

	private final SliderSetting swapCooldownMs = new SliderSetting(
		"Swap Cooldown", "Minimum time between armor swaps (server-safe).", 150,
		0, 1000, 10, ValueDisplay.INTEGER.withSuffix("ms"));

	private final CheckboxSetting hotbarOnly = new CheckboxSetting(
		"Hotbar Only",
		"Only searches hotbar slots (0-8) for Elytra and Chestplate.", false);

	private final CheckboxSetting antiGlitchRetry = new CheckboxSetting(
		"Anti-Glitch Retry",
		"Automatically retries swapping back to Chestplate if a server lags or rejects the swap.",
		true);

	private boolean wasJumpDown;
	private boolean wasFallFlying;
	private int pendingGlideTicks = -1;
	private int glidePacketCooldown;
	private int retryDelayTicks;
	private int retriesRemaining;
	private long lastSwapMs;

	public AutoElytraHack()
	{
		super("AutoElytra");
		setCategory(Category.MOVEMENT);

		addSetting(holdJumpGlide);
		addSetting(minHeight);
		addSetting(glideDelayTicks);
		addSetting(swapCooldownMs);
		addSetting(hotbarOnly);
		addSetting(antiGlitchRetry);
	}

	@Override
	protected void onEnable()
	{
		resetState();
		EVENTS.add(UpdateListener.class, this);
	}

	@Override
	protected void onDisable()
	{
		EVENTS.remove(UpdateListener.class, this);
		resetState();
	}

	private void resetState()
	{
		wasJumpDown = false;
		wasFallFlying = false;
		pendingGlideTicks = -1;
		glidePacketCooldown = 0;
		retryDelayTicks = 0;
		retriesRemaining = 0;
	}

	@Override
	public void onUpdate()
	{
		if(MC.player == null || MC.level == null || MC.gameMode == null)
		{
			resetState();
			return;
		}

		// Never click armor slots while a container/inventory screen is open
		if(MC.player.containerMenu != MC.player.inventoryMenu)
		{
			pendingGlideTicks = -1;
			return;
		}

		boolean jumpDown = MC.options.keyJump.isDown();
		boolean wearingElytra = ShadowArmorUtils.isWearingElytra();
		boolean fallFlying = MC.player.isFallFlying();
		boolean blockedSurface = MC.player.onGround() || MC.player.isInWater()
			|| MC.player.isInLava() || MC.player.onClimbable();
		long now = System.currentTimeMillis();
		long cooldown = swapCooldownMs.getValueI();

		if(glidePacketCooldown > 0)
			glidePacketCooldown--;

		if(holdJumpGlide.isChecked())
		{
			handleHoldJumpMode(jumpDown, wearingElytra, fallFlying,
				blockedSurface, now, cooldown);
		}else
		{
			handleClassicTapMode(jumpDown, wearingElytra, fallFlying,
				blockedSurface, now, cooldown);
		}

		wasJumpDown = jumpDown;
		wasFallFlying = fallFlying;
	}

	private void handleHoldJumpMode(boolean jumpDown, boolean wearingElytra,
		boolean fallFlying, boolean blockedSurface, long now, long cooldown)
	{
		// Released Jump OR landed/water -> immediately cancel glide & equip Chestplate
		if(!jumpDown || blockedSurface)
		{
			pendingGlideTicks = -1;

			if(!wearingElytra)
			{
				retryDelayTicks = 0;
				retriesRemaining = 0;
				return;
			}

			// Wait until Jump is released (or we touched ground/water)
			boolean shouldSwapNow = !jumpDown || blockedSurface;
			if(!shouldSwapNow)
				return;

			if(retryDelayTicks > 0)
			{
				retryDelayTicks--;
				return;
			}

			if(now - lastSwapMs < cooldown)
				return;

			int chestSlot =
				ShadowArmorUtils.findBestChestplateSlot(hotbarOnly.isChecked());
			if(chestSlot != -1
				&& ShadowArmorUtils.swapWithChestSlot(chestSlot))
			{
				lastSwapMs = now;
				if(antiGlitchRetry.isChecked())
				{
					retryDelayTicks = 5;
					retriesRemaining = 3;
				}
			}else if(retriesRemaining > 0)
			{
				retriesRemaining--;
				retryDelayTicks = 5;
			}
			return;
		}

		// Jump is HELD and player is airborne -> equip Elytra & glide
		retryDelayTicks = 0;
		retriesRemaining = 0;

		if(pendingGlideTicks >= 0)
		{
			if(pendingGlideTicks == 0)
			{
				pendingGlideTicks = -1;
				if(wearingElytra && !fallFlying && MC.player.canGlide())
				{
					sendStartGlide();
					glidePacketCooldown = 4;
				}
			}else
			{
				pendingGlideTicks--;
			}
			return;
		}

		if(wearingElytra)
		{
			if(!fallFlying && MC.player.canGlide() && glidePacketCooldown == 0
				&& MC.player.getDeltaMovement().y < 0.08)
			{
				sendStartGlide();
				glidePacketCooldown = 4;
			}
			return;
		}

		// Not wearing Elytra yet: wait until past jump apex or above minHeight
		if(MC.player.getDeltaMovement().y > 0.08)
			return;

		if(getHeightAboveGround() < minHeight.getValue())
			return;

		if(now - lastSwapMs < cooldown)
			return;

		int elytraSlot =
			ShadowArmorUtils.findElytraSlot(hotbarOnly.isChecked(), true);
		if(elytraSlot == -1)
			return;

		if(ShadowArmorUtils.swapWithChestSlot(elytraSlot))
		{
			lastSwapMs = now;
			int delay = glideDelayTicks.getValueI();
			if(delay <= 0)
			{
				if(MC.player.canGlide())
				{
					sendStartGlide();
					glidePacketCooldown = 4;
				}
			}else
			{
				pendingGlideTicks = delay;
			}
		}
	}

	private void handleClassicTapMode(boolean jumpDown, boolean wearingElytra,
		boolean fallFlying, boolean blockedSurface, long now, long cooldown)
	{
		if(blockedSurface)
		{
			pendingGlideTicks = -1;
			if(wearingElytra && (wasFallFlying || MC.player.fallDistance > 2.0F)
				&& now - lastSwapMs >= cooldown)
			{
				int chestSlot = ShadowArmorUtils
					.findBestChestplateSlot(hotbarOnly.isChecked());
				if(chestSlot != -1
					&& ShadowArmorUtils.swapWithChestSlot(chestSlot))
					lastSwapMs = now;
			}
			return;
		}

		if(pendingGlideTicks >= 0)
		{
			if(pendingGlideTicks == 0)
			{
				pendingGlideTicks = -1;
				if(wearingElytra && !fallFlying && MC.player.canGlide())
					sendStartGlide();
			}else
				pendingGlideTicks--;
			return;
		}

		boolean freshJump = jumpDown && !wasJumpDown;
		if(!freshJump || fallFlying)
			return;

		if(wearingElytra)
		{
			if(MC.player.canGlide())
				sendStartGlide();
			return;
		}

		if(getHeightAboveGround() < minHeight.getValue()
			|| now - lastSwapMs < cooldown)
			return;

		int elytraSlot =
			ShadowArmorUtils.findElytraSlot(hotbarOnly.isChecked(), true);
		if(elytraSlot != -1 && ShadowArmorUtils.swapWithChestSlot(elytraSlot))
		{
			lastSwapMs = now;
			pendingGlideTicks = glideDelayTicks.getValueI();
		}
	}

	private void sendStartGlide()
	{
		if(MC.player != null && MC.player.connection != null)
			MC.player.connection.send(new ServerboundPlayerCommandPacket(
				MC.player,
				ServerboundPlayerCommandPacket.Action.START_FALL_FLYING));
	}

	private double getHeightAboveGround()
	{
		if(MC.player == null || MC.level == null)
			return 0.0;

		AABB box = MC.player.getBoundingBox();
		double feetY = box.minY;
		int maxCheck = Math.max(2, (int)Math.ceil(minHeight.getValue()) + 2);
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		double closest = maxCheck + 1.0;

		int minX = (int)Math.floor(box.minX);
		int maxX = (int)Math.floor(box.maxX);
		int minZ = (int)Math.floor(box.minZ);
		int maxZ = (int)Math.floor(box.maxZ);
		int startY = (int)Math.floor(feetY);

		for(int x = minX; x <= maxX; x++)
			for(int z = minZ; z <= maxZ; z++)
				for(int dy = 0; dy <= maxCheck; dy++)
				{
					pos.set(x, startY - dy, z);
					BlockState state = MC.level.getBlockState(pos);
					if(state.isAir())
						continue;
					VoxelShape shape = state.getCollisionShape(MC.level, pos);
					if(shape.isEmpty())
						continue;
					double topY = pos.getY() + shape.max(Direction.Axis.Y);
					double dist = feetY - topY;
					if(dist >= -0.05 && dist < closest)
					{
						closest = Math.max(0.0, dist);
						break;
					}
				}

		return closest;
	}
}
