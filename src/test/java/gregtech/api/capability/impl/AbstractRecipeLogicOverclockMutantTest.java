package gregtech.api.capability.impl;

import gregtech.api.GTValues;
import gregtech.api.GregTechAPI;
import gregtech.api.capability.IEnergyContainer;
import gregtech.api.capability.IMultipleTankHandler;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.RecipeMap;
import gregtech.api.recipes.category.GTRecipeCategory;
import gregtech.api.recipes.chance.output.ChancedOutputList;
import gregtech.api.recipes.chance.output.ChancedOutputLogic;
import gregtech.api.recipes.chance.output.impl.ChancedFluidOutput;
import gregtech.api.recipes.chance.output.impl.ChancedItemOutput;
import gregtech.api.recipes.logic.OCParams;
import gregtech.api.recipes.properties.RecipePropertyStorage;
import gregtech.api.recipes.properties.RecipePropertyStorageImpl;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemStackHandler;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

@ExtendWith(HeadlessMteTestExtension.class)
class AbstractRecipeLogicOverclockMutantTest {

    private static MarkerMaterialRegistry prevMarkerRegistry;
    private static Material prevStone;

    @BeforeAll
    static void initMarker() {
        prevMarkerRegistry = GregTechAPI.markerMaterialRegistry;
        if (GregTechAPI.markerMaterialRegistry == null) GregTechAPI.markerMaterialRegistry = MarkerMaterialRegistry.getInstance();
        prevStone = Materials.Stone;
        if (Materials.Stone == null) Materials.Stone = MarkerMaterials.Empty;
    }

    @AfterAll
    static void restoreMarker() {
        Materials.Stone = prevStone;
        GregTechAPI.markerMaterialRegistry = prevMarkerRegistry;
    }

    @Test
    void outputSpaceAndParallelLimitHelpersHandleBlockedPartialAndVoid() {
        FluidStack water = new FluidStack(RecipeUnitTestFixtures.testFluid("arl_oc_water"), 100);
        Recipe chanced = chancedRecipe(water);
        StubLogic logic = new StubLogic();
        logic.outputs.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 64));
        assertFalse(logic.checkOutputSpaceItems(chanced, logic.outputs));
        assertEquals(RecipeFailureCode.ITEM_OUTPUT_BLOCKED, logic.getRecipeFailure().getCode());
        FluidTankList full = new FluidTankList(false, new FluidTank(
                new FluidStack(RecipeUnitTestFixtures.testFluid("arl_oc_oil"), 100), 100));
        assertFalse(logic.checkOutputFluidSpace(Collections.singletonList(water), full));
        assertFalse(logic.checkOutputSpaceFluids(chanced, full));
        assertEquals(RecipeFailureCode.FLUID_OUTPUT_BLOCKED, logic.getRecipeFailure().getCode());
        assertEquals(0, logic.limitFluidOutputParallel(chanced, full, 0, false));
        assertEquals(4, logic.limitFluidOutputParallel(chanced, full, 4, true));
        assertEquals(0, logic.limitFluidOutputParallel(chanced, full, 4, false));
        assertEquals(2, logic.limitFluidOutputParallel(chanced, new FluidTankList(false, new FluidTank(250)), 4, false));
        assertEquals(0, logic.limitOutputParallel(chanced, logic.outputs, full, 0, false, false));
        assertEquals(4, logic.limitOutputParallel(chanced, logic.outputs, full, 4, true, true));
        assertEquals(0, logic.limitOutputParallel(chanced, logic.outputs, full, 4, false, false));
    }

    @Test
    void overclockHooksAndTierLimitsBehaveCorrectly() {
        FluidStack water = new FluidStack(RecipeUnitTestFixtures.testFluid("arl_oc_water"), 100);
        Recipe chanced = chancedRecipe(water);
        StubLogic logic = new StubLogic();
        logic.setMaximumOverclockVoltage(GTValues.V[GTValues.LV]);
        assertEquals(0, logic.getNumberOfOCs(16L));
        logic.setMaximumOverclockVoltage(GTValues.V[GTValues.HV]);
        assertEquals(2, logic.getNumberOfOCs(32L));
        logic.setAllowOverclocking(false);
        assertEquals(0, logic.getNumberOfOCs(32L));
        OCParams params = new OCParams();
        params.initialize(32L, 20, 0);
        logic.performOverclocking(chanced, params, logic.getOcResult());
        assertEquals(1, logic.preOcCalls);
        logic.calculateOverclock(chanced);
        assertEquals(32L, logic.getOcResult().eut());
    }

    private static Recipe chancedRecipe(FluidStack water) {
        GTRecipeCategory cat = GTRecipeCategory.create("gregtech", "arl_oc_cat", "arl_oc", Mockito.mock(RecipeMap.class));
        return new Recipe(Collections.emptyList(), Collections.emptyList(),
                new ChancedOutputList<>(ChancedOutputLogic.OR,
                        Collections.singletonList(new ChancedItemOutput(new ItemStack(Items.GOLD_INGOT), 10_000, 0))),
                Collections.emptyList(), Collections.singletonList(water),
                new ChancedOutputList<>(ChancedOutputLogic.OR,
                        Collections.singletonList(new ChancedFluidOutput(water, 10_000, 0))),
                Collections.singletonList(ItemStack.EMPTY), 20, 32L, false, new RecipePropertyStorageImpl(), cat);
    }

    private static final class StubMte extends MetaTileEntity {
        StubMte() { super(new ResourceLocation("gregtech", "unit_test_arl_oc_mte")); }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity te) { return new StubMte(); }
    }

    private static final class StubLogic extends AbstractRecipeLogic {
        private final IEnergyContainer container = Mockito.mock(IEnergyContainer.class);
        final ItemStackHandler outputs = new ItemStackHandler(1);
        final FluidTankList fluids = new FluidTankList(false);
        int preOcCalls;
        StubLogic() { super(new StubMte(), null); }
        @Override protected void modifyOverclockPre(@NotNull OCParams p, @NotNull RecipePropertyStorage s) { preOcCalls++; }
        @Override protected IEnergyContainer getEnergyContainer() { return container; }
        @Override protected IItemHandlerModifiable getInputInventory() { return outputs; }
        @Override protected IItemHandlerModifiable getOutputInventory() { return outputs; }
        @Override protected IMultipleTankHandler getInputTank() { return fluids; }
        @Override protected IMultipleTankHandler getOutputTank() { return fluids; }
    }
}
