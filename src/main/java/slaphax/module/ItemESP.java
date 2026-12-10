package slaphax.module;

import slaphax.asm.RequiresPlayer;
import slaphax.event.bus.Listener;
import slaphax.event.bus.annotations.EventLink;
import slaphax.event.impl.EventRenderWorldLast;
import slaphax.main.Slaphax;
import slaphax.module.property.impl.BooleanProperty;
import slaphax.module.property.impl.EnumProperty;
import slaphax.module.property.impl.doubleproperty.DoubleProperty;
import slaphax.module.property.impl.doubleproperty.DoubleValue;
import slaphax.utils.java.ColorUtils;
import slaphax.utils.render.GlowRenderer;
import slaphax.utils.render.RenderUtils;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.util.BlockPos;

import java.util.ArrayList;
import java.util.List;

/**
 * Highlights dropped items within a chosen range through walls, in the theme colour. Glow outlines each item itself, the
 * same as the player Glow mode; Box marks the block each item lies in.
 */
@ModuleInfo(name = "ItemESP", description = "Highlights dropped items through walls", category = ModuleCategory.RENDER, tier = ModuleTier.VISUAL)
public class ItemESP extends Module {

    public enum Mode {
        Glow,
        Box
    }

    private static final int GLOW_RADIUS = 8;
    private static final float GLOW_STRENGTH = 3f;
    private static final float GLOW_FILL = 0.15f;

    public final EnumProperty<Mode> mode = new EnumProperty<>("Mode", Mode.Glow);
    public final BooleanProperty render = new BooleanProperty("Render", true);
    public final DoubleProperty range = new DoubleProperty("Range", new DoubleValue(8, 128, 48, 1));

    private final GlowRenderer glowRenderer = new GlowRenderer();
    private final List<Entity> glowTargets = new ArrayList<>();

    @Override
    protected void onDisable() {
        glowRenderer.release();
        glowTargets.clear();
    }

    @RequiresPlayer
    @EventLink
    public final Listener<EventRenderWorldLast> onRenderWorld = event -> {
        if (!render.getValue()) return;
        int main = Slaphax.getSlaphax().getThemeManager().getCurrentTheme().getMainColor();
        double max = range.getValue().getInput();
        glowTargets.clear();
        for (Entity e : mc.theWorld.loadedEntityList) {
            if (!(e instanceof EntityItem) || mc.thePlayer.getDistanceToEntity(e) > max) continue;
            if (mode.getValue() == Mode.Glow) {
                glowTargets.add(e);
                continue;
            }
            BlockPos pos = new BlockPos(e.posX, e.posY, e.posZ);
            RenderUtils.renderBlock(pos, ColorUtils.withAlpha(main, 70), false, true);
            RenderUtils.renderBlock(pos, ColorUtils.withAlpha(main, 220), true, false);
        }
        if (!glowTargets.isEmpty())
            glowRenderer.render(glowTargets, event.partialTicks, main, GLOW_RADIUS, GLOW_STRENGTH, true, GLOW_FILL);
        glowTargets.clear();
    };
}
