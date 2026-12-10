package slaphax.module;

import slaphax.main.Slaphax;
import slaphax.utils.discord.DiscordRPCManager;

@ModuleInfo(name = "DiscordRPC", category = ModuleCategory.CLIENT, hidden = true, tier = ModuleTier.QOL)
public class DiscordRPCModule extends Module {

    private static final long APP_ID = 1508792693688369252L;
    private static DiscordRPCManager rpcManager;


    @Override
    protected void onEnable() {
        if (rpcManager == null) {
            rpcManager = new DiscordRPCManager(APP_ID);
        }
        rpcManager.setShowServer(true);
        rpcManager.setShowName(true);
        rpcManager.setShowHealth(false);
        rpcManager.setShowModuleCount(false);
        rpcManager.start();
    }

    @Override
    protected void onDisable() {
        if (rpcManager != null) {
            rpcManager.stop();
        }
    }
}
