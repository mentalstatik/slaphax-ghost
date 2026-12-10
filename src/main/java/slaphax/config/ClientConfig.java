package slaphax.config;

import java.io.File;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import slaphax.utils.interfaces.IConfig;
import slaphax.utils.interfaces.ISerializable;

import slaphax.main.Slaphax;

/** clientConfig.json: what is shared by every config (the selected config, theme, GUI style, friends, ...). */
public class ClientConfig implements IConfig<ISerializable> {

    private final File config;
    private final List<ISerializable> contents = new ArrayList<>();

    public ClientConfig(File config) {
        this.config = config;
        // the config manager only remembers which config was selected here; it is loaded after everything else
        contents.add(Slaphax.getSlaphax().getConfigManager());
        contents.add(Slaphax.getInstance().getThemeManager());
        contents.add(slaphax.gui.click.GuiStyle.get());
        contents.add(Slaphax.getInstance().getFriendManager());
        contents.add(Slaphax.getInstance().getErrorOverlay());
    }

    @Override
    public File getDirectory() {
        return config;
    }

    @Override
    public Collection<ISerializable> getContents() {
        return contents;
    }
}
