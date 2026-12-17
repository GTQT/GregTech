package gregtech.api.capability.impl;

import gregtech.api.GregTechAPI;
import gregtech.api.capability.IMultipleTankHandler;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.IMultiblockPart;
import gregtech.api.metatileentity.multiblock.ParallelLogicType;
import gregtech.api.metatileentity.multiblock.RecipeMapSteamMultiblockController;
import gregtech.api.pattern.element.StructureDefinition;
import gregtech.api.recipes.Recipe;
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
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemStackHandler;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class SteamRecipeFailureTest {

    private static MarkerMaterialRegistry prevMarkerRegistry;
    private static Material prevStone;

    @BeforeAll
    static void initMarkerRegistry() {
        prevMarkerRegistry = GregTechAPI.markerMaterialRegistry;
        if (GregTechAPI.markerMaterialRegistry == null) {
            GregTechAPI.markerMaterialRegistry = MarkerMaterialRegistry.getInstance();
        }
        prevStone = Materials.Stone;
        if (Materials.Stone == null) {
            Materials.Stone = MarkerMaterials.Empty;
        }
    }

    @AfterAll
    static void restoreMarkerRegistry() {
        Materials.Stone = prevStone;
        GregTechAPI.markerMaterialRegistry = prevMarkerRegistry;
    }

    @Test
    void singleblockSteamLogicReportsLowSteamAndDistinguishesWaitingVsBlockedVent() {
        Fluid steam = RecipeUnitTestFixtures.testFluid("gt_unit_steam_logic_steam");
        FluidTank steamTank = new FluidTank(1000);
        TestableSteamLogic logic = new TestableSteamLogic(steamTank);
        Recipe recipe = RecipeUnitTestFixtures.recipe(20, 16);
        logic.candidate = recipe;

        assertEquals(RecipeFailureCode.LOW_STEAM, logic.getPowerFailureCode());
        logic.trySearchNewRecipe();
        assertEquals(RecipeFailureCode.LOW_STEAM, logic.getRecipeFailure().getCode());
        assertFalse(logic.getWhyFailed().contains("电力不足"));

        logic.setNeedsVenting(true);
        assertFalse(logic.checkRecipe(recipe));
        assertFalse(logic.shouldSearchForRecipes());
        assertTrue(logic.getRecipeFailure().isNone());

        logic.setRecipeFailure(RecipeFailureCode.LOW_STEAM);
        logic.setVentingStuck(true);
        assertFalse(logic.checkRecipe(recipe));
        assertEquals(RecipeFailureCode.VENT_BLOCKED, logic.getRecipeFailure().getCode());
        logic.setNeedsVenting(false);
        assertTrue(logic.getRecipeFailure().isNone());

        steamTank.fill(new FluidStack(steam, 639), true);
        assertFalse(logic.hasEnoughPower(16, 40));
        steamTank.fill(new FluidStack(steam, 1), true);
        assertTrue(logic.hasEnoughPower(16, 40));
    }

    @Test
    void steamMultiblockLogicReportsLowSteamInsteadOfLowPower() {
        Fluid steam = RecipeUnitTestFixtures.testFluid("gt_unit_steam_multi_steam");
        FluidTank steamTank = new FluidTank(4000);
        FluidTankList tankList = new FluidTankList(false, steamTank);
        StubSteamController controller = new StubSteamController(tankList);
        TestableSteamMultiLogic logic = new TestableSteamMultiLogic(controller, tankList);
        logic.candidate = RecipeUnitTestFixtures.recipe(20, 32);

        assertEquals(RecipeFailureCode.LOW_STEAM, logic.getPowerFailureCode());
        logic.trySearchNewRecipe();
        assertEquals(RecipeFailureCode.LOW_STEAM, logic.getRecipeFailure().getCode());
        assertNotEquals(RecipeFailureCode.LOW_POWER, logic.getRecipeFailure().getCode());

        steamTank.fill(new FluidStack(steam, 2558), true);
        assertFalse(logic.hasEnoughPower(32, 20));
        steamTank.fill(new FluidStack(steam, 2), true);
        assertTrue(logic.hasEnoughPower(32, 20));
    }

    private static final class StubMte extends MetaTileEntity {

        StubMte() { super(new ResourceLocation("gregtech", "unit_test_steam_mte")); }

        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity te) { return new StubMte(); }
    }

    private static final class TestableSteamLogic extends RecipeLogicSteam {

        private final ItemStackHandler items = new ItemStackHandler(1);
        private final FluidTankList fluids = new FluidTankList(false);
        Recipe candidate;

        TestableSteamLogic(FluidTank steamTank) { super(new StubMte(), null, false, steamTank, 1.0); }

        @Override
        protected @Nullable Recipe findRecipe(long maxVoltage, IItemHandlerModifiable inputs,
                                              IMultipleTankHandler fluidInputs) { return candidate; }

        @Override protected IItemHandlerModifiable getInputInventory() { return items; }
        @Override protected IItemHandlerModifiable getOutputInventory() { return items; }
        @Override protected IMultipleTankHandler getInputTank() { return fluids; }
        @Override protected IMultipleTankHandler getOutputTank() { return fluids; }
    }

    private static final class StubSteamController extends RecipeMapSteamMultiblockController {

        StubSteamController(IMultipleTankHandler steamTank) {
            super(new ResourceLocation("gregtech", "unit_test_steam_multi"), null, 0.5, ParallelLogicType.MULTIPLY);
            this.steamFluidTank = steamTank;
        }

        @Override public boolean hasMaintenanceMechanics() { return false; }
        @Override protected @NotNull StructureDefinition<?> createStructureDefinition() {
            throw new UnsupportedOperationException();
        }
        @Override public ICubeRenderer getBaseTexture(IMultiblockPart p) { return null; }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity te) { return this; }
    }

    private static final class TestableSteamMultiLogic extends SteamMultiblockRecipeLogic {

        private final ItemStackHandler items = new ItemStackHandler(1);
        private final FluidTankList fluids = new FluidTankList(false);
        Recipe candidate;

        TestableSteamMultiLogic(RecipeMapSteamMultiblockController ctrl, IMultipleTankHandler steamTank) {
            super(ctrl, null, steamTank, 0.5);
        }

        @Override
        protected @Nullable Recipe findRecipe(long maxVoltage, IItemHandlerModifiable inputs,
                                              IMultipleTankHandler fluidInputs) { return candidate; }

        @Override protected IItemHandlerModifiable getInputInventory() { return items; }
        @Override protected IItemHandlerModifiable getOutputInventory() { return items; }
        @Override protected IMultipleTankHandler getInputTank() { return fluids; }
        @Override protected IMultipleTankHandler getOutputTank() { return fluids; }
    }
}
