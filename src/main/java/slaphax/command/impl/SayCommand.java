package slaphax.command.impl;

import slaphax.command.Command;
import slaphax.command.CommandInfo;
import slaphax.utils.minecraft.PlayerUtils;
import net.minecraft.client.Minecraft;

@CommandInfo(name = "say", args = { "message" }, aliases = { "chat" }, help = "sends a message in chat to the server", minArgs = 1)
public class SayCommand extends Command {

    @Override
    public void execute(String[] args) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null) {
            PlayerUtils.addWaterMarkedMessageToChat("you need to be in a world to send a message");
            return;
        }
        mc.thePlayer.sendChatMessage(String.join(" ", args));
    }
}
