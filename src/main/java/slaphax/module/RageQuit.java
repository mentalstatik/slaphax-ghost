package slaphax.module;

import slaphax.asm.RequiresPlayer;
import slaphax.event.bus.Listener;
import slaphax.event.bus.annotations.EventLink;
import slaphax.event.impl.EventUpdate;
import slaphax.module.property.impl.doubleproperty.DoubleProperty;
import slaphax.module.property.impl.doubleproperty.DoubleValue;
import net.minecraft.util.ChatComponentText;

@ModuleInfo(name = "RageQuit", category = ModuleCategory.PLAYER, tier = ModuleTier.LEGIT)
public class RageQuit extends Module {

    public final DoubleProperty health = new DoubleProperty("Health", new DoubleValue(1, 20, 6, 1));

    @RequiresPlayer
    @EventLink
    public final Listener<EventUpdate.Pre> onUpdate = event -> {
        if (mc.thePlayer.getHealth() <= health.getValue().getInput()) {
            onDisable();
            mc.getNetHandler().getNetworkManager().closeChannel(new ChatComponentText(""));
        }
    };
}
