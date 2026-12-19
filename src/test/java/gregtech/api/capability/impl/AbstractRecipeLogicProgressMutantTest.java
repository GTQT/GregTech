package gregtech.api.capability.impl;

import gregtech.api.capability.IEnergyContainer;
import gregtech.api.capability.IMultipleTankHandler;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.recipes.logic.IRecipeCondition;
import gregtech.api.recipes.logic.RecipeExecutionContext;
import gregtech.common.ConfigHolder;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemStackHandler;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class AbstractRecipeLogicProgressMutantTest {

    private final boolean prevReset = ConfigHolder.machines.resetRecipeOnPowerLoss;

    @AfterEach
    void restoreConfig() { ConfigHolder.machines.resetRecipeOnPowerLoss = prevReset; }

    @Test
    void updateRecipeProgressTicksConditionsAndHandlesEnergyRecovery() {
        ConfigHolder.machines.resetRecipeOnPowerLoss = false;
        IEnergyContainer container = Mockito.mock(IEnergyContainer.class);
        StubLogic logic = new StubLogic(new StubMte(), container);
        logic.stored = 10_000L;
        logic.capacity = 10_000L;
        logic.inputPerSec = 190L;
        logic.setProgressTime(2);
        logic.setMaxProgress(20);
        logic.setRecipeEUt(10L);
        logic.hasNotEnoughEnergy = true;
        logic.setRecipeFailure(RecipeFailureCode.LOW_POWER);
        AtomicInteger calls = new AtomicInteger();
        logic.addRecipeCondition(new ProbeCondition(calls, true, false));
        logic.updateRecipeProgress();
        assertEquals(4, calls.get());
        assertEquals(RecipeFailure.NONE, logic.getRecipeFailure());
        assertTrue(logic.isHasNotEnoughEnergy());
        logic.inputPerSec = 191L;
        logic.updateRecipeProgress();
        assertFalse(logic.isHasNotEnoughEnergy());
        Mockito.verify(container, Mockito.times(2)).changeEnergy(-10L);
    }

    @Test
    void updateRecipeProgressConditionFailureEnergyShortageAndDecreaseNotice() {
        ConfigHolder.machines.resetRecipeOnPowerLoss = true;
        StubMte mte = new StubMte();
        StubLogic logic = new StubLogic(mte, Mockito.mock(IEnergyContainer.class));
        logic.setProgressTime(5);
        logic.setMaxProgress(20);
        logic.setRecipeEUt(32L);
        logic.setEnergyLackWarningEnable(true);
        AtomicInteger calls = new AtomicInteger();
        logic.addRecipeCondition(new ProbeCondition(calls, false, true));
        logic.updateRecipeProgress();
        assertTrue(logic.isPaused());
        assertEquals(0, mte.notices);
        logic.decreaseProgress(true);
        assertEquals(1, mte.notices);
        assertEquals(0, logic.getProgress());
        logic.setProgressTime(4);
        logic.decreaseProgress(false);
        assertEquals(1, mte.notices);
    }

    @Test
    void energyShortageConditionIsInvokedWhenTickPassesButPowerFails() {
        ConfigHolder.machines.resetRecipeOnPowerLoss = false;
        StubLogic logic = new StubLogic(new StubMte(), Mockito.mock(IEnergyContainer.class));
        AtomicInteger handled = new AtomicInteger();
        logic.addRecipeCondition(new IRecipeCondition() {
            @Override public @NotNull String getConditionId() { return "e_short"; }
            @Override public boolean handlesEnergyShortage() { return true; }
            @Override public @NotNull TickFailureAction onTickFailed(@NotNull RecipeExecutionContext ctx, boolean e) {
                if (e) handled.incrementAndGet();
                return TickFailureAction.PAUSE;
            }
        });
        logic.stored = 0L;
        logic.setProgressTime(5);
        logic.setMaxProgress(20);
        logic.setRecipeEUt(32L);
        logic.updateRecipeProgress();
        assertEquals(1, handled.get());
        assertTrue(logic.isPaused());
    }

    @Test
    void drawEnergyAndScopedInputsRespectSimulateAndRestoreHandlers() {
        IEnergyContainer container = Mockito.mock(IEnergyContainer.class);
        StubLogic logic = new StubLogic(new StubMte(), container);
        logic.stored = 100L;
        logic.capacity = 200L;
        assertTrue(logic.drawEnergy(40L, true));
        Mockito.verify(container, Mockito.never()).changeEnergy(Mockito.anyLong());
        assertTrue(logic.drawEnergy(40L, false));
        Mockito.verify(container).changeEnergy(-40L);
        ItemStackHandler scopedItems = new ItemStackHandler(2);
        FluidTankList scopedFluids = new FluidTankList(false);
        assertTrue(logic.runWithScopedInputs(scopedItems, scopedFluids, () -> {
            assertSame(scopedItems, logic.resolveActiveInputInventory());
            assertSame(scopedFluids, logic.resolveActiveInputFluids());
            return true;
        }));
        assertFalse(logic.runWithScopedInputs(scopedItems, scopedFluids, () -> false));
        assertSame(logic.items, logic.resolveActiveInputInventory());
        assertSame(logic.fluids, logic.resolveActiveInputFluids());
    }

    private static final class ProbeCondition implements IRecipeCondition {
        private final AtomicInteger calls;
        private final boolean pass, handleEnergy;
        ProbeCondition(AtomicInteger calls, boolean pass, boolean handleEnergy) {
            this.calls = calls;
            this.pass = pass;
            this.handleEnergy = handleEnergy;
        }
        @Override public @NotNull String getConditionId() { return "probe_" + pass; }
        @Override public void beginTick() { calls.incrementAndGet(); }
        @Override public boolean testTick(@NotNull RecipeExecutionContext ctx) { calls.incrementAndGet(); return pass; }
        @Override public void reserveTick(@NotNull RecipeExecutionContext ctx) { calls.incrementAndGet(); }
        @Override public void consumeTick(@NotNull RecipeExecutionContext ctx) { calls.incrementAndGet(); }
        @Override public boolean handlesEnergyShortage() { return handleEnergy; }
        @Override public @NotNull TickFailureAction onTickFailed(@NotNull RecipeExecutionContext ctx, boolean e) {
            return TickFailureAction.PAUSE;
        }
    }

    private static final class StubMte extends MetaTileEntity {
        int notices;
        StubMte() { super(new ResourceLocation("gregtech", "unit_test_arl_prog_mte")); }
        @Override public @NotNull ItemStack getStackForm(int amount) { return ItemStack.EMPTY; }
        @Override public void noticePlayer(String message) { notices++; }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity te) { return new StubMte(); }
    }

    private static final class StubLogic extends AbstractRecipeLogic {
        private final IEnergyContainer container;
        final ItemStackHandler items = new ItemStackHandler(1);
        final FluidTankList fluids = new FluidTankList(false);
        long stored, capacity, inputPerSec;
        StubLogic(StubMte mte, IEnergyContainer c) { super(mte, null); this.container = c; }
        @Override protected IEnergyContainer getEnergyContainer() { return container; }
        @Override protected long getEnergyStored() { return stored; }
        @Override protected long getEnergyCapacity() { return capacity; }
        @Override protected long getEnergyInputPerSecond() { return inputPerSec; }
        @Override protected IItemHandlerModifiable getInputInventory() { return items; }
        @Override protected IItemHandlerModifiable getOutputInventory() { return items; }
        @Override protected IMultipleTankHandler getInputTank() { return fluids; }
        @Override protected IMultipleTankHandler getOutputTank() { return fluids; }
    }
}
