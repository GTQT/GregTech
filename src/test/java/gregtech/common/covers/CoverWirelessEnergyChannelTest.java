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
import gregtech.common.metatileentities.converter.MetaTileEntityConverter;
import gregtech.common.wireless.WirelessEnergyServiceImpl;
import gregtech.common.wireless.WirelessTeamResolver;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.HeadlessServerWorld;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.event.world.WorldEvent;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.math.BigInteger;
import java.util.Collections;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import static gregtech.common.wireless.WirelessEnergyNetwork.DEFAULT_CHANNEL_ID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(HeadlessMteTestExtension.class)
class CoverWirelessEnergyChannelTest {

    private static final UUID OWNER = new UUID(0L, 42L);
    private static final EnumFacing SIDE = EnumFacing.UP;

    @Test
    void pushEnergySkipsExtractionWhenSelectedChannelWasDeleted() {
        AtomicLong stored = new AtomicLong(64L);
        IEnergyContainer container = outputContainer(stored);
        WirelessEnergyService service = mock(WirelessEnergyService.class);
        WirelessNetworkView channelOne = new WirelessNetworkView(
                OWNER, 1, "Secondary", BigInteger.ZERO, BigInteger.ZERO, BigInteger.ZERO, false, 0);
        when(service.getChannels(OWNER)).thenReturn(Collections.singletonList(channelOne));
        when(service.getView(OWNER, DEFAULT_CHANNEL_ID)).thenReturn(WirelessNetworkView.EMPTY);

        CoverWirelessEnergy.pushEnergy(container, SIDE, 32L, service, OWNER, DEFAULT_CHANNEL_ID, BlockPos.ORIGIN);

        assertEquals(64L, stored.get());
        verify(container, never()).extractEnergy(anyLong());
        verify(service, never()).insert(OWNER, DEFAULT_CHANNEL_ID, 32L, TransferContext.HATCH);
    }

    @Test
    void pushEnergyProceedsForFirstTransferWhenOwnerHasNoNetworkYet() {
        AtomicLong stored = new AtomicLong(64L);
        IEnergyContainer container = outputContainer(stored);
        WirelessEnergyService service = mock(WirelessEnergyService.class);
        when(service.getChannels(OWNER)).thenReturn(Collections.emptyList());
        when(service.insert(OWNER, DEFAULT_CHANNEL_ID, 32L, TransferContext.HATCH))
                .thenReturn(TransferResult.success(32L));

        CoverWirelessEnergy.pushEnergy(container, SIDE, 32L, service, OWNER, DEFAULT_CHANNEL_ID, BlockPos.ORIGIN);

        assertEquals(32L, stored.get());
        verify(service).insert(OWNER, DEFAULT_CHANNEL_ID, 32L, TransferContext.HATCH);
    }

    @Test
    void updateFallsBackToFirstExistingChannelWhenDefaultChannelWasDeleted() {
        HeadlessServerWorld world = new HeadlessServerWorld();
        WirelessEnergyServiceImpl service = new WirelessEnergyServiceImpl();
        service.onWorldLoad(new WorldEvent.Load(world));
        WirelessTeamResolver.setOverride(OWNER, OWNER);
        try {
            int fallbackChannel = service.createChannel(OWNER, "Backup");
            assertTrue(service.deleteChannel(OWNER, DEFAULT_CHANNEL_ID));

            AtomicLong stored = new AtomicLong(64L);
            CoverWirelessEnergy cover = outputCover(world, outputContainer(stored));
            cover.update();

            assertEquals(32L, stored.get());
            assertTrue(service.getView(OWNER, DEFAULT_CHANNEL_ID).isEmpty());
            assertEquals(BigInteger.valueOf(32L), service.getView(OWNER, fallbackChannel).getStored());
        } finally {
            service.onWorldUnload(new WorldEvent.Unload(world));
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void pushEnergyExtractsFromFeToEuConverterFrontOnly() {
        Capability<IEnergyContainer> previous = GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER;
        try {
            GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER = mock(Capability.class, CALLS_REAL_METHODS);
            TestConverter converter = new TestConverter();
            EnumFacing front = converter.getFrontFacing();
            IEnergyContainer eu = converter.getCapability(GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER, front);
            assertEquals(64L, eu.insertEnergy(64L));

            WirelessEnergyService service = mock(WirelessEnergyService.class);
            when(service.getChannels(OWNER)).thenReturn(Collections.emptyList());
            when(service.insert(OWNER, DEFAULT_CHANNEL_ID, 32L, TransferContext.HATCH))
                    .thenReturn(TransferResult.success(32L));

            CoverWirelessEnergy.pushEnergy(eu, front.getOpposite(), 32L, service, OWNER, DEFAULT_CHANNEL_ID,
                    BlockPos.ORIGIN);
            assertEquals(64L, eu.getEnergyStored());

            CoverWirelessEnergy.pushEnergy(eu, front, 32L, service, OWNER, DEFAULT_CHANNEL_ID, BlockPos.ORIGIN);
            assertEquals(32L, eu.getEnergyStored());
        } finally {
            GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER = previous;
        }
    }

    private static IEnergyContainer outputContainer(AtomicLong stored) {
        IEnergyContainer container = mock(IEnergyContainer.class);
        when(container.outputsEnergy(SIDE)).thenReturn(true);
        when(container.getOutputAmperage()).thenReturn(1L);
        when(container.getEnergyStored()).thenAnswer(call -> stored.get());
        when(container.extractEnergy(anyLong())).thenAnswer(call -> {
            long taken = Math.min(stored.get(), call.getArgument(0));
            stored.addAndGet(-taken);
            return taken;
        });
        return container;
    }

    private static CoverWirelessEnergy outputCover(HeadlessServerWorld world, IEnergyContainer container) {
        CoverableView coverable = mock(CoverableView.class);
        when(coverable.getWorld()).thenReturn(world);
        when(coverable.getPos()).thenReturn(BlockPos.ORIGIN);
        when(coverable.getOffsetTimer()).thenReturn(0L);
        when(coverable.getCapability(GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER, SIDE)).thenReturn(container);

        CoverDefinition def = new CoverDefinition(new ResourceLocation("gregtech", "test_wireless_cover"),
                (d, view, side) -> new CoverWirelessEnergy(d, view, side, GTValues.LV, false), ItemStack.EMPTY);
        CoverWirelessEnergy cover = new CoverWirelessEnergy(def, coverable, SIDE, GTValues.LV, false);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("channel", DEFAULT_CHANNEL_ID);
        tag.setUniqueId("owner", OWNER);
        cover.readFromNBT(tag);
        return cover;
    }

    private static final class TestConverter extends MetaTileEntityConverter {

        private final World world = new HeadlessServerWorld();

        private TestConverter() {
            super(new ResourceLocation("gregtech", "test_cover_converter"), GTValues.LV, 1);
        }

        @Override
        public World getWorld() {
            return world;
        }
    }
}
