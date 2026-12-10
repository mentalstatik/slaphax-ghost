package slaphax.command.impl;

import java.util.List;
import java.util.stream.Collectors;

import slaphax.command.Command;
import slaphax.command.CommandInfo;
import slaphax.main.Slaphax;
import slaphax.module.Module;
import slaphax.utils.minecraft.PlayerUtils;

import static slaphax.utils.java.JavaUtils.autoCompleteHelper;

@CommandInfo(name = "hide", args = { "module" }, aliases = { "unhide" }, help = "hides or unhides a module from the arraylist", minArgs = 1)
public class HideCommand extends Command {

    @Override
    public void execute(String[] args) {
        Module module = Slaphax.getSlaphax().getModuleManager().getModuleByName(args[0]);
        if (module == null) {
            PlayerUtils.addWaterMarkedMessageToChat(args[0] + " is not a valid module");
            return;
        }
        module.setHidden(!module.isHidden());
        PlayerUtils.addWaterMarkedMessageToChat(module.getName() + " is now " + (module.isHidden() ? "§chidden" : "§avisible"));
        Slaphax.getSlaphax().getConfigManager().saveConfig();
    }

    @Override
    protected List<String> getAutoComplete(String str, int arg, List<String> list) {
        return arg == 0 ? autoCompleteHelper(Slaphax.getSlaphax().getModuleManager().getModules().stream()
                .map(Module::getName).collect(Collectors.toList()), str) : list;
    }
}
