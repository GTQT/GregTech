package gregtech.api.util.virtualregistry;

import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.api.util.ItemContainerSwitchShim;
import gregtech.api.util.virtualregistry.entries.VirtualTank;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VirtualEnderRegistryContractTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @BeforeEach
    void setUp() {
        VirtualEnderRegistry.beginTestSession();
    }

    @AfterEach
    void tearDown() {
        VirtualEnderRegistry.endTestSession();
    }

    @Test
    void normalizesLeadingZeroColorsAndForbidsDisabledChannelRegistration() {
        assertEquals("00000000", VirtualEntry.formatColor(0x00000000));
        assertEquals("00000001", VirtualEntry.formatColor(0x00000001));
        assertEquals("00FF00FF", VirtualEntry.formatColor(0x00FF00FF));
        assertEquals("80000000", VirtualEntry.formatColor(0x80000000));
        assertEquals("FFFFFFFE", VirtualEntry.formatColor(0xFFFFFFFE));
        assertTrue(VirtualEntry.isDisabledColor(0xFFFFFFFF));

        VirtualChest zero = VirtualEnderRegistry.getOrCreateEntry(null, EntryTypes.ENDER_ITEM, "EILink#00000000");
        assertEquals("00000000", zero.getColorStr());
        assertEquals(0, zero.getColor());

        assertThrows(IllegalArgumentException.class,
                () -> VirtualEnderRegistry.getOrCreateEntry(null, EntryTypes.ENDER_ITEM, "EILink#FFFFFFFF"));
        assertThrows(IllegalArgumentException.class,
                () -> VirtualEnderRegistry.addEntry(null, "EFLink#ffffffff", new VirtualTank()));
        assertNull(VirtualEnderRegistry.getEntry(null, EntryTypes.ENDER_ITEM, "EILink#FFFFFFFF"));
    }

    @Test
    void disabledItemHandlerDeclaresNonModifiableAndNonReversible() {
        ItemContainerSwitchShim shim = new ItemContainerSwitchShim(DisabledItemHandler.INSTANCE);
        ItemHandlerList list = new ItemHandlerList(shim);
        ItemStack iron = new ItemStack(Items.IRON_INGOT, 4);

        assertEquals(VirtualChest.DEFAULT_SIZE, shim.getSlots());
        assertEquals(0, shim.getSlotLimit(0));
        assertFalse(shim.isItemValid(0, iron));
        assertFalse(ItemHandlerList.isSlotModifiable(shim, 0));
        assertFalse(ItemHandlerList.isSlotInsertReversible(shim, 0));
        assertFalse(list.isSlotModifiable(0));
        assertFalse(list.isSlotInsertReversible(0));
        assertEquals(4, shim.insertItem(0, iron, false).getCount());
        assertTrue(shim.extractItem(0, 4, false).isEmpty());
        shim.setStackInSlot(0, iron);
        assertTrue(shim.getStackInSlot(0).isEmpty());
    }

    @Test
    void deletedEntryInvalidatesStaleReferencesAndAssignsFreshEntryIdOnRecreate() {
        VirtualChest chest = VirtualEnderRegistry.getOrCreateEntry(null, EntryTypes.ENDER_ITEM, "EILink#00000042");
        VirtualTank tank = VirtualEnderRegistry.getOrCreateEntry(null, EntryTypes.ENDER_FLUID, "EFLink#00000042");
        long oldChestId = chest.getEntryId();

        assertTrue(VirtualEnderRegistry.tryDeleteEntry(null, EntryTypes.ENDER_ITEM, "EILink#00000042",
                VirtualEntry::isEmpty));
        assertTrue(VirtualEnderRegistry.tryDeleteEntry(null, EntryTypes.ENDER_FLUID, "EFLink#00000042",
                VirtualEntry::isEmpty));

        assertTrue(chest.isInvalidated());
        assertFalse(chest.isSlotModifiable(0));
        assertFalse(chest.isSlotInsertReversible(0));
        assertEquals(5, chest.insertItem(0, new ItemStack(Items.STICK, 5), false).getCount());
        assertTrue(tank.isInvalidated());
        assertEquals(0, tank.getCapacity());
        assertEquals(0, tank.fill(new FluidStack(FluidRegistry.WATER, 1000), true));

        VirtualChest recreated = VirtualEnderRegistry.getOrCreateEntry(null, EntryTypes.ENDER_ITEM, "EILink#00000042");
        assertNotEquals(oldChestId, recreated.getEntryId());
    }

    @Test
    void descriptionEditChecksEntryIdRevisionConflictsAndLengthLimits() {
        VirtualChest chest = VirtualEnderRegistry.getOrCreateEntry(null, EntryTypes.ENDER_ITEM, "EILink#00000055");
        long id = chest.getEntryId();
        int rev0 = chest.getDescriptionRevision();

        var ok = VirtualEnderRegistry.updateDescription(null, EntryTypes.ENDER_ITEM, "EILink#00000055", id, rev0, "ore");
        assertEquals(VirtualEnderRegistry.EditStatus.UPDATED, ok.getStatus());
        long metaAfterEdit = VirtualEnderRegistry.getMetadataRevision();
        var same = VirtualEnderRegistry.updateDescription(null, EntryTypes.ENDER_ITEM, "EILink#00000055",
                id, ok.getAuthoritativeRevision(), "ore");
        assertEquals(VirtualEnderRegistry.EditStatus.UNCHANGED, same.getStatus());
        assertEquals(metaAfterEdit, VirtualEnderRegistry.getMetadataRevision());

        var conflict = VirtualEnderRegistry.updateDescription(null, EntryTypes.ENDER_ITEM, "EILink#00000055",
                id, rev0, "stale-edit");
        assertEquals(VirtualEnderRegistry.EditStatus.CONFLICT, conflict.getStatus());
        assertEquals("ore", conflict.getAuthoritativeDescription());

        assertTrue(VirtualEnderRegistry.tryDeleteEntry(null, EntryTypes.ENDER_ITEM, "EILink#00000055", e -> true));
        VirtualEnderRegistry.getOrCreateEntry(null, EntryTypes.ENDER_ITEM, "EILink#00000055");
        assertEquals(VirtualEnderRegistry.EditStatus.NOT_FOUND, VirtualEnderRegistry.updateDescription(
                null, EntryTypes.ENDER_ITEM, "EILink#00000055", id, ok.getAuthoritativeRevision(), "after").getStatus());

        char[] over = new char[VirtualEntry.MAX_DESCRIPTION_LENGTH + 1];
        Arrays.fill(over, 'a');
        assertEquals(VirtualEnderRegistry.EditStatus.INVALID, VirtualEnderRegistry.updateDescription(
                null, EntryTypes.ENDER_ITEM, "EILink#00000055", 0L, 0, new String(over)).getStatus());
    }

    @Test
    void contentDirtyFiresOnlyOnActualMutationsAndEntryNamesAreSortedUnmodifiable() {
        VirtualChest chest = VirtualEnderRegistry.getOrCreateEntry(null, EntryTypes.ENDER_ITEM, "EILink#00000020");
        VirtualEnderRegistry.getOrCreateEntry(null, EntryTypes.ENDER_ITEM, "EILink#00000002");
        VirtualTank tank = VirtualEnderRegistry.getOrCreateEntry(null, EntryTypes.ENDER_FLUID, "EFLink#00000010");
        long baseRev = VirtualEnderRegistry.getContentRevision();

        chest.insertItem(0, new ItemStack(Items.STICK, 4), true);
        tank.fill(new FluidStack(FluidRegistry.WATER, 1000), false);
        tank.drain(500, true);
        assertEquals(baseRev, VirtualEnderRegistry.getContentRevision());

        chest.insertItem(0, new ItemStack(Items.STICK, 4), false);
        assertEquals(baseRev + 1, VirtualEnderRegistry.getContentRevision());
        tank.fill(new FluidStack(FluidRegistry.WATER, 1000), true);
        assertEquals(baseRev + 2, VirtualEnderRegistry.getContentRevision());

        List<String> names = new ArrayList<>(VirtualEnderRegistry.getEntryNames(null, EntryTypes.ENDER_ITEM));
        assertEquals(Arrays.asList("EILink#00000002", "EILink#00000020"), names);
        assertThrows(UnsupportedOperationException.class,
                () -> VirtualEnderRegistry.getEntryNames(null, EntryTypes.ENDER_ITEM).clear());
    }
}
