package slaphax.module;

import slaphax.asm.RequiresPlayer;
import slaphax.event.bus.Listener;
import slaphax.event.bus.annotations.EventLink;
import slaphax.event.impl.EventTick;
import slaphax.injection.accessor.IMixinPlayerControllerMp;
import slaphax.module.property.impl.doubleproperty.DoubleProperty;
import slaphax.module.property.impl.doubleproperty.DoubleValue;
import net.minecraft.util.MovingObjectPosition;

/** Gives block breaking a head start: skips most of the hit delay and tops up the mining progress. */
@ModuleInfo(name = "FastBreak", category = ModuleCategory.PLAYER, tier = ModuleTier.BLATANT)
public class FastBreak extends Module {

    /** Share of a block that counts as already mined once breaking has begun. */
    public final DoubleProperty speed = new DoubleProperty("Speed (%)", new DoubleValue(1, 100, 15, 1));
    /** Ticks between finishing one block and starting the next (vanilla is 5). */
    public final DoubleProperty delay = new DoubleProperty("Delay (ticks)", new DoubleValue(0, 4, 0, 1));

    @Override
    public String getHudInfo() {
        return (int) speed.getValue().getInput() + "%";
    }

    @RequiresPlayer
    @EventLink
    public final Listener<EventTick> onTick = event -> {
        if (mc.playerController == null || mc.playerController.isInCreativeMode())
            return;
        MovingObjectPosition over = mc.objectMouseOver;
        if (over == null || over.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK)
            return;

        IMixinPlayerControllerMp controller = (IMixinPlayerControllerMp) mc.playerController;
        controller.setBlockHitDelay(Math.min(controller.getBlockHitDelay(), (int) delay.getValue().getInput() + 1));
        if (controller.isHittingBlock()) {
            float head = 0.3f * (float) (speed.getValue().getInput() / 100.0);
            if (controller.getCurBlockDamageMP() < head)
                controller.setCurBlockDamageMP(head);
        }
    };
}
