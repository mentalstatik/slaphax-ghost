package slaphax.command.impl;

import slaphax.command.Command;
import slaphax.command.CommandInfo;
import net.minecraft.client.Minecraft;

@CommandInfo(name = "clearchat", aliases = { "cc", "clear" }, help = "clears your chat history")
public class ClearChatCommand extends Command {

    @Override
    public void execute(String[] args) {
        Minecraft.getMinecraft().ingameGUI.getChatGUI().clearChatMessages();
    }
}
