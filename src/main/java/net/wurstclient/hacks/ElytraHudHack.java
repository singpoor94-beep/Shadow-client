/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.hacks;

import java.awt.Color;
import java.util.Locale;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.wurstclient.Category;
import net.wurstclient.SearchTags;
import net.wurstclient.events.GUIRenderListener;
import net.wurstclient.hack.Hack;
import net.wurstclient.settings.CheckboxSetting;
import net.wurstclient.settings.ColorSetting;
import net.wurstclient.settings.EnumSetting;
import net.wurstclient.settings.SliderSetting;
import net.wurstclient.settings.SliderSetting.ValueDisplay;
import net.wurstclient.util.RenderUtils;
import net.wurstclient.util.ShadowArmorUtils;
import net.wurstclient.util.ShadowFonts;

@SearchTags({"elytra hud", "fighter jet", "jet hud", "mace angle", "flight hud",
	"radar", "target lock"})
public final class ElytraHudHack extends Hack implements GUIRenderListener
{
	public enum SpeedUnit
	{
		BLOCKS_PER_SEC("b/s"),
		KM_PER_HOUR("km/h");

		private final String label;

		SpeedUnit(String label)
		{
			this.label = label;
		}

		@Override
		public String toString()
		{
			return label;
		}
	}

	private final ColorSetting hudColor =
		new ColorSetting("HUD Color", new Color(46, 255, 130));

	private final ColorSetting accentColor =
		new ColorSetting("Mace / Lock Color", new Color(0, 235, 255));

	private final ColorSetting warningColor =
		new ColorSetting("Ground Warning Color", new Color(255, 82, 82));

	private final SliderSetting hudScale = new SliderSetting("HUD Size",
		"Overall size of the fighter-jet HUD.", 1.0, 0.5, 1.8, 0.05,
		ValueDisplay.DECIMAL.withSuffix("x"));

	private final SliderSetting opacity = new SliderSetting("Opacity",
		"Transparency of the HUD lines and labels.", 0.88, 0.2, 1.0, 0.02,
		ValueDisplay.PERCENTAGE);

	private final CheckboxSetting onlyWhileGliding = new CheckboxSetting(
		"Only While Gliding",
		"Hides the HUD until you are actively gliding (off = shows anytime Elytra is equipped).",
		false);

	private final EnumSetting<SpeedUnit> speedUnit = new EnumSetting<>(
		"Speed Unit", "Display speed in blocks/sec or km/h.",
		SpeedUnit.values(), SpeedUnit.BLOCKS_PER_SEC);

	private final CheckboxSetting showCompass =
		new CheckboxSetting("Show Compass", "Top scrolling heading tape.", true);

	private final CheckboxSetting showPitchLadder = new CheckboxSetting(
		"Show Pitch Ladder", "Center fighter-jet pitch bars and reticle.", true);

	private final CheckboxSetting showTapes = new CheckboxSetting(
		"Show Speed & Alt Tapes",
		"Left speed tape and right altitude/ground arrival tape.", true);

	private final CheckboxSetting showMaceGuide = new CheckboxSetting(
		"Show Mace Dive Angle",
		"Highlights optimal Mace dive angle while gliding and target intercept angle.",
		true);

	private final SliderSetting maceMinAngle = new SliderSetting(
		"Mace Min Angle",
		"Minimum downward dive angle (degrees) for optimal Mace smash.", 35, 15,
		70, 1, ValueDisplay.INTEGER.withSuffix("°"));

	private final SliderSetting maceMaxAngle = new SliderSetting(
		"Mace Max Angle",
		"Maximum downward dive angle (degrees) for optimal Mace smash.", 65, 25,
		85, 1, ValueDisplay.INTEGER.withSuffix("°"));

	private final CheckboxSetting showPlayerTracking = new CheckboxSetting(
		"Player Target Tracking",
		"Locks onto nearby players with fighter-jet hitbox brackets and dive cues.",
		true);

	private final SliderSetting trackRange = new SliderSetting("Track Range",
		"Maximum distance to track enemy players.", 80, 16, 160, 4,
		ValueDisplay.INTEGER.withSuffix("m"));

	private final SliderSetting fovCalibration = new SliderSetting(
		"FOV Calibration",
		"Fine-tunes 3D-to-2D hitbox lock alignment if using dynamic FOV.", 1.0,
		0.7, 1.4, 0.02, ValueDisplay.DECIMAL);

	private final CheckboxSetting showRadar = new CheckboxSetting("Show Radar",
		"Bottom-left circular fighter-jet player radar.", true);

	private final CheckboxSetting showTacticalPanel = new CheckboxSetting(
		"Show Tactical Status",
		"Bottom-right flight & Mace status panel (MACE / PITCH / AGL / GND / ELY).",
		true);

	private double smoothSpeedBps;
	private double smoothAgl;
	private float smoothPitch;

	public ElytraHudHack()
	{
		super("ElytraHUD");
		setCategory(Category.RENDER);

		addSetting(hudColor);
		addSetting(accentColor);
		addSetting(warningColor);
		addSetting(hudScale);
		addSetting(opacity);
		addSetting(onlyWhileGliding);
		addSetting(speedUnit);
		addSetting(showCompass);
		addSetting(showPitchLadder);
		addSetting(showTapes);
		addSetting(showMaceGuide);
		addSetting(maceMinAngle);
		addSetting(maceMaxAngle);
		addSetting(showPlayerTracking);
		addSetting(trackRange);
		addSetting(fovCalibration);
		addSetting(showRadar);
		addSetting(showTacticalPanel);
	}

	@Override
	protected void onEnable()
	{
		smoothSpeedBps = 0.0;
		smoothAgl = 0.0;
		smoothPitch = 0.0F;
		EVENTS.add(GUIRenderListener.class, this);
	}

	@Override
	protected void onDisable()
	{
		EVENTS.remove(GUIRenderListener.class, this);
	}

	@Override
	public void onRenderGUI(GuiGraphicsExtractor extractor, float partialTicks)
	{
		if(MC.player == null || MC.level == null)
			return;

		if(!ShadowArmorUtils.isWearingElytra())
			return;

		boolean gliding = MC.player.isFallFlying();
		if(onlyWhileGliding.isChecked() && !gliding)
			return;

		int screenW = MC.getWindow().getGuiScaledWidth();
		int screenH = MC.getWindow().getGuiScaledHeight();
		float cx = screenW * 0.5F;
		float cy = screenH * 0.5F;

		float alpha = (float)opacity.getValue();
		int colMain = hudColor.getColorI(alpha);
		int colSoft = hudColor.getColorI(alpha * 0.45F);
		int colBg = withAlpha(0x060C09, alpha * 0.38F);
		int colAccent = accentColor.getColorI(alpha);
		int colWarn = warningColor.getColorI(alpha);

		// Compute smoothed flight telemetry
		Vec3 vel = MC.player.getDeltaMovement();
		double rawBps = vel.length() * 20.0;
		smoothSpeedBps += (rawBps - smoothSpeedBps) * 0.22;
		double displaySpeed = speedUnit.getSelected() == SpeedUnit.KM_PER_HOUR
			? smoothSpeedBps * 3.6 : smoothSpeedBps;

		double rawAgl = computeHeightAboveGround();
		smoothAgl += (rawAgl - smoothAgl) * 0.35;

		// Pitch: positive = nose UP (aviation style), negative = diving DOWN
		float aviationPitch = -MC.player.getXRot();
		smoothPitch += (aviationPitch - smoothPitch) * 0.4F;

		// Heading 0..360 (0 = North, 90 = East, 180 = South, 270 = West)
		float heading = ((MC.player.getYRot() + 180.0F) % 360.0F + 360.0F)
			% 360.0F;

		// Ground impact ETA while descending
		double downSpeedBps = Math.max(0.0, -vel.y * 20.0);
		double groundEtaSec =
			(smoothAgl > 0.2 && downSpeedBps > 1.2) ? smoothAgl / downSpeedBps
				: -1.0;
		boolean groundAlert =
			gliding && groundEtaSec > 0.0 && groundEtaSec <= 1.35;

		// Track players in 3D -> 2D screen space first so we know our primary locked target
		TargetLock locked = null;
		if(showPlayerTracking.isChecked())
			locked = renderPlayerTracking(extractor, partialTicks, screenW,
				screenH, colMain, colAccent, colWarn, colBg);

		// Render central fighter-jet combiner HUD in 2x supersampled space (razor-sharp hairlines)
		float scale = hudScale.getValueF() * 0.5F;
		Font font = MC.font;

		extractor.pose().pushMatrix();
		extractor.pose().translate(cx, cy);
		extractor.pose().scale(scale, scale);

		if(showTapes.isChecked())
		{
			drawOuterBrackets(extractor, colMain, colSoft);
			drawSpeedTape(extractor, font, displaySpeed, colMain, colSoft,
				colBg);
			drawAltitudeTape(extractor, font, smoothAgl, groundEtaSec,
				groundAlert, colMain, colSoft, colWarn, colBg);
		}

		if(showCompass.isChecked())
			drawCompassTape(extractor, font, heading, colMain, colSoft, colBg);

		if(showPitchLadder.isChecked())
			drawPitchLadder(extractor, font, smoothPitch, gliding, smoothAgl,
				locked, colMain, colSoft, colAccent, colWarn, colBg);

		extractor.pose().popMatrix();

		// Bottom-left circular radar scope
		if(showRadar.isChecked())
			drawRadar(extractor, font, screenW, screenH, heading,
				hudScale.getValueF(), colMain, colSoft, colAccent, colBg);

		// Bottom-right tactical flight/mace panel
		if(showTacticalPanel.isChecked())
			drawTacticalPanel(extractor, font, screenW, screenH,
				hudScale.getValueF(), smoothPitch, smoothAgl, groundEtaSec,
				groundAlert, locked, colMain, colAccent, colWarn, colBg);
	}

	private void drawOuterBrackets(GuiGraphicsExtractor e, int col, int soft)
	{
		// Left & right sleek combiner glass brackets matching fighter-jet HUD
		int bx = 186;
		int topY = -124;
		int botY = 124;
		int lip = 16;

		// Left vertical rail + top/bottom inward lips
		e.fill(-bx, topY, -bx + 2, botY, col);
		e.fill(-bx, topY, -bx + lip, topY + 2, col);
		e.fill(-bx, botY - 2, -bx + lip, botY, col);
		e.fill(-bx + 2, topY + 12, -bx + 3, botY - 12, soft);

		// Right vertical rail + top/bottom inward lips
		e.fill(bx - 2, topY, bx, botY, col);
		e.fill(bx - lip, topY, bx, topY + 2, col);
		e.fill(bx - lip, botY - 2, bx, botY, col);
		e.fill(bx - 3, topY + 12, bx - 2, botY - 12, soft);
	}

	private void drawSpeedTape(GuiGraphicsExtractor e, Font font, double speed,
		int col, int soft, int bg)
	{
		int railX = -186;
		int halfH = 88;
		double pxPerUnit = speedUnit.getSelected() == SpeedUnit.KM_PER_HOUR
			? 1.5 : 4.5;
		int step = speedUnit.getSelected() == SpeedUnit.KM_PER_HOUR ? 5 : 2;

		int minTick = Math.max(0, (int)Math.floor(speed - halfH / pxPerUnit));
		int maxTick = (int)Math.ceil(speed + halfH / pxPerUnit);

		for(int v = minTick; v <= maxTick; v++)
		{
			if(v % step != 0)
				continue;
			int y = (int)Math.round((speed - v) * pxPerUnit);
			if(y < -halfH || y > halfH)
				continue;
			boolean major = (v % (step * 5) == 0);
			int len = major ? 12 : 6;
			e.fill(railX - len, y, railX, y + 1, major ? col : soft);
		}

		// Speed readout pointer box
		int boxW = 64;
		int boxH = 22;
		int boxX = railX - boxW - 14;
		int boxY = -boxH / 2;

		drawText(e, font, "SPEED", boxX + 2, boxY - 13, col);
		e.fill(boxX, boxY, boxX + boxW, boxY + boxH, bg);
		drawHollowRect(e, boxX, boxY, boxW, boxH, 1, col);
		// Pointed chevron connector to tape
		drawLine(e, boxX + boxW, boxY, boxX + boxW + 10, 0, 1, col);
		drawLine(e, boxX + boxW, boxY + boxH - 1, boxX + boxW + 10, 0, 1, col);

		String speedStr = String.format(Locale.ROOT, "%.1f", speed);
		drawCenteredText(e, font, speedStr, boxX + boxW / 2, boxY + 6, col);
		drawText(e, font, speedUnit.getSelected().toString(), boxX + 2,
			boxY + boxH + 4, soft);
	}

	private void drawAltitudeTape(GuiGraphicsExtractor e, Font font, double agl,
		double groundEtaSec, boolean groundAlert, int col, int soft, int warn,
		int bg)
	{
		int railX = 186;
		int halfH = 88;
		double pxPerBlock = 3.2;

		int minTick = Math.max(0, (int)Math.floor(agl - halfH / pxPerBlock));
		int maxTick = (int)Math.ceil(agl + halfH / pxPerBlock);

		for(int v = minTick; v <= maxTick; v++)
		{
			if(v % 2 != 0)
				continue;
			int y = (int)Math.round((agl - v) * pxPerBlock);
			if(y < -halfH || y > halfH)
				continue;
			boolean major = (v % 10 == 0);
			int len = major ? 12 : 6;
			e.fill(railX, y, railX + len, y + 1, major ? col : soft);
		}

		// Ground marker bar directly on altitude tape when ground is visible in range
		int groundY = (int)Math.round(agl * pxPerBlock);
		if(groundY >= -halfH && groundY <= halfH)
		{
			int gCol = groundAlert ? warn : col;
			e.fill(railX, groundY, railX + 18, groundY + 2, gCol);
			drawText(e, font, "GND", railX + 20, groundY - 4, gCol);
		}

		// Altitude readout pointer box
		int boxW = 64;
		int boxH = 22;
		int boxX = railX + 14;
		int boxY = -boxH / 2;
		int activeCol = groundAlert ? warn : col;

		drawText(e, font, "ALT", boxX + 2, boxY - 13, activeCol);
		e.fill(boxX, boxY, boxX + boxW, boxY + boxH, bg);
		drawHollowRect(e, boxX, boxY, boxW, boxH, 1, activeCol);
		// Pointed chevron connector
		drawLine(e, boxX, boxY, boxX - 10, 0, 1, activeCol);
		drawLine(e, boxX, boxY + boxH - 1, boxX - 10, 0, 1, activeCol);

		String altStr = String.format(Locale.ROOT, "%.0f", agl);
		drawCenteredText(e, font, altStr, boxX + boxW / 2, boxY + 6, activeCol);

		// Ground arrival countdown right below ALT box
		if(groundEtaSec > 0.0 && groundEtaSec < 30.0)
		{
			String etaStr = String.format(Locale.ROOT, "GND %.1fs",
				groundEtaSec);
			drawText(e, font, etaStr, boxX + 2, boxY + boxH + 5, activeCol);
			if(groundAlert)
				drawText(e, font, "IMPACT", boxX + 2, boxY + boxH + 17, warn);
		}else
		{
			drawText(e, font, agl < 0.8 ? "GROUNDED" : "AGL m", boxX + 2,
				boxY + boxH + 5, soft);
		}
	}

	private void drawCompassTape(GuiGraphicsExtractor e, Font font,
		float heading, int col, int soft, int bg)
	{
		int baseY = -138;
		int halfW = 118;
		double pxPerDeg = 2.0;

		// Center heading indicator caret
		e.fill(-1, baseY + 12, 1, baseY + 18, col);
		drawLine(e, 0, baseY + 12, -5, baseY + 17, 1, col);
		drawLine(e, 0, baseY + 12, 5, baseY + 17, 1, col);

		int startDeg = (int)Math.floor(heading - halfW / pxPerDeg);
		int endDeg = (int)Math.ceil(heading + halfW / pxPerDeg);

		for(int d = startDeg; d <= endDeg; d++)
		{
			if(d % 5 != 0)
				continue;
			int x = (int)Math.round((d - heading) * pxPerDeg);
			if(x < -halfW || x > halfW)
				continue;

			int norm = ((d % 360) + 360) % 360;
			boolean cardinal = (norm % 45 == 0);
			int tickH = cardinal ? 7 : (norm % 15 == 0 ? 5 : 3);
			e.fill(x, baseY + 10 - tickH, x + 1, baseY + 10,
				cardinal ? col : soft);

			if(cardinal)
			{
				String lbl = headingLabel(norm);
				drawCenteredText(e, font, lbl, x, baseY - 4, col);
			}
		}

		// Clean degree box above caret
		String degStr = String.format(Locale.ROOT, "%03d", Math.round(heading) % 360);
		e.fill(-16, baseY - 19, 16, baseY - 6, bg);
		drawHollowRect(e, -16, baseY - 19, 32, 13, 1, col);
		drawCenteredText(e, font, degStr, 0, baseY - 17, col);
	}

	private void drawPitchLadder(GuiGraphicsExtractor e, Font font, float pitch,
		boolean gliding, double agl, TargetLock locked, int col, int soft,
		int accent, int warn, int bg)
	{
		double pxPerDeg = 4.2;
		int clipH = 98;
		int minDeg = (int)Math.floor(pitch - clipH / pxPerDeg) - 5;
		int maxDeg = (int)Math.ceil(pitch + clipH / pxPerDeg) + 5;

		// Aviation pitch convention: negative is diving down
		float optMin = -maceMaxAngle.getValueF();
		float optMax = -maceMinAngle.getValueF();

		for(int deg = minDeg; deg <= maxDeg; deg++)
		{
			if(deg % 5 != 0 || deg < -90 || deg > 90)
				continue;
			int y = (int)Math.round((pitch - deg) * pxPerDeg);
			if(y < -clipH || y > clipH)
				continue;

			boolean inMaceZone = showMaceGuide.isChecked() && deg >= optMin
				&& deg <= optMax;
			int rungCol = inMaceZone ? accent : (deg == 0 ? col : soft);

			if(deg == 0)
			{
				// Artificial horizon bar
				e.fill(-128, y, -32, y + 2, col);
				e.fill(32, y, 128, y + 2, col);
				continue;
			}

			int innerGap = 38;
			int outerX = (deg % 10 == 0) ? 92 : 74;
			int hookDir = deg > 0 ? 6 : -6;

			if(deg > 0)
			{
				// Solid bars above horizon
				e.fill(-outerX, y, -innerGap, y + 1, rungCol);
				e.fill(innerGap, y, outerX, y + 1, rungCol);
			}else
			{
				// Dashed bars below horizon (exact fighter-jet dive look)
				drawDashedHLine(e, -outerX, -innerGap, y, 8, 5, rungCol);
				drawDashedHLine(e, innerGap, outerX, y, 8, 5, rungCol);
			}

			// Inward hooks toward horizon
			e.fill(-innerGap, Math.min(y, y + hookDir), -innerGap + 1,
				Math.max(y, y + hookDir), rungCol);
			e.fill(innerGap - 1, Math.min(y, y + hookDir), innerGap,
				Math.max(y, y + hookDir), rungCol);

			if(deg % 10 == 0 || Math.abs(deg) == 5)
			{
				String dTxt = Integer.toString(deg);
				drawText(e, font, dTxt, -outerX - 20, y - 4, rungCol);
				drawText(e, font, dTxt, outerX + 5, y - 4, rungCol);
			}
		}

		// Highlight optimal Mace dive zone brackets on the pitch ladder
		if(showMaceGuide.isChecked())
		{
			int yTop = (int)Math.round((pitch - optMax) * pxPerDeg);
			int yBot = (int)Math.round((pitch - optMin) * pxPerDeg);
			int clampedTop = Math.max(-clipH, Math.min(clipH, yTop));
			int clampedBot = Math.max(-clipH, Math.min(clipH, yBot));
			if(clampedBot > clampedTop + 4)
			{
				e.fill(-116, clampedTop, -114, clampedBot, accent);
				e.fill(114, clampedTop, 116, clampedBot, accent);
				e.fill(-116, clampedTop, -108, clampedTop + 1, accent);
				e.fill(-116, clampedBot - 1, -108, clampedBot, accent);
				e.fill(108, clampedTop, 116, clampedTop + 1, accent);
				e.fill(108, clampedBot - 1, 116, clampedBot, accent);
			}

			// If a player is locked, draw exact ideal dive-angle cue bar
			if(locked != null)
			{
				int idealY = (int)Math.round(
					(pitch - locked.idealDivePitch) * pxPerDeg);
				if(idealY >= -clipH && idealY <= clipH)
				{
					drawLine(e, -124, idealY, -116, idealY - 4, 1, accent);
					drawLine(e, -124, idealY, -116, idealY + 4, 1, accent);
					drawLine(e, 124, idealY, 116, idealY - 4, 1, accent);
					drawLine(e, 124, idealY, 116, idealY + 4, 1, accent);
				}
			}

			// Mace angle status cue right below center reticle
			boolean inOptimalAngle = (pitch <= optMax && pitch >= optMin);
			boolean targetAligned = locked != null
				&& Math.abs(pitch - locked.idealDivePitch) <= 8.0F
				&& Math.abs(locked.yawDeltaDeg) <= 12.0F && agl >= 3.0;

			if(targetAligned && gliding)
			{
				String msg = String.format(Locale.ROOT, "MACE LOCK %.0f°",
					pitch);
				e.fill(-56, 108, 56, 122, bg);
				drawHollowRect(e, -56, 108, 112, 14, 1, accent);
				drawCenteredText(e, font, msg, 0, 111, accent);
			}else if(locked != null && gliding)
			{
				float diff = locked.idealDivePitch - pitch;
				String cue = Math.abs(diff) <= 5.0F ? "ALIGN YAW"
					: (diff < 0 ? String.format(Locale.ROOT, "DIVE %.0f°", -diff)
						: String.format(Locale.ROOT, "NOSE UP %.0f°", diff));
				e.fill(-54, 108, 54, 122, bg);
				drawHollowRect(e, -54, 108, 108, 14, 1, col);
				drawCenteredText(e, font, cue, 0, 111, col);
			}else if(inOptimalAngle && gliding && agl >= 4.0)
			{
				String msg = String.format(Locale.ROOT, "MACE ZONE %.0f°",
					pitch);
				e.fill(-56, 108, 56, 122, bg);
				drawHollowRect(e, -56, 108, 112, 14, 1, accent);
				drawCenteredText(e, font, msg, 0, 111, accent);
			}
		}

		// Center fighter-jet winged aircraft reticle (-v-)
		drawLine(e, -24, 0, -10, 0, 2, col);
		drawLine(e, 10, 0, 24, 0, 2, col);
		drawLine(e, -10, 0, -5, 6, 2, col);
		drawLine(e, -5, 6, 0, 1, 2, col);
		drawLine(e, 0, 1, 5, 6, 2, col);
		drawLine(e, 5, 6, 10, 0, 2, col);
		// Tiny central pip
		e.fill(-1, -1, 1, 1, accent);
	}

	private TargetLock renderPlayerTracking(GuiGraphicsExtractor e,
		float partialTicks, int screenW, int screenH, int colMain,
		int colAccent, int colWarn, int colBg)
	{
		Vec3 camPos = RenderUtils.getCameraPos();
		Vec3 forward = RenderUtils.getCameraRotation().toLookVec().normalize();
		Vec3 worldUp = new Vec3(0.0, 1.0, 0.0);
		Vec3 right = forward.cross(worldUp);
		if(right.lengthSqr() < 1e-6)
		{
			double yawRad = Math.toRadians(MC.player.getYRot());
			right = new Vec3(-Math.cos(yawRad), 0.0, -Math.sin(yawRad));
		}
		right = right.normalize();
		Vec3 up = right.cross(forward).normalize();

		double fovDeg = MC.options.fov().get() * fovCalibration.getValue();
		double tanHalfFov = Math.tan(Math.toRadians(fovDeg * 0.5));
		double aspect = (double)screenW / Math.max(1.0, (double)screenH);
		double maxRange = trackRange.getValue();
		double maxRangeSq = maxRange * maxRange;

		// Pass 1: pick primary lock target (closest to center crosshair)
		AbstractClientPlayer primary = null;
		double bestScore = Double.MAX_VALUE;

		for(AbstractClientPlayer p : MC.level.players())
		{
			if(p == MC.player || p.isRemoved() || p.isSpectator())
				continue;
			double distSq = p.distanceToSqr(MC.player);
			if(distSq > maxRangeSq)
				continue;

			Vec3 center = p.getPosition(partialTicks).add(0.0,
				p.getBbHeight() * 0.5, 0.0);
			Vec3 dir = center.subtract(camPos).normalize();
			double dot = dir.dot(forward);
			if(dot <= 0.1)
				continue;
			double angScore = (1.0 - dot) * 100.0 + Math.sqrt(distSq) * 0.08;
			if(angScore < bestScore)
			{
				bestScore = angScore;
				primary = p;
			}
		}

		TargetLock primaryLock = null;
		Font font = MC.font;

		// Pass 2: draw fighter-jet hitbox corner brackets for all visible players
		for(AbstractClientPlayer p : MC.level.players())
		{
			if(p == MC.player || p.isRemoved() || p.isSpectator())
				continue;
			double distSq = p.distanceToSqr(MC.player);
			if(distSq > maxRangeSq)
				continue;

			double dist = Math.sqrt(distSq);
			Vec3 interpPos = p.getPosition(partialTicks);
			Vec3 delta = interpPos.subtract(p.position());
			AABB box = p.getBoundingBox().move(delta);

			double minX = Double.MAX_VALUE, minY = Double.MAX_VALUE;
			double maxX = -Double.MAX_VALUE, maxY = -Double.MAX_VALUE;
			int visibleCorners = 0;

			double[] xs = {box.minX, box.maxX};
			double[] ys = {box.minY, box.maxY};
			double[] zs = {box.minZ, box.maxZ};

			for(double x : xs)
				for(double y : ys)
					for(double z : zs)
					{
						Vec3 rel = new Vec3(x - camPos.x, y - camPos.y,
							z - camPos.z);
						double zc = rel.dot(forward);
						if(zc <= 0.12)
							continue;
						double xc = rel.dot(right);
						double yc = rel.dot(up);
						double sx = (screenW * 0.5)
							* (1.0 + (xc / zc) / (tanHalfFov * aspect));
						double sy = (screenH * 0.5)
							* (1.0 - (yc / zc) / tanHalfFov);
						minX = Math.min(minX, sx);
						minY = Math.min(minY, sy);
						maxX = Math.max(maxX, sx);
						maxY = Math.max(maxY, sy);
						visibleCorners++;
					}

			boolean isPrimary = (p == primary);
			int boxCol = isPrimary ? colAccent : colMain;

			// Compute ideal dive pitch & yaw error toward this player
			Vec3 targetMid = interpPos.add(0.0, p.getBbHeight() * 0.65, 0.0);
			Vec3 toTgt = targetMid.subtract(MC.player.getEyePosition());
			double horiz = Math.sqrt(toTgt.x * toTgt.x + toTgt.z * toTgt.z);
			// Aviation pitch: negative = diving down
			float idealDivePitch =
				(float)Math.toDegrees(Math.atan2(toTgt.y, Math.max(0.01, horiz)));
			float tgtYaw =
				(float)(Math.toDegrees(Math.atan2(toTgt.z, toTgt.x)) - 90.0);
			float yawDelta = wrapDegrees(tgtYaw - MC.player.getYRot());

			if(isPrimary)
			{
				primaryLock = new TargetLock(p.getName().getString(), dist,
					idealDivePitch, yawDelta);
			}

			if(visibleCorners == 0 || maxX < 0 || minX > screenW || maxY < 0
				|| minY > screenH)
			{
				// Off-screen directional lock chevron for nearby targets
				if(isPrimary || dist < 45.0)
					drawOffscreenChevron(e, screenW, screenH, camPos,
						targetMid, forward, right, up,
						isPrimary ? colAccent : colWarn);
				continue;
			}

			// Render crisp 2x supersampled corner brackets around the projected hitbox
			float pad = 3.0F;
			int x1 = Math.round(((float)minX - pad) * 2.0F);
			int y1 = Math.round(((float)minY - pad) * 2.0F);
			int x2 = Math.round(((float)maxX + pad) * 2.0F);
			int y2 = Math.round(((float)maxY + pad) * 2.0F);

			// Keep minimum sleek lock box size even at long distance
			int w = x2 - x1;
			int h = y2 - y1;
			if(w < 18)
			{
				int cx2 = (x1 + x2) / 2;
				x1 = cx2 - 9;
				x2 = cx2 + 9;
				w = 18;
			}
			if(h < 22)
			{
				int cy2 = (y1 + y2) / 2;
				y1 = cy2 - 11;
				y2 = cy2 + 11;
				h = 22;
			}

			int cLen = Math.max(5, Math.min(14, Math.min(w, h) / 3));

			e.pose().pushMatrix();
			e.pose().scale(0.5F, 0.5F);

			// Top-left bracket
			e.fill(x1, y1, x1 + cLen, y1 + 2, boxCol);
			e.fill(x1, y1, x1 + 2, y1 + cLen, boxCol);
			// Top-right bracket
			e.fill(x2 - cLen, y1, x2, y1 + 2, boxCol);
			e.fill(x2 - 2, y1, x2, y1 + cLen, boxCol);
			// Bottom-left bracket
			e.fill(x1, y2 - 2, x1 + cLen, y2, boxCol);
			e.fill(x1, y2 - cLen, x1 + 2, y2, boxCol);
			// Bottom-right bracket
			e.fill(x2 - cLen, y2 - 2, x2, y2, boxCol);
			e.fill(x2 - 2, y2 - cLen, x2, y2, boxCol);

			// Primary target inner diamond lock + crisp tag
			if(isPrimary)
			{
				int mx = (x1 + x2) / 2;
				int my = (y1 + y2) / 2;
				drawLine(e, mx, my - 5, mx + 5, my, 1, boxCol);
				drawLine(e, mx + 5, my, mx, my + 5, 1, boxCol);
				drawLine(e, mx, my + 5, mx - 5, my, 1, boxCol);
				drawLine(e, mx - 5, my, mx, my - 5, 1, boxCol);

				String tag = String.format(Locale.ROOT, "%s  %.0fm",
					p.getName().getString(), dist);
				int tw = font.width(ShadowFonts.ui(tag));
				e.fill(mx - tw / 2 - 4, y1 - 14, mx + tw / 2 + 4, y1 - 2,
					colBg);
				drawCenteredText(e, font, tag, mx, y1 - 12, boxCol);

				String angTag =
					String.format(Locale.ROOT, "ANG %.0f°", idealDivePitch);
				drawCenteredText(e, font, angTag, mx, y2 + 4, boxCol);
			}else
			{
				int mx = (x1 + x2) / 2;
				String dTag = String.format(Locale.ROOT, "%.0fm", dist);
				drawCenteredText(e, font, dTag, mx, y2 + 4, boxCol);
			}

			e.pose().popMatrix();
		}

		return primaryLock;
	}

	private void drawOffscreenChevron(GuiGraphicsExtractor e, int screenW,
		int screenH, Vec3 camPos, Vec3 targetPos, Vec3 forward, Vec3 right,
		Vec3 up, int color)
	{
		Vec3 rel = targetPos.subtract(camPos);
		double dx = rel.dot(right);
		double dy = -rel.dot(up);
		double len = Math.sqrt(dx * dx + dy * dy);
		if(len < 1e-4)
			return;
		dx /= len;
		dy /= len;

		float radius = Math.min(screenW, screenH) * 0.34F;
		float px = screenW * 0.5F + (float)(dx * radius);
		float py = screenH * 0.5F + (float)(dy * radius);

		e.pose().pushMatrix();
		e.pose().scale(0.5F, 0.5F);
		int tipX = Math.round(px * 2.0F);
		int tipY = Math.round(py * 2.0F);
		int bx = tipX - (int)Math.round(dx * 12.0);
		int by = tipY - (int)Math.round(dy * 12.0);
		int pxPerp = (int)Math.round(-dy * 6.0);
		int pyPerp = (int)Math.round(dx * 6.0);
		drawLine(e, tipX, tipY, bx + pxPerp, by + pyPerp, 2, color);
		drawLine(e, tipX, tipY, bx - pxPerp, by - pyPerp, 2, color);
		e.pose().popMatrix();
	}

	private void drawRadar(GuiGraphicsExtractor e, Font font, int screenW,
		int screenH, float heading, float scaleMul, int col, int soft,
		int accent, int bg)
	{
		float s = scaleMul * 0.5F;
		int radius = 64;
		int cx = Math.round(14.0F + radius * s);
		int cy = Math.round(screenH - 14.0F - radius * s);

		e.pose().pushMatrix();
		e.pose().translate(cx, cy);
		e.pose().scale(s, s);

		// Radar backing box + concentric rings
		e.fill(-radius - 4, -radius - 4, radius + 4, radius + 4, bg);
		drawHollowRect(e, -radius - 4, -radius - 4, (radius + 4) * 2,
			(radius + 4) * 2, 1, soft);
		drawCircle(e, 0, 0, radius, 48, col);
		drawCircle(e, 0, 0, radius * 2 / 3, 36, soft);
		drawCircle(e, 0, 0, radius / 3, 24, soft);

		// Crosshair + forward FOV cone
		e.fill(-radius, 0, radius, 1, soft);
		e.fill(0, -radius, 1, radius, soft);
		drawLine(e, 0, 0, -34, -52, 1, soft);
		drawLine(e, 0, 0, 34, -52, 1, soft);

		// Center player dot
		e.fill(-2, -2, 2, 2, col);

		// Plot nearby players rotated to player heading
		double range = trackRange.getValue();
		double yawRad = Math.toRadians(MC.player.getYRot());
		double sin = Math.sin(yawRad);
		double cos = Math.cos(yawRad);

		for(AbstractClientPlayer p : MC.level.players())
		{
			if(p == MC.player || p.isRemoved() || p.isSpectator())
				continue;
			double dx = p.getX() - MC.player.getX();
			double dz = p.getZ() - MC.player.getZ();
			double dist = Math.sqrt(dx * dx + dz * dz);
			if(dist > range)
				continue;

			// Forward = (-sin, cos), Right = (-cos, -sin)
			double fwd = dx * (-sin) + dz * cos;
			double rgt = dx * (-cos) + dz * (-sin);
			int bx = (int)Math.round((rgt / range) * (radius - 6));
			int by = (int)Math.round((-fwd / range) * (radius - 6));
			e.fill(bx - 3, by - 3, bx + 3, by + 3, accent);
		}

		drawCenteredText(e, font, "N", 0, -radius + 3, soft);
		e.pose().popMatrix();
	}

	private void drawTacticalPanel(GuiGraphicsExtractor e, Font font,
		int screenW, int screenH, float scaleMul, float pitch, double agl,
		double groundEtaSec, boolean groundAlert, TargetLock locked, int col,
		int accent, int warn, int bg)
	{
		float s = scaleMul * 0.5F;
		int panelW = 148;
		int panelH = 82;
		float px = screenW - 12.0F - panelW * s;
		float py = screenH - 12.0F - panelH * s;

		e.pose().pushMatrix();
		e.pose().translate(px, py);
		e.pose().scale(s, s);

		e.fill(0, 0, panelW, panelH, bg);
		e.fill(0, 0, 2, panelH, col);
		e.fill(0, 0, 14, 1, col);
		e.fill(0, panelH - 1, 14, panelH, col);

		String maceState = hasMaceInHotbar() ? "READY" : "NONE";
		int elytraPct = getElytraDurabilityPercent();
		String gndStr = groundEtaSec > 0.0 && groundEtaSec < 30.0
			? String.format(Locale.ROOT, "%.1fs", groundEtaSec)
			: (agl < 0.8 ? "0.0s" : "SAFE");

		int y = 6;
		drawRow(e, font, "MACE", maceState, y,
			maceState.equals("READY") ? accent : col, panelW);
		y += 12;
		drawRow(e, font, "PITCH",
			String.format(Locale.ROOT, "%.1f°", pitch), y, col, panelW);
		y += 12;
		drawRow(e, font, "AGL",
			String.format(Locale.ROOT, "%.1fm", agl), y, col, panelW);
		y += 12;
		drawRow(e, font, "GND", gndStr, y, groundAlert ? warn : col, panelW);
		y += 12;
		drawRow(e, font, "ELYTRA", elytraPct + "%", y,
			elytraPct < 15 ? warn : col, panelW);
		y += 12;
		String tgtStr = locked == null ? "SCAN"
			: String.format(Locale.ROOT, "%.0fm", locked.distance);
		drawRow(e, font, "TGT", tgtStr, y, locked != null ? accent : col,
			panelW);

		e.pose().popMatrix();
	}

	private void drawRow(GuiGraphicsExtractor e, Font font, String key,
		String val, int y, int color, int panelW)
	{
		drawText(e, font, key, 8, y, color);
		Component c = ShadowFonts.ui(val);
		int vw = font.width(c);
		e.text(font, c, panelW - vw - 6, y, color, false);
	}

	private boolean hasMaceInHotbar()
	{
		for(int i = 0; i <= 8; i++)
			if(MC.player.getInventory().getItem(i).is(Items.MACE))
				return true;
		return false;
	}

	private int getElytraDurabilityPercent()
	{
		ItemStack chest = MC.player.getItemBySlot(EquipmentSlot.CHEST);
		if(!chest.is(Items.ELYTRA) || !chest.isDamageableItem()
			|| chest.getMaxDamage() <= 0)
			return 100;
		int rem = Math.max(0, chest.getMaxDamage() - chest.getDamageValue());
		return (int)Math.round((rem * 100.0) / chest.getMaxDamage());
	}

	private double computeHeightAboveGround()
	{
		AABB box = MC.player.getBoundingBox();
		double feetY = box.minY;
		int startY = (int)Math.floor(feetY);
		int maxCheck = 128;
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		int cx = (int)Math.floor(MC.player.getX());
		int cz = (int)Math.floor(MC.player.getZ());

		for(int dy = 0; dy <= maxCheck; dy++)
		{
			pos.set(cx, startY - dy, cz);
			BlockState state = MC.level.getBlockState(pos);
			if(state.isAir())
				continue;
			VoxelShape shape = state.getCollisionShape(MC.level, pos);
			if(shape.isEmpty())
				continue;
			double topY = pos.getY() + shape.max(Direction.Axis.Y);
			double dist = feetY - topY;
			if(dist >= -0.05)
				return Math.max(0.0, dist);
		}
		return maxCheck;
	}

	private static String headingLabel(int deg)
	{
		return switch(deg)
		{
			case 0 -> "N";
			case 45 -> "NE";
			case 90 -> "E";
			case 135 -> "SE";
			case 180 -> "S";
			case 225 -> "SW";
			case 270 -> "W";
			case 315 -> "NW";
			default -> Integer.toString(deg);
		};
	}

	private static float wrapDegrees(float deg)
	{
		float d = deg % 360.0F;
		if(d >= 180.0F)
			d -= 360.0F;
		if(d < -180.0F)
			d += 360.0F;
		return d;
	}

	private static int withAlpha(int rgb, float alpha)
	{
		int a = Math.max(0, Math.min(255, Math.round(alpha * 255.0F)));
		return (a << 24) | (rgb & 0xFFFFFF);
	}

	private static void drawText(GuiGraphicsExtractor e, Font font, String text,
		int x, int y, int color)
	{
		e.text(font, ShadowFonts.ui(text), x, y, color, false);
	}

	private static void drawCenteredText(GuiGraphicsExtractor e, Font font,
		String text, int cx, int y, int color)
	{
		Component c = ShadowFonts.ui(text);
		e.text(font, c, cx - font.width(c) / 2, y, color, false);
	}

	private static void drawHollowRect(GuiGraphicsExtractor e, int x, int y,
		int w, int h, int t, int color)
	{
		e.fill(x, y, x + w, y + t, color);
		e.fill(x, y + h - t, x + w, y + h, color);
		e.fill(x, y, x + t, y + h, color);
		e.fill(x + w - t, y, x + w, y + h, color);
	}

	private static void drawDashedHLine(GuiGraphicsExtractor e, int x1, int x2,
		int y, int dash, int gap, int color)
	{
		for(int x = x1; x < x2; x += dash + gap)
			e.fill(x, y, Math.min(x + dash, x2), y + 1, color);
	}

	private static void drawLine(GuiGraphicsExtractor e, int x1, int y1, int x2,
		int y2, int thickness, int color)
	{
		int dx = x2 - x1;
		int dy = y2 - y1;
		int steps = Math.max(Math.abs(dx), Math.abs(dy));
		if(steps == 0)
		{
			e.fill(x1, y1, x1 + thickness, y1 + thickness, color);
			return;
		}
		for(int i = 0; i <= steps; i++)
		{
			int px = x1 + (dx * i) / steps;
			int py = y1 + (dy * i) / steps;
			e.fill(px, py, px + thickness, py + thickness, color);
		}
	}

	private static void drawCircle(GuiGraphicsExtractor e, int cx, int cy,
		int r, int segments, int color)
	{
		double step = (Math.PI * 2.0) / segments;
		int prevX = cx + r;
		int prevY = cy;
		for(int i = 1; i <= segments; i++)
		{
			double a = i * step;
			int nx = cx + (int)Math.round(Math.cos(a) * r);
			int ny = cy + (int)Math.round(Math.sin(a) * r);
			drawLine(e, prevX, prevY, nx, ny, 1, color);
			prevX = nx;
			prevY = ny;
		}
	}

	private static final class TargetLock
	{
		final String name;
		final double distance;
		final float idealDivePitch;
		final float yawDeltaDeg;

		TargetLock(String name, double distance, float idealDivePitch,
			float yawDeltaDeg)
		{
			this.name = name;
			this.distance = distance;
			this.idealDivePitch = idealDivePitch;
			this.yawDeltaDeg = yawDeltaDeg;
		}
	}
}
