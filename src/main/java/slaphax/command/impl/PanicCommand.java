package slaphax.command.impl;

import java.util.Collection;

import slaphax.command.Command;
import slaphax.command.CommandInfo;
import slaphax.main.Slaphax;
import slaphax.module.Module;
import slaphax.utils.minecraft.PlayerUtils;

@CommandInfo(name = "panic", aliases = { "off" }, help = "disables every enabled module")
public class PanicCommand extends Command {

    @Override
    public void execute(String[] args) {
        Collection<Module> enabled = Slaphax.getSlaphax().getModuleManager().getEnabledModules();
        int count = enabled.size();
        enabled.forEach(module -> module.setEnabled(false));
        PlayerUtils.addWaterMarkedMessageToChat("Panic! Disabled " + count + " module" + (count == 1 ? "" : "s"));
        Slaphax.getSlaphax().getConfigManager().saveConfig();
    }
}
