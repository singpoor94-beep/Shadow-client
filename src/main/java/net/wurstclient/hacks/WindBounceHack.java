package net.wurstclient.hacks;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Items;
import net.wurstclient.Category;
import net.wurstclient.SearchTags;
import net.wurstclient.events.UpdateListener;
import net.wurstclient.hack.Hack;
import net.wurstclient.settings.CheckboxSetting;
import net.wurstclient.settings.EnumSetting;
import net.wurstclient.settings.SliderSetting;
import net.wurstclient.settings.SliderSetting.ValueDisplay;

@SearchTags({"wind bounce", "wind charge", "mace bounce", "bounce helper"})
public final class WindBounceHack extends Hack implements UpdateListener
{
	public enum Mode
	{
		ONE_CLICK("One-Click Bounce"),
		AUTO_CHAIN("Auto Chain After Fall");

		private final String label;

		Mode(String label)
		{
			this.label = label;
		}

		@Override
		public String toString()
		{
			return label;
		}
	}

	private final EnumSetting<Mode> mode = new EnumSetting<>("Mode",
		"One-Click fires a clean downward Wind Charge jump-bounce. Auto Chain triggers automatically on landing after high falls.",
		Mode.values(), Mode.ONE_CLICK);

	private final SliderSetting downPitch = new SliderSetting("Throw Pitch",
		"Downward pitch angle used when throwing the Wind Charge at your feet.",
		88.5, 78.0, 90.0, 0.5, ValueDisplay.DEGREES);

	private final CheckboxSetting autoJump = new CheckboxSetting(
		"Jump on Throw",
		"Automatically jumps right as the Wind Charge launches for maximum vertical boost.",
		true);

	private final CheckboxSetting restorePitch = new CheckboxSetting(
		"Restore Pitch", "Returns your camera pitch cleanly after throwing.",
		true);

	private final CheckboxSetting swapBack = new CheckboxSetting("Swap Back",
		"Restores your previous hotbar slot after throwing the Wind Charge.",
		true);

	private final SliderSetting chainMinFall = new SliderSetting(
		"Chain Min Fall",
		"Minimum fall height required before Auto Chain fires a Wind Charge on landing.",
		4.0, 2.0, 12.0, 0.5, ValueDisplay.DECIMAL.withSuffix("m"));

	private final SliderSetting cooldownMs = new SliderSetting("Cooldown",
		"Minimum delay between Wind Charge bounces.", 600, 250, 2000, 50,
		ValueDisplay.INTEGER.withSuffix("ms"));

	private int stage; // 0 = idle, 1 = throw, 2 = restore
	private int prevSlot = -1;
	private float prevPitch;
	private boolean savedPitch;
	private float peakFall;
	private long lastBounceMs;

	public WindBounceHack()
	{
		super("WindBounce");
		setCategory(Category.COMBAT);

		addSetting(mode);
		addSetting(downPitch);
		addSetting(autoJump);
		addSetting(restorePitch);
		addSetting(swapBack);
		addSetting(chainMinFall);
		addSetting(cooldownMs);
	}

	@Override
	protected void onEnable()
	{
		resetState();
		if(MC.player == null || MC.gameMode == null)
		{
			setEnabled(false);
			return;
		}
		EVENTS.add(UpdateListener.class, this);
		if(mode.getSelected() == Mode.ONE_CLICK)
			beginBounce();
	}

	@Override
	protected void onDisable()
	{
		EVENTS.remove(UpdateListener.class, this);
		restoreNow();
		resetState();
	}

	private void resetState()
	{
		stage = 0;
		prevSlot = -1;
		savedPitch = false;
		peakFall = 0.0F;
	}

	@Override
	public void onUpdate()
	{
		if(MC.player == null || MC.gameMode == null)
		{
			setEnabled(false);
			return;
		}

		if(MC.gui.screen() instanceof AbstractContainerScreen)
			return;

		if(stage == 1)
		{
			Inventory inv = MC.player.getInventory();
			int wcSlot = findWindCharge(inv);
			if(wcSlot == -1)
			{
				restoreNow();
				if(mode.getSelected() == Mode.ONE_CLICK)
					setEnabled(false);
				else
					stage = 0;
				return;
			}

			if(inv.getSelectedSlot() != wcSlot)
				inv.setSelectedSlot(wcSlot);

			MC.player.setXRot(downPitch.getValueF());
			if(autoJump.isChecked() && MC.player.onGround())
				MC.player.jumpFromGround();

			MC.gameMode.useItem(MC.player, InteractionHand.MAIN_HAND);
			MC.player.swing(InteractionHand.MAIN_HAND);
			lastBounceMs = System.currentTimeMillis();
			stage = 2;
			return;
		}

		if(stage == 2)
		{
			restoreNow();
			stage = 0;
			if(mode.getSelected() == Mode.ONE_CLICK)
				setEnabled(false);
			return;
		}

		if(mode.getSelected() == Mode.AUTO_CHAIN)
		{
			if(!MC.player.onGround() && !MC.player.isFallFlying()
				&& !MC.player.isInWater())
			{
				peakFall = Math.max(peakFall, (float)MC.player.fallDistance);
			}else if(MC.player.onGround())
			{
				long now = System.currentTimeMillis();
				if(peakFall >= chainMinFall.getValueF()
					&& now - lastBounceMs >= cooldownMs.getValueI())
				{
					peakFall = 0.0F;
					beginBounce();
				}else
				{
					peakFall = 0.0F;
				}
			}
		}
	}

	private void beginBounce()
	{
		Inventory inv = MC.player.getInventory();
		int wcSlot = findWindCharge(inv);
		if(wcSlot == -1)
		{
			if(mode.getSelected() == Mode.ONE_CLICK)
				setEnabled(false);
			return;
		}

		prevSlot = inv.getSelectedSlot();
		prevPitch = MC.player.getXRot();
		savedPitch = true;

		if(inv.getSelectedSlot() != wcSlot)
			inv.setSelectedSlot(wcSlot);
		MC.player.setXRot(downPitch.getValueF());
		stage = 1;
	}

	private void restoreNow()
	{
		if(MC.player == null)
			return;
		if(restorePitch.isChecked() && savedPitch)
			MC.player.setXRot(prevPitch);
		if(swapBack.isChecked() && prevSlot >= 0 && prevSlot <= 8)
			MC.player.getInventory().setSelectedSlot(prevSlot);
		savedPitch = false;
		prevSlot = -1;
	}

	private int findWindCharge(Inventory inv)
	{
		for(int i = 0; i <= 8; i++)
			if(inv.getItem(i).is(Items.WIND_CHARGE))
				return i;
		return -1;
	}
}
