package slaphax.module;

import slaphax.asm.RequiresPlayer;
import slaphax.event.bus.Listener;
import slaphax.event.bus.annotations.EventLink;
import slaphax.event.impl.EventTick;
import slaphax.module.property.impl.doubleproperty.DoubleProperty;
import slaphax.module.property.impl.doubleproperty.DoubleValue;
import org.lwjgl.opengl.Display;

/**
 * Lowers the frame limit while the game window is not focused, and puts your limit back when it is focused again. Saves
 * CPU and GPU time while you are alt-tabbed.
 */
@ModuleInfo(name = "BackgroundFps", description = "Lowers the frame limit while the game window is unfocused", category = ModuleCategory.CLIENT, tier = ModuleTier.QOL)
public class BackgroundFps extends Module {

    public final DoubleProperty limit = new DoubleProperty("Background Limit", new DoubleValue(5, 60, 10, 1));

    private int savedLimit = -1;

    @Override
    protected void onDisable() {
        restore();
    }

    @RequiresPlayer
    @EventLink
    public final Listener<EventTick> onTick = event -> {
        boolean focused = Display.isActive();
        if (!focused && savedLimit == -1) {
            savedLimit = mc.gameSettings.limitFramerate;
            mc.gameSettings.limitFramerate = (int) limit.getValue().getInput();
        } else if (focused && savedLimit != -1) {
            restore();
        }
    };

    private void restore() {
        if (savedLimit != -1 && mc.gameSettings != null) mc.gameSettings.limitFramerate = savedLimit;
        savedLimit = -1;
    }
}
