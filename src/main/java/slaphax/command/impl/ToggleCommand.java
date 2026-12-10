package slaphax.command.impl;

import java.util.List;
import java.util.stream.Collectors;

import slaphax.command.Command;
import slaphax.command.CommandInfo;
import slaphax.command.CommandUtils;
import slaphax.main.Slaphax;
import slaphax.module.Module;
import slaphax.utils.minecraft.PlayerUtils;

import static slaphax.utils.java.JavaUtils.autoCompleteHelper;

@CommandInfo(name = "toggle", args = { "module" }, aliases = { "tog" }, help = "toggles a module on or off", minArgs = 1)
public class ToggleCommand extends Command {

    @Override
    public void execute(String[] args) {
        Module module = CommandUtils.findModule(args[0]);
        if (module == null) {
            PlayerUtils.addWaterMarkedMessageToChat(CommandUtils.missingModule(args[0]));
            return;
        }
        module.toggle();
        PlayerUtils.addWaterMarkedMessageToChat(module.getName() + " is now " + (module.isEnabled() ? "§aenabled" : "§cdisabled"));
        Slaphax.getSlaphax().getConfigManager().saveConfig();
    }

    @Override
    protected List<String> getAutoComplete(String str, int arg, List<String> list) {
        return arg == 0 ? autoCompleteHelper(Slaphax.getSlaphax().getModuleManager().getModules().stream()
                .map(Module::getName).collect(Collectors.toList()), str) : list;
    }
}
