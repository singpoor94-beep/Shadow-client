package net.wurstclient.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.world.entity.player.PlayerSkin;
import net.wurstclient.shadow.ShadowCosmeticsManager;

@Mixin(PlayerInfo.class)
public abstract class ShadowPlayerInfoMixin
{
	@Inject(method = "getSkin", at = @At("RETURN"), cancellable = true)
	private void onGetSkin(CallbackInfoReturnable<PlayerSkin> cir)
	{
		Minecraft mc = Minecraft.getInstance();
		if(mc == null || mc.player == null || mc.getConnection() == null)
			return;
		if(mc.getConnection().getPlayerInfo(mc.player.getUUID()) != (Object)this)
			return;

		PlayerSkin original = cir.getReturnValue();
		PlayerSkin modified = ShadowCosmeticsManager.applyToPlayerSkin(original);
		if(modified != null && modified != original)
			cir.setReturnValue(modified);
	}
}
