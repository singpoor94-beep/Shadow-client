/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.hacks;

import java.awt.Color;

import net.wurstclient.DontBlock;
import net.wurstclient.SearchTags;
import net.wurstclient.clickgui.screens.ClickGuiScreen;
import net.wurstclient.hack.DontSaveState;
import net.wurstclient.hack.Hack;
import net.wurstclient.settings.ColorSetting;
import net.wurstclient.settings.SliderSetting;
import net.wurstclient.settings.SliderSetting.ValueDisplay;

@DontSaveState
@DontBlock
@SearchTags({"click gui", "WindowGUI", "window gui", "HackMenu", "hack menu"})
public final class ClickGuiHack extends Hack
{
	private final ColorSetting bgColor =
		new ColorSetting("Background", "Background color", new Color(0x404040));
	
	private final ColorSetting acColor =
		new ColorSetting("Accent", "Accent color", new Color(0x101010));
	
	private final ColorSetting txtColor =
		new ColorSetting("Text", "Text color", new Color(0xF0F0F0));
	
	private final SliderSetting opacity = new SliderSetting("Opacity", 0.5,
		0.15, 0.85, 0.01, ValueDisplay.PERCENTAGE);
	
	private final SliderSetting ttOpacity = new SliderSetting("Tooltip opacity",
		0.75, 0.15, 1, 0.01, ValueDisplay.PERCENTAGE);
	
	private final SliderSetting maxHeight = new SliderSetting("Max height",
		"Maximum window height\n" + "0 = no limit", 200, 0, 1000, 50,
		ValueDisplay.INTEGER);
	
	private final SliderSetting maxSettingsHeight =
		new SliderSetting("Max settings height",
			"Maximum height for settings windows\n" + "0 = no limit", 200, 0,
			1000, 50, ValueDisplay.INTEGER);
	
	public ClickGuiHack()
	{
		super("ClickGUI");
		addSetting(bgColor);
		addSetting(acColor);
		addSetting(txtColor);
		addSetting(opacity);
		addSetting(ttOpacity);
		addSetting(maxHeight);
		addSetting(maxSettingsHeight);
		addSetting(cleanUi);
		addSetting(shadowTheme);
		addSetting(uiFont);
		addSetting(logoFont);
		addSetting(showLogoIcon);
	}
	
	@Override
	protected void onEnable()
	{
		MC.gui.setScreen(new ClickGuiScreen(WURST.getGui()));
		setEnabled(false);
	}
	
	public float[] getBackgroundColor()
	{
		return shadowTheme.isChecked() ? new float[]{0.055F, 0.055F, 0.070F} : bgColor.getColorF();
	}
	
	public float[] getAccentColor()
	{
		return shadowTheme.isChecked() ? new float[]{0.18F, 0.18F, 0.22F} : acColor.getColorF();
	}
	
	public int getTextColor()
	{
		return shadowTheme.isChecked() ? 0xFFF2F2F7 : txtColor.getColorI();
	}
	
	public float getOpacity()
	{
		return shadowTheme.isChecked() ? 0.82F : opacity.getValueF();
	}
	
	public float getTooltipOpacity()
	{
		return ttOpacity.getValueF();
	}
	
	public int getMaxHeight()
	{
		return maxHeight.getValueI();
	}
	
	public int getMaxSettingsHeight()
	{
		return maxSettingsHeight.getValueI();
	}
	private final net.wurstclient.settings.CheckboxSetting cleanUi = new net.wurstclient.settings.CheckboxSetting("Clean Borderless UI", "Removes all GUI borders and outlines for a clean minimalist look.", true);
	private final net.wurstclient.settings.CheckboxSetting shadowTheme = new net.wurstclient.settings.CheckboxSetting("Shadow Dark Theme", "Applies Shadow Client obsidian monochrome UI colors.", true);

	public boolean isCleanUi()
	{
		return cleanUi.isChecked();
	}

	private final net.wurstclient.settings.EnumSetting<net.wurstclient.util.ShadowFonts.UiFont> uiFont = new net.wurstclient.settings.EnumSetting<>("UI Font", "Custom TrueType font used by Shadow Client HUD and watermark subtitle.", net.wurstclient.util.ShadowFonts.UiFont.values(), net.wurstclient.util.ShadowFonts.UiFont.SHADOW_CLEAN);
	private final net.wurstclient.settings.EnumSetting<net.wurstclient.util.ShadowFonts.LogoFont> logoFont = new net.wurstclient.settings.EnumSetting<>("Logo Font", "Evil TrueType font rendered over the black smoke animation.", net.wurstclient.util.ShadowFonts.LogoFont.values(), net.wurstclient.util.ShadowFonts.LogoFont.EVIL_METAL);

	public net.wurstclient.util.ShadowFonts.UiFont getUiFont()
	{
		return uiFont.getSelected();
	}

	public net.wurstclient.util.ShadowFonts.LogoFont getLogoFont()
	{
		return logoFont.getSelected();
	}

	private final net.wurstclient.settings.CheckboxSetting showLogoIcon = new net.wurstclient.settings.CheckboxSetting("Show Logo Icon", "Renders the Shadow Client emblem next to the HUD watermark.", true);

	public boolean isShowLogoIcon()
	{
		return showLogoIcon.isChecked();
	}
}
