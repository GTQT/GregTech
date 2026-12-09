package gregtech.api.pipenet.longdist;

import gregtech.api.metatileentity.MetaTileEntityHolder;
import gregtech.api.util.world.DummySaveHandler;
import gregtech.common.metatileentities.storage.MetaTileEntityLongDistanceEndpoint;
import gregtech.common.pipelike.fluidpipe.longdistance.MetaTileEntityLDFluidEndpoint;
import gregtech.common.pipelike.itempipe.longdistance.LDItemPipeType;
import gregtech.common.pipelike.itempipe.longdistance.MetaTileEntityLDItemEndpoint;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.profiler.Profiler;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.WorldProviderSurface;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.gen.ChunkProviderServer;
import net.minecraft.world.storage.ISaveHandler;
import net.minecraft.world.storage.MapStorage;
import net.minecraft.world.storage.WorldInfo;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.lang.reflect.Constructor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

@ExtendWith(HeadlessMteTestExtension.class)
public class LongDistanceUnloadQueueAndBoundaryMergeTest {
    public static final BlockPos OUTPUT = new BlockPos(15, 64, 15);
    private static final ResourceLocation ID = new ResourceLocation("gregtech", "ld_boundary_test");

    @Test
    void cachedItemHandlerRejectsAnOutputQueuedForUnload() {
        Capability<IItemHandler> previous = CapabilityItemHandler.ITEM_HANDLER_CAPABILITY;
        CapabilityItemHandler.ITEM_HANDLER_CAPABILITY = capability();
        try {
            TestWorld world = TestWorld.create();
            var input = new MetaTileEntityLDItemEndpoint(ID);
            createLine(world, input, new MetaTileEntityLDItemEndpoint(ID));
            world.putTarget(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, new ItemStackHandler(2));
            IItemHandler cached = input.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.NORTH);
            ItemStack stack = new ItemStack(Items.IRON_INGOT);
            assertEquals(2, cached.getSlots());
            Chunk chunk = world.chunk(OUTPUT);
            chunk.unloadQueued = true;
            assertEquals(0, cached.getSlots());
            assertSame(stack, cached.insertItem(0, stack, false));
            assertTrue(chunk.unloadQueued);
        } finally {
            CapabilityItemHandler.ITEM_HANDLER_CAPABILITY = previous;
        }
    }

    @Test
    void cachedFluidHandlerRejectsATargetQueuedForUnload() {
        Capability<IFluidHandler> previous = CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY;
        CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY = capability();
        try {
            TestWorld world = TestWorld.create();
            var input = new MetaTileEntityLDFluidEndpoint(ID);
            createLine(world, input, new MetaTileEntityLDFluidEndpoint(ID));
            world.putTarget(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, new FluidTank(1000));
            IFluidHandler cached = input.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY,
                    EnumFacing.NORTH);
            assertEquals(1, cached.getTankProperties().length);
            FluidStack water = new FluidStack(FluidRegistry.WATER, 100);
            Chunk chunk = world.chunk(OUTPUT.south());
            chunk.unloadQueued = true;
            assertEquals(0, cached.getTankProperties().length);
            assertEquals(0, cached.fill(water, true));
            assertTrue(chunk.unloadQueued);
        } finally {
            CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY = previous;
        }
    }

    @Test
    void placingABoundaryPipeMergesAnOfflineNetworkAndInvalidatesThePair() {
        TestWorld world = TestWorld.create();
        var input = new MetaTileEntityLDItemEndpoint(ID);
        LongDistanceNetwork first = createLine(world, input, new MetaTileEntityLDItemEndpoint(ID));
        BlockPos onlinePipe = OUTPUT.north(), boundary = onlinePipe.down(), offlinePipe = boundary.east();
        var second = input.getPipeType().createNetwork(world);
        second.onPlacePipe(offlinePipe);
        var third = new MetaTileEntityLDItemEndpoint(ID);
        new Holder(world, offlinePipe.east(), third);
        second.onPlaceEndpoint(third);
        second.onEndpointUnload(third);
        var access = mock(BlockLongDistancePipe.PlacementAccess.class);
        when(access.isChunkAvailable(any())).thenAnswer(invocation -> invocation.<BlockPos>getArgument(0).getX() < 16);
        when(access.getNetworkPart(offlinePipe)).thenAnswer(call -> fail("Read an unavailable pipe"));
        when(access.getNetworkPart(onlinePipe)).thenReturn(() -> LDItemPipeType.INSTANCE);
        when(access.getEndpoint(offlinePipe)).thenAnswer(call -> fail("Read an unavailable endpoint"));
        when(access.getNetwork(any())).thenAnswer(call -> LongDistanceNetwork.get(world, call.getArgument(0)));
        assertEquals(OUTPUT, input.getLink().pos());
        BlockLongDistancePipe.placePipe(LDItemPipeType.INSTANCE, boundary, access);
        assertSame(first, LongDistanceNetwork.get(world, offlinePipe));
        assertEquals(3, first.getEndpointAmount());
        assertNull(input.getLink());
    }

    public static LongDistanceNetwork createLine(TestWorld world, MetaTileEntityLongDistanceEndpoint input,
                                                 MetaTileEntityLongDistanceEndpoint output) {
        var network = input.getPipeType().createNetwork(world);
        int length = Math.max(32, input.getPipeType().getMinLength());
        BlockPos start = OUTPUT.north(length);
        new Holder(world, start, input);
        new Holder(world, OUTPUT, output);
        input.setIoType(ILDEndpoint.IOType.INPUT);
        output.setIoType(ILDEndpoint.IOType.OUTPUT);
        world.chunk(start);
        world.chunk(OUTPUT);
        for (int z = 1; z < length; z++) network.onPlacePipe(start.south(z));
        network.onPlaceEndpoint(input);
        network.onPlaceEndpoint(output);
        return network;
    }

    @SuppressWarnings("unchecked")
    public static <T> Capability<T> capability() {
        Capability<T> capability = mock(Capability.class, withSettings().mockMaker("mock-maker-inline"));
        when(capability.cast(any())).thenAnswer(invocation -> invocation.getArgument(0));
        return capability;
    }

    private static final class Holder extends MetaTileEntityHolder {
        private Holder(WorldServer world, BlockPos pos, MetaTileEntityLongDistanceEndpoint endpoint) {
            setWorld(world);
            setPos(pos);
            setRawMetaTileEntity(endpoint);
        }
    }

    public static final class TestWorld extends WorldServer {
        private TestWorld() { super(null, null, null, 0, null); }
        public static TestWorld create() {
            try {
                var factoryClass = Class.forName("sun.reflect.ReflectionFactory");
                var factory = factoryClass.getMethod("getReflectionFactory").invoke(null);
                var base = World.class.getDeclaredConstructor(ISaveHandler.class, WorldInfo.class, WorldProvider.class,
                        Profiler.class, boolean.class);
                var constructor = (Constructor<?>) factoryClass.getMethod("newConstructorForSerialization", Class.class,
                        Constructor.class).invoke(factory, TestWorld.class, base);
                var save = new DummySaveHandler();
                var world = (TestWorld) constructor.newInstance(save, new WorldInfo(new NBTTagCompound()),
                        new WorldProviderSurface(), new Profiler(), false);
                world.mapStorage = new MapStorage(null);
                world.chunkProvider = new ChunkProviderServer(world, save, null);
                return world;
            } catch (ReflectiveOperationException e) {
                throw new AssertionError("Cannot initialize the headless world", e);
            }
        }
        public Chunk chunk(BlockPos pos) {
            int x = pos.getX() >> 4;
            int z = pos.getZ() >> 4;
            return getChunkProvider().loadedChunks.computeIfAbsent(ChunkPos.asLong(x, z), key -> {
                Chunk chunk = new Chunk(this, x, z);
                chunk.markLoaded(true);
                return chunk;
            });
        }
        private <H> void putTarget(Capability<H> capability, H target) {
            BlockPos pos = OUTPUT.south();
            chunk(pos).getTileEntityMap().put(pos, new TileEntity() {
                @Override
                public <T> T getCapability(Capability<T> requested, EnumFacing facing) {
                    return requested == capability ? capability.cast(target) : null;
                }
            });
        }
    }
}
