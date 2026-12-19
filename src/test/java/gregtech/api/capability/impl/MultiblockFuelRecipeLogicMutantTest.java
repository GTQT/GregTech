package gregtech.api.capability.impl;

import gregtech.api.GregTechAPI;
import gregtech.api.capability.IMultipleTankHandler;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.FuelMultiblockController;
import gregtech.api.metatileentity.multiblock.IMultiblockPart;
import gregtech.api.metatileentity.multiblock.MultiblockAbility;
import gregtech.api.pattern.element.StructureDefinition;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.ingredients.GTRecipeFluidInput;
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

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class MultiblockFuelRecipeLogicMutantTest {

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
        fuelFluid = RecipeUnitTestFixtures.testFluid("mb_fuel_mut_diesel");
    }

    @AfterAll
    static void restoreStatics() {
        Materials.Stone = prevStone;
        GregTechAPI.markerMaterialRegistry = prevRegistry;
    }

    @Test
    void mufflerAndShouldWorkingGuardStatesAreExact() {
        StubFuelCtrl ctrl = new StubFuelCtrl();
        TestableFuelLogic logic = new TestableFuelLogic(ctrl);
        assertEquals(128L, logic.getMaxParallelVoltage());
        logic.performMufflerOperations();
        assertEquals(1, ctrl.recoveryItems);
        assertEquals(1, ctrl.recoveryFluids);
        ctrl.muffler = false;
        logic.performMufflerOperations();
        assertEquals(1, ctrl.recoveryItems);
        assertEquals(1, ctrl.recoveryFluids);
        ctrl.full = true;
        ctrl.overflow = false;
        assertFalse(logic.shouldWorking());
        ctrl.overflow = true;
        assertTrue(logic.shouldWorking());
        logic.setWorkingEnabled(false);
        assertFalse(logic.shouldWorking());
    }

    @Test
    void overclockPostIncompleteProgressAndInvalidateAreExact() {
        StubFuelCtrl ctrl = new StubFuelCtrl();
        TestableFuelLogic logic = new TestableFuelLogic(ctrl);
        OCResult result = new OCResult();
        result.init(32L, 20);
        logic.modifyOverclockPost(result, new RecipePropertyStorageImpl());
        assertEquals(20, result.duration());
        logic.progressTime = 1;
        logic.maxProgressTime = 2;
        logic.canRecipeProgress = true;
        logic.updateRecipeProgress();
        assertEquals(2, logic.progressTime);
        logic.invalidate();
        assertEquals(0, logic.progressTime);
    }

    @Test
    void fluidInputInfoExactRateAndLookupBranchesAreVerified() {
        StubFuelCtrl ctrl = new StubFuelCtrl();
        TestableFuelLogic logic = new TestableFuelLogic(ctrl);
        assertNull(logic.getInputFluidStack());
        Recipe fuel = RecipeUnitTestFixtures.recipeWithStacks(Collections.emptyList(),
                Collections.singletonList(new GTRecipeFluidInput(fuelFluid, 10)),
                Collections.emptyList(), Collections.emptyList());
        logic.lookupRecipe = fuel;
        assertNull(logic.getInputFluidStack());
        ctrl.inTank.fill(new FluidStack(fuelFluid, 300), true);
        assertNotNull(logic.getInputFluidStack());
        assertEquals(300, logic.getInputFluidStack().amount);
        logic.previousRecipe = fuel;
        String info = logic.getRecipeFluidInputInfo();
        assertNotNull(info);
        assertTrue(info.endsWith("80L"));
        ctrl.inTank.drain(300, true);
        assertNull(logic.getInputFluidStack());
    }

    private static final class StubFuelCtrl extends FuelMultiblockController {
        final FluidTank inTank = new FluidTank(1000);
        final FluidTankList inFluids = new FluidTankList(false, inTank);
        boolean muffler = true, full, overflow;
        int recoveryItems, recoveryFluids;
        StubFuelCtrl() { super(new ResourceLocation("gregtech", "unit_test_fuel_mut"), null, 1); }
        @Override public boolean isDynamoFull() { return full; }
        @Override public boolean isEnergyOverFlow() { return overflow; }
        @Override public boolean hasMufflerMechanics() { return muffler; }
        @Override public void outputRecoveryItems(int parallel) { recoveryItems++; }
        @Override public void outputRecoveryFluid(int progress) { recoveryFluids++; }
        @Override public IMultipleTankHandler getInputFluidInventory() { return inFluids; }
        @Override public <T> List<T> getAbilities(MultiblockAbility<T> ability) { return Collections.emptyList(); }
        @Override protected @NotNull StructureDefinition<?> createStructureDefinition() {
            throw new UnsupportedOperationException();
        }
        @Override public ICubeRenderer getBaseTexture(IMultiblockPart p) { return null; }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity te) { return this; }
    }

    private static final class TestableFuelLogic extends MultiblockFuelRecipeLogic {
        Recipe lookupRecipe;
        TestableFuelLogic(FuelMultiblockController ctrl) { super(ctrl); }
        @Override public long getMaxVoltage() { return 128L; }
        @Override protected Tuple<Integer, Double> getMaintenanceValues() { return new Tuple<>(0, 1.0D); }
        @Override protected boolean drawEnergy(long eut, boolean simulate) { return true; }
        @Override protected IMultipleTankHandler getInputTank() { return ((StubFuelCtrl) metaTileEntity).inFluids; }
        @Override protected Recipe findRecipe(long maxV, IItemHandlerModifiable in,
                                              IMultipleTankHandler fluids) { return lookupRecipe; }
    }
}
