package net.wurstclient.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Slice;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.resource.CrossFrameResourcePool;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelTargetBundle;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.resources.Identifier;
import net.wurstclient.shadow.ShadowFeatherRuntime;

@Mixin(GameRenderer.class)
public abstract class ShadowMotionBlurMixin
{
	@Shadow
	@Final
	private Minecraft minecraft;

	@Shadow
	@Final
	private RenderTarget mainRenderTarget;

	@Shadow
	@Final
	private CrossFrameResourcePool resourcePool;

	@Inject(method = "render(Lnet/minecraft/client/DeltaTracker;Z)V",
		at = @At(value = "INVOKE",
			target = "Lnet/minecraft/util/profiling/ProfilerFiller;pop()V",
			ordinal = 0),
		slice = @Slice(from = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/LevelRenderer;doEntityOutline()V")))
	private void onRenderShadowMotionBlur(DeltaTracker deltaTracker,
		boolean advanceGameTime, CallbackInfo ci)
	{
		ShadowFeatherRuntime.onFrameTick();

		Identifier effectId = ShadowFeatherRuntime.selectMotionBlurEffect();
		if(effectId == null)
			return;

		try
		{
			PostChain postChain = minecraft.getShaderManager()
				.getPostChain(effectId, LevelTargetBundle.MAIN_TARGETS);
			if(postChain != null)
				postChain.process(mainRenderTarget, resourcePool);
		}catch(Throwable ignored)
		{
		}
	}
}
