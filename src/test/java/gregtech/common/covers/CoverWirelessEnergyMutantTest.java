package gregtech.common.covers;

import gregtech.api.GTValues;
import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.IEnergyContainer;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
import gregtech.api.util.GTLog;
import gregtech.api.wireless.TransferContext;
import gregtech.api.wireless.TransferResult;
import gregtech.api.wireless.WirelessEnergyService;
import gregtech.api.wireless.WirelessNetworkView;
import gregtech.common.wireless.WirelessEnergyServiceImpl;
import gregtech.common.wireless.WirelessTeamResolver;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.HeadlessServerWorld;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.event.world.WorldEvent;

import org.apache.logging.log4j.Logger;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.math.BigInteger;
import java.util.Collections;
import java.util.UUID;

import static gregtech.common.wireless.WirelessEnergyNetwork.DEFAULT_CHANNEL_ID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(HeadlessMteTestExtension.class)
class CoverWirelessEnergyMutantTest {

    private static final UUID OWNER = new UUID(1L, 77L);
    private static final EnumFacing SIDE = EnumFacing.UP;
    private static Capability<IEnergyContainer> prevEnergyCap;

    @BeforeAll
    @SuppressWarnings("unchecked")
    static void initCap() {
        prevEnergyCap = GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER;
        GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER = mock(Capability.class, CALLS_REAL_METHODS);
    }

    @AfterAll
    static void restoreCap() {
        GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER = prevEnergyCap;
    }

    @Test
    void inputCoverRunsAtTickTwentyUsesInputAmperageAndSkipsWhenInputDisabled() {
        HeadlessServerWorld world = new HeadlessServerWorld();
        WirelessEnergyServiceImpl service = new WirelessEnergyServiceImpl();
        service.onWorldLoad(new WorldEvent.Load(world));
        WirelessTeamResolver.setOverride(OWNER, OWNER);
        try {
            service.insert(OWNER, DEFAULT_CHANNEL_ID, 256L, TransferContext.HATCH);
            IEnergyContainer container = mock(IEnergyContainer.class);
            when(container.inputsEnergy(SIDE)).thenReturn(true);
            when(container.getInputAmperage()).thenReturn(4L);
            when(container.getOutputAmperage()).thenReturn(1L);
            when(container.acceptEnergyFromNetwork(SIDE, GTValues.V[GTValues.LV], 4L)).thenReturn(4L);

            CoverWirelessEnergy cover = inputCover(world, 20L, container);
            cover.update();
            assertEquals(BigInteger.valueOf(128L), service.getView(OWNER, DEFAULT_CHANNEL_ID).getStored());

            when(container.inputsEnergy(SIDE)).thenReturn(false);
            cover.update();
            assertEquals(BigInteger.valueOf(128L), service.getView(OWNER, DEFAULT_CHANNEL_ID).getStored());
        } finally {
            WirelessTeamResolver.removeOverride(OWNER);
            service.onWorldUnload(new WorldEvent.Unload(world));
        }
    }

    @Test
    void pushEnergyLogsOnlyWhenRefundIsLessThanUnaccepted() {
        Logger prev = GTLog.logger;
        Logger mockLogger = mock(Logger.class);
        GTLog.logger = mockLogger;
        try {
            IEnergyContainer fullRefund = outputContainer(64L, 32L);
            WirelessEnergyService service = mock(WirelessEnergyService.class);
            when(service.getChannels(OWNER)).thenReturn(Collections.emptyList());
            when(service.insert(OWNER, DEFAULT_CHANNEL_ID, 32L, TransferContext.HATCH))
                    .thenReturn(TransferResult.success(0L));

            CoverWirelessEnergy.pushEnergy(fullRefund, SIDE, 32L, service, OWNER, DEFAULT_CHANNEL_ID, BlockPos.ORIGIN);
            verify(mockLogger, never()).error(anyString(), any(), any(), any(), any());

            IEnergyContainer partialRefund = outputContainer(64L, 10L);
            CoverWirelessEnergy.pushEnergy(
                    partialRefund, SIDE, 32L, service, OWNER, DEFAULT_CHANNEL_ID, BlockPos.ORIGIN);
            verify(mockLogger).error(anyString(), any(BlockPos.class), anyLong(), any(UUID.class), anyInt());
        } finally {
            GTLog.logger = prev;
        }
    }

    @Test
    void pullEnergyLogsOnlyWhenServiceExtractionFails() {
        Logger prev = GTLog.logger;
        Logger mockLogger = mock(Logger.class);
        GTLog.logger = mockLogger;
        try {
            IEnergyContainer container = mock(IEnergyContainer.class);
            when(container.inputsEnergy(SIDE)).thenReturn(true);
            when(container.getEnergyCanBeInserted()).thenReturn(32L);
            when(container.insertEnergy(32L)).thenReturn(32L);
            WirelessEnergyService service = mock(WirelessEnergyService.class);
            WirelessNetworkView view = new WirelessNetworkView(
                    OWNER, DEFAULT_CHANNEL_ID, "d", BigInteger.valueOf(64L), BigInteger.ZERO, BigInteger.ZERO, false, 0);
            when(service.getView(OWNER)).thenReturn(view);
            when(service.extract(OWNER, 32L, TransferContext.HATCH)).thenReturn(TransferResult.success(32L));

            WirelessEnergyCover.pullEnergy(container, SIDE, 32L, service, OWNER, BlockPos.ORIGIN);
            verify(mockLogger, never()).error(anyString(), any(), any(), any(), any());

            when(service.extract(OWNER, 32L, TransferContext.HATCH)).thenReturn(TransferResult.insufficientEnergy());
            WirelessEnergyCover.pullEnergy(container, SIDE, 32L, service, OWNER, BlockPos.ORIGIN);
            verify(mockLogger).error(anyString(), any(BlockPos.class), anyLong(), any(UUID.class), any());
        } finally {
            GTLog.logger = prev;
        }
    }

    @Test
    void saturatingMultiplyReturnsZeroForNegativeOperands() {
        assertEquals(0L, CoverWirelessEnergy.saturatingMultiply(-1L, 5L));
        assertEquals(0L, CoverWirelessEnergy.saturatingMultiply(5L, -1L));
        assertEquals(0L, CoverWirelessEnergy.saturatingMultiply(0L, 5L));
    }

    private static IEnergyContainer outputContainer(long stored, long refunded) {
        IEnergyContainer container = mock(IEnergyContainer.class);
        when(container.outputsEnergy(SIDE)).thenReturn(true);
        when(container.getEnergyStored()).thenReturn(stored);
        when(container.extractEnergy(32L)).thenReturn(32L);
        when(container.insertEnergy(32L)).thenReturn(refunded);
        return container;
    }

    private static CoverWirelessEnergy inputCover(HeadlessServerWorld world, long timer, IEnergyContainer container) {
        CoverableView view = mock(CoverableView.class);
        when(view.getWorld()).thenReturn(world);
        when(view.getPos()).thenReturn(BlockPos.ORIGIN);
        when(view.getOffsetTimer()).thenReturn(timer);
        when(view.getCapability(GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER, SIDE)).thenReturn(container);
        CoverDefinition def = new CoverDefinition(new ResourceLocation("gregtech", "test_we_mut"),
                (d, v, s) -> new CoverWirelessEnergy(d, v, s, GTValues.LV, true), ItemStack.EMPTY);
        CoverWirelessEnergy cover = new CoverWirelessEnergy(def, view, SIDE, GTValues.LV, true);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("channel", DEFAULT_CHANNEL_ID);
        tag.setUniqueId("owner", OWNER);
        cover.readFromNBT(tag);
        return cover;
    }
}
