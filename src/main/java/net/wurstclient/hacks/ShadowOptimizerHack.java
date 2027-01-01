package net.wurstclient.hacks;

import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.wurstclient.shadow.ShadowFeatherConfig;

public final class ShadowOptimizerHack
{
	private static int particleThrottleCounter;

	private ShadowOptimizerHack()
	{
	}

	public static boolean isMenuSmokeEnabled()
	{
		ShadowFeatherConfig.ensureLoaded();
		return ShadowFeatherConfig.menuSmokeAnimation
			&& ShadowFeatherConfig.smokeDensity > 0.0F;
	}

	public static boolean shouldHideEntityShadows()
	{
		ShadowFeatherConfig.ensureLoaded();
		if(!ShadowFeatherConfig.optimizerEnabled)
			return false;

		return switch(ShadowFeatherConfig.fpsProfile)
		{
			case ShadowFeatherConfig.PROFILE_MAX_FPS,
				ShadowFeatherConfig.PROFILE_BALANCED -> true;
			case ShadowFeatherConfig.PROFILE_CLEAN -> false;
			default -> ShadowFeatherConfig.hideEntityShadows;
		};
	}

	public static boolean shouldCullEntity(Entity entity)
	{
		if(entity == null)
			return false;
		ShadowFeatherConfig.ensureLoaded();
		if(!ShadowFeatherConfig.optimizerEnabled)
			return false;

		int p = ShadowFeatherConfig.fpsProfile;
		if(p == ShadowFeatherConfig.PROFILE_CLEAN)
			return false;
		if(p == ShadowFeatherConfig.PROFILE_CUSTOM
			&& !ShadowFeatherConfig.smartEntityCulling
			&& !ShadowFeatherConfig.cullDroppedItems)
			return false;

		Minecraft mc = Minecraft.getInstance();
		if(mc == null || mc.player == null || entity == mc.player)
			return false;

		double distSq = entity.distanceToSqr(mc.player);
		if(entity instanceof Player)
		{
			double safe = Math.max(16.0,
				ShadowFeatherConfig.pvpSafePlayerRadius);
			if(distSq <= safe * safe)
				return false;
			double maxP = p == ShadowFeatherConfig.PROFILE_MAX_FPS ? 56.0
				: (p == ShadowFeatherConfig.PROFILE_BALANCED ? 80.0
					: Math.max(safe, ShadowFeatherConfig.entityCullDistance));
			return distSq > maxP * maxP;
		}

		boolean cullItems = p == ShadowFeatherConfig.PROFILE_MAX_FPS
			|| p == ShadowFeatherConfig.PROFILE_BALANCED
			|| ShadowFeatherConfig.cullDroppedItems;
		if(cullItems
			&& (entity instanceof ItemEntity || entity instanceof ExperienceOrb))
		{
			double itemDist = p == ShadowFeatherConfig.PROFILE_MAX_FPS ? 14.0
				: (p == ShadowFeatherConfig.PROFILE_BALANCED ? 22.0
					: ShadowFeatherConfig.itemCullDistance);
			return distSq > itemDist * itemDist;
		}

		boolean cullGen = p == ShadowFeatherConfig.PROFILE_MAX_FPS
			|| p == ShadowFeatherConfig.PROFILE_BALANCED
			|| ShadowFeatherConfig.smartEntityCulling;
		if(!cullGen)
			return false;

		double maxDist = p == ShadowFeatherConfig.PROFILE_MAX_FPS ? 36.0
			: (p == ShadowFeatherConfig.PROFILE_BALANCED ? 52.0
				: ShadowFeatherConfig.entityCullDistance);
		if(ShadowFeatherConfig.adaptiveFps)
		{
			int fps = mc.getFps();
			if(fps > 0 && fps < ShadowFeatherConfig.targetFps * 0.75)
				maxDist = Math.max(18.0, maxDist * 0.65);
		}
		return distSq > maxDist * maxDist;
	}

	public static boolean shouldBlockParticle(ParticleOptions options)
	{
		if(options == null)
			return false;
		ShadowFeatherConfig.ensureLoaded();
		if(!ShadowFeatherConfig.optimizerEnabled)
			return false;

		int p = ShadowFeatherConfig.fpsProfile;
		if(p == ShadowFeatherConfig.PROFILE_CLEAN)
			return false;
		if(p == ShadowFeatherConfig.PROFILE_CUSTOM
			&& !ShadowFeatherConfig.pvpParticleLimiter)
			return false;

		Identifier id = BuiltInRegistries.PARTICLE_TYPE.getKey(options.getType());
		if(id == null)
			return false;
		String path = id.getPath();

		if(path.equals("crit") || path.equals("enchanted_hit")
			|| path.equals("totem_of_undying")
			|| path.equals("damage_indicator") || path.equals("sweep_attack"))
			return false;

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

		if(p == ShadowFeatherConfig.PROFILE_MAX_FPS)
		{
			particleThrottleCounter = (particleThrottleCounter + 1) & 1;
			return particleThrottleCounter == 1;
		}
		return false;
	}

	public static int getEffectiveSmokeCount(int maxCount, float currentFps)
	{
		ShadowFeatherConfig.ensureLoaded();
		if(!ShadowFeatherConfig.menuSmokeAnimation)
			return 0;
		float d = ShadowFeatherConfig.smokeDensity;
		if(d <= 0.0F)
			return 0;
		int count = Math.round(maxCount * d);
		if(ShadowFeatherConfig.optimizerEnabled
			&& ShadowFeatherConfig.adaptiveFps)
		{
			if(currentFps < ShadowFeatherConfig.targetFps * 0.65F)
				count = Math.min(count, Math.max(4, maxCount / 3));
		}
		return Math.max(0, Math.min(maxCount, count));
	}

	public static boolean isFastSmoke(float currentFps)
	{
		ShadowFeatherConfig.ensureLoaded();
		return ShadowFeatherConfig.optimizerEnabled
			&& ShadowFeatherConfig.adaptiveFps
			&& currentFps < ShadowFeatherConfig.targetFps * 0.80F;
	}
}
