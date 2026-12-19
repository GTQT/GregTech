package gregtech.api.capability.impl;

import gregtech.api.GTValues;
import gregtech.api.GregTechAPI;
import gregtech.api.capability.IMultipleTankHandler;
import gregtech.api.capability.IPatternBufferIsolatedHandler;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.IMultiblockPart;
import gregtech.api.metatileentity.multiblock.ParallelLogicType;
import gregtech.api.metatileentity.multiblock.RecipeMapSteamMultiblockController;
import gregtech.api.pattern.element.StructureDefinition;
import gregtech.api.recipes.RecipeBuilder;
import gregtech.api.recipes.RecipeMaps;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.client.renderer.ICubeRenderer;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.IFluidTank;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemStackHandler;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class SteamMultiblockRecipeLogicEdgeTest {

    private static MarkerMaterialRegistry prevRegistry;
    private static Material prevStone;
    private static Fluid steam;

    @BeforeAll
    static void initStatics() {
        prevRegistry = GregTechAPI.markerMaterialRegistry;
        if (GregTechAPI.markerMaterialRegistry == null) {
            GregTechAPI.markerMaterialRegistry = MarkerMaterialRegistry.getInstance();
        }
        prevStone = Materials.Stone;
        if (Materials.Stone == null) Materials.Stone = MarkerMaterials.Empty;
        steam = RecipeUnitTestFixtures.testFluid("gt_unit_steam_multi_edge");
    }

    @AfterAll
    static void restoreStatics() {
        Materials.Stone = prevStone;
        GregTechAPI.markerMaterialRegistry = prevRegistry;
    }

    @Test
    void combineSteamTanksHandlesNullZeroOneAndMultipleHatches() {
        StubSteamCtrl ctrl = new StubSteamCtrl(null);
        SteamMultiblockRecipeLogic logic = new SteamMultiblockRecipeLogic(ctrl, null, null, 0.5);
        assertEquals(0, logic.getSteamFluidTankCombined().getCapacity());

        ctrl.tank = new FluidTankList(false);
        assertEquals(0, logic.getSteamFluidTankCombined().getCapacity());

        FluidTank single = new FluidTank(16000);
        single.fill(new FluidStack(steam, 4000), true);
        ctrl.tank = new FluidTankList(false, single);
        assertEquals(16000, logic.getSteamFluidTankCombined().getCapacity());
        assertEquals(4000, logic.getSteamFluidTankCombined().getFluidAmount());

        FluidTank t1 = new FluidTank(64000);
        FluidTank t2 = new FluidTank(32000);
        t1.fill(new FluidStack(steam, 60000), true);
        t2.fill(new FluidStack(steam, 20000), true);
        ctrl.tank = new FluidTankList(false, t1, t2);
        IFluidTank combined = logic.getSteamFluidTankCombined();
        assertNotNull(combined);
        assertEquals(96000, combined.getCapacity());
        assertEquals(80000, combined.getFluidAmount());
    }

    @Test
    void hasEnoughPowerOverflowAndBaseOverridesStaySafe() {
        FluidTank t1 = new FluidTank(1000);
        t1.fill(new FluidStack(steam, 500), true);
        StubSteamCtrl ctrl = new StubSteamCtrl(new FluidTankList(false, t1));
        SteamMultiblockRecipeLogic logic = new SteamMultiblockRecipeLogic(ctrl, null, ctrl.tank, 1.0);
        assertFalse(logic.hasEnoughPower(Long.MAX_VALUE / 2, 10));
        t1.fill(new FluidStack(steam, 500), true);
        assertTrue(logic.hasEnoughPower(Long.MAX_VALUE / 2, 10));
        assertEquals(0L, logic.getEnergyInputPerSecond());
        assertEquals(GTValues.V[GTValues.LV], logic.getMaxVoltage());
        assertFalse(logic.isAllowOverclocking());
        assertEquals(RecipeFailureCode.LOW_STEAM, logic.getPowerFailureCode());
        SteamMultiblockRecipeLogic half = new SteamMultiblockRecipeLogic(ctrl, RecipeMaps.STEAM_TURBINE_FUELS,
                ctrl.tank, 0.5);
        assertEquals(500L, half.getEnergyCapacity());
        assertNotNull(half.getRecipeMap());
        t1.drain(20, true);
        assertFalse(half.hasEnoughPower(25L, 10));
        t1.fill(new FluidStack(steam, 20), true);
        assertTrue(half.hasEnoughPower(25L, 10));
    }

    @Test
    void distinctResetAndIsolatedInputTankKeepSeparateFluids() {
        FluidTank base = new FluidTank(1000);
        StubSteamCtrl ctrl = new StubSteamCtrl(new FluidTankList(false, base));
        SteamMultiblockRecipeLogic logic = new SteamMultiblockRecipeLogic(ctrl, null, ctrl.tank, 0.5);
        logic.lastRecipeIndex = 3;
        logic.invalidatedInputList.add(new ItemStackHandler(1));
        logic.onDistinctChanged();
        assertEquals(0, logic.lastRecipeIndex);
        logic.progressTime = 4;
        logic.invalidate();
        assertEquals(0, logic.progressTime);
        assertTrue(logic.invalidatedInputList.isEmpty());
        assertEquals(0, logic.getInputTank(new IsolatedBus()).getTanks());
    }

    @Test
    void steamMultiWorkableGuardsZeroParallelLimitAndAppliesBonus() {
        StubSteamCtrl ctrl = new StubSteamCtrl(new FluidTankList(false));
        SteamMultiWorkable workable = new SteamMultiWorkable(ctrl, 0.5, ParallelLogicType.MULTIPLY) {
            @Override public int getParallelLimit() { return 0; }
        };
        assertEquals(ParallelLogicType.CROSS_RECIPE, workable.getParallelLogicType());
        RecipeBuilder<?> builder = RecipeMaps.STEAM_TURBINE_FUELS.recipeBuilder().EUt(16).duration(20);
        workable.applyParallelBonus(builder);
        assertEquals(22L, builder.getEUt());
        assertEquals(30, builder.getDuration());
    }

    private static final class IsolatedBus extends ItemStackHandler implements IPatternBufferIsolatedHandler {
        IsolatedBus() { super(1); }
    }

    private static final class StubSteamCtrl extends RecipeMapSteamMultiblockController {
        FluidTankList tank;
        StubSteamCtrl(FluidTankList tank) {
            super(new ResourceLocation("gregtech", "unit_test_steam_multi_edge"), null, 0.5, ParallelLogicType.MULTIPLY);
            this.tank = tank;
        }
        @Override public IMultipleTankHandler getSteamFluidTank() { return tank; }
        @Override public IMultipleTankHandler getInputFluidInventory() { return new FluidTankList(false); }
        @Override public IMultipleTankHandler getCombinedInputFluidInventory() { return new FluidTankList(false); }
        @Override public IItemHandlerModifiable getInputInventory() { return new ItemStackHandler(1); }
        @Override public boolean hasMaintenanceMechanics() { return false; }
        @Override protected @NotNull StructureDefinition<?> createStructureDefinition() {
            throw new UnsupportedOperationException();
        }
        @Override public ICubeRenderer getBaseTexture(IMultiblockPart p) { return null; }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity te) { return this; }
    }
}
