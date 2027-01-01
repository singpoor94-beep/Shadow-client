package net.wurstclient.hacks;

import net.minecraft.client.CameraType;
import net.wurstclient.Category;
import net.wurstclient.SearchTags;
import net.wurstclient.events.UpdateListener;
import net.wurstclient.hack.Hack;
import net.wurstclient.settings.CheckboxSetting;

@SearchTags({"freelook", "free look", "perspective", "360 camera", "snaplook"})
public final class FreeLookHack extends Hack implements UpdateListener
{
	private final CheckboxSetting invertPitch = new CheckboxSetting(
		"Invert Pitch", "Inverts vertical FreeLook camera movement.", false);

	private static boolean active;
	private static float freeYaw;
	private static float freePitch;
	private CameraType previousCamera = CameraType.FIRST_PERSON;

	public FreeLookHack()
	{
		super("FreeLook");
		setCategory(Category.RENDER);
		addSetting(invertPitch);
	}

	@Override
	protected void onEnable()
	{
		if(MC.player == null)
		{
			setEnabled(false);
			return;
		}
		freeYaw = MC.player.getYRot();
		freePitch = MC.player.getXRot();
		previousCamera = MC.options.getCameraType();
		if(previousCamera == CameraType.FIRST_PERSON)
			MC.options.setCameraType(CameraType.THIRD_PERSON_BACK);
		active = true;
		EVENTS.add(UpdateListener.class, this);
	}

	@Override
	protected void onDisable()
	{
		active = false;
		EVENTS.remove(UpdateListener.class, this);
		if(MC.options != null && previousCamera != null)
			MC.options.setCameraType(previousCamera);
	}

	@Override
	public void onUpdate()
	{
		if(MC.player == null)
			setEnabled(false);
	}

	public static boolean isActive()
	{
		return active;
	}

	public static float getFreeYaw()
	{
		return freeYaw;
	}

	public static float getFreePitch()
	{
		return freePitch;
	}

	public static void addMouseDelta(double deltaX, double deltaY)
	{
		FreeLookHack h = WURST.getHax() == null ? null
			: WURST.getHax().freeLookHack;
		float pitchSign = (h != null && h.invertPitch.isChecked()) ? -1.0F
			: 1.0F;
		freeYaw += (float)(deltaX * 0.15);
		freePitch = Math.max(-90.0F,
			Math.min(90.0F, freePitch + (float)(deltaY * 0.15) * pitchSign));
	}
}
