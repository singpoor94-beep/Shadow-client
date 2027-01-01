package net.wurstclient.hacks;

import java.util.Comparator;
import java.util.Optional;
import java.util.stream.Stream;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.wurstclient.Category;
import net.wurstclient.events.MouseUpdateListener;
import net.wurstclient.events.PreMotionListener;
import net.wurstclient.events.UpdateListener;
import net.wurstclient.hack.Hack;
import net.wurstclient.settings.AimAtSetting;
import net.wurstclient.settings.AimAtSetting.AimAt;
import net.wurstclient.settings.CheckboxSetting;
import net.wurstclient.settings.FovSliderSetting;
import net.wurstclient.settings.SliderSetting;
import net.wurstclient.settings.SliderSetting.ValueDisplay;
import net.wurstclient.settings.filterlists.EntityFilterList;
import net.wurstclient.settings.filters.*;
import net.wurstclient.util.BlockUtils;
import net.wurstclient.util.EntityUtils;
import net.wurstclient.util.MouseAimController;
import net.wurstclient.util.RotationUtils;
import net.wurstclient.util.text.WText;

public final class AimAssistHack extends Hack
	implements UpdateListener, PreMotionListener, MouseUpdateListener
{
	private final SliderSetting range =
		new SliderSetting("Range", 4.5, 1, 6, 0.05, ValueDisplay.DECIMAL);

	private final SliderSetting rotationSpeed =
		new SliderSetting("Rotation Speed", 300, 10, 3600, 10,
			ValueDisplay.DEGREES.withSuffix("/s"));

	private final FovSliderSetting fov = new FovSliderSetting(this, 120);

	private final CheckboxSetting hitboxAim = new CheckboxSetting("Hitbox Aim",
		"Locks onto the target hitbox without forcing aim to center or head. Free aim anywhere inside with velocity tracking.",
		true);

	private final CheckboxSetting stickyLock = new CheckboxSetting(
		"Sticky Lock",
		"Keeps tracking the current target while valid and within range.",
		true);

	private final SliderSetting trackingPrediction = new SliderSetting(
		"Hitbox Tracking",
		"How strongly aim follows target movement from your current spot inside the hitbox.",
		1.0, 0.0, 2.0, 0.05, ValueDisplay.DECIMAL);

	private final SliderSetting innerMargin = new SliderSetting("Inner Margin",
		"Small inset when pulling from outside so your crosshair enters the hitbox cleanly.",
		0.04, 0.0, 0.25, 0.01, ValueDisplay.DECIMAL);

	private final SliderSetting hitboxMargin = new SliderSetting(
		"Hitbox Expand", "Optional extra margin around the target hitbox.",
		0.0, 0.0, 0.3, 0.01, ValueDisplay.DECIMAL);

	private final AimAtSetting aimAt =
		new AimAtSetting(AimAtSetting.genericDescription(this), AimAt.CENTER);

	private final SliderSetting ignoreMouseInput =
		new SliderSetting("Ignore mouse input",
			WText.translated(
				"description.wurst.setting.generic.ignore_mouse_input",
				getName()),
			0, 0, 1, 0.01, ValueDisplay.PERCENTAGE);

	private final CheckboxSetting checkLOS =
		new CheckboxSetting("Check line of sight",
			"description.wurst.setting.aimassist.check_line_of_sight", true);

	private final CheckboxSetting aimWhileBlocking =
		new CheckboxSetting("Aim while blocking",
			"description.wurst.setting.aimassist.aim_while_blocking", true);

	private final CheckboxSetting dynamicCombatAim = new CheckboxSetting(
		"Combat Center / Idle Border",
		"While fighting, smoothly aims at the center chest area. When not fighting, tracks only the nearest hitbox border.",
		true);

	private final SliderSetting combatTimeoutMs = new SliderSetting(
		"Combat Duration",
		"How long AimAssist stays in center-chest combat mode after swinging or taking/dealing a hit.",
		1200, 200, 4000, 100, ValueDisplay.INTEGER.withSuffix("ms"));

	private final SliderSetting chestHeight = new SliderSetting(
		"Chest Aim Height",
		"Target vertical height for center chest aim during combat (68% = upper chest).",
		0.68, 0.40, 0.90, 0.02, ValueDisplay.PERCENTAGE);

	private final CheckboxSetting slotFilter = new CheckboxSetting(
		"Slot Filter",
		"Only runs AimAssist while holding one of the ticked hotbar slots below (untick Wind Charge / Ender Pearl slots).",
		true);

	private final CheckboxSetting slot1 = new CheckboxSetting("Slot 1",
		"Allow AimAssist while holding hotbar slot 1.", true);
	private final CheckboxSetting slot2 = new CheckboxSetting("Slot 2",
		"Allow AimAssist while holding hotbar slot 2.", true);
	private final CheckboxSetting slot3 = new CheckboxSetting("Slot 3",
		"Allow AimAssist while holding hotbar slot 3.", true);
	private final CheckboxSetting slot4 = new CheckboxSetting("Slot 4",
		"Allow AimAssist while holding hotbar slot 4.", true);
	private final CheckboxSetting slot5 = new CheckboxSetting("Slot 5",
		"Allow AimAssist while holding hotbar slot 5.", true);
	private final CheckboxSetting slot6 = new CheckboxSetting("Slot 6",
		"Allow AimAssist while holding hotbar slot 6.", true);
	private final CheckboxSetting slot7 = new CheckboxSetting("Slot 7",
		"Allow AimAssist while holding hotbar slot 7.", true);
	private final CheckboxSetting slot8 = new CheckboxSetting("Slot 8",
		"Allow AimAssist while holding hotbar slot 8.", true);
	private final CheckboxSetting slot9 = new CheckboxSetting("Slot 9",
		"Allow AimAssist while holding hotbar slot 9.", true);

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

	private final MouseAimController mouseAim = new MouseAimController();
	private long lastCombatTimeMs;
	private Entity target;
	private Entity lockedTarget;
	private Vec3 lastTargetPos;

	public AimAssistHack()
	{
		super("AimAssist");
		setCategory(Category.COMBAT);

		addSetting(range);
		addSetting(rotationSpeed);
		addSetting(fov);
		addSetting(hitboxAim);
		addSetting(stickyLock);
		addSetting(trackingPrediction);
		addSetting(innerMargin);
		addSetting(hitboxMargin);
		addSetting(aimAt);
		addSetting(ignoreMouseInput);
		addSetting(checkLOS);
		addSetting(aimWhileBlocking);
		addSetting(dynamicCombatAim);
		addSetting(combatTimeoutMs);
		addSetting(chestHeight);
		addSetting(slotFilter);
		addSetting(slot1);
		addSetting(slot2);
		addSetting(slot3);
		addSetting(slot4);
		addSetting(slot5);
		addSetting(slot6);
		addSetting(slot7);
		addSetting(slot8);
		addSetting(slot9);

		entityFilters.forEach(this::addSetting);
	}

	@Override
	protected void onEnable()
	{
		// disable incompatible hacks
		WURST.getHax().autoFishHack.setEnabled(false);
		WURST.getHax().clickAuraHack.setEnabled(false);
		WURST.getHax().crystalAuraHack.setEnabled(false);
		WURST.getHax().fightBotHack.setEnabled(false);
		WURST.getHax().killauraHack.setEnabled(false);
		WURST.getHax().killauraLegitHack.setEnabled(false);
		WURST.getHax().multiAuraHack.setEnabled(false);
		WURST.getHax().protectHack.setEnabled(false);
		WURST.getHax().tpAuraHack.setEnabled(false);

		EVENTS.add(UpdateListener.class, this);
		EVENTS.add(PreMotionListener.class, this);
		EVENTS.add(MouseUpdateListener.class, this);
	}

	@Override
	protected void onDisable()
	{
		EVENTS.remove(UpdateListener.class, this);
		EVENTS.remove(PreMotionListener.class, this);
		EVENTS.remove(MouseUpdateListener.class, this);
		target = null;
		lockedTarget = null;
		lastTargetPos = null;
		mouseAim.reset();
	}

	@Override
	public void onUpdate()
	{
		target = null;

		if(MC.player == null || MC.level == null)
		{
			lockedTarget = null;
			lastTargetPos = null;
			return;
		}

		// don't aim when a container/inventory screen is open
		if(AntiBanHack.shouldPauseInMenus() ? MC.gui.screen() != null : MC.gui.screen() instanceof AbstractContainerScreen)
			return;

		if(!aimWhileBlocking.isChecked() && MC.player.isUsingItem())
			return;
		if(!isAllowedHotbarSlot())
		{
			lockedTarget = null;
			lastTargetPos = null;
			mouseAim.reset();
			return;
		}

		chooseTarget();
		if(target == null)
		{
			lockedTarget = null;
			lastTargetPos = null;
			return;
		}

		if(target != lockedTarget)
		{
			lockedTarget = target;
			lastTargetPos = target.position();
		}

		WURST.getHax().autoSwordHack.setSlot(target);
	}

	private void chooseTarget()
	{
		double safeRange = AntiBanHack.getSafeReach(range.getValue()); double rangeSq = safeRange * safeRange;

		if(hitboxAim.isChecked())
		{
			if(stickyLock.isChecked() && isValidTarget(lockedTarget, rangeSq))
			{
				target = lockedTarget;
				return;
			}

			Vec3 eye = MC.player.getEyePosition();
			Vec3 look = MC.player.getLookAngle();
			double reach = AntiBanHack.getSafeReach(range.getValue()) + 1.5;
			Vec3 rayEnd = eye.add(look.scale(reach));
			double expand = hitboxMargin.getValue();

			Stream<Entity> stream = EntityUtils.getMeleeAttackableEntities()
				.filter(e -> EntityUtils.distanceToHitboxSq(e) <= rangeSq)
				.filter(fov.asEntityPredicate(this::getTargetPointForChecks))
				.filter(e -> !checkLOS.isChecked()
					|| BlockUtils.hasLineOfSight(getTargetPointForChecks(e)));

			stream = entityFilters.applyTo(stream);

			target = stream.min(Comparator.comparingDouble(e -> {
				AABB box = expand > 0 ? e.getBoundingBox().inflate(expand)
					: e.getBoundingBox();
				if(box.contains(eye) || box.clip(eye, rayEnd).isPresent())
					return -1000.0 + EntityUtils.distanceToHitboxSq(e);

				return RotationUtils
					.getYawPitchDistanceToLookVec(getTargetPointForChecks(e));
			})).orElse(null);
			return;
		}

		Stream<Entity> stream = EntityUtils.getMeleeAttackableEntities()
			.filter(e -> EntityUtils.distanceToHitboxSq(e) <= rangeSq)
			.filter(fov.asEntityPredicate(aimAt::getAimPoint))
			.filter(e -> !checkLOS.isChecked()
				|| BlockUtils.hasLineOfSight(aimAt.getAimPoint(e)));

		stream = entityFilters.applyTo(stream);

		target = stream
			.min(Comparator.comparingDouble(e -> RotationUtils
				.getYawPitchDistanceToLookVec(aimAt.getAimPoint(e))))
			.orElse(null);
	}

	private boolean isValidTarget(Entity e, double rangeSq)
	{
		if(e == null || !e.isAlive() || e == MC.player)
			return false;

		if(EntityUtils.distanceToHitboxSq(e) > rangeSq)
			return false;

		if(!fov.asEntityPredicate(this::getTargetPointForChecks).test(e))
			return false;

		if(checkLOS.isChecked()
			&& !BlockUtils.hasLineOfSight(getTargetPointForChecks(e)))
			return false;

		return entityFilters.applyTo(Stream.of(e)).findAny().isPresent();
	}

	private Vec3 getTargetPointForChecks(Entity e)
	{
		if(!hitboxAim.isChecked())
			return aimAt.getAimPoint(e);

		Vec3 eye = MC.player.getEyePosition();
		Vec3 look = MC.player.getLookAngle();
		double reach = AntiBanHack.getSafeReach(range.getValue()) + 1.5;
		AABB box = hitboxMargin.getValue() > 0
			? e.getBoundingBox().inflate(hitboxMargin.getValue())
			: e.getBoundingBox();

		Optional<Vec3> hit = box.clip(eye, eye.add(look.scale(reach)));
		if(hit.isPresent())
			return hit.get();

		return closestPointOnBoxToRay(eye, look, reach, box,
			innerMargin.getValue());
	}

	@Override
	public void onPreMotion()
	{
		if(target == null || MC.player == null || !isAllowedHotbarSlot())
		{
			mouseAim.reset();
			lastTargetPos = null;
			return;
		}

		if(!hitboxAim.isChecked())
		{
			mouseAim.tick(aimAt.getAimPoint(target), (int)AntiBanHack.getSafeAimSpeed(rotationSpeed.getValue()));
			return;
		}

		Vec3 currentPos = target.position();
		Vec3 targetMove =
			lastTargetPos == null ? Vec3.ZERO : currentPos.subtract(lastTargetPos);
		lastTargetPos = currentPos;

		Vec3 eye = MC.player.getEyePosition();
		Vec3 look = MC.player.getLookAngle();
		double reach = AntiBanHack.getSafeReach(range.getValue()) + 1.5;
		Vec3 rayEnd = eye.add(look.scale(reach));

		AABB box = hitboxMargin.getValue() > 0
			? target.getBoundingBox().inflate(hitboxMargin.getValue())
			: target.getBoundingBox();

		if(box.contains(eye))
		{
			mouseAim.reset();
			return;
		}

		double pred = trackingPrediction.getValue();
		if(dynamicCombatAim.isChecked())
		{
			long now = System.currentTimeMillis();
			boolean fightingNow = MC.options.keyAttack.isDown()
				|| MC.player.swinging || MC.player.hurtTime > 0
				|| (target instanceof LivingEntity le && le.hurtTime > 0);
			if(fightingNow)
				lastCombatTimeMs = now;

			boolean inCombat =
				(now - lastCombatTimeMs) <= combatTimeoutMs.getValueI();
			if(inCombat)
			{
				// Fighting: pull smoothly to center chest area
				AABB baseBox = target.getBoundingBox();
				double chestY = baseBox.minY
					+ (baseBox.maxY - baseBox.minY) * chestHeight.getValue();
				Vec3 chestPoint = new Vec3((baseBox.minX + baseBox.maxX) * 0.5,
					chestY, (baseBox.minZ + baseBox.maxZ) * 0.5);
				if(pred > 0.0)
					chestPoint = chestPoint.add(targetMove.scale(pred * 0.6));
				mouseAim.tick(chestPoint,
					(int)AntiBanHack.getSafeAimSpeed(rotationSpeed.getValue()));
				return;
			}

			// Not fighting: keep aim on the nearest hitbox border
			Optional<Vec3> hitIdle = box.clip(eye, rayEnd);
			if(hitIdle.isPresent())
			{
				if(pred <= 0.0 || targetMove.lengthSqr() < 1e-6)
				{
					mouseAim.reset();
					return;
				}
				Vec3 trackPoint = hitIdle.get().add(targetMove.scale(pred));
				mouseAim.tick(trackPoint,
					(int)AntiBanHack.getSafeAimSpeed(rotationSpeed.getValue()));
				return;
			}

			double borderInset = Math.min(0.02, innerMargin.getValue());
			Vec3 borderPoint =
				closestPointOnBoxToRay(eye, look, reach, box, borderInset);
			if(pred > 0.0)
				borderPoint = borderPoint.add(targetMove.scale(pred * 0.5));
			mouseAim.tick(borderPoint,
				(int)AntiBanHack.getSafeAimSpeed(rotationSpeed.getValue()));
			return;
		}

		Optional<Vec3> hit = box.clip(eye, rayEnd);
		if(hit.isPresent())
		{
			if(pred <= 0.0 || targetMove.lengthSqr() < 1e-6)
			{
				mouseAim.reset();
				return;
			}

			Vec3 trackPoint = hit.get().add(targetMove.scale(pred));
			mouseAim.tick(trackPoint, (int)AntiBanHack.getSafeAimSpeed(rotationSpeed.getValue()));
			return;
		}

		Vec3 closest = closestPointOnBoxToRay(eye, look, reach, box,
			innerMargin.getValue());
		if(pred > 0.0)
			closest = closest.add(targetMove.scale(pred * 0.5));

		mouseAim.tick(closest, (int)AntiBanHack.getSafeAimSpeed(rotationSpeed.getValue()));
	}

	@Override
	public void onMouseUpdate(MouseUpdateEvent event)
	{
		if(target != null)
			mouseAim.applyTo(event, ignoreMouseInput.getValue());
	}

	private boolean isAllowedHotbarSlot()
	{
		if(!slotFilter.isChecked() || MC.player == null)
			return true;

		return switch(MC.player.getInventory().getSelectedSlot())
		{
			case 0 -> slot1.isChecked();
			case 1 -> slot2.isChecked();
			case 2 -> slot3.isChecked();
			case 3 -> slot4.isChecked();
			case 4 -> slot5.isChecked();
			case 5 -> slot6.isChecked();
			case 6 -> slot7.isChecked();
			case 7 -> slot8.isChecked();
			case 8 -> slot9.isChecked();
			default -> false;
		};
	}

	private static Vec3 closestPointOnBoxToRay(Vec3 eye, Vec3 dir,
		double maxDist, AABB box, double inset)
	{
		double cx = (box.minX + box.maxX) * 0.5;
		double cy = (box.minY + box.maxY) * 0.5;
		double cz = (box.minZ + box.maxZ) * 0.5;

		double halfX = Math.max(0.0, (box.maxX - box.minX) * 0.5 - inset);
		double halfY = Math.max(0.0, (box.maxY - box.minY) * 0.5 - inset);
		double halfZ = Math.max(0.0, (box.maxZ - box.minZ) * 0.5 - inset);

		double minX = cx - halfX, maxX = cx + halfX;
		double minY = cy - halfY, maxY = cy + halfY;
		double minZ = cz - halfZ, maxZ = cz + halfZ;

		double px = cx, py = cy, pz = cz;
		for(int i = 0; i < 4; i++)
		{
			double t = (px - eye.x) * dir.x + (py - eye.y) * dir.y
				+ (pz - eye.z) * dir.z;
			if(t < 0.0)
				t = 0.0;
			else if(t > maxDist)
				t = maxDist;

			px = clamp(eye.x + dir.x * t, minX, maxX);
			py = clamp(eye.y + dir.y * t, minY, maxY);
			pz = clamp(eye.z + dir.z * t, minZ, maxZ);
		}

		return new Vec3(px, py, pz);
	}

	private static double clamp(double v, double min, double max)
	{
		return v < min ? min : Math.min(v, max);
	}
}
