package net.wurstclient.shadow;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

public final class ShadowCosmeticsScreen extends Screen
{
	private final Screen parent;
	private int activeTab; // 0 = Skins, 1 = Capes

	public ShadowCosmeticsScreen(Screen parent, int initialTab)
	{
		super(Component.literal("Shadow Cosmetics"));
		this.parent = parent;
		this.activeTab = initialTab == 1 ? 1 : 0;
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX,
		int mouseY, float partialTick)
	{
		graphics.fill(0, 0, this.width, this.height, 0xFF07070A);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX,
		int mouseY, float partialTick)
	{
		graphics.fill(0, 0, this.width, this.height, 0xFF07070A);

		int panelW = Math.min(460, this.width - 40);
		int panelH = Math.min(260, this.height - 60);
		int px = (this.width - panelW) / 2;
		int py = (this.height - panelH) / 2;

		graphics.fill(px - 1, py - 1, px + panelW + 1, py + panelH + 1,
			0xFF2B2E38);
		graphics.fill(px, py, px + panelW, py + panelH, 0xF00E0F14);

		// Header
		graphics.text(this.font, "SHADOW COSMETICS", px + 18, py + 14,
			0xFFFFFFFF);
		graphics.fill(px + 18, py + 28, px + panelW - 18, py + 29, 0xFF262933);

		// Tab buttons
		drawTab(graphics, px + 18, py + 38, 120, 22, "SKINS", activeTab == 0,
			mouseX, mouseY);
		drawTab(graphics, px + 146, py + 38, 120, 22, "CAPES (20)",
			activeTab == 1, mouseX, mouseY);

		// Back button
		int backX = px + panelW - 78;
		int backY = py + 10;
		boolean backHover =
			isIn(mouseX, mouseY, backX, backY, 60, 16);
		graphics.fill(backX, backY, backX + 60, backY + 16,
			backHover ? 0xFF2E313D : 0xFF171920);
		graphics.text(this.font, "BACK", backX + 18, backY + 4,
			backHover ? 0xFFFFFFFF : 0xFFB8BCC6);

		// Content preview
		int bodyY = py + 76;
		if(activeTab == 0)
		{
			graphics.text(this.font, "SKIN MANAGER", px + 18, bodyY,
				0xFFFFFFFF);
			graphics.text(this.font,
				"12 Inbuilt PvP Skins + Mobile Files & Gallery Importer",
				px + 18, bodyY + 18, 0xFFB8BCC6);
			graphics.text(this.font,
				"Status: Ready for v2.0.0 Batch 2 module installation.",
				px + 18, bodyY + 38, 0xFF7B808E);
		}else
		{
			graphics.text(this.font, "ANIMATED WAVY CAPES (20 PACK)", px + 18,
				bodyY, 0xFFFFFFFF);
			graphics.text(this.font,
				"16-Segment Wavy Physics + 20 Offline Animated Capes",
				px + 18, bodyY + 18, 0xFFB8BCC6);
			graphics.text(this.font,
				"Status: Ready for v2.0.0 Batch 2 module installation.",
				px + 18, bodyY + 38, 0xFF7B808E);
		}
	}

	private void drawTab(GuiGraphicsExtractor graphics, int x, int y, int w,
		int h, String label, boolean selected, int mouseX, int mouseY)
	{
		boolean hover = isIn(mouseX, mouseY, x, y, w, h);
		int bg = selected ? 0xFF242731 : (hover ? 0xFF191B23 : 0xFF121319);
		graphics.fill(x, y, x + w, y + h, bg);
		if(selected)
			graphics.fill(x, y + h - 2, x + w, y + h, 0xFFFFFFFF);
		int tw = this.font.width(label);
		graphics.text(this.font, label, x + (w - tw) / 2, y + 7,
			selected || hover ? 0xFFFFFFFF : 0xFF9EA4B0);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick)
	{
		if(event.button() == 0)
		{
			double mx = event.x();
			double my = event.y();
			int panelW = Math.min(460, this.width - 40);
			int panelH = Math.min(260, this.height - 60);
			int px = (this.width - panelW) / 2;
			int py = (this.height - panelH) / 2;

			if(isIn(mx, my, px + 18, py + 38, 120, 22))
			{
				activeTab = 0;
				return true;
			}
			if(isIn(mx, my, px + 146, py + 38, 120, 22))
			{
				activeTab = 1;
				return true;
			}
			if(isIn(mx, my, px + panelW - 78, py + 10, 60, 16))
			{
				if(this.minecraft != null)
					this.minecraft.gui.setScreen(parent);
				return true;
			}
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public void onClose()
	{
		if(this.minecraft != null)
			this.minecraft.gui.setScreen(parent);
	}

	private static boolean isIn(double mx, double my, int x, int y, int w,
		int h)
	{
		return mx >= x && mx <= x + w && my >= y && my <= y + h;
	}
}
