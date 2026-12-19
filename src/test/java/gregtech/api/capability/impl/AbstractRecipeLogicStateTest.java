package gregtech.api.capability.impl;

import gregtech.api.GTValues;
import gregtech.api.capability.GregtechTileCapabilities;
import gregtech.api.capability.IControllable;
import gregtech.api.capability.IMultipleTankHandler;
import gregtech.api.capability.IWorkable;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemStackHandler;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class AbstractRecipeLogicStateTest {

    @Test
    void discountAndSpeedBonusRejectNaNInfinityAndNonPositive() {
        StubLogic logic = new StubLogic();
        logic.setEUDiscount(0.75D);
        logic.setSpeedBonus(0.5D);

        logic.setEUDiscount(Double.NaN);
        logic.setEUDiscount(Double.POSITIVE_INFINITY);
        logic.setEUDiscount(0.0D);
        logic.setEUDiscount(-0.5D);
        logic.setSpeedBonus(Double.NaN);
        logic.setSpeedBonus(Double.NEGATIVE_INFINITY);
        logic.setSpeedBonus(0.0D);
        logic.setSpeedBonus(-2.0D);

        assertEquals(0.75D, logic.getEUtDiscount());
        assertEquals(0.5D, logic.getSpeedBonus());
    }

    @Test
    void overclockTierClampsOutOfRangeValuesAndAvailableTiers() {
        StubLogic logic = new StubLogic();
        logic.setOverclockTier(-5);
        assertEquals(GTValues.V[GTValues.ULV], logic.getMaximumOverclockVoltage());
        assertFalse(logic.isAllowOverclocking());
        assertEquals(GTValues.ULV, logic.getOverclockTier());

        logic.setOverclockTier(999);
        assertEquals(GTValues.V[GTValues.V.length - 1], logic.getMaximumOverclockVoltage());
        assertTrue(logic.isAllowOverclocking());
        assertEquals(GTValues.V.length - 1, logic.getOverclockTier());

        logic.maxVoltage = Long.MAX_VALUE;
        String[] tiers = logic.getAvailableOverclockingTiers();
        assertEquals(GTValues.VNF.length, tiers.length);
        assertEquals("gregtech.gui.overclock.off", tiers[0]);
        assertEquals(GTValues.VNF[GTValues.MAX], tiers[tiers.length - 1]);

        logic.maxVoltage = 0L;
        String[] ulvOnly = logic.getAvailableOverclockingTiers();
        assertEquals(1, ulvOnly.length);
        assertEquals("gregtech.gui.overclock.off", ulvOnly[0]);
    }

    @Test
    void copyUserSettingsAndTogglesPreserveExpectedFlags() {
        StubLogic src = new StubLogic();
        src.setWorkingEnabled(false);
        src.setBatchEnable(true);
        src.setRecipeLockEnable(true);
        src.setOverflowMode(true);
        src.setEnergyLackWarningEnable(true);
        src.setMaximumOverclockVoltage(GTValues.V[GTValues.HV]);
        src.setAllowOverclocking(false);

        StubLogic dst = new StubLogic();
        dst.setMaximumOverclockVoltage(GTValues.V[GTValues.EV]);
        dst.copyUserSettingsFrom(src);
        dst.copyUserSettingsFrom(dst);

        assertFalse(dst.isWorkingEnabled());
        assertTrue(dst.isBatchEnable());
        assertTrue(dst.isRecipeLockEnable());
        assertTrue(dst.isOverflowMode());
        assertTrue(dst.isEnergyLackWarningEnable());
        assertFalse(dst.isAllowOverclocking());
        assertEquals(GTValues.V[GTValues.EV], dst.getMaximumOverclockVoltage());
    }

    @Test
    @SuppressWarnings("unchecked")
    void getCapabilityMatchesRegisteredTraitCapabilities() {
        Capability<IWorkable> prevWorkable = GregtechTileCapabilities.CAPABILITY_WORKABLE;
        Capability<IControllable> prevCtrl = GregtechTileCapabilities.CAPABILITY_CONTROLLABLE;
        Capability<AbstractRecipeLogic> prevLogic = GregtechTileCapabilities.CAPABILITY_RECIPE_LOGIC;
        Capability<IWorkable> workable = Mockito.mock(Capability.class);
        Capability<IControllable> ctrl = Mockito.mock(Capability.class);
        Capability<AbstractRecipeLogic> recipeCap = Mockito.mock(Capability.class);
        Mockito.when(workable.cast(Mockito.any())).thenAnswer(inv -> inv.getArgument(0));
        Mockito.when(ctrl.cast(Mockito.any())).thenAnswer(inv -> inv.getArgument(0));
        Mockito.when(recipeCap.cast(Mockito.any())).thenAnswer(inv -> inv.getArgument(0));
        GregtechTileCapabilities.CAPABILITY_WORKABLE = workable;
        GregtechTileCapabilities.CAPABILITY_CONTROLLABLE = ctrl;
        GregtechTileCapabilities.CAPABILITY_RECIPE_LOGIC = recipeCap;
        try {
            StubLogic logic = new StubLogic();
            assertSame(logic, logic.getCapability(workable));
            assertSame(logic, logic.getCapability(ctrl));
            assertSame(logic, logic.getCapability(recipeCap));
            assertNull(logic.getCapability(null));
        } finally {
            GregtechTileCapabilities.CAPABILITY_WORKABLE = prevWorkable;
            GregtechTileCapabilities.CAPABILITY_CONTROLLABLE = prevCtrl;
            GregtechTileCapabilities.CAPABILITY_RECIPE_LOGIC = prevLogic;
        }
    }

    @Test
    void workingProgressAndInvalidateReflectState() {
        StubLogic logic = new StubLogic();
        assertEquals(0.0D, logic.getProgressPercent());

        logic.setActive(true);
        logic.setMaxProgress(20);
        logic.setProgressTime(5);
        logic.setRecipeEUt(64L);
        assertTrue(logic.isWorking());
        assertEquals(0.25D, logic.getProgressPercent());
        assertEquals(64L, logic.getInfoProviderEUt());

        logic.invalidate();
        assertFalse(logic.isActive());
        assertEquals(0, logic.getProgress());
        assertEquals(0, logic.getMaxProgress());
        assertEquals(0L, logic.getRecipeEUt());
        assertEquals(0L, logic.getInfoProviderEUt());
    }

    private static final class StubMetaTileEntity extends MetaTileEntity {

        StubMetaTileEntity() {
            super(new ResourceLocation("gregtech", "unit_test_arl_state_mte"));
        }

        @Override
        public MetaTileEntity createMetaTileEntity(IGregTechTileEntity tileEntity) {
            return new StubMetaTileEntity();
        }
    }

    private static final class StubLogic extends AbstractRecipeLogic {

        private final ItemStackHandler items = new ItemStackHandler(1);
        private final FluidTankList fluids = new FluidTankList(false);
        long maxVoltage = GTValues.V[GTValues.LV];

        StubLogic() {
            super(new StubMetaTileEntity(), null);
        }

        @Override protected IItemHandlerModifiable getInputInventory() { return items; }
        @Override protected IItemHandlerModifiable getOutputInventory() { return items; }
        @Override protected IMultipleTankHandler getInputTank() { return fluids; }
        @Override protected IMultipleTankHandler getOutputTank() { return fluids; }
        @Override public long getMaxVoltage() { return maxVoltage; }
    }
}
