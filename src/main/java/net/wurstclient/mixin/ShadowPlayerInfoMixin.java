package net.wurstclient.mixin;

import java.lang.reflect.Method;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.mojang.authlib.GameProfile;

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
		if(mc == null || mc.player == null)
			return;

		PlayerInfo self = (PlayerInfo)(Object)this;
		boolean isLocal = mc.getConnection() != null
			&& mc.getConnection().getPlayerInfo(mc.player.getUUID()) == self;

		if(!isLocal)
		{
			GameProfile infoProf = self.getProfile();
			GameProfile playerProf = mc.player.getGameProfile();
			if(infoProf != null && playerProf != null)
			{
				Object idA = extractProfileField(infoProf, "id", "getId");
				Object idB = extractProfileField(playerProf, "id", "getId");
				Object nameA =
					extractProfileField(infoProf, "name", "getName");
				Object nameB =
					extractProfileField(playerProf, "name", "getName");
				if((idA != null && idA.equals(idB))
					|| (nameA instanceof String sa && nameB instanceof String sb
						&& sa.equalsIgnoreCase(sb)))
				{
					isLocal = true;
				}
			}
		}

		if(!isLocal)
			return;

		PlayerSkin original = cir.getReturnValue();
		PlayerSkin modified = ShadowCosmeticsManager.applyToPlayerSkin(original);
		if(modified != null && modified != original)
			cir.setReturnValue(modified);
	}

	@Unique
	private static Object extractProfileField(GameProfile profile, String m1,
		String m2)
	{
		try
		{
			Method m = profile.getClass().getMethod(m1);
			return m.invoke(profile);
		}catch(Throwable ignored)
		{
		}
		try
		{
			Method m = profile.getClass().getMethod(m2);
			return m.invoke(profile);
		}catch(Throwable ignored)
		{
		}
		return null;
	}
}
