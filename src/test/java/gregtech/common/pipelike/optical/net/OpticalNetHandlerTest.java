package gregtech.common.pipelike.optical.net;

import gregtech.api.GregTechAPI;
import gregtech.api.capability.IDataAccessHatch;
import gregtech.api.capability.IOpticalComputationProvider;
import gregtech.api.capability.IOpticalDataAccessHatch;
import gregtech.api.pipenet.Node;
import gregtech.api.recipes.Recipe;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.properties.OpticalCableProperties;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.api.util.TaskScheduler;
import gregtech.common.pipelike.optical.tile.TileEntityOpticalPipe;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.LongDistanceTestWorld;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.event.world.WorldEvent;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;

import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class OpticalNetHandlerTest {

    private static MarkerMaterialRegistry prevMarkerRegistry;
    private static Material prevStone;
    private LongDistanceTestWorld world;

    @BeforeAll
    static void initOrePrefix() {
        prevMarkerRegistry = GregTechAPI.markerMaterialRegistry;
        if (GregTechAPI.markerMaterialRegistry == null) GregTechAPI.markerMaterialRegistry = MarkerMaterialRegistry.getInstance();
        prevStone = Materials.Stone;
        if (Materials.Stone == null) Materials.Stone = MarkerMaterials.Empty;
    }
    @AfterAll
    static void restoreOrePrefix() { Materials.Stone = prevStone; GregTechAPI.markerMaterialRegistry = prevMarkerRegistry; }
    @AfterEach
    void cleanup() { if (world != null) TaskScheduler.onWorldUnload(new WorldEvent.Unload(world)); }

    @Test
    void handlesInvalidNetOrPipeGuardsAccessorsAndDefaultBridge() {
        world = new LongDistanceTestWorld(false);
        CountingOpticalPipe pipe = new CountingOpticalPipe(64);
        world.putTile(BlockPos.ORIGIN, pipe, true);
        OpticalPipeNet emptyNet = stubNet(pipe, null, null, Collections.emptyMap());
        Recipe recipe = RecipeUnitTestFixtures.recipe(20, 16);

        OpticalNetHandler nullNet = new OpticalNetHandler(null, pipe, EnumFacing.NORTH);
        assertFalse(nullNet.isCreative());
        assertEquals(64, nullNet.getMaxCWUt());
        assertFalse(nullNet.isRecipeAvailable(recipe, new HashSet<>()));
        assertEquals(0, nullNet.requestCWUt(10, false, new HashSet<>()));
        assertEquals(0, nullNet.getMaxCWUt(new HashSet<>()));
        assertTrue(nullNet.canBridge(new HashSet<>()));

        nullNet.updateNetwork(emptyNet);
        assertSame(emptyNet, nullNet.getNet());
        assertEquals(0, nullNet.requestCWUt(0, false, new HashSet<>()));
        assertEquals(0, nullNet.requestCWUt(-5, false, new HashSet<>()));
        pipe.invalidate();
        assertFalse(nullNet.isRecipeAvailable(recipe, new HashSet<>()));
    }

    @Test
    void recipeAvailabilityRequiresTransmitterAndThrottlesPipeActivation() {
        world = new LongDistanceTestWorld(false);
        world.getWorldInfo().setWorldTotalTime(20L);
        BlockPos p0 = new BlockPos(4, 64, 4);
        CountingOpticalPipe pipe = new CountingOpticalPipe(128);
        Map<BlockPos, Node<OpticalCableProperties>> nodes = placeActivationNodes(world, p0, pipe);
        IOpticalDataAccessHatch hatch = Mockito.mock(IOpticalDataAccessHatch.class);
        Recipe recipe = RecipeUnitTestFixtures.recipe(20, 16);
        Collection<IDataAccessHatch> seen = new HashSet<>();
        OpticalNetHandler handler = new OpticalNetHandler(stubNet(pipe, hatch, null, nodes), pipe, EnumFacing.NORTH);

        Mockito.when(hatch.isTransmitter()).thenReturn(false);
        assertFalse(handler.isRecipeAvailable(recipe, seen));
        Mockito.when(hatch.isTransmitter()).thenReturn(true);
        Mockito.when(hatch.isRecipeAvailable(recipe, seen)).thenReturn(false, true, true);
        assertFalse(handler.isRecipeAvailable(recipe, seen));
        assertEquals(0, pipe.activateCalls);
        assertTrue(handler.isRecipeAvailable(recipe, seen));
        assertTrue(handler.isRecipeAvailable(recipe, seen));
        assertEquals(1, pipe.activateCalls);
        world.getWorldInfo().setWorldTotalTime(21L);
        assertTrue(handler.isRecipeAvailable(recipe, seen));
        assertEquals(2, pipe.activateCalls);
    }

    @Test
    void requestCwutEnforcesReentrancyBudgetClampingAndActivation() {
        world = new LongDistanceTestWorld(false);
        world.getWorldInfo().setWorldTotalTime(50L);
        CountingOpticalPipe pipe = new CountingOpticalPipe(64);
        world.putTile(BlockPos.ORIGIN, pipe, true);
        final OpticalNetHandler[] holder = new OpticalNetHandler[1];
        IOpticalComputationProvider provider = Mockito.mock(IOpticalComputationProvider.class);
        Mockito.when(provider.requestCWUt(Mockito.anyInt(), Mockito.anyBoolean(), Mockito.any())).thenAnswer(inv -> {
            assertEquals(0, holder[0].requestCWUt(10, false, new HashSet<>()));
            return inv.getArgument(0, Integer.class) + 100;
        });
        Mockito.when(provider.getMaxCWUt(Mockito.any())).thenReturn(512);
        Mockito.when(provider.canBridge(Mockito.any())).thenReturn(false, true);
        Map<BlockPos, Node<OpticalCableProperties>> nodes = Collections.singletonMap(
                BlockPos.ORIGIN, new Node<>(OpticalCableProperties.DEFAULT, 0, Node.DEFAULT_MARK, false));
        OpticalNetHandler handler = new OpticalNetHandler(stubNet(pipe, null, provider, nodes), pipe, EnumFacing.NORTH);
        holder[0] = handler;

        assertEquals(64, handler.getMaxCWUt(new HashSet<>()));
        assertFalse(handler.canBridge(new HashSet<>()));
        assertTrue(handler.canBridge(new HashSet<>()));
        assertEquals(0, handler.requestCWUt(0, false, new HashSet<>()));
        assertEquals(0, pipe.activateCalls);
        assertEquals(40, handler.requestCWUt(40, true, new HashSet<>()));
        assertEquals(40, handler.requestCWUt(40, false, new HashSet<>()));
        assertEquals(1, pipe.activateCalls);
        assertEquals(24, handler.requestCWUt(100, false, new HashSet<>()));
        assertEquals(0, handler.requestCWUt(10, false, new HashSet<>()));
    }

    @Test
    void handlesSeenLoopNegativeProviderAndNullHatchesWithoutActivating() {
        world = new LongDistanceTestWorld(false);
        CountingOpticalPipe pipe = new CountingOpticalPipe(64);
        world.putTile(BlockPos.ORIGIN, pipe, true);
        IOpticalComputationProvider provider = Mockito.mock(IOpticalComputationProvider.class);
        Mockito.when(provider.requestCWUt(Mockito.anyInt(), Mockito.anyBoolean(), Mockito.any())).thenReturn(-5);
        OpticalNetHandler negHandler = new OpticalNetHandler(
                stubNet(pipe, null, provider, Collections.emptyMap()), pipe, EnumFacing.NORTH);
        OpticalNetHandler nullHatchHandler = new OpticalNetHandler(
                stubNet(pipe, null, null, Collections.emptyMap()), pipe, EnumFacing.NORTH);
        Set<IOpticalComputationProvider> seen = Collections.singleton(provider);

        assertEquals(0, negHandler.getMaxCWUt(seen));
        assertTrue(negHandler.canBridge(seen));
        assertEquals(0, negHandler.requestCWUt(32, false, new HashSet<>()));
        assertEquals(0, pipe.activateCalls);
        assertFalse(nullHatchHandler.isRecipeAvailable(RecipeUnitTestFixtures.recipe(20, 16), new HashSet<>()));
        assertEquals(0, nullHatchHandler.requestCWUt(32, false, new HashSet<>()));
    }

    private static Map<BlockPos, Node<OpticalCableProperties>> placeActivationNodes(
            LongDistanceTestWorld world, BlockPos p0, CountingOpticalPipe pipe) {
        world.putTile(p0, pipe, true);
        world.putTile(p0.east(), new TileEntity() {}, true);
        Map<BlockPos, Node<OpticalCableProperties>> nodes = new LinkedHashMap<>();
        Node<OpticalCableProperties> node = new Node<>(OpticalCableProperties.DEFAULT, 0, Node.DEFAULT_MARK, false);
        nodes.put(p0, node);
        nodes.put(p0.east(), node);
        nodes.put(new BlockPos(64, 64, 64), node);
        return nodes;
    }

    private static OpticalPipeNet stubNet(TileEntityOpticalPipe pipe, IOpticalDataAccessHatch hatch,
                                          IOpticalComputationProvider provider,
                                          Map<BlockPos, Node<OpticalCableProperties>> nodes) {
        OpticalRoutePath data = new OpticalRoutePath(pipe, EnumFacing.SOUTH, 1, OpticalRoutePath.Kind.DATA) {
            @Override public IOpticalDataAccessHatch getDataHatch() { return hatch; }
        };
        OpticalRoutePath comp = new OpticalRoutePath(pipe, EnumFacing.SOUTH, 1, OpticalRoutePath.Kind.COMPUTATION) {
            @Override public IOpticalComputationProvider getComputationHatch() { return provider; }
        };
        return new OpticalPipeNet(null) {
            @Override public Map<BlockPos, Node<OpticalCableProperties>> getAllNodes() { return nodes; }
            @Override public OpticalRoutePath getNetData(BlockPos pos, EnumFacing f, OpticalRoutePath.Kind k) { return k == OpticalRoutePath.Kind.DATA ? data : comp; }
        };
    }

    private static final class CountingOpticalPipe extends TileEntityOpticalPipe {
        private final OpticalCableProperties props;
        int activateCalls;
        CountingOpticalPipe(int maxCwut) { this.props = new OpticalCableProperties(maxCwut, 16); }
        @Override public OpticalCableProperties getOpticalProperties() { return props; }
        @Override public void setActive(boolean a, int d) { activateCalls++; super.setActive(a, d); }
        @Override public void notifyBlockUpdate() {}
    }
}
