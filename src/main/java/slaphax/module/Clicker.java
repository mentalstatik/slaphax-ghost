package slaphax.module;

import slaphax.utils.keystrokes.SyntheticKeys;
import slaphax.module.property.Group;
import slaphax.module.property.PropertyGroup;
import slaphax.module.property.impl.BooleanProperty;
import slaphax.asm.RequiresPlayer;
import slaphax.event.bus.Listener;
import slaphax.event.bus.Priorities;
import slaphax.event.bus.annotations.EventLink;
import slaphax.event.impl.EventLiving;
import slaphax.event.impl.EventRender2D;
import slaphax.event.impl.EventRunTick;
import slaphax.module.property.impl.rangeproperty.RangeProperty;
import slaphax.module.property.impl.rangeproperty.RangeValue;
import slaphax.utils.java.SoundUtils;
import slaphax.utils.click.ClickManager;
import slaphax.utils.minecraft.PlayerUtils;
import slaphax.utils.timer.MSTimer;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.util.MovingObjectPosition;

@ModuleInfo(name = "Clicker", category = ModuleCategory.COMBAT, tier = ModuleTier.LEGIT)
public class Clicker extends Module {

    public final RangeProperty rangeProperty = new RangeProperty("Cps", new RangeValue(1, 20, 7, 9, 1));
    private final MSTimer soundTimer = new MSTimer();
    private boolean lmbDown;
    
    public final BooleanProperty weaponOnly = new BooleanProperty("Weapon Only", true);
    @PropertyGroup(Group.VISUAL)
    public final BooleanProperty clickSounds = new BooleanProperty("Click Sounds", true);

    @Override
    public String getHudInfo() {
        return lmbDown ? String.format("%.1f cps", ClickManager.get().getMedian(ClickManager.Client.CLICKER)) : rangeProperty.getValueString();
    }

    private boolean shouldPlayClickSound() {
        if (!mc.gameSettings.keyBindAttack.isKeyDown() || mc.currentScreen != null)
            return false;
        if (mc.playerController != null && ((slaphax.injection.accessor.IMixinPlayerControllerMp) mc.playerController).isHittingBlock())
            return false;
        return mc.objectMouseOver == null
                || mc.objectMouseOver.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK;
    }

    @EventLink
    public final Listener<EventLiving> eventLivingListener = e -> {
        lmbDown = mc.gameSettings.keyBindAttack.isKeyDown();
    };
    
    @RequiresPlayer
    @EventLink(Priorities.VERY_LOW)
    public final Listener<EventRender2D> eventRunTickListener = e -> {
        if (!lmbDown)
            return;

        if (weaponOnly.getValue() && !PlayerUtils.isPlayerHoldingWeapon())
            return;

        ClickManager clicks = ClickManager.get();
        if (clicks.isDue(ClickManager.Client.CLICKER)) {
            if (clickSounds.getValue() && shouldPlayClickSound() && soundTimer.finished(80)) {
                SoundUtils.playSound("click");
                soundTimer.reset();
            }
            clickOnce();
            clicks.onClick(ClickManager.Client.CLICKER, rangeProperty.getValue());
        }
    };

    private void clickOnce() {
        KeyBinding.onTick(mc.gameSettings.keyBindAttack.getKeyCode());
        SyntheticKeys.press(SyntheticKeys.Key.LMB);
    }
}
