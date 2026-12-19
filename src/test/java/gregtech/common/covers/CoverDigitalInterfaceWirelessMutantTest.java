package gregtech.common.covers;

import gregtech.api.capability.GregtechDataCodes;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
import gregtech.api.util.world.DummySaveHandler;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTUtil;
import net.minecraft.profiler.Profiler;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldProviderSurface;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.storage.WorldInfo;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidTankProperties;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(HeadlessMteTestExtension.class)
class CoverDigitalInterfaceWirelessMutantTest {

    private static final CoverDefinition DEF = new CoverDefinition(
            new ResourceLocation("gregtech", "test_cdi_wireless_mut"),
            CoverDigitalInterfaceWireless::new, new ItemStack(Items.ENDER_PEARL));
    private static final BlockPos REMOTE = new BlockPos(32, 64, 32);

    @Test
    void updateCallsIsBlockLoadedWithAllowEmptyFalseAndQueriesLoadedTile() {
        TrackingWorld world = new TrackingWorld(false, false);
        CoverDigitalInterfaceWireless cover = createWithRemote(world, 20L, REMOTE);

        cover.update();
        assertEquals(1, world.loadChecks.get());
        assertFalse(world.lastAllowEmpty.get());
        assertEquals(0, world.teLookups.get());

        world.loaded = true;
        cover.update();
        assertEquals(2, world.loadChecks.get());
        assertFalse(world.lastAllowEmpty.get());
        assertEquals(1, world.teLookups.get());
    }

    @Test
    void updateSkipsRemoteLookupOnClientNonMultipleOfTwentyAndNullRemote() {
        TrackingWorld clientWorld = new TrackingWorld(true, true);
        createWithRemote(clientWorld, 20L, REMOTE).update();
        assertEquals(0, clientWorld.teLookups.get());

        TrackingWorld offTickWorld = new TrackingWorld(false, true);
        createWithRemote(offTickWorld, 1L, REMOTE).update();
        assertEquals(0, offTickWorld.teLookups.get());

        TrackingWorld nullRemoteWorld = new TrackingWorld(false, true);
        createWithRemote(nullRemoteWorld, 20L, null).update();
        assertEquals(0, nullRemoteWorld.loadChecks.get());
    }

    @Test
    void updateInvokesSuperUpdateToSyncCapabilities() {
        TrackingWorld world = new TrackingWorld(false, false);
        CoverableView view = mock(CoverableView.class);
        when(view.getWorld()).thenReturn(world);
        when(view.getOffsetTimer()).thenReturn(20L);
        when(view.getPos()).thenReturn(BlockPos.ORIGIN);
        IFluidHandler fluids = mock(IFluidHandler.class);
        IFluidTankProperties tank = mock(IFluidTankProperties.class);
        when(tank.getContents()).thenReturn(new FluidStack(FluidRegistry.WATER, 500));
        when(tank.getCapacity()).thenReturn(4000);
        when(fluids.getTankProperties()).thenReturn(new IFluidTankProperties[] { tank });
        CoverDigitalInterfaceWireless cover = new CoverDigitalInterfaceWireless(DEF, view, EnumFacing.NORTH) {
            @Override public IFluidHandler getFluidCapability() { return fluids; }
        };
        NBTTagCompound tag = new NBTTagCompound();
        tag.setByte("cdiMode", (byte) CoverDigitalInterface.MODE.FLUID.ordinal());
        cover.readFromNBT(tag);
        cover.update();
        verify(view).writeCoverData(eq(cover), eq(GregtechDataCodes.UPDATE_FLUID), any());
    }

    private static CoverDigitalInterfaceWireless createWithRemote(TrackingWorld world, long timer, BlockPos remote) {
        CoverableView view = mock(CoverableView.class);
        when(view.getWorld()).thenReturn(world);
        when(view.getOffsetTimer()).thenReturn(timer);
        when(view.getPos()).thenReturn(BlockPos.ORIGIN);
        CoverDigitalInterfaceWireless cover = new CoverDigitalInterfaceWireless(DEF, view, EnumFacing.SOUTH);
        if (remote != null) {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setTag("cdiRemote", NBTUtil.createPosTag(remote));
            cover.readFromNBT(tag);
        }
        return cover;
    }

    private static final class TrackingWorld extends World {

        boolean loaded;
        final AtomicInteger loadChecks = new AtomicInteger();
        final AtomicInteger teLookups = new AtomicInteger();
        final AtomicBoolean lastAllowEmpty = new AtomicBoolean(true);

        TrackingWorld(boolean remote, boolean loaded) {
            super(new DummySaveHandler(), new WorldInfo(new NBTTagCompound()),
                    new WorldProviderSurface(), new Profiler(), remote);
            this.loaded = loaded;
        }

        @Override
        protected IChunkProvider createChunkProvider() {
            return null;
        }

        @Override
        protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) {
            return false;
        }

        @Override
        public BlockPos getSpawnPoint() {
            return BlockPos.ORIGIN;
        }

        @Override
        public boolean isBlockLoaded(BlockPos pos, boolean allowEmpty) {
            loadChecks.incrementAndGet();
            lastAllowEmpty.set(allowEmpty);
            return loaded;
        }

        @Override
        public TileEntity getTileEntity(BlockPos pos) {
            teLookups.incrementAndGet();
            return null;
        }
    }
}
