package slaphax.module;

import slaphax.asm.RequiresPlayer;
import slaphax.event.bus.Listener;
import slaphax.event.bus.annotations.EventLink;
import slaphax.event.impl.EventPacket;
import slaphax.event.impl.EventRenderWorldLast;
import slaphax.event.impl.EventTick;
import slaphax.gui.design.M3;
import slaphax.gui.hud.HudStyle;
import slaphax.injection.accessor.IMixinRenderManager;
import slaphax.module.property.impl.BooleanProperty;
import slaphax.module.property.impl.doubleproperty.DoubleProperty;
import slaphax.module.property.impl.doubleproperty.DoubleValue;
import slaphax.utils.font.FontRendererExtension;
import slaphax.utils.render.DrawUtils;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S29PacketSoundEffect;
import net.minecraft.util.AxisAlignedBB;
import org.lwjgl.opengl.GL11;

import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Marks the sounds the server tells us to play, where they came from.
 *
 * <p>Every sound packet is one action somebody else (or a machine, or we ourselves) performed near us: a block being
 * mined, a bow being drawn, a chest opening, a player eating. The packet carries the name, position, volume and pitch
 * but no entity, so this shows what happened and where, never who did it.</p>
 */
@ModuleInfo(name = "SoundESP", description = "Shows where nearby sounds come from: mining, footsteps, shots, chests and more",
        category = ModuleCategory.RENDER, tier = ModuleTier.VISUAL)
public class SoundESP extends Module {

    public final DoubleProperty range = new DoubleProperty("Range", new DoubleValue(8, 128, 64, 4));
    public final DoubleProperty duration = new DoubleProperty("Duration", new DoubleValue(0.5, 10, 3, 0.5));
    public final DoubleProperty selfRadius = new DoubleProperty("Self Radius", new DoubleValue(0, 8, 2, 0.5));
    public final BooleanProperty blocks = new BooleanProperty("Blocks", true);
    public final BooleanProperty steps = new BooleanProperty("Steps", false);
    public final BooleanProperty combat = new BooleanProperty("Combat", true);
    public final BooleanProperty items = new BooleanProperty("Items", true);
    public final BooleanProperty containers = new BooleanProperty("Containers", true);
    public final BooleanProperty entities = new BooleanProperty("Mobs", false);
    public final BooleanProperty other = new BooleanProperty("Other", false);
    public final BooleanProperty box = new BooleanProperty("Box", true);
    public final BooleanProperty labels = new BooleanProperty("Labels", true);
    public final DoubleProperty scale = new DoubleProperty("Scale", new DoubleValue(0.4, 2.0, 1.0, 0.1));

    /** Where a sound belongs, for filtering and for its colour. */
    private enum Kind {BLOCK, STEP, COMBAT, ITEM, CONTAINER, ENTITY, OTHER}

    /** What one received sound looked like, before it is folded into a marker. */
    private static final class Observation {
        final String name;
        final double x, y, z;
        final long time;

        Observation(String name, double x, double y, double z, long time) {
            this.name = name;
            this.x = x;
            this.y = y;
            this.z = z;
            this.time = time;
        }
    }

    /** One place and sound that is being shown; the same sound at the same spot only refreshes it. */
    private static final class Marker {
        final String name;
        final String label;
        final Kind kind;
        final double x, y, z;
        long time;
        int count;

        Marker(String name, String label, Kind kind, double x, double y, double z, long time) {
            this.name = name;
            this.label = label;
            this.kind = kind;
            this.x = x;
            this.y = y;
            this.z = z;
            this.time = time;
            this.count = 1;
        }
    }

    private static final int MAX_MARKERS = 96;

    /** Netty thread: the packet is only unpacked here, everything else happens on the tick. */
    private final ConcurrentLinkedQueue<Observation> incoming = new ConcurrentLinkedQueue<>();
    private final Map<String, Marker> markers = new ConcurrentHashMap<>();

    @Override
    protected void onDisable() {
        incoming.clear();
        markers.clear();
    }

    @EventLink
    public final Listener<EventPacket.Incoming.Post> onPacket = event -> {
        Packet<?> packet = event.getPacket();
        if (!(packet instanceof S29PacketSoundEffect))
            return;
        S29PacketSoundEffect sound = (S29PacketSoundEffect) packet;
        String name = sound.getSoundName();
        if (name == null || name.isEmpty())
            return;
        if (!wanted(kindOf(name)))
            return;
        incoming.add(new Observation(name, sound.getX(), sound.getY(), sound.getZ(), System.currentTimeMillis()));
    };

    @RequiresPlayer
    @EventLink
    public final Listener<EventTick> onTick = event -> {
        long now = System.currentTimeMillis();
        long life = lifeMillis();
        double self = selfRadius.getValue().getInput();
        double selfSq = self * self;

        Observation observation;
        while ((observation = incoming.poll()) != null) {
            if (self > 0) {
                double dx = observation.x - mc.thePlayer.posX;
                double dy = observation.y - mc.thePlayer.posY;
                double dz = observation.z - mc.thePlayer.posZ;
                if (dx * dx + dy * dy + dz * dz <= selfSq)
                    continue;
            }
            String key = observation.name + '|' + (int) Math.floor(observation.x * 2)
                    + '|' + (int) Math.floor(observation.y * 2) + '|' + (int) Math.floor(observation.z * 2);
            Marker marker = markers.get(key);
            if (marker == null) {
                if (markers.size() >= MAX_MARKERS)
                    continue;
                marker = new Marker(observation.name, labelOf(observation.name), kindOf(observation.name),
                        observation.x, observation.y, observation.z, observation.time);
                markers.put(key, marker);
            } else {
                marker.time = observation.time;
                if (marker.count < 99)
                    marker.count++;
            }
        }

        for (Iterator<Marker> it = markers.values().iterator(); it.hasNext(); ) {
            Marker marker = it.next();
            if (now - marker.time > life)
                it.remove();
        }
    };

    @RequiresPlayer
    @EventLink
    public final Listener<EventRenderWorldLast> onRender = event -> {
        if (markers.isEmpty() || (!box.getValue() && !labels.getValue()))
            return;

        IMixinRenderManager renderManager = (IMixinRenderManager) mc.getRenderManager();
        double renderX = renderManager.getRenderPosX();
        double renderY = renderManager.getRenderPosY();
        double renderZ = renderManager.getRenderPosZ();
        long now = System.currentTimeMillis();
        long life = lifeMillis();
        double maxSq = range.getValue().getInput() * range.getValue().getInput();
        FontRendererExtension<?> font = HudStyle.label();

        for (Marker marker : markers.values()) {
            long age = now - marker.time;
            if (age < 0 || age > life)
                continue;
            double dx = marker.x - mc.thePlayer.posX;
            double dy = marker.y - (mc.thePlayer.posY + mc.thePlayer.getEyeHeight());
            double dz = marker.z - mc.thePlayer.posZ;
            double distanceSq = dx * dx + dy * dy + dz * dz;
            if (distanceSq > maxSq)
                continue;

            // hold at full strength, then fade over the last 35% of the marker's life
            float fade = Math.min(1f, (1f - (float) age / life) / 0.35f);
            if (fade <= 0.02f)
                continue;
            double distance = Math.sqrt(distanceSq);

            if (box.getValue())
                drawBox(marker, fade, renderX, renderY, renderZ);
            if (labels.getValue() && font != null)
                drawLabel(font, marker, distance, fade, renderX, renderY, renderZ);
        }
    };

    private void drawBox(Marker marker, float fade, double renderX, double renderY, double renderZ) {
        int color = colorOf(marker.kind);
        float r = (color >> 16 & 0xFF) / 255f;
        float g = (color >> 8 & 0xFF) / 255f;
        float b = (color & 0xFF) / 255f;
        double x = marker.x - renderX;
        double y = marker.y - renderY;
        double z = marker.z - renderZ;
        double half = 0.2;

        GL11.glPushMatrix();
        GL11.glBlendFunc(770, 771);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glEnable(GL11.GL_LINE_SMOOTH);
        GL11.glLineWidth(2f);
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glDepthMask(false);
        GL11.glColor4f(r, g, b, 0.9f * fade);
        RenderGlobal.drawSelectionBoundingBox(new AxisAlignedBB(x - half, y - half, z - half,
                x + half, y + half, z + half));
        GL11.glColor4f(1f, 1f, 1f, 1f);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glDepthMask(true);
        GL11.glDisable(GL11.GL_LINE_SMOOTH);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glPopMatrix();
    }

    private void drawLabel(FontRendererExtension<?> font, Marker marker, double distance, float fade,
                           double renderX, double renderY, double renderZ) {
        String text = marker.label + (marker.count > 1 ? " x" + marker.count : "")
                + "  " + Math.round(distance) + "m";
        int color = colorOf(marker.kind);
        int alpha = (int) (255 * fade);
        float textWidth = font.getWidth(text);
        float cardWidth = textWidth + 24f;
        float cardHeight = 15f;
        float scaleValue = (float) (Math.max(1.15, distance * 0.14) * scale.getValue().getInput() * 0.03);

        GlStateManager.pushMatrix();
        GlStateManager.translate(marker.x - renderX, marker.y + 0.35 - renderY, marker.z - renderZ);
        GL11.glNormal3f(0f, 1f, 0f);
        GlStateManager.rotate(-mc.getRenderManager().playerViewY, 0f, 1f, 0f);
        GlStateManager.rotate(mc.getRenderManager().playerViewX, 1f, 0f, 0f);
        GlStateManager.scale(-scaleValue, -scaleValue, scaleValue);

        GlStateManager.disableLighting();
        GlStateManager.disableDepth();
        GlStateManager.depthMask(false);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);

        float x1 = -cardWidth / 2f;
        float y1 = -cardHeight / 2f;
        DrawUtils.drawRoundedRect(x1, y1, x1 + cardWidth, y1 + cardHeight, 5.5f,
                M3.alpha(M3.surfaceContainerLow(), (int) (225 * fade)));
        DrawUtils.drawRoundedOutline(x1, y1, x1 + cardWidth, y1 + cardHeight, 5.5f, 1f,
                M3.alpha(color, (int) (170 * fade)));
        DrawUtils.drawCircle(x1 + 8f, 0f, 2f, M3.alpha(color, alpha));
        font.drawString(text, x1 + 13f, 0f, M3.alpha(M3.onSurface(), alpha), font.CENTREY);

        GlStateManager.depthMask(true);
        GlStateManager.enableDepth();
        GlStateManager.disableBlend();
        GlStateManager.color(1f, 1f, 1f, 1f);
        GlStateManager.popMatrix();
    }

    private long lifeMillis() {
        return (long) (duration.getValue().getInput() * 1000d);
    }

    private boolean wanted(Kind kind) {
        switch (kind) {
            case BLOCK:
                return blocks.getValue();
            case STEP:
                return steps.getValue();
            case COMBAT:
                return combat.getValue();
            case ITEM:
                return items.getValue();
            case CONTAINER:
                return containers.getValue();
            case ENTITY:
                return entities.getValue();
            default:
                return other.getValue();
        }
    }

    private int colorOf(Kind kind) {
        switch (kind) {
            case BLOCK:
                return M3.primary();
            case STEP:
                return M3.onSurfaceVariant();
            case COMBAT:
                return M3.error();
            case ITEM:
                return M3.tertiary();
            case CONTAINER:
                return M3.onSurface();
            case ENTITY:
                return M3.primaryContainer();
            default:
                return M3.outlineVariant();
        }
    }

    /** Which setting a sound falls under; the names are the 1.8.9 ones the server sends. */
    private static Kind kindOf(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        if (n.startsWith("dig.") || n.equals("random.glass"))
            return Kind.BLOCK;
        if (n.startsWith("step."))
            return Kind.STEP;
        if (n.equals("random.bow") || n.equals("random.bowhit") || n.equals("random.successful_hit")
                || n.equals("random.explode") || n.startsWith("damage."))
            return Kind.COMBAT;
        if (n.equals("random.pop") || n.equals("random.burp") || n.equals("random.drink") || n.equals("random.eat")
                || n.equals("random.break") || n.equals("random.splash") || n.equals("random.levelup")
                || n.equals("random.orb"))
            return Kind.ITEM;
        if (n.equals("random.chestopen") || n.equals("random.chestclosed") || n.equals("random.click")
                || n.startsWith("random.door") || n.startsWith("random.anvil") || n.startsWith("tile.piston"))
            return Kind.CONTAINER;
        if (n.startsWith("mob.") || n.startsWith("entity.") || n.startsWith("ambient."))
            return Kind.ENTITY;
        return Kind.OTHER;
    }

    /** A short readable name for a sound id, e.g. "dig.stone" is "Mining stone". */
    private static String labelOf(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        if (n.startsWith("dig."))
            return "Mining " + pretty(n.substring(4));
        if (n.startsWith("step."))
            return "Step " + pretty(n.substring(5));
        if (n.startsWith("note."))
            return "Note " + pretty(n.substring(5));
        if (n.startsWith("mob."))
            return pretty(n.substring(4).replace('.', ' '));
        if (n.startsWith("fireworks."))
            return "Firework";
        if (n.startsWith("liquid."))
            return "Liquid";
        if (n.startsWith("tile.piston."))
            return "Piston " + n.substring(12);
        switch (n) {
            case "random.bow":
                return "Bow shot";
            case "random.bowhit":
                return "Arrow hit";
            case "random.successful_hit":
                return "Hit";
            case "damage.hit":
            case "damage.hurt":
            case "damage.hurtflesh":
                return "Damage";
            case "random.explode":
                return "Explosion";
            case "random.pop":
                return "Item pickup";
            case "random.burp":
                return "Burp";
            case "random.drink":
                return "Drink";
            case "random.eat":
                return "Eat";
            case "random.break":
                return "Item break";
            case "random.glass":
                return "Glass";
            case "random.click":
                return "Click";
            case "random.chestopen":
                return "Chest open";
            case "random.chestclosed":
                return "Chest close";
            case "random.door_open":
                return "Door open";
            case "random.door_close":
                return "Door close";
            case "random.orb":
                return "XP orb";
            case "random.levelup":
                return "Level up";
            case "random.anvil_use":
                return "Anvil use";
            case "random.anvil_land":
                return "Anvil land";
            case "random.anvil_break":
                return "Anvil break";
            case "random.fizz":
                return "Fizz";
            case "random.splash":
                return "Splash";
            case "random.bubble":
                return "Bubble";
            case "mob.endermen.portal":
                return "Ender pearl";
            default:
                return pretty(n.replace('.', ' ').replace('_', ' '));
        }
    }

    private static String pretty(String raw) {
        String text = raw.replace('_', ' ').replace('.', ' ').trim();
        if (text.isEmpty())
            return "Sound";
        if (text.length() > 34)
            text = text.substring(0, 34);
        return Character.toUpperCase(text.charAt(0)) + text.substring(1);
    }
}
