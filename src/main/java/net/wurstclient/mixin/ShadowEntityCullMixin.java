package net.wurstclient.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import net.wurstclient.hacks.ShadowOptimizerHack;

@Mixin(EntityRenderDispatcher.class)
public abstract class ShadowEntityCullMixin
{
	@Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
	private <E extends Entity> void onShouldRender(E entity, Frustum frustum,
		double camX, double camY, double camZ,
		CallbackInfoReturnable<Boolean> cir)
	{
		if(ShadowOptimizerHack.shouldCullEntity(entity))
			cir.setReturnValue(false);
	}
}
