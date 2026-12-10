package slaphax.command.impl;

import slaphax.command.Command;
import slaphax.command.CommandInfo;
import slaphax.main.Slaphax;
import slaphax.utils.java.BindUtils;
import slaphax.utils.minecraft.PlayerUtils;

@CommandInfo(name = "binds", help = "shows all modules bound to a key")
public class BindsCommand extends Command {

    @Override
    public void execute(String[] args) {
        Slaphax.getSlaphax().getModuleManager().getModules().forEach(module -> {
            if (module.getKeybind() != 0) {
                PlayerUtils.addWaterMarkedMessageToChat(
                        module.getName() + " is bound to " + BindUtils.getKeyName(module.getKeybind()));
            }
        });
    }

}
