package gregtech.testutil;

import gregtech.api.GTValues;
import gregtech.api.GregTechAPI;
import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.IHeatable;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.properties.HeatConductorProperties;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.api.unification.material.registry.MaterialRegistry;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityHeatHatch;
import gregtech.common.pipelike.heat.BlockHeatConductor;
import gregtech.common.pipelike.heat.HeatConductorType;
import gregtech.common.pipelike.heat.net.WorldHNet;
import gregtech.common.pipelike.heat.tile.TileEntityHeatConductor;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.capabilities.Capability;

import org.junit.jupiter.api.extension.AfterAllCallback;
import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.ExtensionContext;

import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;

public final class HeatConductorTestSupport implements BeforeAllCallback, AfterAllCallback {

    private MarkerMaterialRegistry previousMarker;
    private Material previousStone;
    private Capability<IHeatable> previousCapability;

    @Override
    @SuppressWarnings("unchecked")
    public void beforeAll(ExtensionContext context) {
        previousMarker = GregTechAPI.markerMaterialRegistry;
        if (previousMarker == null) GregTechAPI.markerMaterialRegistry = MarkerMaterialRegistry.getInstance();
        previousStone = Materials.Stone;
        if (previousStone == null) Materials.Stone = MarkerMaterials.Empty;
        previousCapability = GregtechCapabilities.CAPABILITY_HEAT_CONTAINER;
        if (previousCapability == null) {
            GregtechCapabilities.CAPABILITY_HEAT_CONTAINER = mock(Capability.class, CALLS_REAL_METHODS);
        }
    }

    @Override
    public void afterAll(ExtensionContext context) {
        GregtechCapabilities.CAPABILITY_HEAT_CONTAINER = previousCapability;
        Materials.Stone = previousStone;
        GregTechAPI.markerMaterialRegistry = previousMarker;
    }

    public static TestConductor placeConductor(QueuedUnloadTestWorld world, BlockPos pos, int transfer,
                                               EnumFacing... connected) {
        TestConductor pipe = new TestConductor(1200, transfer, 0.0f);
        BlockHeatConductor block = new BlockHeatConductor(HeatConductorType.HEAT_CONDUCTOR_SINGLE,
                mock(MaterialRegistry.class));
        world.putTile(pos, pipe);
        world.putState(pos, block.getDefaultState());
        for (EnumFacing side : connected) {
            pipe.setConnection(side, true, false);
            pipe.onNeighborChanged(side);
        }
        WorldHNet.getWorldHNet(world).addNode(pos, pipe.getNodeData(), 0, pipe.getConnections(), connected.length != 0);
        return pipe;
    }

    public static MetaTileEntityHeatHatch placeHeatHatch(QueuedUnloadTestWorld world, BlockPos pos,
                                                         EnumFacing facing, boolean output) {
        MetaTileEntityHeatHatch hatch = new MetaTileEntityHeatHatch(
                new ResourceLocation("gregtech", "test_heat_port"), GTValues.LV, output);
        hatch.setFrontFacing(facing);
        world.placeMte(pos, hatch);
        return hatch;
    }

    public static class TestConductor extends TileEntityHeatConductor {

        private final HeatConductorProperties properties;

        public TestConductor(int maxTemp, int transfer, float loss) {
            properties = new HeatConductorProperties(maxTemp, transfer, loss);
        }

        public TestConductor(BlockPos pos, int maxTemp, int transfer) {
            this(maxTemp, transfer, 0.05f);
            setPos(pos);
        }

        @Override
        public HeatConductorProperties getNodeData() {
            return properties;
        }
    }
}
