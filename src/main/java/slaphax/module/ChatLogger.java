package slaphax.module;

import slaphax.event.bus.Listener;
import slaphax.event.bus.annotations.EventLink;
import slaphax.event.impl.EventPacket;
import slaphax.event.impl.EventTick;
import slaphax.utils.java.FileUtils;
import net.minecraft.network.play.server.S02PacketChat;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Writes every chat line to a daily file, chatlogs/chat-YYYY-MM-DD.txt, in the Slaphax folder. It is off until you enable
 * it. Chat holds other players' messages, so keep the logs private.
 */
@ModuleInfo(name = "ChatLogger", description = "Writes chat to a daily log file in the Slaphax folder", category = ModuleCategory.CLIENT, tier = ModuleTier.QOL)
public class ChatLogger extends Module {

    private final ConcurrentLinkedQueue<String> lines = new ConcurrentLinkedQueue<>();

    @EventLink
    public final Listener<EventPacket.Incoming.Post> onPacket = event -> {
        if (event.getPacket() instanceof S02PacketChat) {
            lines.add(((S02PacketChat) event.getPacket()).getChatComponent().getUnformattedText());
        }
    };

    @EventLink
    public final Listener<EventTick> onTick = event -> {
        if (lines.isEmpty()) return;
        File dir = new File(FileUtils.getSlaphaxFolderDirAsFile(), "chatlogs");
        dir.mkdirs();
        File file = new File(dir, "chat-" + LocalDate.now() + ".txt");
        String stamp = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss"));
        try (PrintWriter out = new PrintWriter(new FileWriter(file, true))) {
            String line;
            while ((line = lines.poll()) != null) out.println("[" + stamp + "] " + line);
        } catch (IOException e) {
            lines.clear();
        }
    };
}
