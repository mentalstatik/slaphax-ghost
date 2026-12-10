package slaphax.module;

import slaphax.event.bus.Listener;
import slaphax.event.bus.annotations.EventLink;
import slaphax.event.impl.EventTick;
import slaphax.module.property.impl.BooleanProperty;
import slaphax.module.property.impl.doubleproperty.DoubleProperty;
import slaphax.module.property.impl.doubleproperty.DoubleValue;
import slaphax.utils.minecraft.ContainerUtils;
import slaphax.utils.timer.Timer;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;

/**
 * Puts on the best armor the inventory holds. Every piece is shifted into its armor slot, which the player container
 * resolves by swapping, so a worse piece always comes back to the inventory instead of being lost.
 * <p>
 * It only acts with no screen open: the clicks go to the player's own container, and clicking container 0 while a chest
 * or the inventory is displayed would move items in the wrong window.
 */
@ModuleInfo(name = "AutoArmor", description = "Equips the best armor from your inventory",
        category = ModuleCategory.PLAYER, tier = ModuleTier.LEGIT)
public class AutoArmor extends Module {

    public final DoubleProperty delay = new DoubleProperty("Delay (ms)", new DoubleValue(0, 1000, 150, 10));
    public final BooleanProperty replaceBroken = new BooleanProperty("Replace Broken", true);

    /** ItemArmor.armorType for a helmet, chestplate, leggings and boots, which are inventory slots 5 to 8. */
    private static final int ARMOR_TYPES = 4;
    private static final int FIRST_ARMOR_SLOT = 5;
    /** Durability at or below which a worn piece is replaced even if the new one is no better. */
    private static final int BROKEN_DURABILITY = 5;

    private final Timer timer = new Timer(150);

    @EventLink
    public final Listener<EventTick> onTick = event -> {
        if (mc.thePlayer == null || mc.theWorld == null || mc.playerController == null)
            return;
        if (mc.currentScreen != null) {
            timer.start();
            return;
        }
        if (!timer.hasFinished())
            return;

        timer.setCooldown((long) delay.getValue().getInput());
        equipOne();
        timer.start();
    };

    /** Equips the best piece for at most one armor slot per call, so the clicks stay spaced by the delay. */
    private void equipOne() {
        for (int type = 0; type < ARMOR_TYPES; type++) {
            int wornSlot = FIRST_ARMOR_SLOT + type;
            int bestSlot = ContainerUtils.getBestArmor(type);
            if (bestSlot == -1 || bestSlot == wornSlot)
                continue;

            ItemStack candidate = ContainerUtils.getItemStack(bestSlot);
            ItemStack worn = ContainerUtils.getItemStack(wornSlot);
            if (!worthSwapping(worn, candidate))
                continue;

            // shift click: the armor slot takes it and hands the old piece back to the inventory
            mc.playerController.windowClick(mc.thePlayer.inventoryContainer.windowId, bestSlot, 0, 1, mc.thePlayer);
            return;
        }
    }

    private boolean worthSwapping(ItemStack worn, ItemStack candidate) {
        if (candidate == null || !(candidate.getItem() instanceof ItemArmor))
            return false;
        if (worn == null || !(worn.getItem() instanceof ItemArmor))
            return true;

        int candidateLevel = ContainerUtils.getArmorLevel(candidate);
        int wornLevel = ContainerUtils.getArmorLevel(worn);
        if (candidateLevel > wornLevel)
            return true;

        // the worn piece is about to break: a same-tier spare with more durability left is still an upgrade
        return replaceBroken.getValue() && candidateLevel == wornLevel
                && durability(worn) <= BROKEN_DURABILITY && durability(candidate) > durability(worn);
    }

    private static int durability(ItemStack stack) {
        int max = stack.getMaxDamage();
        return max <= 0 ? 0 : max - stack.getItemDamage();
    }

    @Override
    protected void onDisable() {
        timer.start();
    }
}
