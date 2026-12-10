package slaphax.gui;

import slaphax.utils.java.ColorUtils;
import slaphax.utils.java.MathUtils;
import net.minecraft.client.Minecraft;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.Display;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.nio.IntBuffer;

import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL13.GL_TEXTURE0;
import static org.lwjgl.opengl.GL13.glActiveTexture;
import static org.lwjgl.opengl.GL12.GL_BGRA;
import static org.lwjgl.opengl.GL12.GL_UNSIGNED_INT_8_8_8_8_REV;

public final class SlaphaxSplash {

    private static final float FONT_BASE_SIZE = 32f;
    private static final int FIRST_CHAR = 32, LAST_CHAR = 126;

    /** GL_FRAMEBUFFER_BINDING, the same value for core and EXT framebuffers. */
    private static final int FRAMEBUFFER_BINDING = 0x8CA6;
    private static final long MIN_COVER_MS = 5000L, MAX_COVER_MS = 10000L, FADE_MS = 400L;

    private static boolean enabled;
    /** The splash has changed GL state that {@link #restoreGL()} still has to put back. */
    private static boolean glSaved;
    private static int savedProgram, savedFramebuffer;
    /**
     * When the screen is gone again: a random 5 to 10 seconds after it went up. If the launch itself runs longer than
     * that the screen has to stay up until the launch is done, so this only moves later, never earlier.
     */
    private static long showUntil;
    /** When the bar reaches 100% and the fade-out starts; the fade ends at {@link #showUntil}. */
    private static long fillEnd;
    private static boolean finishing;
    private static float goal, shown, fadeOut = 1f;
    /** The last launch stage's text; "Ready" only shows once the bar is actually full. */
    private static String stageMessage = "Starting";
    private static long startedAt;

    private static final int GLYPHS = LAST_CHAR - FIRST_CHAR + 1;

    /**
     * The font drawn into a texture at one exact pixel size. Each size the splash uses gets its own atlas, drawn 1:1 on
     * whole pixels, so the text is never scaled (scaling one 32pt atlas up and down is what made it blurry).
     */
    private static final class Atlas {
        int tex, w, h, lineH;
        final float[] u = new float[GLYPHS], v = new float[GLYPHS];
        final int[] adv = new int[GLYPHS], cellW = new int[GLYPHS];
    }

    private static final java.util.Map<Integer, Atlas> atlases = new java.util.HashMap<>();
    private static Font baseFont;
    /** Line height of the font per point of size, measured once; the wordmark is sized by its line height. */
    private static float lineRatio = 1.4f;

    private SlaphaxSplash() {}


    private static float[] bgTop = {0.043f, 0.043f, 0.063f}, bgBottom = {0.090f, 0.082f, 0.133f};
    private static float[] accent = {0.486f, 0.227f, 0.929f}, accentEnd = accent, ink = {1f, 1f, 1f};

    private static final Object[][] THEMES = {
            {"Slaphax", 0x82CAFF, 0x0A0A0A},
            {"Classic", 0xDD425E, 0x494949}, {"Void", 0x7C3AED, 0x1A1025}, {"Specter", 0x38BDF8, 0x0D1B2A},
            {"Ember", 0xEA580C, 0x1C1008}, {"Jade", 0x10B981, 0x081A12}, {"Obsidian", 0xE2E2E2, 0x0A0A0A},
            {"Sakura", 0xF472B6, 0x2D1520}, {"Toxin", 0x84CC16, 0x0C1200},
            {"Ocean", 0x3B82F6, 0x000000}
    };

    /** The menu style is chosen in the click GUI (Appearance > Menu Style); it is read from the config like the theme. Element 33 is the default. */
    private static boolean element;

    private static void loadTheme() {
        element = true;
        try (java.io.Reader r = new java.io.FileReader(new java.io.File(slaphax.utils.java.FileUtils.getSlaphaxFolderDirAsFile(), "clientConfig.json"))) {
            com.google.gson.JsonObject style = new com.google.gson.JsonParser().parse(r).getAsJsonObject().getAsJsonObject("GuiStyle");
            String chosen = style.has("screenStyle") ? style.get("screenStyle").getAsString() : style.get("loadingScreen").getAsString();
            element = !"Ocean".equals(chosen);          // anything but Ocean (including the old Toxic) is Element 33
        } catch (Throwable ignored) { }
        int main = 0x82CAFF, back = 0x0A0A0A;      // Slaphax, the default theme
        try (java.io.Reader r = new java.io.FileReader(new java.io.File(slaphax.utils.java.FileUtils.getSlaphaxFolderDirAsFile(), "clientConfig.json"))) {
            String name = new com.google.gson.JsonParser().parse(r).getAsJsonObject()
                    .getAsJsonObject("themeManager").get("currentTheme").getAsString();
            for (Object[] t : THEMES)
                if (t[0].equals(name) || (name.equals("Midnight") && t[0].equals("Ocean"))) {
                    main = (Integer) t[1];
                    back = (Integer) t[2];
                }
        } catch (Throwable ignored) {  }

        // the loading screen is black whichever theme is chosen: black backdrop, dim grey lattice, white text
        bgTop = new float[]{0f, 0f, 0f};
        bgBottom = new float[]{0f, 0f, 0f};
        accent = new float[]{0.26f, 0.26f, 0.26f};
        accentEnd = new float[]{0.08f, 0.08f, 0.08f};
        ink = new float[]{1f, 1f, 1f};
    }


    // ---- the Element 33 loading screen ------------------------------------------------------------
    // A crystal lattice igniting from the bottom up: hexagonal cells light row by row in the theme
    // colour, brightest at the growth front and cooling behind it. Sparks pop off the front, vapour
    // rises from the lit cells, and an electron circles the percentage on a thin orbit.

    private static final int E_PARTS = 110;
    private static final float[] epX = new float[E_PARTS], epY = new float[E_PARTS], epVX = new float[E_PARTS],
            epVY = new float[E_PARTS], epLife = new float[E_PARTS], epMax = new float[E_PARTS];
    private static final boolean[] epVapour = new boolean[E_PARTS];
    private static int epNext;

    private static float cellHash(int a, int b) {
        int n = a * 374761393 + b * 668265263;
        n = (n ^ (n >> 13)) * 1274126177;
        n ^= n >> 16;
        return (n & 0xFFFF) / 65535f;
    }

    private static void emitPart(float x, float y, float vx, float vy, float life, boolean vapour) {
        int i = epNext++ % E_PARTS;
        epX[i] = x;
        epY[i] = y;
        epVX[i] = vx;
        epVY[i] = vy;
        epLife[i] = epMax[i] = life;
        epVapour[i] = vapour;
    }

    /** One stepped line of small squares; call between glBegin(GL_QUADS) and glEnd. */
    private static void pixLine(float x0, float y0, float x1, float y1, float size) {
        float dx = x1 - x0, dy = y1 - y0;
        int steps = (int) Math.max(1, Math.max(Math.abs(dx), Math.abs(dy)) / (size * 1.5f));
        for (int i = 0; i <= steps; i++) {
            float k = i / (float) steps;
            float px = x0 + dx * k - size / 2f, py = y0 + dy * k - size / 2f;
            glVertex2f(px, py);
            glVertex2f(px + size, py);
            glVertex2f(px + size, py + size);
            glVertex2f(px, py + size);
        }
    }

    /** A flat-topped hexagon filled with horizontal runs, so the edge is stepped like pixel art. */
    private static void hexFill(float cx, float cy, float r, float rowStep) {
        float hh = r * 0.866f;
        for (float dy = -hh; dy < hh; dy += rowStep) {
            float mid = Math.abs(dy + rowStep / 2f);
            float half = r - mid / 1.732f;
            glVertex2f(cx - half, cy + dy);
            glVertex2f(cx + half, cy + dy);
            glVertex2f(cx + half, cy + dy + rowStep);
            glVertex2f(cx - half, cy + dy + rowStep);
        }
    }

    private static void drawElementLoad(int w, int h, float progress, float u, float t, float fade) {
        float R = 26f * u, colW = R * 1.5f, rowH = R * 1.732f;
        float level = Math.max(0f, Math.min(1f, progress));
        int cols = (int) (w / colW) + 3;
        int rows = (int) (h / rowH) + 3;
        float front = level * (rows + 2);                   // how many rows have lit, counting from the bottom
        float frontY = h - level * h * 0.985f;

        // the faint lattice, drifting slowly, over the whole screen
        float dx = (t * 6f * u) % (colW * 2f), dy = (t * 3f * u) % rowH;
        glBegin(GL_QUADS);
        glColor4f(accent[0], accent[1], accent[2], 0.075f * fade);
        for (int c = -2; c < cols; c++) {
            for (int r = -1; r < rows; r++) {
                float cx = c * colW - dx, cy = r * rowH - dy + ((c & 1) != 0 ? rowH / 2f : 0f);
                float hh = R * 0.866f;
                pixLine(cx - R / 2, cy - hh, cx + R / 2, cy - hh, 2f * u);
                pixLine(cx - R, cy, cx - R / 2, cy - hh, 2f * u);
                pixLine(cx + R, cy, cx + R / 2, cy - hh, 2f * u);
            }
        }
        glEnd();

        // the block holding the logo, percentage and status: cells behind it are dimmed so the text keeps its contrast
        float lhLogo = 110f * u;
        float tl = w / 2f - 250f * u - R, tr = w / 2f + 250f * u + R;
        float tt = h * 0.40f - lhLogo / 2f - R, tb = h * 0.40f + lhLogo / 2f + 130f * u + R;

        // the lit cells: dim and dark behind the front, bright and saturated at it
        glBegin(GL_QUADS);
        for (int c = 0; c < cols; c++) {
            for (int r = 0; r < rows; r++) {
                float jitter = (cellHash(c, r) - 0.5f) * 1.6f;          // a ragged front, like crystal growth
                float rr = r + ((c & 1) != 0 ? 0.5f : 0f) + jitter;
                float age = front - rr;
                if (age <= 0f) continue;
                float cx = c * colW + R * 0.2f, cy = h - (r * rowH + ((c & 1) != 0 ? rowH / 2f : 0f)) + rowH * 0.1f;
                float heat = (float) Math.exp(-age / 1.7f);              // 1 at the front, fading behind
                float grow = Math.min(1f, age * 1.4f);
                float a = (0.07f + 0.58f * heat) * fade;
                if (cx > tl && cx < tr && cy > tt && cy < tb) a *= 0.2f;
                float mixK = heat;
                glColor4f(accent[0] + (accentEnd[0] - accent[0]) * mixK,
                        accent[1] + (accentEnd[1] - accent[1]) * mixK,
                        accent[2] + (accentEnd[2] - accent[2]) * mixK, a);
                hexFill(cx, cy, R * 0.9f * grow, 3f * u);
            }
        }
        glEnd();

        // the growth front: a soft band of light with a thin bright line in the middle
        if (level > 0.002f && level < 0.999f) {
            glBegin(GL_QUADS);
            glColor4f(accentEnd[0], accentEnd[1], accentEnd[2], 0f);
            glVertex2f(0, frontY - 26f * u);
            glVertex2f(w, frontY - 26f * u);
            glColor4f(accentEnd[0], accentEnd[1], accentEnd[2], 0.26f * fade);
            glVertex2f(w, frontY);
            glVertex2f(0, frontY);
            glColor4f(accentEnd[0], accentEnd[1], accentEnd[2], 0.26f * fade);
            glVertex2f(0, frontY);
            glVertex2f(w, frontY);
            glColor4f(accentEnd[0], accentEnd[1], accentEnd[2], 0f);
            glVertex2f(w, frontY + 22f * u);
            glVertex2f(0, frontY + 22f * u);
            glEnd();
            // the line is cut into dashes that flicker, so it reads as crystal edges, not a ruler
            glBegin(GL_QUADS);
            for (int c = 0; c < cols; c++) {
                float flick = 0.45f + 0.55f * cellHash(c, (int) (t * 7f));
                glColor4f(1f, 1f, 1f, 0.55f * flick * fade);
                float x = c * colW - 4f;
                glVertex2f(x, frontY - 1.2f * u);
                glVertex2f(x + colW * 0.8f, frontY - 1.2f * u);
                glVertex2f(x + colW * 0.8f, frontY + 1.2f * u);
                glVertex2f(x, frontY + 1.2f * u);
            }
            glEnd();

            // sparks pop off the front, vapour rises from the lit cells
            for (int k = 0; k < 2; k++)
                emitPart((float) (Math.random() * w), frontY, (float) (Math.random() - 0.5) * 50f * u,
                        -(40f + (float) Math.random() * 80f) * u, 0.7f + (float) Math.random() * 0.6f, false);
            if (Math.random() < 0.7)
                emitPart((float) (Math.random() * w), frontY + (float) Math.random() * (h - frontY),
                        (float) (Math.random() - 0.5) * 8f * u, -(16f + (float) Math.random() * 14f) * u,
                        2f + (float) Math.random() * 1.8f, true);
        }

        glBegin(GL_QUADS);
        for (int i = 0; i < E_PARTS; i++) {
            if (epLife[i] <= 0f) continue;
            epLife[i] -= 0.016f;
            epX[i] += epVX[i] * 0.016f;
            epY[i] += epVY[i] * 0.016f;
            if (!epVapour[i]) epVY[i] += 70f * u * 0.016f;
            float k = Math.max(0f, epLife[i] / epMax[i]);
            float s = (epVapour[i] ? 4.5f + (1f - k) * 6f : 2.2f) * u;
            if (epVapour[i]) glColor4f(accentEnd[0], accentEnd[1], accentEnd[2], k * 0.16f * fade);
            else glColor4f(1f, 1f, 1f, k * 0.95f * fade);
            glVertex2f(epX[i], epY[i]);
            glVertex2f(epX[i] + s, epY[i]);
            glVertex2f(epX[i] + s, epY[i] + s);
            glVertex2f(epX[i], epY[i] + s);
        }
        glEnd();
    }

    /** A thin orbit around the percentage with one electron and a short fading trail. */
    private static void drawOrbitRing(float cx, float cy, float rx, float ry, float u, float t, float fade) {
        glBegin(GL_QUADS);
        glColor4f(ink[0], ink[1], ink[2], 0.30f * fade);
        int dots = 84;
        for (int i = 0; i < dots; i++) {
            double a = i * Math.PI * 2 / dots;
            float x = cx + (float) Math.cos(a) * rx - u, y = cy + (float) Math.sin(a) * ry - u;
            glVertex2f(x, y);
            glVertex2f(x + 2f * u, y);
            glVertex2f(x + 2f * u, y + 2f * u);
            glVertex2f(x, y + 2f * u);
        }
        glEnd();
        glBegin(GL_QUADS);
        for (int k = 7; k >= 0; k--) {
            double a = t * 2.2 - k * 0.11;
            float s = (k == 0 ? 6f : 4.2f - k * 0.3f) * u;
            float x = cx + (float) Math.cos(a) * rx - s / 2f, y = cy + (float) Math.sin(a) * ry - s / 2f;
            glColor4f(accentEnd[0], accentEnd[1], accentEnd[2], (k == 0 ? 1f : 0.55f - k * 0.06f) * fade);
            glVertex2f(x, y);
            glVertex2f(x + s, y);
            glVertex2f(x + s, y + s);
            glVertex2f(x, y + s);
        }
        glEnd();
    }
    private static float[] rgb(int c) {
        return new float[]{(c >> 16 & 0xFF) / 255f, (c >> 8 & 0xFF) / 255f, (c & 0xFF) / 255f};
    }

    private static float[] mix(float[] a, float[] b, float t) {
        return new float[]{a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t};
    }

    private static float luminance(int c) {
        return ColorUtils.luminance(c);
    }

    /**
     * Sets the launch stage ({@code fraction} is how far the launch has got, 0 to 1) and the line under the bar, then draws
     * for a moment. The bar itself is paced by the clock so it fills over the whole 5 to 10 seconds, and never runs ahead of
     * the stage. Runs on the game thread between the stages of the launch, which owns the window's OpenGL context.
     */
    public static void progress(float fraction, String text) {
        goal = fraction;
        if (!"Ready".equals(text))
            stageMessage = text;
        if (!enabled)
            return;
        long end = System.currentTimeMillis() + 300;
        while (System.currentTimeMillis() < end)
            frame();
    }

    public static void start() {
        if (enabled)
            return;
        try {
            loadTheme();
            // everything the splash touches in GL is put back by restoreGL, so the game's cached state stays true
            saveGL();
            setGL();
            buildFont();
            startedAt = System.currentTimeMillis();
            // the screen stays up for a random 5 to 10 seconds, whatever the game is doing behind it
            showUntil = startedAt + MIN_COVER_MS + (long) (Math.random() * (MAX_COVER_MS - MIN_COVER_MS));
            fillEnd = showUntil - FADE_MS;
            finishing = false;
            goal = 0.02f;
            shown = 0f;
            fadeOut = 1f;
            stageMessage = "Starting";
            java.util.Arrays.fill(epLife, 0f);
            enabled = true;
            // the first frame goes up at once, so the screen is branded before the slow stages below start
            frame();
        } catch (Throwable t) {
            t.printStackTrace();
            enabled = false;
            freeFonts();
            restoreGL();
        }
    }

    /**
     * Holds the screen until the random 5 to 10 seconds are over (the bar fills and the screen fades out inside that time),
     * then frees its textures and hands the window back to the game. If the launch took longer than that, it only adds a
     * short fill and fade.
     */
    public static void finish() {
        if (!enabled)
            return;
        goal = 1f;
        long now = System.currentTimeMillis();
        // late: leave a moment for the bar to fill, then fade
        fillEnd = Math.max(fillEnd, now + 300L);
        showUntil = fillEnd + FADE_MS;
        finishing = true;
        while (System.currentTimeMillis() < showUntil)
            frame();
        enabled = false;
        try {
            freeFonts();
        } finally {
            restoreGL();
        }
    }

    /** Draws the loading screen for {@code ms} milliseconds, for the slow stretches between the launch stages. */
    public static void pump(int ms) {
        if (!enabled)
            return;
        long end = System.currentTimeMillis() + ms;
        while (System.currentTimeMillis() < end)
            frame();
    }

    private static void frame() {
        long now = System.currentTimeMillis();
        // the bar follows the clock towards the end of the interval, but never gets ahead of the launch stage
        float byClock = Math.max(0f, Math.min(1f, (now - startedAt) / (float) Math.max(1L, fillEnd - startedAt)));
        float target = Math.min(Math.min(1f, goal), byClock);
        shown += (target - shown) * 0.25f;
        if (target >= 1f && shown > 0.995f)
            shown = 1f;
        // the fade-out is the last FADE_MS of the interval; before that the screen is fully there
        fadeOut = finishing ? Math.max(0f, Math.min(1f, (showUntil - now) / (float) FADE_MS)) : 1f;
        float fade = Math.min(1f, (now - startedAt) / 600f) * fadeOut;
        String text = goal >= 1f && shown >= 0.98f ? "Ready" : stageMessage;
        draw(Display.getWidth(), Display.getHeight(), shown, text, fade);
        Display.update();
        Display.sync(60);
    }

    private static void draw(int w, int h, float progress, String status, float fade) {
        // the game draws with several texture units and its own blend/alpha state; the splash draws on unit 0 only
        org.lwjgl.opengl.GL13.glActiveTexture(org.lwjgl.opengl.GL13.GL_TEXTURE0);
        bindScreen();
        // anything that would clip, hide or tint the full-window quads
        glDisable(GL_SCISSOR_TEST);
        glDisable(GL_STENCIL_TEST);
        glDisable(GL_CULL_FACE);
        glDisable(GL_FOG);
        glColorMask(true, true, true, true);
        glShadeModel(GL_SMOOTH);
        glDisable(GL_ALPHA_TEST);
        glDisable(GL_LIGHTING);
        glDisable(GL_DEPTH_TEST);
        glEnable(GL_BLEND);
        glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
        glTexEnvi(GL_TEXTURE_ENV, GL_TEXTURE_ENV_MODE, GL_MODULATE);
        glClear(GL_COLOR_BUFFER_BIT);
        glViewport(0, 0, w, h);
        glMatrixMode(GL_PROJECTION);
        glLoadIdentity();
        glOrtho(0, w, h, 0, -1, 1);
        glMatrixMode(GL_MODELVIEW);
        glLoadIdentity();
        glDisable(GL_TEXTURE_2D);

        glBegin(GL_QUADS);
        glColor3f(bgTop[0], bgTop[1], bgTop[2]);
        glVertex2f(0, 0);
        glVertex2f(w, 0);
        glColor3f(bgBottom[0], bgBottom[1], bgBottom[2]);
        glVertex2f(w, h);
        glVertex2f(0, h);
        glEnd();

        float u = Math.max(0.5f, h / 720f);
        float cx = w / 2f;
        float cy = h * 0.40f;
        float t = (System.currentTimeMillis() % 100000L) / 1000f;

        if (element) drawElementLoad(w, h, progress, u, t, fade);
        else drawOcean(w, h, progress, u, t, fade);

        float lw = 420f * u, lh = 110f * u;
        String brand = "SLAPHAX";
        float brandSize = lh / lineRatio;
        // the wordmark rides a wave, each letter a little behind the one before it, so it undulates like a worm
        float wormAmp = 9f * u;
        float wormPhase = 0.9f;
        float wormSpeed = 3.4f;
        glColor4f(ink[0], ink[1], ink[2], fade);
        Atlas brandAtlas = atlas(brandSize);
        float letterX = Math.round(cx - textWidth(brand, brandSize) / 2f);
        float letterY = cy - lh / 2f;
        for (int i = 0; i < brand.length(); i++) {
            int g = index(brand.charAt(i));
            float bob = (float) Math.sin(t * wormSpeed - i * wormPhase) * wormAmp;
            drawGlyph(brandAtlas, g, letterX, letterY + bob);
            letterX += brandAtlas.adv[g];
        }

        float bw = 460f * u;
        String pct = Math.round(progress * 100) + "%";
        float pctSize = 44f * u;
        glColor4f(ink[0], ink[1], ink[2], 0.95f * fade);
        drawText(pct, cx - textWidth(pct, pctSize) / 2f, cy + lh / 2 + 26f * u, pctSize);
        float textSize = 22f * u;
        String shown = fit(status, bw, textSize);
        glColor4f(ink[0], ink[1], ink[2], 0.7f * fade);
        drawText(shown, cx - textWidth(shown, textSize) / 2f, cy + lh / 2 + 26f * u + pctSize + 8f * u, textSize);
        if (element) {
            float ringRx = Math.max(textWidth(pct, pctSize) / 2f + 28f * u, 50f * u);
            drawOrbitRing(cx, cy + lh / 2 + 26f * u + pctSize * 0.5f, ringRx, pctSize * 0.62f, u, t, fade);
        }

        glColor4f(1f, 1f, 1f, 1f);
    }



    private static final int BUBBLES = 56;
    private static float[] bubX, bubY, bubV, bubP, bubS;

    private static void initBubbles(int w, int h) {
        java.util.Random r = new java.util.Random(11);
        bubX = new float[BUBBLES];
        bubY = new float[BUBBLES];
        bubV = new float[BUBBLES];
        bubP = new float[BUBBLES];
        bubS = new float[BUBBLES];
        for (int i = 0; i < BUBBLES; i++) {
            bubX[i] = r.nextFloat() * w;
            bubY[i] = r.nextFloat() * h;
            bubV[i] = 20 + r.nextFloat() * 50;
            bubP[i] = r.nextFloat() * 6.28f;
            bubS[i] = 2 + r.nextInt(3);
        }
    }

    private static float waveY(float x, float surface, float amp, float wavelength, float speed, float t, float phase) {
        double k = Math.PI * 2 / wavelength;
        return surface + (float) (Math.sin(x * k + t * speed + phase) * amp + Math.sin(x * k * 1.9 - t * speed * 0.8 + phase * 1.7) * amp * 0.35);
    }

    private static void drawOcean(int w, int h, float progress, float u, float t, float fade) {
        if (bubX == null) initBubbles(w, h);
        float level = MathUtils.clamp01(progress);
        if (level <= 0.001f) return;
        float surface = h * (1f - level * 0.985f);
        float swell = Math.min(1f, level * 12f);

        float[] deep = mix(accent, new float[]{0f, 0f, 0f}, 0.6f);
        float[] light = mix(accent, new float[]{1f, 1f, 1f}, 0.3f);
        float[][] top = {mix(accent, deep, 0.3f), accent, light};
        float[] lift = {38f * u, 18f * u, 0f};
        float[] amps = {14f * u, 18f * u, 14f * u};
        float[] lens = {640f * u, 440f * u, 300f * u};
        float[] speeds = {-0.7f, 1.0f, -1.4f};
        float[] aTop = {0.22f, 0.32f, 0.42f};
        float[] aBot = {0.45f, 0.58f, 0.70f};
        int step = 2;
        for (int layer = 0; layer < 3; layer++) {
            float s = surface - lift[layer];
            float amp = amps[layer] * swell;
            float[] c1 = top[layer];
            float[] c2 = mix(c1, deep, 0.75f);
            glBegin(GL_QUADS);
            for (float x = 0; x < w; x += step) {
                float y1 = Math.min(h, waveY(x, s, amp, lens[layer], speeds[layer], t, layer * 1.9f));
                float y2 = Math.min(h, waveY(x + step, s, amp, lens[layer], speeds[layer], t, layer * 1.9f));
                glColor4f(c1[0], c1[1], c1[2], aTop[layer] * fade);
                glVertex2f(x, y1);
                glVertex2f(x + step, y2);
                glColor4f(c2[0], c2[1], c2[2], aBot[layer] * fade);
                glVertex2f(x + step, h);
                glVertex2f(x, h);
            }
            glEnd();
        }

        float amp = amps[2] * swell;
        glBegin(GL_QUADS);
        for (float x = 0; x < w; x += step) {
            float y1 = waveY(x, surface, amp, lens[2], speeds[2], t, 3.8f);
            float y2 = waveY(x + step, surface, amp, lens[2], speeds[2], t, 3.8f);
            glColor4f(1f, 1f, 1f, 0f);
            glVertex2f(x, y1 - 11f * u);
            glVertex2f(x + step, y2 - 11f * u);
            glColor4f(1f, 1f, 1f, 0.22f * fade);
            glVertex2f(x + step, y2);
            glVertex2f(x, y1);
        }
        glEnd();
        glBegin(GL_QUADS);
        glColor4f(1f, 1f, 1f, 0.55f * fade);
        for (float x = 0; x < w; x += step) {
            float y1 = waveY(x, surface, amp, lens[2], speeds[2], t, 3.8f);
            float y2 = waveY(x + step, surface, amp, lens[2], speeds[2], t, 3.8f);
            glVertex2f(x, y1 - 0.8f * u);
            glVertex2f(x + step, y2 - 0.8f * u);
            glVertex2f(x + step, y2 + 0.8f * u);
            glVertex2f(x, y1 + 0.8f * u);
        }
        glEnd();

        glBegin(GL_QUADS);
        for (int i = 0; i < BUBBLES; i++) {
            bubY[i] -= bubV[i] * 0.016f * u;
            float x = bubX[i] + (float) Math.sin(t * 1.4f + bubP[i]) * 8f * u;
            float wy = waveY(x, surface, amps[2] * swell, lens[2], speeds[2], t, 3.8f);
            if (bubY[i] < wy) {
                bubY[i] = h + 4;
                bubX[i] = (float) (Math.random() * w);
            }
            if (bubY[i] > h) continue;
            float s = bubS[i] * u;
            glColor4f(1f, 1f, 1f, 0.28f * fade);
            glVertex2f(x, bubY[i]);
            glVertex2f(x + s, bubY[i]);
            glVertex2f(x + s, bubY[i] + s);
            glVertex2f(x, bubY[i] + s);
        }
        glEnd();
    }

    private static void rect(float x, float y, float w, float h) {
        glBegin(GL_QUADS);
        glVertex2f(x, y);
        glVertex2f(x + w, y);
        glVertex2f(x + w, y + h);
        glVertex2f(x, y + h);
        glEnd();
    }

    private static void quad(float x, float y, float w, float h, float u0, float v0, float u1, float v1) {
        glBegin(GL_QUADS);
        glTexCoord2f(u0, v0);
        glVertex2f(x, y);
        glTexCoord2f(u1, v0);
        glVertex2f(x + w, y);
        glTexCoord2f(u1, v1);
        glVertex2f(x + w, y + h);
        glTexCoord2f(u0, v1);
        glVertex2f(x, y + h);
        glEnd();
    }


    private static int index(char c) {
        return (c < FIRST_CHAR || c > LAST_CHAR ? '?' : c) - FIRST_CHAR;
    }

    private static Atlas atlas(float size) {
        int px = Math.max(8, Math.round(size));
        Atlas a = atlases.get(px);
        if (a == null) {
            a = buildAtlas(px);
            atlases.put(px, a);
        }
        return a;
    }

    private static float textWidth(String s, float size) {
        Atlas a = atlas(size);
        int width = 0;
        for (int i = 0; i < s.length(); i++) width += a.adv[index(s.charAt(i))];
        return width;
    }

    private static String fit(String s, float maxWidth, float size) {
        if (textWidth(s, size) <= maxWidth) return s;
        while (s.length() > 1 && textWidth(s + "...", size) > maxWidth) s = s.substring(0, s.length() - 1);
        return s + "...";
    }

    private static void drawText(String s, float x, float y, float size) {
        Atlas a = atlas(size);
        x = Math.round(x);
        for (int i = 0; i < s.length(); i++) {
            int g = index(s.charAt(i));
            drawGlyph(a, g, x, y);
            x += a.adv[g];
        }
    }

    /** One letter of the atlas, on whole pixels and unscaled; drawn on its own so the wordmark can move letter by letter. */
    private static void drawGlyph(Atlas a, int g, float x, float y) {
        float u0 = a.u[g] / a.w, v0 = a.v[g] / a.h;
        glEnable(GL_TEXTURE_2D);
        glBindTexture(GL_TEXTURE_2D, a.tex);
        // the glyph sits 2px into its cell, so the cell starts 2px left of where the letter should
        quad(Math.round(x) - 2, Math.round(y), a.cellW[g], a.lineH, u0, v0, u0 + (float) a.cellW[g] / a.w, v0 + (float) a.lineH / a.h);
        glDisable(GL_TEXTURE_2D);
    }

    /** Loads the font and measures it; the atlases themselves are built per size, when a size is first drawn. */
    private static void buildFont() {
        try (InputStream in = SlaphaxSplash.class.getResourceAsStream("/assets/slaphax/comfortaa.ttf")) {
            baseFont = Font.createFont(Font.TRUETYPE_FONT, in);
            Graphics2D pg = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB).createGraphics();
            pg.setFont(baseFont.deriveFont(Font.PLAIN, FONT_BASE_SIZE));
            lineRatio = (pg.getFontMetrics().getHeight() + 2) / FONT_BASE_SIZE;
            pg.dispose();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private static Atlas buildAtlas(int px) {
        Font font = baseFont.deriveFont(Font.PLAIN, (float) px);
        // the same hints for measuring and drawing, so the advances match the pixels
        BufferedImage probe = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        Graphics2D pg = probe.createGraphics();
        pg.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        pg.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        pg.setFont(font);
        FontMetrics fm = pg.getFontMetrics();
        Atlas a = new Atlas();
        a.lineH = fm.getHeight() + 2;
        int pad = 2, atlasW = px > 40 ? 2048 : 1024, x = pad, y = pad;
        for (int i = 0; i < GLYPHS; i++) {
            char c = (char) (FIRST_CHAR + i);
            a.adv[i] = fm.charWidth(c);
            a.cellW[i] = a.adv[i] + 4;
            if (x + a.cellW[i] + pad > atlasW) {
                x = pad;
                y += a.lineH + pad;
            }
            a.u[i] = x;
            a.v[i] = y;
            x += a.cellW[i] + pad;
        }
        pg.dispose();

        a.w = atlasW;
        a.h = y + a.lineH + pad;
        BufferedImage img = new BufferedImage(a.w, a.h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        g.setFont(font);
        g.setColor(Color.WHITE);
        for (int i = 0; i < GLYPHS; i++)
            g.drawString(String.valueOf((char) (FIRST_CHAR + i)), a.u[i] + 2, a.v[i] + fm.getAscent() + 1);
        g.dispose();
        a.tex = upload(img);
        return a;
    }

    private static void freeFonts() {
        for (Atlas a : atlases.values())
            glDeleteTextures(a.tex);
        atlases.clear();
    }

    private static int upload(BufferedImage img) {
        int w = img.getWidth(), h = img.getHeight();
        int[] argb = img.getRGB(0, 0, w, h, null, 0, w);
        // RGBA bytes, the form every driver takes: the packed-int path came out blank on this machine
        java.nio.ByteBuffer buf = BufferUtils.createByteBuffer(w * h * 4);
        for (int p : argb) {
            buf.put((byte) (p >> 16));
            buf.put((byte) (p >> 8));
            buf.put((byte) p);
            buf.put((byte) (p >> 24));
        }
        buf.flip();
        int id;
        synchronized (SlaphaxSplash.class) {
            id = glGenTextures();
            glBindTexture(GL_TEXTURE_2D, id);
        }
        // drawn 1:1 on whole pixels, so filtering only has to smooth the glyph edges the font already antialiased
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glPixelStorei(GL_UNPACK_ALIGNMENT, 1);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA, w, h, 0, GL_RGBA, GL_UNSIGNED_BYTE, buf);
        glBindTexture(GL_TEXTURE_2D, 0);
        return id;
    }

    private static void setGL() {
        glClearColor(bgTop[0], bgTop[1], bgTop[2], 1f);
        glDisable(GL_LIGHTING);
        glDisable(GL_DEPTH_TEST);
        // the game leaves alpha test and its own texture combine mode behind; text would come out invisible
        glDisable(GL_ALPHA_TEST);
        glTexEnvi(GL_TEXTURE_ENV, GL_TEXTURE_ENV_MODE, GL_MODULATE);
        glEnable(GL_BLEND);
        glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
    }

    /**
     * Remembers the game's GL state before the splash changes any of it. The game's GlStateManager keeps its own copy of
     * what it last set and skips calls that look redundant, so a splash that leaves blending on, texturing off or the
     * wrong texture bound makes the game draw wrongly (or not at all) once it takes over again.
     */
    private static void saveGL() {
        glPushAttrib(GL_ALL_ATTRIB_BITS);
        glMatrixMode(GL_PROJECTION);
        glPushMatrix();
        glMatrixMode(GL_MODELVIEW);
        glPushMatrix();
        glSaved = true;
        try {
            savedProgram = glGetInteger(org.lwjgl.opengl.GL20.GL_CURRENT_PROGRAM);
            org.lwjgl.opengl.ContextCapabilities caps = org.lwjgl.opengl.GLContext.getCapabilities();
            if (caps.OpenGL30 || caps.GL_EXT_framebuffer_object)
                savedFramebuffer = glGetInteger(FRAMEBUFFER_BINDING);
        } catch (Throwable ignored) { }
    }

    /** The window itself as the render target, with no shader program: the splash is drawn straight to the screen. */
    private static void bindScreen() {
        try {
            org.lwjgl.opengl.ContextCapabilities caps = org.lwjgl.opengl.GLContext.getCapabilities();
            if (caps.OpenGL30)
                org.lwjgl.opengl.GL30.glBindFramebuffer(org.lwjgl.opengl.GL30.GL_FRAMEBUFFER, 0);
            else if (caps.GL_EXT_framebuffer_object)
                org.lwjgl.opengl.EXTFramebufferObject.glBindFramebufferEXT(org.lwjgl.opengl.EXTFramebufferObject.GL_FRAMEBUFFER_EXT, 0);
            if (caps.OpenGL20)
                org.lwjgl.opengl.GL20.glUseProgram(0);
        } catch (Throwable ignored) { }
    }

    /** Gives the game back exactly the GL state it had when the splash went up. */
    private static void restoreGL() {
        if (!glSaved)
            return;
        glSaved = false;
        try {
            org.lwjgl.opengl.ContextCapabilities caps = org.lwjgl.opengl.GLContext.getCapabilities();
            if (caps.OpenGL30)
                org.lwjgl.opengl.GL30.glBindFramebuffer(org.lwjgl.opengl.GL30.GL_FRAMEBUFFER, savedFramebuffer);
            else if (caps.GL_EXT_framebuffer_object)
                org.lwjgl.opengl.EXTFramebufferObject.glBindFramebufferEXT(org.lwjgl.opengl.EXTFramebufferObject.GL_FRAMEBUFFER_EXT, savedFramebuffer);
            if (caps.OpenGL20)
                org.lwjgl.opengl.GL20.glUseProgram(savedProgram);
        } catch (Throwable ignored) { }
        glActiveTexture(GL_TEXTURE0);
        glMatrixMode(GL_MODELVIEW);
        glPopMatrix();
        glMatrixMode(GL_PROJECTION);
        glPopMatrix();
        // last: this also restores the matrix mode, viewport, enables, blend, texture bindings, colour and clear colour
        glPopAttrib();
    }
}
