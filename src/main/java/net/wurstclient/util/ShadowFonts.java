/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.util;

import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.wurstclient.WurstClient;

public final class ShadowFonts
{
	public enum UiFont
	{
		SHADOW_CLEAN("Shadow Clean"),
		EVIL_METAL("Evil Metal"),
		DARK_GOTHIC("Dark Gothic"),
		VANILLA("Vanilla");

		private final String label;

		UiFont(String label)
		{
			this.label = label;
		}

		@Override
		public String toString()
		{
			return label;
		}
	}

	public enum LogoFont
	{
		EVIL_METAL("Evil Metal (TTF)"),
		DARK_GOTHIC("Dark Gothic (TTF)"),
		PIXEL_VECTOR("Classic Vector");

		private final String label;

		LogoFont(String label)
		{
			this.label = label;
		}

		@Override
		public String toString()
		{
			return label;
		}
	}

	private static final Style STYLE_EVIL = Style.EMPTY.withFont(
		new FontDescription.Resource(
			Identifier.fromNamespaceAndPath("wurst", "shadow_evil")));

	private static final Style STYLE_GOTHIC = Style.EMPTY.withFont(
		new FontDescription.Resource(
			Identifier.fromNamespaceAndPath("wurst", "shadow_gothic")));

	private static final Style STYLE_CLEAN = Style.EMPTY.withFont(
		new FontDescription.Resource(
			Identifier.fromNamespaceAndPath("wurst", "shadow_clean")));


	public static Component clean(String text)
	{
		if(text == null)
			return Component.empty();

		return Component.literal(text).withStyle(STYLE_CLEAN);
	}

	public static int cleanWidth(Font font, String text)
	{
		return font.width(clean(text));
	}

	public static Component ui(String text)
	{
		if(text == null)
			return Component.empty();

		return applyUiStyle(Component.literal(text));
	}

	public static Component ui(Component text)
	{
		if(text == null)
			return Component.empty();

		return applyUiStyle(text);
	}

	private static Component applyUiStyle(Component text)
	{
		UiFont selected = WurstClient.INSTANCE.getHax() == null
			? UiFont.SHADOW_CLEAN
			: WurstClient.INSTANCE.getHax().clickGuiHack.getUiFont();

		return switch(selected)
		{
			case SHADOW_CLEAN -> text.copy().withStyle(STYLE_CLEAN);
			case EVIL_METAL -> text.copy().withStyle(STYLE_EVIL);
			case DARK_GOTHIC -> text.copy().withStyle(STYLE_GOTHIC);
			case VANILLA -> text;
		};
	}

	public static int width(Font font, String text)
	{
		return font.width(ui(text));
	}

	public static int width(Font font, Component text)
	{
		return font.width(ui(text));
	}

	public static Component logo(String text)
	{
		if(text == null)
			return Component.empty();

		LogoFont selected = WurstClient.INSTANCE.getHax() == null
			? LogoFont.EVIL_METAL
			: WurstClient.INSTANCE.getHax().clickGuiHack.getLogoFont();

		return switch(selected)
		{
			case EVIL_METAL -> Component.literal(text).withStyle(STYLE_EVIL);
			case DARK_GOTHIC -> Component.literal(text).withStyle(STYLE_GOTHIC);
			case PIXEL_VECTOR -> Component.literal(text);
		};
	}

	public static boolean isVectorLogo()
	{
		return WurstClient.INSTANCE.getHax() != null && WurstClient.INSTANCE
			.getHax().clickGuiHack.getLogoFont() == LogoFont.PIXEL_VECTOR;
	}
}
