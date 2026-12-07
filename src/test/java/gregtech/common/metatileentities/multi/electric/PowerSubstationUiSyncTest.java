package gregtech.common.metatileentities.multi.electric;

import gregtech.api.metatileentity.multiblock.IBatteryData;
import gregtech.api.metatileentity.multiblock.ui.UISyncer;
import gregtech.api.util.function.ByteSupplier;
import gregtech.api.util.function.FloatSupplier;
import gregtech.common.metatileentities.multi.electric.MetaTileEntityPowerSubstation.PowerStationEnergyBank;

import net.minecraft.init.Bootstrap;
import net.minecraft.network.PacketBuffer;

import com.cleanroommc.modularui.utils.serialization.IByteBufDeserializer;
import com.cleanroommc.modularui.utils.serialization.IByteBufSerializer;
import io.netty.buffer.Unpooled;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.io.IOException;
import java.math.BigInteger;
import java.util.Collection;
import java.util.Collections;
import java.util.function.BooleanSupplier;
import java.util.function.DoubleSupplier;
import java.util.function.IntSupplier;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PowerSubstationUiSyncTest {

    @BeforeAll
    static void setUp() {
        Bootstrap.register();
    }

    @Test
    void displaySnapshotStaysAlignedWhenClientStructureFormedLagsBehindServer() {
        PowerStationEnergyBank serverBank = createBank(1_000_000L, 400_000L);
        PowerSubstationStats serverStats = new PowerSubstationStats();
        serverStats.recordEnergyIn(20_000L);
        serverStats.recordEnergyOut(4_000L);
        serverStats.tickSecond();

        PacketBuffer wire = new PacketBuffer(Unpooled.buffer());
        PowerSubstationStats.DisplaySnapshot serverSnap = serverStats.syncDisplaySnapshot(
                new BufferSyncer(wire, true), true, serverBank, () -> 125L);

        PowerSubstationStats clientStats = new PowerSubstationStats();
        PowerSubstationStats.DisplaySnapshot clientSnap = clientStats.syncDisplaySnapshot(
                new BufferSyncer(wire, false), false, null, () -> 0L);

        assertNotNull(serverSnap);
        assertNotNull(clientSnap);
        assertEquals(0, wire.readableBytes());
        assertEquals(BigInteger.valueOf(400_000L), clientSnap.stored);
        assertEquals(BigInteger.valueOf(1_000_000L), clientSnap.capacity);
        assertEquals(125L, clientSnap.passiveDrain);
        assertEquals(BigInteger.valueOf(1_000L), clientSnap.avgIn);
        assertEquals(BigInteger.valueOf(200L), clientSnap.avgOut);
        assertEquals(BigInteger.valueOf(37L), clientSnap.timeToFillSeconds);
        assertNull(clientSnap.timeToDrainSeconds);
    }

    @Test
    void displaySnapshotDoesNotUnderflowBufferWhenServerUnformedOrBankMissing() {
        PowerStationEnergyBank serverBank = createBank(500_000L, 100_000L);
        PowerSubstationStats stats = new PowerSubstationStats();

        PacketBuffer unformedWire = new PacketBuffer(Unpooled.buffer());
        assertNull(stats.syncDisplaySnapshot(new BufferSyncer(unformedWire, true), false, serverBank, () -> 10L));
        assertNull(stats.syncDisplaySnapshot(new BufferSyncer(unformedWire, false), true, null, () -> 10L));
        assertEquals(0, unformedWire.readableBytes());

        PacketBuffer nullBankWire = new PacketBuffer(Unpooled.buffer());
        assertNull(stats.syncDisplaySnapshot(new BufferSyncer(nullBankWire, true), true, null, () -> 10L));
        assertNull(stats.syncDisplaySnapshot(new BufferSyncer(nullBankWire, false), true, null, () -> 10L));
        assertEquals(0, nullBankWire.readableBytes());
    }

    @Test
    void underOneHourWarningSyncsAccuratelyAcrossAllGuardAndExactHourBoundary() {
        PowerStationEnergyBank bank = createBank(1_000_000L, 71_980L);
        PowerSubstationStats stats = new PowerSubstationStats();
        assertFalse(stats.isUnderOneHourLeft(false, bank));
        assertFalse(stats.isUnderOneHourLeft(true, null));
        assertFalse(stats.isUnderOneHourLeft(true, bank));

        stats.recordEnergyOut(10L);
        stats.tickSecond();
        stats.recordEnergyOut(20L);
        stats.tickSecond();
        assertTrue(stats.isUnderOneHourLeft(true, bank));

        PacketBuffer wire = new PacketBuffer(Unpooled.buffer());
        assertTrue(stats.syncUnderOneHourWarning(new BufferSyncer(wire, true), true, bank));
        assertTrue(new PowerSubstationStats().syncUnderOneHourWarning(new BufferSyncer(wire, false), false, null));
        assertEquals(0, wire.readableBytes());

        PowerStationEnergyBank ampleBank = createBank(1_000_000L, 72_000L);
        assertFalse(stats.isUnderOneHourLeft(true, ampleBank));
        PacketBuffer safeWire = new PacketBuffer(Unpooled.buffer());
        assertFalse(stats.syncUnderOneHourWarning(new BufferSyncer(safeWire, true), true, ampleBank));
        assertFalse(new PowerSubstationStats().syncUnderOneHourWarning(new BufferSyncer(safeWire, false), true, null));
    }

    private static PowerStationEnergyBank createBank(long capacity, long stored) {
        IBatteryData battery = Mockito.mock(IBatteryData.class);
        Mockito.when(battery.getCapacity()).thenReturn(capacity);
        Mockito.when(battery.getTier()).thenReturn(1);
        Mockito.when(battery.getBatteryName()).thenReturn("test_battery");
        PowerStationEnergyBank bank = new PowerStationEnergyBank(Collections.singletonList(battery));
        bank.fill(stored);
        return bank;
    }

    private static final class BufferSyncer implements UISyncer {

        private final PacketBuffer buf;
        private final boolean server;

        private BufferSyncer(PacketBuffer buf, boolean server) {
            this.buf = buf;
            this.server = server;
        }

        @Override
        public boolean syncBoolean(@NotNull BooleanSupplier initial) {
            if (server) {
                boolean v = initial.getAsBoolean();
                buf.writeBoolean(v);
                return v;
            }
            return buf.readBoolean();
        }

        @Override
        public long syncLong(@NotNull LongSupplier initial) {
            if (server) {
                long v = initial.getAsLong();
                buf.writeLong(v);
                return v;
            }
            return buf.readLong();
        }

        @Override
        public <T> T syncObject(@NotNull Supplier<@NotNull T> initial, IByteBufSerializer<T> serializer,
                                IByteBufDeserializer<T> deserializer) {
            if (server) {
                T v = initial.get();
                serializer.serializeSafe(buf, v);
                return v;
            }
            try {
                return deserializer.deserialize(buf);
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        }

        @Override
        public int syncInt(@NotNull IntSupplier initial) { throw new UnsupportedOperationException(); }

        @Override
        public byte syncByte(@NotNull ByteSupplier initial) { throw new UnsupportedOperationException(); }

        @Override
        public double syncDouble(@NotNull DoubleSupplier initial) { throw new UnsupportedOperationException(); }

        @Override
        public float syncFloat(@NotNull FloatSupplier initial) { throw new UnsupportedOperationException(); }

        @Override
        public <T, C extends Collection<T>> C syncCollection(C initial, IByteBufSerializer<T> serializer,
                                                             IByteBufDeserializer<T> deserializer) {
            throw new UnsupportedOperationException();
        }

        @Override
        public <T> T[] syncArray(T[] initial, IByteBufSerializer<T> serializer, IByteBufDeserializer<T> deserializer) {
            throw new UnsupportedOperationException();
        }
    }
}
