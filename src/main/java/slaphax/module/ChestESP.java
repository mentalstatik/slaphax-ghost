package slaphax.module;

import slaphax.asm.RequiresPlayer;
import slaphax.event.bus.Listener;
import slaphax.event.bus.annotations.EventLink;
import slaphax.event.impl.EventRenderWorldLast;
import slaphax.gui.design.M3;
import slaphax.gui.themes.ThemeManager;
import slaphax.module.property.impl.BooleanProperty;
import slaphax.utils.render.RenderUtils;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.tileentity.TileEntityEnderChest;

@ModuleInfo(name = "ChestESP", category = ModuleCategory.RENDER, hidden = true, tier = ModuleTier.VISUAL)
public class ChestESP extends Module {

    public final BooleanProperty chests = new BooleanProperty("Chests", true);
    public final BooleanProperty enderChests = new BooleanProperty("Ender Chests", true);

    @RequiresPlayer
    @EventLink
    public final Listener<EventRenderWorldLast> onRender = event -> {

        int mainColor = M3.primary();
        int darkerColor = M3.tertiary();

        for (TileEntity te : mc.theWorld.loadedTileEntityList) {
            if (te instanceof TileEntityChest && chests.getValue()) {
                RenderUtils.renderBlock(te.getPos(), mainColor, true, true);
            } else if (te instanceof TileEntityEnderChest && enderChests.getValue()) {
                RenderUtils.renderBlock(te.getPos(), darkerColor, true, true);
            }
        }
    };
}
