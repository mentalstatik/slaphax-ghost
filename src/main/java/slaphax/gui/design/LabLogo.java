package slaphax.gui.design;

import slaphax.utils.render.RenderUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.ResourceLocation;


/**
 * Brand mark: the SLAPHAX wordmark, generated from Inter-Bold, shared by the rail header and the
 * rail's bottom panel. It replaces the old chemistry art (flask and distillery shelf).
 */
public final class LabLogo {

    private LabLogo() {}

    private static final ResourceLocation LOGO = new ResourceLocation("slaphax", "logos/slaphax.png");
    /**
     * The texture is 588x166. The letters fill rows 59..130 (the last row is only the bottom of the rounded letters, which
     * is the part that used to be cut off); the rest is empty. Only a band around the letters is drawn, with a little empty
     * space either side so the filtering at the edge of the quad never eats into the letters.
     */
    private static final float TEX_W = 588f, TEX_H = 166f;
    private static final float INK_TOP = 59f, INK_BOTTOM = 131f, PAD = 2f;
    private static final float BAND_TOP = INK_TOP - PAD, BAND_BOTTOM = INK_BOTTOM + PAD;
    /** The height the callers lay the logo out against; it fixes the scale, so the letters keep the size they always had. */
    private static final float BOX_H = 93f;
    private static final float ASPECT = TEX_W / BOX_H;
    private static final float V0 = BAND_TOP / TEX_H, V1 = BAND_BOTTOM / TEX_H;

    public static float width(float height) {
        return height * ASPECT;
    }

    /** The tallest logo that fits in {@code maxWidth}, capped at {@code maxHeight}. */
    public static float heightFor(float maxWidth, float maxHeight) {
        return Math.min(maxHeight, maxWidth / ASPECT);
    }

    /** Kept for callers that used to burst the flask's bubbles. */
    public static void pulse() {
    }

    public static void draw(float x, float y, float height, boolean hovered) {
        float w = height * ASPECT;
        // the band is shorter than the box, so it is centred in it: the letters sit in the middle of what the caller laid out
        float bandH = (BAND_BOTTOM - BAND_TOP) * height / BOX_H;
        float top = y + (height - bandH) / 2f;
        Minecraft.getMinecraft().getTextureManager().bindTexture(LOGO);
        GlStateManager.enableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 771);
        RenderUtils.applyGuiBlend();
        RenderUtils.color2(M3.onSurface(), hovered ? 1f : 0.9f);
        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(7, DefaultVertexFormats.POSITION_TEX);
        wr.pos(x, top + bandH, 0).tex(0, V1).endVertex();
        wr.pos(x + w, top + bandH, 0).tex(1, V1).endVertex();
        wr.pos(x + w, top, 0).tex(1, V0).endVertex();
        wr.pos(x, top, 0).tex(0, V0).endVertex();
        tess.draw();
        GlStateManager.color(1f, 1f, 1f, 1f);
    }
}
