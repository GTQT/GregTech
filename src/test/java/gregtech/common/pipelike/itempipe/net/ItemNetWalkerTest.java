package gregtech.common.pipelike.itempipe.net;

import gregtech.api.GregTechAPI;
import gregtech.api.cover.Cover;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
import gregtech.api.pipenet.tile.PipeCoverableImplementation;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.properties.ItemPipeProperties;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.common.covers.CoverShutter;
import gregtech.common.covers.ItemFilterMode;
import gregtech.common.pipelike.itempipe.tile.TileEntityItemPipe;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.ItemHandlerTestSupport;
import gregtech.testutil.LongDistanceTestWorld;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class ItemNetWalkerTest {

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
    void returnsNullForUnloadedOrNonPipeSourceAndTracksPriorityMinRateAndExclusions() {
        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        BlockPos origin = new BlockPos(4, 64, 4);
        assertNull(ItemNetWalker.createNetData(world, origin, EnumFacing.WEST));

        world.putTile(origin, new TileEntity() {}, true);
        assertNull(ItemNetWalker.createNetData(world, origin, EnumFacing.WEST));

        putPipe(world, origin, new ItemPipeProperties(4, 4.0f),
                EnumFacing.WEST, EnumFacing.NORTH, EnumFacing.EAST, EnumFacing.SOUTH);
        putPipe(world, origin.east(), new ItemPipeProperties(10, 1.5f), EnumFacing.WEST, EnumFacing.EAST);
        putChest(world, origin.west());
        putChest(world, origin.north());
        world.putTile(origin.south(), new TileEntity() {}, true);
        putChest(world, origin.east(2));

        List<ItemRoutePath> routes = ItemNetWalker.createNetData(world, origin, EnumFacing.WEST);
        assertNotNull(routes);
        assertEquals(2, routes.size());
        assertEquals(EnumFacing.NORTH, routes.get(0).getTargetFacing());
        assertEquals(4, routes.get(0).getProperties().getPriority());
        assertEquals(14, routes.get(1).getProperties().getPriority());
        assertEquals(1.5f, routes.get(1).getProperties().getTransferRate(), 1e-6f);
        assertEquals(2, routes.get(1).getDistance());
    }

    @Test
    void propagatesPipeFiltersAlongStraightRunAndAcrossBranchedSubWalkers() {
        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        BlockPos p0 = new BlockPos(4, 64, 4);
        BlockPos p1 = p0.east();
        WalkerPipe pipe0 = putPipe(world, p0, new ItemPipeProperties(1, 2f), EnumFacing.EAST);
        WalkerPipe pipe1 = putPipe(world, p1, new ItemPipeProperties(1, 2f),
                EnumFacing.WEST, EnumFacing.NORTH, EnumFacing.SOUTH);
        WalkerPipe pipeN = putPipe(world, p1.north(), new ItemPipeProperties(1, 2f), EnumFacing.SOUTH, EnumFacing.NORTH);
        WalkerPipe pipeS = putPipe(world, p1.south(), new ItemPipeProperties(1, 2f), EnumFacing.NORTH, EnumFacing.SOUTH);

        pipe0.withCover(EnumFacing.EAST, ItemHandlerTestSupport.filterCover(ItemFilterMode.FILTER_EXTRACT, Items.STICK));
        pipe1.withCover(EnumFacing.WEST, ItemHandlerTestSupport.filterCover(ItemFilterMode.FILTER_EXTRACT, Items.APPLE));
        pipe1.withCover(EnumFacing.NORTH, ItemHandlerTestSupport.filterCover(ItemFilterMode.FILTER_INSERT, Items.APPLE));
        pipeN.withCover(EnumFacing.SOUTH, ItemHandlerTestSupport.filterCover(ItemFilterMode.FILTER_INSERT, Items.STICK));
        pipe1.withCover(EnumFacing.SOUTH, ItemHandlerTestSupport.filterCover(ItemFilterMode.FILTER_BOTH, Items.DIAMOND));
        pipeS.withCover(EnumFacing.NORTH, ItemHandlerTestSupport.filterCover(ItemFilterMode.FILTER_BOTH, Items.DIAMOND));
        putChest(world, p1.north(2));
        putChest(world, p1.south(2));

        List<ItemRoutePath> routes = ItemNetWalker.createNetData(world, p0, EnumFacing.WEST);
        ItemRoutePath north = routeFacing(routes, EnumFacing.NORTH);
        ItemRoutePath south = routeFacing(routes, EnumFacing.SOUTH);

        assertTrue(north.matchesFilters(new ItemStack(Items.STICK)));
        assertFalse(north.matchesFilters(new ItemStack(Items.DIAMOND)));
        assertFalse(south.matchesFilters(new ItemStack(Items.STICK)));
        assertFalse(south.matchesFilters(new ItemStack(Items.DIAMOND)));
    }

    @Test
    void respectsShutterCoversOnBothCurrentAndNeighborPipeSides() {
        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        BlockPos p0 = new BlockPos(4, 64, 4);
        WalkerPipe pipe0 = putPipe(world, p0, new ItemPipeProperties(1, 1f), EnumFacing.NORTH, EnumFacing.SOUTH);
        putPipe(world, p0.north(), new ItemPipeProperties(1, 1f), EnumFacing.SOUTH, EnumFacing.NORTH);
        WalkerPipe pipeS = putPipe(world, p0.south(), new ItemPipeProperties(1, 1f), EnumFacing.NORTH, EnumFacing.SOUTH);

        CoverShutter closedShutter = shutter(true);
        CoverShutter openShutter = shutter(false);
        pipe0.withCover(EnumFacing.NORTH, closedShutter);
        pipeS.withCover(EnumFacing.NORTH, openShutter);
        putChest(world, p0.north(2));
        putChest(world, p0.south(2));

        List<ItemRoutePath> routes = ItemNetWalker.createNetData(world, p0, EnumFacing.WEST);
        ItemRoutePath north = routeFacing(routes, EnumFacing.NORTH);
        ItemRoutePath south = routeFacing(routes, EnumFacing.SOUTH);

        assertFalse(north.matchesFilters(new ItemStack(Items.STICK)));
        assertTrue(south.matchesFilters(new ItemStack(Items.STICK)));
        closedShutter.setWorkingEnabled(false);
        openShutter.setWorkingEnabled(true);
        assertTrue(north.matchesFilters(new ItemStack(Items.STICK)));
        assertFalse(south.matchesFilters(new ItemStack(Items.STICK)));
    }

    private static ItemRoutePath routeFacing(List<ItemRoutePath> routes, EnumFacing side) {
        return routes.stream().filter(r -> r.getTargetFacing() == side).findFirst().get();
    }

    private static CoverShutter shutter(boolean working) {
        CoverDefinition def = new CoverDefinition(
                new ResourceLocation("gregtech", "test_shutter"), (d, v, s) -> null, ItemStack.EMPTY);
        CoverShutter cover = new CoverShutter(def, Mockito.mock(CoverableView.class), EnumFacing.NORTH);
        cover.setWorkingEnabled(working);
        return cover;
    }

    private static WalkerPipe putPipe(LongDistanceTestWorld world, BlockPos pos, ItemPipeProperties props,
                                      EnumFacing... sides) {
        int mask = 0;
        for (EnumFacing side : sides) mask |= 1 << side.getIndex();
        WalkerPipe pipe = new WalkerPipe(props, mask);
        world.putTile(pos, pipe, true);
        return pipe;
    }

    private static void putChest(LongDistanceTestWorld world, BlockPos pos) {
        world.putTile(pos, new LongDistanceTestWorld.CapTile<>(
                CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, new ItemStackHandler(1)), true);
    }

    private static final class WalkerPipe extends TileEntityItemPipe {

        private final ItemPipeProperties props;
        private final int connections;
        private final Map<EnumFacing, Cover> covers = new EnumMap<>(EnumFacing.class);
        private final PipeCoverableImplementation coverImpl = new PipeCoverableImplementation(this) {
            @Override public Cover getCoverAtSide(EnumFacing side) { return covers.get(side); }
        };

        WalkerPipe(ItemPipeProperties props, int connections) { this.props = props; this.connections = connections; }
        void withCover(EnumFacing side, Cover cover) { covers.put(side, cover); }
        @Override public ItemPipeProperties getNodeData() { return props; }
        @Override public boolean isConnected(EnumFacing side) { return (connections & (1 << side.getIndex())) != 0; }
        @Override public boolean isFaceBlocked(EnumFacing side) { return false; }
        @Override public PipeCoverableImplementation getCoverableImplementation() { return coverImpl; }
    }
}
