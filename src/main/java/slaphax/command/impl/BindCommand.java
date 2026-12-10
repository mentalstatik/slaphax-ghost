package slaphax.command.impl;

import java.util.List;
import java.util.stream.Collectors;

import slaphax.command.Command;
import slaphax.command.CommandInfo;
import slaphax.main.Slaphax;
import slaphax.module.Module;
import slaphax.utils.java.BindUtils;
import slaphax.utils.minecraft.PlayerUtils;

import static slaphax.utils.java.JavaUtils.autoCompleteHelper;

@CommandInfo(name = "bind", args = { "name", "key" }, aliases = { "b" }, help = "binds a module to a key or a mouse button (mouse3, mouse4...)", minArgs = 2)
public class BindCommand extends Command {

    @Override
    public void execute(String[] args) {
        Module module = Slaphax.getSlaphax().getModuleManager().getModuleByName(args[0]);
        if (module == null) {
            PlayerUtils.addWaterMarkedMessageToChat(args[0] + " is not a valid module");
            return;
        }
        int bind = BindUtils.parse(args[1]);
        if (bind == 0 && !args[1].equalsIgnoreCase("none")) {
            PlayerUtils.addWaterMarkedMessageToChat(args[1] + " is not a key or a bindable mouse button (mouse3 and up)");
            return;
        }
        PlayerUtils.addWaterMarkedMessageToChat("Bound " + module.getName() + " to " + BindUtils.getKeyName(bind));
        module.setKeybind(bind);

        Slaphax.getSlaphax().getConfigManager().saveConfig();
    }

    @Override
    public List<String> getAutoComplete(String str, int arg, List<String> list) {
        if (arg == 0)
            return autoCompleteHelper(Slaphax.getSlaphax().getModuleManager().getModules().stream().map(Module::getName).collect(Collectors.toList()), str);
        if (arg == 1)
            return autoCompleteHelper(BindUtils.allNames(), str);
        return list;
    }
}
