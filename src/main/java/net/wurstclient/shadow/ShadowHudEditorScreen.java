package net.wurstclient.shadow;

import java.lang.reflect.Method;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.wurstclient.util.ShadowFonts;

public final class ShadowHudEditorScreen extends Screen
{
	private static final Identifier PANEL_TEX = Identifier
		.fromNamespaceAndPath("wurst", "textures/shadow/ui/hud_card.png");
	private static final Identifier PILL_TEX = Identifier
		.fromNamespaceAndPath("wurst", "textures/shadow/ui/btn_pill.png");
	private static final Identifier PILL_ACTIVE_TEX = Identifier
		.fromNamespaceAndPath("wurst", "textures/shadow/ui/btn_pill_active.png");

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

		if(draggingId != null)
		{
			boolean down = isLeftMouseDown();
			if(down)
				wasPressedDuringDrag = true;

			int[] sz = ShadowFeatherRuntime.getWidgetSize(draggingId);
			int nx = mouseX - dragOffX;
			int ny = mouseY - dragOffY;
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

		if(snapCenterX)
			g.fill(this.width / 2, 0, this.width / 2 + 1, this.height,
				0x88FFFFFF);
		if(snapCenterY)
			g.fill(0, this.height / 2, this.width, this.height / 2 + 1,
				0x88FFFFFF);

		ShadowFeatherRuntime.getInstance().renderAllWidgets(g, true);

		for(String id : ShadowHudLayout.ALL_WIDGETS)
		{
			int[] sz = ShadowFeatherRuntime.getWidgetSize(id);
			int wx = ShadowHudLayout.getX(id, this.width, sz[0]);
			int wy = ShadowHudLayout.getY(id, this.height, sz[1]);
			boolean hover = isIn(mouseX, mouseY, wx, wy, sz[0], sz[1]);
			boolean active = id.equals(draggingId);

			int col = active ? 0xFFFFFFFF
				: (hover ? 0xAAFFFFFF : 0x33FFFFFF);
			g.fill(wx - 1, wy - 1, wx + sz[0] + 1, wy, col);
			g.fill(wx - 1, wy + sz[1], wx + sz[0] + 1, wy + sz[1] + 1, col);
			g.fill(wx - 1, wy - 1, wx, wy + sz[1] + 1, col);
			g.fill(wx + sz[0], wy - 1, wx + sz[0] + 1, wy + sz[1] + 1, col);

			if(hover || active)
				g.text(this.font,
					ShadowFonts.clean(ShadowHudLayout.getLabel(id)), wx,
					Math.max(4, wy - 11), 0xFFFFFFFF);
		}

		int barW = 248;
		int barX = (this.width - barW) / 2;
		int barY = 10;
		blitTex(g, PANEL_TEX, barX, barY, barW, 26);

		drawBtn(g, barX + 6, barY + 4, 114, 18, "SAVE & CLOSE", mouseX,
			mouseY);
		drawBtn(g, barX + 126, barY + 4, 116, 18, "RESET LAYOUT", mouseX,
			mouseY);

		String hint = "Drag any HUD card to reposition  •  Snaps to center";
		int hw = ShadowFonts.cleanWidth(this.font, hint);
		g.text(this.font, ShadowFonts.clean(hint), (this.width - hw) / 2,
			this.height - 16, 0xFFD4DAE6);
	}

	private void drawBtn(GuiGraphicsExtractor g, int x, int y, int w, int h,
		String label, int mx, int my)
	{
		boolean hvr = isIn(mx, my, x, y, w, h);
		blitTex(g, hvr ? PILL_ACTIVE_TEX : PILL_TEX, x, y, w, h);
		int tw = ShadowFonts.cleanWidth(this.font, label);
		g.text(this.font, ShadowFonts.clean(label), x + (w - tw) / 2, y + 5,
			hvr ? 0xFF0A0B0F : 0xFFD8DEE9);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick)
	{
		if(event.button() != 0)
			return super.mouseClicked(event, doubleClick);

		double mx = event.x();
		double my = event.y();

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

		if(isIn(mx, my, barX + 6, barY + 4, 114, 18))
		{
			ShadowHudLayout.save();
			ShadowFeatherRuntime.showToast("HUD layout saved.");
			onClose();
			return true;
		}
		if(isIn(mx, my, barX + 126, barY + 4, 116, 18))
		{
			ShadowHudLayout.resetDefaults(true);
			ShadowFeatherRuntime.showToast("HUD layout reset.");
			return true;
		}

		for(String id : ShadowHudLayout.ALL_WIDGETS)
		{
			int[] sz = ShadowFeatherRuntime.getWidgetSize(id);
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

	private static void blitTex(GuiGraphicsExtractor g, Identifier tex, int x,
		int y, int w, int h)
	{
		try
		{
			g.blit(RenderPipelines.GUI_TEXTURED, tex, x, y, 0.0F, 0.0F, w, h, w,
				h);
		}catch(Throwable ignored)
		{
		}
	}

	private static boolean isIn(double mx, double my, int x, int y, int w,
		int h)
	{
		return mx >= x && mx <= x + w && my >= y && my <= y + h;
	}
}
