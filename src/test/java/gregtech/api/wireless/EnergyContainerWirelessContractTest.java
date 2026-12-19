package gregtech.api.wireless;

import gregtech.api.GTValues;
import gregtech.api.GregTechAPI;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityWirelessController;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.HeadlessServerWorld;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertEquals;

@ExtendWith(HeadlessMteTestExtension.class)
class EnergyContainerWirelessContractTest {

    private static final long LV_V = GTValues.V[GTValues.LV];
    private MarkerMaterialRegistry previousMarkerRegistry;
    private Material previousStone;
    private HeadlessServerWorld world;

    @BeforeEach
    void setUp() {
        previousMarkerRegistry = GregTechAPI.markerMaterialRegistry;
        if (GregTechAPI.markerMaterialRegistry == null) {
            GregTechAPI.markerMaterialRegistry = MarkerMaterialRegistry.getInstance();
        }
        previousStone = Materials.Stone;
        if (Materials.Stone == null) Materials.Stone = MarkerMaterials.Empty;
        world = new HeadlessServerWorld();
    }

    @AfterEach
    void tearDown() {
        Materials.Stone = previousStone;
        GregTechAPI.markerMaterialRegistry = previousMarkerRegistry;
    }

    @Test
    void constructorConfiguresCapacityAndDirectionalVoltagesForAmperage() {
        EnergyContainerWireless importHatch = new EnergyContainerWireless(
                new TestHost(world), false, LV_V, 2L, () -> 0);
        EnergyContainerWireless exportHatch = new EnergyContainerWireless(
                new TestHost(world), true, LV_V, 2L, () -> 0);

        assertEquals(LV_V * 2L * 320L, importHatch.getEnergyCapacity());
        assertEquals(LV_V * 2L * 320L, exportHatch.getEnergyCapacity());
        assertEquals(LV_V, importHatch.getInputVoltage());
        assertEquals(0L, importHatch.getOutputVoltage());
        assertEquals(0L, exportHatch.getInputVoltage());
        assertEquals(LV_V, exportHatch.getOutputVoltage());
    }

    @Test
    void importHatchResetsAcceptedAmperageOnEachUpdateTick() {
        world.getWorldInfo().setWorldTotalTime(0L);
        EnergyContainerWireless hatch = new EnergyContainerWireless(
                new TestHost(world), false, LV_V, 1L, () -> 0);

        assertEquals(1L, hatch.acceptEnergyFromNetwork(EnumFacing.NORTH, LV_V, 1L));
        assertEquals(0L, hatch.acceptEnergyFromNetwork(EnumFacing.NORTH, LV_V, 1L));
        hatch.update();
        assertEquals(1L, hatch.acceptEnergyFromNetwork(EnumFacing.NORTH, LV_V, 1L));
        assertEquals(LV_V * 2L, hatch.getEnergyStored());
    }

    private static final class TestHost extends MetaTileEntityWirelessController {
        private final World world;

        TestHost(World world) {
            super(new ResourceLocation("gregtech", "test_energy_contract_host"), GTValues.LV);
            this.world = world;
        }

        @Override public World getWorld() { return world; }
        @Override public BlockPos getPos() { return BlockPos.ORIGIN; }
        @Override public void markDirty() {}
    }
}
