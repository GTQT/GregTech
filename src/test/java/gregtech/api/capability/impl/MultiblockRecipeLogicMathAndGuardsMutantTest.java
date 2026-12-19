package gregtech.api.capability.impl;

import gregtech.api.GregTechAPI;
import gregtech.api.capability.IEnergyContainer;
import gregtech.api.capability.IMultipleTankHandler;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.IMultiblockPart;
import gregtech.api.metatileentity.multiblock.RecipeMapMultiblockController;
import gregtech.api.pattern.element.StructureDefinition;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.RecipeMap;
import gregtech.api.recipes.builders.SimpleRecipeBuilder;
import gregtech.api.recipes.ingredients.GTRecipeItemInput;
import gregtech.api.recipes.logic.OCParams;
import gregtech.api.recipes.logic.OCResult;
import gregtech.api.recipes.logic.RecipeSlot;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.client.renderer.ICubeRenderer;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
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
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class MultiblockRecipeLogicMathAndGuardsMutantTest {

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
    void overclockAndStartSlotSubTickAndBatchMathProduceExactSlotState() {
        RecipeMap<SimpleRecipeBuilder> map = testMap("mrl_mg_batch");
        StubController ctrl = new StubController(map);
        StubLogic logic = new StubLogic(ctrl, mockEnergy(512L, 4L));
        ItemStackHandler in = new ItemStackHandler(1);
        in.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 64));
        logic.setBatchEnable(true);
        logic.forcedEUt = 20L;
        logic.forcedDuration = 32;
        logic.forcedParallel = 2;
        logic.maxOps = 64;
        RecipeSlot slot = new RecipeSlot(0);
        MultiblockRecipeLogic.SlotAllocation alloc = new MultiblockRecipeLogic.SlotAllocation(
                slot, simpleRecipe(), map, in, new FluidTankList(false), 10L, 32, 2);
        assertTrue(logic.overclockAndStartSlot(alloc, 512L));
        assertEquals(2, slot.getParallelCount());
        assertEquals(16, slot.getTotalOperations());
        assertEquals(128, slot.getMaxProgressTime());
        assertEquals(40L, slot.getRecipeEUt());
        assertEquals(16, slot.getItemOutputs().get(0).getCount());
    }

    @Test
    void overclockAndStartSlotShrinksSubTickParallelPreservingOperationsAndEUt() {
        RecipeMap<SimpleRecipeBuilder> map = testMap("mrl_mg_shrink");
        StubController ctrl = new StubController(map);
        StubLogic logic = new StubLogic(ctrl, mockEnergy(512L, 4L));
        ItemStackHandler in = new ItemStackHandler(1);
        in.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 64));
        logic.forcedEUt = 150L;
        logic.forcedDuration = 20;
        logic.forcedParallel = 2;
        logic.maxOps = 64;
        RecipeSlot slot = new RecipeSlot(0);
        MultiblockRecipeLogic.SlotAllocation alloc = new MultiblockRecipeLogic.SlotAllocation(
                slot, simpleRecipe(), map, in, new FluidTankList(false), 75L, 20, 4);
        assertTrue(logic.overclockAndStartSlot(alloc, 250L));
        assertEquals(3, slot.getParallelCount());
        assertEquals(6, slot.getTotalOperations());
        assertEquals(226L, slot.getRecipeEUt());
        assertEquals(20, slot.getMaxProgressTime());
        assertEquals(6, slot.getItemOutputs().get(0).getCount());
    }

    @Test
    void consumeReturnsFalseInvalidateResetsAbilitiesAndInputDelegatorsReturnNonNull() {
        RecipeMap<SimpleRecipeBuilder> map = testMap("mrl_mg_guards");
        StubController ctrl = new StubController(map);
        StubLogic logic = new StubLogic(ctrl, mockEnergy(128L, 1L));
        Recipe recipe = simpleRecipe();
        ItemStackHandler empty = new ItemStackHandler(1);
        FluidTankList fluids = new FluidTankList(false);
        assertFalse(logic.consumeRecipeInputs(recipe, empty, fluids, 1));
        assertFalse(MultiblockRecipeLogic.consumeMultipliedInputs(recipe, empty, fluids, 1));
        assertSame(ctrl.inItems, logic.getInputInventory());
        assertSame(ctrl.inFluids, logic.getInputTank());
        logic.invalidate();
        assertEquals(1, logic.abilitiesInitCalls);
        logic.distinct = false;
        assertSame(ctrl.inFluids, logic.getInputTank());
    }

    private static Recipe simpleRecipe() {
        return RecipeUnitTestFixtures.recipeWithStacks(
                Collections.singletonList(new GTRecipeItemInput(new ItemStack(Items.IRON_INGOT, 1))),
                Collections.emptyList(), Collections.singletonList(new ItemStack(Items.GOLD_INGOT, 1)),
                Collections.emptyList());
    }

    private static IEnergyContainer mockEnergy(long v, long a) {
        IEnergyContainer c = Mockito.mock(IEnergyContainer.class);
        Mockito.when(c.getInputVoltage()).thenReturn(v);
        Mockito.when(c.getInputAmperage()).thenReturn(a);
        return c;
    }

    @SuppressWarnings("unchecked")
    private static RecipeMap<SimpleRecipeBuilder> testMap(String name) {
        RecipeMap<?> existing = RecipeMap.getByName(name);
        return existing != null ? (RecipeMap<SimpleRecipeBuilder>) existing
                : new RecipeMap<>(name, new SimpleRecipeBuilder(), m -> null, 2, 2, 1, 1);
    }

    private static final class StubController extends RecipeMapMultiblockController {
        final ItemStackHandler inItems = new ItemStackHandler(1);
        final FluidTankList inFluids = new FluidTankList(false);
        StubController(RecipeMap<?> map) { super(new ResourceLocation("gregtech", "unit_test_mrl_mg_ctrl"), map); }
        @Override public IItemHandlerModifiable getInputInventory() { return inItems; }
        @Override public IMultipleTankHandler getInputFluidInventory() { return inFluids; }
        @Override public boolean isStructureFormed() { return true; }
        @Override public boolean hasMaintenanceMechanics() { return false; }
        @Override public boolean hasMufflerMechanics() { return false; }
        @Override protected @NotNull StructureDefinition<?> createStructureDefinition() { throw new UnsupportedOperationException(); }
        @Override public ICubeRenderer getBaseTexture(IMultiblockPart sourcePart) { return null; }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity te) { return null; }
    }

    private static final class StubLogic extends MultiblockRecipeLogic {
        private final IEnergyContainer container;
        private final ItemStackHandler outputs = new ItemStackHandler(2);
        private final FluidTankList outFluids = new FluidTankList(false);
        long forcedEUt = 20L;
        int forcedDuration = 32, forcedParallel = 2, maxOps = 64, abilitiesInitCalls;
        boolean distinct = true;
        StubLogic(StubController c, IEnergyContainer e) { super(c); this.container = e; }
        @Override protected boolean shouldUseDistinctInputBuses() { return distinct; }
        @Override public void onAbilitiesInitialized() { abilitiesInitCalls++; super.onAbilitiesInitialized(); }
        @Override protected int getMaxRecipeOperations(@NotNull Recipe r) { return maxOps; }
        @Override protected void runOverclockPipeline(@NotNull Recipe r, long baseEUt, int d, int oc, long maxV, @NotNull OCParams p, @NotNull OCResult res) {
            res.init(forcedEUt, forcedDuration, forcedParallel, forcedEUt * Math.max(1, forcedParallel));
        }
        @Override public IEnergyContainer getEnergyContainer() { return container; }
        @Override protected long getEnergyStored() { return 100_000L; }
        @Override protected long getEnergyCapacity() { return 100_000L; }
        @Override protected boolean drawEnergy(long e, boolean sim) { return true; }
        @Override protected IItemHandlerModifiable getOutputInventory() { return outputs; }
        @Override protected IMultipleTankHandler getOutputTank() { return outFluids; }
    }
}
