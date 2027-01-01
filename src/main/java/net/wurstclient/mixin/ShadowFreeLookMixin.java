package net.wurstclient.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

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

	@Inject(method = "getViewYRot(F)F", at = @At("HEAD"), cancellable = true)
	private void onGetViewYRot(float partialTick,
		CallbackInfoReturnable<Float> cir)
	{
		Minecraft mc = Minecraft.getInstance();
		if(mc != null && (Object)this == mc.player
			&& ShadowFeatherRuntime.isFreeLookActive())
			cir.setReturnValue(ShadowFeatherRuntime.getFreeLookYaw());
	}

	@Inject(method = "getViewXRot(F)F", at = @At("HEAD"), cancellable = true)
	private void onGetViewXRot(float partialTick,
		CallbackInfoReturnable<Float> cir)
	{
		Minecraft mc = Minecraft.getInstance();
		if(mc != null && (Object)this == mc.player
			&& ShadowFeatherRuntime.isFreeLookActive())
			cir.setReturnValue(ShadowFeatherRuntime.getFreeLookPitch());
	}
}
