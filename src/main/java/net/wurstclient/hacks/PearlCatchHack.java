/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.hacks;

import java.util.HashSet;
import java.util.Set;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.wurstclient.Category;
import net.wurstclient.SearchTags;
import net.wurstclient.events.UpdateListener;
import net.wurstclient.hack.Hack;
import net.wurstclient.settings.CheckboxSetting;
import net.wurstclient.settings.EnumSetting;
import net.wurstclient.settings.SliderSetting;
import net.wurstclient.settings.SliderSetting.ValueDisplay;

@SearchTags({"pearl catch", "pearl wind", "mace pearl", "pearl combo",
	"pearl boost"})
public final class PearlCatchHack extends Hack implements UpdateListener
{
	public enum Style
	{
		TRACK_PEARL("Track Pearl (Accurate)"),
		UPWARD_CATCH("Upward Catch"),
		GROUND_BOOST("Ground Wind Boost");

		private final String label;

		Style(String label)
		{
			this.label = label;
		}

		@Override
		public String toString()
		{
			return label;
		}
	}

	public enum Mode
	{
		INSTANT("Instant (1t)"),
		FAST("Fast (2t)"),
		BALANCED("Balanced (3t)"),
		LONG("Long (4t)");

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

	private final EnumSetting<Style> style = new EnumSetting<>("Style",
		"Track Pearl tracks your thrown pearl in flight and aims the Wind Charge directly at its intercept point.",
		Style.values(), Style.TRACK_PEARL);

	private final EnumSetting<Mode> mode = new EnumSetting<>("Timing",
		"Delay preset between throwing the Ender Pearl and firing the Wind Charge.",
		Mode.values(), Mode.FAST);

	private final SliderSetting extraDelayTicks = new SliderSetting(
		"Extra Delay", "Additional ticks added on top of the timing preset.", 0,
		0, 10, 1, ValueDisplay.INTEGER.withSuffix("t"));

	private final SliderSetting leadFactor = new SliderSetting("Lead Factor",
		"Prediction multiplier for hitting the pearl mid-flight (adjust slightly for server ping).",
		1.0, 0.0, 2.0, 0.05, ValueDisplay.DECIMAL);

	private final SliderSetting pitchOffset = new SliderSetting("Pitch Offset",
		"Fine pitch adjustment in degrees (+ aims lower, - aims higher).", 0.0,
		-10.0, 10.0, 0.5, ValueDisplay.DECIMAL.withSuffix("°"));

	private final SliderSetting upwardAngle = new SliderSetting("Upward Pitch",
		"Throw angle used when Style is set to Upward Catch.", 85.0, 60.0, 90.0,
		1.0, ValueDisplay.DECIMAL.withSuffix("°"));

	private final CheckboxSetting waitForEntity = new CheckboxSetting(
		"Wait For Pearl Lock",
		"Waits up to 2 extra ticks on high ping if the pearl entity has not spawned yet.",
		true);

	private final CheckboxSetting restoreRotation = new CheckboxSetting(
		"Restore Look",
		"Restores your original camera yaw and pitch after throwing the Wind Charge.",
		true);

	private final Set<Integer> ignoredPearlIds = new HashSet<>();
	private int prevSlot = -1;
	private float prevYaw;
	private float prevPitch;
	private float throwYaw;
	private float throwPitch;
	private int stage;
	private int ticksSinceThrow;
	private int targetDelay;

	public PearlCatchHack()
	{
		super("PearlCatch");
		setCategory(Category.COMBAT);

		addSetting(style);
		addSetting(mode);
		addSetting(extraDelayTicks);
		addSetting(leadFactor);
		addSetting(pitchOffset);
		addSetting(upwardAngle);
		addSetting(waitForEntity);
		addSetting(restoreRotation);
	}

	@Override
	protected void onEnable()
	{
		if(MC.player == null || MC.level == null || MC.gameMode == null)
		{
			setEnabled(false);
			return;
		}

		Inventory inv = MC.player.getInventory();
		int pearlSlot = findItem(inv, Items.ENDER_PEARL);
		int windSlot = findItem(inv, Items.WIND_CHARGE);
		if(pearlSlot == -1 || windSlot == -1)
		{
			setEnabled(false);
			return;
		}

		ignoredPearlIds.clear();
		for(Entity e : MC.level.entitiesForRendering())
			if(isEnderPearl(e))
				ignoredPearlIds.add(e.getId());

		prevSlot = inv.getSelectedSlot();
		prevYaw = MC.player.getYRot();
		prevPitch = MC.player.getXRot();

		if(style.getSelected() == Style.UPWARD_CATCH)
			MC.player.setXRot(-upwardAngle.getValueF());

		throwYaw = MC.player.getYRot();
		throwPitch = MC.player.getXRot();

		inv.setSelectedSlot(pearlSlot);
		IMC.getGameMode().rightClickItem();
		// Pre-select Wind Charge immediately so there is zero swap lag on throw tick
		inv.setSelectedSlot(windSlot);

		int baseDelay = switch(mode.getSelected())
		{
			case INSTANT -> 1;
			case FAST -> 2;
			case BALANCED -> 3;
			case LONG -> 4;
		};
		targetDelay = baseDelay + extraDelayTicks.getValueI();
		ticksSinceThrow = 0;
		stage = 1;
		EVENTS.add(UpdateListener.class, this);
	}

	@Override
	protected void onDisable()
	{
		EVENTS.remove(UpdateListener.class, this);
		ignoredPearlIds.clear();
		stage = 0;
	}

	@Override
	public void onUpdate()
	{
		if(MC.player == null || MC.level == null || MC.gameMode == null)
		{
			setEnabled(false);
			return;
		}

		Inventory inv = MC.player.getInventory();

		if(stage == 1)
		{
			ticksSinceThrow++;
			if(ticksSinceThrow < targetDelay)
				return;

			Entity pearl = findTrackedPearl();
			if(style.getSelected() != Style.GROUND_BOOST
				&& waitForEntity.isChecked() && pearl == null
				&& ticksSinceThrow < targetDelay + 2)
				return;

			int windSlot = findItem(inv, Items.WIND_CHARGE);
			if(windSlot != -1)
			{
				applyCatchAim(pearl);
				inv.setSelectedSlot(windSlot);
				IMC.getGameMode().rightClickItem();
			}

			stage = 2;
			return;
		}

		if(restoreRotation.isChecked())
		{
			MC.player.setYRot(prevYaw);
			MC.player.setXRot(prevPitch);
		}
		if(prevSlot >= 0 && prevSlot <= 8)
			inv.setSelectedSlot(prevSlot);

		setEnabled(false);
	}

	private void applyCatchAim(Entity pearl)
	{
		if(style.getSelected() == Style.GROUND_BOOST)
		{
			MC.player.setXRot(90.0F);
			return;
		}

		double lead = leadFactor.getValue();
		float offset = pitchOffset.getValueF();

		if(pearl != null)
		{
			Vec3 eye = MC.player.getEyePosition();
			Vec3 pos = pearl.position();
			Vec3 vel = pearl.getDeltaMovement();

			// Iterative intercept solving for pearl gravity (0.03/t^2) vs Wind Charge speed (~1.5/t)
			double t = eye.distanceTo(pos) / 1.5;
			for(int k = 0; k < 3; k++)
			{
				double lt = t * lead;
				double px = pos.x + vel.x * lt;
				double py = pos.y + 0.125 + vel.y * lt - 0.5 * 0.03 * lt * lt;
				double pz = pos.z + vel.z * lt;
				double dx = px - eye.x;
				double dy = py - eye.y;
				double dz = pz - eye.z;
				t = Math.sqrt(dx * dx + dy * dy + dz * dz) / 1.5;
			}

			double lt = t * lead;
			double tx = pos.x + vel.x * lt - eye.x;
			double ty = (pos.y + 0.125 + vel.y * lt - 0.5 * 0.03 * lt * lt)
				- eye.y;
			double tz = pos.z + vel.z * lt - eye.z;
			double horiz = Math.sqrt(tx * tx + tz * tz);

			float aimYaw = (float)(Math.toDegrees(Math.atan2(tz, tx)) - 90.0);
			float aimPitch =
				(float)(-Math.toDegrees(Math.atan2(ty, horiz))) + offset;
			aimPitch = Math.max(-90.0F, Math.min(90.0F, aimPitch));

			MC.player.setYRot(aimYaw);
			MC.player.setXRot(aimPitch);
			return;
		}

		// Analytical fallback if pearl entity hasn't synced yet
		double cosPitch = Math.cos(Math.toRadians(throwPitch));
		double dropDeg = Math.toDegrees(
			Math.atan2(0.03 * ticksSinceThrow * cosPitch * lead, 1.5));
		float aimPitch =
			Math.max(-90.0F, Math.min(90.0F, throwPitch + (float)dropDeg + offset));
		MC.player.setYRot(throwYaw);
		MC.player.setXRot(aimPitch);
	}

	private Entity findTrackedPearl()
	{
		Entity best = null;
		double bestDistSq = 256.0;
		for(Entity e : MC.level.entitiesForRendering())
		{
			if(!isEnderPearl(e))
				continue;
			if(ignoredPearlIds.contains(e.getId()))
				continue;
			double dSq = e.distanceToSqr(MC.player);
			if(dSq < bestDistSq)
			{
				bestDistSq = dSq;
				best = e;
			}
		}
		return best;
	}

	private boolean isEnderPearl(Entity e)
	{
		String id = e.getType().getDescriptionId().toLowerCase();
		return id.contains("ender_pearl") || id.contains("enderpearl");
	}

	private int findItem(Inventory inv, Item item)
	{
		for(int i = 0; i <= 8; i++)
			if(inv.getItem(i).is(item))
				return i;
		return -1;
	}
}
