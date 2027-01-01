/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.hacks;

import java.util.Comparator;
import java.util.stream.Stream;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.wurstclient.Category;
import net.wurstclient.SearchTags;
import net.wurstclient.events.LeftClickListener;
import net.wurstclient.events.UpdateListener;
import net.wurstclient.hack.Hack;
import net.wurstclient.settings.CheckboxSetting;
import net.wurstclient.settings.EnumSetting;
import net.wurstclient.settings.FovSliderSetting;
import net.wurstclient.settings.SliderSetting;
import net.wurstclient.settings.SliderSetting.ValueDisplay;
import net.wurstclient.util.BlockUtils;
import net.wurstclient.util.EntityUtils;
import net.wurstclient.util.RotationUtils;

@SearchTags({"shield stun", "shield breaker", "shield disable", "axe stun",
	"stun", "disable shield"})
public final class ShieldStunHack extends Hack
	implements UpdateListener, LeftClickListener
{
	public enum TriggerMode
	{
		BOTH("Both (Auto + Click)"),
		ON_ATTACK("On Attack (Left Click)"),
		AUTO_IN_REACH("Auto In Reach");

		private final String label;

		TriggerMode(String label)
		{
			this.label = label;
		}

		@Override
		public String toString()
		{
			return label;
		}
	}

	public enum DetectMode
	{
		BLOCKING_ONLY("Blocking Only"),
		USING_SHIELD("Using Shield (Ping Safe)");

		private final String label;

		DetectMode(String label)
		{
			this.label = label;
		}

		@Override
		public String toString()
		{
			return label;
		}
	}

	private final EnumSetting<TriggerMode> triggerMode = new EnumSetting<>(
		"Trigger",
		"On Attack swaps to Axe when you left-click a blocking player. Auto In Reach disables nearby shields automatically.",
		TriggerMode.values(), TriggerMode.BOTH);

	private final EnumSetting<DetectMode> detectMode = new EnumSetting<>(
		"Shield Check",
		"Using Shield catches shield raises 1-2 ticks earlier on higher ping.",
		DetectMode.values(), DetectMode.USING_SHIELD);

	private final SliderSetting range = new SliderSetting("Reach",
		"Maximum range to automatically stun blocking players.", 3.3, 2.5, 5.0,
		0.1, ValueDisplay.DECIMAL.withSuffix("m"));

	private final FovSliderSetting fov = new FovSliderSetting(this, 85);

	private final CheckboxSetting crosshairOnly = new CheckboxSetting(
		"Crosshair Only",
		"In Auto mode, only stuns a blocking player when your crosshair is directly on them.",
		false);

	private final CheckboxSetting checkLOS = new CheckboxSetting(
		"Check Line of Sight", "Never stuns through solid walls or blocks.",
		true);

	private final SliderSetting swapDelayTicks = new SliderSetting(
		"Swap Delay",
		"Ticks to wait after equipping your Axe before stunning (1-2t recommended for strict servers).",
		1, 0, 4, 1, ValueDisplay.INTEGER.withSuffix("t"));

	private final CheckboxSetting swapBack = new CheckboxSetting("Swap Back",
		"Switches back to your previous weapon after disabling the enemy's shield.",
		true);

	private final SliderSetting swapBackDelayTicks = new SliderSetting(
		"Swap Back Delay",
		"Ticks to wait after the Axe stun hit before switching back to your weapon.",
		2, 1, 6, 1, ValueDisplay.INTEGER.withSuffix("t"));

	private final SliderSetting stunCooldownMs = new SliderSetting(
		"Stun Cooldown",
		"Minimum time between automatic shield stuns so you don't spam Axe hits.",
		650, 150, 2000, 50, ValueDisplay.INTEGER.withSuffix("ms"));

	private final CheckboxSetting playersOnly = new CheckboxSetting(
		"Players Only", "Only triggers shield stun on players.", true);

	private final CheckboxSetting pauseWhileMaceFalling = new CheckboxSetting(
		"Pause While Falling",
		"Pauses ShieldStun while gliding or mace-falling so AutoMace Stun Slam stays in control.",
		true);

	private final CheckboxSetting pauseInGui = new CheckboxSetting(
		"Pause in GUI", "Does not swap or attack while an inventory is open.",
		true);

	private static final int STAGE_IDLE = 0;
	private static final int STAGE_WAIT_STUN = 1;
	private static final int STAGE_WAIT_RESTORE = 2;

	private int stage = STAGE_IDLE;
	private int waitTicks;
	private int prevSlot = -1;
	private int axeSlot = -1;
	private Entity pendingTarget;
	private long lastStunTimeMs;

	public ShieldStunHack()
	{
		super("ShieldStun");
		setCategory(Category.COMBAT);

		addSetting(triggerMode);
		addSetting(detectMode);
		addSetting(range);
		addSetting(fov);
		addSetting(crosshairOnly);
		addSetting(checkLOS);
		addSetting(swapDelayTicks);
		addSetting(swapBack);
		addSetting(swapBackDelayTicks);
		addSetting(stunCooldownMs);
		addSetting(playersOnly);
		addSetting(pauseWhileMaceFalling);
		addSetting(pauseInGui);
	}

	@Override
	protected void onEnable()
	{
		resetState();
		EVENTS.add(UpdateListener.class, this);
		EVENTS.add(LeftClickListener.class, this);
	}

	@Override
	protected void onDisable()
	{
		EVENTS.remove(UpdateListener.class, this);
		EVENTS.remove(LeftClickListener.class, this);
		restorePrevSlot();
		resetState();
	}

	private void resetState()
	{
		stage = STAGE_IDLE;
		waitTicks = 0;
		prevSlot = -1;
		axeSlot = -1;
		pendingTarget = null;
	}

	private void restorePrevSlot()
	{
		if(swapBack.isChecked() && prevSlot >= 0 && prevSlot <= 8
			&& MC.player != null)
		{
			MC.player.getInventory().setSelectedSlot(prevSlot);
		}
		prevSlot = -1;
	}

	@Override
	public void onLeftClick(LeftClickEvent event)
	{
		if(triggerMode.getSelected() == TriggerMode.AUTO_IN_REACH)
			return;
		if(MC.player == null || MC.level == null || MC.gameMode == null)
			return;
		if(isPaused())
			return;
		if(stage != STAGE_IDLE)
			return;
		if(!(MC.hitResult instanceof EntityHitResult ehr))
			return;

		Entity target = ehr.getEntity();
		if(!isShieldTarget(target))
			return;

		Inventory inv = MC.player.getInventory();
		int bestAxe = findBestAxeSlot(inv);
		if(bestAxe == -1)
			return;

		// Already holding an Axe -> let normal click disable their shield
		if(inv.getSelectedSlot() == bestAxe)
		{
			lastStunTimeMs = System.currentTimeMillis();
			return;
		}

		// Cancel useless sword/mace hit and run strict-server Axe stun pipeline
		event.cancel();
		startStunSequence(inv, target, bestAxe);
	}

	@Override
	public void onUpdate()
	{
		if(MC.player == null || MC.level == null || MC.gameMode == null)
		{
			resetState();
			return;
		}

		if(isPaused())
		{
			if(stage != STAGE_IDLE)
			{
				restorePrevSlot();
				resetState();
			}
			return;
		}

		Inventory inv = MC.player.getInventory();
		double safeReach = AntiBanHack.getSafeReach(range.getValue());
		double reachSq = safeReach * safeReach;

		if(stage == STAGE_WAIT_STUN)
		{
			if(pendingTarget == null || !pendingTarget.isAlive()
				|| EntityUtils.distanceToHitboxSq(pendingTarget) > reachSq)
			{
				restorePrevSlot();
				resetState();
				return;
			}

			if(waitTicks > 0)
			{
				waitTicks--;
				return;
			}

			if(axeSlot < 0 || axeSlot > 8
				|| !inv.getItem(axeSlot).is(ItemTags.AXES))
				axeSlot = findBestAxeSlot(inv);

			if(axeSlot != -1)
			{
				if(inv.getSelectedSlot() != axeSlot)
				{
					inv.setSelectedSlot(axeSlot);
					waitTicks = 1;
					return;
				}
				MC.gameMode.attack(MC.player, pendingTarget);
				MC.player.swing(InteractionHand.MAIN_HAND);
				lastStunTimeMs = System.currentTimeMillis();
			}

			pendingTarget = null;
			if(swapBack.isChecked() && prevSlot != -1)
			{
				stage = STAGE_WAIT_RESTORE;
				waitTicks = Math.max(1, swapBackDelayTicks.getValueI());
			}else
			{
				resetState();
			}
			return;
		}

		if(stage == STAGE_WAIT_RESTORE)
		{
			if(waitTicks > 0)
			{
				waitTicks--;
				return;
			}
			restorePrevSlot();
			resetState();
			return;
		}

		// Auto In Reach mode
		if(triggerMode.getSelected() == TriggerMode.ON_ATTACK)
			return;

		long now = System.currentTimeMillis();
		if(now - lastStunTimeMs < stunCooldownMs.getValueI()
			+ AntiBanHack.getJitterMs())
			return;

		int bestAxe = findBestAxeSlot(inv);
		if(bestAxe == -1)
			return;

		Entity target = findAutoShieldTarget(reachSq);
		if(target == null)
			return;

		startStunSequence(inv, target, bestAxe);
	}

	private void startStunSequence(Inventory inv, Entity target, int bestAxe)
	{
		prevSlot = inv.getSelectedSlot();
		axeSlot = bestAxe;
		pendingTarget = target;

		int delay =
			Math.max(swapDelayTicks.getValueI(), AntiBanHack.getMinSwapTicks());

		if(inv.getSelectedSlot() != bestAxe)
		{
			inv.setSelectedSlot(bestAxe);
			stage = STAGE_WAIT_STUN;
			waitTicks = Math.max(1, delay);
			return;
		}

		// Already holding Axe
		MC.gameMode.attack(MC.player, target);
		MC.player.swing(InteractionHand.MAIN_HAND);
		lastStunTimeMs = System.currentTimeMillis();
		resetState();
	}

	private boolean isPaused()
	{
		boolean blockedByGui = AntiBanHack.shouldPauseInMenus()
			? MC.gui.screen() != null
			: (pauseInGui.isChecked()
				&& MC.gui.screen() instanceof AbstractContainerScreen);
		if(blockedByGui)
			return true;

		if(MC.player.isUsingItem())
			return true;

		if(pauseWhileMaceFalling.isChecked()
			&& (MC.player.isFallFlying() || MC.player.fallDistance >= 1.8F))
			return true;

		return false;
	}

	private boolean isShieldTarget(Entity e)
	{
		if(e == null || !e.isAlive() || e == MC.player)
			return false;
		if(playersOnly.isChecked() && !(e instanceof Player))
			return false;
		if(!(e instanceof LivingEntity le))
			return false;

		if(detectMode.getSelected() == DetectMode.USING_SHIELD)
		{
			return le.isBlocking()
				|| (le.isUsingItem() && le.getUseItem().is(Items.SHIELD));
		}
		return le.isBlocking();
	}

	private Entity findAutoShieldTarget(double reachSq)
	{
		if(crosshairOnly.isChecked())
		{
			if(MC.hitResult instanceof EntityHitResult ehr)
			{
				Entity e = ehr.getEntity();
				if(isShieldTarget(e)
					&& EntityUtils.distanceToHitboxSq(e) <= reachSq)
					return e;
			}
			return null;
		}

		Stream<Entity> stream = EntityUtils.getMeleeAttackableEntities()
			.filter(this::isShieldTarget)
			.filter(e -> EntityUtils.distanceToHitboxSq(e) <= reachSq)
			.filter(fov.asEntityPredicate(e -> e.getBoundingBox().getCenter()));

		if(checkLOS.isChecked())
			stream = stream.filter(
				e -> BlockUtils.hasLineOfSight(e.getBoundingBox().getCenter()));

		return stream.min(Comparator.comparingDouble(
			e -> RotationUtils.getYawPitchDistanceToLookVec(
				e.getBoundingBox().getCenter())))
			.orElse(null);
	}

	private int findBestAxeSlot(Inventory inv)
	{
		int bestSlot = -1;
		int bestScore = -1;

		for(int i = 0; i <= 8; i++)
		{
			ItemStack stack = inv.getItem(i);
			if(!stack.is(ItemTags.AXES))
				continue;

			int score = scoreAxe(stack.getItem());
			if(score > bestScore)
			{
				bestScore = score;
				bestSlot = i;
			}
		}

		return bestSlot;
	}

	private int scoreAxe(Item item)
	{
		if(item == Items.NETHERITE_AXE)
			return 60;
		if(item == Items.DIAMOND_AXE)
			return 50;
		if(item == Items.IRON_AXE)
			return 40;
		if(item == Items.STONE_AXE)
			return 30;
		if(item == Items.GOLDEN_AXE)
			return 20;
		if(item == Items.WOODEN_AXE)
			return 10;
		return 15;
	}
}
