package net.wurstclient.hacks;

import net.wurstclient.Category;
import net.wurstclient.SearchTags;
import net.wurstclient.hack.Hack;
import net.wurstclient.shadow.ShadowHudEditorScreen;

@SearchTags({"hud editor", "edit hud", "feather editor", "move hud", "layout"})
public final class HudEditorHack extends Hack
{
	public HudEditorHack()
	{
		super("HudEditor");
		setCategory(Category.RENDER);
	}

	@Override
	protected void onEnable()
	{
		if(MC.player != null)
		{
			if(!WURST.getHax().pvpHudHack.isEnabled())
				WURST.getHax().pvpHudHack.setEnabled(true);
			MC.gui.setScreen(new ShadowHudEditorScreen(null));
		}
		setEnabled(false);
	}
}
