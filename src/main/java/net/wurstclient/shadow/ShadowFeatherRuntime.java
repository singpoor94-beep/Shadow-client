package net.wurstclient.shadow;

import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Deque;
import java.util.Locale;

import org.lwjgl.glfw.GLFW;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.EntityHitResult;
import net.wurstclient.WurstClient;
import net.wurstclient.events.GUIRenderListener;
import net.wurstclient.events.LeftClickListener;
import net.wurstclient.events.RightClickListener;
import net.wurstclient.events.UpdateListener;
import net.wurstclient.hack.HackList;
import net.wurstclient.util.ShadowFonts;
import net.wurstclient.util.ShadowTargetCache;

public final class ShadowFeatherRuntime implements GUIRenderListener,
	UpdateListener, LeftClickListener, RightClickListener
{
	private static final Identifier HUD_CARD_TEX = Identifier
		.fromNamespaceAndPath("wurst", "textures/shadow/ui/hud_card.png");

	private static final ShadowFeatherRuntime INSTANCE =
		new ShadowFeatherRuntime();
	private static boolean registered;

	// FreeLook (First-Person Hold-to-Look with smooth return)
	private static boolean freeLookHolding;
	private static boolean freeLookReturning;
	private static float freeYaw;
	private static float freePitch;
	private static CameraType savedCameraType;
	private static long lastFreeLookNs;

	// Menu hotkey edge trigger
	private static boolean wasMenuKeyDown;

	// Motion Blur velocity tracking
	private static float prevCamYaw;
	private static float prevCamPitch;
	private static boolean hasPrevCam;
	private static float smoothYawVel;
	private static float smoothPitchVel;
	private static float smoothRadialVel;
	private static long lastBlurNs;

	// Smooth PvP HUD state
	private final Deque<Long> leftClicks = new ArrayDeque<>();
	private final Deque<Long> rightClicks = new ArrayDeque<>();
	private boolean wasLeftDown;
	private boolean wasRightDown;

	private LivingEntity activeTarget;
	private long targetUntilMs;
	private int targetId = -1;
	private long shieldStunUntilMs;
	private int comboCount;
	private long comboUntilMs;
	private double lastReach;
	private long reachUntilMs;
	private int lastTargetHurtTime;

	private static String toastText = "";
	private static long toastUntilMs;

	private ShadowFeatherRuntime()
	{
	}

	public static ShadowFeatherRuntime getInstance()
	{
		return INSTANCE;
	}

	public static void ensureRegistered()
	{
		if(registered)
			return;
		if(WurstClient.INSTANCE == null
			|| WurstClient.INSTANCE.getEventManager() == null)
			return;

		ShadowFeatherConfig.ensureLoaded();
		ShadowHudLayout.ensureLoaded();
		ShadowCosmeticsManager.ensureInitialized();

		var em = WurstClient.INSTANCE.getEventManager();
		em.add(GUIRenderListener.class, INSTANCE);
		em.add(UpdateListener.class, INSTANCE);
		em.add(LeftClickListener.class, INSTANCE);
		em.add(RightClickListener.class, INSTANCE);
		registered = true;
	}

	public static void showToast(String msg)
	{
		toastText = msg == null ? "" : msg;
		toastUntilMs = System.currentTimeMillis() + 3000L;
	}

	public static boolean isKeyPressed(int glfwKey)
	{
		if(glfwKey <= 0)
			return false;
		Minecraft mc = Minecraft.getInstance();
		if(mc == null || mc.getWindow() == null)
			return false;
		try
		{
			long handle = getWindowHandle(mc.getWindow());
			if(handle != 0L)
				return GLFW.glfwGetKey(handle, glfwKey) == GLFW.GLFW_PRESS;
		}catch(Throwable ignored)
		{
		}
		return false;
	}

	private static long getWindowHandle(Object window)
	{
		for(String name : new String[]{"handle", "getWindow"})
		{
			try
			{
				Method m = window.getClass().getMethod(name);
				Object res = m.invoke(window);
				if(res instanceof Long l)
					return l;
			}catch(Throwable ignored)
			{
			}
		}
		return 0L;
	}

	// Called every rendered frame from ShadowMotionBlurMixin
	public static void onFrameTick()
	{
		ensureRegistered();
		Minecraft mc = Minecraft.getInstance();
		if(mc == null || mc.player == null)
		{
			freeLookHolding = false;
			freeLookReturning = false;
			hasPrevCam = false;
			return;
		}

		// 1. Hub Hotkey (opens Feather Hub in-game when no screen is open)
		boolean menuDown = mc.gui.screen() == null
			&& isKeyPressed(ShadowFeatherConfig.menuKey);
		if(menuDown && !wasMenuKeyDown)
			mc.gui.setScreen(new ShadowFeatherScreen(null));
		wasMenuKeyDown = menuDown;

		// FreeLook state is updated inside ShadowFreeLookCameraMixin right before Camera.setRotation
	}

	public static void updateFreeLook()
	{
		ensureRegistered();
		Minecraft mc = Minecraft.getInstance();
		if(mc == null || mc.player == null)
		{
			freeLookHolding = false;
			freeLookReturning = false;
			return;
		}

		// 2. First-Person Hold-to-FreeLook (no forced third-person view!)
		long nowNs = System.nanoTime();
		float dt = lastFreeLookNs == 0L ? 0.016F
			: Math.min(0.06F, (nowNs - lastFreeLookNs) / 1_000_000_000.0F);
		lastFreeLookNs = nowNs;

		boolean wantHold = ShadowFeatherConfig.freeLookEnabled
			&& mc.gui.screen() == null
			&& isKeyPressed(ShadowFeatherConfig.freeLookKey);

		if(wantHold && !freeLookHolding)
		{
			freeLookHolding = true;
			freeLookReturning = false;
			freeYaw = mc.player.getYRot();
			freePitch = mc.player.getXRot();
			savedCameraType = mc.options.getCameraType();
			if(ShadowFeatherConfig.freeLookThirdPerson
				&& savedCameraType == CameraType.FIRST_PERSON)
			{
				mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
			}
		}else if(!wantHold && freeLookHolding)
		{
			freeLookHolding = false;
			if(ShadowFeatherConfig.freeLookThirdPerson
				&& savedCameraType != null)
			{
				mc.options.setCameraType(savedCameraType);
				savedCameraType = null;
			}
			freeLookReturning = ShadowFeatherConfig.freeLookSmoothReturn;
		}

		if(freeLookReturning && !freeLookHolding)
		{
			float targetYaw = mc.player.getYRot();
			float targetPitch = mc.player.getXRot();
			float dYaw = wrapDegrees(targetYaw - freeYaw);
			float dPitch = targetPitch - freePitch;
			float factor = 1.0F - (float)Math.exp(-18.0F * dt);
			freeYaw += dYaw * factor;
			freePitch += dPitch * factor;
			if(Math.abs(dYaw) < 0.35F && Math.abs(dPitch) < 0.35F)
				freeLookReturning = false;
		}
	}

	public static boolean isFreeLookActive()
	{
		return freeLookHolding || freeLookReturning;
	}

	public static boolean isFreeLookConsumingMouse()
	{
		return freeLookHolding;
	}

	public static float getFreeLookYaw()
	{
		return freeYaw;
	}

	public static float getFreeLookPitch()
	{
		return freePitch;
	}

	public static void addFreeLookDelta(double deltaX, double deltaY)
	{
		float sign = ShadowFeatherConfig.freeLookInvertPitch ? -1.0F : 1.0F;
		freeYaw += (float)(deltaX * 0.15);
		freePitch = Math.max(-90.0F,
			Math.min(90.0F, freePitch + (float)(deltaY * 0.15) * sign));
	}

	// Returns the MC 26.2 GPU Motion Blur PostChain Identifier to run this frame (or null when stationary)
	public static Identifier selectMotionBlurEffect()
	{
		ShadowFeatherConfig.ensureLoaded();
		if(!ShadowFeatherConfig.motionBlurEnabled)
		{
			hasPrevCam = false;
			return null;
		}

		Minecraft mc = Minecraft.getInstance();
		if(mc == null || mc.player == null || mc.gui.screen() != null)
		{
			hasPrevCam = false;
			return null;
		}

		float camYaw = isFreeLookActive() ? freeYaw : mc.player.getYRot();
		float camPitch = isFreeLookActive() ? freePitch : mc.player.getXRot();

		long now = System.nanoTime();
		float dt = lastBlurNs == 0L ? 0.016F
			: Math.max(0.002F, Math.min(0.06F, (now - lastBlurNs) / 1e9F));
		lastBlurNs = now;

		if(!hasPrevCam)
		{
			prevCamYaw = camYaw;
			prevCamPitch = camPitch;
			hasPrevCam = true;
			smoothYawVel = 0.0F;
			smoothPitchVel = 0.0F;
			smoothRadialVel = 0.0F;
			return null;
		}

		float dYaw = Math.abs(wrapDegrees(camYaw - prevCamYaw));
		float dPitch = Math.abs(camPitch - prevCamPitch);
		prevCamYaw = camYaw;
		prevCamPitch = camPitch;

		// Normalize to 60fps-equivalent deg/frame
		float norm = 0.0166F / dt;
		float instYaw = Math.min(45.0F, dYaw * norm);
		float instPitch = Math.min(45.0F, dPitch * norm);

		float decay = (float)Math.pow(
			Math.max(0.15F, Math.min(0.94F, ShadowFeatherConfig.motionBlurSmoothness)),
			dt * 60.0F);
		smoothYawVel = Math.max(instYaw, smoothYawVel * decay);
		smoothPitchVel = Math.max(instPitch, smoothPitchVel * decay);

		float speed = (float)mc.player.getDeltaMovement().length();
		float targetRadial = (ShadowFeatherConfig.motionBlurRadialMove
			&& (mc.player.isFallFlying() || speed > 0.34F))
				? Math.min(18.0F, speed * 22.0F) : 0.0F;
		smoothRadialVel =
			smoothRadialVel * decay + targetRadial * (1.0F - decay);

		float peakRot = Math.max(smoothYawVel, smoothPitchVel);
		float threshold = ShadowFeatherConfig.motionBlurThreshold;

		String axis;
		float intensity;

		if(peakRot >= threshold)
		{
			axis = smoothYawVel >= smoothPitchVel ? "h" : "v";
			intensity = ((peakRot - threshold) / 9.5F)
				* ShadowFeatherConfig.motionBlurStrength;
		}else if(smoothRadialVel >= threshold * 2.4F)
		{
			axis = "r";
			intensity = ((smoothRadialVel - threshold * 2.4F) / 14.0F)
				* ShadowFeatherConfig.motionBlurStrength;
		}else
		{
			return null;
		}

		if(intensity < 0.08F)
			return null;

		int tier;
		if(intensity < 0.28F)
			tier = 1;
		else if(intensity < 0.52F)
			tier = 2;
		else if(intensity < 0.78F)
			tier = 3;
		else
			tier = 4;

		return Identifier.fromNamespaceAndPath("wurst",
			"shadow_mb_" + axis + tier);
	}

	private static float wrapDegrees(float deg)
	{
		float r = deg % 360.0F;
		if(r >= 180.0F)
			r -= 360.0F;
		if(r < -180.0F)
			r += 360.0F;
		return r;
	}

	// --- 1-Click Server Presets ---
	public static void applyPreset(int presetIndex)
	{
		HackList hax = WurstClient.INSTANCE.getHax();
		if(hax == null)
			return;

		ShadowFeatherConfig.optimizerEnabled = true;
		ShadowFeatherConfig.pvpHudEnabled = true;
		ShadowFeatherConfig.smoothZoomEnabled = true;
		hax.noFireOverlayHack.setEnabled(true);
		hax.noHurtcamHack.setEnabled(true);

		String name;
		switch(presetIndex)
		{
			case 0 -> {
				name = "WaterMC Mace";
				ShadowFeatherConfig.fpsProfile =
					ShadowFeatherConfig.PROFILE_MAX_FPS;
				hax.antiBanHack.setEnabled(true);
				hax.autoElytraHack.setEnabled(true);
				hax.autoMaceHack.setEnabled(true);
				hax.aimAssistHack.setEnabled(true);
				hax.shieldStunHack.setEnabled(true);
				hax.elytraHudHack.setEnabled(true);
				hax.autoTotemHack.setEnabled(true);
				hax.prePotHack.setEnabled(false);
			}
			case 1 -> {
				name = "Strict Server";
				ShadowFeatherConfig.fpsProfile =
					ShadowFeatherConfig.PROFILE_MAX_FPS;
				hax.antiBanHack.setEnabled(true);
				hax.autoElytraHack.setEnabled(true);
				hax.autoMaceHack.setEnabled(true);
				hax.aimAssistHack.setEnabled(true);
				hax.shieldStunHack.setEnabled(true);
				hax.elytraHudHack.setEnabled(true);
				hax.autoTotemHack.setEnabled(false);
				hax.windBounceHack.setEnabled(false);
			}
			case 2 -> {
				name = "CPvP (Crystal)";
				ShadowFeatherConfig.fpsProfile =
					ShadowFeatherConfig.PROFILE_MAX_FPS;
				hax.antiBanHack.setEnabled(true);
				hax.autoTotemHack.setEnabled(true);
				hax.prePotHack.setEnabled(true);
				hax.aimAssistHack.setEnabled(true);
				hax.shieldStunHack.setEnabled(true);
				hax.autoMaceHack.setEnabled(false);
				hax.autoElytraHack.setEnabled(false);
				hax.elytraHudHack.setEnabled(false);
			}
			default -> {
				name = "Legit / Visuals Only";
				ShadowFeatherConfig.fpsProfile =
					ShadowFeatherConfig.PROFILE_BALANCED;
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
		ShadowFeatherConfig.save();
		showToast("Preset Applied: " + name);
	}

	// --- Combat Tracking & Smooth Feather PvP HUD ---
	@Override
	public void onLeftClick(LeftClickEvent event)
	{
		long now = System.currentTimeMillis();
		recordClick(leftClicks, now);
		Minecraft mc = Minecraft.getInstance();
		if(mc == null || mc.player == null)
			return;

		if(mc.hitResult instanceof EntityHitResult ehr
			&& ehr.getEntity() instanceof LivingEntity le && le != mc.player)
		{
			setCombatTarget(le, now);
			lastReach = mc.player.getEyePosition()
				.distanceTo(le.getBoundingBox().getCenter());
			reachUntilMs = now + 3500L;
			if(le.isBlocking() && mc.player.getMainHandItem().is(ItemTags.AXES))
				shieldStunUntilMs = now + 5000L;
		}
	}

	@Override
	public void onRightClick(RightClickEvent event)
	{
		recordClick(rightClicks, System.currentTimeMillis());
	}

	@Override
	public void onUpdate()
	{
		Minecraft mc = Minecraft.getInstance();
		if(mc == null || mc.player == null || mc.level == null)
			return;

		long now = System.currentTimeMillis();
		pruneClicks(leftClicks, now);
		pruneClicks(rightClicks, now);

		boolean lDown = mc.options.keyAttack.isDown();
		boolean rDown = mc.options.keyUse.isDown();
		if(lDown && !wasLeftDown
			&& (leftClicks.isEmpty() || now - leftClicks.peekLast() > 35L))
			recordClick(leftClicks, now);
		if(rDown && !wasRightDown
			&& (rightClicks.isEmpty() || now - rightClicks.peekLast() > 35L))
			recordClick(rightClicks, now);
		wasLeftDown = lDown;
		wasRightDown = rDown;

		if(mc.hitResult instanceof EntityHitResult ehr
			&& ehr.getEntity() instanceof LivingEntity le && le != mc.player
			&& le.isAlive())
		{
			setCombatTarget(le, now);
		}else if(activeTarget == null || !activeTarget.isAlive()
			|| now > targetUntilMs)
		{
			LivingEntity nearest = null;
			double bestSq = 36.0;
			for(Entity e : ShadowTargetCache.getMeleeTargets())
			{
				if(e instanceof Player p && p != mc.player && p.isAlive())
				{
					double dSq = p.distanceToSqr(mc.player);
					if(dSq < bestSq)
					{
						bestSq = dSq;
						nearest = p;
					}
				}
			}
			if(nearest != null)
				setCombatTarget(nearest, now);
			else if(now > targetUntilMs)
				activeTarget = null;
		}

		if(activeTarget != null && activeTarget.isAlive())
		{
			int ht = activeTarget.hurtTime;
			if(ht > lastTargetHurtTime && ht >= 8
				&& activeTarget.distanceToSqr(mc.player) <= 36.0)
			{
				comboCount = now <= comboUntilMs ? comboCount + 1 : 1;
				comboUntilMs = now + 3200L;
				if(activeTarget.isBlocking()
					&& mc.player.getMainHandItem().is(ItemTags.AXES))
					shieldStunUntilMs = now + 5000L;
			}
			lastTargetHurtTime = ht;
		}

		if(mc.player.hurtTime >= 9 || now > comboUntilMs)
			comboCount = 0;
	}

	private void setCombatTarget(LivingEntity le, long now)
	{
		if(le.getId() != targetId)
		{
			targetId = le.getId();
			lastTargetHurtTime = le.hurtTime;
			shieldStunUntilMs = 0L;
		}
		activeTarget = le;
		targetUntilMs = now + 4000L;
	}

	@Override
	public void onRenderGUI(GuiGraphicsExtractor g, float partialTicks)
	{
		Minecraft mc = Minecraft.getInstance();
		if(mc == null || mc.player == null || mc.gui.screen() != null)
			return;

		if(ShadowFeatherConfig.pvpHudEnabled)
			renderAllWidgets(g, false);
		renderToast(g, mc);
	}

	public static int[] getWidgetSize(String id)
	{
		return switch(id)
		{
			case ShadowHudLayout.W_KEYSTROKES -> new int[]{76, 74};
			case ShadowHudLayout.W_TARGET -> new int[]{152, 50};
			case ShadowHudLayout.W_ARMOR -> new int[]{116, 58};
			case ShadowHudLayout.W_POTIONS -> new int[]{118, 48};
			case ShadowHudLayout.W_STATS -> new int[]{110, 19};
			case ShadowHudLayout.W_COMBAT -> new int[]{118, 19};
			case ShadowHudLayout.W_SPRINT -> new int[]{88, 17};
			default -> new int[]{90, 20};
		};
	}

	public void renderAllWidgets(GuiGraphicsExtractor g, boolean editorPreview)
	{
		Minecraft mc = Minecraft.getInstance();
		if(mc == null || mc.player == null)
			return;

		ShadowFeatherConfig.ensureLoaded();
		ShadowHudLayout.ensureLoaded();

		int sw = g.guiWidth();
		int sh = g.guiHeight();
		float alphaMult = 1.0F;
		if(!editorPreview && ShadowFeatherConfig.dimOnElytraHud
			&& mc.player.isFallFlying() && WurstClient.INSTANCE.getHax() != null
			&& WurstClient.INSTANCE.getHax().elytraHudHack.isEnabled())
		{
			alphaMult = 0.42F;
		}

		int accentRgb = ShadowFeatherConfig.getAccentRgb();
		int bgAlpha = Math.max(30, Math.min(245,
			(int)(ShadowFeatherConfig.hudOpacity * 255.0F * alphaMult)));
		int textAlpha = Math.max(80, Math.min(255, (int)(255.0F * alphaMult)));

		if(ShadowFeatherConfig.showKeystrokes || editorPreview)
		{
			int[] sz = getWidgetSize(ShadowHudLayout.W_KEYSTROKES);
			int x = ShadowHudLayout.getX(ShadowHudLayout.W_KEYSTROKES, sw,
				sz[0]);
			int y = ShadowHudLayout.getY(ShadowHudLayout.W_KEYSTROKES, sh,
				sz[1]);
			drawKeystrokes(g, mc, x, y, bgAlpha, textAlpha, accentRgb);
		}
		if(ShadowFeatherConfig.showStats || editorPreview)
		{
			int[] sz = getWidgetSize(ShadowHudLayout.W_STATS);
			int x = ShadowHudLayout.getX(ShadowHudLayout.W_STATS, sw, sz[0]);
			int y = ShadowHudLayout.getY(ShadowHudLayout.W_STATS, sh, sz[1]);
			drawStatsPill(g, mc, x, y, sz[0], sz[1], textAlpha);
		}
		if(ShadowFeatherConfig.showCombatPills || editorPreview)
		{
			int[] sz = getWidgetSize(ShadowHudLayout.W_COMBAT);
			int x = ShadowHudLayout.getX(ShadowHudLayout.W_COMBAT, sw, sz[0]);
			int y = ShadowHudLayout.getY(ShadowHudLayout.W_COMBAT, sh, sz[1]);
			drawCombatPill(g, mc, x, y, sz[0], sz[1], textAlpha);
		}
		if(ShadowFeatherConfig.showSprintPill || editorPreview)
		{
			int[] sz = getWidgetSize(ShadowHudLayout.W_SPRINT);
			int x = ShadowHudLayout.getX(ShadowHudLayout.W_SPRINT, sw, sz[0]);
			int y = ShadowHudLayout.getY(ShadowHudLayout.W_SPRINT, sh, sz[1]);
			drawSprintPill(g, mc, x, y, sz[0], sz[1], textAlpha, accentRgb);
		}
		if((ShadowFeatherConfig.showTargetHud && activeTarget != null
			&& activeTarget.isAlive()) || editorPreview)
		{
			int[] sz = getWidgetSize(ShadowHudLayout.W_TARGET);
			int x = ShadowHudLayout.getX(ShadowHudLayout.W_TARGET, sw, sz[0]);
			int y = ShadowHudLayout.getY(ShadowHudLayout.W_TARGET, sh, sz[1]);
			drawTargetHud(g, mc, x, y, sz[0], sz[1], bgAlpha, textAlpha,
				accentRgb, editorPreview);
		}
		if(ShadowFeatherConfig.showArmorHud || editorPreview)
		{
			int[] sz = getWidgetSize(ShadowHudLayout.W_ARMOR);
			int x = ShadowHudLayout.getX(ShadowHudLayout.W_ARMOR, sw, sz[0]);
			int y = ShadowHudLayout.getY(ShadowHudLayout.W_ARMOR, sh, sz[1]);
			drawArmorHud(g, mc, x, y, sz[0], sz[1], textAlpha, accentRgb);
		}
		if(ShadowFeatherConfig.showPotions || editorPreview)
		{
			int[] sz = getWidgetSize(ShadowHudLayout.W_POTIONS);
			int x = ShadowHudLayout.getX(ShadowHudLayout.W_POTIONS, sw, sz[0]);
			int y = ShadowHudLayout.getY(ShadowHudLayout.W_POTIONS, sh, sz[1]);
			drawPotionsHud(g, mc, x, y, sz[0], textAlpha, editorPreview);
		}
	}

	private void drawSmoothCard(GuiGraphicsExtractor g, int x, int y, int w,
		int h)
	{
		try
		{
			g.blit(RenderPipelines.GUI_TEXTURED, HUD_CARD_TEX, x, y, 0.0F, 0.0F,
				w, h, w, h);
		}catch(Throwable ignored)
		{
			g.fill(x, y, x + w, y + h, 0xCC0C0D12);
		}
	}

	private void drawKeystrokes(GuiGraphicsExtractor g, Minecraft mc, int x,
		int y, int bgAlpha, int textAlpha, int accentRgb)
	{
		int k = 23;
		int gap = 3;
		drawKeyTile(g, mc, x + k + gap, y, k, 18, "W",
			mc.options.keyUp.isDown(), bgAlpha, textAlpha, accentRgb);
		drawKeyTile(g, mc, x, y + 21, k, 18, "A", mc.options.keyLeft.isDown(),
			bgAlpha, textAlpha, accentRgb);
		drawKeyTile(g, mc, x + k + gap, y + 21, k, 18, "S",
			mc.options.keyDown.isDown(), bgAlpha, textAlpha, accentRgb);
		drawKeyTile(g, mc, x + (k + gap) * 2, y + 21, k, 18, "D",
			mc.options.keyRight.isDown(), bgAlpha, textAlpha, accentRgb);

		int mbW = (k * 3 + gap * 2 - gap) / 2;
		drawKeyTile(g, mc, x, y + 42, mbW, 18, "L " + leftClicks.size(),
			mc.options.keyAttack.isDown(), bgAlpha, textAlpha, accentRgb);
		drawKeyTile(g, mc, x + mbW + gap, y + 42, mbW, 18,
			"R " + rightClicks.size(), mc.options.keyUse.isDown(), bgAlpha,
			textAlpha, accentRgb);
		drawKeyTile(g, mc, x, y + 63, k * 3 + gap * 2, 10, "---",
			mc.options.keyJump.isDown(), bgAlpha, textAlpha, accentRgb);
	}

	private void drawKeyTile(GuiGraphicsExtractor g, Minecraft mc, int x, int y,
		int w, int h, String label, boolean down, int bgAlpha, int textAlpha,
		int accentRgb)
	{
		if(down)
			g.fill(x, y, x + w, y + h,
				(Math.min(255, bgAlpha + 45) << 24) | accentRgb);
		else
			drawSmoothCard(g, x, y, w, h);

		int col = down ? ((textAlpha << 24) | 0x0B0C10)
			: ((textAlpha << 24) | 0xF2F5FA);
		int tw = ShadowFonts.cleanWidth(mc.font, label);
		g.text(mc.font, ShadowFonts.clean(label), x + (w - tw) / 2,
			y + Math.max(1, (h - 8) / 2), col);
	}

	private void drawStatsPill(GuiGraphicsExtractor g, Minecraft mc, int x,
		int y, int w, int h, int textAlpha)
	{
		drawSmoothCard(g, x, y, w, h);
		int ping = 0;
		if(mc.getConnection() != null)
		{
			PlayerInfo info =
				mc.getConnection().getPlayerInfo(mc.player.getUUID());
			if(info != null)
				ping = info.getLatency();
		}
		String s = mc.getFps() + " FPS  •  " + ping + "ms";
		int tw = ShadowFonts.cleanWidth(mc.font, s);
		g.text(mc.font, ShadowFonts.clean(s), x + (w - tw) / 2, y + 5,
			(textAlpha << 24) | 0xEEF1F7);
	}

	private void drawCombatPill(GuiGraphicsExtractor g, Minecraft mc, int x,
		int y, int w, int h, int textAlpha)
	{
		drawSmoothCard(g, x, y, w, h);
		long now = System.currentTimeMillis();
		String reachStr = now <= reachUntilMs
			? String.format(Locale.US, "%.2fm", lastReach) : "0.00m";
		String s = "Combo " + comboCount + "  •  " + reachStr;
		int tw = ShadowFonts.cleanWidth(mc.font, s);
		g.text(mc.font, ShadowFonts.clean(s), x + (w - tw) / 2, y + 5,
			(textAlpha << 24) | 0xEEF1F7);
	}

	private void drawSprintPill(GuiGraphicsExtractor g, Minecraft mc, int x,
		int y, int w, int h, int textAlpha, int accentRgb)
	{
		drawSmoothCard(g, x, y, w, h);
		boolean sprinting = mc.player.isSprinting();
		String s = sprinting ? "SPRINTING" : "WALKING";
		int tw = ShadowFonts.cleanWidth(mc.font, s);
		int col = sprinting ? ((textAlpha << 24) | accentRgb)
			: ((textAlpha << 24) | 0x98A0B0);
		g.text(mc.font, ShadowFonts.clean(s), x + (w - tw) / 2, y + 4, col);
	}

	private void drawTargetHud(GuiGraphicsExtractor g, Minecraft mc, int x,
		int y, int w, int h, int bgAlpha, int textAlpha, int accentRgb,
		boolean preview)
	{
		drawSmoothCard(g, x, y, w, h);
		LivingEntity t = activeTarget;
		String name = preview && t == null ? "TargetPlayer"
			: t.getName().getString();
		float hp = preview && t == null ? 14.5F : t.getHealth();
		float maxHp = preview && t == null ? 20.0F
			: Math.max(1.0F, t.getMaxHealth());
		float abs = preview && t == null ? 2.0F : t.getAbsorptionAmount();
		int armor = preview && t == null ? 18 : t.getArmorValue();

		int ax = x + 7;
		int ay = y + 7;
		boolean drewHead = false;
		if(t instanceof Player p && mc.getConnection() != null)
		{
			PlayerInfo info = mc.getConnection().getPlayerInfo(p.getUUID());
			if(info != null)
			{
				try
				{
					Identifier tex = info.getSkin().body().texturePath();
					g.blit(RenderPipelines.GUI_TEXTURED, tex, ax, ay, 24.0F,
						24.0F, 24, 24, 192, 192);
					g.blit(RenderPipelines.GUI_TEXTURED, tex, ax, ay, 120.0F,
						24.0F, 24, 24, 192, 192);
					drewHead = true;
				}catch(Throwable ignored)
				{
				}
			}
		}
		if(!drewHead)
		{
			g.fill(ax, ay, ax + 24, ay + 24, (bgAlpha << 24) | 0x202430);
			g.text(mc.font,
				ShadowFonts.clean(name.isEmpty() ? "?" : name.substring(0, 1)),
				ax + 9, ay + 8, (textAlpha << 24) | 0xFFFFFF);
		}

		int tx = x + 38;
		String shortName = name.length() > 14 ? name.substring(0, 14) : name;
		g.text(mc.font, ShadowFonts.clean(shortName), tx, y + 6,
			(textAlpha << 24) | 0xFFFFFF);

		String hpTxt = String.format(Locale.US, "%.1f HP  •  Armor %d",
			hp + abs, armor);
		g.text(mc.font, ShadowFonts.clean(hpTxt), tx, y + 17,
			(textAlpha << 24) | 0xC2C8D6);

		int barW = w - 45;
		int barY = y + 29;
		g.fill(tx, barY, tx + barW, barY + 4, (bgAlpha << 24) | 0x1D202A);
		float ratio = Math.max(0.0F, Math.min(1.0F, hp / maxHp));
		int hpColor = ratio > 0.5F ? accentRgb
			: (ratio > 0.25F ? 0xF0B442 : 0xE63946);
		g.fill(tx, barY, tx + Math.round(barW * ratio), barY + 4,
			(textAlpha << 24) | hpColor);

		long now = System.currentTimeMillis();
		int bx = tx;
		int by = y + 37;
		if(preview || now < shieldStunUntilMs)
		{
			float rem = preview ? 3.8F
				: Math.max(0.0F, (shieldStunUntilMs - now) / 1000.0F);
			String st = String.format(Locale.US, "STUN %.1fs", rem);
			g.text(mc.font, ShadowFonts.clean(st), bx, by,
				(textAlpha << 24) | 0xFF6B6B);
			bx += ShadowFonts.cleanWidth(mc.font, st) + 6;
		}
		if(preview || isMaceLethal(mc, t))
		{
			g.text(mc.font, ShadowFonts.clean("LETHAL"), bx, by,
				(textAlpha << 24) | 0x56E8A6);
		}
	}

	private boolean isMaceLethal(Minecraft mc, LivingEntity target)
	{
		if(target == null)
			return false;
		float fall = (float)mc.player.fallDistance;
		if(fall < 2.5F)
			return false;
		Inventory inv = mc.player.getInventory();
		boolean hasMace = false;
		for(int i = 0; i <= 8; i++)
			if(inv.getItem(i).is(Items.MACE))
				hasMace = true;
		if(!hasMace)
			return false;
		double rawDmg = fall <= 3.0F ? 6.0 + fall * 4.0
			: (fall <= 8.0F ? 18.0 + (fall - 3.0) * 2.0
				: 28.0 + (fall - 8.0));
		double est = rawDmg * Math.max(0.25, 1.0 - target.getArmorValue() * 0.03);
		return est >= target.getHealth() + target.getAbsorptionAmount();
	}

	private void drawArmorHud(GuiGraphicsExtractor g, Minecraft mc, int x,
		int y, int w, int h, int textAlpha, int accentRgb)
	{
		drawSmoothCard(g, x, y, w, h);
		EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST,
			EquipmentSlot.LEGS, EquipmentSlot.FEET};
		String[] tags = {"H", "C", "L", "B"};

		for(int i = 0; i < slots.length; i++)
		{
			ItemStack st = mc.player.getItemBySlot(slots[i]);
			String tag = (slots[i] == EquipmentSlot.CHEST
				&& st.is(Items.ELYTRA)) ? "ELY" : tags[i];
			String val = "--";
			int col = 0x6A7080;
			if(!st.isEmpty())
			{
				if(st.isDamageableItem() && st.getMaxDamage() > 0)
				{
					int pct = Math.max(0, Math.round(
						100.0F * (st.getMaxDamage() - st.getDamageValue())
							/ (float)st.getMaxDamage()));
					val = pct + "%";
					col = pct <= 15 ? 0xFF5C66
						: (pct <= 35 ? 0xF5C242 : 0xEDF0F7);
				}else
				{
					val = "OK";
					col = 0xEDF0F7;
				}
			}
			int cx = x + (i % 2 == 0 ? 8 : 62);
			int cy = y + 6 + (i / 2) * 14;
			g.text(mc.font, ShadowFonts.clean(tag + " " + val), cx, cy,
				(textAlpha << 24) | col);
		}

		int totems = 0;
		Inventory inv = mc.player.getInventory();
		for(int i = 0; i < 36; i++)
			if(inv.getItem(i).is(Items.TOTEM_OF_UNDYING))
				totems += inv.getItem(i).getCount();
		if(mc.player.getOffhandItem().is(Items.TOTEM_OF_UNDYING))
			totems += mc.player.getOffhandItem().getCount();

		int tCol = totems == 0 ? 0xFF5C66
			: (totems <= 2 ? 0xF5C242 : accentRgb);
		g.text(mc.font, ShadowFonts.clean("Totems: " + totems), x + 8, y + 41,
			(textAlpha << 24) | tCol);
	}

	private void drawPotionsHud(GuiGraphicsExtractor g, Minecraft mc, int x,
		int y, int w, int textAlpha, boolean preview)
	{
		Collection<MobEffectInstance> effects = mc.player.getActiveEffects();
		if(effects.isEmpty() && !preview)
			return;
		int rows = effects.isEmpty() ? 2 : Math.min(5, effects.size());
		drawSmoothCard(g, x, y, w, 12 + rows * 12);

		if(effects.isEmpty())
		{
			g.text(mc.font, ShadowFonts.clean("Strength II  1:20"), x + 7,
				y + 6, (textAlpha << 24) | 0xEDF0F7);
			g.text(mc.font, ShadowFonts.clean("Speed II  0:18"), x + 7, y + 18,
				(textAlpha << 24) | 0xF5C242);
			return;
		}
		int idx = 0;
		for(MobEffectInstance inst : effects)
		{
			if(idx >= 5)
				break;
			String name = inst.getEffect().value().getDisplayName().getString();
			if(name.length() > 9)
				name = name.substring(0, 9);
			int dur = inst.getDuration();
			int secs = dur < 0 ? 999 : dur / 20;
			String t = dur < 0 ? "INF"
				: String.format(Locale.US, "%d:%02d", secs / 60, secs % 60);
			int col = (dur >= 0 && secs <= 20) ? 0xF5C242 : 0xEDF0F7;
			g.text(mc.font,
				ShadowFonts.clean(name + " " + (inst.getAmplifier() + 1) + "  "
					+ t),
				x + 7, y + 6 + idx * 12, (textAlpha << 24) | col);
			idx++;
		}
	}

	private void renderToast(GuiGraphicsExtractor g, Minecraft mc)
	{
		if(System.currentTimeMillis() > toastUntilMs || toastText.isEmpty())
			return;
		int tw = ShadowFonts.cleanWidth(mc.font, toastText) + 22;
		int tx = (g.guiWidth() - tw) / 2;
		int ty = 12;
		drawSmoothCard(g, tx, ty, tw, 20);
		g.text(mc.font, ShadowFonts.clean(toastText), tx + 11, ty + 6,
			0xFFFFFFFF);
	}

	private static void recordClick(Deque<Long> q, long now)
	{
		q.addLast(now);
		pruneClicks(q, now);
	}

	private static void pruneClicks(Deque<Long> q, long now)
	{
		while(!q.isEmpty() && now - q.peekFirst() > 1000L)
			q.removeFirst();
	}
}
