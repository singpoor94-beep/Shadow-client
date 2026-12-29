/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.util;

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

	public static Component ui(String text)
	{
		if(text == null)
			return Component.empty();

		UiFont selected = WurstClient.INSTANCE.getHax() == null
			? UiFont.SHADOW_CLEAN
			: WurstClient.INSTANCE.getHax().clickGuiHack.getUiFont();

		return switch(selected)
		{
			case SHADOW_CLEAN -> Component.literal(text).withStyle(STYLE_CLEAN);
			case EVIL_METAL -> Component.literal(text).withStyle(STYLE_EVIL);
			case DARK_GOTHIC -> Component.literal(text).withStyle(STYLE_GOTHIC);
			case VANILLA -> Component.literal(text);
		};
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
