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
        assertEquals(673, sink.getTemperature());
        assertEquals(RecipeFailureCode.NONE, sink.getLastThermalFailure());
    }

    @Test
    void directTemperatureChangesAndLoweredRatingsClampWithoutExploding() {
        TestHatch hatch = new TestHatch(false, new HeadlessServerWorld());
        HeatContainerHandler sink = hatch.container();
        sink.setTemperature(1200);
        assertFalse(sink.getOverheatWarning().isActive(0L));
        assertEquals(673, sink.getTemperature());
        assertEquals(RecipeFailureCode.PIPE_TEMP_MISMATCH, sink.getLastThermalFailure());

        assertEquals(10L, sink.transferHeat(10, 673));
        assertEquals(RecipeFailureCode.NONE, sink.getLastThermalFailure());
        sink.setMaxTemperature(473);
        assertFalse(sink.getOverheatWarning().isActive(0L));
        assertEquals(473, sink.getTemperature());
        assertEquals(RecipeFailureCode.PIPE_TEMP_MISMATCH, sink.getLastThermalFailure());
        assertEquals(10L, sink.getHeatStored());
        assertEquals(0, hatch.explosions);
    }

    @Test
    void endpointDebitsAreAtomicAndOnlyRealDepletionCoolsTheReceiver() {
        HeatContainerHandler sink = new TestHatch(false, null).container();
        IThermalEndpoint endpoint = sink;
        assertEquals(25L, sink.transferHeat(25, 673));
        assertEquals(25L, endpoint.getUsableHeat(673));
        assertEquals(0L, endpoint.getUsableHeat(674));
        assertEquals(0L, endpoint.tryConsumeHeat(0, 673, false));
        assertEquals(0L, endpoint.tryConsumeHeat(26, 673, false));
        assertEquals(0L, endpoint.tryConsumeHeat(1, 674, false));
        assertEquals(25L, endpoint.tryConsumeHeat(25, 673, true));
        assertEquals(25L, sink.getHeatStored());
        assertEquals(673, sink.getTemperature());

        assertEquals(25L, endpoint.tryConsumeHeat(25, 673, false));
        assertEquals(0L, sink.getHeatStored());
        assertEquals(293, sink.getTemperature());
    }

    @Test
    void directInventoryChangesResetOnlyEmptyReceivers() {
        HeatContainerHandler sink = new TestHatch(false, null).container();
        assertEquals(10L, sink.transferHeat(10, 473));
        assertEquals(-9L, sink.changeHeat(-9));
        assertEquals(473, sink.getTemperature());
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
        assertEquals(limit, sink.transferHeat(limit, 473));
        assertEquals(2 * limit, sink.getHeatStored());
    }

    @Test
    void detachedReceiverKeepsItsBudgetUntilAnExplicitUpdate() {
        HeatContainerHandler sink = new TestHatch(false, null).container();
        long limit = sink.getMaxInputHeatFlow();
        assertEquals(limit, sink.transferHeat(limit, 673));
        assertEquals(0L, sink.transferHeat(1, 673));
        assertEquals(limit, sink.getHeatStored());
        sink.update();
        assertEquals(limit, sink.transferHeat(limit, 473));
        assertEquals(0L, sink.transferHeat(1, 473));
        assertEquals(2 * limit, sink.getHeatStored());
        assertEquals(573, sink.getTemperature());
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

        private HeatContainerHandler container() {
            return (HeatContainerHandler) heatable;
        }

        @Override
        public World getWorld() {
            return world;
        }

        @Override
        public void doExplosion(float power) {
            explosions++;
        }
    }
}
