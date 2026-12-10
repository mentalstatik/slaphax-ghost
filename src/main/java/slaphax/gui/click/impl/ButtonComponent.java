package slaphax.gui.click.impl;

import slaphax.gui.click.Component;
import slaphax.gui.click.UITheme;
import slaphax.gui.design.M3;
import slaphax.gui.design.M3Components;
import slaphax.gui.themes.ThemeManager;
import slaphax.main.Slaphax;
import slaphax.utils.java.SoundUtils;
import slaphax.utils.render.DrawUtils;
import slaphax.utils.render.RenderInfo;
import slaphax.utils.timer.AnimationTimer;
import slaphax.utils.timer.TickMode;

public abstract class ButtonComponent extends Component {

    private final Component parentComponent;

    protected ButtonComponent(Component parentComponent) {
        this.parentComponent = parentComponent;
    }

    private float trackX1 = Float.MAX_VALUE;

    public final float getTrackX1() { return trackX1; }

    private final AnimationTimer toggleTimer = new AnimationTimer(UITheme.DUR_TOGGLE, this::isEnabled, TickMode.CUBIC);

    protected abstract boolean isEnabled();

    protected abstract void setEnabled(boolean enabled);

    @Override
    protected float drawComponent(RenderInfo ri) {
        float pct = toggleTimer.getPercent();
        float hover = hoverPct();

        float trackHeight = height * 0.56f;
        float trackWidth = trackHeight * 1.75f;
        float trackX2 = x2;
        float trackX1 = trackX2 - trackWidth;
        this.trackX1 = trackX1;

        M3Components.switchControl(trackX1, y1, height, pct, hover);
        return height;
    }

    /** Only the switch itself takes the cursor; the component's box spans the whole parent row. */
    @Override
    public void mouseUpdate(int mouseX, int mouseY) {
        hovered = trackX1 != Float.MAX_VALUE
                && slaphax.gui.design.Hover.test(this, trackX1 - 4f, y1, x2, y2);
    }

    @Override
    protected void clickComponent(int mouseX, int mouseY, int mouseButton) {
        boolean turningOn = !isEnabled();
        setEnabled(turningOn);
        if (turningOn)
            SoundUtils.chordEnable();
        else
            SoundUtils.chordDisable();
        Slaphax.getSlaphax().getConfigManager().saveConfig();
    }

    @Override
    protected void playClickSound() {
    }

    @Override
    public int getHeight(int i) {
        return parentComponent.getHeight(i);
    }

    @Override
    public int getWidth(int i) {
        return parentComponent.getWidth(i);
    }
}
