package net.wurstclient.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.wurstclient.shadow.ShadowFeatherRuntime;

@Mixin(Entity.class)
public abstract class ShadowFreeLookMixin
{
	@Inject(method = "turn(DD)V", at = @At("HEAD"), cancellable = true)
	private void onTurn(double yRot, double xRot, CallbackInfo ci)
	{
		Minecraft mc = Minecraft.getInstance();
		if(mc != null && (Object)this == mc.player
			&& ShadowFeatherRuntime.isFreeLookConsumingMouse())
		{
			ShadowFeatherRuntime.addFreeLookDelta(yRot, xRot);
			ci.cancel();
		}
	}
}
