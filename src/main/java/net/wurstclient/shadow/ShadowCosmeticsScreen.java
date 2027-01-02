package net.wurstclient.shadow;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.wurstclient.shadow.ShadowCosmeticsManager.CapeEntry;
import net.wurstclient.shadow.ShadowCosmeticsManager.SkinEntry;
import net.wurstclient.util.ShadowFonts;

public final class ShadowCosmeticsScreen extends Screen
{
	private record PngEntry(Path path, long modifiedMs)
	{
	}

	private static final Identifier PANEL_TEX = Identifier
		.fromNamespaceAndPath("wurst", "textures/shadow/ui/panel_glass.png");
	private static final Identifier CARD_TEX = Identifier
		.fromNamespaceAndPath("wurst", "textures/shadow/ui/card_dark.png");
	private static final Identifier CARD_HOVER_TEX = Identifier
		.fromNamespaceAndPath("wurst", "textures/shadow/ui/card_hover.png");
	private static final Identifier PILL_TEX = Identifier
		.fromNamespaceAndPath("wurst", "textures/shadow/ui/btn_pill.png");
	private static final Identifier PILL_ACTIVE_TEX = Identifier
		.fromNamespaceAndPath("wurst", "textures/shadow/ui/btn_pill_active.png");

	private final Screen parent;
	private int activeTab; // 0 = Skins, 1 = Capes
	private int scrollOffset;
	private boolean previewBackView;

	// Mobile-safe inline Files / Gallery Browser state
	private boolean browserOpen;
	private Path currentDir;
	private final List<Path> browserEntries = new ArrayList<>();
	private int browserPngCount;
	private int browserDirCount;
	private int browserScroll;
	private String statusMsg = "";
	private long statusUntilMs;

	public ShadowCosmeticsScreen(Screen parent, int initialTab)
	{
		super(Component.literal("Shadow Cosmetics"));
		this.parent = parent;
		this.activeTab = initialTab == 1 ? 1 : 0;
		ShadowCosmeticsManager.ensureInitialized();
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX,
		int mouseY, float partialTick)
	{
		graphics.fill(0, 0, this.width, this.height, 0x88040508);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX,
		int mouseY, float partialTick)
	{
		graphics.fill(0, 0, this.width, this.height, 0x77040508);

		int pad = 16;
		int panelW = Math.min(560, this.width - pad * 2);
		int panelH = Math.min(320, this.height - pad * 2);
		int px = (this.width - panelW) / 2;
		int py = (this.height - panelH) / 2;

		blitTex(graphics, PANEL_TEX, px, py, panelW, panelH);

		// Header
		drawClean(graphics, "SHADOW COSMETICS", px + 16, py + 11, 0xFFFFFFFF);
		drawButton(graphics, px + 148, py + 7, 74, 18, "SKINS", activeTab == 0,
			mouseX, mouseY);
		drawButton(graphics, px + 228, py + 7, 94, 18, "CAPES (20)",
			activeTab == 1, mouseX, mouseY);
		drawButton(graphics, px + panelW - 66, py + 7, 54, 18, "BACK", false,
			mouseX, mouseY);

		graphics.fill(px + 14, py + 30, px + panelW - 14, py + 31, 0x22FFFFFF);

		if(browserOpen)
		{
			renderFileBrowser(graphics, px, py, panelW, panelH, mouseX, mouseY);
			return;
		}

		int previewW = Math.min(164, panelW / 3);
		int listX = px + 14;
		int listY = py + 37;
		int listW = panelW - previewW - 36;
		int listH = panelH - 59;
		int prevX = listX + listW + 10;
		int prevY = listY;

		if(activeTab == 0)
		{
			renderSkinsTab(graphics, listX, listY, listW, listH, prevX, prevY,
				previewW, mouseX, mouseY);
		}else
		{
			renderCapesTab(graphics, listX, listY, listW, listH, prevX, prevY,
				previewW, mouseX, mouseY);
		}

		int footY = py + panelH - 16;
		if(System.currentTimeMillis() < statusUntilMs && !statusMsg.isEmpty())
		{
			drawClean(graphics, statusMsg, px + 14, footY, 0xFFE6ECFF);
		}else
		{
			String tip = activeTab == 0
				? "Use ^ / v or scroll  •  Import 64x64 PNG skins from Gallery or Downloads"
				: "Use ^ / v or scroll  •  20 offline animated capes with wavy physics";
			drawClean(graphics, tip, px + 14, footY, 0xFF7D8394);
		}
	}

	private void renderSkinsTab(GuiGraphicsExtractor g, int lx, int ly, int lw,
		int lh, int rx, int ry, int rw, int mx, int my)
	{
		drawButton(g, lx, ly, 140, 18, "+ IMPORT FILES / GALLERY", false, mx,
			my);
		drawButton(g, lx + 146, ly, 88, 18, "DEFAULT SKIN",
			!ShadowCosmeticsManager.isUsingCustomSkin(), mx, my);

		int gridY = ly + 24;
		int gridH = lh - 24;
		int sbW = 20;
		int gridW = lw - sbW - 6;
		int sbX = lx + gridW + 6;

		int cols = gridW >= 280 ? 3 : 2;
		int gap = 6;
		int cardW = (gridW - gap * (cols - 1)) / cols;
		int cardH = 38;
		int visibleRows = Math.max(1, gridH / (cardH + gap));

		List<SkinEntry> skins = ShadowCosmeticsManager.getAllSkins();
		int totalRows = (skins.size() + cols - 1) / cols;
		int maxScroll = Math.max(0, totalRows - visibleRows);
		scrollOffset = Math.max(0, Math.min(scrollOffset, maxScroll));

		String activeId = ShadowCosmeticsManager.isUsingCustomSkin()
			? ShadowCosmeticsManager.getSelectedSkinId() : "";

		for(int row = 0; row < visibleRows; row++)
		{
			for(int col = 0; col < cols; col++)
			{
				int idx = (row + scrollOffset) * cols + col;
				if(idx >= skins.size())
					break;

				SkinEntry skin = skins.get(idx);
				int cx = lx + col * (cardW + gap);
				int cy = gridY + row * (cardH + gap);
				boolean selected = skin.id().equals(activeId);
				boolean hovered = isIn(mx, my, cx, cy, cardW, cardH);

				blitTex(g, selected || hovered ? CARD_HOVER_TEX : CARD_TEX, cx,
					cy, cardW, cardH);
				if(selected)
					g.fill(cx + 2, cy + cardH - 2, cx + cardW - 2, cy + cardH,
						0xFFFFFFFF);

				drawSkinFace(g, skin.texture(), cx + 6, cy + 7, 3);

				String label = trim(skin.name(), cardW - 38);
				drawClean(g, label, cx + 34, cy + 10,
					selected || hovered ? 0xFFFFFFFF : 0xFFD4DAE6);
				drawClean(g, skin.custom() ? "IMPORTED" : "INBUILT", cx + 34,
					cy + 22, selected ? 0xFFC2CEEA : 0xFF747A8C);
			}
		}

		drawScrollRail(g, sbX, gridY, sbW, gridH, scrollOffset, maxScroll, "^",
			"v", mx, my);

		// Right preview card
		blitTex(g, CARD_TEX, rx, ry, rw, lh);
		drawClean(g, "SKIN PREVIEW", rx + 10, ry + 8, 0xFFB8C0D0);

		Identifier activeTex = ShadowCosmeticsManager.getActiveSkinTexture();
		if(activeTex != null)
		{
			drawFullSkinPreview(g, activeTex, rx + rw / 2, ry + 26,
				ShadowCosmeticsManager.isSlimArms(), previewBackView);
		}else
		{
			drawClean(g, "Vanilla Default", rx + 26, ry + 78, 0xFF8C92A0);
		}

		int ctrlY = ry + lh - 46;
		String armLabel = ShadowCosmeticsManager.isSlimArms()
			? "ARMS: SLIM (3px)" : "ARMS: CLASSIC (4px)";
		drawButton(g, rx + 8, ctrlY, rw - 16, 17, armLabel, false, mx, my);
		drawButton(g, rx + 8, ctrlY + 21, rw - 16, 17,
			previewBackView ? "VIEW: BACK" : "VIEW: FRONT", false, mx, my);
	}

	private void renderCapesTab(GuiGraphicsExtractor g, int lx, int ly, int lw,
		int lh, int rx, int ry, int rw, int mx, int my)
	{
		drawButton(g, lx, ly, 86, 18, "NO CAPE",
			!ShadowCosmeticsManager.isCapeEnabled(), mx, my);
		drawButton(g, lx + 92, ly, 108, 18,
			ShadowCosmeticsManager.isWavyPhysics() ? "WAVY: ON" : "WAVY: OFF",
			ShadowCosmeticsManager.isWavyPhysics(), mx, my);
		drawButton(g, lx + 206, ly, 110, 18,
			ShadowCosmeticsManager.isMatchElytra() ? "ELYTRA: MATCH"
				: "ELYTRA: OFF",
			ShadowCosmeticsManager.isMatchElytra(), mx, my);

		int gridY = ly + 24;
		int gridH = lh - 24;
		int sbW = 20;
		int gridW = lw - sbW - 6;
		int sbX = lx + gridW + 6;

		int cols = gridW >= 280 ? 3 : 2;
		int gap = 6;
		int cardW = (gridW - gap * (cols - 1)) / cols;
		int cardH = 38;
		int visibleRows = Math.max(1, gridH / (cardH + gap));

		List<CapeEntry> capes = ShadowCosmeticsManager.getAllCapes();
		int totalRows = (capes.size() + cols - 1) / cols;
		int maxScroll = Math.max(0, totalRows - visibleRows);
		scrollOffset = Math.max(0, Math.min(scrollOffset, maxScroll));

		String activeId = ShadowCosmeticsManager.isCapeEnabled()
			? ShadowCosmeticsManager.getSelectedCapeId() : "";
		int frameIdx = ShadowCosmeticsManager.getCurrentCapeFrameIndex();

		for(int row = 0; row < visibleRows; row++)
		{
			for(int col = 0; col < cols; col++)
			{
				int idx = (row + scrollOffset) * cols + col;
				if(idx >= capes.size())
					break;

				CapeEntry cape = capes.get(idx);
				int cx = lx + col * (cardW + gap);
				int cy = gridY + row * (cardH + gap);
				boolean selected = cape.id().equals(activeId);
				boolean hovered = isIn(mx, my, cx, cy, cardW, cardH);

				blitTex(g, selected || hovered ? CARD_HOVER_TEX : CARD_TEX, cx,
					cy, cardW, cardH);
				if(selected)
					g.fill(cx + 2, cy + cardH - 2, cx + cardW - 2, cy + cardH,
						0xFFFFFFFF);

				Identifier frameTex = cape.frames()[frameIdx];
				safeBlit(g, frameTex, cx + 6, cy + 3, 2, 2, 20, 32, 128, 64);

				String label = trim(cape.name(), cardW - 34);
				drawClean(g, label, cx + 30, cy + 10,
					selected || hovered ? 0xFFFFFFFF : 0xFFD4DAE6);
				drawClean(g, "#" + (idx + 1) + " ANIMATED", cx + 30, cy + 22,
					selected ? 0xFFC2CEEA : 0xFF747A8C);
			}
		}

		drawScrollRail(g, sbX, gridY, sbW, gridH, scrollOffset, maxScroll, "^",
			"v", mx, my);

		// Right wavy cape preview card
		blitTex(g, CARD_TEX, rx, ry, rw, lh);
		drawClean(g, "WAVY CAPE PREVIEW", rx + 10, ry + 8, 0xFFB8C0D0);

		Identifier activeCapeTex =
			ShadowCosmeticsManager.getActiveCapeFrameTexture();
		if(activeCapeTex != null)
		{
			drawWavyCapePreview(g, activeCapeTex, rx + rw / 2, ry + 26,
				ShadowCosmeticsManager.isWavyPhysics(),
				ShadowCosmeticsManager.getWaveStrength());
		}else
		{
			drawClean(g, "No Cape Selected", rx + 26, ry + 78, 0xFF8C92A0);
		}

		int ctrlY = ry + lh - 46;
		String windLabel = String.format("WIND: %.1fx",
			ShadowCosmeticsManager.getWaveStrength());
		String spdLabel = String.format("SPEED: %.2fx",
			ShadowCosmeticsManager.getAnimationSpeed());
		drawButton(g, rx + 8, ctrlY, rw - 16, 17, windLabel, false, mx, my);
		drawButton(g, rx + 8, ctrlY + 21, rw - 16, 17, spdLabel, false, mx, my);
	}

	private void renderFileBrowser(GuiGraphicsExtractor g, int px, int py,
		int pw, int ph, int mx, int my)
	{
		int x = px + 14;
		int y = py + 37;
		int w = pw - 28;

		drawClean(g, "IMPORT SKIN PNG (PNG FILES FIRST)", x, y, 0xFFFFFFFF);
		drawButton(g, x + w - 62, y - 2, 62, 17, "CANCEL", false, mx, my);

		int pillY = y + 20;
		List<Path> roots = ShadowCosmeticsManager.getQuickImportRoots();
		int bx = x;
		for(Path root : roots)
		{
			String lbl = labelForRoot(root);
			int bw = Math.max(66, textW(lbl) + 16);
			if(bx + bw > x + w - 58)
				break;
			boolean active = root.equals(currentDir);
			drawButton(g, bx, pillY, bw, 17, lbl, active, mx, my);
			bx += bw + 6;
		}
		drawButton(g, x + w - 54, pillY, 54, 17, ".. UP", false, mx, my);

		String pathStr = currentDir != null ? currentDir.toString() : "";
		String countStr = browserPngCount + " PNG  •  " + browserDirCount
			+ " DIR";
		int countW = textW(countStr);
		drawClean(g, trim(pathStr, Math.max(60, w - countW - 12)), x,
			pillY + 23, 0xFF8C92A0);
		drawClean(g, countStr, x + w - countW, pillY + 23,
			browserPngCount > 0 ? 0xFF7CF2B8 : 0xFF7D8394);

		int listY = pillY + 36;
		int listH = ph - (listY - py) - 22;
		int sbW = 38;
		int listW = w - sbW - 6;
		int sbX = x + listW + 6;
		int rowH = 18;
		int visible = Math.max(1, listH / rowH);
		int maxScroll = Math.max(0, browserEntries.size() - visible);
		browserScroll = Math.max(0, Math.min(browserScroll, maxScroll));

		blitTex(g, CARD_TEX, x, listY, listW, listH);

		if(browserEntries.isEmpty())
		{
			drawClean(g,
				"No PNG skins or folders here. Pick Downloads, Gallery, or Saved above.",
				x + 8, listY + 12, 0xFF8A90A2);
		}else
		{
			for(int i = 0; i < visible; i++)
			{
				int idx = i + browserScroll;
				if(idx >= browserEntries.size())
					break;
				Path entry = browserEntries.get(idx);
				int ry = listY + i * rowH;
				boolean isDir = Files.isDirectory(entry);
				boolean hover = isIn(mx, my, x, ry, listW, rowH);
				if(hover)
					g.fill(x + 2, ry, x + listW - 2, ry + rowH, 0x33FFFFFF);
				String tag = isDir ? "[DIR] " : "[PNG] ";
				int col = isDir
					? (hover ? 0xFFDCE4F5 : 0xFF94A0B8)
					: (hover ? 0xFFFFFFFF : 0xFF7CF2B8);
				drawClean(g,
					trim(tag + entry.getFileName().toString(), listW - 12),
					x + 6, ry + 5, col);
			}
		}

		// Right-side UP / DOWN scroll buttons + proportional scrollbar thumb
		drawScrollRail(g, sbX, listY, sbW, listH, browserScroll, maxScroll,
			"^ UP", "v DN", mx, my);

		if(System.currentTimeMillis() < statusUntilMs && !statusMsg.isEmpty())
			drawClean(g, statusMsg, x, py + ph - 16, 0xFFFFD080);
	}

	private void drawScrollRail(GuiGraphicsExtractor g, int x, int y, int w,
		int h, int scroll, int maxScroll, String upLabel, String dnLabel,
		int mx, int my)
	{
		int btnH = Math.min(22, Math.max(16, h / 4));
		boolean canUp = scroll > 0;
		boolean canDn = scroll < maxScroll;

		drawButton(g, x, y, w, btnH, upLabel, canUp && isIn(mx, my, x, y, w, btnH),
			mx, my);
		drawButton(g, x, y + h - btnH, w, btnH, dnLabel,
			canDn && isIn(mx, my, x, y + h - btnH, w, btnH), mx, my);

		int trackY = y + btnH + 4;
		int trackH = h - btnH * 2 - 8;
		if(trackH >= 12)
		{
			int trackX = x + w / 2 - 2;
			g.fill(trackX, trackY, trackX + 4, trackY + trackH, 0x33FFFFFF);
			if(maxScroll > 0)
			{
				int thumbH = Math.max(12,
					trackH / Math.max(2, maxScroll + 1));
				int travel = Math.max(0, trackH - thumbH);
				int thumbY = trackY
					+ Math.round(travel * (scroll / (float)maxScroll));
				g.fill(trackX, thumbY, trackX + 4, thumbY + thumbH,
					0xDDFFFFFF);
			}
		}
	}

	private void drawSkinFace(GuiGraphicsExtractor g, Identifier tex, int x,
		int y, int scale)
	{
		int s = 8 * scale;
		int full = 64 * scale;
		safeBlit(g, tex, x, y, 8 * scale, 8 * scale, s, s, full, full);
		safeBlit(g, tex, x, y, 40 * scale, 8 * scale, s, s, full, full);
	}

	private void drawFullSkinPreview(GuiGraphicsExtractor g, Identifier tex,
		int cx, int topY, boolean slim, boolean back)
	{
		int sc = 3;
		int full = 64 * sc;
		int headW = 8 * sc;
		int bodyW = 8 * sc;
		int bodyH = 12 * sc;
		int armW = (slim ? 3 : 4) * sc;
		int legW = 4 * sc;

		int headX = cx - headW / 2;
		int bodyX = cx - bodyW / 2;
		int bodyY = topY + headW + 2;
		int legY = bodyY + bodyH + 1;

		int headU = (back ? 24 : 8) * sc;
		int hatU = (back ? 56 : 40) * sc;
		int torsoU = (back ? 32 : 20) * sc;
		int armRU = (back ? 52 : 44) * sc;
		int armLU = (back ? 44 : 36) * sc;
		int legRU = (back ? 12 : 4) * sc;
		int legLU = (back ? 28 : 20) * sc;

		safeBlit(g, tex, headX, topY, headU, 8 * sc, headW, headW, full, full);
		safeBlit(g, tex, headX, topY, hatU, 8 * sc, headW, headW, full, full);

		safeBlit(g, tex, bodyX, bodyY, torsoU, 20 * sc, bodyW, bodyH, full,
			full);
		safeBlit(g, tex, bodyX, bodyY, torsoU, 36 * sc, bodyW, bodyH, full,
			full);

		safeBlit(g, tex, bodyX - armW - 1, bodyY, armRU, 20 * sc, armW, bodyH,
			full, full);
		safeBlit(g, tex, bodyX + bodyW + 1, bodyY, armLU, 52 * sc, armW, bodyH,
			full, full);

		safeBlit(g, tex, bodyX, legY, legRU, 20 * sc, legW, bodyH, full, full);
		safeBlit(g, tex, bodyX + legW, legY, legLU, 52 * sc, legW, bodyH, full,
			full);
	}

	private void drawWavyCapePreview(GuiGraphicsExtractor g, Identifier tex,
		int cx, int topY, boolean wavy, float strength)
	{
		int sc = 6;
		int capeW = 10 * sc;
		int stripH = sc;
		int texW = 64 * sc;
		int texH = 32 * sc;
		double t = (System.nanoTime() % 60_000_000_000L) / 1_000_000_000.0;
		double speed = 3.2 * ShadowCosmeticsManager.getAnimationSpeed();

		for(int seg = 0; seg < 16; seg++)
		{
			float factor = seg / 15.0F;
			int offsetX = wavy ? (int)Math.round(
				Math.sin(t * speed - seg * 0.42) * 5.5 * strength * factor)
				: 0;
			int sx = cx - capeW / 2 + offsetX;
			int sy = topY + seg * stripH;
			safeBlit(g, tex, sx, sy, sc, (1 + seg) * sc, capeW, stripH, texW,
				texH);
		}
	}

	private static void blitTex(GuiGraphicsExtractor g, Identifier tex, int x,
		int y, int w, int h)
	{
		safeBlit(g, tex, x, y, 0.0F, 0.0F, w, h, w, h);
	}

	private static void safeBlit(GuiGraphicsExtractor g, Identifier tex, int x,
		int y, float u, float v, int w, int h, int texW, int texH)
	{
		try
		{
			g.blit(RenderPipelines.GUI_TEXTURED, tex, x, y, u, v, w, h, texW,
				texH);
		}catch(Throwable ignored)
		{
		}
	}

	private void drawButton(GuiGraphicsExtractor g, int x, int y, int w, int h,
		String label, boolean active, int mx, int my)
	{
		boolean hover = isIn(mx, my, x, y, w, h);
		blitTex(g,
			active ? PILL_ACTIVE_TEX : (hover ? CARD_HOVER_TEX : PILL_TEX), x,
			y, w, h);
		int tw = textW(label);
		drawClean(g, label, x + (w - tw) / 2, y + (h - 8) / 2,
			active ? 0xFF0A0B0F : (hover ? 0xFFFFFFFF : 0xFFC8CEDB));
	}

	private void drawClean(GuiGraphicsExtractor g, String text, int x, int y,
		int col)
	{
		g.text(this.font, ShadowFonts.clean(text), x, y, col);
	}

	private int textW(String text)
	{
		return ShadowFonts.cleanWidth(this.font, text);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick)
	{
		if(event.button() != 0)
			return super.mouseClicked(event, doubleClick);

		double mx = event.x();
		double my = event.y();
		int pad = 16;
		int panelW = Math.min(560, this.width - pad * 2);
		int panelH = Math.min(320, this.height - pad * 2);
		int px = (this.width - panelW) / 2;
		int py = (this.height - panelH) / 2;

		if(isIn(mx, my, px + 148, py + 7, 74, 18))
		{
			activeTab = 0;
			scrollOffset = 0;
			browserOpen = false;
			return true;
		}
		if(isIn(mx, my, px + 228, py + 7, 94, 18))
		{
			activeTab = 1;
			scrollOffset = 0;
			browserOpen = false;
			return true;
		}
		if(isIn(mx, my, px + panelW - 66, py + 7, 54, 18))
		{
			if(browserOpen)
				browserOpen = false;
			else if(this.minecraft != null)
				this.minecraft.gui.setScreen(parent);
			return true;
		}

		if(browserOpen)
			return handleBrowserClick(mx, my, px, py, panelW, panelH);

		int previewW = Math.min(164, panelW / 3);
		int lx = px + 14;
		int ly = py + 37;
		int lw = panelW - previewW - 36;
		int lh = panelH - 59;
		int rx = lx + lw + 10;
		int ry = ly;

		if(activeTab == 0)
			return handleSkinsClick(mx, my, lx, ly, lw, lh, rx, ry, previewW);
		return handleCapesClick(mx, my, lx, ly, lw, lh, rx, ry, previewW);
	}

	private boolean handleSkinsClick(double mx, double my, int lx, int ly,
		int lw, int lh, int rx, int ry, int rw)
	{
		if(isIn(mx, my, lx, ly, 140, 18))
		{
			openBrowser(defaultBrowserRoot());
			return true;
		}
		if(isIn(mx, my, lx + 146, ly, 88, 18))
		{
			ShadowCosmeticsManager.selectSkin("");
			showStatus("Reset to Vanilla Default Skin.");
			return true;
		}

		int ctrlY = ry + lh - 46;
		if(isIn(mx, my, rx + 8, ctrlY, rw - 16, 17))
		{
			ShadowCosmeticsManager
				.setSlimArms(!ShadowCosmeticsManager.isSlimArms());
			return true;
		}
		if(isIn(mx, my, rx + 8, ctrlY + 21, rw - 16, 17))
		{
			previewBackView = !previewBackView;
			return true;
		}

		int gridY = ly + 24;
		int gridH = lh - 24;
		int sbW = 20;
		int gridW = lw - sbW - 6;
		int sbX = lx + gridW + 6;
		int cols = gridW >= 280 ? 3 : 2;
		int gap = 6;
		int cardW = (gridW - gap * (cols - 1)) / cols;
		int cardH = 38;
		int visibleRows = Math.max(1, gridH / (cardH + gap));
		List<SkinEntry> skins = ShadowCosmeticsManager.getAllSkins();
		int totalRows = (skins.size() + cols - 1) / cols;
		int maxScroll = Math.max(0, totalRows - visibleRows);

		int btnH = Math.min(22, Math.max(16, gridH / 4));
		if(isIn(mx, my, sbX, gridY, sbW, btnH))
		{
			scrollOffset = Math.max(0, scrollOffset - 1);
			return true;
		}
		if(isIn(mx, my, sbX, gridY + gridH - btnH, sbW, btnH))
		{
			scrollOffset = Math.min(maxScroll, scrollOffset + 1);
			return true;
		}

		for(int row = 0; row < visibleRows; row++)
		{
			for(int col = 0; col < cols; col++)
			{
				int idx = (row + scrollOffset) * cols + col;
				if(idx >= skins.size())
					break;
				int cx = lx + col * (cardW + gap);
				int cy = gridY + row * (cardH + gap);
				if(isIn(mx, my, cx, cy, cardW, cardH))
				{
					SkinEntry s = skins.get(idx);
					ShadowCosmeticsManager.selectSkin(s.id());
					showStatus("Equipped skin: " + s.name());
					return true;
				}
			}
		}
		return false;
	}

	private boolean handleCapesClick(double mx, double my, int lx, int ly,
		int lw, int lh, int rx, int ry, int rw)
	{
		if(isIn(mx, my, lx, ly, 86, 18))
		{
			ShadowCosmeticsManager.selectCape("");
			showStatus("Cape disabled.");
			return true;
		}
		if(isIn(mx, my, lx + 92, ly, 108, 18))
		{
			ShadowCosmeticsManager
				.setWavyPhysics(!ShadowCosmeticsManager.isWavyPhysics());
			return true;
		}
		if(isIn(mx, my, lx + 206, ly, 110, 18))
		{
			ShadowCosmeticsManager
				.setMatchElytra(!ShadowCosmeticsManager.isMatchElytra());
			return true;
		}

		int ctrlY = ry + lh - 46;
		if(isIn(mx, my, rx + 8, ctrlY, rw - 16, 17))
		{
			ShadowCosmeticsManager.cycleWaveStrength();
			return true;
		}
		if(isIn(mx, my, rx + 8, ctrlY + 21, rw - 16, 17))
		{
			ShadowCosmeticsManager.cycleAnimationSpeed();
			return true;
		}

		int gridY = ly + 24;
		int gridH = lh - 24;
		int sbW = 20;
		int gridW = lw - sbW - 6;
		int sbX = lx + gridW + 6;
		int cols = gridW >= 280 ? 3 : 2;
		int gap = 6;
		int cardW = (gridW - gap * (cols - 1)) / cols;
		int cardH = 38;
		int visibleRows = Math.max(1, gridH / (cardH + gap));
		List<CapeEntry> capes = ShadowCosmeticsManager.getAllCapes();
		int totalRows = (capes.size() + cols - 1) / cols;
		int maxScroll = Math.max(0, totalRows - visibleRows);

		int btnH = Math.min(22, Math.max(16, gridH / 4));
		if(isIn(mx, my, sbX, gridY, sbW, btnH))
		{
			scrollOffset = Math.max(0, scrollOffset - 1);
			return true;
		}
		if(isIn(mx, my, sbX, gridY + gridH - btnH, sbW, btnH))
		{
			scrollOffset = Math.min(maxScroll, scrollOffset + 1);
			return true;
		}

		for(int row = 0; row < visibleRows; row++)
		{
			for(int col = 0; col < cols; col++)
			{
				int idx = (row + scrollOffset) * cols + col;
				if(idx >= capes.size())
					break;
				int cx = lx + col * (cardW + gap);
				int cy = gridY + row * (cardH + gap);
				if(isIn(mx, my, cx, cy, cardW, cardH))
				{
					CapeEntry c = capes.get(idx);
					ShadowCosmeticsManager.selectCape(c.id());
					showStatus("Equipped cape: " + c.name());
					return true;
				}
			}
		}
		return false;
	}

	private boolean handleBrowserClick(double mx, double my, int px, int py,
		int pw, int ph)
	{
		int x = px + 14;
		int y = py + 37;
		int w = pw - 28;

		if(isIn(mx, my, x + w - 62, y - 2, 62, 17))
		{
			browserOpen = false;
			return true;
		}

		int pillY = y + 20;
		List<Path> roots = ShadowCosmeticsManager.getQuickImportRoots();
		int bx = x;
		for(Path root : roots)
		{
			String lbl = labelForRoot(root);
			int bw = Math.max(66, textW(lbl) + 16);
			if(bx + bw > x + w - 58)
				break;
			if(isIn(mx, my, bx, pillY, bw, 17))
			{
				openBrowser(root);
				return true;
			}
			bx += bw + 6;
		}

		if(isIn(mx, my, x + w - 54, pillY, 54, 17))
		{
			if(currentDir != null && currentDir.getParent() != null)
				openBrowser(currentDir.getParent());
			return true;
		}

		int listY = pillY + 36;
		int listH = ph - (listY - py) - 22;
		int sbW = 38;
		int listW = w - sbW - 6;
		int sbX = x + listW + 6;
		int rowH = 18;
		int visible = Math.max(1, listH / rowH);
		int maxScroll = Math.max(0, browserEntries.size() - visible);
		int step = Math.max(1, visible - 1);
		int btnH = Math.min(22, Math.max(16, listH / 4));

		if(isIn(mx, my, sbX, listY, sbW, btnH))
		{
			browserScroll = Math.max(0, browserScroll - step);
			return true;
		}
		if(isIn(mx, my, sbX, listY + listH - btnH, sbW, btnH))
		{
			browserScroll = Math.min(maxScroll, browserScroll + step);
			return true;
		}

		for(int i = 0; i < visible; i++)
		{
			int idx = i + browserScroll;
			if(idx >= browserEntries.size())
				break;
			int ry = listY + i * rowH;
			if(isIn(mx, my, x, ry, listW, rowH))
			{
				Path chosen = browserEntries.get(idx);
				if(Files.isDirectory(chosen))
				{
					openBrowser(chosen);
				}else
				{
					String res = ShadowCosmeticsManager.importSkinFile(chosen);
					showStatus(res);
					if(res.startsWith("OK:"))
						browserOpen = false;
				}
				return true;
			}
		}
		return false;
	}

	private static Path defaultBrowserRoot()
	{
		List<Path> roots = ShadowCosmeticsManager.getQuickImportRoots();
		for(Path r : roots)
		{
			String s = r.toString().toLowerCase();
			if(s.endsWith("download") || s.endsWith("downloads"))
				return r;
		}
		return roots.get(0);
	}

	private void openBrowser(Path dir)
	{
		browserOpen = true;
		currentDir = dir;
		browserScroll = 0;
		browserEntries.clear();
		browserPngCount = 0;
		browserDirCount = 0;

		try(var stream = Files.list(dir))
		{
			List<PngEntry> pngs = new ArrayList<>();
			List<Path> dirs = new ArrayList<>();
			stream.forEach(p -> {
				String n = p.getFileName().toString();
				if(n.startsWith("."))
					return;
				if(Files.isDirectory(p))
					dirs.add(p);
				else if(n.toLowerCase().endsWith(".png"))
					pngs.add(new PngEntry(p, getModifiedMillis(p)));
			});

			// Show newest PNG files first, then folders alphabetically
			pngs.sort(Comparator.comparingLong(PngEntry::modifiedMs).reversed()
				.thenComparing(
					e -> e.path().getFileName().toString().toLowerCase()));
			dirs.sort(Comparator
				.comparing(p -> p.getFileName().toString().toLowerCase()));

			for(PngEntry pe : pngs)
				browserEntries.add(pe.path());
			browserEntries.addAll(dirs);
			browserPngCount = pngs.size();
			browserDirCount = dirs.size();
		}catch(Exception e)
		{
			showStatus("Cannot access folder (check storage permission).");
		}
	}

	private static long getModifiedMillis(Path p)
	{
		try
		{
			return Files.getLastModifiedTime(p).toMillis();
		}catch(Exception ignored)
		{
			return 0L;
		}
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY,
		double horizontalAmount, double verticalAmount)
	{
		int delta = verticalAmount > 0 ? -1 : 1;
		if(browserOpen)
			browserScroll = Math.max(0, browserScroll + delta);
		else
			scrollOffset = Math.max(0, scrollOffset + delta);
		return true;
	}

	@Override
	public void onClose()
	{
		if(browserOpen)
		{
			browserOpen = false;
			return;
		}
		if(this.minecraft != null)
			this.minecraft.gui.setScreen(parent);
	}

	private void showStatus(String msg)
	{
		statusMsg = msg;
		statusUntilMs = System.currentTimeMillis() + 4500L;
	}

	private static String labelForRoot(Path root)
	{
		String s = root.toString().toLowerCase();
		if(s.endsWith("dcim"))
			return "Gallery";
		if(s.endsWith("pictures"))
			return "Pictures";
		if(s.endsWith("download") || s.endsWith("downloads"))
			return "Downloads";
		if(s.endsWith("skins"))
			return "Saved";
		return root.getFileName() != null ? root.getFileName().toString()
			: "Root";
	}

	private String trim(String text, int maxW)
	{
		if(textW(text) <= maxW)
			return text;
		String out = text;
		while(out.length() > 3 && textW(out + "..") > maxW)
			out = out.substring(0, out.length() - 1);
		return out + "..";
	}

	private static boolean isIn(double mx, double my, int x, int y, int w,
		int h)
	{
		return mx >= x && mx <= x + w && my >= y && my <= y + h;
	}
}
