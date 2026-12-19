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
import gregtech.api.recipes.logic.CrossRecipeParallelScheduler;
import gregtech.api.recipes.logic.IRecipeCondition;
import gregtech.api.recipes.logic.OCParams;
import gregtech.api.recipes.logic.OCResult;
import gregtech.api.recipes.logic.RecipeExecutionContext;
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
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class MultiblockRecipeLogicSlotMutantTest {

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
    void getOrCreateSchedulerConfiguresThreadedAndCrossRecipeModes() {
        StubController ctrl = new StubController(testMap("mrl_slot_sched"));
        StubLogic logic = new StubLogic(ctrl, mockEnergy(128L, 4L));
        logic.setParallelLimit(4);
        logic.setThreadLimit(3);
        CrossRecipeParallelScheduler threaded = logic.getOrCreateScheduler();
        assertSame(threaded, logic.getOrCreateScheduler());
        assertEquals(128L, threaded.getMaxVoltage());
        assertEquals(512L, threaded.getTotalPowerBudget());
        assertEquals(12, threaded.getParallelLimit());
        assertEquals(3, threaded.getMaxSlots());
        assertEquals(4, threaded.getPerSlotParallelCap());
        logic.crossRecipe = true;
        logic.getOrCreateScheduler();
        assertEquals(4, threaded.getParallelLimit());
        assertEquals(0, threaded.getMaxSlots());
        assertEquals(0, threaded.getPerSlotParallelCap());
    }

    @Test
    void overclockAndStartSlotHandlesBatchMultiplyOutputsStartHookAndNotify() {
        RecipeMap<SimpleRecipeBuilder> map = testMap("mrl_slot_batch");
        StubController ctrl = new StubController(map);
        StubLogic logic = new StubLogic(ctrl, mockEnergy(128L, 4L));
        Recipe recipe = simpleRecipe();
        ItemStackHandler in = new ItemStackHandler(1);
        in.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 64));
        logic.setBatchEnable(true);
        AtomicInteger started = new AtomicInteger();
        logic.addRecipeCondition(new IRecipeCondition() {
            @Override public @NotNull String getConditionId() { return "slot_start"; }
            @Override public void onRecipeStart(@NotNull RecipeExecutionContext ctx) { started.incrementAndGet(); }
        });
        RecipeSlot slot = new RecipeSlot(0);
        MultiblockRecipeLogic.SlotAllocation alloc = new MultiblockRecipeLogic.SlotAllocation(
                slot, recipe, map, in, new FluidTankList(false), 32L, 20, 2);
        assertTrue(logic.overclockAndStartSlot(alloc, 256L));
        assertEquals(1, ctrl.notified);
        assertEquals(1, started.get());
        assertEquals(12, slot.getTotalOperations());
        assertEquals(120, slot.getMaxProgressTime());
        assertEquals(12, slot.getItemOutputs().get(0).getCount());
    }

    @Test
    void overclockAndStartSlotHandlesNoMultiplyPowerAndOutputFullAndZeroEut() {
        RecipeMap<SimpleRecipeBuilder> map = testMap("mrl_slot_fail");
        StubController ctrl = new StubController(map);
        StubLogic logic = new StubLogic(ctrl, mockEnergy(128L, 4L));
        ItemStackHandler in = new ItemStackHandler(1);
        in.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 8));
        MultiblockRecipeLogic.SlotAllocation alloc = new MultiblockRecipeLogic.SlotAllocation(
                new RecipeSlot(0), simpleRecipe(), map, in, new FluidTankList(false), 32L, 20, 2);
        logic.forcedEUt = 1L;
        logic.forcedParallel = 8;
        assertFalse(logic.overclockAndStartSlot(alloc, 4L));
        logic.forcedParallel = 1;
        logic.forcedEUt = 32L;
        logic.outputs.setStackInSlot(0, new ItemStack(Items.STICK, 64));
        logic.outputs.setStackInSlot(1, new ItemStack(Items.STICK, 64));
        assertFalse(logic.overclockAndStartSlot(alloc, 256L));
        assertEquals(RecipeFailureCode.OUTPUT_FULL, logic.getRecipeFailure().getCode());
        logic.outputs.setStackInSlot(0, ItemStack.EMPTY);
        logic.outputs.setStackInSlot(1, ItemStack.EMPTY);
        logic.multiplyPower = false;
        assertTrue(logic.overclockAndStartSlot(alloc, 10L));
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
                : new RecipeMap<>(name, new SimpleRecipeBuilder(), m -> null, 3, 2, 1, 1);
    }

    private static final class StubController extends RecipeMapMultiblockController {
        int notified;
        StubController(RecipeMap<?> map) { super(new ResourceLocation("gregtech", "unit_test_mrl_slot_ctrl"), map); }
        @Override public void addNotifiedInput(Object input) { notified++; }
        @Override public boolean isStructureFormed() { return true; }
        @Override public boolean hasMaintenanceMechanics() { return false; }
        @Override public boolean hasMufflerMechanics() { return false; }
        @Override protected @NotNull StructureDefinition<?> createStructureDefinition() { throw new UnsupportedOperationException(); }
        @Override public ICubeRenderer getBaseTexture(IMultiblockPart sourcePart) { return null; }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity te) { return null; }
    }

    private static final class StubLogic extends MultiblockRecipeLogic {
        private final IEnergyContainer container;
        final ItemStackHandler outputs = new ItemStackHandler(2);
        final FluidTankList fluids = new FluidTankList(false);
        boolean crossRecipe, multiplyPower = true;
        long forcedEUt = 32L;
        int forcedDuration = 20, forcedParallel = 1, maxOps = 16;
        StubLogic(StubController c, IEnergyContainer e) { super(c); this.container = e; }
        @Override public boolean isCrossRecipeParallelEnabled() { return crossRecipe; }
        @Override protected boolean shouldParallelMultiplyPower() { return multiplyPower; }
        @Override protected int getMaxRecipeOperations(@NotNull Recipe r) { return maxOps; }
        @Override protected void runOverclockPipeline(@NotNull Recipe r, long baseEUt, int d, int oc, long maxV, @NotNull OCParams p, @NotNull OCResult res) {
            res.init(forcedEUt, forcedDuration, forcedParallel, forcedEUt * Math.max(1, forcedParallel));
        }
        @Override public IEnergyContainer getEnergyContainer() { return container; }
        @Override protected long getEnergyStored() { return 100_000L; }
        @Override protected long getEnergyCapacity() { return 100_000L; }
        @Override protected boolean drawEnergy(long e, boolean sim) { return true; }
        @Override protected IItemHandlerModifiable getOutputInventory() { return outputs; }
        @Override protected IMultipleTankHandler getOutputTank() { return fluids; }
    }
}
