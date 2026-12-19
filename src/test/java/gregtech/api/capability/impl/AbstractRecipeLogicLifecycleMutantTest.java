package gregtech.api.capability.impl;

import gregtech.api.GTValues;
import gregtech.api.capability.IEnergyContainer;
import gregtech.api.capability.IMultipleTankHandler;
import gregtech.api.metatileentity.MTETrait;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.logic.IRecipeCondition;
import gregtech.api.recipes.logic.RecipeExecutionContext;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.HeadlessServerWorld;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.network.PacketBuffer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemStackHandler;

import io.netty.buffer.Unpooled;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class AbstractRecipeLogicLifecycleMutantTest {

    @Test
    void stateSettersMarkDirtySendCustomDataAndScheduleRenderUpdate() {
        StubMte mte = new StubMte();
        StubLogic logic = new StubLogic(mte, Mockito.mock(IEnergyContainer.class));
        logic.setWorkingEnabled(false);
        logic.setBatchEnable(true);
        logic.setRecipeLockEnable(true);
        logic.setRecipeLockEnable(true);
        logic.setOverflowMode(true);
        logic.setEnergyLackWarningEnable(true);
        logic.setActive(true);
        logic.setAllowOverclocking(false);
        logic.setMaximumOverclockVoltage(GTValues.V[GTValues.MV]);
        logic.setMaxProgress(20);
        assertEquals(1, logic.resetCount);
        assertEquals(10, mte.dirtyCount);
        assertEquals(7, mte.dataIds.size());
        assertEquals(GTValues.V[GTValues.MV], logic.getMaximumOverclockVoltage());
        assertFalse(logic.isWorking());
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        mte.lastWriter.accept(buf);
        logic.receiveCustomData(mte.dataIds.get(mte.dataIds.size() - 1), buf);
        assertEquals(1, mte.renderCount);
    }

    @Test
    void copyUserSettingsAndDefaultLimitsVerifyStateAndDirtyMark() {
        StubMte mte = new StubMte();
        StubLogic src = new StubLogic(new StubMte(), Mockito.mock(IEnergyContainer.class));
        src.setAllowOverclocking(false);
        assertEquals(GTValues.V[GTValues.ULV], src.getMaximumOverclockVoltage());
        StubLogic dst = new StubLogic(mte, Mockito.mock(IEnergyContainer.class));
        dst.copyUserSettingsFrom(src);
        assertEquals(1, mte.dirtyCount);
        assertEquals(1, dst.getParallelLimit());
        assertEquals(1, dst.getThreadLimit());
        assertFalse(dst.isCrossRecipeParallelEnabled());
        Recipe r = RecipeUnitTestFixtures.recipe(20, 32L);
        assertEquals(1, dst.getEffectiveParallelLimit(r, dst.items, dst.fluids));
        assertTrue(dst.prepareCheckedRecipe(() -> true));
        assertFalse(dst.prepareCheckedRecipe(() -> false));
    }

    @Test
    void invalidatePassesContextOnlyWhenProgressPositiveAndResetsOcResult() {
        StubLogic logic = new StubLogic(new StubMte(), Mockito.mock(IEnergyContainer.class));
        List<RecipeExecutionContext> seen = new ArrayList<>();
        logic.addRecipeCondition(new IRecipeCondition() {
            @Override public @NotNull String getConditionId() { return "inv_probe"; }
            @Override public void onInvalidate(@Nullable RecipeExecutionContext ctx) { seen.add(ctx); }
        });
        logic.getOcResult().init(64L, 40, 2, 128L);
        logic.setProgressTime(0);
        logic.invalidate();
        assertNull(seen.get(0));
        assertEquals(0L, logic.getOcResult().eut());
        logic.setProgressTime(3);
        logic.invalidate();
        assertNotNull(seen.get(1));
    }

    private static final class StubMte extends MetaTileEntity {
        private final World world = new HeadlessServerWorld();
        int dirtyCount, renderCount;
        final List<Integer> dataIds = new ArrayList<>();
        Consumer<PacketBuffer> lastWriter;
        StubMte() { super(new ResourceLocation("gregtech", "unit_test_arl_life_mte")); }
        @Override public World getWorld() { return world; }
        @Override public void markDirty() { dirtyCount++; }
        @Override public void scheduleRenderUpdate() { renderCount++; }
        @Override public void writeTraitData(MTETrait t, int id, Consumer<PacketBuffer> w) { dataIds.add(id); lastWriter = w; }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity te) { return new StubMte(); }
    }

    private static final class StubLogic extends AbstractRecipeLogic {
        private final IEnergyContainer container;
        final ItemStackHandler items = new ItemStackHandler(1);
        final FluidTankList fluids = new FluidTankList(false);
        int resetCount;
        StubLogic(StubMte mte, IEnergyContainer c) { super(mte, null); this.container = c; }
        @Override protected void resetInvalidatedInputs() { resetCount++; super.resetInvalidatedInputs(); }
        @Override protected IEnergyContainer getEnergyContainer() { return container; }
        @Override protected IItemHandlerModifiable getInputInventory() { return items; }
        @Override protected IItemHandlerModifiable getOutputInventory() { return items; }
        @Override protected IMultipleTankHandler getInputTank() { return fluids; }
        @Override protected IMultipleTankHandler getOutputTank() { return fluids; }
    }
}
