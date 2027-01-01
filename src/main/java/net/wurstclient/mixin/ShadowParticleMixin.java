package net.wurstclient.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.core.particles.ParticleOptions;
import net.wurstclient.hacks.ShadowOptimizerHack;

@Mixin(ParticleEngine.class)
public abstract class ShadowParticleMixin
{
	@Inject(
		method = "createParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)Lnet/minecraft/client/particle/Particle;",
		at = @At("HEAD"),
		cancellable = true)
	private void onCreateParticle(ParticleOptions options, double x, double y,
		double z, double xa, double ya, double za,
		CallbackInfoReturnable<Particle> cir)
	{
		if(ShadowOptimizerHack.shouldBlockParticle(options))
			cir.setReturnValue(null);
	}
}
