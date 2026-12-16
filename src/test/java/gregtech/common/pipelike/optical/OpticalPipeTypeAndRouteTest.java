package gregtech.common.pipelike.optical;

import gregtech.api.GregTechAPI;
import gregtech.api.capability.GregtechTileCapabilities;
import gregtech.api.capability.IDataAccessHatch;
import gregtech.api.capability.IOpticalComputationProvider;
import gregtech.api.capability.IOpticalDataAccessHatch;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.properties.OpticalCableProperties;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.api.unification.ore.OrePrefix;
import gregtech.common.pipelike.optical.net.OpticalRoutePath;
import gregtech.common.pipelike.optical.tile.TileEntityOpticalPipe;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.LongDistanceTestWorld;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.capabilities.Capability;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class OpticalPipeTypeAndRouteTest {

    private static Capability<IDataAccessHatch> prevDataCap;
    private static Capability<IOpticalComputationProvider> prevCompCap;
    private static MarkerMaterialRegistry prevMarkerRegistry;
    private static Material prevStone;

    @BeforeAll
    @SuppressWarnings("unchecked")
    static void setUpCaps() {
        prevMarkerRegistry = GregTechAPI.markerMaterialRegistry;
        if (GregTechAPI.markerMaterialRegistry == null) {
            GregTechAPI.markerMaterialRegistry = MarkerMaterialRegistry.getInstance();
        }
        prevStone = Materials.Stone;
        if (Materials.Stone == null) Materials.Stone = MarkerMaterials.Empty;
        prevDataCap = GregtechTileCapabilities.CAPABILITY_DATA_ACCESS;
        prevCompCap = GregtechTileCapabilities.CABABILITY_COMPUTATION_PROVIDER;
        if (GregtechTileCapabilities.CAPABILITY_DATA_ACCESS == null) {
            Capability<IDataAccessHatch> cap = Mockito.mock(Capability.class);
            Mockito.when(cap.cast(Mockito.any())).thenAnswer(inv -> inv.getArgument(0));
            GregtechTileCapabilities.CAPABILITY_DATA_ACCESS = cap;
        }
        if (GregtechTileCapabilities.CABABILITY_COMPUTATION_PROVIDER == null) {
            Capability<IOpticalComputationProvider> cap = Mockito.mock(Capability.class);
            Mockito.when(cap.cast(Mockito.any())).thenAnswer(inv -> inv.getArgument(0));
            GregtechTileCapabilities.CABABILITY_COMPUTATION_PROVIDER = cap;
        }
    }

    @AfterAll
    static void tearDownCaps() {
        GregtechTileCapabilities.CAPABILITY_DATA_ACCESS = prevDataCap;
        GregtechTileCapabilities.CABABILITY_COMPUTATION_PROVIDER = prevCompCap;
        Materials.Stone = prevStone;
        GregTechAPI.markerMaterialRegistry = prevMarkerRegistry;
    }

    @Test
    void opticalPipeTypeExposesMetadataAndPreservesProperties() {
        OpticalCableProperties props = new OpticalCableProperties(256, 12);

        assertEquals(1, OpticalPipeType.VALUES.length);
        assertSame(OpticalPipeType.NORMAL, OpticalPipeType.VALUES[0]);
        assertEquals("normal", OpticalPipeType.NORMAL.getName());
        assertEquals(0.375f, OpticalPipeType.NORMAL.getThickness(), 1e-6f);
        assertEquals(OrePrefix.pipeOptical, OpticalPipeType.NORMAL.getOrePrefix());
        assertSame(props, OpticalPipeType.NORMAL.modifyProperties(props));
        assertTrue(OpticalPipeType.NORMAL.isPaintable());
    }

    @Test
    void routePathFiltersCapabilitiesByKindAndRejectsPlainDataHatch() {
        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        BlockPos pos = new BlockPos(4, 64, 4);
        TileEntityOpticalPipe pipe = new TileEntityOpticalPipe();
        world.putTile(pos, pipe, true);

        IOpticalDataAccessHatch optData = Mockito.mock(IOpticalDataAccessHatch.class);
        IDataAccessHatch plainData = Mockito.mock(IDataAccessHatch.class);
        IOpticalComputationProvider comp = Mockito.mock(IOpticalComputationProvider.class);
        world.putTile(pos.east(), new LongDistanceTestWorld.CapTile<>(GregtechTileCapabilities.CAPABILITY_DATA_ACCESS, optData), true);
        world.putTile(pos.west(), new LongDistanceTestWorld.CapTile<>(GregtechTileCapabilities.CAPABILITY_DATA_ACCESS, plainData), true);
        world.putTile(pos.north(), new LongDistanceTestWorld.CapTile<>(GregtechTileCapabilities.CABABILITY_COMPUTATION_PROVIDER, comp), true);
        world.putTile(pos.south(), new TileEntity() {}, true);

        OpticalRoutePath dataPath = new OpticalRoutePath(pipe, EnumFacing.EAST, 3, OpticalRoutePath.Kind.DATA);
        OpticalRoutePath plainPath = new OpticalRoutePath(pipe, EnumFacing.WEST, 1, OpticalRoutePath.Kind.DATA);
        OpticalRoutePath compPath = new OpticalRoutePath(pipe, EnumFacing.NORTH, 4, OpticalRoutePath.Kind.COMPUTATION);
        OpticalRoutePath emptyPath = new OpticalRoutePath(pipe, EnumFacing.SOUTH, 2, OpticalRoutePath.Kind.COMPUTATION);

        assertSame(pipe, dataPath.getTargetPipe());
        assertEquals(EnumFacing.EAST, dataPath.getTargetFacing());
        assertEquals(3, dataPath.getDistance());
        assertEquals(OpticalRoutePath.Kind.DATA, dataPath.getKind());
        assertSame(optData, dataPath.getDataHatch());
        assertNull(dataPath.getComputationHatch());
        assertNull(plainPath.getDataHatch());
        assertSame(comp, compPath.getComputationHatch());
        assertNull(compPath.getDataHatch());
        assertNull(emptyPath.getComputationHatch());
    }
}
