package gregtech.common.items.behaviors;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class OvenGloveBehaviorTest {

    @BeforeAll
    static void init() {
        Bootstrap.register();
    }

    @Test
    void durabilityStartsAtFullAndStopsAtZero() {
        ItemStack stack = new ItemStack(Items.IRON_INGOT);
        assertEquals(0, OvenGloveBehavior.getDurability(stack));

        OvenGloveBehavior.initDurability(stack);
        assertEquals(1000, OvenGloveBehavior.getDurability(stack));

        for (int i = 0; i < 1001; i++) {
            OvenGloveBehavior.damageItem(stack);
        }
        assertEquals(0, OvenGloveBehavior.getDurability(stack));
    }
}
