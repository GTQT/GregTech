package gregtech.api.capability.impl;

import gregtech.api.GregTechAPI;
import gregtech.api.capability.IMultipleTankHandler;
import gregtech.api.capability.IRotorHolder;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.FuelMultiblockController;
import gregtech.api.metatileentity.multiblock.IMultiblockPart;
import gregtech.api.metatileentity.multiblock.MultiblockAbility;
import gregtech.api.metatileentity.multiblock.ParallelLogicType;
import gregtech.api.pattern.element.StructureDefinition;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.ingredients.GTRecipeFluidInput;
import gregtech.api.recipes.logic.OCParams;
import gregtech.api.recipes.logic.OCResult;
import gregtech.api.recipes.properties.RecipePropertyStorageImpl;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.client.renderer.ICubeRenderer;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Tuple;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.items.IItemHandlerModifiable;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@ExtendWith(HeadlessMteTestExtension.class)
class MultiblockFuelRecipeLogicTest {

    private static MarkerMaterialRegistry prevRegistry;
    private static Material prevStone;
    private static Fluid fuelFluid;

    @BeforeAll
    static void initStatics() {
        prevRegistry = GregTechAPI.markerMaterialRegistry;
        if (GregTechAPI.markerMaterialRegistry == null) {
            GregTechAPI.markerMaterialRegistry = MarkerMaterialRegistry.getInstance();
        }
        prevStone = Materials.Stone;
        if (Materials.Stone == null) Materials.Stone = MarkerMaterials.Empty;
        fuelFluid = RecipeUnitTestFixtures.testFluid("mb_fuel_unit_diesel");
    }

    @AfterAll
    static void restoreStatics() {
        Materials.Stone = prevStone;
        GregTechAPI.markerMaterialRegistry = prevRegistry;
    }

    @Test
    void constructorRemapsCrossRecipeAndExposesGeneratorFlags() {
        StubFuelController ctrl = new StubFuelController();
        MultiblockFuelRecipeLogic logic = new MultiblockFuelRecipeLogic(ctrl, ParallelLogicType.CROSS_RECIPE);
        assertEquals(ParallelLogicType.MULTIPLY, logic.getParallelLogicType());
        assertFalse(logic.usesParallelScheduler());
        assertEquals(Integer.MAX_VALUE, logic.getParallelLimit());
        assertTrue(logic.hasEnoughPower(1000L, 20));
        assertFalse(logic.consumesEnergy());
        assertFalse(logic.isAllowOverclocking());
        assertEquals(0L, logic.getMaxParallelVoltage());
        assertEquals(100L, logic.boostProduction(100L));
    }

    @Test
    void fuelInfoGuardsZeroEutMissingRotorAndZeroEfficiency() {
        StubFuelController ctrl = new StubFuelController();
        TestableFuelLogic logic = new TestableFuelLogic(ctrl);
        logic.previousRecipe = RecipeUnitTestFixtures.recipeWithStacks(Collections.emptyList(),
                Collections.singletonList(new GTRecipeFluidInput(fuelFluid, 10)),
                Collections.emptyList(), Collections.emptyList());
        assertNotNull(logic.getRecipeFluidInputInfo());
        assertEquals(20, logic.getPreviousRecipeDuration());

        IRotorHolder emptyHolder = Mockito.mock(IRotorHolder.class);
        when(emptyHolder.hasRotor()).thenReturn(false);
        ctrl.rotors = Collections.singletonList(emptyHolder);
        assertNull(logic.getRecipeFluidInputInfo());

        when(emptyHolder.hasRotor()).thenReturn(true);
        when(emptyHolder.getTotalEfficiency()).thenReturn(0);
        assertNull(logic.getRecipeFluidInputInfo());
    }

    @Test
    void fuelInfoReturnsNullForZeroEutAndGetInputFluidStackHandlesEmptyInputs() {
        StubFuelController ctrl = new StubFuelController();
        TestableFuelLogic logic = new TestableFuelLogic(ctrl);
        logic.lookupRecipe = RecipeUnitTestFixtures.recipe(20, 0);
        assertNull(logic.getInputFluidStack());
        logic.previousRecipe = logic.lookupRecipe;
        assertNull(logic.getRecipeFluidInputInfo());

        logic.previousRecipe = RecipeUnitTestFixtures.recipeWithStacks(Collections.emptyList(),
                Collections.singletonList(new GTRecipeFluidInput(fuelFluid, 5)),
                Collections.emptyList(), Collections.emptyList());
        ctrl.inTank.fill(new FluidStack(fuelFluid, 250), true);
        assertEquals(250, logic.getInputFluidStack().amount);
        assertEquals(250, logic.getCachedInputFluidStack().amount);
    }

    @Test
    void overclockMaintenanceProgressMufflerAndInvalidateWork() {
        StubFuelController ctrl = new StubFuelController();
        TestableFuelLogic logic = new TestableFuelLogic(ctrl);
        logic.maint = new Tuple<>(2, 2.0D);
        OCParams params = new OCParams();
        params.initialize(32L, 40, 0);
        logic.modifyOverclockPre(params, new RecipePropertyStorageImpl());
        assertEquals(20, params.duration());
        OCResult result = new OCResult();
        result.init(32L, 20);
        logic.modifyOverclockPost(result, new RecipePropertyStorageImpl());
        assertEquals(16, result.duration());
        logic.progressTime = 2;
        logic.maxProgressTime = 2;
        logic.canRecipeProgress = true;
        logic.updateRecipeProgress();
        assertEquals(0, logic.progressTime);
        logic.performMufflerOperations();
        logic.invalidate();
        assertEquals(0, logic.getPreviousRecipeDuration());
        assertTrue(logic.shouldWorking());
    }

    private static final class StubFuelController extends FuelMultiblockController {
        final FluidTank inTank = new FluidTank(1000);
        final FluidTankList inFluids = new FluidTankList(false, inTank);
        List<IRotorHolder> rotors = Collections.emptyList();
        StubFuelController() { super(new ResourceLocation("gregtech", "unit_test_fuel_ctrl"), null, 1); }
        @Override public boolean isDynamoFull() { return false; }
        @Override public boolean isEnergyOverFlow() { return false; }
        @Override public boolean hasMufflerMechanics() { return true; }
        @Override public void outputRecoveryItems(int parallel) {}
        @Override public void outputRecoveryFluid(int progress) {}
        @Override public IMultipleTankHandler getInputFluidInventory() { return inFluids; }
        @SuppressWarnings("unchecked")
        @Override public <T> List<T> getAbilities(MultiblockAbility<T> ability) {
            return ability == MultiblockAbility.ROTOR_HOLDER ? (List<T>) rotors : Collections.emptyList();
        }
        @Override protected @NotNull StructureDefinition<?> createStructureDefinition() {
            throw new UnsupportedOperationException();
        }
        @Override public ICubeRenderer getBaseTexture(IMultiblockPart p) { return null; }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity te) { return this; }
    }

    private static final class TestableFuelLogic extends MultiblockFuelRecipeLogic {
        Tuple<Integer, Double> maint = new Tuple<>(0, 1.0D);
        Recipe lookupRecipe;
        TestableFuelLogic(FuelMultiblockController ctrl) { super(ctrl); }
        @Override public long getMaxVoltage() { return 128L; }
        @Override protected Tuple<Integer, Double> getMaintenanceValues() { return maint; }
        @Override protected boolean drawEnergy(long eut, boolean simulate) { return true; }
        @Override protected IMultipleTankHandler getInputTank() { return ((StubFuelController) metaTileEntity).inFluids; }
        @Override protected Recipe findRecipe(long maxV, IItemHandlerModifiable in,
                                              IMultipleTankHandler fluids) { return lookupRecipe; }
    }
}
