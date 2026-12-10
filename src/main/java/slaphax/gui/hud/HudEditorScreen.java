package slaphax.gui.hud;

import slaphax.gui.design.M3;
import slaphax.gui.design.M3Icons;
import slaphax.main.Slaphax;
import slaphax.module.Module;
import slaphax.utils.font.FontRendererExtension;
import slaphax.utils.java.MathUtils;
import slaphax.utils.java.SoundUtils;
import slaphax.utils.render.DrawUtils;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Places the HUD. Every element of every enabled module is a box you can drag; the compact list in the top left
 * switches each one on or off and folds away with Tab. Element boxes win clicks over the panels, and the panels fade
 * while you drag, so nothing you are trying to move is ever buried under the editor itself.
 */
public class HudEditorScreen extends GuiScreen {

    private static final int SNAP_DISTANCE = 5;
    private static final float GRID = 25f;
    private static final float ROW_H = 12f;
    private static final float LIST_W = 128f;

    private final List<Element> elements = new ArrayList<>();
    private Element dragging, selected, hovered;
    private int dragOffsetX, dragOffsetY;
    private ScaledResolution sr;

    private final List<Float> activeGuidesX = new ArrayList<>();
    private final List<Float> activeGuidesY = new ArrayList<>();

    private float listX1, listY1, listX2, listY2;
    private float listScroll, listScrollTarget;
    private boolean listCollapsed;

    /** Where the elements panel was dragged to; kept for the session so it stays out of the way. */
    private static float panelOffsetX, panelOffsetY;
    private boolean panelDragging, panelMoved;
    private float panelGrabX, panelGrabY;

    private float backX1, backY1, backX2, backY2;
    private float hideAllX1, hideAllY1, hideAllX2, hideAllY2;
    private float resetX1, resetY1, resetX2, resetY2;
    private float saveX1, saveY1, saveX2, saveY2;

    private static final class Element {
        final HudElement h;
        final String label;
        final String owner;

        Element(Module owner, HudElement h) {
            this.h = h;
            this.label = h.label;
            this.owner = owner.getName();
        }

        int width() { return h.width; }

        int height() { return h.height; }

        float x1(ScaledResolution sr) {
            return h.rightAnchored ? sr.getScaledWidth() + h.x - h.width : h.x;
        }

        float y1() { return h.y; }

        void moveTo(ScaledResolution sr, float x, float y) {
            h.x = Math.round(h.rightAnchored ? x + h.width - sr.getScaledWidth() : x);
            h.y = Math.round(y);
        }

        boolean covers(float mx, float my, ScaledResolution sr) {
            float x1 = x1(sr), y1 = y1();
            return mx >= x1 && mx <= x1 + width() && my >= y1 && my <= y1 + height();
        }
    }

    @Override
    public void initGui() {
        sr = new ScaledResolution(mc);
        elements.clear();
        Slaphax.getSlaphax().getModuleManager().getModules().stream()
                .sorted(Comparator.comparing(Module::getName))
                .forEach(m -> m.getHudElements().stream()
                        .filter(h -> m.isEnabled() && (h.active.getAsBoolean() || !h.visible))
                        .forEach(h -> elements.add(new Element(m, h))));

        snapOnScreenElements();
        listScroll = listScrollTarget = 0f;
    }

    private void snapOnScreenElements() {
        for (Element e : elements) {
            float x1 = e.x1(sr), y1 = e.y1();
            float clampedX = Math.max(-e.width() + 12, Math.min(width - 12, x1));
            float clampedY = MathUtils.clamp(y1, 0, height - 12);
            if (clampedX != x1 || clampedY != y1)
                e.moveTo(sr, clampedX, clampedY);
        }
    }

    private int shownCount() {
        int shown = 0;
        for (Element e : elements)
            if (e.h.visible)
                shown++;
        return shown;
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        sr = new ScaledResolution(mc);
        pollPanelDrag(mouseX, mouseY);
        pollDrag(mouseX, mouseY);
        FontRendererExtension<?> bodyFr = HudStyle.body();
        FontRendererExtension<?> labelFr = HudStyle.label();

        DrawUtils.drawRect(0, 0, width, height, M3.alpha(M3.scrim(), 115));

        drawGrid();

        float onePx = 1f / Math.max(1f, HudStyle.scaleFactor());
        int centerGridCol = M3.alpha(M3.outlineVariant(), 55);
        DrawUtils.drawRect(0, HudStyle.snap(height / 2f - onePx * 0.5f), width, HudStyle.snap(height / 2f + onePx * 0.5f), centerGridCol);
        DrawUtils.drawRect(HudStyle.snap(width / 2f - onePx * 0.5f), 0, HudStyle.snap(width / 2f + onePx * 0.5f), height, centerGridCol);

        if (bodyFr != null && labelFr != null) {
            listScroll += (listScrollTarget - listScroll) * 0.35f;
            hovered = elementAt(mouseX, mouseY);
            for (Element e : elements)
                drawElement(bodyFr, labelFr, e, mouseX, mouseY);
            drawGuides();

            // the panels step back whenever a box is under the cursor or being moved
            int panelAlpha = (dragging != null || hovered != null) ? 110 : 232;
            drawHeader(labelFr);
            drawList(labelFr, mouseX, mouseY, panelAlpha);
            drawFooter(labelFr, mouseX, mouseY, panelAlpha);
        }

        HudStyle.resetGl();
        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    /** Faint 25 unit grid, so spacing can be judged without snapping to an element. */
    private void drawGrid() {
        int col = M3.alpha(M3.outlineVariant(), 26);
        for (float x = GRID; x < width; x += GRID)
            DrawUtils.drawRect(HudStyle.snap(x), 0, HudStyle.snap(x + 1f), height, col);
        for (float y = GRID; y < height; y += GRID)
            DrawUtils.drawRect(0, HudStyle.snap(y), width, HudStyle.snap(y + 1f), col);
    }

    private void drawHeader(FontRendererExtension<?> labelFr) {
        String title = "HUD Editor";
        String count = shownCount() + "/" + elements.size() + " on";
        float padX = 7f;
        float iconW = M3Icons.font().getWidth(M3Icons.HUD) * 0.65f;
        float w = HudStyle.snap(iconW + 4f + labelFr.getWidth(title) + 7f + labelFr.getWidth(count) + padX * 2f);
        float h = 15f;
        float x = HudStyle.snap(width / 2f - w / 2f);
        float y = 5f;
        float cy = y + h / 2f;

        HudStyle.card(x, y, x + w, y + h, h / 2f, 228);
        M3Icons.drawCentered(M3Icons.HUD, x + padX + iconW / 2f, cy, M3.primary(), 0.65f);
        labelFr.drawString(title, x + padX + iconW + 4f, cy, M3.onSurface(), labelFr.CENTREY);
        labelFr.drawString(count, x + w - padX, cy, M3.onSurfaceVariant(), labelFr.CENTREX, labelFr.CENTREY);
        HudStyle.resetGl();
    }

    private void drawElement(FontRendererExtension<?> bodyFr, FontRendererExtension<?> labelFr,
                             Element e, int mouseX, int mouseY) {
        float x1 = HudStyle.snap(e.x1(sr));
        float y1 = HudStyle.snap(e.y1());
        float x2 = HudStyle.snap(x1 + e.width());
        float y2 = HudStyle.snap(y1 + e.height());
        boolean active = dragging == e;
        boolean isSelected = selected == e;
        boolean underMouse = hovered == e;
        boolean shown = e.h.visible;

        if (active || underMouse || isSelected) {
            int tint = active
                    ? M3.alpha(M3.primaryContainer(), 80)
                    : M3.alpha(M3.surfaceContainerHighest(), isSelected ? 70 : 50);
            DrawUtils.drawRoundedRect(x1, y1, x2, y2, HudStyle.RADIUS_COMPACT, tint);
        }

        int outlineCol;
        if (active)
            outlineCol = M3.primary();
        else if (isSelected)
            outlineCol = M3.alpha(M3.primary(), 215);
        else if (underMouse)
            outlineCol = M3.alpha(M3.primary(), 190);
        else
            outlineCol = M3.alpha(M3.outlineVariant(), shown ? 120 : 60);
        DrawUtils.drawRoundedOutline(x1, y1, x2, y2, HudStyle.RADIUS_COMPACT, active ? 1.5f : 1f, outlineCol);

        float cx = (x1 + x2) / 2f;
        float cy = (y1 + y2) / 2f;
        if (active || underMouse || isSelected) {
            String text = shown ? e.label : e.label + " · off";
            float pillH = 10f;
            float pillW = HudStyle.snap(labelFr.getWidth(text) + 8f);
            int pillBg = active ? M3.primaryContainer()
                    : (shown ? M3.alpha(M3.surfaceContainerHigh(), 240) : M3.alpha(M3.surfaceContainerHighest(), 210));
            int pillFg = active ? M3.onPrimaryContainer() : (shown ? M3.onSurface() : M3.onSurfaceVariant());
            DrawUtils.drawRoundedRect(cx - pillW / 2f, cy - pillH / 2f, cx + pillW / 2f, cy + pillH / 2f, pillH / 2f, pillBg);
            labelFr.drawString(text, cx, cy, pillFg, labelFr.CENTREX, labelFr.CENTREY);
        }

        if (active || isSelected) {
            String info = Math.round(x1) + ", " + Math.round(y1) + "  ·  " + e.owner;
            float cw = HudStyle.snap(bodyFr.getWidth(info) + 6f);
            float ch = 9f;
            float chipY = y2 + 3f + ch / 2f;
            DrawUtils.drawRoundedRect(cx - cw / 2f, chipY - ch / 2f, cx + cw / 2f, chipY + ch / 2f, ch / 2f,
                    M3.alpha(M3.surfaceContainerHigh(), 235));
            bodyFr.drawString(info, cx, chipY, M3.primary(), bodyFr.CENTREX, bodyFr.CENTREY);
        }
        HudStyle.resetGl();
    }

    private void drawGuides() {
        float onePx = 1f / Math.max(1f, HudStyle.scaleFactor());
        int guideCol = M3.alpha(M3.primary(), 210);
        for (float gx : activeGuidesX)
            DrawUtils.drawRect(HudStyle.snap(gx - onePx * 0.5f), 0, HudStyle.snap(gx + onePx * 0.5f), height, guideCol);
        for (float gy : activeGuidesY)
            DrawUtils.drawRect(0, HudStyle.snap(gy - onePx * 0.5f), width, HudStyle.snap(gy + onePx * 0.5f), guideCol);
    }

    /** Compact element list; folds to a single tab so the HUD it sits on stays reachable. */
    private float panelX() {
        return MathUtils.clamp(6f + panelOffsetX, 2f, Math.max(2f, width - LIST_W - 2f));
    }

    private float panelY() {
        return MathUtils.clamp(26f + panelOffsetY, 20f, Math.max(20f, height - 60f));
    }

    private void drawList(FontRendererExtension<?> labelFr, int mouseX, int mouseY, int alpha) {
        listX1 = panelX();
        listY1 = panelY();
        listX2 = listX1 + LIST_W;

        if (listCollapsed) {
            listY2 = listY1 + 13f;
            HudStyle.card(listX1, listY1, listX2, listY2, 6f, alpha);
            labelFr.drawString("ELEMENTS  " + shownCount() + "/" + elements.size(), listX1 + 7f,
                    (listY1 + listY2) / 2f, M3.onSurfaceVariant(), labelFr.CENTREY);
            return;
        }

        // only as tall as the rows need, so the panel stops covering HUD elements it does not list
        listY2 = Math.min(height - 26f, listY1 + 16f + elements.size() * ROW_H + 6f);
        if (listY2 - listY1 < 46f)
            return;

        HudStyle.card(listX1, listY1, listX2, listY2, HudStyle.RADIUS_CARD, alpha);
        boolean headerHover = MathUtils.inside(mouseX, mouseY, listX1, listY1, listX2, listY1 + 13f);
        labelFr.drawString("ELEMENTS  " + shownCount() + "/" + elements.size(), listX1 + 7f, listY1 + 6.5f,
                headerHover ? M3.onSurface() : M3.onSurfaceVariant(), labelFr.CENTREY);
        M3Icons.drawCentered(M3Icons.CHEVRON_RIGHT, listX2 - 8f, listY1 + 6.5f,
                headerHover ? M3.onSurface() : M3.onSurfaceVariant(), 0.6f);
        DrawUtils.drawRect(listX1 + 6f, HudStyle.snap(listY1 + 13f), listX2 - 6f, HudStyle.snap(listY1 + 14f),
                M3.alpha(M3.outlineVariant(), 110));

        float top = listY1 + 16f;
        float bottom = listY2 - 4f;
        float y = top - listScroll;
        for (Element e : elements) {
            if (y + ROW_H >= top && y <= bottom) {
                boolean rowHover = MathUtils.inside(mouseX, mouseY, listX1 + 3f, y, listX2 - 3f, y + ROW_H)
                        && mouseY > top && mouseY < bottom;
                boolean isSelected = selected == e;
                if (rowHover || isSelected)
                    DrawUtils.drawRoundedRect(listX1 + 3f, y + 0.5f, listX2 - 3f, y + ROW_H - 0.5f, 4f,
                            M3.alpha(isSelected ? M3.primaryContainer() : M3.surfaceContainerHighest(), isSelected ? 70 : 45));

                int fg = e.h.visible ? (rowHover || isSelected ? M3.onSurface() : M3.onSurfaceVariant())
                        : M3.alpha(M3.onSurfaceVariant(), 135);
                String label = e.label;
                while (labelFr.getWidth(label) > LIST_W - 40f && label.length() > 4)
                    label = label.substring(0, label.length() - 1);
                if (!label.equals(e.label))
                    label = label.substring(0, Math.max(3, label.length() - 1)) + "…";
                labelFr.drawString(label, listX1 + 8f, y + ROW_H / 2f, fg, labelFr.CENTREY);

                float swX2 = listX2 - 8f;
                float swX1 = swX2 - 17f;
                float swCy = y + ROW_H / 2f;
                int track = e.h.visible ? M3.primary() : M3.alpha(M3.outlineVariant(), 170);
                DrawUtils.drawRoundedRect(swX1, swCy - 3.5f, swX2, swCy + 3.5f, 3.5f, track);
                float knobCx = e.h.visible ? swX2 - 3.5f : swX1 + 3.5f;
                DrawUtils.drawRoundedRect(knobCx - 3f, swCy - 3f, knobCx + 3f, swCy + 3f, 3f,
                        e.h.visible ? M3.onPrimary() : M3.alpha(M3.surfaceContainerHigh(), 255));
            }
            y += ROW_H;
        }
        HudStyle.resetGl();
    }

    private float maxScroll() {
        float visible = (listY2 - listY1) - 20f;
        return Math.max(0f, elements.size() * ROW_H - visible);
    }

    private void drawFooter(FontRendererExtension<?> labelFr, int mouseX, int mouseY, int alpha) {
        float bh = 15f, gap = 5f;
        float bw = 74f;
        float totalW = bw * 4f + gap * 3f;
        float startX = HudStyle.snap(width / 2f - totalW / 2f);
        float y = HudStyle.snap(height - bh - 6f);

        backX1 = startX;
        backX2 = backX1 + bw;
        backY1 = y;
        backY2 = y + bh;

        hideAllX1 = backX2 + gap;
        hideAllX2 = hideAllX1 + bw;
        hideAllY1 = y;
        hideAllY2 = y + bh;

        resetX1 = hideAllX2 + gap;
        resetX2 = resetX1 + bw;
        resetY1 = y;
        resetY2 = y + bh;

        saveX1 = resetX2 + gap;
        saveX2 = saveX1 + bw;
        saveY1 = y;
        saveY2 = y + bh;

        boolean anyShown = shownCount() > 0;
        drawPillButton(labelFr, M3Icons.ARROW_BACK, "ClickGUI", backX1, backY1, backX2, backY2,
                inside(mouseX, mouseY, backX1, backY1, backX2, backY2), false, alpha);
        drawPillButton(labelFr, anyShown ? M3Icons.FOCUS : M3Icons.ONLINE,
                anyShown ? "Hide all" : "Show all", hideAllX1, hideAllY1, hideAllX2, hideAllY2,
                inside(mouseX, mouseY, hideAllX1, hideAllY1, hideAllX2, hideAllY2), false, alpha);
        drawPillButton(labelFr, M3Icons.RELOAD, "Reset", resetX1, resetY1, resetX2, resetY2,
                inside(mouseX, mouseY, resetX1, resetY1, resetX2, resetY2), false, alpha);
        drawPillButton(labelFr, M3Icons.CHECK, "Save", saveX1, saveY1, saveX2, saveY2,
                inside(mouseX, mouseY, saveX1, saveY1, saveX2, saveY2), true, alpha);
    }

    private void drawPillButton(FontRendererExtension<?> labelFr, String glyph, String text,
                                float x1, float y1, float x2, float y2, boolean hovered, boolean primary, int alpha) {
        float r = (y2 - y1) / 2f;
        int fill, fg, outline;
        if (primary) {
            fill = hovered ? M3.mix(M3.primary(), 0xFFFFFFFF, 0.12f) : M3.primary();
            fg = M3.onPrimary();
            outline = M3.alpha(M3.primary(), 220);
        } else {
            fill = hovered ? M3.surfaceContainerHighest() : M3.alpha(M3.surfaceContainerHigh(), 235);
            fg = hovered ? M3.onSurface() : M3.onSurfaceVariant();
            outline = M3.alpha(M3.outlineVariant(), hovered ? 180 : 120);
        }
        if (alpha < 200) {
            fill = M3.alpha(fill, Math.min(255, alpha + 20));
            outline = M3.alpha(outline, alpha);
        }
        DrawUtils.drawRoundedRect(x1, y1, x2, y2, r, fill);
        DrawUtils.drawRoundedOutline(x1, y1, x2, y2, r, 1f, outline);

        float cy = (y1 + y2) / 2f;
        float iconW = M3Icons.font().getWidth(glyph) * 0.7f;
        float textW = labelFr.getWidth(text);
        float groupW = iconW + 3f + textW;
        float start = x1 + (x2 - x1 - groupW) / 2f;
        M3Icons.drawCentered(glyph, start + iconW / 2f, cy, fg, 0.7f);
        labelFr.drawString(text, start + iconW + 3f, cy, fg, labelFr.CENTREY);
        HudStyle.resetGl();
    }

    private static boolean inside(float mx, float my, float x1, float y1, float x2, float y2) {
        return mx >= x1 && mx <= x2 && my >= y1 && my <= y2;
    }

    /** Topmost element under the cursor; boxes take priority over every panel. */
    private Element elementAt(int mouseX, int mouseY) {
        for (int i = elements.size() - 1; i >= 0; i--) {
            Element e = elements.get(i);
            if (e.covers(mouseX, mouseY, sr))
                return e;
        }
        return null;
    }

    private Element rowAt(int mouseX, int mouseY) {
        if (listCollapsed || !inside(mouseX, mouseY, listX1, listY1, listX2, listY2))
            return null;
        float top = listY1 + 16f;
        if (mouseY < top)
            return null;
        float y = top - listScroll;
        for (Element e : elements) {
            if (mouseY >= y && mouseY < y + ROW_H)
                return e;
            y += ROW_H;
        }
        return null;
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        super.mouseClicked(mouseX, mouseY, mouseButton);
        if (mouseButton != 0)
            return;

        // buttons first, then HUD boxes (they must stay grabbable even under the list), then list rows
        if (inside(mouseX, mouseY, backX1, backY1, backX2, backY2)) {
            SoundUtils.chordOpen();
            Slaphax.getSlaphax().getConfigManager().saveConfig();
            mc.displayGuiScreen(Slaphax.getSlaphax().getClickGuiScreen());
            return;
        }
        if (inside(mouseX, mouseY, hideAllX1, hideAllY1, hideAllX2, hideAllY2)) {
            SoundUtils.chordEnum();
            setAllVisible(shownCount() == 0);
            return;
        }
        if (inside(mouseX, mouseY, resetX1, resetY1, resetX2, resetY2)) {
            SoundUtils.chordEnum();
            elements.forEach(e -> e.h.reset());
            return;
        }
        if (inside(mouseX, mouseY, saveX1, saveY1, saveX2, saveY2)) {
            SoundUtils.chordOpen();
            Slaphax.getSlaphax().getConfigManager().saveConfig();
            mc.displayGuiScreen(null);
            return;
        }

        if (inside(mouseX, mouseY, listX1, listY1, listX2, listY1 + 13f)) {
            // header grabs the panel; a press that never moves still folds it
            panelDragging = true;
            panelMoved = false;
            panelGrabX = mouseX - listX1;
            panelGrabY = mouseY - listY1;
            return;
        }

        Element element = elementAt(mouseX, mouseY);
        if (element != null) {
            selected = element;
            dragging = element;
            dragOffsetX = (int) (mouseX - element.x1(sr));
            dragOffsetY = (int) (mouseY - element.y1());
            return;
        }

        Element row = rowAt(mouseX, mouseY);
        if (row != null) {
            SoundUtils.chordEnum();
            row.h.toggleVisible();
            selected = row;
        }
    }

    private void setAllVisible(boolean visible) {
        for (Element e : elements)
            e.h.setVisible(visible);
    }

    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int clickedMouseButton, long timeSinceLastClick) {
        super.mouseClickMove(mouseX, mouseY, clickedMouseButton, timeSinceLastClick);
        if (clickedMouseButton != 0)
            return;
        if (panelDragging)
            movePanel(mouseX, mouseY);
        else
            applyDrag(mouseX, mouseY);
    }

    /**
     * The drag itself runs off the frame loop: 1.8.9 only hands a screen the button press and the release,
     * so a held left button plus the live cursor position is what actually moves a box. This also ends the
     * drag when the button comes up somewhere the release event never reaches.
     */
    private void pollPanelDrag(int mouseX, int mouseY) {
        if (!panelDragging)
            return;
        if (!Mouse.isButtonDown(0)) {
            endPanelDrag();
            return;
        }
        movePanel(mouseX, mouseY);
    }

    private void movePanel(int mouseX, int mouseY) {
        float nx = mouseX - panelGrabX;
        float ny = mouseY - panelGrabY;
        if (Math.abs(nx - listX1) > 1.5f || Math.abs(ny - listY1) > 1.5f)
            panelMoved = true;
        panelOffsetX = MathUtils.clamp(nx, 2f, Math.max(2f, width - LIST_W - 2f)) - 6f;
        panelOffsetY = MathUtils.clamp(ny, 20f, Math.max(20f, height - 60f)) - 26f;
        listX1 = panelX();
        listY1 = panelY();
        listX2 = listX1 + LIST_W;
    }

    private void endPanelDrag() {
        if (!panelDragging)
            return;
        panelDragging = false;
        if (!panelMoved) {
            SoundUtils.tick();
            listCollapsed = !listCollapsed;
        }
    }

    private void pollDrag(int mouseX, int mouseY) {
        if (dragging == null)
            return;
        if (!Mouse.isButtonDown(0)) {
            dragging = null;
            activeGuidesX.clear();
            activeGuidesY.clear();
            return;
        }
        applyDrag(mouseX, mouseY);
    }

    private void applyDrag(int mouseX, int mouseY) {
        if (dragging == null)
            return;

        float targetX = mouseX - dragOffsetX;
        float targetY = mouseY - dragOffsetY;

        activeGuidesX.clear();
        activeGuidesY.clear();

        targetX = snapAxis(targetX, dragging.width(), candidateXs(dragging), activeGuidesX);
        targetY = snapAxis(targetY, dragging.height(), candidateYs(dragging), activeGuidesY);

        targetX = Math.max(-dragging.width() + 12, Math.min(width - 12, targetX));
        targetY = MathUtils.clamp(targetY, 0, height - 12);

        dragging.moveTo(sr, targetX, targetY);
    }

    private float snapAxis(float start, float size, List<Float> candidates, List<Float> guidesOut) {
        float best = start;
        float bestDelta = SNAP_DISTANCE + 1;
        float guide = Float.NaN;

        for (float candidate : candidates) {
            float[] anchors = {start, start + size / 2f, start + size};
            float[] offsets = {0, size / 2f, size};
            for (int i = 0; i < anchors.length; i++) {
                float delta = Math.abs(candidate - anchors[i]);
                if (delta < bestDelta) {
                    bestDelta = delta;
                    best = candidate - offsets[i];
                    guide = candidate;
                }
            }
        }

        if (!Float.isNaN(guide) && bestDelta <= SNAP_DISTANCE)
            guidesOut.add(guide);
        return bestDelta <= SNAP_DISTANCE ? best : start;
    }

    private List<Float> candidateXs(Element moving) {
        List<Float> list = new ArrayList<>();
        list.add(0f);
        list.add(width / 2f);
        list.add((float) width);
        for (Element e : elements) {
            if (e == moving)
                continue;
            float x1 = e.x1(sr);
            list.add(x1);
            list.add(x1 + e.width() / 2f);
            list.add(x1 + e.width());
        }
        return list;
    }

    private List<Float> candidateYs(Element moving) {
        List<Float> list = new ArrayList<>();
        list.add(0f);
        list.add(height / 2f);
        list.add((float) height);
        for (Element e : elements) {
            if (e == moving)
                continue;
            float y1 = e.y1();
            list.add(y1);
            list.add(y1 + e.height() / 2f);
            list.add(y1 + e.height());
        }
        return list;
    }

    @Override
    protected void mouseReleased(int mouseX, int mouseY, int state) {
        super.mouseReleased(mouseX, mouseY, state);
        dragging = null;
        endPanelDrag();
        activeGuidesX.clear();
        activeGuidesY.clear();
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int d = Mouse.getEventDWheel();
        if (d == 0 || listCollapsed)
            return;
        int mx = Mouse.getEventX() * width / Math.max(1, mc.displayWidth);
        int my = height - Mouse.getEventY() * height / Math.max(1, mc.displayHeight) - 1;
        if (inside(mx, my, listX1, listY1, listX2, listY2))
            listScrollTarget = MathUtils.clamp(listScrollTarget - Math.signum(d) * ROW_H * 2f, 0f, maxScroll());
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        if (keyCode == Keyboard.KEY_ESCAPE) {
            Slaphax.getSlaphax().getConfigManager().saveConfig();
            mc.displayGuiScreen(null);
            return;
        }
        if (keyCode == Keyboard.KEY_TAB) {
            SoundUtils.tick();
            listCollapsed = !listCollapsed;
            return;
        }
        if (selected != null) {
            int step = Keyboard.isKeyDown(Keyboard.KEY_LSHIFT) || Keyboard.isKeyDown(Keyboard.KEY_RSHIFT) ? 10 : 1;
            int dx = 0, dy = 0;
            if (keyCode == Keyboard.KEY_LEFT) dx = -step;
            else if (keyCode == Keyboard.KEY_RIGHT) dx = step;
            else if (keyCode == Keyboard.KEY_UP) dy = -step;
            else if (keyCode == Keyboard.KEY_DOWN) dy = step;
            if (dx != 0 || dy != 0) {
                float x = MathUtils.clamp(selected.x1(sr) + dx, -selected.width() + 12, width - 12);
                float y = MathUtils.clamp(selected.y1() + dy, 0, height - 12);
                selected.moveTo(sr, x, y);
                return;
            }
        }
        super.keyTyped(typedChar, keyCode);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }
}
