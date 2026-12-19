package gregtech.common.inventory;

import gregtech.api.GregTechAPI;
import gregtech.api.items.metaitem.MetaItem;
import gregtech.api.items.metaitem.StandardMetaItem;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.common.inventory.handlers.CycleItemStackHandler;
import gregtech.common.inventory.handlers.SingleItemStackHandler;
import gregtech.common.inventory.handlers.TapeItemStackHandler;
import gregtech.common.items.MetaItems;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.NonNullList;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InventoryHandlersAndInfoTest {

    private static final StandardMetaItem META = new StandardMetaItem();
    private static MarkerMaterialRegistry prevMarkerRegistry;
    private static Material prevStone;
    private static MetaItem<?>.MetaValueItem prevTape;

    @BeforeAll
    static void init() {
        Bootstrap.register();
        prevMarkerRegistry = GregTechAPI.markerMaterialRegistry;
        if (GregTechAPI.markerMaterialRegistry == null) {
            GregTechAPI.markerMaterialRegistry = MarkerMaterialRegistry.getInstance();
        }
        prevStone = Materials.Stone;
        if (Materials.Stone == null) {
            Materials.Stone = MarkerMaterials.Empty;
        }
        prevTape = MetaItems.DUCT_TAPE;
        MetaItems.DUCT_TAPE = META.addItem(1, "test_duct_tape");
    }

    @AfterAll
    static void restore() {
        MetaItems.DUCT_TAPE = prevTape;
        Materials.Stone = prevStone;
        GregTechAPI.markerMaterialRegistry = prevMarkerRegistry;
    }

    @Test
    void simpleItemInfoMatchesIgnoringStackCount() {
        SimpleItemInfo a = new SimpleItemInfo(new ItemStack(Items.DIAMOND, 2));
        SimpleItemInfo b = new SimpleItemInfo(new ItemStack(Items.DIAMOND, 5));
        SimpleItemInfo c = new SimpleItemInfo(new ItemStack(Items.EMERALD, 2));
        a.setTotalItemAmount(42);

        assertEquals(42, a.getTotalItemAmount());
        assertEquals(Items.DIAMOND, a.getItemStack().getItem());
        assertEquals(a, a);
        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
        assertNotEquals(a, c);
        assertNotEquals(a, null);
        assertNotEquals(a, "other");
    }

    @Test
    void cycleAndSingleHandlersEnforceEmptyBoundsAndSlotLimit() {
        CycleItemStackHandler empty = new CycleItemStackHandler(NonNullList.create());
        assertTrue(empty.getStackInSlot(0).isEmpty());

        NonNullList<ItemStack> items = NonNullList.create();
        items.add(new ItemStack(Items.IRON_INGOT));
        items.add(new ItemStack(Items.GOLD_INGOT));
        CycleItemStackHandler cycle = new CycleItemStackHandler(items);
        ItemStack shown = cycle.getStackInSlot(0);
        assertTrue(shown.getItem() == Items.IRON_INGOT || shown.getItem() == Items.GOLD_INGOT);

        SingleItemStackHandler single = new SingleItemStackHandler(new ItemStack(Items.COAL));
        assertEquals(1, single.getSlotLimit(0));
        assertTrue(single.isSlotModifiable(0));
        assertFalse(single.isSlotModifiable(-1));
        assertFalse(single.isSlotModifiable(1));
        assertEquals(2, new SingleItemStackHandler(2).getSlots());
    }

    @Test
    void tapeItemStackHandlerAcceptsOnlyDuctTape() {
        TapeItemStackHandler handler = new TapeItemStackHandler(null, 1);
        ItemStack stick = new ItemStack(Items.STICK, 2);
        ItemStack tape = MetaItems.DUCT_TAPE.getStackForm(2);

        assertSame(stick, handler.insertItem(0, stick, false));
        assertTrue(handler.insertItem(0, ItemStack.EMPTY, false).isEmpty());
        assertTrue(handler.insertItem(0, tape, false).isEmpty());
        assertEquals(2, handler.getStackInSlot(0).getCount());
    }
}
