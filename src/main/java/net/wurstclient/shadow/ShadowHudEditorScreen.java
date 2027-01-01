package net.wurstclient.shadow;

import java.lang.reflect.Method;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.wurstclient.WurstClient;
import net.wurstclient.hacks.PvpHudHack;

public final class ShadowHudEditorScreen extends Screen
{
	private final Screen parent;
	private String draggingId;
	private int dragOffX;
	private int dragOffY;
	private boolean wasPressedDuringDrag;
	private boolean snapCenterX;
	private boolean snapCenterY;

	public ShadowHudEditorScreen(Screen parent)
	{
		super(Component.literal("Shadow HUD Editor"));
		this.parent = parent;
		ShadowHudLayout.ensureLoaded();
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX,
		int mouseY, float partialTick)
	{
		g.fill(0, 0, this.width, this.height, 0x77050608);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX,
		int mouseY, float partialTick)
	{
		g.fill(0, 0, this.width, this.height, 0x66050608);

		// Live drag tracking (works smoothly with hold-drag OR click-to-place)
		if(draggingId != null)
		{
			boolean down = isLeftMouseDown();
			if(down)
				wasPressedDuringDrag = true;

			int[] sz = PvpHudHack.getWidgetSize(draggingId);
			int nx = mouseX - dragOffX;
			int ny = mouseY - dragOffY;

			// Snap to horizontal / vertical screen center within 6px
			int centerX = (this.width - sz[0]) / 2;
			int centerY = (this.height - sz[1]) / 2;
			snapCenterX = Math.abs(nx - centerX) <= 6;
			snapCenterY = Math.abs(ny - centerY) <= 6;
			if(snapCenterX)
				nx = centerX;
			if(snapCenterY)
				ny = centerY;

			ShadowHudLayout.setPixelPos(draggingId, nx, ny, this.width,
				this.height, sz[0], sz[1]);

			if(wasPressedDuringDrag && !down)
			{
				draggingId = null;
				wasPressedDuringDrag = false;
				snapCenterX = false;
				snapCenterY = false;
				ShadowHudLayout.save();
			}
		}

		// Snap guide lines
		if(snapCenterX)
			g.fill(this.width / 2, 0, this.width / 2 + 1, this.height,
				0x99FFFFFF);
		if(snapCenterY)
			g.fill(0, this.height / 2, this.width, this.height / 2 + 1,
				0x99FFFFFF);

		// Render live preview of all PvP HUD widgets
		PvpHudHack hud = WurstClient.INSTANCE.getHax().pvpHudHack;
		hud.renderAllWidgets(g, true);

		// Highlight outlines & hover labels for each widget
		for(String id : ShadowHudLayout.ALL_WIDGETS)
		{
			int[] sz = PvpHudHack.getWidgetSize(id);
			int wx = ShadowHudLayout.getX(id, this.width, sz[0]);
			int wy = ShadowHudLayout.getY(id, this.height, sz[1]);
			boolean hover = isIn(mouseX, mouseY, wx, wy, sz[0], sz[1]);
			boolean active = id.equals(draggingId);

			int col = active ? 0xFFFFFFFF
				: (hover ? 0xAAFFFFFF : 0x44FFFFFF);
			g.fill(wx - 2, wy - 2, wx + sz[0] + 2, wy - 1, col);
			g.fill(wx - 2, wy + sz[1] + 1, wx + sz[0] + 2, wy + sz[1] + 2, col);
			g.fill(wx - 2, wy - 2, wx - 1, wy + sz[1] + 2, col);
			g.fill(wx + sz[0] + 1, wy - 2, wx + sz[0] + 2, wy + sz[1] + 2, col);

			if(hover || active)
			{
				String lbl = ShadowHudLayout.getLabel(id);
				g.text(this.font, lbl, wx, Math.max(4, wy - 11), 0xFFFFFFFF);
			}
		}

		// Top control pill: [SAVE & CLOSE] [RESET LAYOUT]
		int barW = 248;
		int barX = (this.width - barW) / 2;
		int barY = 10;
		g.fill(barX - 1, barY - 1, barX + barW + 1, barY + 25, 0x66FFFFFF);
		g.fill(barX, barY, barX + barW, barY + 24, 0xE60C0D12);

		drawBtn(g, barX + 6, barY + 4, 114, 16, "SAVE & CLOSE", mouseX,
			mouseY);
		drawBtn(g, barX + 126, barY + 4, 116, 16, "RESET LAYOUT", mouseX,
			mouseY);

		String hint = "Drag any HUD box to move • Snaps to center";
		g.text(this.font, hint, (this.width - this.font.width(hint)) / 2,
			this.height - 16, 0xFFD0D4DE);
	}

	private void drawBtn(GuiGraphicsExtractor g, int x, int y, int w, int h,
		String label, int mx, int my)
	{
		boolean hvr = isIn(mx, my, x, y, w, h);
		g.fill(x, y, x + w, y + h, hvr ? 0xFF282C38 : 0xFF161820);
		int tw = this.font.width(label);
		g.text(this.font, label, x + (w - tw) / 2, y + 4,
			hvr ? 0xFFFFFFFF : 0xFFC4C8D4);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick)
	{
		if(event.button() != 0)
			return super.mouseClicked(event, doubleClick);

		double mx = event.x();
		double my = event.y();

		// If click-dropping an active widget
		if(draggingId != null)
		{
			draggingId = null;
			wasPressedDuringDrag = false;
			snapCenterX = false;
			snapCenterY = false;
			ShadowHudLayout.save();
			return true;
		}

		int barW = 248;
		int barX = (this.width - barW) / 2;
		int barY = 10;

		if(isIn(mx, my, barX + 6, barY + 4, 114, 16))
		{
			ShadowHudLayout.save();
			PvpHudHack.showToast("HUD layout saved.");
			onClose();
			return true;
		}
		if(isIn(mx, my, barX + 126, barY + 4, 116, 16))
		{
			ShadowHudLayout.resetDefaults(true);
			PvpHudHack.showToast("HUD layout reset.");
			return true;
		}

		// Pick widget under cursor
		for(String id : ShadowHudLayout.ALL_WIDGETS)
		{
			int[] sz = PvpHudHack.getWidgetSize(id);
			int wx = ShadowHudLayout.getX(id, this.width, sz[0]);
			int wy = ShadowHudLayout.getY(id, this.height, sz[1]);
			if(isIn(mx, my, wx - 2, wy - 2, sz[0] + 4, sz[1] + 4))
			{
				draggingId = id;
				dragOffX = (int)mx - wx;
				dragOffY = (int)my - wy;
				wasPressedDuringDrag = isLeftMouseDown();
				return true;
			}
		}

		return super.mouseClicked(event, doubleClick);
	}

	private boolean isLeftMouseDown()
	{
		if(this.minecraft == null || this.minecraft.mouseHandler == null)
			return false;
		try
		{
			Method m =
				this.minecraft.mouseHandler.getClass().getMethod("isLeftPressed");
			Object r = m.invoke(this.minecraft.mouseHandler);
			return r instanceof Boolean b && b;
		}catch(Throwable ignored)
		{
			return false;
		}
	}

	@Override
	public void onClose()
	{
		ShadowHudLayout.save();
		if(this.minecraft != null)
			this.minecraft.gui.setScreen(parent);
	}

	private static boolean isIn(double mx, double my, int x, int y, int w,
		int h)
	{
		return mx >= x && mx <= x + w && my >= y && my <= y + h;
	}
}
