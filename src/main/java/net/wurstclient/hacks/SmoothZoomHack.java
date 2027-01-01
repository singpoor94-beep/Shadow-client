package net.wurstclient.hacks;

import net.wurstclient.shadow.ShadowFeatherConfig;

public final class SmoothZoomHack
{
	private static float currentFov = -1.0F;
	private static long lastNs;

	private SmoothZoomHack()
	{
	}

	public static float applySmoothFov(float targetFov)
	{
		ShadowFeatherConfig.ensureLoaded();
		if(!ShadowFeatherConfig.smoothZoomEnabled)
		{
			currentFov = targetFov;
			lastNs = System.nanoTime();
			return targetFov;
		}

		long now = System.nanoTime();
		float dt = lastNs == 0L ? 0.016F
			: Math.min(0.08F, (now - lastNs) / 1_000_000_000.0F);
		lastNs = now;

		if(currentFov < 0.0F || Math.abs(targetFov - currentFov) < 0.02F)
		{
			currentFov = targetFov;
			return targetFov;
		}

		float factor = 1.0F
			- (float)Math.exp(-ShadowFeatherConfig.smoothZoomSpeed * dt);
		currentFov += (targetFov - currentFov) * factor;
		return currentFov;
	}
}
