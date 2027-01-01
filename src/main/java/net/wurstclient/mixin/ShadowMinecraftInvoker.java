package net.wurstclient.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.client.Minecraft;

@Mixin(Minecraft.class)
public interface ShadowMinecraftInvoker
{
	@Invoker("startAttack")
	boolean shadowStartAttack();
}
