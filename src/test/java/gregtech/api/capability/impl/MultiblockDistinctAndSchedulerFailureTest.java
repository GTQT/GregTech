package gregtech.api.capability.impl;

import gregtech.api.GregTechAPI;
import gregtech.api.capability.IMultipleTankHandler;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.IMultiblockPart;
import gregtech.api.metatileentity.multiblock.RecipeMapMultiblockController;
import gregtech.api.pattern.element.StructureDefinition;
import gregtech.api.recipes.RecipeMap;
import gregtech.api.recipes.builders.SimpleRecipeBuilder;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.client.renderer.ICubeRenderer;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemStackHandler;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class MultiblockDistinctAndSchedulerFailureTest {

    private static MarkerMaterialRegistry prevMarkerRegistry;
    private static Material prevStone;

    @BeforeAll
    static void initMarker() {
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
    static void restoreMarker() {
        Materials.Stone = prevStone;
        GregTechAPI.markerMaterialRegistry = prevMarkerRegistry;
    }

    @Test
    void emptyDistinctSearchClearsStaleLowPowerFailure() {
        RecipeMap<SimpleRecipeBuilder> map = testRecipeMap("m2_distinct_empty_clear");
        ItemStackHandler bus0 = new ItemStackHandler(1);
        ItemStackHandler bus1 = new ItemStackHandler(1);
        StubController controller = new StubController(map);
        StubMultiblockLogic logic = new StubMultiblockLogic(controller, map, Arrays.asList(bus0, bus1));

        logic.recordFailure(RecipeFailureCode.LOW_POWER);
        assertEquals(RecipeFailureCode.LOW_POWER, logic.getRecipeFailure().getCode());

        logic.trySearchNewRecipe();

        assertEquals(RecipeFailureCode.NO_RECIPE, logic.getRecipeFailure().getCode());
    }

    @Test
    void laterEmptyDistinctBusDoesNotClobberEarlierBusFailure() {
        RecipeMap<SimpleRecipeBuilder> map = testRecipeMap("m2_distinct_preserve");
        map.recipeBuilder()
                .inputs(new ItemStack(Items.IRON_INGOT, 1))
                .outputs(new ItemStack(Items.GOLD_INGOT, 1))
                .duration(20)
                .EUt(30)
                .buildAndRegister();

        ItemStackHandler bus0 = new ItemStackHandler(1);
        bus0.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 1));
        ItemStackHandler bus1 = new ItemStackHandler(1);

        StubController controller = new StubController(map);
        StubMultiblockLogic logic = new StubMultiblockLogic(controller, map, Arrays.asList(bus0, bus1));
        logic.energyStored = 0L;

        logic.trySearchNewRecipe();

        assertEquals(RecipeFailureCode.LOW_POWER, logic.getRecipeFailure().getCode());

        bus0.setStackInSlot(0, ItemStack.EMPTY);
        logic.invalidatedInputList.clear();
        logic.trySearchNewRecipe();

        assertEquals(RecipeFailureCode.NO_RECIPE, logic.getRecipeFailure().getCode());
    }

    @Test
    void crossRecipeStartupEnergyShortageOverridesStaleCustomFailure() {
        RecipeMap<SimpleRecipeBuilder> map = testRecipeMap("m2_scheduler_energy_override");
        StubController controller = new StubController(map);
        StubMultiblockLogic logic = new StubMultiblockLogic(controller, map, Collections.emptyList());

        logic.setWhyFailed("Missing required Hypercooler cooling fluid!");
        assertEquals(RecipeFailureCode.CUSTOM, logic.getRecipeFailure().getCode());

        logic.energyStored = 0L;
        assertFalse(logic.canStartCrossRecipeSlot(128L));
        assertTrue(logic.isHasNotEnoughEnergy());
        assertEquals(RecipeFailureCode.LOW_POWER, logic.getRecipeFailure().getCode());

        logic.energyStored = 10_000L;
        assertTrue(logic.canStartCrossRecipeSlot(128L));
        assertFalse(logic.isHasNotEnoughEnergy());
    }

    @SuppressWarnings("unchecked")
    private static RecipeMap<SimpleRecipeBuilder> testRecipeMap(String name) {
        RecipeMap<?> existing = RecipeMap.getByName(name);
        if (existing != null) {
            return (RecipeMap<SimpleRecipeBuilder>) existing;
        }
        return new RecipeMap<>(name, new SimpleRecipeBuilder(), m -> null, 3, 3, 1, 1);
    }

    private static final class StubController extends RecipeMapMultiblockController {

        StubController(RecipeMap<?> map) {
            super(new ResourceLocation("gregtech", "unit_test_m2_ctrl"), map);
        }

        @Override public boolean isStructureFormed() { return true; }
        @Override public boolean hasMaintenanceMechanics() { return false; }
        @Override public boolean hasMufflerMechanics() { return false; }
        @Override public boolean isDistinct() { return true; }
        @Override protected @NotNull StructureDefinition<?> createStructureDefinition() { throw new UnsupportedOperationException(); }
        @Override public ICubeRenderer getBaseTexture(IMultiblockPart sourcePart) { return null; }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity tileEntity) { return null; }
    }

    private static final class StubMultiblockLogic extends MultiblockRecipeLogic {

        private final RecipeMap<?> map;
        private final List<IItemHandlerModifiable> buses;
        private final ItemStackHandler outputItems = new ItemStackHandler(2);
        private final FluidTankList emptyFluids = new FluidTankList(false);
        long energyStored = 10_000L;

        StubMultiblockLogic(RecipeMapMultiblockController controller, RecipeMap<?> map,
                            List<IItemHandlerModifiable> buses) {
            super(controller);
            this.map = map;
            this.buses = buses;
        }

        void recordFailure(RecipeFailureCode code) {
            setRecipeFailure(code);
        }

        @Override public boolean usesParallelScheduler() { return false; }
        @Override protected boolean shouldUseDistinctInputBuses() { return true; }
        @Override protected short getHatchColorsMask() { return 0; }
        @Override protected @NotNull List<IItemHandlerModifiable> getInputBuses() { return buses; }
        @Override protected @Nullable RecipeMap<?> getRecipeMapForInput(IItemHandler bus) { return map; }
        @Override protected IMultipleTankHandler getInputTank(IItemHandler bus) { return emptyFluids; }
        @Override protected IItemHandlerModifiable getOutputInventory() { return outputItems; }
        @Override protected IMultipleTankHandler getOutputTank() { return emptyFluids; }
        @Override public long getMaxVoltage() { return 128L; }
        @Override protected long getEnergyInputPerSecond() { return 0L; }
        @Override protected long getEnergyStored() { return energyStored; }
        @Override protected long getEnergyCapacity() { return 100_000L; }
        @Override protected boolean drawEnergy(long recipeEUt, boolean simulate) { return energyStored >= recipeEUt; }
    }
}
