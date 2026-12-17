package gregtech.api.capability.impl;

import gregtech.api.capability.IMultipleTankHandler;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.recipes.Recipe;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemStackHandler;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class RecipeFailureContractTest {

    @Test
    void recipeFailureValueEqualityValidationAndNonGuessingCustomText() {
        assertEquals(RecipeFailure.NONE, RecipeFailure.of(RecipeFailureCode.NONE));
        assertEquals(RecipeFailure.of(RecipeFailureCode.LOW_STEAM), RecipeFailure.of(RecipeFailureCode.LOW_STEAM));
        assertEquals("gregtech.multiblock.steam.low_steam",
                RecipeFailure.of(RecipeFailureCode.LOW_STEAM).getTranslationKey());

        RecipeFailure temp = RecipeFailure.of(RecipeFailureCode.LOW_TEMPERATURE, 1800);
        assertEquals(RecipeFailure.of(RecipeFailureCode.LOW_TEMPERATURE, "1800"), temp);
        assertEquals(temp.hashCode(), RecipeFailure.of(RecipeFailureCode.LOW_TEMPERATURE, "1800").hashCode());
        ITextComponent comp1 = temp.toTextComponent();
        comp1.getStyle().setColor(TextFormatting.RED);
        assertNull(temp.toTextComponent().getStyle().getColor());

        RecipeFailure dottedCustom = RecipeFailure.custom("gtqtcore.machine.exo_foundry.no_coolant");
        ITextComponent customComp = dottedCustom.toTextComponent();
        assertInstanceOf(TextComponentString.class, customComp);
        assertEquals("gtqtcore.machine.exo_foundry.no_coolant", ((TextComponentString) customComp).getText());

        assertThrows(IllegalArgumentException.class, () -> RecipeFailure.of(RecipeFailureCode.LOW_STEAM, 1));
        assertThrows(IllegalArgumentException.class, () -> RecipeFailure.of(RecipeFailureCode.OUTPUT_LIMIT, 1));
        assertThrows(UnsupportedOperationException.class, () -> temp.getArgs().add("999"));
    }

    @Test
    void directWhyFailedFieldWritesInvalidateStaleStructuredFailure() {
        StubLogic logic = new StubLogic();
        logic.report(RecipeFailureCode.LOW_STEAM);
        assertEquals(RecipeFailureCode.LOW_STEAM, logic.getRecipeFailure().getCode());
        assertNotEquals("", logic.getWhyFailed());

        logic.writeFieldDirectly("custom.addon.reason");
        assertEquals(RecipeFailureCode.CUSTOM, logic.getRecipeFailure().getCode());
        assertEquals("custom.addon.reason", logic.getRecipeFailure().getCustomMessage());
        assertInstanceOf(TextComponentString.class, logic.getRecipeFailure().toTextComponent());

        logic.writeFieldDirectly("NoneRecipes");
        assertEquals(RecipeFailureCode.NO_RECIPE, logic.getRecipeFailure().getCode());
        assertInstanceOf(TextComponentTranslation.class, logic.getRecipeFailure().toTextComponent());

        logic.writeFieldDirectly("");
        assertTrue(logic.getRecipeFailure().isNone());
        assertEquals("", logic.getWhyFailed());
    }

    @Test
    void preservesParticleSaveRestoreAndExoFoundryInvalidateSemantics() {
        StubLogic logic = new StubLogic();
        logic.setWhyFailed("gtqtcore.machine.exo_foundry.no_coolant");
        logic.invalidate();
        assertEquals("gtqtcore.machine.exo_foundry.no_coolant", logic.getWhyFailed());
        assertEquals(RecipeFailureCode.CUSTOM, logic.getRecipeFailure().getCode());

        String saved = logic.readFieldDirectly();
        logic.writeFieldDirectly("");
        logic.setWhyFailed("probe failure");
        logic.writeFieldDirectly(saved);
        assertEquals("gtqtcore.machine.exo_foundry.no_coolant", logic.getWhyFailed());
        assertEquals(RecipeFailureCode.CUSTOM, logic.getRecipeFailure().getCode());
    }

    @Test
    void freshRecipeSearchClearsStaleFailureBeforeCheckRecipeAndReportsLowPower() {
        StubLogic logic = new StubLogic();
        logic.candidate = RecipeUnitTestFixtures.recipe(20, 32);
        logic.report(RecipeFailureCode.OUTPUT_FULL);
        logic.checkResult = false;
        logic.checkFailure = RecipeFailureCode.VENT_BLOCKED;

        logic.trySearchNewRecipe();
        assertEquals(RecipeFailureCode.VENT_BLOCKED, logic.getRecipeFailure().getCode());

        logic.checkResult = true;
        logic.checkFailure = null;
        logic.energyStored = 0L;
        logic.trySearchNewRecipe();
        assertEquals(RecipeFailureCode.LOW_POWER, logic.getRecipeFailure().getCode());
    }

    private static final class StubMetaTileEntity extends MetaTileEntity {

        StubMetaTileEntity() {
            super(new ResourceLocation("gregtech", "unit_test_failure_mte"));
        }

        @Override
        public MetaTileEntity createMetaTileEntity(IGregTechTileEntity tileEntity) {
            return new StubMetaTileEntity();
        }
    }

    private static final class StubLogic extends AbstractRecipeLogic {

        private final ItemStackHandler items = new ItemStackHandler(1);
        private final FluidTankList fluids = new FluidTankList(false);
        Recipe candidate;
        boolean checkResult = true;
        RecipeFailureCode checkFailure;
        long energyStored = 1000L;

        StubLogic() {
            super(new StubMetaTileEntity(), null);
        }

        void report(RecipeFailureCode code, Object... args) {
            setRecipeFailure(code, args);
        }

        void writeFieldDirectly(String value) {
            this.whyFailed = value;
        }

        String readFieldDirectly() {
            return this.whyFailed;
        }

        @Override
        protected @Nullable Recipe findRecipe(long maxVoltage, IItemHandlerModifiable inputs,
                                              IMultipleTankHandler fluidInputs) {
            return candidate;
        }

        @Override
        public boolean checkRecipe(@NotNull Recipe recipe) {
            if (!checkResult) {
                if (checkFailure != null) {
                    setRecipeFailure(checkFailure);
                }
                return false;
            }
            return true;
        }

        @Override protected IItemHandlerModifiable getInputInventory() { return items; }
        @Override protected IItemHandlerModifiable getOutputInventory() { return items; }
        @Override protected IMultipleTankHandler getInputTank() { return fluids; }
        @Override protected IMultipleTankHandler getOutputTank() { return fluids; }
        @Override protected long getEnergyInputPerSecond() { return 0; }
        @Override protected long getEnergyStored() { return energyStored; }
        @Override protected long getEnergyCapacity() { return 10000L; }
        @Override public long getMaxVoltage() { return 32L; }
        @Override protected boolean drawEnergy(long recipeEUt, boolean simulate) { return energyStored >= recipeEUt; }
    }
}
