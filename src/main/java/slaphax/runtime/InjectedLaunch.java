package slaphax.runtime;

import slaphax.gui.SlaphaxSplash;
import slaphax.gui.click.GuiStyle;
import slaphax.module.CustomMenu;
import slaphax.main.Slaphax;
import slaphax.utils.render.capture.SilentView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.audio.SoundHandler;
import net.minecraft.client.resources.FileResourcePack;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.client.resources.IResourcePack;
import net.minecraft.client.resources.SimpleReloadableResourceManager;

import java.io.File;
import java.lang.reflect.Field;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Starts the client inside a game that is already running (Forge, vanilla or Lunar Client), for the injector
 * (slaphax.inject.Agent): the client's assets become a resource pack, the client is created and initialised, and then
 * the agent hooks the Minecraft classes. All of it runs on the
 * game thread, between frames.
 */
public final class InjectedLaunch {

    private static final String[] HOOK_CLASSES = {
            "slaphax.runtime.hooks.MinecraftHooks", "slaphax.runtime.hooks.PlayerHooks",
            "slaphax.runtime.hooks.EntityHooks", "slaphax.runtime.hooks.RenderHooks",
            "slaphax.runtime.hooks.GuiHooks", "slaphax.runtime.hooks.MiscHooks"
    };

    private static boolean injected;
    /** Modules that were on when the client was uninjected, so they come back on by themselves when it returns. */
    private static final java.util.List<slaphax.module.Module> wasEnabled = new java.util.ArrayList<>();
    private static Function<String, byte[]> classBytes;
    private static Function<String, byte[]> recorded;

    private InjectedLaunch() {}

    /**
     * The class file of a Minecraft class as the game defined it, when the class loader has none to read (Lunar
     * Client). Null when not injected or the class does not exist.
     */
    public static byte[] classBytes(String internalName) {
        if (!internalName.startsWith("net/minecraft/"))
            return null;
        byte[] bytes = recordedBytes(internalName);
        return bytes != null || classBytes == null ? bytes : classBytes.apply(internalName);
    }

    /**
     * The class file of a Minecraft class exactly as Lunar Client defined it, recorded by the agent as the game started.
     * Null outside Lunar Client. Lunar's loader may answer for a Minecraft class file with something else, so these come
     * first there.
     */
    public static byte[] recordedBytes(String internalName) {
        return recorded != null && internalName.startsWith("net/minecraft/") ? recorded.apply(internalName) : null;
    }

    /** True when the agent recorded Minecraft's classes as they were defined (Lunar Client, launched with the agent). */
    public static boolean hasRecordedClasses() {
        return recordedBytes("net/minecraft/client/Minecraft") != null;
    }

    /** True while the client is injected (false once it has been uninjected). */
    public static boolean isInjected() {
        return injected;
    }

    /**
     * Called by the agent on its own thread.
     *
     * @param jar          the client jar
     * @param installHooks hooks the Minecraft classes; throws if that fails
     * @param status       progress lines for the injector; "OK" or "ERROR ..." ends the injection
     * @param namespace    the names Minecraft has in this game, a {@link RuntimeNames.Namespace}
     * @param classBytes   class files of loaded classes by internal name (null when not loaded), from the agent
     * @param recorded     class files Minecraft was defined with, recorded since launch; null when not recorded
     */
    public static void start(File jar, Runnable installHooks, Consumer<String> status, String namespace,
                             Function<String, byte[]> classBytes, Function<String, byte[]> recorded) {
        InjectedLaunch.classBytes = classBytes;
        InjectedLaunch.recorded = recorded;
        // before anything looks a Minecraft member up by name
        RuntimeNames.setCurrent(RuntimeNames.create(RuntimeNames.Namespace.valueOf(namespace), InjectedLaunch.class.getClassLoader()));
        schedule(() -> {
            try {
                launch(jar, installHooks, status);
                status.accept("OK");
            } catch (Throwable t) {
                Slaphax slaphax = Slaphax.getInstance();
                if (slaphax != null)
                    slaphax.getLogger().error("Injection failed", t);
                else
                    t.printStackTrace();
                Throwable root = t;
                while ((root instanceof java.lang.reflect.InvocationTargetException || root instanceof ExceptionInInitializerError
                        || root instanceof NoClassDefFoundError || root instanceof ClassNotFoundException)
                        && root.getCause() != null)
                    root = root.getCause();
                logTrace(t, "", status);
                status.accept("ERROR " + root + where(root));
            }
        });
    }

    private static void launch(File jar, Runnable installHooks, Consumer<String> status) throws Exception {
        injected = true;
        System.setProperty("slaphax.loaded", "injected");
        // the loading screen covers the game for a random 5 to 10 seconds (longer only if the stages below take longer). It
        // is drawn on this, the game thread, between the stages, and finish() hands the window back before the game continues
        SlaphaxSplash.start();
        try {
            SlaphaxSplash.pump(200);
            // the hooks resolve their private Minecraft members when first loaded; fail here rather than mid-frame
            for (String hookClass : HOOK_CLASSES) {
                Class.forName(hookClass, true, InjectedLaunch.class.getClassLoader());
                // keeps the wordmark moving while the hook classes come up
                SlaphaxSplash.pump(60);
            }

            stage(0.15f, "Adding resources", status);
            addResourcePack(jar);

            stage(0.45f, "Starting client", status);
            Slaphax slaphax = new Slaphax();
            Field instance = Slaphax.class.getDeclaredField("instance");
            instance.setAccessible(true);
            instance.set(null, slaphax);
            if (Platform.isForge()) {
                ForgeLaunch.asMinecraft(slaphax::initialize);
            } else {
                slaphax.initialize();
                SilentView.register();
            }

            stage(0.8f, "Hooking game", status);
            installHooks.run();
            // the title screen is already up: the hooks only swap screens that are shown after they are in place
            if (currentScreen() instanceof GuiMainMenu && GuiStyle.customMenus())
                CustomMenu.display();
            SlaphaxSplash.progress(1f, "Ready");
        } finally {
            SlaphaxSplash.finish();
        }
    }

    /**
     * Takes the client out of the game (uninject), on the game thread: its modules are switched off, the classes it hooked
     * get their original bytes back through {@code restoreClasses}, and the splash-free hooks stop running. The client's
     * classes stay loaded (the JVM cannot unload them), so the game has to be restarted before Slaphax can be injected again.
     */
    public static void stop(Consumer<String> status, Runnable restoreClasses) {
        schedule(() -> {
            try {
                status.accept("Switching off modules");
                wasEnabled.clear();
                for (slaphax.module.Module module : Slaphax.getSlaphax().getModuleManager().getModules()) {
                    if (!module.isEnabled())
                        continue;
                    wasEnabled.add(module);
                    try {
                        module.setEnabled(false);
                    } catch (Throwable t) {
                        status.accept("LOG could not switch off " + module.getName() + ": " + t);
                    }
                }
                SilentView.unregister();
                status.accept("Removing hooks");
                restoreClasses.run();
                slaphax.utils.java.HitchWatchdog.stop();
                injected = false;
                System.setProperty("slaphax.loaded", "uninjected");
                status.accept("OK");
            } catch (Throwable t) {
                status.accept("ERROR " + t);
            }
        });
    }

    /**
     * Puts an uninjected client back to work in the same game, on the game thread. The agent has already put the hooks
     * back in, so only the parts the client switched off itself are switched on again.
     */
    public static void resume(Consumer<String> status) {
        schedule(() -> {
            try {
                injected = true;
                System.setProperty("slaphax.loaded", "injected");
                status.accept("Switching modules back on");
                SilentView.register();
                for (slaphax.module.Module module : wasEnabled) {
                    try {
                        module.setEnabled(true);
                    } catch (Throwable t) {
                        status.accept("LOG could not switch on " + module.getName() + ": " + t);
                    }
                }
                wasEnabled.clear();
                slaphax.utils.java.HitchWatchdog.start();
                status.accept("OK");
            } catch (Throwable t) {
                status.accept("ERROR " + t);
            }
        });
    }

    /** One stage of the launch: the status line for the injector and the loading screen. */
    private static void stage(float fraction, String text, Consumer<String> status) {
        status.accept(text);
        SlaphaxSplash.progress(fraction, text);
    }

    /**
     * The Minecraft members this class uses, looked up by name for the game it runs in. They are compiled with the
     * development names, which the game does not have under Forge (SRG) or Lunar, so a direct call fails with a
     * NoSuchMethodError. Resolved on first use, which is after {@link RuntimeNames#setCurrent} in start.
     */
    private static final class Names {
        static final Access.MethodRef GET_MINECRAFT = Access.method(Minecraft.class, "getMinecraft");
        static final Access.MethodRef ADD_SCHEDULED_TASK = Access.method(Minecraft.class, "addScheduledTask", Runnable.class);
        static final Access.MethodRef GET_RESOURCE_MANAGER = Access.method(Minecraft.class, "getResourceManager");
        static final Access.MethodRef GET_SOUND_HANDLER = Access.method(Minecraft.class, "getSoundHandler");
        static final Access.FieldRef CURRENT_SCREEN = Access.field(Minecraft.class, "currentScreen");
        static final Access.MethodRef RELOAD_RESOURCE_PACK =
                Access.method(SimpleReloadableResourceManager.class, "reloadResourcePack", IResourcePack.class);
        static final Access.MethodRef ON_RESOURCE_MANAGER_RELOAD =
                Access.method(SoundHandler.class, "onResourceManagerReload", IResourceManager.class);
    }

    private static Minecraft minecraft() {
        return Names.GET_MINECRAFT.invoke(null);
    }

    private static void schedule(Runnable task) {
        Names.ADD_SCHEDULED_TASK.invoke(minecraft(), task);
    }

    private static Object currentScreen() {
        return Names.CURRENT_SCREEN.get(minecraft());
    }

    private static void addResourcePack(File jar) throws Exception {
        Minecraft mc = minecraft();
        IResourcePack pack = new FileResourcePack(jar);
        // kept in the default packs so resource reloads (F3+T, changing packs) keep the client's assets
        List<IResourcePack> defaults = Access.field(Minecraft.class, "defaultResourcePacks").get(mc);
        defaults.add(pack);
        Object resources = Names.GET_RESOURCE_MANAGER.invoke(mc);
        Names.RELOAD_RESOURCE_PACK.invoke(resources, pack);
        // sounds.json is only read on a reload
        Names.ON_RESOURCE_MANAGER_RELOAD.invoke(Names.GET_SOUND_HANDLER.invoke(mc), resources);
    }

    /**
     * The whole failure for the injector's log, with its causes and suppressed exceptions. The game's own log may be
     * out of reach, and the one-line error cannot say which earlier failure left a class unusable.
     */
    private static void logTrace(Throwable t, String prefix, Consumer<String> status) {
        status.accept("LOG " + prefix + t);
        StackTraceElement[] frames = t.getStackTrace();
        int shown = Math.min(frames.length, 25);
        for (int i = 0; i < shown; i++)
            status.accept("LOG     at " + frames[i]);
        if (frames.length > shown)
            status.accept("LOG     ... " + (frames.length - shown) + " more");
        for (Throwable s : t.getSuppressed())
            logTrace(s, "Suppressed: ", status);
        if (t.getCause() != null && t.getCause() != t)
            logTrace(t.getCause(), "Caused by: ", status);
    }

    /** The first frame in Slaphax's own code (JDK frames say little), else the first frame. */
    static String where(Throwable t) {
        StackTraceElement[] frames = t.getStackTrace();
        for (StackTraceElement f : frames)
            if (f.getClassName().startsWith("slaphax."))
                return " at " + f;
        return frames.length > 0 ? " at " + frames[0] : "";
    }
}
