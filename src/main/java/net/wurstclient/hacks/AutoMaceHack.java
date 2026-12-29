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
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.wurstclient.Category;
import net.wurstclient.SearchTags;
import net.wurstclient.events.UpdateListener;
import net.wurstclient.hack.Hack;
import net.wurstclient.settings.CheckboxSetting;
import net.wurstclient.settings.EnumSetting;
import net.wurstclient.settings.FovSliderSetting;
import net.wurstclient.settings.SliderSetting;
import net.wurstclient.settings.SliderSetting.ValueDisplay;
import net.wurstclient.settings.SwingHandSetting;
import net.wurstclient.settings.SwingHandSetting.SwingHand;
import net.wurstclient.settings.filterlists.EntityFilterList;
import net.wurstclient.settings.filters.*;
import net.wurstclient.util.BlockUtils;
import net.wurstclient.util.EntityUtils;
import net.wurstclient.util.RotationUtils;

@SearchTags({"auto mace", "mace swap", "mace smash", "breach swap",
	"elytra mace"})
public final class AutoMaceHack extends Hack implements UpdateListener
{
	public enum Mode
	{
		AUTO_ATTACK("Auto Attack"),
		SWAP_ONLY("Swap Only");

		private final String name;

		Mode(String name)
		{
			this.name = name;
		}

		@Override
		public String toString()
		{
			return name;
		}
	}

	private final EnumSetting<Mode> mode = new EnumSetting<>("Mode",
		"Auto Attack swaps to Mace (and optional Axe) and smashes automatically. Swap Only equips Mace while falling without swinging.",
		Mode.values(), Mode.AUTO_ATTACK);

	private final SliderSetting minFallHeight = new SliderSetting(
		"Min Fall Height",
		"Minimum fall distance required before activating (1.5m triggers vanilla Mace smash).",
		1.5, 0.5, 25.0, 0.1, ValueDisplay.DECIMAL.withSuffix("m"));

	private final SliderSetting reach = new SliderSetting("Reach",
		"Maximum distance to acquire a target.", 3.0, 2.0, 5.0, 0.05,
		ValueDisplay.DECIMAL.withSuffix("m"));

	private final FovSliderSetting fov = new FovSliderSetting(this, 75);

	private final CheckboxSetting crosshairOnly = new CheckboxSetting(
		"Crosshair Only",
		"Only triggers when your crosshair is directly on the target's hitbox.",
		false);

	private final SliderSetting attackDelayMs = new SliderSetting(
		"Attack Delay", "Minimum delay between Mace attacks.", 120, 0, 1000, 10,
		ValueDisplay.INTEGER.withSuffix("ms"));

	private final SliderSetting minCooldown = new SliderSetting("Min Cooldown",
		"Minimum attack charge required before swinging (0% ignores cooldown).",
		0.85, 0.0, 1.0, 0.05, ValueDisplay.PERCENTAGE);

	private final SliderSetting swapDelayTicks = new SliderSetting(
		"Swap Delay",
		"Ticks to wait after switching to Mace or Axe before attacking.", 1, 0,
		4, 1, ValueDisplay.INTEGER.withSuffix("t"));

	private final CheckboxSetting swapBack = new CheckboxSetting("Swap Back",
		"Restores your previous hotbar slot after attacking or landing.", true);

	private final SliderSetting swapBackDelayMs = new SliderSetting(
		"Swap-Back Delay",
		"Delay after attacking before restoring your previous slot.", 80, 0,
		600, 10, ValueDisplay.INTEGER.withSuffix("ms"));

	private final CheckboxSetting shieldBreak = new CheckboxSetting(
		"Shield Break",
		"Uses a hotbar Axe to disable a blocking target's shield before smashing with Mace.",
		true);

	private final CheckboxSetting allowWhileGliding = new CheckboxSetting(
		"Allow While Gliding",
		"Allows AutoMace to trigger during Elytra dive attacks.", true);

	private final CheckboxSetting checkLOS = new CheckboxSetting(
		"Check line of sight",
		"Requires an unobstructed line of sight to the target.", true);

	private final CheckboxSetting pauseInGui = new CheckboxSetting("Pause in GUI",
		"Blocks AutoMace while an inventory or container screen is open.",
		true);

	private final SwingHandSetting swingHand = new SwingHandSetting(
		SwingHandSetting.genericCombatDescription(this), SwingHand.CLIENT);

	private final EntityFilterList entityFilters =
		new EntityFilterList(FilterPlayersSetting.genericCombat(false),
			FilterCreativeSetting.genericCombat(true),
			FilterSleepingSetting.genericCombat(false),
			FilterFlyingSetting.genericCombat(0),
			FilterHostileSetting.genericCombat(false),
			FilterNeutralSetting
				.genericCombat(AttackDetectingEntityFilter.Mode.OFF),
			FilterPassiveSetting.genericCombat(true),
			FilterPassiveWaterSetting.genericCombat(true),
			FilterBabiesSetting.genericCombat(true),
			FilterBatsSetting.genericCombat(true),
			FilterSlimesSetting.genericCombat(true),
			FilterPetsSetting.genericCombat(true),
			FilterVillagersSetting.genericCombat(true),
			FilterZombieVillagersSetting.genericCombat(true),
			FilterGolemsSetting.genericCombat(false),
			FilterPiglinsSetting
				.genericCombat(AttackDetectingEntityFilter.Mode.OFF),
			FilterZombiePiglinsSetting
				.genericCombat(AttackDetectingEntityFilter.Mode.OFF),
			FilterEndermenSetting
				.genericCombat(AttackDetectingEntityFilter.Mode.OFF),
			FilterShulkersSetting.genericCombat(false),
			FilterInvisibleSetting.genericCombat(true),
			FilterNamedSetting.genericCombat(false),
			FilterProjectilesSetting.genericCombat(false),
			FilterArmorStandsSetting.genericCombat(true),
			FilterCrystalsSetting.genericCombat(true),
			FilterInteractionsSetting.genericCombat(true));

	private int previousSlot = -1;
	private boolean pendingSwapBack;
	private long swapBackAtMs;
	private boolean pendingAttack;
	private boolean pendingShieldBreak;
	private Entity pendingTarget;
	private int attackWaitTicks;
	private long lastAttackTimeMs;

	public AutoMaceHack()
	{
		super("AutoMace");
		setCategory(Category.COMBAT);

		addSetting(mode);
		addSetting(minFallHeight);
		addSetting(reach);
		addSetting(fov);
		addSetting(crosshairOnly);
		addSetting(attackDelayMs);
		addSetting(minCooldown);
		addSetting(swapDelayTicks);
		addSetting(swapBack);
		addSetting(swapBackDelayMs);
		addSetting(shieldBreak);
		addSetting(allowWhileGliding);
		addSetting(checkLOS);
		addSetting(pauseInGui);
		addSetting(swingHand);

		entityFilters.forEach(this::addSetting);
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
		if(MC.player != null && previousSlot >= 0 && previousSlot <= 8
			&& swapBack.isChecked())
			MC.player.getInventory().setSelectedSlot(previousSlot);
		resetState();
	}

	private void resetState()
	{
		previousSlot = -1;
		pendingSwapBack = false;
		pendingAttack = false;
		pendingShieldBreak = false;
		pendingTarget = null;
		attackWaitTicks = 0;
	}

	@Override
	public void onUpdate()
	{
		if(MC.player == null || MC.level == null || MC.gameMode == null)
			return;

		long now = System.currentTimeMillis();
		Inventory inv = MC.player.getInventory();

		if(pendingSwapBack && now >= swapBackAtMs)
		{
			if(previousSlot >= 0 && previousSlot <= 8)
				inv.setSelectedSlot(previousSlot);
			previousSlot = -1;
			pendingSwapBack = false;
		}

		boolean blockedByGui = AntiBanHack.shouldPauseInMenus()
			? MC.gui.screen() != null
			: (pauseInGui.isChecked()
				&& MC.gui.screen() instanceof AbstractContainerScreen);
		if(blockedByGui)
			return;

		double effectiveReach = AntiBanHack.getSafeReach(reach.getValue());
		double reachSq = effectiveReach * effectiveReach;

		// Process queued Axe -> Mace shield break or delayed Mace smash
		if(pendingAttack)
		{
			if(pendingTarget == null || !pendingTarget.isAlive()
				|| EntityUtils.distanceToHitboxSq(pendingTarget) > reachSq)
			{
				pendingAttack = false;
				pendingShieldBreak = false;
				pendingTarget = null;
				scheduleSwapBack(now);
				return;
			}

			if(--attackWaitTicks > 0)
				return;

			int maceSlot = findMaceSlot(inv);
			if(pendingShieldBreak)
			{
				int axeSlot = findBestAxeSlot(inv);
				if(axeSlot != -1)
				{
					inv.setSelectedSlot(axeSlot);
					MC.gameMode.attack(MC.player, pendingTarget);
					swingHand.swing(InteractionHand.MAIN_HAND);
					lastAttackTimeMs = now;
				}

				if(maceSlot != -1)
				{
					inv.setSelectedSlot(maceSlot);
					pendingShieldBreak = false;
					attackWaitTicks = Math.max(1, Math.max(
						swapDelayTicks.getValueI(),
						AntiBanHack.getMinSwapTicks()));
				}else
				{
					pendingAttack = false;
					pendingShieldBreak = false;
					pendingTarget = null;
					scheduleSwapBack(now);
				}
				return;
			}

			if(maceSlot != -1)
			{
				inv.setSelectedSlot(maceSlot);
				MC.gameMode.attack(MC.player, pendingTarget);
				swingHand.swing(InteractionHand.MAIN_HAND);
				lastAttackTimeMs = now;
			}

			pendingAttack = false;
			pendingTarget = null;
			scheduleSwapBack(now);
			return;
		}

		boolean gliding = MC.player.isFallFlying();
		boolean fallValid = !MC.player.onGround() && !MC.player.isInWater()
			&& (MC.player.fallDistance >= minFallHeight.getValue()
				|| (allowWhileGliding.isChecked() && gliding));

		if(!fallValid)
		{
			if(previousSlot >= 0 && swapBack.isChecked() && !pendingSwapBack)
			{
				inv.setSelectedSlot(previousSlot);
				previousSlot = -1;
			}
			return;
		}

		int maceSlot = findMaceSlot(inv);
		if(maceSlot == -1)
			return;

		Entity target = findTarget(effectiveReach, reachSq);
		if(target == null)
			return;

		if(mode.getSelected() == Mode.SWAP_ONLY)
		{
			if(inv.getSelectedSlot() != maceSlot)
			{
				if(previousSlot == -1)
					previousSlot = inv.getSelectedSlot();
				pendingSwapBack = false;
				inv.setSelectedSlot(maceSlot);
			}
			return;
		}

		long minAttackDelay =
			attackDelayMs.getValueI() + AntiBanHack.getJitterMs();
		if(now - lastAttackTimeMs < minAttackDelay)
			return;

		if(minCooldown.getValue() > 0.0
			&& MC.player.getAttackStrengthScale(0.5F) < minCooldown.getValue())
			return;

		boolean needsShieldBreak = shieldBreak.isChecked()
			&& target instanceof LivingEntity le && le.isBlocking();
		if(needsShieldBreak)
		{
			int axeSlot = findBestAxeSlot(inv);
			if(axeSlot != -1)
			{
				if(previousSlot == -1 && inv.getSelectedSlot() != axeSlot)
					previousSlot = inv.getSelectedSlot();
				pendingSwapBack = false;
				inv.setSelectedSlot(axeSlot);
				pendingAttack = true;
				pendingShieldBreak = true;
				pendingTarget = target;
				attackWaitTicks = Math.max(1, Math
					.max(swapDelayTicks.getValueI(),
						AntiBanHack.getMinSwapTicks()));
				return;
			}
		}

		int delay = Math.max(swapDelayTicks.getValueI(),
			AntiBanHack.getMinSwapTicks());
		if(inv.getSelectedSlot() != maceSlot)
		{
			if(previousSlot == -1)
				previousSlot = inv.getSelectedSlot();
			pendingSwapBack = false;
			inv.setSelectedSlot(maceSlot);

			if(delay > 0)
			{
				pendingAttack = true;
				pendingShieldBreak = false;
				pendingTarget = target;
				attackWaitTicks = delay;
				return;
			}
		}

		MC.gameMode.attack(MC.player, target);
		swingHand.swing(InteractionHand.MAIN_HAND);
		lastAttackTimeMs = now;
		scheduleSwapBack(now);
	}

	private void scheduleSwapBack(long now)
	{
		if(!swapBack.isChecked() || previousSlot < 0)
			return;

		pendingSwapBack = true;
		swapBackAtMs =
			now + swapBackDelayMs.getValueI() + AntiBanHack.getJitterMs();
	}

	private Entity findTarget(double effectiveReach, double reachSq)
	{
		Vec3 eye = MC.player.getEyePosition();
		Vec3 rayEnd = eye.add(MC.player.getLookAngle().scale(effectiveReach + 0.5));

		Stream<Entity> stream = EntityUtils.getMeleeAttackableEntities()
			.filter(e -> EntityUtils.distanceToHitboxSq(e) <= reachSq)
			.filter(fov.asEntityPredicate(e -> e.getBoundingBox().getCenter()))
			.filter(e -> !crosshairOnly.isChecked()
				|| e.getBoundingBox().clip(eye, rayEnd).isPresent())
			.filter(e -> !checkLOS.isChecked()
				|| BlockUtils.hasLineOfSight(e.getBoundingBox().getCenter()));

		stream = entityFilters.applyTo(stream);

		return stream.min(Comparator.comparingDouble(
			e -> RotationUtils.getYawPitchDistanceToLookVec(
				e.getBoundingBox().getCenter())))
			.orElse(null);
	}

	private int findMaceSlot(Inventory inv)
	{
		for(int i = 0; i <= 8; i++)
		{
			if(inv.getItem(i).is(Items.MACE))
				return i;
		}
		return -1;
	}

	private int findBestAxeSlot(Inventory inv)
	{
		int bestSlot = -1;
		int bestScore = -1;
		for(int i = 0; i <= 8; i++)
		{
			ItemStack stack = inv.getItem(i);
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
			return 6;
		if(item == Items.DIAMOND_AXE)
			return 5;
		if(item == Items.IRON_AXE)
			return 4;
		if(item == Items.STONE_AXE)
			return 3;
		if(item == Items.GOLDEN_AXE)
			return 2;
		if(item == Items.WOODEN_AXE)
			return 1;
		return -1;
	}
}
