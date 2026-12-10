package slaphax.module;

import slaphax.asm.RequiresPlayer;
import slaphax.event.bus.Listener;
import slaphax.event.bus.annotations.EventLink;
import slaphax.event.impl.EventRender2D;
import slaphax.event.impl.EventRenderWorldLast;
import slaphax.event.impl.EventTick;
import slaphax.gui.hud.HudElement;
import slaphax.main.Slaphax;
import slaphax.module.property.impl.BooleanProperty;
import slaphax.module.property.impl.doubleproperty.DoubleProperty;
import slaphax.module.property.impl.doubleproperty.DoubleValue;
import slaphax.utils.java.ColorUtils;
import slaphax.utils.minecraft.BedwarsTracker;
import slaphax.utils.minecraft.PlayerUtils;
import slaphax.utils.render.DrawUtils;
import slaphax.utils.render.RenderUtils;
import slaphax.utils.timer.MSTimer;
import net.minecraft.block.BlockBed;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.BlockPos;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Highlights your bed and alerts when it is broken.
 *
 * Which bed is yours comes from BedwarsTracker: the bed nearest to where you stand when the game starts or you
 * respawn, corrected by "You can't destroy your own bed!" if you ever hit it. The alert fires as soon as a half of
 * your bed disappears from a loaded chunk, or when the server says "BED DESTRUCTION > Your Bed was destroyed",
 * whichever comes first. It also warns once when an enemy (not a teammate or friend) comes within the enemy range
 * of your bed, and again only after they have left and come back. Nothing is shown outside a BedWars game.
 */
@ModuleInfo(name = "BedAlarm", description = "Highlights your bed in BedWars and alerts when it is broken", category = ModuleCategory.RENDER, tier = ModuleTier.QOL)
public class BedAlarm extends Module {

    public final BooleanProperty highlight = new BooleanProperty("Highlight", true);
    public final BooleanProperty chat = new BooleanProperty("Chat Alert", true);
    public final BooleanProperty sound = new BooleanProperty("Sound", true);
    public final BooleanProperty hud = new BooleanProperty("HUD", true);
    public final DoubleProperty enemyRange = new DoubleProperty("Enemy Range", new DoubleValue(3, 100, 12, 1));

    private final HudElement panel = hudElement("BedAlarm", 4, 100, 150, 16);
    private final MSTimer alarmTimer = MSTimer.expired();
    private final MSTimer enemyTimer = MSTimer.expired();
    private final List<BlockPos> beds = new ArrayList<>();
    // Enemies currently inside the range, so each one only alerts once per visit
    private final Set<Integer> nearEnemies = new HashSet<>();
    private int game = -1;
    private boolean announced, alarmed;

    @Override
    protected void onEnable() {
        game = -1;
    }

    @RequiresPlayer
    @EventLink
    public final Listener<EventTick> onTick = event -> {
        if (game != BedwarsTracker.gameId()) {
            game = BedwarsTracker.gameId();
            beds.clear();
            announced = false;
            alarmed = false;
        }
        if (!BedwarsTracker.inGame()) {
            beds.clear();
            nearEnemies.clear();
            return;
        }

        List<BlockPos> known = BedwarsTracker.ownBed();
        if (!known.isEmpty() && !beds.containsAll(known)) {
            beds.clear();
            beds.addAll(known);
            if (!announced && chat.getValue())
                PlayerUtils.addWaterMarkedMessageToChat("BedAlarm found your bed and is guarding it.");
            announced = true;
        }

        boolean lost = false;
        for (BlockPos p : beds)
            if (mc.theWorld.isBlockLoaded(p) && !(mc.theWorld.getBlockState(p).getBlock() instanceof BlockBed))
                lost = true;
        if ((lost || BedwarsTracker.ownBedDestroyed()) && !alarmed) {
            alarmed = true;
            beds.clear();
            alarmTimer.reset();
            if (chat.getValue()) PlayerUtils.addWaterMarkedMessageToChat("Your bed was broken!");
            if (sound.getValue()) mc.thePlayer.playSound("random.anvil_land", 1f, 0.8f);
        }
        if (!beds.isEmpty() && !alarmed)
            checkEnemies();
    };

    private void checkEnemies() {
        double range = enemyRange.getValue().getInput();
        Set<Integer> inRange = new HashSet<>();
        for (EntityPlayer p : mc.theWorld.playerEntities) {
            if (p == mc.thePlayer || p.isDead || p.isOnSameTeam(mc.thePlayer)) continue;
            if (Slaphax.getSlaphax().getFriendManager().isFriend(p)) continue;
            double nearest = Double.MAX_VALUE;
            for (BlockPos bed : beds)
                nearest = Math.min(nearest, p.getDistance(bed.getX() + 0.5, bed.getY(), bed.getZ() + 0.5));
            if (nearest > range) continue;
            inRange.add(p.getEntityId());
            if (!nearEnemies.contains(p.getEntityId())) {
                enemyTimer.reset();
                if (chat.getValue()) PlayerUtils.addWaterMarkedMessageToChat(p.getName() + " is near your bed!");
                if (sound.getValue()) mc.thePlayer.playSound("note.pling", 1f, 1f);
            }
        }
        nearEnemies.retainAll(inRange);
        nearEnemies.addAll(inRange);
    }

    @RequiresPlayer
    @EventLink
    public final Listener<EventRenderWorldLast> onRenderWorld = event -> {
        if (!highlight.getValue() || beds.isEmpty()) return;
        int main = Slaphax.getSlaphax().getThemeManager().getCurrentTheme().getMainColor();
        for (BlockPos p : beds) {
            RenderUtils.renderBlock(p, ColorUtils.withAlpha(main, 80), false, true);
            RenderUtils.renderBlock(p, ColorUtils.withAlpha(main, 230), true, false);
        }
    };

    @RequiresPlayer
    @EventLink
    public final Listener<EventRender2D> onRender = event -> {
        if (!panel.visible)
            return;
        if (!hud.getValue() || !BedwarsTracker.inGame()) return;
        boolean alarming = alarmTimer.getTime() < 5000;
        boolean enemyNear = enemyTimer.getTime() < 5000 && !nearEnemies.isEmpty();
        String text;
        if (alarming) text = "Bed broken!";
        else if (enemyNear) text = "Enemy near bed!";
        else if (BedwarsTracker.ownBedDestroyed()) text = "Bed lost";
        else if (!beds.isEmpty()) text = "Bed OK";
        else text = "Looking for your bed...";
        panel.setSize(Math.max(150, mc.fontRendererObj.getStringWidth(text) + 12), 16);
        int bg = alarming ? 0xC0AA1010 : enemyNear ? 0xC0B87010 : 0x96121212;
        DrawUtils.drawRoundedRect(panel.x, panel.y, panel.x + panel.width, panel.y + panel.height, 5, bg);
        mc.fontRendererObj.drawStringWithShadow(text, panel.x + 6, panel.y + 4, 0xFFFFFFFF);
    };
}
