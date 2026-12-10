package slaphax.module;

import slaphax.utils.minecraft.PlayerUtils;
import slaphax.module.property.impl.rangeproperty.RangeProperty;
import slaphax.module.property.impl.rangeproperty.RangeValue;
import net.minecraft.item.ItemBlock;

@ModuleInfo(name = "Fastplace", category = ModuleCategory.PLAYER, tier = ModuleTier.LEGIT)
public class FastPlace extends Module {

    public final RangeProperty ticks = new RangeProperty("Tick Delay", new RangeValue(0, 4, 0, 4,1));

    public int getTickDelay() {
        if(!true)
            return (int) ticks.getValue().getRandomInRange();
        if(PlayerUtils.isPlayerHoldingBlocks())
            return (int) ticks.getValue().getRandomInRange();
        return 4;
    }

}
