package net.wurstclient.hacks;

import net.wurstclient.Category;
import net.wurstclient.SearchTags;
import net.wurstclient.hack.Hack;
import net.wurstclient.hack.HackList;
import net.wurstclient.settings.EnumSetting;

@SearchTags({"presets", "shadow presets", "watermc", "strict server", "cpvp",
	"legit", "config"})
public final class ShadowPresetsHack extends Hack
{
	public enum ServerPreset
	{
		WATERMC_MACE("WaterMC Mace"),
		STRICT_SERVER("Strict Server"),
		CPVP("CPvP (Crystal)"),
		LEGIT_VISUALS("Legit / Visuals Only");

		private final String label;

		ServerPreset(String label)
		{
			this.label = label;
		}

		@Override
		public String toString()
		{
			return label;
		}
	}

	private final EnumSetting<ServerPreset> preset = new EnumSetting<>(
		"Server Preset",
		"Toggle ShadowPresets ON to apply the selected 1-click preset.",
		ServerPreset.values(), ServerPreset.WATERMC_MACE);

	public ShadowPresetsHack()
	{
		super("ShadowPresets");
		setCategory(Category.OTHER);
		addSetting(preset);
	}

	@Override
	protected void onEnable()
	{
		applyPreset(preset.getSelected());
		setEnabled(false);
	}

	private void applyPreset(ServerPreset selected)
	{
		HackList hax = WURST.getHax();
		if(hax == null)
			return;

		// Common clean PvP visuals & FPS foundation across all presets
		hax.shadowOptimizerHack.setEnabled(true);
		hax.pvpHudHack.setEnabled(true);
		hax.noFireOverlayHack.setEnabled(true);
		hax.noHurtcamHack.setEnabled(true);
		hax.smoothZoomHack.setEnabled(true);

		switch(selected)
		{
			case WATERMC_MACE -> {
				hax.antiBanHack.setEnabled(true);
				hax.autoElytraHack.setEnabled(true);
				hax.autoMaceHack.setEnabled(true);
				hax.aimAssistHack.setEnabled(true);
				hax.shieldStunHack.setEnabled(true);
				hax.elytraHudHack.setEnabled(true);
				hax.autoTotemHack.setEnabled(true);
				hax.prePotHack.setEnabled(false);
			}
			case STRICT_SERVER -> {
				hax.antiBanHack.setEnabled(true);
				hax.autoElytraHack.setEnabled(true);
				hax.autoMaceHack.setEnabled(true);
				hax.aimAssistHack.setEnabled(true);
				hax.shieldStunHack.setEnabled(true);
				hax.elytraHudHack.setEnabled(true);
				hax.autoTotemHack.setEnabled(false);
				hax.windBounceHack.setEnabled(false);
			}
			case CPVP -> {
				hax.antiBanHack.setEnabled(true);
				hax.autoTotemHack.setEnabled(true);
				hax.prePotHack.setEnabled(true);
				hax.aimAssistHack.setEnabled(true);
				hax.shieldStunHack.setEnabled(true);
				hax.autoMaceHack.setEnabled(false);
				hax.autoElytraHack.setEnabled(false);
				hax.elytraHudHack.setEnabled(false);
			}
			case LEGIT_VISUALS -> {
				hax.autoMaceHack.setEnabled(false);
				hax.autoElytraHack.setEnabled(false);
				hax.aimAssistHack.setEnabled(false);
				hax.shieldStunHack.setEnabled(false);
				hax.spearLungeHack.setEnabled(false);
				hax.autoTotemHack.setEnabled(false);
				hax.prePotHack.setEnabled(false);
				hax.windBounceHack.setEnabled(false);
				hax.elytraHudHack.setEnabled(true);
			}
		}

		PvpHudHack.showToast("Preset Applied: " + selected.toString());
	}
}
