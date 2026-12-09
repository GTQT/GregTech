package gregtech.api.pipenet.longdist;

import gregtech.api.pipenet.longdist.LongDistanceStrictPointToPointTest.EndpointHolder;
import gregtech.api.pipenet.longdist.LongDistanceStrictPointToPointTest.TestLevel;
import gregtech.common.metatileentities.storage.MetaTileEntityLongDistanceEndpoint;
import gregtech.common.pipelike.fluidpipe.longdistance.MetaTileEntityLDFluidEndpoint;
import gregtech.common.pipelike.itempipe.longdistance.MetaTileEntityLDItemEndpoint;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidTankProperties;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

@ExtendWith(HeadlessMteTestExtension.class)
class LongDistanceEndpointCapabilityTest {

    private static final BlockPos INPUT = new BlockPos(0, 64, 0);
    private static final BlockPos OUTPUT = INPUT.east(111);
    private static final BlockPos STORAGE = OUTPUT.east();
    private static final ResourceLocation ID = new ResourceLocation("gregtech", "unit_ld_capability");
    private final StorageLevel level = new StorageLevel();

    @AfterEach
    void unloadLevel() {
        this.level.unload();
    }

    @Test
    void cachedItemHandlerRevalidatesSourceAndRejectsSlotsFromTheOldInventory() {
        Capability<IItemHandler> previous = CapabilityItemHandler.ITEM_HANDLER_CAPABILITY;
        CapabilityItemHandler.ITEM_HANDLER_CAPABILITY = mockCapability();
        try {
            Line line = new Line(this.level, () -> new MetaTileEntityLDItemEndpoint(ID));
            ItemStackHandler original = new ItemStackHandler(2);
            TileEntity oldTile = line.level.setStorage(original);
            IItemHandler cached = line.input.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.WEST);
            ItemStack ingot = new ItemStack(Items.IRON_INGOT);
            assertSame(oldTile, line.output.getNeighbor(EnumFacing.EAST));
            assertTrue(cached.insertItem(1, ingot, false).isEmpty());
            ItemStackHandler replacement = new ItemStackHandler(1);
            line.level.setStorage(replacement);
            assertFalse(oldTile.isInvalid());
            assertEquals(1, cached.getSlots());
            assertTrue(cached.getStackInSlot(1).isEmpty());
            assertEquals(0, cached.getSlotLimit(1));
            assertFalse(cached.isItemValid(1, ingot));
            assertSame(ingot, cached.insertItem(1, ingot, false));
            assertTrue(cached.insertItem(0, ingot, false).isEmpty());
            line.source.onChunkUnload();
            assertTrue(line.input.isValid());
            line.add(INPUT, EnumFacing.WEST).onLoad();
            assertSame(ingot, cached.insertItem(0, ingot, false));
            assertEquals(1, replacement.getStackInSlot(0).getCount());
        } finally {
            CapabilityItemHandler.ITEM_HANDLER_CAPABILITY = previous;
        }
    }

    @Test
    void cachedFluidHandlerAndPropertiesTrackTopologyAndReloadedDestination() {
        Capability<IFluidHandler> previous = CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY;
        CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY = mockCapability();
        try {
            Line line = new Line(this.level, () -> new MetaTileEntityLDFluidEndpoint(ID));
            FluidTank original = new FluidTank(1000);
            TileEntity oldTile = line.level.setStorage(original);
            IFluidHandler cached = line.input.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, EnumFacing.WEST);
            FluidStack water = new FluidStack(FluidRegistry.WATER, 100);
            assertSame(oldTile, line.output.getNeighbor(EnumFacing.EAST));
            assertEquals(100, cached.fill(water, true));
            IFluidTankProperties properties = cached.getTankProperties()[0];
            MetaTileEntityLongDistanceEndpoint third = line.add(INPUT.east(10).south(), EnumFacing.SOUTH);
            third.onLoad();
            assertEquals(0, cached.fill(water, true));
            assertNull(properties.getContents());
            third.onRemoval();
            line.level.storageLoaded = false;
            assertEquals(0, cached.fill(water, true));
            FluidTank replacement = new FluidTank(1000);
            line.level.setStorage(replacement);
            line.level.storageLoaded = true;
            assertFalse(oldTile.isInvalid());
            assertEquals(100, cached.fill(water, true));
            assertEquals(100, original.getFluidAmount());
            assertEquals(100, properties.getContents().amount);
        } finally {
            CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY = previous;
        }
    }

    @SuppressWarnings("unchecked")
    private static <T> Capability<T> mockCapability() {
        Capability<T> capability = mock(Capability.class, withSettings().mockMaker("mock-maker-inline"));
        when(capability.cast(any())).thenAnswer(invocation -> invocation.getArgument(0));
        return capability;
    }

    private static final class Line {

        private final StorageLevel level;
        private final Supplier<MetaTileEntityLongDistanceEndpoint> endpoints;
        private final EndpointHolder source;
        private final MetaTileEntityLongDistanceEndpoint input;
        private final MetaTileEntityLongDistanceEndpoint output;

        private Line(StorageLevel level, Supplier<MetaTileEntityLongDistanceEndpoint> endpoints) {
            this.level = level;
            this.endpoints = endpoints;
            this.input = endpoints.get();
            this.input.setFrontFacing(EnumFacing.WEST);
            this.source = new EndpointHolder(this.level, INPUT, this.input);
            this.output = add(OUTPUT, EnumFacing.WEST);
            LongDistanceNetwork network = this.input.getPipeType().createNetwork(this.level);
            for (int x = 1; x < 111; x++) {
                network.onPlacePipe(INPUT.east(x));
            }
            this.input.onLoad();
            this.output.onLoad();
        }

        private MetaTileEntityLongDistanceEndpoint add(BlockPos pos, EnumFacing front) {
            MetaTileEntityLongDistanceEndpoint endpoint = this.endpoints.get();
            endpoint.setFrontFacing(front);
            new EndpointHolder(this.level, pos, endpoint);
            return endpoint;
        }
    }

    private static final class StorageLevel extends TestLevel {

        private boolean storageLoaded = true;
        private TileEntity storage;

        private TileEntity setStorage(Object handler) {
            this.storage = new TileEntity() {

                @SuppressWarnings("unchecked")
                @Override
                public <T> T getCapability(Capability<T> capability, EnumFacing side) {
                    return (T) handler;
                }
            };
            return this.storage;
        }

        @Override
        protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) {
            return x != (STORAGE.getX() >> 4) || this.storageLoaded;
        }

        @Override
        public TileEntity getTileEntity(BlockPos pos) {
            if (pos.equals(STORAGE)) {
                assertTrue(this.storageLoaded);
                return this.storage;
            }
            return null;
        }
    }
}
