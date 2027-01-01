package net.wurstclient.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.wurstclient.hacks.ShadowOptimizerHack;

@Mixin(EntityRenderer.class)
public abstract class ShadowEntityShadowMixin
{
	@Inject(method = "getShadowRadius", at = @At("HEAD"), cancellable = true)
	private void onGetShadowRadius(EntityRenderState state,
		CallbackInfoReturnable<Float> cir)
	{
		if(ShadowOptimizerHack.shouldHideEntityShadows())
			cir.setReturnValue(0.0F);
	}
}
