package slaphax.module;

import slaphax.module.property.impl.BooleanProperty;

/** The cape you wear. Sideways turns the design on its side, Invert shows its negative. */
@ModuleInfo(name = "Cape", category = ModuleCategory.CLIENT, enabled = true,
        description = "Your cape: pick how the design sits and flip its colours", tier = ModuleTier.QOL)
public class Cape extends Module {

    public final BooleanProperty sideways = new BooleanProperty("Sideways", false);
    public final BooleanProperty invert = new BooleanProperty("Invert", false);
}
