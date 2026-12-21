package gregtech.common.metatileentities.multi.multiblockpart;

import gregtech.api.GTValues;
import gregtech.api.capability.impl.HeatContainerHandler;
import gregtech.api.capability.impl.RecipeFailureCode;
import gregtech.api.heat.IThermalEndpoint;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.HeadlessServerWorld;
import gregtech.testutil.HeatConductorTestSupport;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static gregtech.api.capability.GregtechCapabilities.CAPABILITY_HEAT_CONTAINER;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith({ HeadlessMteTestExtension.class, HeatConductorTestSupport.class })
class HeatHatchSafetyAndSideTest {

    @Test
    void overTemperatureSourceCannotDepositEvenOneHuOrUseInputBudget() {
        TestHatch hatch = new TestHatch(false, new HeadlessServerWorld());
        HeatContainerHandler sink = hatch.container();
        assertEquals(673, sink.getMaxTemperature());
        assertEquals(0L, sink.transferHeat(1, 873));
        assertEquals(RecipeFailureCode.PIPE_TEMP_MISMATCH, sink.getLastThermalFailure());
        assertEquals(0L, sink.getHeatStored());
        assertEquals(293, sink.getTemperature());
        assertEquals(0, hatch.explosions);

        long limit = sink.getMaxInputHeatFlow();
        assertEquals(limit, sink.transferHeat(limit, 673));
        assertEquals(451, sink.getTemperature());
        assertEquals(0L, sink.getUsableHeat(673));
        assertEquals(RecipeFailureCode.NONE, sink.getLastThermalFailure());
    }

    @Test
    void temperatureWritesCannotMintHeatAndLoweringTheRatingPreservesTheBalance() {
        TestHatch hatch = new TestHatch(false, new HeadlessServerWorld());
        HeatContainerHandler sink = hatch.container();
        sink.setTemperature(1200);
        assertFalse(sink.getOverheatWarning().isActive(0L));
        assertEquals(293, sink.getTemperature());
        assertEquals(RecipeFailureCode.PIPE_TEMP_MISMATCH, sink.getLastThermalFailure());
        sink.setHeatStored(1526);
        assertEquals(10L, sink.transferHeat(10, 673));
        assertEquals(673, sink.getTemperature());
        assertEquals(RecipeFailureCode.NONE, sink.getLastThermalFailure());
        sink.setMaxTemperature(473);
        assertFalse(sink.getOverheatWarning().isActive(0L));
        assertEquals(473, sink.getTemperature());
        assertEquals(RecipeFailureCode.PIPE_TEMP_MISMATCH, sink.getLastThermalFailure());
        assertEquals(1536L, sink.getHeatStored());
        assertEquals(0, hatch.explosions);
    }

    @Test
    void endpointDebitsAreAtomicAndOnlySpendTheReserveAtMaximumTemperature() {
        HeatContainerHandler sink = new TestHatch(false, null).container();
        IThermalEndpoint endpoint = sink;
        sink.setHeatStored(1536);
        assertEquals(25L, sink.transferHeat(25, 673));
        assertEquals(25L, endpoint.getUsableHeat(673));
        assertEquals(0L, endpoint.getUsableHeat(674));
        assertEquals(0L, endpoint.tryConsumeHeat(0, 673, false));
        assertEquals(0L, endpoint.tryConsumeHeat(26, 673, false));
        assertEquals(0L, endpoint.tryConsumeHeat(1, 674, false));
        assertEquals(25L, endpoint.tryConsumeHeat(25, 673, true));
        assertEquals(1561L, sink.getHeatStored());
        assertEquals(673, sink.getTemperature());
        assertEquals(25L, endpoint.tryConsumeHeat(25, 673, false));
        assertEquals(0L, endpoint.getUsableHeat(673));
        assertEquals(1536L, endpoint.tryConsumeHeat(1536, 293, false));
        assertEquals(0L, sink.getHeatStored());
        assertEquals(293, sink.getTemperature());
    }

    @Test
    void directInventoryChangesRecomputeReceiverTemperatureDownToTheLastHu() {
        HeatContainerHandler sink = new TestHatch(false, null).container();
        assertEquals(10L, sink.transferHeat(10, 473));
        assertEquals(295, sink.getTemperature());
        assertEquals(-9L, sink.changeHeat(-9));
        assertEquals(293.0 + 380.0 / 1536, sink.getSensibleHeatLedger().temperatureK(), 1e-12);
        assertEquals(-1L, sink.changeHeat(-10));
        assertEquals(293, sink.getTemperature());
        assertEquals(15L, sink.transferHeat(15, 673));
        sink.setHeatStored(0);
        assertEquals(293, sink.getTemperature());
        assertEquals(0L, sink.getHeatStored());
    }

    @Test
    void emptyEmitterKeepsItsPreheatTemperature() {
        HeatContainerHandler source = new TestHatch(true, null).container();
        source.setTemperature(573);
        source.setHeatStored(0);
        assertEquals(0L, source.getHeatStored());
        assertEquals(573, source.getTemperature());
        assertEquals(10L, source.changeHeat(10));
        assertEquals(10L, source.tryConsumeHeat(10, 573, false));
        assertEquals(0L, source.getHeatStored());
        assertEquals(573, source.getTemperature());
        assertEquals(0L, source.getUsableHeat(573));
    }

    @Test
    void loadingAnEmptyHotInventoryPreservesOnlyEmitterPreheat() {
        HeatContainerHandler source = new TestHatch(true, null).container();
        source.setTemperature(573);
        NBTTagCompound saved = source.serializeNBT();
        HeatContainerHandler sink = new TestHatch(false, null).container();
        HeatContainerHandler emitter = new TestHatch(true, null).container();
        sink.deserializeNBT(saved);
        emitter.deserializeNBT(saved);
        assertEquals(0L, sink.getHeatStored());
        assertEquals(293, sink.getTemperature());
        assertEquals(573, emitter.getTemperature());
    }

    @Test
    void inputFlowResetsOncePerWorldTickRegardlessOfTraitUpdateOrder() {
        World world = new HeadlessServerWorld();
        HeatContainerHandler sink = new TestHatch(false, world).container();
        long limit = sink.getMaxInputHeatFlow();
        world.getWorldInfo().setWorldTotalTime(20);
        assertEquals(limit - 1, sink.transferHeat(limit - 1, 473));
        sink.update();
        assertEquals(1L, sink.transferHeat(limit, 473));
        sink.update();
        assertEquals(0L, sink.transferHeat(1, 473));

        world.getWorldInfo().setWorldTotalTime(21);
        assertEquals(limit, sink.transferHeat(limit, 673));
        assertEquals(2 * limit, sink.getHeatStored());
    }

    @Test
    void detachedReceiverResetsFlowOnUpdateButCannotHeatAboveTheSourceOrTheRegulator() {
        HeatContainerHandler sink = new TestHatch(false, null).container();
        long limit = sink.getMaxInputHeatFlow();
        assertEquals(limit, sink.transferHeat(limit, 673));
        assertEquals(0L, sink.transferHeat(1, 673));
        assertEquals(limit, sink.getHeatStored());
        sink.update();
        assertEquals(87L, sink.transferHeat(limit, 473));
        assertEquals(0L, sink.transferHeat(1, 473));
        double gap = 1536.0 * 180 / 380 - 727;
        assertEquals(gap, sink.receiveHeat(1, 673, 473, true), 1e-12);
        assertEquals(727L, sink.getHeatStored());
        assertEquals(gap, sink.receiveHeat(1, 673, 473, false), 1e-12);
        assertEquals(473.0, sink.getSensibleHeatLedger().temperatureK(), 1e-12);
        assertEquals(0.0, sink.receiveHeat(1, 673, 473, false));
    }

    @Test
    void capabilityAndInputPredicateFollowOnlyTheCurrentFront() {
        for (boolean output : new boolean[] { false, true }) {
            TestHatch hatch = new TestHatch(output, null);
            HeatContainerHandler container = hatch.container();
            assertSame(container, hatch.getCapability(CAPABILITY_HEAT_CONTAINER, null));
            for (EnumFacing front : new EnumFacing[] { EnumFacing.NORTH, EnumFacing.EAST }) {
                hatch.setFrontFacing(front);
                assertSame(container, hatch.getCapability(CAPABILITY_HEAT_CONTAINER, front));
                if (!output) assertTrue(container.canAcceptHeat(front));
                for (EnumFacing side : EnumFacing.VALUES) {
                    if (side == front) continue;
                    assertNull(hatch.getCapability(CAPABILITY_HEAT_CONTAINER, side));
                    assertFalse(container.canAcceptHeat(side));
                }
            }
        }
    }

    private static final class TestHatch extends MetaTileEntityHeatHatch {

        private final World world;
        private int explosions;

        private TestHatch(boolean output, World world) {
            super(new ResourceLocation("gregtech", "test_heat_hatch"), GTValues.LV, output);
            this.world = world;
        }

        private HeatContainerHandler container() { return (HeatContainerHandler) heatable; }

        @Override public World getWorld() { return world; }
        @Override public void doExplosion(float power) { explosions++; }
    }
}
