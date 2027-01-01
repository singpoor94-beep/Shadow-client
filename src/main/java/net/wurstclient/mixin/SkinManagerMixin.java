package net.wurstclient.mixin;

import org.spongepowered.asm.mixin.Mixin;

import net.minecraft.client.resources.SkinManager;

@Mixin(SkinManager.class)
public abstract class SkinManagerMixin
{
	// Shadow Client v2.0.0 handles offline skins & 20 animated capes locally via ShadowPlayerInfoMixin.
}
