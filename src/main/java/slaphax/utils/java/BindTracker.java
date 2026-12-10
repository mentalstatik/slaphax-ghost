package slaphax.utils.java;

import org.lwjgl.input.Keyboard;

/**
 * Remembers, per key, whether it is already down, so a bind fires exactly once per physical press however many other
 * keys are held at the same time.
 * <p>
 * A press can be noticed from two places: the game's own keyboard event queue (which never loses a short tap, but only
 * delivers events while no screen is open) and a poll of {@code Keyboard.isKeyDown} for every bound key (which sees a key
 * the event path missed, but can miss a tap shorter than one poll). Both report here; whichever sees the press first gets
 * {@code true} back and fires the bind, the other sees the key already down and does nothing. Nothing in here depends on
 * which other keys are down, which key was pressed last, or on any single "last key" value.
 */
public final class BindTracker {

    private static final boolean[] down = new boolean[Keyboard.KEYBOARD_SIZE];

    private BindTracker() {}

    /**
     * Records that {@code key} is now down ({@code pressed}) or up.
     *
     * @return true exactly when this is a new press: the key was not already known to be down
     */
    public static boolean update(int key, boolean pressed) {
        if (key <= 0 || key >= down.length)
            return false;
        boolean fresh = pressed && !down[key];
        down[key] = pressed;
        return fresh;
    }

    /**
     * Reads the real state of every key. For when the event path is not running (a screen is open, the window lost focus):
     * a release it never saw would otherwise leave a key marked as down, and its next quick tap would be taken for a repeat.
     */
    public static void sync() {
        try {
            for (int key = 1; key < down.length; key++)
                down[key] = Keyboard.isKeyDown(key);
        } catch (IllegalStateException e) {
            clear();
        }
    }

    /** Forgets every key, so the next press of each counts as new (for when the keyboard state can no longer be trusted). */
    public static void clear() {
        java.util.Arrays.fill(down, false);
    }
}
