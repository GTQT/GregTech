package gregtech.api.capability.impl;

import gregtech.api.GTValues;
import gregtech.api.capability.IHeatable;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.HeatMultiblockController;
import gregtech.api.metatileentity.multiblock.IMultiblockPart;
import gregtech.api.pattern.element.StructureDefinition;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.ingredients.GTRecipeItemInput;
import gregtech.api.recipes.properties.RecipePropertyStorageImpl;
import gregtech.api.recipes.properties.impl.HeatProperty;
import gregtech.api.recipes.properties.impl.TemperatureProperty;
import gregtech.client.renderer.ICubeRenderer;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityHeatHatch;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.HeatConductorTestSupport;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.items.ItemStackHandler;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static gregtech.api.capability.GregtechCapabilities.CAPABILITY_HEAT_CONTAINER;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith({ HeadlessMteTestExtension.class, HeatConductorTestSupport.class })
class HeatMultiblockQualificationTest {

    private final Controller controller = new Controller();
    private final HeatMultiblockRecipeLogic logic = (HeatMultiblockRecipeLogic) controller.getRecipeMapWorkable();
    private final ItemStackHandler items = new ItemStackHandler(1);
    private final FluidTankList fluids = new FluidTankList(false);

    @Test
    void aTraceOfHotHeatCannotQualifyCoolInventoryOrBuyAnOverclock() {
        hatch(1, 1673);
        hatch(100_000, 673);
        Recipe hot = recipe(873, 10, 20);
        assertEquals(1, controller.getUsableHeat(873));
        assertFalse(logic.checkRecipe(hot));
        assertFalse(logic.prepareRecipe(hot, items, fluids));
        assertEquals(RecipeFailureCode.LOW_HEAT, logic.getRecipeFailure().getCode());
        assertEquals(1, items.getStackInSlot(0).getCount());
        Recipe ordinary = recipe(673, 1, 20);
        assertTrue(logic.prepareRecipe(ordinary, items, fluids));
        assertEquals(673, logic.recipeOperatingTemperature);
        assertEquals(GTValues.V[GTValues.LV], logic.getMaxVoltage());
        assertEquals(20, logic.getMaxProgress());
        assertEquals(1, logic.getInfoProviderEUt());
    }

    @Test
    void oneTickPassesEligibilityButThreeTicksAreNeededBeforeConsumingInputs() {
        IHeatable heat = hatch(29, 673);
        Recipe recipe = recipe(673, 20, 20);
        logic.setEnergyEfficiency(0.5);
        assertTrue(logic.checkRecipe(recipe));
        assertFalse(logic.prepareRecipe(recipe, items, fluids));
        assertEquals(RecipeFailureCode.LOW_HEAT, logic.getRecipeFailure().getCode());
        assertEquals(Collections.singletonList("10"), logic.getRecipeFailure().getArgs());
        assertEquals(1, items.getStackInSlot(0).getCount());
        assertEquals(29, heat.getHeatStored());
        assertEquals(1, heat.transferHeat(1, 673));
        assertTrue(logic.prepareRecipe(recipe, items, fluids));
        assertTrue(items.getStackInSlot(0).isEmpty());
        assertEquals(30, heat.getHeatStored());
    }

    @Test
    void lossOfTheLockedTemperaturePausesUntilThatGradeReturns() {
        IHeatable hot = hatch(30, 873);
        IHeatable cool = hatch(100_000, 673);
        assertTrue(logic.prepareRecipe(recipe(673, 10, 100), items, fluids));
        assertEquals(873, logic.recipeOperatingTemperature);
        assertTrue(logic.getMaxProgress() < 100);
        for (int tick = 0; tick < 3; tick++) logic.updateRecipeProgress();
        assertEquals(0, hot.getHeatStored());
        assertEquals(4, logic.getProgress());
        logic.updateRecipeProgress();
        assertTrue(logic.isPaused());
        assertEquals(4, logic.getProgress());
        assertEquals(RecipeFailureCode.LOW_HEAT, logic.getRecipeFailure().getCode());
        assertEquals(100_000, cool.getHeatStored());
        assertEquals(10, hot.transferHeat(10, 873));
        logic.updateRecipeProgress();
        assertFalse(logic.isPaused());
        assertEquals(5, logic.getProgress());
        assertTrue(logic.getRecipeFailure().isNone());
        assertEquals(100_000, cool.getHeatStored());
    }

    @Test
    void shortRecipesReserveOnlyTheirDurationAndReleaseTheLockOnCompletion() {
        IHeatable heat = hatch(20, 673);
        assertTrue(logic.prepareRecipe(recipe(673, 10, 2), items, fluids));
        assertEquals(673, logic.recipeOperatingTemperature);
        assertEquals(2, logic.getMaxProgress());
        logic.updateRecipeProgress();
        assertEquals(10, heat.getHeatStored());
        logic.updateRecipeProgress();
        assertEquals(0, heat.getHeatStored());
        assertEquals(0, logic.getProgress());
        assertEquals(0, logic.recipeOperatingTemperature);
    }

    @Test
    void persistedLockSurvivesReloadAndOldSavesUseTheRecipeMinimum() {
        hatch(100, 873);
        assertTrue(logic.prepareRecipe(recipe(673, 10, 100), items, fluids));
        NBTTagCompound tag = logic.serializeNBT();
        assertEquals(873, tag.getInteger("recipeOperatingTemperature"));
        HeatMultiblockRecipeLogic restored = new HeatMultiblockRecipeLogic(controller);
        restored.deserializeNBT(tag);
        assertEquals(873, restored.recipeOperatingTemperature);
        assertEquals(673, restored.recipeTemperature);
        tag.removeTag("recipeOperatingTemperature");
        restored.deserializeNBT(tag);
        assertEquals(673, restored.recipeOperatingTemperature);
    }

    @Test
    void simulationAndCommitShareTheDebitAcrossLegacyAndReceiverHatches() {
        IHeatable receiver = hatch(2, 673);
        IHeatable legacy = mock(IHeatable.class);
        when(legacy.getTemperature()).thenReturn(673);
        when(legacy.getHeatStored()).thenReturn(20L);
        when(legacy.changeHeat(-8L)).thenReturn(-8L);
        controller.hatches.add(legacy);
        assertEquals(22, controller.getUsableHeat(673));
        assertTrue(controller.consumeQualifiedHeat(10, 673, true));
        verify(legacy, never()).changeHeat(-8L);
        assertEquals(2, receiver.getHeatStored());
        assertTrue(controller.consumeQualifiedHeat(10, 673, false));
        verify(legacy).changeHeat(-8L);
        assertEquals(0, receiver.getHeatStored());
    }

    @Test
    void explicitZeroHeatRequiresNoReserveOrDebit() {
        IHeatable heat = hatch(1, 673);
        Recipe recipe = recipe(673, 0, 20);
        assertTrue(logic.checkRecipe(recipe));
        assertTrue(logic.prepareRecipe(recipe, items, fluids));
        assertTrue(items.getStackInSlot(0).isEmpty());
        assertEquals(0, logic.getInfoProviderEUt());
        logic.updateRecipeProgress();
        assertFalse(logic.isPaused());
        assertEquals(2, logic.getProgress());
        assertEquals(1, heat.getHeatStored());
    }

    private IHeatable hatch(long amount, int temperature) {
        MetaTileEntityHeatHatch hatch = new MetaTileEntityHeatHatch(
                new ResourceLocation("gregtech", "test_heat_input"), GTValues.UV, false);
        IHeatable receiver = hatch.getCapability(CAPABILITY_HEAT_CONTAINER, null);
        assertEquals(amount, receiver.transferHeat(amount, temperature));
        controller.hatches.add(receiver);
        return receiver;
    }

    private Recipe recipe(int temperature, int heat, int duration) {
        RecipePropertyStorageImpl properties = new RecipePropertyStorageImpl();
        properties.store(TemperatureProperty.getInstance(), temperature);
        properties.store(HeatProperty.getInstance(), heat);
        items.setStackInSlot(0, new ItemStack(Items.IRON_INGOT));
        return RecipeUnitTestFixtures.recipe(Collections.singletonList(
                new GTRecipeItemInput(new ItemStack(Items.IRON_INGOT))), duration, 1, properties);
    }

    private static final class Controller extends HeatMultiblockController {
        private final List<IHeatable> hatches = new ArrayList<>();
        Controller() { super(new ResourceLocation("gregtech", "test_thermal_controller"), null); }
        @Override public List<IHeatable> getHeatHatch() { return hatches; }
        @Override public boolean isStructureFormed() { return true; }
        @Override protected @NotNull StructureDefinition<?> createStructureDefinition() {
            throw new UnsupportedOperationException();
        }
        @Override public ICubeRenderer getBaseTexture(IMultiblockPart part) { return null; }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity tile) { return this; }
    }
}
