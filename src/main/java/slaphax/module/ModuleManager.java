package slaphax.module;

import slaphax.event.bus.Listener;
import slaphax.event.bus.annotations.EventLink;
import slaphax.event.impl.EventGameLoop;
import slaphax.event.impl.EventKey;
import slaphax.main.Slaphax;
import slaphax.utils.java.BindTracker;
import slaphax.utils.java.BindUtils;
import net.minecraft.client.Minecraft;
import org.reflections.Reflections;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

import static org.reflections.scanners.Scanners.SubTypes;
import org.lwjgl.opengl.Display;

public class ModuleManager {

    private final Map<Class<? extends Module>, Module> modules = new ConcurrentHashMap<>();
    /**
     * Built-in modules of a tier this build leaves out. They are never listed, enabled or saved, but the engine reads
     * them by class (getModuleByClass), so they still exist and stay disabled.
     */
    private final Map<Class<? extends Module>, Module> unavailable = new ConcurrentHashMap<>();
    /** Modules a held key switched on, so its release can switch them off again. */
    private final Set<Module> heldModules = new HashSet<>();

    public final int initialize() {
        if (!modules.isEmpty())
            throw new RuntimeException("Double initialization of Module Manager.");

        Reflections reflections = new Reflections("slaphax.module");
        reflections.get(SubTypes.of(Module.class).asClass()).forEach(module -> addModule((Class<? extends Module>) module));

        if (System.getProperty("os.name").toLowerCase().contains("mac"))
            modules.remove(PostProcessing.class);

        Slaphax.getInstance().getEventManager().subscribe(this);
        return modules.size();
    }

    public final Collection<Module> getModules() { return modules.values(); }

    public final Collection<Module> getEnabledModules() {
        return getModules().stream().filter(Module::isEnabled).collect(Collectors.toList());
    }

    public List<String> getClosestModuleName(String name) {
        return getModules().stream().map(Module::getName).filter(cName -> cName.toLowerCase().startsWith(name.toLowerCase()))
                .sorted(Comparator.naturalOrder()).collect(Collectors.toList());
    }

    public final Collection<Module> getModulesByCategory(ModuleCategory category) {
        return getModules().stream().filter(m -> m.getCategory() == category).collect(Collectors.toList());
    }

    public <T extends Module> T getModuleByClass(Class<T> moduleClass) {
        Module module = modules.get(moduleClass);
        return (T) (module != null ? module : unavailable.get(moduleClass));
    }

    public final Module getModuleByName(String str) {
        for (Module module : getModules()) {
            if (module.getName().equalsIgnoreCase(str))
                return module;
        }
        return null;
    }

    @EventLink
    public final Listener<EventKey> onKeyPress = event -> {
        int clickGuiKey = slaphax.gui.click.GuiStyle.get().getClickGuiKey();
        if (clickGuiKey != 0 && event.getKeycode() == clickGuiKey) {
            if (Minecraft.getMinecraft().currentScreen instanceof slaphax.gui.click.ClickGuiScreen) {
                ((slaphax.gui.click.ClickGuiScreen) Minecraft.getMinecraft().currentScreen).startClosing();
            } else {
                Minecraft.getMinecraft().displayGuiScreen(Slaphax.getSlaphax().getClickGuiScreen());
            }
            return;
        }

        // a key press is rare enough to just walk the modules; a bind cache would also have to follow config loads
        boolean toggled = false;
        for (Module m : getModules()) {
            if (m.getKeybind() != event.getKeycode() || m.getKeybindMode() != KeybindMode.TOGGLE)
                continue;
            m.setEnabled(!m.isEnabled());
            toggled = true;
        }
        if (toggled)
            Slaphax.getSlaphax().getConfigManager().saveConfig();
    };

    /**
     * Hold binds are polled instead of read from presses: the module is on exactly while its key is down. They stay
     * silent, and they let go when the window loses focus or a screen opens, so a key cannot stick.
     */
    @EventLink
    public final Listener<EventGameLoop> onGameLoop = event -> {
        if (modules.isEmpty())
            return;
        boolean windowActive = Display.isActive();
        pollToggleBinds(windowActive);
        for (Module module : getModules()) {
            if (module.getKeybindMode() != KeybindMode.HOLD || module.getKeybind() == 0)
                continue;
            boolean down = windowActive && Minecraft.getMinecraft().currentScreen == null
                    && BindUtils.isDown(module.getKeybind());
            if (down) {
                if (!module.isEnabled()) {
                    module.setEnabledQuietly(true);
                    heldModules.add(module);
                }
            } else if (heldModules.remove(module) && module.isEnabled()) {
                module.setEnabledQuietly(false);
            }
        }
    };

    /**
     * Toggle binds (and the click GUI key) are also read from the keyboard state, not only from the game's key events, so a
     * press is noticed however many other keys are held and whichever of the two sees it first. BindTracker makes sure it
     * fires once. While a screen is open or the window is not active the state is still followed, but nothing fires, so a
     * key that is still down when the screen closes does not count as a new press.
     */
    private void pollToggleBinds(boolean windowActive) {
        boolean canFire = windowActive && Minecraft.getMinecraft().currentScreen == null;
        if (!canFire)
            BindTracker.sync();
        pollBind(slaphax.gui.click.GuiStyle.get().getClickGuiKey(), canFire);
        for (Module module : getModules())
            if (module.getKeybindMode() == KeybindMode.TOGGLE)
                pollBind(module.getKeybind(), canFire);
    }

    private void pollBind(int key, boolean canFire) {
        if (key <= 0)
            return;
        if (BindTracker.update(key, BindUtils.isDown(key)) && canFire)
            Slaphax.getInstance().getEventManager().post(new EventKey(key));
    }

    private void addModule(Class<? extends Module> moduleClass) {
        try {
            Module module = moduleClass.newInstance();
            module.registerProperties();
            ModuleInfo info = moduleClass.getAnnotation(ModuleInfo.class);
            if (info != null && !BuildTiers.allows(info.tier())) {
                unavailable.put(moduleClass, module);
            } else {
                modules.put(moduleClass, module);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
