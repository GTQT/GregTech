package gregtech.api.capability.impl;

import gregtech.api.GregTechAPI;
import gregtech.api.capability.IEnergyContainer;
import gregtech.api.capability.IMultipleTankHandler;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.RecipeMap;
import gregtech.api.recipes.builders.SimpleRecipeBuilder;
import gregtech.api.recipes.logic.IRecipeCondition;
import gregtech.api.recipes.logic.RecipeExecutionContext;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.common.ConfigHolder;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemStackHandler;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class AbstractRecipeLogicExecutionTest {

    private static MarkerMaterialRegistry prevMarkerRegistry;
    private static Material prevStone;
    private final boolean prevResetOnPowerLoss = ConfigHolder.machines.resetRecipeOnPowerLoss;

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
    void restoreConfig() {
        ConfigHolder.machines.resetRecipeOnPowerLoss = prevResetOnPowerLoss;
    }

    @Test
    void drawEnergyAndHasEnoughPowerPreventOverflowAndNaNEfficiency() {
        IEnergyContainer container = Mockito.mock(IEnergyContainer.class);
        StubLogic logic = new StubLogic(container, null);
        logic.stored = Long.MAX_VALUE - 5L;
        logic.capacity = Long.MAX_VALUE;
        logic.consumes = false;
        assertFalse(logic.drawEnergy(10L, false));
        assertFalse(logic.hasEnoughPower(-10L, 20));
        assertFalse(logic.hasEnoughPower(Long.MIN_VALUE, 20));

        logic.consumes = true;
        logic.stored = Long.MAX_VALUE;
        assertFalse(logic.drawEnergy(Long.MIN_VALUE, false));
        logic.setEnergyEfficiency(Double.NaN);
        assertEquals(100L, logic.appendEfficiency(100L));
        logic.setEnergyEfficiency(1.0D);
        assertEquals(Long.MAX_VALUE - 1L, logic.appendEfficiency(Long.MAX_VALUE - 1L));
    }

    @Test
    void updateRecipeProgressGuards19xOverflowAndPausesZeroEut() {
        ConfigHolder.machines.resetRecipeOnPowerLoss = false;
        IEnergyContainer container = Mockito.mock(IEnergyContainer.class);
        StubLogic logic = new StubLogic(container, null);
        logic.stored = Long.MAX_VALUE;
        logic.capacity = Long.MAX_VALUE;
        logic.inputPerSec = 100L;
        logic.setProgressTime(2);
        logic.setMaxProgress(20);
        logic.setRecipeEUt(Long.MAX_VALUE / 10L);
        logic.hasNotEnoughEnergy = true;
        logic.updateRecipeProgress();
        assertTrue(logic.isHasNotEnoughEnergy());
        assertEquals(3, logic.getProgress());

        logic.setRecipeEUt(0L);
        logic.setCanRecipeProgress(false);
        logic.updateRecipeProgress();
        assertTrue(logic.isPaused());
        assertEquals(1, logic.getProgress());
    }

    @Test
    void updateRecipeProgressHandlesEnergyShortageWithPauseCondition() {
        ConfigHolder.machines.resetRecipeOnPowerLoss = false;
        IEnergyContainer container = Mockito.mock(IEnergyContainer.class);
        StubLogic logic = new StubLogic(container, null);
        logic.stored = 0L;
        logic.capacity = 1000L;
        logic.setProgressTime(5);
        logic.setMaxProgress(20);
        logic.setRecipeEUt(64L);
        logic.addRecipeCondition(new IRecipeCondition() {
            @Override public @NotNull String getConditionId() { return "test_pause"; }
            @Override public @NotNull TickFailureAction onTickFailed(@NotNull RecipeExecutionContext ctx, boolean e) {
                return TickFailureAction.PAUSE;
            }
        });

        logic.updateRecipeProgress();
        assertTrue(logic.isHasNotEnoughEnergy());
        assertTrue(logic.isPaused());
        assertEquals(5, logic.getProgress());
        assertEquals(RecipeFailureCode.LOW_POWER, logic.getRecipeFailure().getCode());
    }

    @Test
    void prepareRecipeClampsOverflowingSpeedBonusDuration() {
        RecipeMap<SimpleRecipeBuilder> map = testMap("arl_exec_speed_clamp");
        Recipe recipe = RecipeUnitTestFixtures.recipe(1_000_000_000, 32L);
        StubLogic logic = new StubLogic(Mockito.mock(IEnergyContainer.class), map);
        logic.stored = 10_000L;
        logic.capacity = 10_000L;
        logic.setSpeedBonus(3.0D);
        logic.setEUDiscount(0.5D);

        assertTrue(logic.prepareRecipe(recipe));
        assertEquals(Integer.MAX_VALUE, logic.getMaxProgress());
        assertEquals(16L, logic.getRecipeEUt());
    }

    @SuppressWarnings("unchecked")
    private static RecipeMap<SimpleRecipeBuilder> testMap(String name) {
        RecipeMap<?> existing = RecipeMap.getByName(name);
        return existing != null ? (RecipeMap<SimpleRecipeBuilder>) existing
                : new RecipeMap<>(name, new SimpleRecipeBuilder(), m -> null, 1, 1, 0, 0);
    }

    private static final class StubMetaTileEntity extends MetaTileEntity {

        StubMetaTileEntity() {
            super(new ResourceLocation("gregtech", "unit_test_arl_exec_mte"));
        }

        @Override public @NotNull ItemStack getStackForm(int amount) { return ItemStack.EMPTY; }
        @Override public void noticePlayer(String message) {}
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity tileEntity) {
            return new StubMetaTileEntity();
        }
    }

    private static final class StubLogic extends AbstractRecipeLogic {

        private final IEnergyContainer container;
        private final ItemStackHandler items = new ItemStackHandler(1);
        private final FluidTankList fluids = new FluidTankList(false);
        long stored;
        long capacity;
        long inputPerSec;
        boolean consumes = true;

        StubLogic(IEnergyContainer container, RecipeMap<?> map) {
            super(new StubMetaTileEntity(), map);
            this.container = container;
        }

        @Override protected IEnergyContainer getEnergyContainer() { return container; }
        @Override protected long getEnergyStored() { return stored; }
        @Override protected long getEnergyCapacity() { return capacity; }
        @Override protected long getEnergyInputPerSecond() { return inputPerSec; }
        @Override public boolean consumesEnergy() { return consumes; }
        @Override protected IItemHandlerModifiable getInputInventory() { return items; }
        @Override protected IItemHandlerModifiable getOutputInventory() { return items; }
        @Override protected IMultipleTankHandler getInputTank() { return fluids; }
        @Override protected IMultipleTankHandler getOutputTank() { return fluids; }
    }
}
