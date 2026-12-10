package slaphax.module;

import slaphax.asm.RequiresPlayer;
import slaphax.event.bus.Listener;
import slaphax.event.bus.annotations.EventLink;
import slaphax.event.impl.EventAttack;
import slaphax.event.impl.EventRender2D;
import slaphax.event.impl.EventTick;
import slaphax.module.property.impl.BooleanProperty;
import slaphax.utils.minecraft.PlayerUtils;
import slaphax.utils.timer.MSTimer;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.ScreenShotHelper;

/**
 * Takes a screenshot (saved in the game's screenshots folder) when you get a kill, when you die, or both. The screenshot
 * is taken on the next frame, so it shows what you see at that moment, and the file name is reported in chat.
 */
@ModuleInfo(name = "AutoScreenshot", description = "Takes a screenshot on a kill or on your death", category = ModuleCategory.CLIENT, tier = ModuleTier.QOL)
public class AutoScreenshot extends Module {

    public final BooleanProperty onKill = new BooleanProperty("On Kill", true);
    public final BooleanProperty onDeath = new BooleanProperty("On Death", true);

    private EntityLivingBase pending;
    private final MSTimer pendingTimer = new MSTimer();
    private boolean shotPending, wasDead;

    @RequiresPlayer
    @EventLink
    public final Listener<EventAttack> onAttack = event -> {
        Entity e = event.getTarget();
        if (!(e instanceof EntityLivingBase)) return;
        pending = (EntityLivingBase) e;
        pendingTimer.reset();
    };

    @RequiresPlayer
    @EventLink
    public final Listener<EventTick> onTick = event -> {
        boolean dead = mc.thePlayer.getHealth() <= 0 || mc.thePlayer.isDead;
        if (dead && !wasDead && onDeath.getValue()) shotPending = true;
        wasDead = dead;

        if (pending != null) {
            if (pending.hurtTime > 0) {
                if (onKill.getValue() && (pending.isDead || pending.getHealth() <= 0)) shotPending = true;
                pending = null;
            } else if (pendingTimer.hasTimeElapsed(200)) {
                pending = null;
            }
        }
    };

    @RequiresPlayer
    @EventLink
    public final Listener<EventRender2D> onRender = event -> {
        if (!shotPending) return;
        shotPending = false;
        String result = ScreenShotHelper.saveScreenshot(mc.mcDataDir, mc.displayWidth, mc.displayHeight, mc.getFramebuffer())
                .getUnformattedText();
        PlayerUtils.addWaterMarkedMessageToChat(result);
    };
}
