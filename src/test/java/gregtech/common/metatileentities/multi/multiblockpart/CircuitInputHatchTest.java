package gregtech.common.metatileentities.multi.multiblockpart;

import gregtech.api.GTValues;
import gregtech.api.capability.ICircuitRecipeInput;
import gregtech.api.capability.impl.GhostCircuitItemStackHandler;
import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.StructureGuardTestSupport;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.parallel.Isolated;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Isolated
@ExtendWith(HeadlessMteTestExtension.class)
class CircuitInputHatchTest {

    private static final ResourceLocation ID = new ResourceLocation("gregtech", "test_circuit_input");

    @Test
    void complexHatchNotifiesOnlyItsAttachedController() {
        var controller = StructureGuardTestSupport.placeTwoBlockController(
                StructureGuardTestSupport.createWorld(), BlockPos.ORIGIN);
        var hatch = new MetaTileEntityComplexDualHatch(ID, 1);
        var ghost = ((ItemHandlerList) hatch.getImportItems()).getBackingHandlers().stream()
                .filter(GhostCircuitItemStackHandler.class::isInstance).map(GhostCircuitItemStackHandler.class::cast)
                .findFirst().orElseThrow(AssertionError::new);
        hatch.addToMultiBlock(controller);
        controller.getNotifiedItemInputList().clear();
        controller.getNotifiedFluidInputList().clear();
        ghost.setCustomStack(new ItemStack(Items.PAPER));
        hatch.getImportItems().setStackInSlot(0, new ItemStack(Items.STICK));
        assertTrue(controller.getNotifiedItemInputList().contains(ghost));
        assertTrue(controller.getNotifiedItemInputList().contains(hatch.getExportItems()));
        for (var tank : hatch.getImportFluids()) {
            assertEquals(1, tank.fill(new FluidStack(FluidRegistry.WATER, 1), true));
            assertTrue(controller.getNotifiedFluidInputList().contains(tank.getDelegate()));
        }
        hatch.removeFromMultiBlock(controller);
        controller.getNotifiedItemInputList().clear();
        controller.getNotifiedFluidInputList().clear();
        ghost.setCircuitValue(GhostCircuitItemStackHandler.NO_CONFIG);
        hatch.getImportItems().setStackInSlot(0, ItemStack.EMPTY);
        for (var tank : hatch.getImportFluids()) assertNotNull(tank.drain(1, true));
        assertTrue(controller.getNotifiedItemInputList().isEmpty());
        assertTrue(controller.getNotifiedFluidInputList().isEmpty());
    }

    @Test
    void excludesMoldsAndExportHatchesEvenThoughTheyHaveGhostSetters() {
        var mold = new MetaTileEntityMoldItemBus(ID, 1);
        assertTrue(mold.hasGhostCircuitInventory());
        assertFalse(mold instanceof ICircuitRecipeInput);
        assertNull(new MetaTileEntityItemBus(ID, 1, true).getCircuitInput());
        assertNull(new MetaTileEntityHugeItemBus(ID, 1, true, 4).getCircuitInput());
        assertNull(new MetaTileEntityDualHatch(ID, 1, true).getCircuitInput());
        assertNull(new MetaTileEntityFluidHatch(ID, 1, true).getCircuitInput());
        assertNotNull(new MetaTileEntityItemBus(ID, 1, false).getCircuitInput());
        assertNotNull(new MetaTileEntityHugeItemBus(ID, 1, false, 4).getCircuitInput());
        assertNotNull(new MetaTileEntityDualHatch(ID, 1, false).getCircuitInput());
        assertNotNull(new MetaTileEntityFluidHatch(ID, 1, false).getCircuitInput());
        assertNotNull(new MetaTileEntityComplexDualHatch(ID, 1).getCircuitInput());
    }

    @Test
    void hugeDualUsesTheRealLargeSlotsAndInputTanksAtEveryRegisteredSize() {
        for (int tier = GTValues.LV; tier <= GTValues.IV; tier++) {
            for (int slots : new int[] { 1, 4, 9, 16 }) {
                var hatch = new MetaTileEntityHugeDualHatch(ID, tier, false, slots);
                assertNotNull(hatch.getCircuitInput());
                assertFalse(hatch.inspect().isOccupied());
                hatch.getImportItems().setStackInSlot(slots - 1, new ItemStack(Items.STICK));
                assertTrue(hatch.inspect().isOccupied());
                hatch.getImportItems().setStackInSlot(slots - 1, ItemStack.EMPTY);
                assertFalse(hatch.inspect().isOccupied());
                assertEquals(1, hatch.getImportFluids().fill(new FluidStack(FluidRegistry.WATER, 1), true));
                assertTrue(hatch.inspect().isOccupied());
                assertNull(new MetaTileEntityHugeDualHatch(ID, tier, true, slots).getCircuitInput());
            }
        }
    }
}
