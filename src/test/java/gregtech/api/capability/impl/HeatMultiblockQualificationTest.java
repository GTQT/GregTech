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

@ExtendWith({ HeadlessMteTestExtension.class, HeatConductorTestSupport.class })
class HeatMultiblockQualificationTest {

    private final Controller controller = new Controller();
    private final HeatMultiblockRecipeLogic logic = (HeatMultiblockRecipeLogic) controller.getRecipeMapWorkable();
    private final ItemStackHandler items = new ItemStackHandler(1);
    private final FluidTankList fluids = new FluidTankList(false);

    @Test
    void aTraceOfHotHeatCannotQualifyCoolInventoryOrBuyAnOverclock() {
        hatch(0, 1673).setHeatStored(1);
        hatch(512, 673);
        Recipe hot = recipe(873, 10, 20);
        assertEquals(0, controller.getUsableHeat(873));
        assertFalse(logic.checkRecipe(hot));
        assertFalse(logic.prepareRecipe(hot, items, fluids));
        assertEquals(RecipeFailureCode.LOW_TEMPERATURE, logic.getRecipeFailure().getCode());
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
        HeatContainerHandler heat = hatch(29, 673);
        Recipe recipe = recipe(673, 20, 20);
        logic.setEnergyEfficiency(0.5);
        assertTrue(logic.checkRecipe(recipe));
        assertFalse(logic.prepareRecipe(recipe, items, fluids));
        assertEquals(RecipeFailureCode.LOW_HEAT, logic.getRecipeFailure().getCode());
        assertEquals(Collections.singletonList("10"), logic.getRecipeFailure().getArgs());
        assertEquals(1, items.getStackInSlot(0).getCount());
        assertEquals(29, heat.getUsableHeat(673));
        assertEquals(1, heat.transferHeat(1, 673));
        assertTrue(logic.prepareRecipe(recipe, items, fluids));
        assertTrue(items.getStackInSlot(0).isEmpty());
        assertEquals(30, heat.getUsableHeat(673));
    }

    @Test
    void lossOfTheLockedTemperaturePausesUntilThatGradeReturns() {
        HeatContainerHandler hot = hatch(30, 873);
        HeatContainerHandler cool = hatch(512, 673);
        assertTrue(logic.prepareRecipe(recipe(673, 10, 100), items, fluids));
        assertEquals(873, logic.recipeOperatingTemperature);
        assertTrue(logic.getMaxProgress() < 100);
        for (int tick = 0; tick < 3; tick++) logic.updateRecipeProgress();
        assertEquals(0, hot.getUsableHeat(873));
        assertEquals(4, logic.getProgress());
        logic.updateRecipeProgress();
        assertTrue(logic.isPaused());
        assertEquals(4, logic.getProgress());
        assertEquals(RecipeFailureCode.LOW_HEAT, logic.getRecipeFailure().getCode());
        assertEquals(512, cool.getUsableHeat(673));
        assertEquals(10, hot.transferHeat(10, 873));
        logic.updateRecipeProgress();
        assertFalse(logic.isPaused());
        assertEquals(5, logic.getProgress());
        assertTrue(logic.getRecipeFailure().isNone());
        assertEquals(512, cool.getUsableHeat(673));
    }

    @Test
    void shortRecipesReserveOnlyTheirDurationAndReleaseTheLockOnCompletion() {
        HeatContainerHandler heat = hatch(20, 673);
        assertTrue(logic.prepareRecipe(recipe(673, 10, 2), items, fluids));
        assertEquals(673, logic.recipeOperatingTemperature);
        assertEquals(2, logic.getMaxProgress());
        logic.updateRecipeProgress();
        assertEquals(10, heat.getUsableHeat(673));
        logic.updateRecipeProgress();
        assertEquals(0, heat.getUsableHeat(673));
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
    void explicitZeroHeatRequiresNoReserveOrDebit() {
        HeatContainerHandler heat = hatch(1, 673);
        Recipe recipe = recipe(673, 0, 20);
        assertTrue(logic.checkRecipe(recipe));
        assertTrue(logic.prepareRecipe(recipe, items, fluids));
        assertTrue(items.getStackInSlot(0).isEmpty());
        assertEquals(0, logic.getInfoProviderEUt());
        logic.updateRecipeProgress();
        assertFalse(logic.isPaused());
        assertEquals(2, logic.getProgress());
        assertEquals(1, heat.getUsableHeat(673));
    }

    @Test
    void ordinaryRecipeKeepsRunningAsSensibleTemperatureDropsBelowTheStartupReading() {
        HeatContainerHandler heat = hatch(0, 673);
        heat.setHeatStored(1444);
        assertEquals(650, heat.getTemperature());
        assertTrue(logic.prepareRecipe(recipe(573, 30, 20), items, fluids));
        assertEquals(573, logic.recipeOperatingTemperature);
        NBTTagCompound oldLock = logic.serializeNBT();
        oldLock.setInteger("recipeOperatingTemperature", 650);
        logic.deserializeNBT(oldLock);
        assertEquals(573, logic.recipeOperatingTemperature);
        for (int tick = 0; tick < 4; tick++) logic.updateRecipeProgress();
        assertFalse(logic.isPaused());
        assertEquals(5, logic.getProgress());
        assertEquals(1324, heat.getHeatStored());
        assertTrue(heat.getTemperature() > 573 && heat.getTemperature() < 630);
    }

    private HeatContainerHandler hatch(long amount, int temperature) {
        int tier = (temperature - 473) / 200;
        MetaTileEntityHeatHatch hatch = new MetaTileEntityHeatHatch(
                new ResourceLocation("gregtech", "test_heat_input"), tier, false);
        HeatContainerHandler receiver = (HeatContainerHandler) hatch.getCapability(CAPABILITY_HEAT_CONTAINER, null);
        receiver.setHeatStored(48L * GTValues.V[tier] + amount);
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
