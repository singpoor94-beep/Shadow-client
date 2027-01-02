package net.wurstclient.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.wurstclient.WurstClient;
import net.wurstclient.shadow.ShadowFeatherRuntime;

@Mixin(Camera.class)
public abstract class ShadowFreeLookCameraMixin
{
	@Inject(method = "update(Lnet/minecraft/client/DeltaTracker;)V",
		at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/Camera;alignWithEntity(F)V",
			shift = At.Shift.AFTER))
	private void onShadowFreeLookUpdate(DeltaTracker deltaTracker,
		CallbackInfo ci)
	{
		ShadowFeatherRuntime.updateFreeLook();
		if(!ShadowFeatherRuntime.isFreeLookActive())
			return;
		if(WurstClient.INSTANCE.getHax() != null
			&& WurstClient.INSTANCE.getHax().freecamHack.isEnabled())
			return;

		if(!isPanoramicMode())
			setRotation(ShadowFeatherRuntime.getFreeLookYaw(),
				ShadowFeatherRuntime.getFreeLookPitch());
	}

	@Shadow
	public abstract boolean isPanoramicMode();

	@Shadow
	protected abstract void setRotation(float yaw, float pitch);
}
