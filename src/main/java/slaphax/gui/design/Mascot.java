package slaphax.gui.design;

import slaphax.utils.render.RenderUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.ResourceLocation;

/** The rail mascot: the cat with the knife, drawn in the bottom panel where the wordmark used to sit. */
public final class Mascot {

    private Mascot() {}

    private static final ResourceLocation IMAGE = new ResourceLocation("slaphax", "logos/slapcat.png");
    /** The artwork is a square, rounded-corner portrait. */
    private static final float ASPECT = 1f;

    public static float width(float height) {
        return height * ASPECT;
    }

    /** The tallest mascot that fits in {@code maxWidth}, capped at {@code maxHeight}. */
    public static float heightFor(float maxWidth, float maxHeight) {
        return Math.min(maxHeight, maxWidth / ASPECT);
    }

    public static void draw(float x, float y, float height, boolean hovered) {
        float w = height * ASPECT;
        Minecraft.getMinecraft().getTextureManager().bindTexture(IMAGE);
        GlStateManager.enableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 771);
        RenderUtils.applyGuiBlend();
        RenderUtils.color2(0xFFFFFFFF, hovered ? 1f : 0.96f);
        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(7, DefaultVertexFormats.POSITION_TEX);
        wr.pos(x, y + height, 0).tex(0, 1).endVertex();
        wr.pos(x + w, y + height, 0).tex(1, 1).endVertex();
        wr.pos(x + w, y, 0).tex(1, 0).endVertex();
        wr.pos(x, y, 0).tex(0, 0).endVertex();
        tess.draw();
        GlStateManager.color(1f, 1f, 1f, 1f);
    }
}
