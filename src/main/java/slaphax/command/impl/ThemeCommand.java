package slaphax.command.impl;

import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

import slaphax.command.Command;
import slaphax.command.CommandInfo;
import slaphax.gui.themes.Theme;
import slaphax.main.Slaphax;
import slaphax.utils.minecraft.PlayerUtils;

import static slaphax.utils.java.JavaUtils.autoCompleteHelper;

@CommandInfo(name = "theme", args = {"load", "name"}, aliases = { "t" }, help = "loads a cgui theme", minArgs = 2)
public class ThemeCommand extends Command {
    @Override
    public void execute(String[] args) {
        if(args[0].equalsIgnoreCase("load")) {
            Theme theme = Slaphax.getSlaphax().getThemeManager().getContentByJsonKey(args[1]);
            if(theme != null) {
                Slaphax.getSlaphax().getThemeManager().setCurrentTheme(theme);
                PlayerUtils.addWaterMarkedMessageToChat("Set theme to §d§l" + theme.getJsonKey());
                return;
            }
            PlayerUtils.addWaterMarkedMessageToChat("Could not find §d§l" + args[1] + " theme");
            return;
        }
        PlayerUtils.addWaterMarkedMessageToChat(args[0] + " is not a valid argument (try 'load')");
    }

    @Override
    protected List<String> getAutoComplete(String str, int arg, List<String> list) {
        if (arg == 0)
            return autoCompleteHelper(Collections.singletonList("load"), str);
        if (arg == 1)
            return autoCompleteHelper(Slaphax.getSlaphax().getThemeManager().getContents().stream()
                    .map(Theme::getJsonKey).collect(Collectors.toList()), str);
        return list;
    }
}
