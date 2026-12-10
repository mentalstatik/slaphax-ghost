package slaphax.module;

import slaphax.asm.RequiresPlayer;
import slaphax.event.bus.Listener;
import slaphax.event.bus.annotations.EventLink;
import slaphax.event.impl.EventTick;
import net.minecraft.client.settings.KeyBinding;

@ModuleInfo(name = "Sprint", category = ModuleCategory.MOVEMENT, hidden = true, tier = ModuleTier.QOL)
public class Sprint extends Module {

    @RequiresPlayer
    @EventLink
    public final Listener<EventTick> onTick = event ->
            KeyBinding.setKeyBindState(mc.gameSettings.keyBindSprint.getKeyCode(), true);

    @Override
    protected void onDisable() {
        KeyBinding.setKeyBindState(mc.gameSettings.keyBindSprint.getKeyCode(), false);
        mc.thePlayer.setSprinting(false);
    }
}
