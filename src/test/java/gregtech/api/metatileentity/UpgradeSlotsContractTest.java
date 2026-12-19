package gregtech.api.metatileentity;

import gregtech.api.GregTechAPI;
import gregtech.api.items.metaitem.StandardMetaItem;
import gregtech.api.items.metaitem.stats.IUpgradeKit;
import gregtech.api.items.metaitem.stats.UpgradeKitType;
import gregtech.api.modules.IModuleManager;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemStackHandler;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UpgradeSlotsContractTest {

    private static IModuleManager prevModule;
    private static MarkerMaterialRegistry prevMarker;
    private static Material prevStone;
    private static ItemStack fuseStack;
    private static ItemStack capStack;

    @BeforeAll
    static void init() {
        Bootstrap.register();
        prevModule = RecipeUnitTestFixtures.initHeadless();
        prevMarker = GregTechAPI.markerMaterialRegistry;
        if (GregTechAPI.markerMaterialRegistry == null) {
            GregTechAPI.markerMaterialRegistry = MarkerMaterialRegistry.getInstance();
        }
        prevStone = Materials.Stone;
        if (Materials.Stone == null) {
            Materials.Stone = MarkerMaterials.Empty;
        }
        StandardMetaItem meta = new StandardMetaItem((short) 0);
        meta.setRegistryName("gregtech", "test_upgrade_slots_item");
        IUpgradeKit fuse = () -> UpgradeKitType.FUSE;
        IUpgradeKit cap = () -> UpgradeKitType.BACKUP_CAPACITOR;
        fuseStack = meta.addItem(1, "test_fuse_kit").addComponents(fuse).getStackForm();
        capStack = meta.addItem(2, "test_cap_kit").addComponents(cap).getStackForm();
    }

    @AfterAll
    static void restore() {
        Materials.Stone = prevStone;
        GregTechAPI.markerMaterialRegistry = prevMarker;
        RecipeUnitTestFixtures.restoreModuleManager(prevModule);
    }

    @Test
    void findAndHasUpgradeKitLocateMatchingSlotOrReturnMinusOne() {
        ItemStackHandler inv = new ItemStackHandler(IUpgradeSlots.UPGRADE_SLOT_COUNT);
        inv.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 1));
        inv.setStackInSlot(2, fuseStack.copy());
        IUpgradeSlots slots = () -> inv;

        assertEquals(2, slots.findUpgradeKit(UpgradeKitType.FUSE));
        assertTrue(slots.hasUpgradeKit(UpgradeKitType.FUSE));
        assertEquals(-1, slots.findUpgradeKit(UpgradeKitType.BACKUP_CAPACITOR));
        assertFalse(slots.hasUpgradeKit(UpgradeKitType.BACKUP_CAPACITOR));
        inv.setStackInSlot(3, capStack.copy());
        assertEquals(3, slots.findUpgradeKit(UpgradeKitType.BACKUP_CAPACITOR));
        assertTrue(slots.hasUpgradeKit(UpgradeKitType.BACKUP_CAPACITOR));
    }

    @Test
    void consumeUpgradeKitReturnsFalseWhenMissingOrExtractionRefused() {
        ItemStackHandler inv = new ItemStackHandler(IUpgradeSlots.UPGRADE_SLOT_COUNT) {
            @Override
            public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
                return ItemStack.EMPTY;
            }
        };
        IUpgradeSlots refused = () -> inv;
        assertFalse(refused.consumeUpgradeKit(UpgradeKitType.FUSE));
        inv.setStackInSlot(1, fuseStack.copy());
        assertFalse(refused.consumeUpgradeKit(UpgradeKitType.FUSE));
        assertEquals(1, inv.getStackInSlot(1).getCount());
    }

    @Test
    void consumeUpgradeKitDecrementsSlotAndReturnsTrueOnSuccess() {
        ItemStackHandler inv = new ItemStackHandler(IUpgradeSlots.UPGRADE_SLOT_COUNT);
        ItemStack stack = fuseStack.copy();
        stack.setCount(2);
        inv.setStackInSlot(1, stack);
        IUpgradeSlots slots = () -> (IItemHandlerModifiable) inv;

        assertTrue(slots.consumeUpgradeKit(UpgradeKitType.FUSE));
        assertEquals(1, inv.getStackInSlot(1).getCount());
        assertTrue(slots.consumeUpgradeKit(UpgradeKitType.FUSE));
        assertTrue(inv.getStackInSlot(1).isEmpty());
        assertFalse(slots.consumeUpgradeKit(UpgradeKitType.FUSE));
    }
}
