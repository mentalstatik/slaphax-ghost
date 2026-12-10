package slaphax.module;

import slaphax.main.Slaphax;
import slaphax.utils.interfaces.IContainable;
import slaphax.utils.interfaces.IContainer;

import java.util.ArrayList;
import java.util.Collection;

public enum ModuleCategory implements IContainer<Module>, IContainable {
    COMBAT,
    MOVEMENT,
    PLAYER,
    RENDER,
    CLIENT,
    CONFIGS,
    GUI("GUI"),
    SEARCH {
        @Override
        public Collection<Module> getContents() {
            return new ArrayList<>(Slaphax.getSlaphax().getModuleManager().getModules());
        }
    };

    private final String name;

    ModuleCategory() {
        name = name().substring(0, 1).toUpperCase() + name().substring(1).toLowerCase();
    }

    ModuleCategory(String displayName) {
        name = displayName;
    }

    @Override
    public String getName() {
        return name;
    }

    /** Every module of this category, in the order they were registered. */
    @Override
    public Collection<Module> getContents() {
        return new ArrayList<>(Slaphax.getSlaphax().getModuleManager().getModulesByCategory(this));
    }

}
