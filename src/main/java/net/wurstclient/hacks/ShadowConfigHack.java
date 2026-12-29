/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.hacks;

import net.wurstclient.Category;
import net.wurstclient.SearchTags;
import net.wurstclient.hack.Hack;
import net.wurstclient.settings.EnumSetting;
import net.wurstclient.util.ChatUtils;
import net.wurstclient.util.ShadowProfileManager;
import net.wurstclient.util.ShadowProfileManager.Preset;

@SearchTags({"config", "profile", "preset", "shadow config", "settings"})
public final class ShadowConfigHack extends Hack
{
	public enum QuickAction
	{
		APPLY_PRESET("Apply Selected Preset"),
		SAVE_DEFAULT("Save 'default' Profile"),
		LOAD_DEFAULT("Load 'default' Profile");

		private final String label;

		QuickAction(String label)
		{
			this.label = label;
		}

		@Override
		public String toString()
		{
			return label;
		}
	}

	private final EnumSetting<QuickAction> action = new EnumSetting<>("Action",
		"Action executed when you click ShadowConfig (use .profile <save|load|list|preset> in chat for custom names).",
		QuickAction.values(), QuickAction.APPLY_PRESET);

	private final EnumSetting<Preset> preset = new EnumSetting<>("Preset",
		"Built-in Shadow Client configuration preset.", Preset.values(),
		Preset.STRICT_PVP);

	public ShadowConfigHack()
	{
		super("ShadowConfig");
		setCategory(Category.OTHER);

		addSetting(action);
		addSetting(preset);
	}

	@Override
	protected void onEnable()
	{
		try
		{
			switch(action.getSelected())
			{
				case APPLY_PRESET -> {
					Preset p = preset.getSelected();
					ShadowProfileManager.applyPreset(p);
					ChatUtils.message("[Shadow] Applied preset: " + p);
				}
				case SAVE_DEFAULT -> {
					ShadowProfileManager.saveProfile("default");
					ChatUtils.message(
						"[Shadow] Saved full config to profile 'default'.");
				}
				case LOAD_DEFAULT -> {
					ShadowProfileManager.loadProfile("default");
					ChatUtils.message(
						"[Shadow] Loaded full config from profile 'default'.");
				}
			}
		}catch(Exception e)
		{
			ChatUtils.message("[Shadow Config Error] " + e.getMessage());
		}

		setEnabled(false);
	}
}
