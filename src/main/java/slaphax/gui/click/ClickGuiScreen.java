package slaphax.gui.click;

import slaphax.utils.render.RenderUtils;
import slaphax.utils.java.MathUtils;
import slaphax.gui.click.impl.ModuleCategoryComponent;
import slaphax.gui.click.impl.ModuleComponent;
import slaphax.gui.click.impl.SearchComponent;
import slaphax.gui.click.impl.UICategoryComponent;
import slaphax.gui.themes.ThemeManager;
import slaphax.main.Slaphax;
import slaphax.module.ModuleCategory;
import slaphax.utils.font.FontRendererExtension;
import slaphax.utils.interfaces.IAlwaysClickable;
import slaphax.utils.interfaces.IAlwaysKeyboardInput;
import slaphax.utils.font.VanillaFontRenderer;
import slaphax.utils.java.ColorUtils;
import slaphax.utils.render.*;
import slaphax.gui.design.Backdrop;
import slaphax.gui.design.Hover;
import slaphax.gui.design.M3;
import slaphax.gui.design.M3Components;
import slaphax.gui.design.M3Icons;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import java.awt.*;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;


public class ClickGuiScreen extends CustomGuiScreen {
    private List<UICategoryComponent> components;

    private ModuleCategoryComponent searchComponent;
    private final List<Runnable> renderLastList = new ArrayList<>();
    private ModuleCategoryComponent cmcc,prevCmcc;
    private IAlwaysClickable alwaysClickedComponent;
    private IAlwaysKeyboardInput alwaysKeyboardInput;
    private int x1, y1;

    private float hudBtnX1, hudBtnY1, hudBtnX2, hudBtnY2;
    private boolean hudBtnHovered;
    private float uninjectBtnX1, uninjectBtnY1, uninjectBtnX2, uninjectBtnY2;
    private boolean uninjectBtnHovered;
    private final slaphax.utils.timer.AnimationTimer uninjectBtnTimer =
            new slaphax.utils.timer.AnimationTimer(160, () -> uninjectBtnHovered,
                    slaphax.utils.timer.TickMode.SINE);
    private static final Object UNINJECT_KEY = "footer.uninject";
    private final slaphax.utils.timer.AnimationTimer hudBtnTimer =
            new slaphax.utils.timer.AnimationTimer(160, () -> hudBtnHovered,
                    slaphax.utils.timer.TickMode.SINE);

    private long openTime;
    /** Ignore the ClickGUI key until this time, so the press that opened the GUI cannot close it. */
    private long keyGuardUntil;
    private static final int OPEN_ANIMATION_DURATION = 400;

    private boolean closing = false;
    private long closeStartTime;
    private static final int BURN_DURATION = 700;
    private net.minecraft.client.shader.Framebuffer burnFbo;
    private net.minecraft.client.shader.Framebuffer scaleFbo;

    private int burnDurationMs() {
        try {
            return GuiStyle.transitionTimeMs();
        } catch (Exception e) {
            return BURN_DURATION;
        }
    }


    public float currentBurnProgress() {
        if (!GuiStyle.transitionEnabled())
            return 1f;
        int dur = burnDurationMs();
        long nowMs = System.currentTimeMillis();
        if (closing)
            return Math.max(0f, 1f - (nowMs - closeStartTime) / (float) dur);
        return Math.min(1f, (nowMs - openTime) / (float) dur);
    }

    public float currentScaleProgress() {
        if (!GuiStyle.transitionEnabled() || GuiStyle.transition() != GuiStyle.Transition.SCALE)
            return 1f;
        int dur = Math.max(180, burnDurationMs());
        long nowMs = System.currentTimeMillis();
        if (closing)
            return Math.max(0f, 1f - (nowMs - closeStartTime) / (float) dur);
        return Math.min(1f, (nowMs - openTime) / (float) dur);
    }

    public boolean isBurnActive() {
        return GuiStyle.transitionEnabled() && GuiStyle.transition() == GuiStyle.Transition.BURN
                && currentBurnProgress() < 1f;
    }

    public int getTransitionStyleId() {
        int id = GuiStyle.transition().ordinal();
        return id > 3 ? 0 : id;
    }

    /** Starts the shell close animation; pressing the GUI key again skips it. */
    public void startClosing() {
        if (closing) {
            mc.displayGuiScreen(null);
            return;
        }
        closing = true;
        closeStartTime = System.currentTimeMillis();
        setAlwaysInputComponent(null);
        setAlwaysClickedComponent(null);
    }

    /** 1 while the shell is hidden and offset for the opening/closing transition, 0 when settled. */
    private float shellPhase() {
        // the burn itself reveals and removes the GUI; a sliding shell and dark scrim on top would hide it
        if (GuiStyle.transitionEnabled())
            return 0f;
        long now = System.currentTimeMillis();
        float p;
        if (closing) {
            if (GuiStyle.transitionEnabled()) {
                float burn = MathUtils.clamp01(currentBurnProgress());
                p = MathUtils.clamp01((1f - burn - 0.55f) / 0.45f);
            } else {
                p = MathUtils.clamp01((now - closeStartTime) / 220f);
            }
        } else if (GuiStyle.transitionEnabled()) {
            float burn = MathUtils.clamp01(currentBurnProgress());
            p = MathUtils.clamp01(1f - burn / 0.42f);
        } else {
            p = 1f - MathUtils.clamp01((now - openTime) / 280f);
        }
        return p * p * (3f - 2f * p);
    }

    private void offsetShell(float dy) {
        winY1 += dy;
        winY2 += dy;
        railY1 += dy;
        railY2 += dy;
        contentY1 += dy;
        contentY2 += dy;
        searchY1 += dy;
        searchY2 += dy;
        footerY1 += dy;
        footerY2 += dy;
    }

    @Override
    protected boolean fixedCanvas() {
        return true;
    }

    /** The burn's box is the window, so the post-processing masks vanish in the same pattern as the GUI. */
    public float[] getBurnBoxPx() {
        layout();
        return new float[]{GuiCanvas.pixelX(winX1), GuiCanvas.pixelY(winY1),
                GuiCanvas.pixelX(winX2), GuiCanvas.pixelY(winY2), 28f * GuiCanvas.scale()};
    }

    public void init() {
        components = Arrays.stream(UICategory.values()).map(UICategoryComponent::new).distinct()
                .collect(Collectors.toList());
        cmcc = (ModuleCategoryComponent) components.get(0).getContents().toArray()[0];
        cmcc.setCurrentCategory(true);
        searchComponent = new SearchComponent(ModuleCategory.SEARCH);
    }

    @Override
    public void doInit() {
        super.doInit();
        GuiCanvas.setScaleFactor(slaphax.gui.click.GuiStyle.get().getClickGuiScale());
        openTime = System.currentTimeMillis();
        // the press that opened the GUI is still going through the keyboard queue: it must not close it again
        keyGuardUntil = openTime + 1000L;
        contentSwitchTime = openTime;
        closing = false;
        RenderUtils.captureCoverage = false;
        Hover.reset();
    }

    /** Re-inits the current screen so a canvas scale change relays out immediately. */
    public void reapplyScale() {
        net.minecraft.client.Minecraft.getMinecraft().displayGuiScreen(this);
    }

    private float winX1, winY1, winX2, winY2;
    private float railX1, railY1, railX2, railY2;
    private long contentSwitchTime = System.currentTimeMillis() - 1000L;
    private float contentX1, contentY1, contentX2, contentY2;
    private float searchX1, searchY1, searchX2, searchY2;
    private float footerX1, footerY1, footerX2, footerY2;
    /** The bottom bar holding the footer buttons; the module list scrolls under its top edge. */
    private float trayX1, trayY1, trayX2, trayY2;

    private void layout() {
        winX1 = 44f;
        winY1 = 30f;
        winX2 = width - 44f;
        winY2 = height - 30f;
        railX1 = winX1 + 14f;
        railY1 = winY1 + 14f;
        railX2 = winX1 + 206f;
        railY2 = winY2 - 14f;
        contentX1 = railX2 + 16f;
        contentY1 = winY1 + 66f;
        contentX2 = winX2 - 14f;
        footerX1 = contentX1;
        footerX2 = contentX2;
        footerY2 = winY2 - 18f;
        footerY1 = footerY2 - 36f;
        trayX1 = railX2 + 10f;
        trayX2 = winX2 - 10f;
        trayY1 = footerY1 - 10f;
        trayY2 = winY2 - 10f;
        contentY2 = trayY1;
        searchX2 = contentX2 - 2f;
        searchX1 = searchX2 - 258f;
        searchY1 = winY1 + 18f;
        searchY2 = searchY1 + 38f;
    }

    public void drawBloom() {
        if (getFontRenderer() == null)
            return;
        GuiCanvas.setActive(true);
        try {
            rescaleGui();
            DrawUtils.overrideScaleFactor = this.scale;
            layout();
            x1 = (int) winX1;
            y1 = (int) winY1;

            float openProgress = Math.min(1f, (System.currentTimeMillis() - openTime) / (float) OPEN_ANIMATION_DURATION);
            float glowFactor = MathUtils.clamp01((openProgress - 0.5f) / 0.5f) * (1f - shellPhase());
            int glowAlpha = (int) (glowFactor * 255);

            RenderUtils.resetColor();
            int mainC = ColorUtils.setColor(M3.primary(), 0, glowAlpha);
            int gradientC = ColorUtils.setColor(M3.colors().primaryContainer, 0, glowAlpha);
            ((SearchComponent) searchComponent).setupGlowAndBlur(glowAlpha);
            DrawUtils.drawGradientRoundedRect(winX1, winY1, winX2, winY2, 28f, mainC, mainC, gradientC, gradientC);
            DrawUtils.overrideScaleFactor = -1f;
            rescaleMC();
        } finally {
            GuiCanvas.setActive(false);
        }
    }

    @Override
    public void drawScr(int mouseX, int mouseY, float partialTicks) {
        GuiStyle.tickFrame();
        DrawUtils.overrideScaleFactor = this.scale;
        layout();

        boolean transition = GuiStyle.transitionEnabled();
        boolean scaleStyle = transition && GuiStyle.transition() == GuiStyle.Transition.SCALE;
        boolean burn = transition && !scaleStyle;
        float burnProgress = burn ? currentBurnProgress() : 1f;
        float scaleProgress = scaleStyle ? currentScaleProgress() : 1f;
        float shell = scaleStyle ? 0f : shellPhase();
        float shellOffset = shell * 16f;
        if (closing && (scaleStyle ? scaleProgress <= 0f : burn ? burnProgress <= 0f : shell >= 0.999f)) {
            DrawUtils.overrideScaleFactor = -1f;
            mc.displayGuiScreen(null);
            return;
        }
        if (shellOffset > 0.01f)
            offsetShell(shellOffset);

        Hover.beginFrame(mouseX, mouseY);
        if (closing || shell > 0.02f)
            Hover.suppress(true);

        boolean captured = false;
        if (scaleStyle) {
            Backdrop.draw(width, height);
            if (scaleProgress < 1f) {
                try {
                    scaleFbo = slaphax.utils.render.shader.ShaderUtil.createFrameBuffer(scaleFbo);
                    scaleFbo.framebufferColor = new float[]{0f, 0f, 0f, 0f};
                    scaleFbo.framebufferClear();
                    scaleFbo.bindFramebuffer(false);
                    captured = true;
                    RenderUtils.captureCoverage = true;
                } catch (Exception e) {
                    captured = false;
                    RenderUtils.captureCoverage = false;
                }
            }
        } else {
            if (burn && burnProgress < 1f) {
                try {
                    burnFbo = slaphax.utils.render.shader.ShaderUtil.createFrameBuffer(burnFbo);
                    burnFbo.framebufferColor = new float[]{0f, 0f, 0f, 0f};
                    burnFbo.framebufferClear();
                    burnFbo.bindFramebuffer(false);
                    captured = true;
                    RenderUtils.captureCoverage = true;
                } catch (Exception e) {
                    captured = false;
                    RenderUtils.captureCoverage = false;
                }
            }

            Backdrop.draw(width, height);
        }

        RenderInfo ri = new RenderInfo(mouseX, mouseY, getFontRenderer(), this);
        float fontScale = height / 470f;
        M3.body().setScale(fontScale);
        M3.label().setScale(fontScale);
        M3.title().setScale(fontScale);
        M3.headline().setScale(fontScale);

        M3Components.window(winX1, winY1, winX2, winY2, 28f);
        M3Components.glass(railX1, railY1, railX2, railY2, 22f, M3.alpha(M3.surfaceContainer(), 200), 0.25f);

        // as large as the rail's width allows, centred in the header band above the categories
        float logoX = railX1 + 16f;
        float logoH = slaphax.gui.design.LabLogo.heightFor(railX2 - railX1 - 32f, 32f);
        float logoY = railY1 + (60f - logoH) / 2f;
        boolean logoHover = Hover.test(LOGO_KEY, logoX, logoY, logoX + slaphax.gui.design.LabLogo.width(logoH), logoY + logoH);
        slaphax.gui.design.LabLogo.draw(logoX, logoY, logoH, logoHover);
        GlStateManager.color(1f, 1f, 1f, 1f);
        RenderUtils.resetColorText();


        GlStateManager.pushMatrix();
        float mascotTop = railY2 - 10f - MASCOT_H;
        PosInfo pi = new PosInfo(railX1 + 9f, railY1 + 60f);
        components.forEach(component -> pi.moveY(component.updateComponent(pi, ri)));
        drawMascot(mascotTop - 6f, mouseX, mouseY);

        searchComponent.updateComponent(new PosInfo(searchX1, searchY1), ri);

        String title = cmcc == searchComponent ? "Search" : cmcc.getName();
        M3.headline().drawString(title, contentX1 + 2f, (searchY1 + searchY2) / 2f,
                M3.onSurface(), M3.headline().CENTREY);
        RenderUtils.resetColorText();

        ScissorUtils.subScissor((int) contentX1, (int) contentY1, (int) contentX2, (int) contentY2, 2);
        Hover.pushClip(contentX1, contentY1, contentX2, contentY2);
        boolean listCaptured = beginListCapture();
        float colGap = 10f;
        // the columns sit 2 units inside the clip so a card's outline (drawn on its edge) isn't cut off
        float inset = 2f;
        float colX = contentX1 + inset;
        float colW = (contentX2 - 8f - colX - colGap) / 2f;   // 8: the scrollbar's lane
        ModuleComponent.columnWidth = colW;
        ModuleCategoryComponent.contentWidth = contentX2 - contentX1;
        float top = contentY1 + 2f;
            float slide = slideProgress();
            float span = contentX2 - contentX1;
            if (slide < 1f && slideFrom != null && slideFrom != cmcc) {
                // the old category leaves; it can't take the cursor on its way out
                float off = -slideDir * span * slide;
                boolean wasSuppressed = Hover.isSuppressed();
                Hover.suppress(true);
                slideFrom.drawLeft(new PosInfo(colX + off, top), ri);
                slideFrom.drawRight(new PosInfo(colX + colW + colGap + off, top), ri);
                Hover.suppress(wasSuppressed);
            }
            float off = slide < 1f ? slideDir * span * (1f - slide) : 0f;
            cmcc.drawLeft(new PosInfo(colX + off, top), ri);
            cmcc.drawRight(new PosInfo(colX + colW + colGap + off, top), ri);
            cmcc.subtractFromMaxScrollHeight(contentY2 - contentY1);
        if (listCaptured) {
            float above = cmcc.hiddenAbove();
            float below = cmcc.hiddenBelow();
            endListCapture(above, below);
        }

        Hover.popClip();
        // popups (dropdowns, colour pickers) draw last, so they also win the cursor over rows beneath
        renderLastList.forEach(Runnable::run);
        renderLastList.clear();

        ScissorUtils.endSubScissor();
        cmcc.drawScrollbar(contentX2, contentY1, contentY2 - contentY1, ri);
        ScissorUtils.resetScissor();

        GlStateManager.popMatrix();

        drawTray();
        drawFooter(mouseX, mouseY);

        Backdrop.overlay();

        getFontRenderer().resetScale();
        M3.label().resetScale();
        M3.title().resetScale();
        M3.headline().resetScale();

        RenderUtils.captureCoverage = false;

        if (captured) {
            mc.getFramebuffer().bindFramebuffer(true);
            if (scaleStyle) {
                float eased = scaleProgress * scaleProgress * (3f - 2f * scaleProgress);
                drawScaledFbo(scaleFbo, 0.92f + 0.08f * eased, scaleProgress);
            } else {
                try {
                    slaphax.utils.render.shader.ShaderUtil.renderBurnComposite(
                            burnFbo.framebufferTexture, burnProgress, M3.primary(),
                            getTransitionStyleId(), GuiCanvas.pixelX(winX1), GuiCanvas.pixelY(winY1),
                            GuiCanvas.pixelX(winX2), GuiCanvas.pixelY(winY2), 28f * GuiCanvas.scale());
                } catch (Exception e) {
                    try { burnFbo.framebufferRender(mc.displayWidth, mc.displayHeight); } catch (Exception ignored) {}
                }
            }
        }

        if (shell > 0.001f) {
            DrawUtils.drawRect(0f, 0f, width, height, M3.alpha(M3.scrim(), (int) (shell * 155f)));
            RenderUtils.resetColorText();
        }

        DrawUtils.overrideScaleFactor = -1f;
    }

    private void drawScaledFbo(net.minecraft.client.shader.Framebuffer fbo, float scale, float alpha) {
        int w = mc.displayWidth;
        int h = mc.displayHeight;

        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glPushMatrix();
        GL11.glLoadIdentity();
        GL11.glOrtho(0, w, h, 0, -1, 1);
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glPushMatrix();
        GL11.glLoadIdentity();

        GlStateManager.disableDepth();
        GlStateManager.depthMask(false);
        GlStateManager.disableLighting();
        GlStateManager.enableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);
        GlStateManager.color(1f, 1f, 1f, Math.max(0f, Math.min(1f, alpha)));

        GlStateManager.translate(w / 2f, h / 2f, 0f);
        GlStateManager.scale(scale, scale, 1f);
        GlStateManager.translate(-w / 2f, -h / 2f, 0f);

        RenderUtils.bindTexture(fbo.framebufferTexture);
        GL11.glBegin(GL11.GL_QUADS);
        GL11.glTexCoord2f(0f, 1f);
        GL11.glVertex2f(0f, 0f);
        GL11.glTexCoord2f(0f, 0f);
        GL11.glVertex2f(0f, h);
        GL11.glTexCoord2f(1f, 0f);
        GL11.glVertex2f(w, h);
        GL11.glTexCoord2f(1f, 1f);
        GL11.glVertex2f(w, 0f);
        GL11.glEnd();

        GlStateManager.color(1f, 1f, 1f, 1f);
        GlStateManager.depthMask(true);
        GlStateManager.enableDepth();
        GlStateManager.disableBlend();
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glPopMatrix();
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glPopMatrix();
    }

    /** The distillery fills all the room the nav list leaves at the bottom of the rail. */
    private void drawMascot(float navBottom, int mouseX, int mouseY) {
        float y2 = railY2 - 10f;
        float y1 = navBottom + 6f;
        float x1 = railX1 + 10f, x2 = railX2 - 10f;
        sceneX1 = x1; sceneY1 = y1; sceneX2 = x2; sceneY2 = y2;
        // the cat with the knife, centred in the panel where the wordmark used to be
        float logoH = slaphax.gui.design.Mascot.heightFor(x2 - x1 - 16f, y2 - y1 - 16f);
        slaphax.gui.design.Mascot.draw(x1 + (x2 - x1 - slaphax.gui.design.Mascot.width(logoH)) / 2f,
                y1 + (y2 - y1 - logoH) / 2f, logoH, Hover.test(MASCOT_KEY, x1, y1, x2, y2));
        GlStateManager.color(1f, 1f, 1f, 1f);
        RenderUtils.resetColorText();
    }

    private float sceneX1, sceneY1, sceneX2, sceneY2;
    private static final Object LOGO_KEY = new Object(), MASCOT_KEY = new Object();
    /** Height of the rail's bottom panel, where the logo sits. */
    private static final float MASCOT_H = 151f;
    private static final Object BLATANT_KEY = new Object(), HUD_KEY = new Object();


    private static final slaphax.module.ModuleTier[] TIER_TOGGLES = {
            slaphax.module.ModuleTier.BLATANT};
    private final float[][] tierRects = new float[TIER_TOGGLES.length][4];
    private final boolean[] tierHovered = new boolean[TIER_TOGGLES.length];
    private final slaphax.utils.timer.AnimationTimer[] tierHoverTimers = new slaphax.utils.timer.AnimationTimer[TIER_TOGGLES.length];
    private final slaphax.utils.timer.AnimationTimer[] tierTickTimers = new slaphax.utils.timer.AnimationTimer[TIER_TOGGLES.length];

    {
        for (int i = 0; i < TIER_TOGGLES.length; i++) {
            final int idx = i;
            tierHoverTimers[i] = new slaphax.utils.timer.AnimationTimer(160, () -> tierHovered[idx],
                    slaphax.utils.timer.TickMode.SINE);
            tierTickTimers[i] = new slaphax.utils.timer.AnimationTimer(220,
                    () -> GuiStyle.get().isTierShown(TIER_TOGGLES[idx]), slaphax.utils.timer.TickMode.SINE);
        }
    }

    private void drawFooter(int mouseX, int mouseY) {
        float gap = 10f;
        float avail = footerX2 - footerX1 - gap * 2f;
        float tierW = avail * 0.46f;
        float w = (avail - tierW) / 2f;
        float cy = (footerY1 + footerY2) / 2f;

        tierRects[0][0] = footerX1;
        tierRects[0][1] = footerY1;
        tierRects[0][2] = footerX1 + tierW;
        tierRects[0][3] = footerY2;
        hudBtnX1 = tierRects[0][2] + gap;
        hudBtnX2 = hudBtnX1 + w;
        hudBtnY1 = footerY1;
        hudBtnY2 = footerY2;
        uninjectBtnX1 = hudBtnX2 + gap;
        uninjectBtnX2 = uninjectBtnX1 + w;
        uninjectBtnY1 = footerY1;
        uninjectBtnY2 = footerY2;

        boolean blatantHover = Hover.test(BLATANT_KEY, tierRects[0][0], tierRects[0][1], tierRects[0][2], tierRects[0][3]);
        boolean hudHover = Hover.test(HUD_KEY, hudBtnX1, hudBtnY1, hudBtnX2, hudBtnY2);
        boolean uninjectHover = Hover.test(UNINJECT_KEY, uninjectBtnX1, uninjectBtnY1, uninjectBtnX2, uninjectBtnY2);
        tierHovered[0] = blatantHover;
        hudBtnHovered = hudHover;
        uninjectBtnHovered = uninjectHover;

        float blatantHoverPct = tierHoverTimers[0].getPercent();
        float tick = tierTickTimers[0].getPercent();
        footerCard(tierRects[0][0], footerY1, tierRects[0][2], footerY2, blatantHoverPct, false);
        int blatantFg = M3.mix(M3.onSurfaceVariant(), M3.onSurface(), blatantHoverPct);
        footerLabel(tierRects[0][0], tierRects[0][2] - 59f, cy, M3Icons.BLATANT, "Blatant modules", blatantFg);
        M3Components.switchControl(tierRects[0][2] - 51f, footerY1, footerY2 - footerY1, tick, blatantHoverPct);

        float hudHoverPct = hudBtnTimer.getPercent();
        footerCard(hudBtnX1, footerY1, hudBtnX2, footerY2, hudHoverPct, false);
        int hudFg = M3.mix(M3.onSurfaceVariant(), M3.onSurface(), hudHoverPct);
        footerLabel(hudBtnX1, hudBtnX2 - 12f, cy, M3Icons.HUD, "HUD Editor", hudFg);

        float uninjectPct = uninjectBtnTimer.getPercent();
        footerCard(uninjectBtnX1, uninjectBtnY1, uninjectBtnX2, uninjectBtnY2, uninjectPct, false);
        int uninjectFg = M3.mix(M3.onSurfaceVariant(), M3.onSurface(), uninjectPct);
        footerLabel(uninjectBtnX1, uninjectBtnX2 - 12f, cy, M3Icons.ERROR, "Uninject", uninjectFg);
    }

    /** The bottom bar behind the footer buttons: a rounded panel, inset like the rail. */
    private void drawTray() {
        int tray = M3.mix(M3.surfaceContainer(), M3.surfaceContainerLow(), 0.5f) | 0xFF000000;
        float r = 16f;
        DrawUtils.drawRoundedRect(trayX1, trayY1, trayX2, trayY2, r, tray);
        DrawUtils.drawRoundedOutline(trayX1, trayY1, trayX2, trayY2, r, 1f, M3.alpha(M3.outlineVariant(), 130));
    }

    // ---- list edge fade ----

    private net.minecraft.client.shader.Framebuffer listFbo;
    private int listPrevFbo;
    private boolean listPrevCoverage;
    /** How far the list fades to transparent at its top and bottom edges. */
    private static final float LIST_FADE = 12f;

    /**
     * Sends the module list to its own transparent texture so its edges can fade out instead of being
     * cut off. Returns false (draw straight to the screen) where framebuffers aren't available.
     */
    private boolean beginListCapture() {
        if (!net.minecraft.client.renderer.OpenGlHelper.isFramebufferEnabled())
            return false;
        listPrevFbo = GL11.glGetInteger(36006);                // GL_FRAMEBUFFER_BINDING; the burn may own it
        listPrevCoverage = RenderUtils.captureCoverage;
        try {
            listFbo = slaphax.utils.render.shader.ShaderUtil.createFrameBuffer(listFbo);
            listFbo.framebufferColor = new float[]{0f, 0f, 0f, 0f};
            listFbo.framebufferClear();
            listFbo.bindFramebuffer(false);
            RenderUtils.captureCoverage = true;
            return true;
        } catch (Exception e) {
            restoreListTarget();
            return false;
        }
    }

    private void restoreListTarget() {
        net.minecraft.client.renderer.OpenGlHelper.glBindFramebuffer(
                net.minecraft.client.renderer.OpenGlHelper.GL_FRAMEBUFFER, listPrevFbo);
        GlStateManager.viewport(0, 0, mc.displayWidth, mc.displayHeight);
        RenderUtils.captureCoverage = listPrevCoverage;
    }

    /**
     * Draws the captured list back. An edge only fades while there is list hidden past it: the top once
     * you scroll down, the bottom while more rows wait below; each ramps in over the first LIST_FADE
     * units of scrolling, so an unscrolled list starts crisp.
     */
    private void endListCapture(float hiddenAbove, float hiddenBelow) {
        endListCapture(contentX1, contentY1, contentX2, contentY2, hiddenAbove, hiddenBelow);
    }

    private void endListCapture(float x1, float y1, float x2, float y2, float hiddenAbove, float hiddenBelow) {
        restoreListTarget();

        float f = Math.min(LIST_FADE, (y2 - y1) / 4f);
        float u1 = GuiCanvas.pixelX(x1) / mc.displayWidth, u2 = GuiCanvas.pixelX(x2) / mc.displayWidth;

        GlStateManager.enableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.disableAlpha();
        // the capture is premultiplied, so fading every channel together is a correct fade
        GlStateManager.tryBlendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GlStateManager.shadeModel(GL11.GL_SMOOTH);
        GlStateManager.color(1f, 1f, 1f, 1f);
        GlStateManager.bindTexture(listFbo.framebufferTexture);
        net.minecraft.client.renderer.Tessellator tess = net.minecraft.client.renderer.Tessellator.getInstance();
        net.minecraft.client.renderer.WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_QUADS, net.minecraft.client.renderer.vertex.DefaultVertexFormats.POSITION_TEX_COLOR);
        float[] ys = {y1, y1 + f, y2 - f, y2};
        float topEdge = 1f - MathUtils.clamp01(hiddenAbove / LIST_FADE);
        float bottomEdge = 1f - MathUtils.clamp01(hiddenBelow / LIST_FADE);
        float[] as = {topEdge, 1f, 1f, bottomEdge};
        for (int i = 0; i < 3; i++) {
            float ya = ys[i], yb = ys[i + 1];
            float va = 1f - GuiCanvas.pixelY(ya) / mc.displayHeight, vb = 1f - GuiCanvas.pixelY(yb) / mc.displayHeight;
            float aa = as[i], ab = as[i + 1];
            wr.pos(x1, ya, 0).tex(u1, va).color(aa, aa, aa, aa).endVertex();
            wr.pos(x1, yb, 0).tex(u1, vb).color(ab, ab, ab, ab).endVertex();
            wr.pos(x2, yb, 0).tex(u2, vb).color(ab, ab, ab, ab).endVertex();
            wr.pos(x2, ya, 0).tex(u2, va).color(aa, aa, aa, aa).endVertex();
        }
        tess.draw();
        GlStateManager.shadeModel(GL11.GL_FLAT);
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);
        GlStateManager.enableAlpha();
        GlStateManager.color(1f, 1f, 1f, 1f);
    }

    private void footerLabel(float x1, float x2, float cy, String glyph, String label, int color) {
        float textW = getFontRenderer().getWidth(label);
        float iconW = M3Icons.font().getWidth(glyph);
        float groupW = iconW + 7f + textW;
        float start = x1 + (x2 - x1 - groupW) / 2f;
        M3Icons.drawCentered(glyph, start + iconW / 2f, cy, color);
        getFontRenderer().drawString(label, start + iconW + 7f, cy, color, getFontRenderer().CENTREY);
        RenderUtils.resetColorText();
    }

    private void footerCard(float x1, float y1, float x2, float y2, float hover, boolean active) {
        int fill = active
                ? M3.primaryContainer()
                : M3.mix(M3.surfaceContainerHigh(), M3.surfaceContainerHighest(), hover);
        float r = 10f;
        M3Components.glass(x1, y1, x2, y2, r, fill, 0f);
        if (active)
            DrawUtils.drawRoundedOutline(x1, y1, x2, y2, r, 1f, M3.alpha(M3.primary(), 140));
        if (hover > 0.01f)
            DrawUtils.drawRoundedRect(x1, y1, x2, y2, r, M3.alpha(M3.onSurface(), (int) (14 * hover)));
    }

    @Override
    public void mouseClick(int mouseX, int mouseY, int mouseButton) {
        if (closing || shellPhase() > 0.02f)
            return;
        // a bind being picked takes the middle and side mouse buttons, wherever they are pressed
        if (alwaysKeyboardInput != null && alwaysKeyboardInput.acceptsMouseButtons()
                && slaphax.utils.java.BindUtils.isBindableButton(mouseButton)) {
            slaphax.utils.java.SoundUtils.tick();
            alwaysKeyboardInput.recieveInput(slaphax.utils.java.BindUtils.mouseKey(mouseButton));
            return;
        }
        if (mouseButton == 0 && MathUtils.inside(mouseX, mouseY, hudBtnX1, hudBtnY1, hudBtnX2, hudBtnY2)) {
            slaphax.utils.java.SoundUtils.chordOpen();
            mc.displayGuiScreen(new slaphax.gui.hud.HudEditorScreen());
            return;
        }
        if (mouseButton == 0 && MathUtils.inside(mouseX, mouseY, uninjectBtnX1, uninjectBtnY1, uninjectBtnX2, uninjectBtnY2)) {
            // what is set now is written before the client leaves, so nothing is lost with the hooks
            Slaphax client = Slaphax.getSlaphax();
            client.getConfigManager().saveConfig(true);
            client.getLogger().info("Uninjecting from the ClickGUI");
            slaphax.utils.java.SoundUtils.chordDisable();
            mc.displayGuiScreen(null);
            String failure = slaphax.inject.Agent.uninjectFromGame();
            if (failure != null) {
                client.getLogger().error("Uninject failed: " + failure);
                System.out.println("[Slaphax] uninject failed: " + failure);
            } else {
                System.out.println("[Slaphax] uninjected; restart the game before injecting again");
            }
            return;
        }
        for (int i = 0; i < TIER_TOGGLES.length; i++) {
            if (mouseButton == 0 && MathUtils.inside(mouseX, mouseY, tierRects[i][0], tierRects[i][1], tierRects[i][2], tierRects[i][3])) {
                if (TIER_TOGGLES[i] == slaphax.module.ModuleTier.LEGIT)
                    return;
                GuiStyle.get().toggleTier(TIER_TOGGLES[i]);
                Slaphax.getSlaphax().getConfigManager().saveConfig();
                slaphax.utils.java.SoundUtils.chordEnum();
                return;
            }
        }
        if(alwaysClickedComponent != null) {
            if(alwaysClickedComponent.clickAlwaysClickable(mouseX, mouseY, mouseButton)) return;
        }
        searchComponent.handleClick(mouseX, mouseY, mouseButton);
        components.forEach(panel -> panel.handleClick(mouseX, mouseY, mouseButton));
        if (mouseX > contentX1 && mouseX < contentX2 && mouseY > contentY1 && mouseY < contentY2)
            cmcc.clickChildren(mouseX, mouseY, mouseButton);
    }

    /** True while typing goes to the search box. */
    public boolean isSearchActive() {
        return cmcc == searchComponent;
    }

    public void setCmcc(ModuleCategoryComponent mcc) {
        if (cmcc != mcc) {
            prevCmcc = cmcc;
            int from = navIndex(cmcc), to = navIndex(mcc);
            slideDir = to >= from ? 1f : -1f;
            slideFrom = cmcc;
            slideStart = System.currentTimeMillis();
            Hover.reset();
            cmcc.setCurrentCategory(false);
            mcc.setCurrentCategory(true);
            cmcc = mcc;
            contentSwitchTime = System.currentTimeMillis();
        }
    }
    private ModuleCategoryComponent slideFrom;
    private float slideDir = 1f;
    private long slideStart;
    private static final int SLIDE_MS = 280;

    /** 0 just after a category switch, 1 once the new page is in place (ease-out). */
    private float slideProgress() {
        float t = MathUtils.clamp01((System.currentTimeMillis() - slideStart) / (float) SLIDE_MS);
        float u = 1f - t;
        return 1f - u * u * u;
    }

    /** Position in the rail, so going down the list slides left and going up slides right; search is last. */
    private int navIndex(ModuleCategoryComponent mcc) {
        int i = 0;
        for (UICategoryComponent group : components)
            for (ModuleCategoryComponent c : group.getContents()) {
                if (c == mcc)
                    return i;
                i++;
            }
        return i;
    }

    public ModuleCategoryComponent getCmcc() {
        return cmcc;
    }
    public ModuleCategoryComponent getPrevCmcc() {
        return prevCmcc;
    }
    public <T extends Component & IAlwaysClickable> void setAlwaysClickedComponent(T component) {
        if(alwaysClickedComponent != null)
            alwaysClickedComponent.setNotAlwaysClickable();
        this.alwaysClickedComponent = component;
    }

    public <T extends Component & IAlwaysKeyboardInput> void setAlwaysInputComponent(T component) {
        if(alwaysKeyboardInput != null && alwaysKeyboardInput != component)
            alwaysKeyboardInput.setNotAlwaysRecieveInput();
        this.alwaysKeyboardInput = component;
    }

    public final FontRendererExtension<?> getFontRenderer() {
        try {
            return GuiStyle.fontEnabled() ?
                    Slaphax.getInstance().getFonts().Inter.getFontRendererExtension() :
                    VanillaFontRenderer.of(mc.fontRendererObj).getFontRendererExtension();
        } catch (NullPointerException e) {
            return null;
        }
    }

    public void addToRenderLastList(Runnable v) {
        renderLastList.add(v);
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int i = Mouse.getEventDWheel();
        i = Integer.compare(i, 0);
        int mouseX = (int) GuiCanvas.unitX(Mouse.getEventX());
        int mouseY = (int) GuiCanvas.unitY(mc.displayHeight - Mouse.getEventY());
        cmcc.scroll(i * 30);
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        if (closing) {
            if (keyCode == org.lwjgl.input.Keyboard.KEY_ESCAPE)
                mc.displayGuiScreen(null);
            return;
        }
        if(alwaysKeyboardInput != null) {
            alwaysKeyboardInput.recieveInput(keyCode);
            return;
        }
        // the key that opened the GUI closes it again, once the press that opened it is behind us
        if (keyCode != 0 && keyCode == GuiStyle.get().getClickGuiKey()) {
            if (System.currentTimeMillis() >= keyGuardUntil)
                startClosing();
            return;
        }
        slaphax.utils.java.SoundUtils.tick();
        if (keyCode == org.lwjgl.input.Keyboard.KEY_ESCAPE) {
            startClosing();
            return;
        }
        ((SearchComponent) searchComponent).recieveInput(keyCode);
        super.keyTyped(typedChar, keyCode);
    }

    /** Settings changed with sliders, switches and the like are saved here, once, instead of on every change. */
    @Override
    public void onGuiClosed() {
        super.onGuiClosed();
        setAlwaysInputComponent(null);
        Slaphax.getSlaphax().getConfigManager().saveConfig();
    }

    @Override
    public void mouseRelease(int mouseX, int mouseY, int state) {
        components.forEach(component -> component.handleRelease(mouseX, mouseY, state));
        if (cmcc != null) cmcc.handleRelease(mouseX, mouseY, state);
        if (searchComponent != null) searchComponent.handleRelease(mouseX, mouseY, state);
        super.mouseRelease(mouseX, mouseY, state);
    }

    @Override
    public void onResize(Minecraft mcIn, int p_175273_2_, int p_175273_3_) {
        super.onResize(mcIn, p_175273_2_, p_175273_3_);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

}
