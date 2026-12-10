package slaphax.module;

import slaphax.main.Slaphax;
import slaphax.module.property.impl.TextProperty;

@ModuleInfo(name = "NameHider", category = ModuleCategory.RENDER, hidden = true, tier = ModuleTier.QOL)
public class NameHider extends Module {

    public final TextProperty name = new TextProperty("Name", "SlaphaxClient");

    public static String format(String text) {
        if (text == null || text.isEmpty() || mc.thePlayer == null) {
            return text;
        }

        NameHider module = Slaphax.getInstance().getModuleManager().getModuleByClass(NameHider.class);
        if (module == null || !module.isEnabled()) {
            return text;
        }

        String realName = mc.thePlayer.getName();
        String replacement = module.name.getValue().replace('&', '§');
        if (realName == null || realName.isEmpty() || replacement.isEmpty() || !text.contains(realName)) {
            return text;
        }

        return text.replace(realName, replacement);
    }
}
