package gregtech.api.capability.impl;

import gregtech.api.GTValues;
import gregtech.api.capability.IAccelerateMultiblock;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.IMultiblockPart;
import gregtech.api.metatileentity.multiblock.RecipeMapMultiblockController;
import gregtech.api.pattern.element.StructureDefinition;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.SteamEnergy;
import gregtech.api.recipes.logic.CrossRecipeParallelScheduler;
import gregtech.api.recipes.logic.RecipeSlot;
import gregtech.client.renderer.ICubeRenderer;
import gregtech.testutil.HeadlessRecipeTestExtension;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Tuple;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.items.ItemStackHandler;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.Collections;

import static gregtech.api.recipes.RecipeMaps.BREWING_RECIPES;
import static gregtech.api.recipes.RecipeMaps.FERMENTING_RECIPES;
import static gregtech.api.recipes.RecipeMaps.FLUID_HEATER_RECIPES;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessRecipeTestExtension.class)
class SteamHeatingTest {

    @ParameterizedTest
    @CsvSource({
            "steam_exhaust, 0, 1200, 52, 360",
            "steam, 1, 960, 48, 1440",
            "high_pressure_steam, 4, 480, 50, 96000",
            "supercritical_steam, 6, 240, 50, 1536000"
    })
    void bothFeedstocksPayForAllSteam(String name, int tier, int liters, int ticks, long minimum) {
        SteamEnergy steam = SteamEnergy.forFluid(new Fluid(name, null, null));
        long cost = RecipeLogicMath.steamHeatingCost(steam, liters, 1);
        assertEquals(minimum, cost);
        int eut = GTValues.VA[tier];
        assertEquals(ticks, RecipeLogicMath.durationForEnergyCost(cost, eut, 1));
        for (boolean distilled : new boolean[] { false, true }) {
            FluidStack feed = new FluidStack(FluidRegistry.WATER, 6);
            if (distilled) {
                feed.tag = new NBTTagCompound();
                feed.tag.setBoolean("distilled", true);
            }
            Recipe recipe = FLUID_HEATER_RECIPES.recipeBuilder().duration(ticks).EUt(eut)
                    .fluidInputs(feed.copy()).fluidOutputs(new FluidStack(FluidRegistry.WATER, liters))
                    .build().getResult();
            checkSingle(steam, feed, recipe, minimum);
            checkParallel(steam, feed, recipe, minimum, 1);
            checkParallel(steam, feed, recipe, minimum, 3);
        }
    }

    private static void checkSingle(SteamEnergy steam, FluidStack feed, Recipe recipe, long minimum) {
        Logic rig = new Logic(steam, 0);
        RecipeLogicEnergy logic = new RecipeLogicEnergy(rig.getMetaTileEntity(), FLUID_HEATER_RECIPES,
                rig::getEnergyContainer) {
            @Override protected FluidTankList getOutputTank() { return rig.fluids; }
            @Override protected SteamEnergy getSteamEnergy(FluidStack stack) { return steam; }
        };
        logic.setAllowOverclocking(false);
        FluidTank input = new FluidTank(feed.copy(), feed.amount);
        assertTrue(logic.prepareRecipe(recipe, rig.items, new FluidTankList(false, input)));
        assertEquals(0, input.getFluidAmount());
        assertEquals(recipe.getDuration(), logic.getMaxProgress());
        for (int i = 0; i < recipe.getDuration(); i++) logic.updateRecipeProgress();
        assertEquals(recipe.getFluidOutputs().get(0).amount, rig.tank.getFluidAmount());
        assertEquals(recipe.getEUt() * recipe.getDuration(), rig.paid());
        assertTrue(rig.paid() >= minimum);
    }

    private static void checkParallel(SteamEnergy steam, FluidStack feed, Recipe recipe, long minimum, int oc) {
        Logic logic = new Logic(steam, oc);
        logic.setBatchEnable(true);
        CrossRecipeParallelScheduler scheduler = new CrossRecipeParallelScheduler(8);
        RecipeSlot slot = scheduler.acquireSlot();
        assertNotNull(slot);
        FluidTank input = new FluidTank(new FluidStack(feed, 6 * 96), 6 * 96);
        MultiblockRecipeLogic.SlotAllocation alloc = new MultiblockRecipeLogic.SlotAllocation(
                slot, recipe, FLUID_HEATER_RECIPES, new ItemStackHandler(1), new FluidTankList(false, input),
                recipe.getEUt(), recipe.getDuration(), 8);
        assertTrue(logic.overclockAndStartSlot(alloc, logic.getMaximumOverclockVoltage()));
        assertEquals(8, slot.getParallelCount());
        assertEquals(96, slot.getTotalOperations());
        assertEquals(0, input.getFluidAmount());
        long power = slot.getRecipeEUt();
        assertEquals(recipe.getEUt() * (oc == 1 ? 4 : 64), power);
        int completed = 0;
        for (int i = 0, ticks = slot.getMaxProgressTime(); i < ticks; i++) {
            completed += scheduler.tickSlots(logic.items, logic.fluids, logic::drawEnergy, false, false);
        }
        assertEquals(96, completed);
        assertEquals(recipe.getFluidOutputs().get(0).amount * completed, logic.tank.getFluidAmount());
        assertTrue(logic.paid() >= minimum * completed);
        assertTrue(logic.paid() - power < minimum * completed);
    }

    @Test
    void otherFluidsAndOtherModesKeepTheirAcceleratedDuration() {
        Recipe recipe = FLUID_HEATER_RECIPES.recipeBuilder().duration(48).EUt(30)
                .fluidInputs(new FluidStack(FluidRegistry.LAVA, 6))
                .fluidOutputs(new FluidStack(FluidRegistry.WATER, 960)).build().getResult();
        Logic plain = new Logic(null, 1);
        assertEquals(2, plain.steamHeatingDuration(FLUID_HEATER_RECIPES, recipe, 8, 120, 2));
        Logic steam = new Logic(SteamEnergy.STEAM, 1);
        assertEquals(2, steam.steamHeatingDuration(BREWING_RECIPES, recipe, 8, 120, 2));
        assertEquals(2, steam.steamHeatingDuration(FERMENTING_RECIPES, recipe, 8, 120, 2));
        assertEquals(96, steam.steamHeatingDuration(FLUID_HEATER_RECIPES, recipe, 8, 120, 2));
        steam.setEnergyEfficiency(0.50);
        assertEquals(192, steam.steamHeatingDuration(FLUID_HEATER_RECIPES, recipe, 8, 120, 2));
    }

    @Test
    void upgradeRetainsPaidTicksAndExtendsUnderpricedSteamStillAwaitingOutput() {
        Logic logic = new Logic(SteamEnergy.STEAM, 0);
        FluidStack output = new FluidStack(FluidRegistry.WATER, 960);
        Recipe recipe = FLUID_HEATER_RECIPES.recipeBuilder().duration(30).EUt(30)
                .fluidInputs(new FluidStack(FluidRegistry.LAVA, 6)).fluidOutputs(output).build().getResult();
        logic.fluidOutputs = Collections.singletonList(output);
        logic.progressTime = logic.maxProgressTime = 30;
        logic.recipeEUt = 30;
        logic.deserializeNBT(logic.serializeNBT());
        assertEquals(48, logic.getMaxProgress());
        assertEquals(30, logic.getProgress());
        for (int i = 0; i < 19; i++) logic.updateRecipeProgress();
        assertEquals(1440L, 29 * 30L + logic.paid());
        assertEquals(960, logic.tank.getFluidAmount());
        CrossRecipeParallelScheduler scheduler = new CrossRecipeParallelScheduler(1);
        RecipeSlot slot = scheduler.acquireSlot();
        assertNotNull(slot);
        slot.startRecipe(recipe, 1, 120, Collections.emptyList(), Collections.singletonList(output), 1);
        assertTrue(slot.tick());
        NBTTagCompound tag = logic.serializeNBT();
        tag.setBoolean("crossRecipeActive", true);
        tag.setTag("crossRecipeScheduler", scheduler.serializeNBT());
        logic.deserializeNBT(tag);
        RecipeSlot restored = logic.getCrossRecipeScheduler().getActiveSlots().get(0);
        assertTrue(restored.isRunning());
        assertEquals(12, restored.getMaxProgressTime());
    }

    private static final class Logic extends GCYMMultiblockRecipeLogic {
        final EnergyContainerHandler energy = EnergyContainerHandler.receiverContainer(
                metaTileEntity, 1_000_000_000L, 32_000_000L, 1L);
        final FluidTank tank = new FluidTank(200_000);
        final FluidTankList fluids = new FluidTankList(false, tank);
        final ItemStackHandler items = new ItemStackHandler(1);
        final SteamEnergy steam;
        final int oc;

        Logic(SteamEnergy steam, int oc) {
            super(new Controller(), true);
            this.steam = steam;
            this.oc = oc;
            energy.setEnergyStored(energy.getEnergyCapacity());
        }

        long paid() { return energy.getEnergyCapacity() - energy.getEnergyStored(); }

        @Override protected SteamEnergy getSteamEnergy(FluidStack output) {
            return steam == null ? super.getSteamEnergy(output) : steam;
        }
        @Override public EnergyContainerHandler getEnergyContainer() { return energy; }
        @Override public long getMaximumOverclockVoltage() { return energy.getInputVoltage(); }
        @Override protected int getNumberOfOCs(long eut) { return oc; }
        @Override protected @NotNull Tuple<Integer, Double> getMaintenanceValues() { return new Tuple<>(0, 0.9); }
        @Override protected FluidTankList getOutputTank() { return fluids; }
        @Override protected ItemStackHandler getOutputInventory() { return items; }
    }

    private static final class Controller extends RecipeMapMultiblockController implements IAccelerateMultiblock {
        Controller() { super(new ResourceLocation("gregtech", "test_steam_heating"), FLUID_HEATER_RECIPES); }
        @Override public boolean hasMaintenanceMechanics() { return false; }
        @Override public boolean hasMufflerMechanics() { return false; }
        @Override public boolean isAccelerate() { return true; }
        @Override public float getAccelerateMultiplier(int tier) { return 0.24f; }
        @Override protected @NotNull StructureDefinition<?> createStructureDefinition() { throw new AssertionError(); }
        @Override public ICubeRenderer getBaseTexture(IMultiblockPart part) { return null; }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity te) { return this; }
    }
}
