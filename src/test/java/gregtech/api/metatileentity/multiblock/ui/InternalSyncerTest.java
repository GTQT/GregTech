package gregtech.api.metatileentity.multiblock.ui;

import gregtech.api.util.function.ByteSupplier;
import gregtech.api.util.function.FloatSupplier;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketBuffer;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

import com.cleanroommc.modularui.utils.serialization.IByteBufAdapter;
import com.cleanroommc.modularui.utils.serialization.IByteBufDeserializer;
import com.cleanroommc.modularui.utils.serialization.IByteBufSerializer;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.DoubleSupplier;
import java.util.function.IntSupplier;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InternalSyncerTest {

    private static final IByteBufAdapter<String> STR_ADAPTER = new IByteBufAdapter<String>() {
        @Override
        public String deserialize(PacketBuffer buffer) {
            return buffer.readString(64);
        }

        @Override
        public void serialize(PacketBuffer buffer, String value) {
            buffer.writeString(value);
        }

        @Override
        public boolean areEqual(String a, String b) {
            return Objects.equals(a, b);
        }
    };

    private static Fluid testFluid;

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
        testFluid = RecipeUnitTestFixtures.testFluid("ui_syncer_test_fluid");
    }

    @Test
    void primitivesRoundTripFromServerSyncerToClientSyncer() {
        MultiblockUIBuilder.InternalSyncer server = new MultiblockUIBuilder().new InternalSyncer(true);
        MultiblockUIBuilder.InternalSyncer client = new MultiblockUIBuilder().new InternalSyncer(false);
        assertTrue(server.syncBoolean(true));
        assertEquals(7, server.syncInt(7));
        assertEquals(999_999_999_999L, server.syncLong(999_999_999_999L));
        assertEquals((byte) -4, server.syncByte((byte) -4));
        assertEquals(3.25D, server.syncDouble(3.25D));
        assertEquals(1.5F, server.syncFloat(1.5F));

        ByteBuf wire = Unpooled.buffer();
        server.writeBuffer(wire);
        client.readBuffer(wire);
        assertTrue(client.syncBoolean(false));
        assertEquals(7, client.syncInt(0));
        assertEquals(999_999_999_999L, client.syncLong(0L));
        assertEquals((byte) -4, client.syncByte((byte) 0));
        assertEquals(3.25D, client.syncDouble(0.0D));
        assertEquals(1.5F, client.syncFloat(0.0F));
    }

    @Test
    void objectsCollectionsAndArraysRoundTripAndRejectNullObject() {
        MultiblockUIBuilder.InternalSyncer server = new MultiblockUIBuilder().new InternalSyncer(true);
        MultiblockUIBuilder.InternalSyncer client = new MultiblockUIBuilder().new InternalSyncer(false);

        assertThrows(NullPointerException.class,
                () -> server.syncObject((Supplier<String>) () -> null, STR_ADAPTER));
        assertEquals("gtqt", server.syncObject("gtqt", STR_ADAPTER));
        assertEquals(Arrays.asList("a", "b"), server.syncCollection(Arrays.asList("a", "b"), STR_ADAPTER));
        assertArrayEquals(new String[] { "x", "y" }, server.syncArray(new String[] { "x", "y" }, STR_ADAPTER));

        ByteBuf wire = Unpooled.buffer();
        server.writeBuffer(wire);
        client.readBuffer(wire);

        assertEquals("gtqt", client.syncObject("", STR_ADAPTER));
        assertEquals(Arrays.asList("a", "b"), client.syncCollection(new ArrayList<>(), STR_ADAPTER));
        assertArrayEquals(new String[] { "x", "y" }, client.syncArray(new String[0], STR_ADAPTER));
    }

    @Test
    void hasChangedDetectsShrinkingPayloadsAndIdenticalPayloads() {
        MultiblockUIBuilder builder = new MultiblockUIBuilder();
        MultiblockUIBuilder.InternalSyncer server = builder.new InternalSyncer(true);
        String[] payload = { "long-initial-payload" };
        assertFalse(builder.hasChanged());
        builder.onRebuild(() -> {});
        builder.setAction(b -> server.syncObject(payload[0], STR_ADAPTER));

        assertTrue(server.hasChanged());
        assertFalse(server.hasChanged());
        payload[0] = "hi";
        assertTrue(server.hasChanged());
        assertFalse(server.hasChanged());
    }

    @Test
    void changeDetectionComparesOnlyWrittenBytesAfterSending() {
        MultiblockUIBuilder builder = new MultiblockUIBuilder();
        MultiblockUIBuilder.InternalSyncer server = builder.new InternalSyncer(true);
        builder.setAction(b -> {
            server.syncByte((byte) 1);
            server.syncByte((byte) 2);
        });
        assertTrue(server.hasChanged());
        ByteBuf wire = Unpooled.buffer();
        try {
            server.writeBuffer(wire);
            assertFalse(server.hasChanged());
            builder.setAction(b -> server.syncByte((byte) 1));
            assertTrue(server.hasChanged());
            assertFalse(server.hasChanged());
            builder.setAction(b -> server.syncByte((byte) 3));
            assertTrue(server.hasChanged());
        } finally {
            wire.release();
        }
    }

    @Test
    void deserializerIoFailuresThrowIllegalStateException() {
        MultiblockUIBuilder.InternalSyncer server = new MultiblockUIBuilder().new InternalSyncer(true);
        MultiblockUIBuilder.InternalSyncer client = new MultiblockUIBuilder().new InternalSyncer(false);
        server.syncCollection(Collections.singletonList("x"), (b, v) -> {}, b -> "x");

        ByteBuf wire = Unpooled.buffer();
        server.writeBuffer(wire);
        client.readBuffer(wire);

        assertThrows(IllegalStateException.class, () -> client.syncCollection(
                new ArrayList<>(), (b, v) -> {}, b -> { throw new IOException("bad"); }));
        assertThrows(IllegalStateException.class, () -> client.<String>syncObject(
                (Supplier<String>) () -> "x", (b, v) -> {}, b -> { throw new IOException("bad"); }));
    }

    @Test
    void uiSyncerDefaultMethodsForwardValuesAndAdapters() {
        int[] calls = { 0 };
        UISyncer syncer = newRecordingSyncer(calls);
        ItemStack iron = new ItemStack(Items.IRON_INGOT, 3);
        FluidStack stack = new FluidStack(testFluid, 250);
        assertEquals("gtqt", syncer.syncString("gtqt"));
        assertEquals(BigInteger.TEN, syncer.syncBigInt(BigInteger.TEN));
        assertEquals(3, syncer.syncItemStack(iron).getCount());
        assertNotNull(syncer.syncFluidStack(stack));
        assertSame(testFluid, syncer.syncFluid(testFluid));
        assertEquals(5, calls[0]);
    }

    private static UISyncer newRecordingSyncer(int[] calls) {
        return new UISyncer() {
            @Override public boolean syncBoolean(BooleanSupplier i) { return i.getAsBoolean(); }
            @Override public int syncInt(IntSupplier i) { return i.getAsInt(); }
            @Override public long syncLong(LongSupplier i) { return i.getAsLong(); }
            @Override public byte syncByte(ByteSupplier i) { return i.getByte(); }
            @Override public double syncDouble(DoubleSupplier i) { return i.getAsDouble(); }
            @Override public float syncFloat(FloatSupplier i) { return i.getFloat(); }
            @Override public <T> T syncObject(Supplier<T> i, IByteBufSerializer<T> s, IByteBufDeserializer<T> d) {
                calls[0]++;
                assertNotNull(s);
                assertNotNull(d);
                return i.get();
            }
            @Override public <T, C extends Collection<T>> C syncCollection(C i, IByteBufSerializer<T> s, IByteBufDeserializer<T> d) { return i; }
            @Override public <T> T[] syncArray(T[] i, IByteBufSerializer<T> s, IByteBufDeserializer<T> d) { return i; }
        };
    }
}
