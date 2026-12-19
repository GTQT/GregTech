package gregtech.testutil;

import gregtech.api.GregTechAPI;
import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.IHeatable;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.properties.HeatConductorProperties;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.common.pipelike.heat.tile.TileEntityHeatConductor;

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
