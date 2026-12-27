package gregtech.common.metatileentities.steam.multiblockpart;

import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.testutil.FluidSyncTestFixtures;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;

import com.cleanroommc.modularui.widgets.slot.ModularSlot;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.parallel.Isolated;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Isolated
@ExtendWith(HeadlessMteTestExtension.class)
class SteamHatchContainerSlotTest {

    private int dirtyCount;

    private MetaTileEntity hatch(boolean huge) {
        ResourceLocation id = new ResourceLocation("gregtech", "test_steam_hatch_slots");
        if (huge) {
            return new MetaTileEntityHugeSteamHatch(id) {
                @Override
                public void markDirty() {
                    dirtyCount++;
                }
            };
        }
        return new MetaTileEntitySteamHatch(id) {
            @Override
            public void markDirty() {
                dirtyCount++;
            }
        };
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void onlyTheInputAcceptsFluidContainers(boolean huge) {
        MetaTileEntity hatch = hatch(huge);
        ModularSlot input = MetaTileEntitySteamHatch.containerSlot(hatch, true);
        ModularSlot output = MetaTileEntitySteamHatch.containerSlot(hatch, false);
        assertSame(hatch.getImportItems(), input.getItemHandler());
        assertSame(hatch.getExportItems(), output.getItemHandler());
        assertEquals("item_inv", input.getSlotGroupName());
        assertEquals("item_inv", output.getSlotGroupName());
        ItemStack cell = FluidSyncTestFixtures.fluidCell(null, 1);
        assertTrue(input.isCanPut());
        assertTrue(input.isCanTake());
        assertTrue(input.isItemValid(cell));
        assertFalse(input.isItemValid(new ItemStack(Items.COAL)));
        assertFalse(output.isCanPut());
        assertFalse(output.canDragIntoSlot());
        assertFalse(output.isItemValid(cell));
        assertTrue(output.isCanTake());
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void partialAndFullPickupsOnlyDirtyOnTheServer(boolean huge) {
        MetaTileEntity hatch = hatch(huge);
        for (boolean input : new boolean[] { true, false }) {
            ModularSlot slot = MetaTileEntitySteamHatch.containerSlot(hatch, input);
            slot.putStack(FluidSyncTestFixtures.fluidCell(null, 4));
            dirtyCount = 0;
            ItemStack live = slot.getStack();
            assertEquals(1, live.splitStack(1).getCount());
            slot.onSlotChangedReal(live, true, true, false);
            slot.onSlotChangedReal(live, true, false, true);
            assertEquals(0, dirtyCount);
            slot.onSlotChangedReal(live, true, false, false);
            assertEquals(1, dirtyCount);
            assertEquals(3, live.splitStack(3).getCount());
            assertTrue(slot.getStack().isEmpty());
            slot.putStack(ItemStack.EMPTY);
            slot.onSlotChangedReal(ItemStack.EMPTY, false, true, false);
            slot.onSlotChangedReal(ItemStack.EMPTY, false, false, true);
            assertEquals(1, dirtyCount);
            slot.onSlotChangedReal(ItemStack.EMPTY, false, false, false);
            assertEquals(2, dirtyCount);
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void nonEmptyInputWritesAreAlreadyDirtyButOutputChangesNeedNotification(boolean huge) {
        MetaTileEntity hatch = hatch(huge);
        ModularSlot input = MetaTileEntitySteamHatch.containerSlot(hatch, true);
        ModularSlot output = MetaTileEntitySteamHatch.containerSlot(hatch, false);
        dirtyCount = 0;
        input.putStack(FluidSyncTestFixtures.fluidCell(null, 1));
        assertEquals(1, dirtyCount);
        input.onSlotChangedReal(input.getStack(), false, false, false);
        assertEquals(1, dirtyCount);
        output.putStack(FluidSyncTestFixtures.fluidCell(null, 1));
        dirtyCount = 0;
        output.onSlotChangedReal(output.getStack(), false, false, false);
        assertEquals(1, dirtyCount);
    }
}
