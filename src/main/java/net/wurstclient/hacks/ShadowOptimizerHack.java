/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.hacks;

import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.wurstclient.Category;
import net.wurstclient.SearchTags;
import net.wurstclient.WurstClient;
import net.wurstclient.hack.Hack;
import net.wurstclient.settings.CheckboxSetting;
import net.wurstclient.settings.EnumSetting;
import net.wurstclient.settings.SliderSetting;
import net.wurstclient.settings.SliderSetting.ValueDisplay;

@SearchTags({"optimizer", "performance", "fps boost", "shadow perf", "lag",
	"anti lag", "culling", "particles"})
public final class ShadowOptimizerHack extends Hack
{
	public enum FpsProfile
	{
		MAX_FPS("Max FPS (PvP)"),
		BALANCED("Balanced"),
		CLEAN_VISUALS("Clean Visuals"),
		CUSTOM("Custom");

		private final String label;

		FpsProfile(String label)
		{
			this.label = label;
		}

		@Override
		public String toString()
		{
			return label;
		}
	}

	private final EnumSetting<FpsProfile> profile = new EnumSetting<>(
		"FPS Profile",
		"1-click optimization presets. Max FPS aggressively strips lag while keeping combat players & crits visible.",
		FpsProfile.values(), FpsProfile.MAX_FPS);

	private final CheckboxSetting smartEntityCulling = new CheckboxSetting(
		"Smart Entity Culling",
		"Skips rendering distant entities for higher FPS while never culling players inside PvP safe radius.",
		true);

	private final SliderSetting entityCullDistance = new SliderSetting(
		"Entity Cull Distance",
		"Maximum render distance for non-combat entities in Custom mode.", 48,
		16, 128, 4, ValueDisplay.INTEGER.withSuffix("m"));

	private final SliderSetting pvpSafePlayerRadius = new SliderSetting(
		"PvP Safe Player Radius",
		"Players within this radius are never culled regardless of FPS load.",
		20, 12, 64, 2, ValueDisplay.INTEGER.withSuffix("m"));

	private final CheckboxSetting cullDroppedItems = new CheckboxSetting(
		"Cull Distant Items/XP",
		"Hides dropped items and XP orbs beyond the item cull radius to stop lobby & arena lag.",
		true);

	private final SliderSetting itemCullDistance = new SliderSetting(
		"Item/XP Cull Distance",
		"Maximum render distance for dropped items and XP orbs.", 18, 6, 48, 2,
		ValueDisplay.INTEGER.withSuffix("m"));

	private final CheckboxSetting pvpParticleLimiter = new CheckboxSetting(
		"PvP Particle Limiter",
		"Blocks heavy explosion smoke, Wind Charge puffs, rain, portal & block debris while keeping Crit, Sharpness & Totem particles.",
		true);

	private final CheckboxSetting hideEntityShadows = new CheckboxSetting(
		"Disable Entity Shadows",
		"Removes ground blob shadows under entities to cut GPU overdraw.",
		true);

	private final CheckboxSetting adaptiveFps = new CheckboxSetting(
		"Adaptive FPS Guard",
		"Dynamically reduces smoke complexity and non-essential entity distance when FPS dips below Target FPS.",
		true);

	private final SliderSetting targetFps = new SliderSetting("Target FPS",
		"FPS floor protected by Adaptive FPS Guard.", 60, 20, 144, 5,
		ValueDisplay.INTEGER.withSuffix(" FPS"));

	private final CheckboxSetting menuSmokeAnimation = new CheckboxSetting(
		"Menu Smoke Animation",
		"Enables the rising dark smoke animation on the Shadow Main Menu.",
		true);

	private final SliderSetting smokeDensity = new SliderSetting(
		"Smoke Density",
		"Controls Shadow Client smoke particle density (0% disables smoke).",
		0.8, 0.0, 1.0, 0.1, ValueDisplay.PERCENTAGE);

	private final CheckboxSetting fastSmoke = new CheckboxSetting(
		"Fast Smoke Mode",
		"Renders lightweight single-pass smoke particles for maximum FPS.",
		false);

	private final CheckboxSetting visualBoost = new CheckboxSetting(
		"Visual FPS Boost",
		"Automatically enables NoFog and NoVignette while ShadowOptimizer is active.",
		true);

	private static int particleThrottleCounter;

	public ShadowOptimizerHack()
	{
		super("ShadowOptimizer");
		setCategory(Category.OTHER);

		addSetting(profile);
		addSetting(smartEntityCulling);
		addSetting(entityCullDistance);
		addSetting(pvpSafePlayerRadius);
		addSetting(cullDroppedItems);
		addSetting(itemCullDistance);
		addSetting(pvpParticleLimiter);
		addSetting(hideEntityShadows);
		addSetting(adaptiveFps);
		addSetting(targetFps);
		addSetting(menuSmokeAnimation);
		addSetting(smokeDensity);
		addSetting(fastSmoke);
		addSetting(visualBoost);
	}

	@Override
	protected void onEnable()
	{
		if(visualBoost.isChecked()
			|| profile.getSelected() == FpsProfile.MAX_FPS)
		{
			setHackEnabledByName("NoFog", true);
			setHackEnabledByName("NoVignette", true);
		}
	}

	private static void setHackEnabledByName(String name, boolean state)
	{
		if(WURST.getHax() == null)
			return;

		for(Hack h : WURST.getHax().getAllHax())
		{
			if(h.getName().equalsIgnoreCase(name))
			{
				h.setEnabled(state);
				return;
			}
		}
	}

	private static ShadowOptimizerHack getInstance()
	{
		return WurstClient.INSTANCE.getHax() == null ? null
			: WurstClient.INSTANCE.getHax().shadowOptimizerHack;
	}

	public static boolean isMenuSmokeEnabled()
	{
		ShadowOptimizerHack h = getInstance();
		if(h == null || !h.isEnabled())
			return true;
		return h.menuSmokeAnimation.isChecked() && h.smokeDensity.getValue() > 0.0;
	}

	public static boolean shouldHideEntityShadows()
	{
		ShadowOptimizerHack h = getInstance();
		if(h == null || !h.isEnabled())
			return false;

		return switch(h.profile.getSelected())
		{
			case MAX_FPS, BALANCED -> true;
			case CLEAN_VISUALS -> false;
			case CUSTOM -> h.hideEntityShadows.isChecked();
		};
	}

	public static boolean shouldCullEntity(Entity entity)
	{
		if(entity == null)
			return false;

		ShadowOptimizerHack h = getInstance();
		if(h == null || !h.isEnabled())
			return false;

		FpsProfile p = h.profile.getSelected();
		if(p == FpsProfile.CLEAN_VISUALS)
			return false;
		if(p == FpsProfile.CUSTOM && !h.smartEntityCulling.isChecked()
			&& !h.cullDroppedItems.isChecked())
			return false;

		Minecraft mc = Minecraft.getInstance();
		if(mc == null || mc.player == null || entity == mc.player)
			return false;

		double distSq = entity.distanceToSqr(mc.player);

		// Hard PvP Safety Guard: never cull nearby combat players
		if(entity instanceof Player)
		{
			double safePlayerRadius = Math.max(16.0,
				h.pvpSafePlayerRadius.getValue());
			if(distSq <= safePlayerRadius * safePlayerRadius)
				return false;

			double maxPlayerDist = p == FpsProfile.MAX_FPS ? 56.0
				: (p == FpsProfile.BALANCED ? 80.0
					: Math.max(safePlayerRadius,
						h.entityCullDistance.getValue()));
			return distSq > maxPlayerDist * maxPlayerDist;
		}

		// Dropped items & XP orbs
		boolean cullItems = p == FpsProfile.MAX_FPS || p == FpsProfile.BALANCED
			|| h.cullDroppedItems.isChecked();
		if(cullItems
			&& (entity instanceof ItemEntity || entity instanceof ExperienceOrb))
		{
			double itemDist = p == FpsProfile.MAX_FPS ? 14.0
				: (p == FpsProfile.BALANCED ? 22.0
					: h.itemCullDistance.getValue());
			return distSq > itemDist * itemDist;
		}

		boolean cullGeneral = p == FpsProfile.MAX_FPS
			|| p == FpsProfile.BALANCED || h.smartEntityCulling.isChecked();
		if(!cullGeneral)
			return false;

		double maxDist = p == FpsProfile.MAX_FPS ? 36.0
			: (p == FpsProfile.BALANCED ? 52.0
				: h.entityCullDistance.getValue());

		if(h.adaptiveFps.isChecked())
		{
			int currentFps = mc.getFps();
			if(currentFps > 0 && currentFps < h.targetFps.getValueI() * 0.75)
				maxDist = Math.max(18.0, maxDist * 0.65);
		}

		return distSq > maxDist * maxDist;
	}

	public static boolean shouldBlockParticle(ParticleOptions options)
	{
		if(options == null)
			return false;

		ShadowOptimizerHack h = getInstance();
		if(h == null || !h.isEnabled())
			return false;

		FpsProfile p = h.profile.getSelected();
		if(p == FpsProfile.CLEAN_VISUALS)
			return false;
		if(p == FpsProfile.CUSTOM && !h.pvpParticleLimiter.isChecked())
			return false;

		Identifier id = BuiltInRegistries.PARTICLE_TYPE.getKey(options.getType());
		if(id == null)
			return false;

		String path = id.getPath();

		// Always keep PvP-critical hit, crit, and totem indicators
		if(path.equals("crit") || path.equals("enchanted_hit")
			|| path.equals("totem_of_undying")
			|| path.equals("damage_indicator") || path.equals("sweep_attack"))
			return false;

		// Block heavy lag-inducing particles (explosions, wind gusts, smoke, rain, portal, debris)
		boolean heavy = path.contains("explosion") || path.contains("smoke")
			|| path.contains("gust") || path.contains("campfire")
			|| path.contains("rain") || path.contains("portal")
			|| path.contains("ash") || path.contains("spore")
			|| path.contains("cloud") || path.equals("poof")
			|| path.equals("block") || path.equals("block_crumble")
			|| path.equals("dust_plume") || path.equals("squid_ink")
			|| path.equals("mycelium");

		if(heavy)
			return true;

		// In Max FPS mode, thin out remaining cosmetic ambient particles by 50%
		if(p == FpsProfile.MAX_FPS)
		{
			particleThrottleCounter = (particleThrottleCounter + 1) & 1;
			return particleThrottleCounter == 1;
		}

		return false;
	}

	public static int getEffectiveSmokeCount(int maxCount, float currentFps)
	{
		ShadowOptimizerHack h = getInstance();
		if(h == null || !h.isEnabled())
			return maxCount;

		double density = h.smokeDensity.getValue();
		if(density <= 0.0)
			return 0;

		if(h.profile.getSelected() == FpsProfile.MAX_FPS)
			density = Math.min(density, 0.55);

		int count = (int)Math.round(maxCount * density);
		if(h.adaptiveFps.isChecked())
		{
			float target = h.targetFps.getValueF();
			if(currentFps < target * 0.65F)
				count = Math.min(count, maxCount / 4);
			else if(currentFps < target * 0.90F)
				count = Math.min(count, maxCount / 2);
		}

		return Math.max(0, Math.min(maxCount, count));
	}

	public static boolean isFastSmoke(float currentFps)
	{
		ShadowOptimizerHack h = getInstance();
		if(h == null || !h.isEnabled())
			return false;

		if(h.fastSmoke.isChecked()
			|| h.profile.getSelected() == FpsProfile.MAX_FPS)
			return true;

		return h.adaptiveFps.isChecked()
			&& currentFps < h.targetFps.getValueF() * 0.85F;
	}
}
