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
import gregtech.api.recipes.properties.RecipePropertyStorage;
import gregtech.api.recipes.properties.RecipePropertyStorageImpl;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.client.renderer.ICubeRenderer;
import gregtech.common.ConfigHolder;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Tuple;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemStackHandler;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class MultiblockRecipeLogicOverclockTest {

    private static MarkerMaterialRegistry prevMarkerRegistry;
    private static Material prevStone;
    private final boolean prevEnableMaintenance = ConfigHolder.machines.enableMaintenance;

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

    @AfterEach
    void restoreConfig() { ConfigHolder.machines.enableMaintenance = prevEnableMaintenance; }

    @Test
    void overclockAndStartSlotRecomputesEUtWhenInputParallelShrinks() {
        RecipeMap<SimpleRecipeBuilder> map = testMap("mrl_oc_shrink");
        Recipe recipe = RecipeUnitTestFixtures.recipeWithStacks(
                Collections.singletonList(new GTRecipeItemInput(new ItemStack(Items.IRON_INGOT, 1))),
                Collections.emptyList(),
                Collections.singletonList(new ItemStack(Items.GOLD_INGOT, 1)),
                Collections.emptyList());
        ItemStackHandler input = new ItemStackHandler(1);
        input.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 8));
        StubLogic logic = new StubLogic(new StubController(map));
        logic.forcedEUt = 400L;
        logic.forcedDuration = 20;
        logic.forcedParallel = 1;
        logic.energyStored = 10_000L;

        RecipeSlot slot = new RecipeSlot(0);
        MultiblockRecipeLogic.SlotAllocation alloc = new MultiblockRecipeLogic.SlotAllocation(
                slot, recipe, map, input, new FluidTankList(false), 100L, 20, 4);

        assertTrue(logic.overclockAndStartSlot(alloc, 250L));
        assertEquals(2, slot.getParallelCount());
        assertEquals(200L, slot.getRecipeEUt());
    }

    @Test
    void overclockAndStartSlotRejectsPoweredRecipeWhenBudgetBelowSubTick() {
        RecipeMap<SimpleRecipeBuilder> map = testMap("mrl_oc_zero_eut");
        Recipe recipe = RecipeUnitTestFixtures.recipeWithStacks(
                Collections.singletonList(new GTRecipeItemInput(new ItemStack(Items.IRON_INGOT, 1))),
                Collections.emptyList(),
                Collections.singletonList(new ItemStack(Items.GOLD_INGOT, 1)),
                Collections.emptyList());
        ItemStackHandler input = new ItemStackHandler(1);
        input.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 64));
        StubLogic logic = new StubLogic(new StubController(map));
        logic.forcedEUt = 1L;
        logic.forcedDuration = 1;
        logic.forcedParallel = 8;
        logic.energyStored = 10_000L;

        RecipeSlot slot = new RecipeSlot(0);
        MultiblockRecipeLogic.SlotAllocation alloc = new MultiblockRecipeLogic.SlotAllocation(
                slot, recipe, map, input, new FluidTankList(false), 1L, 20, 4);

        assertFalse(logic.overclockAndStartSlot(alloc, 4L));
    }

    @Test
    void modifyOverclockPreAndPostClampDurationToPositiveIntRange() {
        ConfigHolder.machines.enableMaintenance = true;
        StubLogic logic = new StubLogic(new StubController(testMap("mrl_oc_maint")));
        RecipePropertyStorage storage = new RecipePropertyStorageImpl();

        logic.maintenanceTuple = new Tuple<>(0, 0.2D);
        OCParams tinyParams = new OCParams();
        tinyParams.initialize(32L, 1, 0);
        logic.modifyOverclockPre(tinyParams, storage);
        assertEquals(1, tinyParams.duration());

        logic.maintenanceTuple = new Tuple<>(0, 5.0D);
        OCParams hugeParams = new OCParams();
        hugeParams.initialize(32L, 1_000_000_000, 0);
        logic.modifyOverclockPre(hugeParams, storage);
        assertEquals(Integer.MAX_VALUE, hugeParams.duration());

        logic.maintenanceTuple = new Tuple<>(5, 1.0D);
        OCResult hugeResult = new OCResult();
        hugeResult.init(32L, 2_000_000_000);
        logic.modifyOverclockPost(hugeResult, storage);
        assertEquals(Integer.MAX_VALUE, hugeResult.duration());
    }

    @SuppressWarnings("unchecked")
    private static RecipeMap<SimpleRecipeBuilder> testMap(String name) {
        RecipeMap<?> existing = RecipeMap.getByName(name);
        return existing != null ? (RecipeMap<SimpleRecipeBuilder>) existing
                : new RecipeMap<>(name, new SimpleRecipeBuilder(), m -> null, 2, 2, 0, 0);
    }

    private static final class StubController extends RecipeMapMultiblockController {

        StubController(RecipeMap<?> map) {
            super(new ResourceLocation("gregtech", "unit_test_mrl_oc_ctrl"), map);
        }

        @Override public boolean isStructureFormed() { return true; }
        @Override public boolean hasMaintenanceMechanics() { return false; }
        @Override public boolean hasMufflerMechanics() { return false; }
        @Override protected @NotNull StructureDefinition<?> createStructureDefinition() { throw new UnsupportedOperationException(); }
        @Override public ICubeRenderer getBaseTexture(IMultiblockPart sourcePart) { return null; }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity tileEntity) { return null; }
    }

    private static final class StubLogic extends MultiblockRecipeLogic {

        private final ItemStackHandler outputItems = new ItemStackHandler(4);
        private final FluidTankList emptyFluids = new FluidTankList(false);
        long energyStored = 10_000L;
        long forcedEUt;
        int forcedDuration = 20;
        int forcedParallel;
        Tuple<Integer, Double> maintenanceTuple = new Tuple<>(0, 1.0D);

        StubLogic(RecipeMapMultiblockController controller) { super(controller); }

        @Override
        protected void runOverclockPipeline(@NotNull Recipe recipe, long baseEUt, int baseDuration, int ocAmount,
                                            long maxVoltage, @NotNull OCParams params, @NotNull OCResult result) {
            result.init(forcedEUt, forcedDuration, forcedParallel, forcedEUt * Math.max(1, forcedParallel));
        }

        @Override protected @NotNull Tuple<Integer, Double> getMaintenanceValues() { return maintenanceTuple; }
        @Override public IEnergyContainer getEnergyContainer() { return Mockito.mock(IEnergyContainer.class); }
        @Override protected long getEnergyStored() { return energyStored; }
        @Override protected long getEnergyCapacity() { return 100_000L; }
        @Override protected boolean drawEnergy(long recipeEUt, boolean simulate) { return energyStored >= recipeEUt; }
        @Override protected IItemHandlerModifiable getOutputInventory() { return outputItems; }
        @Override protected IMultipleTankHandler getOutputTank() { return emptyFluids; }
    }
}
