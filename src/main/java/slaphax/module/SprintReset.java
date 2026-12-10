package slaphax.module;

import slaphax.utils.keystrokes.SyntheticKeys;
import slaphax.asm.RequiresPlayer;
import slaphax.event.bus.Listener;
import slaphax.event.bus.annotations.EventLink;
import slaphax.event.impl.EventAttack;
import slaphax.event.impl.EventMovementInput;
import slaphax.module.property.impl.EnumProperty;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.player.EntityPlayer;

import static slaphax.utils.lag.LagManager.getPing;

@ModuleInfo(name = "SprintReset",category = ModuleCategory.COMBAT, hidden = true, tier = ModuleTier.LEGIT)
public class SprintReset extends Module {
    public int hurtTime = 1;
    public EntityPlayer target;
    public final EnumProperty<wMode> mode = new EnumProperty<>("Mode", wMode.NORMAL);

    @Override
    public String getHudInfo() {
        return mode.getValue().name().toLowerCase();
    }

    @EventLink
    public final Listener<EventAttack> eventAttackListener = event -> {
        if (event.getTarget() != null && event.getTarget() instanceof EntityPlayer) {
            target = (EntityPlayer) event.getTarget();
            hurtTime = Math.max(1, getPing()/20) + 1;
        }
    };

    @RequiresPlayer
    @EventLink
    public final Listener<EventMovementInput> movementInputListener = event -> {
        if(target == null || target.isDead || target.getHealth() <= 0)
            return;

        switch (mode.getValue()) {
            case NORMAL:
                if (mc.thePlayer.isSprinting() && target.hurtTime == hurtTime) {
                    event.setSpeed(0);
                    resetSprint();
                    target = null;
                }
                break;
            case UNSPRINT:
                if (mc.thePlayer.isSprinting() && target.hurtTime == hurtTime) {
                    KeyBinding.setKeyBindState(mc.gameSettings.keyBindSprint.getKeyCode(), false);
                    resetSprint();
                    target = null;
                }
                break;
        }
    };

    public enum wMode {
        NORMAL,
        UNSPRINT
    }

    private void resetSprint() {
        mc.thePlayer.setSprinting(false);
        SyntheticKeys.press(SyntheticKeys.Key.SPRINT);
    }
}
