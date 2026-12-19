package gregtech.common.covers;

import gregtech.api.GTValues;
import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.IEnergyContainer;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
import gregtech.api.wireless.TransferContext;
import gregtech.api.wireless.TransferResult;
import gregtech.api.wireless.WirelessEnergyService;
import gregtech.api.wireless.WirelessNetworkView;
import gregtech.api.util.world.DummySaveHandler;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.QueuedUnloadTestWorld;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.profiler.Profiler;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldProviderSurface;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.storage.WorldInfo;
import net.minecraftforge.common.capabilities.Capability;

import com.mojang.authlib.GameProfile;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.math.BigInteger;
import java.util.Collections;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(HeadlessMteTestExtension.class)
class CoverWirelessEnergyEdgeTest {

    private static final UUID OWNER = new UUID(1L, 2L);
    private static final CoverDefinition COVER_DEF = new CoverDefinition(
            new ResourceLocation("gregtech", "test_we_edge"),
            (d, v, s) -> new CoverWirelessEnergy(d, v, s, GTValues.LV, true), ItemStack.EMPTY);
    private static final CoverDefinition LEGACY_DEF = new CoverDefinition(
            new ResourceLocation("gregtech", "test_we_legacy_edge"),
            (d, v, s) -> new WirelessEnergyCover(d, v, s, GTValues.LV, true), ItemStack.EMPTY);
    private static Capability<IEnergyContainer> prevEnergyCap;

    @BeforeAll
    @SuppressWarnings("unchecked")
    static void setUpCap() {
        prevEnergyCap = GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER;
        GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER = mock(Capability.class, CALLS_REAL_METHODS);
    }

    @AfterAll
    static void tearDownCap() {
        GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER = prevEnergyCap;
    }

    @Test
    void saturatingMultiplyHandlesNonPositiveExactAndOverflow() {
        assertEquals(0L, CoverWirelessEnergy.saturatingMultiply(0L, 10L));
        assertEquals(0L, CoverWirelessEnergy.saturatingMultiply(-5L, 10L));
        assertEquals(0L, CoverWirelessEnergy.saturatingMultiply(10L, -1L));
        assertEquals((Long.MAX_VALUE / 2L) * 2L, CoverWirelessEnergy.saturatingMultiply(Long.MAX_VALUE / 2L, 2L));
        assertEquals(Long.MAX_VALUE, CoverWirelessEnergy.saturatingMultiply(Long.MAX_VALUE / 2L + 1L, 2L));
    }

    @Test
    void coverWirelessEnergyAttachAndNbtRoundTrip() {
        CoverableView view = mock(CoverableView.class);
        IEnergyContainer container = mock(IEnergyContainer.class);
        when(view.getCapability(GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER, EnumFacing.EAST))
                .thenReturn(container);
        CoverWirelessEnergy cover = new CoverWirelessEnergy(COVER_DEF, view, EnumFacing.NORTH, GTValues.LV, false);
        assertTrue(cover.canAttach(view, EnumFacing.EAST));
        assertFalse(cover.canAttach(view, EnumFacing.NORTH));

        World world = minimalWorld(false);
        EntityPlayer player = new EntityPlayer(world, new GameProfile(OWNER, "w")) {
            @Override public boolean isSpectator() { return false; }
            @Override public boolean isCreative() { return false; }
        };
        cover.onAttachment(view, EnumFacing.NORTH, null, ItemStack.EMPTY);
        cover.onAttachment(view, EnumFacing.NORTH, player, ItemStack.EMPTY);
        NBTTagCompound tag = new NBTTagCompound();
        cover.writeToNBT(tag);
        assertEquals(OWNER, tag.getUniqueId("owner"));
        tag.setInteger("channel", 5);
        cover.readFromNBT(tag);
        NBTTagCompound persisted = new NBTTagCompound();
        cover.writeToNBT(persisted);
        assertEquals(5, persisted.getInteger("channel"));
        tag.setInteger("channel", -3);
        cover.readFromNBT(tag);
        cover.readFromNBT(new NBTTagCompound());
    }

    @Test
    void pushEnergyHandlesPartialRefundFailureSafely() {
        IEnergyContainer container = mock(IEnergyContainer.class);
        WirelessEnergyService service = mock(WirelessEnergyService.class);
        when(container.outputsEnergy(EnumFacing.UP)).thenReturn(true);
        when(container.getEnergyStored()).thenReturn(100L);
        when(container.extractEnergy(100L)).thenReturn(100L);
        when(container.insertEnergy(100L)).thenReturn(20L);
        when(service.getChannels(OWNER)).thenReturn(Collections.emptyList());
        when(service.insert(OWNER, 0, 100L, TransferContext.HATCH)).thenReturn(TransferResult.networkFull());

        CoverWirelessEnergy.pushEnergy(container, EnumFacing.UP, 200L, service, OWNER, 0, BlockPos.ORIGIN);

        verify(container).insertEnergy(100L);
    }

    @Test
    void legacyWirelessCoverChecksSideParameterAndSkipsNullOrClientWorld() {
        CoverableView view = mock(CoverableView.class);
        IEnergyContainer container = mock(IEnergyContainer.class);
        when(view.getCapability(GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER, null)).thenReturn(container);
        WirelessEnergyCover cover = new WirelessEnergyCover(LEGACY_DEF, view, EnumFacing.NORTH, GTValues.LV, true);

        assertTrue(cover.canAttach(view, EnumFacing.UP));
        assertFalse(cover.canAttach(view, EnumFacing.NORTH));

        cover.update();
        when(view.getWorld()).thenReturn(new QueuedUnloadTestWorld(true));
        cover.update();
        verify(view, never()).getCapability(GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER, EnumFacing.NORTH);

        QueuedUnloadTestWorld server = new QueuedUnloadTestWorld(false);
        server.chunkAt(BlockPos.ORIGIN);
        when(view.getWorld()).thenReturn(server);
        when(view.getPos()).thenReturn(BlockPos.ORIGIN);
        cover.update();
        assertTrue(WirelessEnergyCover.getMetaTileEntity(null) == null);
        assertTrue(WirelessEnergyCover.getMetaTileEntity(new TileEntity() {}) == null);
    }

    @Test
    void pullEnergyGuardsDisabledZeroAndFailedExtraction() {
        IEnergyContainer container = mock(IEnergyContainer.class);
        WirelessEnergyService service = mock(WirelessEnergyService.class);
        WirelessEnergyCover.pullEnergy(container, EnumFacing.UP, 64L, service, OWNER, BlockPos.ORIGIN);
        verifyNoInteractions(service);

        when(container.inputsEnergy(EnumFacing.UP)).thenReturn(true);
        when(container.getEnergyCanBeInserted()).thenReturn(0L);
        WirelessEnergyCover.pullEnergy(container, EnumFacing.UP, 64L, service, OWNER, BlockPos.ORIGIN);
        verifyNoInteractions(service);

        when(container.getEnergyCanBeInserted()).thenReturn(64L);
        WirelessNetworkView emptyView = new WirelessNetworkView(
                OWNER, 0, "Main", BigInteger.ZERO, BigInteger.ZERO, BigInteger.ZERO, false, 0);
        when(service.getView(OWNER)).thenReturn(emptyView);
        WirelessEnergyCover.pullEnergy(container, EnumFacing.UP, 64L, service, OWNER, BlockPos.ORIGIN);
        verify(container, never()).insertEnergy(64L);

        WirelessNetworkView funded = new WirelessNetworkView(
                OWNER, 0, "Main", BigInteger.valueOf(50L), BigInteger.ZERO, BigInteger.ZERO, false, 0);
        when(service.getView(OWNER)).thenReturn(funded);
        when(container.insertEnergy(50L)).thenReturn(50L);
        when(service.extract(OWNER, 50L, TransferContext.HATCH)).thenReturn(TransferResult.insufficientEnergy());
        WirelessEnergyCover.pullEnergy(container, EnumFacing.UP, 64L, service, OWNER, BlockPos.ORIGIN);
        verify(service).extract(OWNER, 50L, TransferContext.HATCH);
    }

    private static World minimalWorld(boolean remote) {
        return new World(new DummySaveHandler(), new WorldInfo(new NBTTagCompound()),
                new WorldProviderSurface(), new Profiler(), remote) {
            @Override public BlockPos getSpawnPoint() { return BlockPos.ORIGIN; }
            @Override protected IChunkProvider createChunkProvider() { return null; }
            @Override protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) { return false; }
        };
    }
}
