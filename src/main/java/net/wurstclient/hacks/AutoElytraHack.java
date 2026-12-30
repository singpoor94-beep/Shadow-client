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
		"Allows wearing Elytra normally on the ground. Holding Jump in mid-air activates gliding, and releasing Jump equips your Chestplate.",
		true);

	private final SliderSetting minHeight = new SliderSetting("Min Height",
		"Minimum height above ground required to auto-equip Elytra from a Chestplate when holding Jump.",
		1.5, 0.5, 10.0, 0.1, ValueDisplay.DECIMAL.withSuffix("m"));

	private final SliderSetting glideDelayTicks = new SliderSetting(
		"Glide Delay",
		"Ticks to wait after equipping Elytra before sending the glide packet.",
		1, 0, 5, 1, ValueDisplay.INTEGER.withSuffix("t"));

	private final SliderSetting releaseDelayTicks = new SliderSetting(
		"Release Swap Delay",
		"Ticks to wait after releasing Jump before equipping Chestplate (0 = instant, 1-2 = stricter servers).",
		0, 0, 5, 1, ValueDisplay.INTEGER.withSuffix("t"));

	private final SliderSetting swapCooldownMs = new SliderSetting(
		"Swap Cooldown",
		"Minimum time between armor swaps to prevent server rollbacks.", 180,
		0, 1000, 10, ValueDisplay.INTEGER.withSuffix("ms"));

	private final CheckboxSetting hotbarOnly = new CheckboxSetting(
		"Hotbar Only",
		"Only searches hotbar slots (0-8) for Elytra and Chestplate.", false);

	private final CheckboxSetting serverRetry = new CheckboxSetting(
		"Server Anti-Glitch Retry",
		"Automatically retries equipping your Chestplate if server lag reverts the swap.",
		true);

	private boolean swapBackArmed;
	private boolean pendingChestplateSwap;
	private boolean wasJumpDown;
	private boolean wasFallFlying;
	private int pendingGlideTicks = -1;
	private int releaseWaitTicks;
	private int glidePacketCooldown;
	private int retryWaitTicks;
	private int retriesLeft;
	private long lastSwapMs;

	public AutoElytraHack()
	{
		super("AutoElytra");
		setCategory(Category.MOVEMENT);

		addSetting(holdJumpGlide);
		addSetting(minHeight);
		addSetting(glideDelayTicks);
		addSetting(releaseDelayTicks);
		addSetting(swapCooldownMs);
		addSetting(hotbarOnly);
		addSetting(serverRetry);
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
		swapBackArmed = false;
		pendingChestplateSwap = false;
		wasJumpDown = false;
		wasFallFlying = false;
		pendingGlideTicks = -1;
		releaseWaitTicks = 0;
		glidePacketCooldown = 0;
		retryWaitTicks = 0;
		retriesLeft = 0;
	}

	@Override
	public void onUpdate()
	{
		if(MC.player == null || MC.level == null || MC.gameMode == null)
		{
			resetState();
			return;
		}

		// Never fight manual armor swaps while an inventory/container is open
		if(MC.player.containerMenu != MC.player.inventoryMenu)
		{
			pendingGlideTicks = -1;
			pendingChestplateSwap = false;
			swapBackArmed = false;
			retriesLeft = 0;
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
		// If we already switched back to Chestplate, clear any pending retry state
		if(!wearingElytra)
		{
			pendingChestplateSwap = false;
			retriesLeft = 0;
			retryWaitTicks = 0;
			if(blockedSurface || !jumpDown)
				swapBackArmed = false;
		}

		// 1. Handle an active Chestplate swap-back (triggered ONLY after a hold-jump glide session)
		if(pendingChestplateSwap)
		{
			// If the player presses Jump again in mid-air while still wearing Elytra, resume gliding
			if(jumpDown && !blockedSurface && wearingElytra)
			{
				pendingChestplateSwap = false;
				retriesLeft = 0;
				swapBackArmed = true;
			}else
			{
				if(releaseWaitTicks > 0)
				{
					releaseWaitTicks--;
					return;
				}
				if(retryWaitTicks > 0)
				{
					retryWaitTicks--;
					return;
				}
				if(now - lastSwapMs < cooldown)
					return;

				int chestSlot = ShadowArmorUtils
					.findBestChestplateSlot(hotbarOnly.isChecked());
				if(chestSlot == -1)
				{
					pendingChestplateSwap = false;
					retriesLeft = 0;
					return;
				}

				if(ShadowArmorUtils.swapWithChestSlot(chestSlot))
				{
					lastSwapMs = now;
					if(serverRetry.isChecked() && retriesLeft > 0)
					{
						retriesLeft--;
						retryWaitTicks = 4;
					}else
					{
						pendingChestplateSwap = false;
					}
				}else
				{
					pendingChestplateSwap = false;
					retriesLeft = 0;
				}
				return;
			}
		}

		// 2. If Jump is released OR player touched ground/water:
		//    ONLY swap back if a hold-jump glide session was actually armed!
		//    Otherwise, leave manually equipped Elytra untouched on the ground.
		if(!jumpDown || blockedSurface)
		{
			pendingGlideTicks = -1;

			if(swapBackArmed && wearingElytra)
			{
				swapBackArmed = false;
				pendingChestplateSwap = true;
				releaseWaitTicks =
					blockedSurface ? 0 : releaseDelayTicks.getValueI();
				retriesLeft = serverRetry.isChecked() ? 5 : 0;
				retryWaitTicks = 0;

				// Try immediate swap if delay is 0 and off cooldown
				if(releaseWaitTicks == 0 && now - lastSwapMs >= cooldown)
				{
					int chestSlot = ShadowArmorUtils
						.findBestChestplateSlot(hotbarOnly.isChecked());
					if(chestSlot != -1
						&& ShadowArmorUtils.swapWithChestSlot(chestSlot))
					{
						lastSwapMs = now;
						if(serverRetry.isChecked() && retriesLeft > 0)
						{
							retriesLeft--;
							retryWaitTicks = 4;
						}else
						{
							pendingChestplateSwap = false;
						}
					}else
					{
						pendingChestplateSwap = false;
					}
				}
			}else if(blockedSurface)
			{
				swapBackArmed = false;
			}
			return;
		}

		// 3. Jump is HELD while airborne
		if(pendingGlideTicks >= 0)
		{
			if(pendingGlideTicks == 0)
			{
				pendingGlideTicks = -1;
				if(wearingElytra && !fallFlying && MC.player.canGlide())
				{
					sendStartGlide();
					glidePacketCooldown = 4;
					swapBackArmed = true;
				}
			}else
			{
				pendingGlideTicks--;
			}
			return;
		}

		// Already wearing Elytra (either manually equipped on ground or auto-swapped)
		if(wearingElytra)
		{
			if(fallFlying)
			{
				swapBackArmed = true;
				return;
			}

			// Start gliding once past the jump apex while Jump is held
			if(MC.player.canGlide() && glidePacketCooldown == 0
				&& MC.player.getDeltaMovement().y < 0.05)
			{
				sendStartGlide();
				glidePacketCooldown = 4;
				swapBackArmed = true;
			}
			return;
		}

		// Wearing Chestplate: wait until falling / past jump apex and above Min Height
		if(MC.player.getDeltaMovement().y > 0.05)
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
			swapBackArmed = true;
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
			if(wearingElytra && wasFallFlying && now - lastSwapMs >= cooldown)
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
