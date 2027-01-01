package net.wurstclient.hacks;

import java.awt.Color;
import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Deque;
import java.util.Locale;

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
import net.wurstclient.Category;
import net.wurstclient.SearchTags;
import net.wurstclient.events.GUIRenderListener;
import net.wurstclient.events.LeftClickListener;
import net.wurstclient.events.RightClickListener;
import net.wurstclient.events.UpdateListener;
import net.wurstclient.hack.Hack;
import net.wurstclient.settings.CheckboxSetting;
import net.wurstclient.settings.ColorSetting;
import net.wurstclient.settings.SliderSetting;
import net.wurstclient.settings.SliderSetting.ValueDisplay;
import net.wurstclient.shadow.ShadowHudLayout;
import net.wurstclient.util.ShadowTargetCache;

@SearchTags({"pvp hud", "feather hud", "keystrokes", "cps", "target hud",
	"armor hud", "potion hud", "fps", "ping", "combo", "reach"})
public final class PvpHudHack extends Hack implements GUIRenderListener,
	UpdateListener, LeftClickListener, RightClickListener
{
	private final CheckboxSetting showKeystrokes = new CheckboxSetting(
		"Keystrokes + CPS",
		"Borderless WASD, LMB, RMB, and SPACE tiles with live L/R CPS.", true);

	private final CheckboxSetting showTargetHud = new CheckboxSetting(
		"Target HUD",
		"Shows current target head, HP, armor, Shield Stun timer, and Mace Lethal indicator.",
		true);

	private final CheckboxSetting showArmorHud = new CheckboxSetting(
		"Armor & Totems",
		"Shows Helmet, Chest/Elytra, Leggings, Boots durability % and total Totem count.",
		true);

	private final CheckboxSetting showPotions = new CheckboxSetting(
		"Potion Status",
		"Shows active effects with timers and highlights <= 20s for PrePot.",
		true);

	private final CheckboxSetting showStats = new CheckboxSetting(
		"FPS & Ping Pill", "Compact FPS and server ping pill.", true);

	private final CheckboxSetting showCombatPills = new CheckboxSetting(
		"Combo & Reach Pill", "Tracks live hit combo and last attack reach.",
		true);

	private final CheckboxSetting showSprintPill = new CheckboxSetting(
		"ToggleSprint Pill", "Compact sprint status indicator.", true);

	private final CheckboxSetting dimOnElytraHud = new CheckboxSetting(
		"Auto-Dim on ElytraHUD",
		"Dims PvP HUD widgets while ElytraHUD is active during glides.", true);

	private final ColorSetting accentColor = new ColorSetting("Accent Color",
		"Highlight color for pressed keys, health bars, and active badges.",
		new Color(235, 240, 250));

	private final SliderSetting bgOpacity = new SliderSetting("Card Opacity",
		"Opacity of obsidian background cards.", 0.78, 0.20, 0.98, 0.02,
		ValueDisplay.PERCENTAGE);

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

	public PvpHudHack()
	{
		super("PvpHud");
		setCategory(Category.RENDER);

		addSetting(showKeystrokes);
		addSetting(showTargetHud);
		addSetting(showArmorHud);
		addSetting(showPotions);
		addSetting(showStats);
		addSetting(showCombatPills);
		addSetting(showSprintPill);
		addSetting(dimOnElytraHud);
		addSetting(accentColor);
		addSetting(bgOpacity);
	}

	public static void showToast(String msg)
	{
		toastText = msg == null ? "" : msg;
		toastUntilMs = System.currentTimeMillis() + 3200L;
	}

	@Override
	protected void onEnable()
	{
		ShadowHudLayout.ensureLoaded();
		EVENTS.add(GUIRenderListener.class, this);
		EVENTS.add(UpdateListener.class, this);
		EVENTS.add(LeftClickListener.class, this);
		EVENTS.add(RightClickListener.class, this);
	}

	@Override
	protected void onDisable()
	{
		EVENTS.remove(GUIRenderListener.class, this);
		EVENTS.remove(UpdateListener.class, this);
		EVENTS.remove(LeftClickListener.class, this);
		EVENTS.remove(RightClickListener.class, this);
		leftClicks.clear();
		rightClicks.clear();
		activeTarget = null;
	}

	@Override
	public void onLeftClick(LeftClickEvent event)
	{
		long now = System.currentTimeMillis();
		recordClick(leftClicks, now);
		if(MC.player == null)
			return;

		if(MC.hitResult instanceof EntityHitResult ehr
			&& ehr.getEntity() instanceof LivingEntity le && le != MC.player)
		{
			setCombatTarget(le, now);
			double dist = MC.player.getEyePosition()
				.distanceTo(le.getBoundingBox().getCenter());
			lastReach = dist;
			reachUntilMs = now + 3500L;

			if(le.isBlocking()
				&& MC.player.getMainHandItem().is(ItemTags.AXES))
			{
				shieldStunUntilMs = now + 5000L;
			}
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
		if(MC.player == null || MC.level == null)
			return;

		long now = System.currentTimeMillis();
		pruneClicks(leftClicks, now);
		pruneClicks(rightClicks, now);

		boolean lDown = MC.options.keyAttack.isDown();
		boolean rDown = MC.options.keyUse.isDown();
		if(lDown && !wasLeftDown && (leftClicks.isEmpty()
			|| now - leftClicks.peekLast() > 35L))
			recordClick(leftClicks, now);
		if(rDown && !wasRightDown && (rightClicks.isEmpty()
			|| now - rightClicks.peekLast() > 35L))
			recordClick(rightClicks, now);
		wasLeftDown = lDown;
		wasRightDown = rDown;

		// Crosshair target acquisition
		if(MC.hitResult instanceof EntityHitResult ehr
			&& ehr.getEntity() instanceof LivingEntity le && le != MC.player
			&& le.isAlive())
		{
			setCombatTarget(le, now);
		}else if(activeTarget == null || !activeTarget.isAlive()
			|| now > targetUntilMs)
		{
			// Fallback: closest combat player in 6m via shared target cache
			LivingEntity nearest = null;
			double bestSq = 36.0;
			for(Entity e : ShadowTargetCache.getMeleeTargets())
			{
				if(e instanceof Player p && p != MC.player && p.isAlive())
				{
					double dSq = p.distanceToSqr(MC.player);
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

		// Track combo hits & shield stuns on activeTarget
		if(activeTarget != null && activeTarget.isAlive())
		{
			int ht = activeTarget.hurtTime;
			if(ht > lastTargetHurtTime && ht >= 8
				&& activeTarget.distanceToSqr(MC.player) <= 36.0)
			{
				comboCount = now <= comboUntilMs ? comboCount + 1 : 1;
				comboUntilMs = now + 3200L;
				if(activeTarget.isBlocking()
					&& MC.player.getMainHandItem().is(ItemTags.AXES))
					shieldStunUntilMs = now + 5000L;
			}
			lastTargetHurtTime = ht;
		}

		if(MC.player.hurtTime >= 9)
			comboCount = 0;
		if(now > comboUntilMs)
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
		if(MC.player == null || MC.options.hideGui)
			return;
		if(MC.gui.screen() != null)
			return;

		renderAllWidgets(g, false);
		renderToast(g);
	}

	public void renderAllWidgets(GuiGraphicsExtractor g, boolean editorPreview)
	{
		ShadowHudLayout.ensureLoaded();
		int sw = g.guiWidth();
		int sh = g.guiHeight();
		float alphaMult = 1.0F;

		if(!editorPreview && dimOnElytraHud.isChecked() && MC.player != null
			&& MC.player.isFallFlying() && WURST.getHax() != null
			&& WURST.getHax().elytraHudHack.isEnabled())
		{
			alphaMult = 0.38F;
		}

		int accentRgb = accentColor.getColor().getRGB() & 0x00FFFFFF;
		int bgAlpha = Math.max(25,
			Math.min(250, (int)(bgOpacity.getValue() * 255.0 * alphaMult)));
		int textAlpha = Math.max(70, Math.min(255, (int)(255.0 * alphaMult)));

		if(showKeystrokes.isChecked() || editorPreview)
		{
			int[] sz = getWidgetSize(ShadowHudLayout.W_KEYSTROKES);
			int x = ShadowHudLayout.getX(ShadowHudLayout.W_KEYSTROKES, sw,
				sz[0]);
			int y = ShadowHudLayout.getY(ShadowHudLayout.W_KEYSTROKES, sh,
				sz[1]);
			drawKeystrokes(g, x, y, bgAlpha, textAlpha, accentRgb);
		}

		if(showStats.isChecked() || editorPreview)
		{
			int[] sz = getWidgetSize(ShadowHudLayout.W_STATS);
			int x = ShadowHudLayout.getX(ShadowHudLayout.W_STATS, sw, sz[0]);
			int y = ShadowHudLayout.getY(ShadowHudLayout.W_STATS, sh, sz[1]);
			drawStatsPill(g, x, y, sz[0], sz[1], bgAlpha, textAlpha, accentRgb);
		}

		if(showCombatPills.isChecked() || editorPreview)
		{
			int[] sz = getWidgetSize(ShadowHudLayout.W_COMBAT);
			int x = ShadowHudLayout.getX(ShadowHudLayout.W_COMBAT, sw, sz[0]);
			int y = ShadowHudLayout.getY(ShadowHudLayout.W_COMBAT, sh, sz[1]);
			drawCombatPill(g, x, y, sz[0], sz[1], bgAlpha, textAlpha,
				accentRgb);
		}

		if(showSprintPill.isChecked() || editorPreview)
		{
			int[] sz = getWidgetSize(ShadowHudLayout.W_SPRINT);
			int x = ShadowHudLayout.getX(ShadowHudLayout.W_SPRINT, sw, sz[0]);
			int y = ShadowHudLayout.getY(ShadowHudLayout.W_SPRINT, sh, sz[1]);
			drawSprintPill(g, x, y, sz[0], sz[1], bgAlpha, textAlpha,
				accentRgb);
		}

		if((showTargetHud.isChecked() && activeTarget != null
			&& activeTarget.isAlive()) || editorPreview)
		{
			int[] sz = getWidgetSize(ShadowHudLayout.W_TARGET);
			int x = ShadowHudLayout.getX(ShadowHudLayout.W_TARGET, sw, sz[0]);
			int y = ShadowHudLayout.getY(ShadowHudLayout.W_TARGET, sh, sz[1]);
			drawTargetHud(g, x, y, sz[0], sz[1], bgAlpha, textAlpha, accentRgb,
				editorPreview);
		}

		if(showArmorHud.isChecked() || editorPreview)
		{
			int[] sz = getWidgetSize(ShadowHudLayout.W_ARMOR);
			int x = ShadowHudLayout.getX(ShadowHudLayout.W_ARMOR, sw, sz[0]);
			int y = ShadowHudLayout.getY(ShadowHudLayout.W_ARMOR, sh, sz[1]);
			drawArmorHud(g, x, y, sz[0], sz[1], bgAlpha, textAlpha, accentRgb);
		}

		if(showPotions.isChecked() || editorPreview)
		{
			int[] sz = getWidgetSize(ShadowHudLayout.W_POTIONS);
			int x = ShadowHudLayout.getX(ShadowHudLayout.W_POTIONS, sw, sz[0]);
			int y = ShadowHudLayout.getY(ShadowHudLayout.W_POTIONS, sh, sz[1]);
			drawPotionsHud(g, x, y, sz[0], bgAlpha, textAlpha, accentRgb,
				editorPreview);
		}
	}

	public static int[] getWidgetSize(String id)
	{
		return switch(id)
		{
			case ShadowHudLayout.W_KEYSTROKES -> new int[]{74, 72};
			case ShadowHudLayout.W_TARGET -> new int[]{148, 48};
			case ShadowHudLayout.W_ARMOR -> new int[]{114, 58};
			case ShadowHudLayout.W_POTIONS -> new int[]{114, 48};
			case ShadowHudLayout.W_STATS -> new int[]{106, 18};
			case ShadowHudLayout.W_COMBAT -> new int[]{116, 18};
			case ShadowHudLayout.W_SPRINT -> new int[]{86, 16};
			default -> new int[]{90, 20};
		};
	}

	private void drawKeystrokes(GuiGraphicsExtractor g, int x, int y,
		int bgAlpha, int textAlpha, int accentRgb)
	{
		int k = 22;
		int gap = 3;
		boolean w = MC.options.keyUp.isDown();
		boolean a = MC.options.keyLeft.isDown();
		boolean s = MC.options.keyDown.isDown();
		boolean d = MC.options.keyRight.isDown();
		boolean lmb = MC.options.keyAttack.isDown();
		boolean rmb = MC.options.keyUse.isDown();
		boolean spc = MC.options.keyJump.isDown();

		drawKeyTile(g, x + k + gap, y, k, 18, "W", null, w, bgAlpha, textAlpha,
			accentRgb);
		drawKeyTile(g, x, y + 21, k, 18, "A", null, a, bgAlpha, textAlpha,
			accentRgb);
		drawKeyTile(g, x + k + gap, y + 21, k, 18, "S", null, s, bgAlpha,
			textAlpha, accentRgb);
		drawKeyTile(g, x + (k + gap) * 2, y + 21, k, 18, "D", null, d, bgAlpha,
			textAlpha, accentRgb);

		int mbW = (k * 3 + gap * 2 - gap) / 2;
		drawKeyTile(g, x, y + 42, mbW, 18, "L",
			Integer.toString(leftClicks.size()), lmb, bgAlpha, textAlpha,
			accentRgb);
		drawKeyTile(g, x + mbW + gap, y + 42, mbW, 18, "R",
			Integer.toString(rightClicks.size()), rmb, bgAlpha, textAlpha,
			accentRgb);

		drawKeyTile(g, x, y + 62, k * 3 + gap * 2, 10, "---", null, spc,
			bgAlpha, textAlpha, accentRgb);
	}

	private void drawKeyTile(GuiGraphicsExtractor g, int x, int y, int w,
		int h, String main, String sub, boolean down, int bgAlpha,
		int textAlpha, int accentRgb)
	{
		int bg = down ? ((Math.min(255, bgAlpha + 40) << 24) | accentRgb)
			: ((bgAlpha << 24) | 0x0B0C10);
		int border = ((Math.max(30, bgAlpha / 3) << 24) | 0xFFFFFF);
		g.fill(x - 1, y - 1, x + w + 1, y + h + 1, border);
		g.fill(x, y, x + w, y + h, bg);

		int txtCol = down ? ((textAlpha << 24) | 0x0B0C10)
			: ((textAlpha << 24) | 0xF0F2F7);
		String label = sub != null ? main + " " + sub : main;
		int tw = MC.font.width(label);
		g.text(MC.font, label, x + (w - tw) / 2, y + Math.max(1, (h - 8) / 2),
			txtCol);
	}

	private void drawStatsPill(GuiGraphicsExtractor g, int x, int y, int w,
		int h, int bgAlpha, int textAlpha, int accentRgb)
	{
		drawCard(g, x, y, w, h, bgAlpha, accentRgb);
		int fps = MC.getFps();
		int ping = 0;
		if(MC.player != null && MC.getConnection() != null)
		{
			PlayerInfo info =
				MC.getConnection().getPlayerInfo(MC.player.getUUID());
			if(info != null)
				ping = info.getLatency();
		}
		String s = fps + " FPS  |  " + ping + "ms";
		g.text(MC.font, s, x + 6, y + 5, (textAlpha << 24) | 0xEBEEF5);
	}

	private void drawCombatPill(GuiGraphicsExtractor g, int x, int y, int w,
		int h, int bgAlpha, int textAlpha, int accentRgb)
	{
		drawCard(g, x, y, w, h, bgAlpha, accentRgb);
		long now = System.currentTimeMillis();
		String reachStr = now <= reachUntilMs
			? String.format(Locale.US, "%.2fm", lastReach) : "0.00m";
		String s = "C:" + comboCount + "  |  " + reachStr;
		g.text(MC.font, s, x + 6, y + 5, (textAlpha << 24) | 0xEBEEF5);
	}

	private void drawSprintPill(GuiGraphicsExtractor g, int x, int y, int w,
		int h, int bgAlpha, int textAlpha, int accentRgb)
	{
		drawCard(g, x, y, w, h, bgAlpha, accentRgb);
		boolean sprinting = MC.player != null && MC.player.isSprinting();
		String s = sprinting ? "SPRINTING" : "WALK";
		int col = sprinting ? ((textAlpha << 24) | accentRgb)
			: ((textAlpha << 24) | 0x9EA4B0);
		g.text(MC.font, s, x + 6, y + 4, col);
	}

	private void drawTargetHud(GuiGraphicsExtractor g, int x, int y, int w,
		int h, int bgAlpha, int textAlpha, int accentRgb, boolean preview)
	{
		drawCard(g, x, y, w, h, bgAlpha, accentRgb);

		LivingEntity t = activeTarget;
		String name = preview && t == null ? "TargetPlayer"
			: t.getName().getString();
		float hp = preview && t == null ? 14.5F : t.getHealth();
		float maxHp = preview && t == null ? 20.0F
			: Math.max(1.0F, t.getMaxHealth());
		float abs = preview && t == null ? 2.0F : t.getAbsorptionAmount();
		int armor = preview && t == null ? 18 : t.getArmorValue();

		// Avatar box
		int ax = x + 6;
		int ay = y + 6;
		boolean drewHead = false;
		if(t instanceof Player p && MC.getConnection() != null)
		{
			PlayerInfo info = MC.getConnection().getPlayerInfo(p.getUUID());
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
			g.fill(ax, ay, ax + 24, ay + 24, (bgAlpha << 24) | 0x222530);
			g.text(MC.font, name.isEmpty() ? "?" : name.substring(0, 1),
				ax + 9, ay + 8, (textAlpha << 24) | 0xFFFFFF);
		}

		int tx = x + 36;
		String shortName = name.length() > 14 ? name.substring(0, 14) : name;
		g.text(MC.font, shortName, tx, y + 6, (textAlpha << 24) | 0xFFFFFF);

		// HP & Armor text
		String hpTxt = String.format(Locale.US, "%.1f HP  A:%d", hp + abs,
			armor);
		g.text(MC.font, hpTxt, tx, y + 17, (textAlpha << 24) | 0xC4C9D4);

		// Health bar
		int barW = w - 42;
		int barY = y + 28;
		g.fill(tx, barY, tx + barW, barY + 5, (bgAlpha << 24) | 0x1A1C24);
		float ratio = Math.max(0.0F, Math.min(1.0F, hp / maxHp));
		int hpColor = ratio > 0.5F ? accentRgb
			: (ratio > 0.25F ? 0xF0B442 : 0xE63946);
		g.fill(tx, barY, tx + Math.round(barW * ratio), barY + 5,
			(textAlpha << 24) | hpColor);
		if(abs > 0.0F)
		{
			int absW = Math.min(barW,
				Math.round(barW * Math.min(1.0F, abs / maxHp)));
			g.fill(tx, barY, tx + absW, barY + 2, (textAlpha << 24) | 0xF5C842);
		}

		// Status badges: Shield Stun timer + Mace Lethal Fall indicator
		long now = System.currentTimeMillis();
		int badgeX = tx;
		int badgeY = y + 36;

		boolean stunned = preview || now < shieldStunUntilMs;
		if(stunned)
		{
			float rem = preview ? 3.8F
				: Math.max(0.0F, (shieldStunUntilMs - now) / 1000.0F);
			String st = String.format(Locale.US, "STUN %.1fs", rem);
			g.text(MC.font, st, badgeX, badgeY, (textAlpha << 24) | 0xFF6B6B);
			badgeX += MC.font.width(st) + 6;
		}

		boolean lethal = preview || isMaceLethal(t);
		if(lethal)
		{
			g.text(MC.font, "MACE LETHAL", badgeX, badgeY,
				(textAlpha << 24) | 0x62F5A8);
		}
	}

	private boolean isMaceLethal(LivingEntity target)
	{
		if(target == null || MC.player == null)
			return false;
		float fall = (float)MC.player.fallDistance;
		if(fall < 2.5F)
			return false;

		Inventory inv = MC.player.getInventory();
		boolean hasMace = false;
		for(int i = 0; i <= 8; i++)
		{
			if(inv.getItem(i).is(Items.MACE))
			{
				hasMace = true;
				break;
			}
		}
		if(!hasMace)
			return false;

		// Estimate vanilla Mace smash damage + armor reduction
		double rawDmg = 6.0;
		if(fall <= 3.0F)
			rawDmg += fall * 4.0;
		else if(fall <= 8.0F)
			rawDmg += 12.0 + (fall - 3.0) * 2.0;
		else
			rawDmg += 22.0 + (fall - 8.0);

		double armorFactor = Math.max(0.25, 1.0 - target.getArmorValue() * 0.03);
		double estDmg = rawDmg * armorFactor;
		return estDmg >= (target.getHealth() + target.getAbsorptionAmount());
	}

	private void drawArmorHud(GuiGraphicsExtractor g, int x, int y, int w,
		int h, int bgAlpha, int textAlpha, int accentRgb)
	{
		drawCard(g, x, y, w, h, bgAlpha, accentRgb);
		if(MC.player == null)
			return;

		EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST,
			EquipmentSlot.LEGS, EquipmentSlot.FEET};
		String[] tags = {"H", "C", "L", "B"};

		int ry = y + 5;
		for(int i = 0; i < slots.length; i++)
		{
			ItemStack st = MC.player.getItemBySlot(slots[i]);
			String tag = (slots[i] == EquipmentSlot.CHEST
				&& st.is(Items.ELYTRA)) ? "ELY" : tags[i];
			String val;
			int col = 0xD8DCE6;
			if(st.isEmpty())
			{
				val = "--";
				col = 0x6A707E;
			}else if(st.isDamageableItem() && st.getMaxDamage() > 0)
			{
				int pct = Math.max(0, Math.round(
					100.0F * (st.getMaxDamage() - st.getDamageValue())
						/ (float)st.getMaxDamage()));
				val = pct + "%";
				col = pct <= 15 ? 0xFF5C66
					: (pct <= 35 ? 0xF5C242 : 0xE6E9F0);
			}else
			{
				val = "OK";
			}

			int colX = x + (i % 2 == 0 ? 6 : 60);
			int rowY = ry + (i / 2) * 14;
			g.text(MC.font, tag + ":" + val, colX, rowY,
				(textAlpha << 24) | col);
		}

		// Totem count bar
		int totems = countTotems();
		g.fill(x + 6, y + 36, x + w - 6, y + 37, (bgAlpha << 24) | 0x2A2D38);
		int tCol = totems == 0 ? 0xFF5C66
			: (totems <= 2 ? 0xF5C242 : accentRgb);
		g.text(MC.font, "TOTEMS: " + totems, x + 6, y + 43,
			(textAlpha << 24) | tCol);
	}

	private int countTotems()
	{
		if(MC.player == null)
			return 0;
		int count = 0;
		Inventory inv = MC.player.getInventory();
		for(int i = 0; i < 36; i++)
		{
			ItemStack st = inv.getItem(i);
			if(st.is(Items.TOTEM_OF_UNDYING))
				count += st.getCount();
		}
		if(MC.player.getOffhandItem().is(Items.TOTEM_OF_UNDYING))
			count += MC.player.getOffhandItem().getCount();
		return count;
	}

	private void drawPotionsHud(GuiGraphicsExtractor g, int x, int y, int w,
		int bgAlpha, int textAlpha, int accentRgb, boolean preview)
	{
		if(MC.player == null)
			return;
		Collection<MobEffectInstance> effects = MC.player.getActiveEffects();
		if(effects.isEmpty() && !preview)
			return;

		int rows = effects.isEmpty() ? 2 : Math.min(5, effects.size());
		int h = 10 + rows * 12;
		drawCard(g, x, y, w, h, bgAlpha, accentRgb);

		if(effects.isEmpty())
		{
			g.text(MC.font, "Strength II  1:20", x + 6, y + 6,
				(textAlpha << 24) | 0xE6E9F0);
			g.text(MC.font, "Speed II     0:18", x + 6, y + 18,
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
			int amp = inst.getAmplifier() + 1;
			int durTicks = inst.getDuration();
			int secs = durTicks < 0 ? 999 : durTicks / 20;
			String timeStr = durTicks < 0 ? "INF"
				: String.format(Locale.US, "%d:%02d", secs / 60, secs % 60);
			boolean prepotWarn = durTicks >= 0 && secs <= 20;
			int col = prepotWarn ? 0xF5C242 : 0xE4E8F0;
			String line = name + " " + amp + "  " + timeStr;
			g.text(MC.font, line, x + 6, y + 6 + idx * 12,
				(textAlpha << 24) | col);
			idx++;
		}
	}

	private void drawCard(GuiGraphicsExtractor g, int x, int y, int w, int h,
		int bgAlpha, int accentRgb)
	{
		int borderAlpha = Math.max(24, bgAlpha / 3);
		g.fill(x - 1, y - 1, x + w + 1, y + h + 1,
			(borderAlpha << 24) | 0xFFFFFF);
		g.fill(x, y, x + w, y + h, (bgAlpha << 24) | 0x0B0C10);
		g.fill(x, y, x + 2, y + h, (Math.min(255, bgAlpha + 40) << 24)
			| accentRgb);
	}

	private void renderToast(GuiGraphicsExtractor g)
	{
		long now = System.currentTimeMillis();
		if(now > toastUntilMs || toastText.isEmpty())
			return;
		int tw = MC.font.width(toastText) + 18;
		int tx = (g.guiWidth() - tw) / 2;
		int ty = 12;
		g.fill(tx - 1, ty - 1, tx + tw + 1, ty + 19, 0x55FFFFFF);
		g.fill(tx, ty, tx + tw, ty + 18, 0xE60B0C10);
		g.text(MC.font, toastText, tx + 9, ty + 5, 0xFFFFFFFF);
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
