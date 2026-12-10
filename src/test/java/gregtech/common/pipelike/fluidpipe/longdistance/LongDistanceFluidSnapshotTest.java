package gregtech.common.pipelike.fluidpipe.longdistance;

import gregtech.api.pipenet.longdist.LongDistanceNetwork;
import gregtech.api.util.TaskScheduler;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.LongDistanceTestWorld;
import gregtech.testutil.LongDistanceTestWorld.CapTile;
import gregtech.testutil.LongDistanceTestWorld.CapabilityScope;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.FluidTankProperties;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidTankProperties;

import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class LongDistanceFluidSnapshotTest {

    private LongDistanceTestWorld world;
    private CapabilityScope capScope;

    @BeforeEach
    void setUp() {
        capScope = new CapabilityScope();
        world = new LongDistanceTestWorld(false);
    }

    @AfterEach
    void tearDown() {
        LongDistanceNetwork.WorldData.onWorldUnload(world);
        TaskScheduler.onWorldUnload(new WorldEvent.Unload(world));
        capScope.close();
    }

    @Test
    void getTankPropertiesResolvesRemoteOnceAndBuildsImmutableReadOnlySnapshots() {
        Fluid water = RecipeUnitTestFixtures.testFluid("gt_unit_ld_snap_water");
        BlockPos posIn = new BlockPos(0, 64, 0), posOut = new BlockPos(31, 64, 0), dstPos = new BlockPos(32, 64, 0);
        AtomicInteger propCalls = new AtomicInteger();
        FluidTank backing = filteredTank(water);
        world.putTile(dstPos, new CapTile<>(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY,
                multiTankHandler(propCalls, backing, water)), true);
        IFluidHandler cached = wireFluidPair(posIn, posOut, "sn1");

        IFluidTankProperties[] props = cached.getTankProperties();
        assertEquals(1, propCalls.get());
        assertEquals(4, props.length);
        FluidStack copy = props[0].getContents();
        copy.amount = 9999;
        backing.drain(500, true);
        assertEquals(500, props[0].getContents().amount);
        assertEquals(4000, props[0].getCapacity());
        assertTrue(props[0].canFill() && !props[0].canDrain() && !props[0].canDrainFluidType(new FluidStack(water, 100)));
        assertFalse(props[1].canFill() || props[1].canFillFluidType(new FluidStack(water, 100)));
        assertEquals(200, props[1].getContents().amount);
        assertEquals(0, props[3].getCapacity());
        assertFalse(props[3].canFill());
        assertEquals(1, propCalls.get());
    }

    @Test
    void fillableSnapshotPreservesDynamicFilterAndRejectsSafelyOnUnload() {
        Fluid water = RecipeUnitTestFixtures.testFluid("gt_unit_ld_snap_water");
        Fluid lava = RecipeUnitTestFixtures.testFluid("gt_unit_ld_snap_lava");
        BlockPos posIn = new BlockPos(0, 64, 0), posOut = new BlockPos(31, 64, 0), dstPos = new BlockPos(32, 64, 0);
        AtomicInteger propCalls = new AtomicInteger();
        world.putTile(dstPos, new CapTile<>(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY,
                multiTankHandler(propCalls, filteredTank(water), water)), true);
        IFluidHandler cached = wireFluidPair(posIn, posOut, "sn2");

        IFluidTankProperties[] props = cached.getTankProperties();
        assertTrue(props[0].canFillFluidType(new FluidStack(water, 100)));
        assertFalse(props[0].canFillFluidType(new FluidStack(lava, 100)));

        world.forbidGetTileEntityInChunk(dstPos);
        world.chunkAt(dstPos, false).onUnload();
        assertEquals(0, cached.getTankProperties().length);
        assertFalse(props[0].canFillFluidType(new FluidStack(water, 100)));
        assertEquals(4000, props[0].getCapacity());
    }

    private IFluidHandler wireFluidPair(BlockPos posIn, BlockPos posOut, String prefix) {
        MetaTileEntityLDFluidEndpoint epIn = new MetaTileEntityLDFluidEndpoint(new ResourceLocation("gregtech", prefix + "_in"));
        MetaTileEntityLDFluidEndpoint epOut = new MetaTileEntityLDFluidEndpoint(new ResourceLocation("gregtech", prefix + "_out"));
        world.wirePair(LDFluidPipeType.INSTANCE, posIn, epIn, posOut, epOut);
        return epIn.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, EnumFacing.WEST);
    }

    private static FluidTank filteredTank(Fluid allowed) {
        return new FluidTank(new FluidStack(allowed, 500), 4000) {
            @Override
            public boolean canFillFluidType(FluidStack fluid) {
                return fluid != null && fluid.getFluid() == allowed;
            }
        };
    }

    private static IFluidHandler multiTankHandler(AtomicInteger propCalls, FluidTank filtered, Fluid water) {
        return new IFluidHandler() {
            @Override
            public IFluidTankProperties[] getTankProperties() {
                propCalls.incrementAndGet();
                return new IFluidTankProperties[] {
                        filtered.getTankProperties()[0],
                        new FluidTankProperties(new FluidStack(water, 200), 2000, false, true),
                        new FluidTankProperties(null, 1000, true, true),
                        null
                };
            }
            @Override public int fill(FluidStack resource, boolean doFill) { return filtered.fill(resource, doFill); }
            @Nullable @Override public FluidStack drain(FluidStack resource, boolean doDrain) { return null; }
            @Nullable @Override public FluidStack drain(int maxDrain, boolean doDrain) { return null; }
        };
    }
}
