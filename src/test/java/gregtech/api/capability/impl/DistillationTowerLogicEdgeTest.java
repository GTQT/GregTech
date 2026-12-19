package gregtech.api.capability.impl;

import gregtech.api.capability.IDistillationTower;
import gregtech.api.capability.impl.DistillationTowerLogicHandler.FakeTank;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.AbilityInstances;
import gregtech.api.metatileentity.multiblock.IMultiblockAbilityPart;
import gregtech.api.metatileentity.multiblock.IMultiblockPart;
import gregtech.api.metatileentity.multiblock.MultiblockAbility;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityMultiblockPart;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.IFluidTank;
import net.minecraftforge.fluids.capability.IFluidHandler;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@ExtendWith(HeadlessMteTestExtension.class)
class DistillationTowerLogicEdgeTest {

    private static Fluid fluidA;

    @BeforeAll
    static void initFluid() {
        fluidA = RecipeUnitTestFixtures.testFluid("dt_edge_fluid_a");
    }

    @Test
    void determineOrderedFluidOutputsFillsGapsWithFakeTank() {
        IDistillationTower tower = Mockito.mock(IDistillationTower.class);
        when(tower.getPos()).thenReturn(new BlockPos(0, 10, 0));
        when(tower.allowSameFluidFillForOutputs()).thenReturn(false);
        FluidTank tankY12 = new FluidTank(1000);
        StubFluidExportPart partY12 = new StubFluidExportPart(new BlockPos(0, 12, 0), tankY12);
        when(tower.getMultiblockParts()).thenReturn(Collections.singletonList(partY12));

        DistillationTowerLogicHandler logic = new DistillationTowerLogicHandler(tower);
        logic.determineLayerCountFromReps(2);
        logic.determineOrderedFluidOutputs();
        assertEquals(3, logic.getOrderedFluidOutputs().size());
        assertSame(FakeTank.INSTANCE, logic.getOrderedFluidOutputs().get(0));
        assertSame(FakeTank.INSTANCE, logic.getOrderedFluidOutputs().get(2));
        assertNotNull(logic.getFluidTanks());
        assertTrue(logic.applyFluidToOutputs(
                Arrays.asList(new FluidStack(fluidA, 500), new FluidStack(fluidA, 400)), true));
        assertEquals(400, tankY12.getFluidAmount());
    }

    @Test
    void determineOrderedFluidOutputsInvalidatesOnUnexpectedY() {
        IDistillationTower tower = Mockito.mock(IDistillationTower.class);
        boolean[] invalidated = { false };
        Mockito.doAnswer(inv -> {
            invalidated[0] = true;
            return null;
        }).when(tower).invalidateStructure();
        when(tower.getPos()).thenReturn(new BlockPos(0, 10, 0));
        StubFluidExportPart lowPart = new StubFluidExportPart(new BlockPos(0, 10, 0), new FluidTank(1000));
        when(tower.getMultiblockParts()).thenReturn(Collections.singletonList(lowPart));

        DistillationTowerLogicHandler logic = new DistillationTowerLogicHandler(tower);
        logic.determineLayerCountFromReps(1);
        logic.determineOrderedFluidOutputs();
        assertTrue(invalidated[0]);
        assertTrue(logic.getOrderedFluidOutputs().isEmpty());
        assertEquals(0, logic.getFluidTanks().getTanks());
    }

    @Test
    void fakeTankVoidsFluidsAndExposesMaxCapacity() {
        FakeTank fake = FakeTank.INSTANCE;
        assertEquals(1, fake.getTankProperties().length);
        assertNull(fake.getFluid());
        assertEquals(0, fake.getFluidAmount());
        assertEquals(Integer.MAX_VALUE, fake.getCapacity());
        assertSame(FakeTank.FAKE_TANK_INFO, fake.getInfo());
        assertEquals(250, fake.fill(new FluidStack(fluidA, 250), true));
        assertNull(fake.drain(new FluidStack(fluidA, 100), true));
        assertNull(fake.drain(100, true));
    }

    @Test
    void applyAndLimitSkipNullAndZeroFluidsAndHandleFullLayer() {
        FluidTank fullTank = new FluidTank(1000);
        fullTank.fill(new FluidStack(fluidA, 1000), true);
        DistillationTowerLogicHandler logic = new DistillationTowerLogicHandler(Mockito.mock(IDistillationTower.class));
        logic.setOrderedFluidOutputs(Arrays.asList(new FluidTankList(false, fullTank), FakeTank.INSTANCE));

        assertTrue(logic.applyFluidToOutputs(Arrays.asList(null, new FluidStack(fluidA, 0)), false));
        assertFalse(logic.applyFluidToOutputs(Collections.singletonList(new FluidStack(fluidA, 1)), false));
        assertEquals(0, logic.limitFluidOutputParallel(
                Collections.singletonList(new FluidStack(fluidA, 10)), 8));
        assertEquals(5, logic.limitFluidOutputParallel(
                Arrays.asList(null, new FluidStack(fluidA, 0)), 5));
        assertEquals(1, logic.limitFluidOutputParallel(
                Arrays.asList(new FluidStack(fluidA, 0), new FluidStack(fluidA, Integer.MAX_VALUE)), 4));
    }

    @Test
    void applyFluidToOutputsStopsEarlyOnSimulateFailureButContinuesOnCommit() {
        IFluidHandler ok = Mockito.mock(IFluidHandler.class);
        IFluidHandler bad = Mockito.mock(IFluidHandler.class);
        when(bad.fill(Mockito.any(FluidStack.class), Mockito.anyBoolean())).thenReturn(0);
        when(ok.fill(Mockito.any(FluidStack.class), Mockito.anyBoolean())).thenReturn(100);
        DistillationTowerLogicHandler logic = new DistillationTowerLogicHandler(Mockito.mock(IDistillationTower.class));
        logic.setOrderedFluidOutputs(Arrays.asList(bad, ok));
        List<FluidStack> fluids = Arrays.asList(new FluidStack(fluidA, 100), new FluidStack(fluidA, 100));
        assertFalse(logic.applyFluidToOutputs(fluids, false));
        assertFalse(logic.applyFluidToOutputs(fluids, true));
    }

    @Test
    void applyAndLimitIgnoreNonPositiveExtraFluidsAndKeepMaxParallel() {
        int[] stored = { 0 };
        IFluidHandler room = Mockito.mock(IFluidHandler.class);
        when(room.fill(Mockito.any(FluidStack.class), Mockito.anyBoolean())).thenAnswer(inv -> {
            FluidStack res = inv.getArgument(0);
            boolean doFill = inv.getArgument(1);
            int accepted = Math.min(res.amount, 10000 - stored[0]);
            if (doFill) stored[0] += accepted;
            return accepted;
        });
        DistillationTowerLogicHandler logic = new DistillationTowerLogicHandler(Mockito.mock(IDistillationTower.class));
        logic.setOrderedFluidOutputs(Collections.singletonList(room));
        List<FluidStack> extraZero = Arrays.asList(new FluidStack(fluidA, 100), new FluidStack(fluidA, 0));
        List<FluidStack> extraNull = Arrays.asList(new FluidStack(fluidA, 100), null);
        assertTrue(logic.applyFluidToOutputs(extraZero, false));
        assertEquals(2, logic.limitFluidOutputParallel(extraZero, 2));
        assertEquals(2, logic.limitFluidOutputParallel(extraNull, 2));
    }

    @Test
    void determineOrderedFluidOutputsSkipsNonAbilityNonExportAndNonPart() {
        IDistillationTower tower = Mockito.mock(IDistillationTower.class);
        when(tower.getPos()).thenReturn(new BlockPos(0, 10, 0));
        IMultiblockPart plainPart = Mockito.mock(IMultiblockPart.class);
        IMultiblockAbilityPart<?> nonExport = Mockito.mock(IMultiblockAbilityPart.class);
        when(nonExport.getAbilities())
                .thenReturn(Collections.<MultiblockAbility<?>>singletonList(MultiblockAbility.IMPORT_FLUIDS));
        IMultiblockAbilityPart<?> nonMteExport = Mockito.mock(IMultiblockAbilityPart.class);
        when(nonMteExport.getAbilities())
                .thenReturn(Collections.<MultiblockAbility<?>>singletonList(MultiblockAbility.EXPORT_FLUIDS));
        FluidTank tankY11 = new FluidTank(1000);
        StubFluidExportPart partY11 = new StubFluidExportPart(new BlockPos(0, 11, 0), tankY11);
        when(tower.getMultiblockParts()).thenReturn(Arrays.asList(plainPart, nonExport, nonMteExport, partY11));
        DistillationTowerLogicHandler logic = new DistillationTowerLogicHandler(tower);
        logic.determineLayerCountFromReps(1);
        logic.determineOrderedFluidOutputs();
        assertEquals(2, logic.getOrderedFluidOutputs().size());
        assertSame(FakeTank.INSTANCE, logic.getOrderedFluidOutputs().get(1));
        assertTrue(logic.applyFluidToOutputs(Collections.singletonList(new FluidStack(fluidA, 150)), true));
        assertEquals(150, tankY11.getFluidAmount());
    }

    private static final class StubFluidExportPart extends MetaTileEntityMultiblockPart
            implements IMultiblockAbilityPart<IFluidTank> {
        private final BlockPos pos;
        private final IFluidTank tank;
        StubFluidExportPart(BlockPos pos, IFluidTank tank) {
            super(new ResourceLocation("gregtech", "unit_test_dt_part"), 1);
            this.pos = pos;
            this.tank = tank;
        }
        @Override public BlockPos getPos() { return pos; }
        @Override public @NotNull List<MultiblockAbility<?>> getAbilities() {
            return Collections.singletonList(MultiblockAbility.EXPORT_FLUIDS);
        }
        @Override public void registerAbilities(@NotNull AbilityInstances abilityInstances) {
            abilityInstances.add(tank);
        }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity te) { return this; }
    }
}
