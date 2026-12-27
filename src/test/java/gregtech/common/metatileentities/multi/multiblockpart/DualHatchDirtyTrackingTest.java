package gregtech.common.metatileentities.multi.multiblockpart;

import gregtech.api.capability.DualHandler;
import gregtech.api.capability.IMultipleTankHandler.ITankEntry;
import gregtech.api.capability.impl.FluidTankList;
import gregtech.api.items.itemhandlers.FilteredDualHandler;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.MetaTileEntityHolder;
import gregtech.api.metatileentity.multiblock.AbilityInstances;
import gregtech.api.metatileentity.multiblock.IMultiblockAbilityPart;
import gregtech.api.metatileentity.multiblock.MultiblockAbility;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.HeadlessServerWorld;

import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.parallel.Isolated;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Isolated
@ExtendWith(HeadlessMteTestExtension.class)
class DualHatchDirtyTrackingTest {

    private static final ResourceLocation ID = new ResourceLocation("gregtech", "test_dual_hatch");

    private static final class CountingHolder extends MetaTileEntityHolder {

        private int dirtyCount;

        CountingHolder(World world, MetaTileEntity hatch) {
            setWorld(world);
            setRawMetaTileEntity(hatch);
        }

        @Override
        public void markAsDirty() {
            dirtyCount++;
        }
    }

    private static Stream<Arguments> directionalHatches() {
        return Stream.of(false, true).flatMap(export -> Stream.of(
                Arguments.of(new MetaTileEntityDualHatch(ID, 1, export), export, 2),
                Arguments.of(new MetaTileEntityHugeDualHatch(ID, 1, export, 1), export, 1),
                Arguments.of(new MetaTileEntityHugeDualHatch(ID, 1, export, 4), export, 2),
                Arguments.of(new MetaTileEntityHugeDualHatch(ID, 1, export, 9), export, 3),
                Arguments.of(new MetaTileEntityHugeDualHatch(ID, 1, export, 16), export, 4)));
    }

    private static Stream<Arguments> allHatches() {
        return Stream.concat(directionalHatches(), Stream.of(
                Arguments.of(new MetaTileEntityComplexDualHatch(ID, 1), false, 2)));
    }

    @ParameterizedTest
    @MethodSource("allHatches")
    void eachTankMarksOncePerCommittedTransfer(MetaTileEntity hatch, boolean export, int count) {
        CountingHolder holder = new CountingHolder(new HeadlessServerWorld(), hatch);
        FluidTankList tanks = export ? hatch.getExportFluids() : hatch.getImportFluids();
        assertEquals(count, tanks.getTanks());
        for (int i = 0; i < count; i++) {
            ITankEntry tank = tanks.getTankAt(i);
            assertEquals(16_000, tank.getCapacity());
            assertEquals(16_000, tank.fill(new FluidStack(FluidRegistry.WATER, 16_001), true));
            assertEquals(2 * i + 1, holder.dirtyCount);
            FluidStack drained = tank.drain(new FluidStack(FluidRegistry.WATER, 16_000), true);
            assertNotNull(drained);
            assertEquals(16_000, drained.amount);
            assertEquals(2 * i + 2, holder.dirtyCount);
        }
        assertTrue(hatch.getNotifiedFluidInputList().isEmpty());
        assertTrue(hatch.getNotifiedFluidOutputList().isEmpty());
    }

    @ParameterizedTest
    @MethodSource("allHatches")
    void simulationsAndRejectedTransfersNeverMarkDirty(MetaTileEntity hatch, boolean export, int count) {
        CountingHolder holder = new CountingHolder(new HeadlessServerWorld(), hatch);
        ITankEntry tank = (export ? hatch.getExportFluids() : hatch.getImportFluids()).getTankAt(count - 1);
        FluidStack water = new FluidStack(FluidRegistry.WATER, tank.getCapacity());
        assertNull(tank.drain(1, true));
        assertEquals(0, tank.fill(null, true));
        assertEquals(0, tank.fill(new FluidStack(FluidRegistry.WATER, 0), true));
        assertEquals(water.amount, tank.fill(water, false));
        assertNull(tank.getFluid());
        assertEquals(0, holder.dirtyCount);
        assertEquals(water.amount, tank.fill(water, true));
        assertEquals(1, holder.dirtyCount);
        assertEquals(0, tank.fill(water, true));
        assertEquals(0, tank.fill(new FluidStack(FluidRegistry.LAVA, 1), true));
        assertNotNull(tank.drain(1, false));
        assertNotNull(tank.drain(water, false));
        assertNull(tank.drain(0, true));
        assertEquals(tank.getCapacity(), tank.getFluidAmount());
        assertEquals(1, holder.dirtyCount);
    }

    private static DualHandler registeredHandler(MetaTileEntity hatch, boolean export) {
        AbilityInstances abilities = new AbilityInstances(
                export ? MultiblockAbility.EXPORT_ITEMS : MultiblockAbility.IMPORT_ITEMS);
        ((IMultiblockAbilityPart<?>) hatch).registerAbilities(abilities);
        assertEquals(1, abilities.size());
        return (DualHandler) abilities.get(0);
    }

    @ParameterizedTest
    @MethodSource("directionalHatches")
    void handlerRespectsSingleTankCapacityForTheSameFluid(MetaTileEntity hatch, boolean export, int count) {
        CountingHolder holder = new CountingHolder(new HeadlessServerWorld(), hatch);
        DualHandler handler = registeredHandler(hatch, export);
        assertEquals(export, handler instanceof FilteredDualHandler);
        assertEquals(count, handler.getTanks());
        FluidStack water = new FluidStack(FluidRegistry.WATER, 16_001);
        assertEquals(16_000, handler.fill(water, false));
        assertEquals(0, holder.dirtyCount);
        assertEquals(16_000, handler.fill(water, true));
        assertEquals(1, holder.dirtyCount);
        assertEquals(0, handler.fill(water, true));
        assertNotNull(handler.drain(water, false));
        assertEquals(1, holder.dirtyCount);
    }

    @ParameterizedTest
    @MethodSource("directionalHatches")
    void registeredHandlerUnwrapsAndNotifiesBackingTanks(MetaTileEntity hatch, boolean export, int count) {
        CountingHolder holder = new CountingHolder(new HeadlessServerWorld(), hatch);
        DualHandler handler = registeredHandler(hatch, export);
        FluidTankList tanks = export ? hatch.getExportFluids() : hatch.getImportFluids();
        assertSame(tanks, handler.getFluidDelegate());
        ITankEntry last = tanks.getTankAt(count - 1);
        assertSame(last, handler.getTankAt(count - 1).getDelegate());
        assertTrue(handler.getBackingNotifiers().contains(last.getDelegate()));
        handler.addNotifiableMetaTileEntity(hatch);
        try {
            assertEquals(500, handler.getTankAt(count - 1).fill(new FluidStack(FluidRegistry.WATER, 500), true));
            assertEquals(1, holder.dirtyCount);
            assertTrue((export ? hatch.getNotifiedFluidOutputList() : hatch.getNotifiedFluidInputList())
                    .contains(last.getDelegate()));
            assertNotNull(handler.drain(500, true));
            assertEquals(0, last.getFluidAmount());
            assertEquals(2, holder.dirtyCount);
        } finally {
            handler.removeNotifiableMetaTileEntity(hatch);
        }
    }

    @ParameterizedTest
    @MethodSource("gregtech.common.metatileentities.multi.multiblockpart.FluidHatchDirtyTrackingTest#worlds")
    void sharedComplexTanksOnlyMarkOnTheLogicalServer(World world, int perTransfer) {
        MetaTileEntityComplexDualHatch hatch = new MetaTileEntityComplexDualHatch(ID, 1);
        CountingHolder holder = new CountingHolder(world, hatch);
        assertSame(hatch.getImportFluids(), hatch.getExportFluids());
        assertEquals(1000, hatch.getImportFluids().fill(new FluidStack(FluidRegistry.WATER, 1000), true));
        assertEquals(perTransfer, holder.dirtyCount);
        FluidStack drained = hatch.getExportFluids().drain(750, true);
        assertNotNull(drained);
        assertEquals(750, drained.amount);
        assertEquals(250, hatch.getImportFluids().getTankAt(0).getFluidAmount());
        assertEquals(2 * perTransfer, holder.dirtyCount);
    }
}
