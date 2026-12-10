package slaphax.module;

import slaphax.asm.RequiresPlayer;
import slaphax.event.bus.Listener;
import slaphax.event.bus.annotations.EventLink;
import slaphax.event.impl.EventTick;
import slaphax.module.property.impl.BooleanProperty;
import net.minecraft.potion.Potion;

/**
 * Removes the blindness and nausea effects on your client, so the dark fog and the wobbling screen do not show. The
 * server still applies the effects; this only removes what you see. Removing them again each tick keeps them off when
 * the server resends them.
 */
@ModuleInfo(name = "AntiBlind", description = "Removes the blindness and nausea effects on your client", category = ModuleCategory.RENDER, tier = ModuleTier.QOL)
public class AntiBlind extends Module {

    public final BooleanProperty blindness = new BooleanProperty("Blindness", true);
    public final BooleanProperty nausea = new BooleanProperty("Nausea", true);

    @RequiresPlayer
    @EventLink
    public final Listener<EventTick> onTick = event -> {
        if (blindness.getValue() && mc.thePlayer.isPotionActive(Potion.blindness)) {
            mc.thePlayer.removePotionEffectClient(Potion.blindness.getId());
        }
        if (nausea.getValue() && mc.thePlayer.isPotionActive(Potion.confusion)) {
            mc.thePlayer.removePotionEffectClient(Potion.confusion.getId());
        }
    };
}
