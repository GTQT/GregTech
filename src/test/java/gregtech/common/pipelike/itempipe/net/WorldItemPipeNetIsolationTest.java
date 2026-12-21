package gregtech.common.pipelike.itempipe.net;

import gregtech.api.pipenet.Node;
import gregtech.api.unification.material.properties.ItemPipeProperties;
import gregtech.api.util.world.DummySaveHandler;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.profiler.Profiler;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.DimensionType;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.storage.MapStorage;
import net.minecraft.world.storage.WorldInfo;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class WorldItemPipeNetIsolationTest {

    private static final String LEGACY_ID = "gregtech.item_pipe_net";

    @Test
    void overworldKeepsLegacyDataIdAndReusesPreexistingSavedData() {
        MapStorage shared = new MapStorage(null);
        WorldItemPipeNet legacy = new WorldItemPipeNet(LEGACY_ID);
        shared.setData(LEGACY_ID, legacy);

        World overworld = dimWorld(0, shared);
        World nether = dimWorld(-1, shared);
        WorldItemPipeNet owNet = WorldItemPipeNet.getWorldPipeNet(overworld);
        WorldItemPipeNet neNet = WorldItemPipeNet.getWorldPipeNet(nether);

        assertSame(legacy, owNet);
        assertEquals(LEGACY_ID, owNet.mapName);
        assertEquals(LEGACY_ID + ".-1", neNet.mapName);
        assertNotSame(owNet, neNet);
        assertSame(overworld, owNet.getWorld());
        assertSame(nether, neNet.getWorld());
    }

    @Test
    void crossDimensionNodesAtSamePositionStayIsolatedAcrossDimensions() {
        MapStorage shared = new MapStorage(null);
        World overworld = dimWorld(0, shared);
        World nether = dimWorld(-1, shared);
        World end = dimWorld(1, shared);
        WorldItemPipeNet owNet = WorldItemPipeNet.getWorldPipeNet(overworld);
        WorldItemPipeNet neNet = WorldItemPipeNet.getWorldPipeNet(nether);
        WorldItemPipeNet endNet = WorldItemPipeNet.getWorldPipeNet(end);

        BlockPos pos = new BlockPos(4, 64, 4);
        owNet.addNode(pos, new ItemPipeProperties(10, 2.0f), Node.DEFAULT_MARK, 0, false);
        neNet.addNode(pos, new ItemPipeProperties(50, 4.0f), Node.DEFAULT_MARK, 0, false);

        assertEquals(LEGACY_ID + ".1", endNet.mapName);
        assertEquals(10, owNet.getNetFromPos(pos).getNodeAt(pos).data.getPriority());
        assertEquals(50, neNet.getNetFromPos(pos).getNodeAt(pos).data.getPriority());
        assertNull(endNet.getNetFromPos(pos));

        owNet.removeNode(pos);
        assertNull(owNet.getNetFromPos(pos));
        assertNotNull(neNet.getNetFromPos(pos));
        assertSame(overworld, owNet.createNetInstance().getWorldData());
    }

    @Test
    void rejectsNullWorldFailFast() {
        assertThrows(IllegalArgumentException.class, () -> WorldItemPipeNet.getWorldPipeNet(null));
    }

    @Property(tries = 200)
    void sharedMapStorageIsolatesDistinctDimsAndSharesSameDim(@ForAll int dimA, @ForAll int dimB) {
        MapStorage shared = new MapStorage(null);
        World worldA = dimWorld(dimA, shared);
        World worldB = dimWorld(dimB, shared);
        WorldItemPipeNet netA = WorldItemPipeNet.getWorldPipeNet(worldA);
        WorldItemPipeNet netB = WorldItemPipeNet.getWorldPipeNet(worldB);

        assertEquals(expectedId(dimA), netA.mapName);
        assertEquals(expectedId(dimB), netB.mapName);
        if (dimA == dimB) {
            assertSame(netA, netB);
            assertSame(worldB, netB.getWorld());
        } else {
            assertNotSame(netA, netB);
            assertSame(worldA, netA.getWorld());
            assertSame(worldB, netB.getWorld());
            assertSame(netA, WorldItemPipeNet.getWorldPipeNet(worldA));
            assertSame(netB, WorldItemPipeNet.getWorldPipeNet(worldB));
        }
    }

    @Property(tries = 200)
    void resolveOrCreateIsolatesKeysRegistersOnceAndReusesHits(@ForAll int dimA, @ForAll int dimB) {
        Map<String, WorldItemPipeNet> store = new HashMap<>();
        AtomicInteger registrations = new AtomicInteger();
        BiConsumer<String, WorldItemPipeNet> register = (k, v) -> {
            registrations.incrementAndGet();
            store.put(k, v);
        };
        String idA = expectedId(dimA);
        String idB = expectedId(dimB);

        WorldItemPipeNet firstA = WorldItemPipeNet.resolveOrCreate(idA, store::get, register);
        WorldItemPipeNet secondA = WorldItemPipeNet.resolveOrCreate(idA, store::get, register);
        WorldItemPipeNet firstB = WorldItemPipeNet.resolveOrCreate(idB, store::get, register);

        assertSame(firstA, secondA);
        assertEquals(idA, firstA.mapName);
        assertEquals(idB, firstB.mapName);
        assertEquals(dimA == dimB ? 1 : 2, registrations.get());
        if (dimA == dimB) {
            assertSame(firstA, firstB);
        } else {
            assertNotSame(firstA, firstB);
        }
    }

    private static String expectedId(int dim) {
        return dim == 0 ? LEGACY_ID : LEGACY_ID + '.' + dim;
    }

    private static World dimWorld(int dimId, MapStorage sharedStorage) {
        WorldProvider provider = new WorldProvider() {
            @Override
            public @NotNull DimensionType getDimensionType() {
                return DimensionType.OVERWORLD;
            }

            @Override
            public int getDimension() {
                return dimId;
            }
        };
        return new World(new DummySaveHandler(), new WorldInfo(new NBTTagCompound()), provider, new Profiler(), false) {
            {
                this.mapStorage = sharedStorage;
            }

            @Override
            protected @NotNull IChunkProvider createChunkProvider() {
                throw new UnsupportedOperationException();
            }

            @Override
            protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) {
                return false;
            }
        };
    }
}
