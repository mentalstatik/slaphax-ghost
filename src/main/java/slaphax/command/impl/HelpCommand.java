package slaphax.command.impl;

import java.util.Arrays;
import java.util.List;

import slaphax.command.Command;
import slaphax.command.CommandInfo;
import slaphax.main.Slaphax;
import slaphax.utils.minecraft.PlayerUtils;

@CommandInfo(name = "help", args = { "command" }, help = "shows help for commands", minArgs = 0)
public class HelpCommand extends Command {

    @Override
    public void execute(String[] args) {
        if (args.length == 0) {
            PlayerUtils.addMessageToChat("---------------");
            PlayerUtils.addWaterMarkedMessageToChat("Commands:");
            for (String commandName : Slaphax.getSlaphax().getCommandManager().getCommands()) {
                Command cmd = Slaphax.getSlaphax().getCommandManager().getCommandByName(commandName);
                PlayerUtils.addWaterMarkedMessageToChat(cmd.getName() + " - " + cmd.getHelp());
            }
            PlayerUtils.addMessageToChat("---------------");
            return;
        }

        Command command = Slaphax.getSlaphax().getCommandManager().getCommandByName(args[0]);
        if (command != null) {
            PlayerUtils.addMessageToChat("---------------");
            PlayerUtils.addWaterMarkedMessageToChat(command.getName() + "'s info:");
            PlayerUtils.addWaterMarkedMessageToChat("Description: " + command.getHelp());
            PlayerUtils.addWaterMarkedMessageToChat("Aliases: " + Arrays.toString(command.getAliases()));
            PlayerUtils.addWaterMarkedMessageToChat("Usage: " + command.getUsage());
            PlayerUtils.addMessageToChat("---------------");
        }
    }

    @Override
    protected List<String> getAutoComplete(String str, int arg, List<String> list) {
        return arg == 0 ? Slaphax.getSlaphax().getCommandManager().getClosestCommandName(str) : list;
    }
}
