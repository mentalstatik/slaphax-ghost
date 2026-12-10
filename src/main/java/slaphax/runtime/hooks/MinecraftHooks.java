package slaphax.runtime.hooks;

import slaphax.event.impl.EventDisplayGuiScreen;
import slaphax.event.impl.EventGameLoop;
import slaphax.event.impl.EventKey;
import slaphax.utils.java.BindTracker;
import slaphax.event.impl.EventRunTick;
import slaphax.runtime.Access;
import slaphax.main.Slaphax;
import slaphax.main.MinecraftAPI;
import slaphax.module.Clicker;
import slaphax.module.Hitflick;
import slaphax.module.NoHitDelay;
import slaphax.module.FastPlace;
import slaphax.module.CustomMenu;
import slaphax.module.ScreenTransition;
import slaphax.module.BridgeAssist;
import slaphax.utils.render.capture.RenderTargets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.client.shader.Framebuffer;
import net.minecraft.entity.Entity;
import net.minecraft.util.MovingObjectPosition;
import org.lwjgl.input.Keyboard;

/** {@link Minecraft} hooks, called from the injected bytecode. */
public final class MinecraftHooks {

    private static final Access.FieldRef RIGHT_CLICK_DELAY = Access.field(Minecraft.class, "rightClickDelayTimer");
    private static final Access.FieldRef LEFT_CLICK_COUNTER = Access.field(Minecraft.class, "leftClickCounter");

    private MinecraftHooks() {}

    /** getFramebuffer HEAD: lets RenderTargets point mc.getFramebuffer() at a redirect target. Null keeps vanilla. */
    public static Framebuffer getFramebuffer(Minecraft self) {
        return RenderTargets.getRedirect();
    }

    /** runTick: every KeyBinding.setKeyBindState call. */
    public static void setKeyBindState(int keyCode, boolean pressed) {
        MinecraftAPI.KEY_CODE = keyCode;
        KeyBinding.setKeyBindState(keyCode, pressed);
    }

    private static boolean attackBlocked;

    /** Makes the attack key read as released for the rest of this game tick: no click, no held breaking. */
    public static void blockAttackThisTick() {
        attackBlocked = true;
    }

    /** runTick HEAD. */
    public static void runTickHead(Minecraft self) {
        attackBlocked = false;
        Slaphax.getInstance().getEventManager().post(new EventGameLoop());
        MinecraftAPI.KEY_CODE = null;
        Slaphax.getInstance().getEventManager().post(new EventRunTick());
    }

    /**
     * runTick: the third Keyboard.getEventKeyState call (the in-game key event branch, reached for every press and release
     * while no screen is open). The key comes from the event itself, not from a value left behind by an earlier hook, and the
     * tracker makes a press count once however many other keys are held (see BindTracker; ModuleManager polls the same state).
     */
    public static boolean getEventKeyState() {
        boolean state = Keyboard.getEventKeyState();
        if (Minecraft.getMinecraft().currentScreen == null) {
            int key = Keyboard.getEventKey();
            if (BindTracker.update(key, state))
                Slaphax.getInstance().getEventManager().post(new EventKey(key));
        }
        return state;
    }

    /** runTick: every KeyBinding.isPressed call. */
    public static boolean isPressed(KeyBinding keyBinding) {
        if (!shouldBlockInput(keyBinding))
            return keyBinding.isPressed();
        while (keyBinding.isPressed()) { }
        return false;
    }

    /** runTick: every KeyBinding.isKeyDown call. */
    public static boolean isKeyDown(KeyBinding keyBinding) {
        return keyBinding.isKeyDown() && !shouldBlockInput(keyBinding);
    }

    private static boolean shouldBlockInput(KeyBinding keyBinding) {
        GameSettings gameSettings = Minecraft.getMinecraft().gameSettings;
        if (keyBinding != gameSettings.keyBindAttack && keyBinding != gameSettings.keyBindUseItem)
            return false;
        if (attackBlocked && keyBinding == gameSettings.keyBindAttack)
            return true;
        return Slaphax.getSlaphax().getSilentRotationManager().isBlockingUserInput();
    }

    /** displayGuiScreen HEAD. */
    public static void displayGuiScreenHead(Minecraft self, GuiScreen guiScreenIn) {
        if (guiScreenIn != self.currentScreen && slaphax.gui.click.GuiStyle.customMenus())
            ScreenTransition.capture(self);
    }

    /** displayGuiScreen RETURN. */
    public static void displayGuiScreenReturn(Minecraft self, GuiScreen guiScreenIn) {
        if (guiScreenIn instanceof GuiMainMenu && !CustomMenu.consumeVanillaRequest()
                && slaphax.gui.click.GuiStyle.customMenus()) {
            CustomMenu.display();
        }
        EventDisplayGuiScreen event = new EventDisplayGuiScreen(guiScreenIn);
        Slaphax.getSlaphax().getEventManager().post(event);
    }

    /** rightClickMouse RETURN. */
    public static void rightClickMouseReturn(Minecraft self) {
        BridgeAssist bridgeAssist = Slaphax.getSlaphax().getModuleManager().getModuleByClass(BridgeAssist.class);
        if (bridgeAssist != null && bridgeAssist.isEnabled()) bridgeAssist.onPlace();
        if (bridgeAssist != null && bridgeAssist.isEnabled() && bridgeAssist.isBridging()) {
            RIGHT_CLICK_DELAY.setInt(self, bridgeAssist.getPlaceDelay());
            return;
        }
        FastPlace fastPlace = Slaphax.getSlaphax().getModuleManager().getModuleByClass(FastPlace.class);
        if (!fastPlace.isEnabled())
            return;
        RIGHT_CLICK_DELAY.setInt(self, fastPlace.getTickDelay());
    }

    /** clickMouse HEAD. */
    public static void clickMouseHead(Minecraft self) {
        if (Slaphax.getSlaphax().getModuleManager().getModuleByClass(NoHitDelay.class).isEnabled() || Slaphax.getSlaphax().getModuleManager().getModuleByClass(Clicker.class).isEnabled())
            LEFT_CLICK_COUNTER.setInt(self, 0);
    }

    /** clickMouse, before EntityPlayerSP.swingItem. */
    public static void clickMouseBeforeSwing(Minecraft self) {
        Hitflick hitflick = Slaphax.getSlaphax().getModuleManager().getModuleByClass(Hitflick.class);
        if (!hitflick.isEnabled()) return;
        if (self.objectMouseOver == null || self.objectMouseOver.typeOfHit != MovingObjectPosition.MovingObjectType.ENTITY) return;
        Entity target = self.objectMouseOver.entityHit;
        if (hitflick.shouldFlick() && hitflick.armFlick(target)) {
            self.objectMouseOver.typeOfHit = MovingObjectPosition.MovingObjectType.MISS;
        }
    }
}
