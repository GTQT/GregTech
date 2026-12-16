package gregtech.common.pipelike.itempipe.net;

import gregtech.api.GregTechAPI;
import gregtech.api.pipenet.Node;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.properties.ItemPipeProperties;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.common.pipelike.itempipe.tile.TileEntityItemPipe;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.ItemHandlerTestSupport;
import gregtech.testutil.LongDistanceTestWorld;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.FloatRange;
import net.jqwik.api.constraints.IntRange;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class ItemPipeNetTest {

    private static Capability<IItemHandler> previousItemCap;
    private static MarkerMaterialRegistry prevMarkerRegistry;
    private static Material prevStone;

    @BeforeAll
    static void setUpCap() {
        prevMarkerRegistry = GregTechAPI.markerMaterialRegistry;
        if (GregTechAPI.markerMaterialRegistry == null) {
            GregTechAPI.markerMaterialRegistry = MarkerMaterialRegistry.getInstance();
        }
        prevStone = Materials.Stone;
        if (Materials.Stone == null) Materials.Stone = MarkerMaterials.Empty;
        previousItemCap = ItemHandlerTestSupport.initItemHandlerCapability();
    }

    @AfterAll
    static void tearDownCap() {
        ItemHandlerTestSupport.restoreItemHandlerCapability(previousItemCap);
        Materials.Stone = prevStone;
        GregTechAPI.markerMaterialRegistry = prevMarkerRegistry;
    }

    @Test
    void nbtRoundTripPreservesResistancePriorityAndSupportsLegacyRangeKey() {
        ItemPipeNet net = new ItemPipeNet(null);
        ItemPipeProperties original = new ItemPipeProperties(1500, 2.5f);
        NBTTagCompound modernTag = new NBTTagCompound();
        net.writeNodeData(original, modernTag);

        assertEquals(1500, modernTag.getInteger("Resistance"));
        assertEquals(2.5f, modernTag.getFloat("Rate"), 1e-6f);
        assertEquals(original, net.readNodeData(modernTag));

        NBTTagCompound legacyTag = new NBTTagCompound();
        legacyTag.setInteger("Range", 77);
        legacyTag.setFloat("Rate", 0.5f);
        ItemPipeProperties legacy = net.readNodeData(legacyTag);

        assertEquals(77, legacy.getPriority());
        assertEquals(0.5f, legacy.getTransferRate(), 1e-6f);
    }

    @Property
    void nbtRoundTripPreservesArbitraryItemPipeProperties(
            @ForAll @IntRange(min = 0, max = 100000) int priority,
            @ForAll @FloatRange(min = 0.0f, max = 128.0f) float rate) {
        ItemPipeNet net = new ItemPipeNet(null);
        ItemPipeProperties input = new ItemPipeProperties(priority, rate);
        NBTTagCompound tag = new NBTTagCompound();

        net.writeNodeData(input, tag);
        ItemPipeProperties restored = net.readNodeData(tag);

        assertEquals(input, restored);
        assertEquals(priority, tag.getInteger("Resistance"));
        assertEquals(rate, tag.getFloat("Rate"), 1e-6f);
    }

    @Test
    void getNetDataSortsByPriorityCachesAndInvalidatesOnUpdates() {
        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        ItemPipeNet net = new ItemPipeNet(WorldItemPipeNet.getWorldPipeNet(world));
        BlockPos origin = new BlockPos(4, 64, 4);
        wireTwoBranchNetwork(world, origin);

        List<ItemRoutePath> first = net.getNetData(origin, EnumFacing.WEST);
        assertEquals(2, first.size());
        assertEquals(6, first.get(0).getProperties().getPriority());
        assertEquals(101, first.get(1).getProperties().getPriority());
        assertSame(first, net.getNetData(origin, EnumFacing.WEST));

        net.onNeighbourUpdate(origin);
        List<ItemRoutePath> afterNeighbour = net.getNetData(origin, EnumFacing.WEST);
        assertNotSame(first, afterNeighbour);
        net.onPipeConnectionsUpdate();
        List<ItemRoutePath> afterConn = net.getNetData(origin, EnumFacing.WEST);
        assertNotSame(afterNeighbour, afterConn);
        net.onChunkUnload();
        assertNotSame(afterConn, net.getNetData(origin, EnumFacing.WEST));
    }

    @Test
    void transferNodeDataClearsBothNetsAndWorldNetReusesSavedData() {
        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        WorldItemPipeNet worldNet = WorldItemPipeNet.getWorldPipeNet(world);
        ItemPipeNet parent = new ItemPipeNet(worldNet);
        ItemPipeNet child = new ItemPipeNet(worldNet);
        BlockPos origin = new BlockPos(4, 64, 4);
        wireTwoBranchNetwork(world, origin);

        List<ItemRoutePath> parentBefore = parent.getNetData(origin, EnumFacing.WEST);
        List<ItemRoutePath> childBefore = child.getNetData(origin, EnumFacing.WEST);
        child.transferNodeData(Collections.singletonMap(origin,
                new Node<>(new ItemPipeProperties(1, 1f), 0, Node.DEFAULT_MARK, false)), parent);

        assertTrue(child.containsNode(origin));
        assertSame(worldNet, WorldItemPipeNet.getWorldPipeNet(world));
        assertNotSame(child, worldNet.createNetInstance());
        assertNotSame(childBefore, child.getNetData(origin, EnumFacing.WEST));
        assertNotSame(parentBefore, parent.getNetData(origin, EnumFacing.WEST));
    }

    @Test
    void getNetDataSkipsCachingOnFailedWalkOrUnloadedNeighbor() {
        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        WorldItemPipeNet worldNet = WorldItemPipeNet.getWorldPipeNet(world);
        ItemPipeNet net = new ItemPipeNet(worldNet);

        assertTrue(net.getNetData(new BlockPos(0, 64, 0), EnumFacing.NORTH).isEmpty());

        BlockPos edgePipe = new BlockPos(15, 64, 0);
        putPipe(world, edgePipe, new ItemPipeProperties(2, 1f), EnumFacing.EAST, EnumFacing.WEST);
        putChest(world, edgePipe.west());

        List<ItemRoutePath> partial = net.getNetData(edgePipe, EnumFacing.NORTH);
        assertEquals(1, partial.size());
        assertNotSame(partial, net.getNetData(edgePipe, EnumFacing.NORTH));

        putChest(world, edgePipe.east());
        List<ItemRoutePath> complete = net.getNetData(edgePipe, EnumFacing.NORTH);
        assertEquals(2, complete.size());
        assertSame(complete, net.getNetData(edgePipe, EnumFacing.NORTH));
    }

    private static void wireTwoBranchNetwork(LongDistanceTestWorld world, BlockPos origin) {
        putPipe(world, origin, new ItemPipeProperties(1, 2f), EnumFacing.NORTH, EnumFacing.SOUTH);
        putPipe(world, origin.north(), new ItemPipeProperties(100, 2f), EnumFacing.SOUTH, EnumFacing.NORTH);
        putPipe(world, origin.south(), new ItemPipeProperties(5, 1f), EnumFacing.NORTH, EnumFacing.SOUTH);
        putChest(world, origin.north(2));
        putChest(world, origin.south(2));
    }

    private static void putPipe(LongDistanceTestWorld world, BlockPos pos, ItemPipeProperties props,
                                EnumFacing... sides) {
        int mask = 0;
        for (EnumFacing side : sides) mask |= 1 << side.getIndex();
        world.putTile(pos, new NetStubPipe(props, mask), true);
    }

    private static void putChest(LongDistanceTestWorld world, BlockPos pos) {
        world.putTile(pos, new LongDistanceTestWorld.CapTile<>(
                CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, new ItemStackHandler(1)), true);
    }

    private static final class NetStubPipe extends TileEntityItemPipe {

        private final ItemPipeProperties props;
        private final int connections;

        NetStubPipe(ItemPipeProperties props, int connections) { this.props = props; this.connections = connections; }

        @Override public ItemPipeProperties getNodeData() { return props; }
        @Override public boolean isConnected(EnumFacing side) { return (connections & (1 << side.getIndex())) != 0; }
        @Override public boolean isFaceBlocked(EnumFacing side) { return false; }
    }
}
