package slaphax.module;

import slaphax.module.property.impl.doubleproperty.DoubleProperty;
import slaphax.module.property.impl.doubleproperty.DoubleValue;
import slaphax.module.property.impl.rangeproperty.RangeProperty;
import slaphax.module.property.impl.rangeproperty.RangeValue;

@ModuleInfo(name = "Reach", category = ModuleCategory.COMBAT, tier = ModuleTier.LEGIT)
public class Reach extends Module {

    public final RangeProperty reach = new RangeProperty("Reach", new RangeValue(3, 6, 3, 3.1, 0.05));


    @Override
    public String getHudInfo() {
        return reach.getValueString();
    }

    public double getReach() {
        return isEnabled() ? reach.getValue().getRandomInRange() : 3.0;
    }
}