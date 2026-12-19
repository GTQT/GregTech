package gregtech.common.items.behaviors;

import gregtech.api.GregTechAPI;
import gregtech.api.items.metaitem.StandardMetaItem;
import gregtech.api.modules.IModuleManager;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProgrammableCircuitTest {

    private static IModuleManager prevModule;
    private static MarkerMaterialRegistry prevMarkerRegistry;
    private static Material prevStone;
    private static StandardMetaItem metaItem;
    private static ProgrammableCircuit behavior;
    private static ItemStack circuitStack;
    private static ItemStack plainMetaStack;

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
        prevModule = RecipeUnitTestFixtures.initHeadless();
        prevMarkerRegistry = GregTechAPI.markerMaterialRegistry;
        if (GregTechAPI.markerMaterialRegistry == null) {
            GregTechAPI.markerMaterialRegistry = MarkerMaterialRegistry.getInstance();
        }
        prevStone = Materials.Stone;
        if (Materials.Stone == null) {
            Materials.Stone = MarkerMaterials.Empty;
        }
        behavior = new ProgrammableCircuit();
        metaItem = new StandardMetaItem((short) 0);
        metaItem.setRegistryName("gregtech", "test_programmable_circuit_item");
        circuitStack = metaItem.addItem(1, "test_prog_circuit").addComponents(behavior).getStackForm();
        plainMetaStack = metaItem.addItem(2, "test_prog_plain").getStackForm();
    }

    @AfterAll
    static void cleanup() {
        Materials.Stone = prevStone;
        GregTechAPI.markerMaterialRegistry = prevMarkerRegistry;
        RecipeUnitTestFixtures.restoreModuleManager(prevModule);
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
        assertTrue(carrier.getTagCompound() == null);
    }

    @Test
    void wrap_preservesSiblingTagWhenClearingAndReadsLegacyNumericId() {
        ItemStack carrier = new ItemStack(Items.PAPER);
        NBTTagCompound root = new NBTTagCompound();
        root.setInteger("Keep", 7);
        carrier.setTagCompound(root);

        ProgrammableCircuit.wrap(new ItemStack(Items.DIAMOND), carrier);
        ProgrammableCircuit.wrap(ItemStack.EMPTY, carrier);
        assertEquals(7, carrier.getTagCompound().getInteger("Keep"));
        assertFalse(carrier.getTagCompound().hasKey("targetItem"));

        NBTTagCompound legacy = new NBTTagCompound();
        legacy.setShort("id", (short) Item.getIdFromItem(Items.EMERALD));
        legacy.setByte("Count", (byte) 1);
        legacy.setShort("Damage", (short) 0);
        carrier.getTagCompound().setTag("targetItem", legacy);
        assertEquals(Items.EMERALD, ProgrammableCircuit.getWrappedItem(carrier).getItem());
    }

    @Test
    void getInstanceFor_andHasWrappedItem_returnFalseForPlainStacks() {
        ItemStack plain = new ItemStack(Items.PAPER);
        assertNull(ProgrammableCircuit.getInstanceFor(plain));
        assertNull(ProgrammableCircuit.getInstanceFor(plainMetaStack));
        assertNull(ProgrammableCircuit.getInstanceFor(new ItemStack(metaItem, 1, 999)));
        assertSame(behavior, ProgrammableCircuit.getInstanceFor(circuitStack));
        assertFalse(ProgrammableCircuit.hasWrappedItem(plain));
        assertFalse(ProgrammableCircuit.hasWrappedItem(ItemStack.EMPTY));
        assertFalse(ProgrammableCircuit.hasWrappedItem(circuitStack.copy()));

        ItemStack withSibling = circuitStack.copy();
        withSibling.getOrCreateSubCompound("Other").setInteger("k", 1);
        assertFalse(ProgrammableCircuit.hasWrappedItem(withSibling));

        ProgrammableCircuit.wrap(new ItemStack(Items.APPLE), withSibling);
        assertTrue(ProgrammableCircuit.hasWrappedItem(withSibling));
    }

    @Test
    void wrapAndGetWrappedItem_handleNullTagStringIdIntIdAndMissingItem() {
        ItemStack untagged = new ItemStack(Items.PAPER);
        ProgrammableCircuit.wrap(ItemStack.EMPTY, untagged);
        assertNull(untagged.getTagCompound());

        Item unregistered = new Item();
        ProgrammableCircuit.wrap(new ItemStack(unregistered), untagged);
        assertFalse(untagged.getTagCompound().getCompoundTag("targetItem").hasKey("string_id"));
        assertTrue(ProgrammableCircuit.getWrappedItem(untagged).isEmpty());

        NBTTagCompound strId = new NBTTagCompound();
        strId.setString("id", "minecraft:apple");
        strId.setByte("Count", (byte) 1);
        strId.setShort("Damage", (short) 0);
        untagged.getTagCompound().setTag("targetItem", strId);
        assertEquals(Items.APPLE, ProgrammableCircuit.getWrappedItem(untagged).getItem());

        NBTTagCompound intId = new NBTTagCompound();
        intId.setInteger("id", Item.getIdFromItem(Items.COAL));
        intId.setByte("Count", (byte) 1);
        intId.setShort("Damage", (short) 0);
        untagged.getTagCompound().setTag("targetItem", intId);
        assertEquals(Items.COAL, ProgrammableCircuit.getWrappedItem(untagged).getItem());

        intId.setInteger("id", 999999);
        assertTrue(ProgrammableCircuit.getWrappedItem(untagged).isEmpty());
    }
}
