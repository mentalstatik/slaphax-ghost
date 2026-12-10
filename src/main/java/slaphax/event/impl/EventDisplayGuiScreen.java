package slaphax.event.impl;

import slaphax.event.types.CancellableEvent;
import slaphax.event.types.Event;
import net.minecraft.client.gui.GuiScreen;

public class EventDisplayGuiScreen extends CancellableEvent {

    private GuiScreen guiScreen;

    public EventDisplayGuiScreen(GuiScreen guiScreen) {
        this.guiScreen = guiScreen;
    }

    public GuiScreen getGuiScreen() {
        return guiScreen;
    }

    public void setGuiScreen(GuiScreen guiScreen) {
        this.guiScreen = guiScreen;
    }
}
