package slaphax.module;

import slaphax.utils.minecraft.PlayerUtils;
import slaphax.module.property.impl.doubleproperty.DoubleValue;
import slaphax.module.property.impl.doubleproperty.DoubleProperty;
import slaphax.asm.RequiresPlayer;
import slaphax.event.bus.Listener;
import slaphax.event.bus.annotations.EventLink;
import slaphax.event.impl.EventAttack;
import slaphax.event.impl.EventRunTick;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.EntityLivingBase;



@ModuleInfo(name = "BlockHit", category = ModuleCategory.COMBAT, tier = ModuleTier.LEGIT)
public class BlockHit extends Module {
    public final DoubleProperty hurtime = new DoubleProperty("Hurtime", new DoubleValue(0.0, 10.0, 2.0, 1.0));

    public EntityLivingBase target;
    public boolean down;

    @EventLink
    public final Listener<EventAttack> eventAttackListener = event -> {
        if (event.getTarget() != null && event.getTarget() instanceof EntityLivingBase) {
            target = (EntityLivingBase) event.getTarget();
        }
    };


    @RequiresPlayer
    @EventLink
    public final Listener<EventRunTick> eventTickListener = event -> {
        // a stale target (killed, left the world, or ran away) must not keep blocking on every
        // fall/mob hit far away from any fight
        if (target != null && (target.isDead || target.worldObj != mc.theWorld
                || target.getDistanceToEntity(mc.thePlayer) > 8f)) {
            target = null;
            if (down)
                release();
        }
        if (!isPlayerHoldingSword()) {
            // the key stays down otherwise: un-equipping the sword would leave the block stuck
            if (down)
                release();
            return;
        }
        if (target == null) {
            if (down)
                release();
            return;
        }
        if(!down && target.hurtTime > hurtime.getValue().getInput()) {
            press();
            return;
        }
        if(down && target.hurtTime <= hurtime.getValue().getInput()) {
            release();
        }
    };

    @Override
    protected void onDisable() {
        if (down) release();
        super.onDisable();
    }

    public boolean isPlayerHoldingSword() {
        return PlayerUtils.isPlayerHoldingSword();
    }

    private void release() {
        int key = mc.gameSettings.keyBindUseItem.getKeyCode();
        KeyBinding.setKeyBindState(key, false);
        down = false;
        target = null;
    }

    private void press() {
        down = true;
        int key = mc.gameSettings.keyBindUseItem.getKeyCode();
        KeyBinding.setKeyBindState(key, true);
    }
}
