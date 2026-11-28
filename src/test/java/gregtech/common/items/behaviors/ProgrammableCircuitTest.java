package gregtech.common.items.behaviors;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProgrammableCircuitTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void getWrappedItem_returnsEmptyWhenUnwrappedOrMissingTag() {
        assertTrue(ProgrammableCircuit.getWrappedItem(ItemStack.EMPTY).isEmpty());
        assertTrue(ProgrammableCircuit.getWrappedItem(new ItemStack(Items.PAPER)).isEmpty());

        ItemStack wrongTag = new ItemStack(Items.PAPER);
        NBTTagCompound root = new NBTTagCompound();
        root.setString("targetItem", "not-a-compound");
        wrongTag.setTagCompound(root);
        assertTrue(ProgrammableCircuit.getWrappedItem(wrongTag).isEmpty());
    }

    @Test
    void wrapAndGetWrappedItem_roundTripsSingleItemAndClearsOnEmpty() {
        ItemStack carrier = new ItemStack(Items.PAPER);
        ItemStack target = new ItemStack(Items.DIAMOND, 16);

        ProgrammableCircuit.wrap(target, carrier);
        ItemStack unwrapped = ProgrammableCircuit.getWrappedItem(carrier);
        assertFalse(unwrapped.isEmpty());
        assertEquals(Items.DIAMOND, unwrapped.getItem());
        assertEquals(1, unwrapped.getCount());

        ProgrammableCircuit.wrap(ItemStack.EMPTY, carrier);
        assertTrue(ProgrammableCircuit.getWrappedItem(carrier).isEmpty());
    }
}
