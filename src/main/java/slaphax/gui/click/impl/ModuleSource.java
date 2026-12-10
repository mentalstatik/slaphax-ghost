package slaphax.gui.click.impl;

import java.util.List;

import slaphax.module.KeybindMode;
import slaphax.module.Module;
import slaphax.module.ModuleTier;
import slaphax.module.property.Property;

/** What a module row shows and changes, so the row does not depend on where the module came from. */
public interface ModuleSource {

    String getName();

    String getDescription();

    ModuleTier getTier();

    boolean isEnabled();

    void setEnabled(boolean enabled);

    int getKeybind();

    void setKeybind(int key);

    KeybindMode getKeybindMode();

    void setKeybindMode(KeybindMode mode);

    boolean isHidden();

    void setHidden(boolean hidden);

    List<? extends Property<?>> getProperties();

    static ModuleSource of(Module module) {
        return new ModuleSource() {
            @Override
            public String getName() { return module.getName(); }

            @Override
            public String getDescription() { return module.getDescription(); }

            @Override
            public ModuleTier getTier() { return module.getTier(); }

            @Override
            public boolean isEnabled() { return module.isEnabled(); }

            @Override
            public void setEnabled(boolean enabled) { module.setEnabled(enabled); }

            @Override
            public int getKeybind() { return module.getKeybind(); }

            @Override
            public void setKeybind(int key) { module.setKeybind(key); }

            @Override
            public KeybindMode getKeybindMode() { return module.getKeybindMode(); }

            @Override
            public void setKeybindMode(KeybindMode mode) { module.setKeybindMode(mode); }

            @Override
            public boolean isHidden() { return module.isHidden(); }

            @Override
            public void setHidden(boolean hidden) { module.setHidden(hidden); }

            @Override
            public List<? extends Property<?>> getProperties() { return module.getProperties(); }
        };
    }
}
