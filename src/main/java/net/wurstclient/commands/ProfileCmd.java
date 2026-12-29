/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.commands;

import java.util.List;

import net.wurstclient.command.CmdError;
import net.wurstclient.command.CmdException;
import net.wurstclient.command.CmdSyntaxError;
import net.wurstclient.command.Command;
import net.wurstclient.util.ChatUtils;
import net.wurstclient.util.ShadowProfileManager;
import net.wurstclient.util.ShadowProfileManager.Preset;

public final class ProfileCmd extends Command
{
	public ProfileCmd()
	{
		super("profile",
			"Saves, loads, lists, or applies Shadow Client full config profiles.",
			".profile save <name>", ".profile load <name>",
			".profile delete <name>", ".profile list",
			".profile preset <strict|mace|elytra|legit>");
	}

	@Override
	public void call(String[] args) throws CmdException
	{
		if(args.length < 1)
			throw new CmdSyntaxError();

		String sub = args[0].toLowerCase();
		try
		{
			switch(sub)
			{
				case "save" -> {
					if(args.length != 2)
						throw new CmdSyntaxError();
					ShadowProfileManager.saveProfile(args[1]);
					ChatUtils.message("[Shadow] Saved profile: " + args[1]);
				}
				case "load" -> {
					if(args.length != 2)
						throw new CmdSyntaxError();
					ShadowProfileManager.loadProfile(args[1]);
					ChatUtils.message("[Shadow] Loaded profile: " + args[1]);
				}
				case "delete" -> {
					if(args.length != 2)
						throw new CmdSyntaxError();
					if(ShadowProfileManager.deleteProfile(args[1]))
						ChatUtils
							.message("[Shadow] Deleted profile: " + args[1]);
					else
						throw new CmdError("Profile not found: " + args[1]);
				}
				case "list" -> {
					List<String> list = ShadowProfileManager.listProfiles();
					if(list.isEmpty())
						ChatUtils.message(
							"[Shadow] No saved profiles yet. Use .profile save <name>");
					else
						ChatUtils.message("[Shadow] Profiles: "
							+ String.join(", ", list));
				}
				case "preset" -> {
					if(args.length != 2)
						throw new CmdSyntaxError();
					Preset p = switch(args[1].toLowerCase())
					{
						case "strict", "pvp" -> Preset.STRICT_PVP;
						case "mace", "duels" -> Preset.MACE_DUELS;
						case "elytra", "smp" -> Preset.ELYTRA_SMP;
						case "legit", "hitbox" -> Preset.LEGIT_HITBOX;
						default -> throw new CmdSyntaxError(
							"Unknown preset. Use: strict, mace, elytra, or legit.");
					};
					ShadowProfileManager.applyPreset(p);
					ChatUtils.message("[Shadow] Applied preset: " + p);
				}
				default -> throw new CmdSyntaxError();
			}
		}catch(CmdException e)
		{
			throw e;
		}catch(Exception e)
		{
			throw new CmdError(e.getMessage());
		}
	}
}
