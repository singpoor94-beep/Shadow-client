package net.wurstclient.hacks;

import net.wurstclient.Category;
import net.wurstclient.SearchTags;
import net.wurstclient.WurstClient;
import net.wurstclient.hack.Hack;
import net.wurstclient.settings.SliderSetting;
import net.wurstclient.settings.SliderSetting.ValueDisplay;

@SearchTags({"smooth zoom", "zoom", "cinematic zoom", "optifine zoom"})
public final class SmoothZoomHack extends Hack
{
	private final SliderSetting smoothSpeed = new SliderSetting("Smooth Speed",
		"How quickly FOV eases in and out when zooming.", 12.0, 4.0, 24.0, 1.0,
		ValueDisplay.DECIMAL);

	private static float currentFov = -1.0F;
	private static long lastNs;

	public SmoothZoomHack()
	{
		super("SmoothZoom");
		setCategory(Category.RENDER);
		addSetting(smoothSpeed);
	}

	public static float applySmoothFov(float targetFov)
	{
		SmoothZoomHack h = WurstClient.INSTANCE.getHax() == null ? null
			: WurstClient.INSTANCE.getHax().smoothZoomHack;
		if(h == null || !h.isEnabled())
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

		float factor = 1.0F - (float)Math.exp(-h.smoothSpeed.getValue() * dt);
		currentFov += (targetFov - currentFov) * factor;
		return currentFov;
	}
}
