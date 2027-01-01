package net.wurstclient.util;

import java.util.Collections;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;

public final class ShadowTargetCache
{
	private static int lastTick = -1;
	private static List<Entity> cachedTargets = Collections.emptyList();

	private ShadowTargetCache()
	{
	}

	public static List<Entity> getMeleeTargets()
	{
		Minecraft mc = Minecraft.getInstance();
		if(mc == null || mc.player == null || mc.level == null)
		{
			lastTick = -1;
			cachedTargets = Collections.emptyList();
			return cachedTargets;
		}

		int tick = mc.player.tickCount;
		if(tick != lastTick)
		{
			lastTick = tick;
			cachedTargets = EntityUtils.getMeleeAttackableEntities().toList();
		}
		return cachedTargets;
	}

	public static void invalidate()
	{
		lastTick = -1;
		cachedTargets = Collections.emptyList();
	}
}
