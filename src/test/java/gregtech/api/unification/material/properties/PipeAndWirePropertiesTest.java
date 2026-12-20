package gregtech.api.unification.material.properties;

import gregtech.api.GTValues;
import gregtech.api.GregTechAPI;
import gregtech.api.fluids.FluidState;
import gregtech.api.fluids.attribute.FluidAttributes;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.info.MaterialFlags;
import gregtech.api.unification.material.registry.IMaterialRegistryManager;
import gregtech.api.unification.material.registry.MaterialRegistry;

import net.minecraft.util.ResourceLocation;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Collection;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PipeAndWirePropertiesTest {

    private IMaterialRegistryManager prevManager;

    @BeforeEach
    void setUp() {
        prevManager = GregTechAPI.materialManager;
        IMaterialRegistryManager mgr = Mockito.mock(IMaterialRegistryManager.class);
        MaterialRegistry reg = Mockito.mock(MaterialRegistry.class);
        Mockito.when(mgr.canModifyMaterials()).thenReturn(true);
        Mockito.when(mgr.getRegistry(Mockito.anyString())).thenReturn(reg);
        GregTechAPI.materialManager = mgr;
    }

    @AfterEach
    void tearDown() {
        GregTechAPI.materialManager = prevManager;
    }

    @Test
    void fluidPipePropertiesRemoveDisabledAttributesAndMaintainCanonicalEquality() {
        FluidPipeProperties pipe = new FluidPipeProperties(1200, 100, true, true, true, false, true, 2);
        assertTrue(pipe.canContain(FluidState.LIQUID) && pipe.canContain(FluidState.GAS));
        assertFalse(pipe.canContain(FluidState.PLASMA));
        assertTrue(pipe.isAcidProof() && pipe.isBaseProof() && pipe.isCryoProof() && pipe.isGasProof());
        pipe.setCanContain(FluidAttributes.ACID, false).setBaseProof(false).setThroughput(200)
                .setMaxFluidTemperature(1500).setGasProof(false).setCryoProof(false).setPlasmaProof(true);
        Collection<?> view = pipe.getContainedAttributes();
        assertTrue(view.isEmpty() && !pipe.canContain(FluidAttributes.ACID) && !pipe.isAcidProof() && !pipe.isBaseProof());
        assertThrows(UnsupportedOperationException.class, view::clear);
        FluidPipeProperties equiv = new FluidPipeProperties(1500, 200, false, false, false, true, 2);
        assertEquals(pipe, equiv);
        assertEquals(pipe.hashCode(), equiv.hashCode());
        assertNotEquals(pipe, "other");
        assertNotEquals(pipe, new FluidPipeProperties(1500, 201, false, false, false, true, 2));
        assertNotEquals(pipe, new FluidPipeProperties(1500, 200, false, false, false, true, 3));
        assertNotEquals(pipe, new FluidPipeProperties(1501, 200, false, false, false, true, 2));
        assertNotEquals(pipe, new FluidPipeProperties(1500, 200, true, false, false, true, 2));
        assertNotEquals(pipe, new FluidPipeProperties(1500, 200, false, false, true, true, 2));
        assertNotEquals(pipe, new FluidPipeProperties(1500, 200, false, false, false, false, 2));
        assertNotEquals(pipe, new FluidPipeProperties(1500, 200, false, true, false, true, 2));
        assertTrue(pipe.toString().contains("throughput=200"));
        MaterialProperties wood = new MaterialProperties();
        wood.setProperty(PropertyKey.WOOD, new WoodProperty());
        pipe.verifyProperty(wood);
        assertFalse(wood.hasProperty(PropertyKey.INGOT));
        wood.setProperty(PropertyKey.ITEM_PIPE, new ItemPipeProperties());
        assertThrows(IllegalStateException.class, () -> pipe.verifyProperty(wood));
    }

    @Test
    void itemPipePropertiesVerifyWoodVsIngotAndConflictWithFluidPipe() {
        ItemPipeProperties ip = new ItemPipeProperties();
        assertEquals(1, ip.getPriority());
        assertEquals(0.25f, ip.getTransferRate());
        ip.setPriority(4).setTransferRate(2.5f);
        ItemPipeProperties same = new ItemPipeProperties(4, 2.5f);
        assertEquals(ip, same);
        assertEquals(ip.hashCode(), same.hashCode());
        assertNotEquals(ip, null);
        assertNotEquals(ip, "other");
        assertNotEquals(ip, new ItemPipeProperties(3, 2.5f));
        assertNotEquals(ip, new ItemPipeProperties(4, 1.5f));
        assertTrue(ip.toString().contains("priority=4"));
        MaterialProperties wood = new MaterialProperties();
        wood.setProperty(PropertyKey.WOOD, new WoodProperty());
        ip.verifyProperty(wood);
        assertFalse(wood.hasProperty(PropertyKey.INGOT));
        MaterialProperties metal = new MaterialProperties();
        ip.verifyProperty(metal);
        assertTrue(metal.hasProperty(PropertyKey.INGOT));
        metal.setProperty(PropertyKey.FLUID_PIPE, new FluidPipeProperties());
        assertThrows(IllegalStateException.class, () -> ip.verifyProperty(metal));
    }

    @Test
    void wirePropertiesHashAndEqualAllFiveFields() {
        WireProperties n = new WireProperties(GTValues.V[GTValues.IV], 4, 2);
        WireProperties s = new WireProperties(GTValues.V[GTValues.IV], 4, 2, true, 100);
        assertEquals(0, s.getLossPerBlock());
        assertEquals(100, s.getSuperconductorCriticalTemperature());
        assertEquals(n, n);
        assertEquals(s, new WireProperties(GTValues.V[GTValues.IV], 4, 2, true, 100));
        assertNotEquals(n, s);
        assertNotEquals(n, "other");
        assertNotEquals(n, new WireProperties(GTValues.V[GTValues.LV], 4, 2));
        assertNotEquals(n, new WireProperties(GTValues.V[GTValues.IV], 8, 2));
        assertNotEquals(n, new WireProperties(GTValues.V[GTValues.IV], 4, 3));
        assertNotEquals(s, new WireProperties(GTValues.V[GTValues.IV], 4, 2, true, 50));
        assertNotEquals(n, new WireProperties(GTValues.V[GTValues.IV], 4, 2, true, 0));
        assertNotEquals(new WireProperties(GTValues.V[GTValues.IV], 4, 0, false, 0), s);
        assertNotEquals(n.hashCode(), s.hashCode());
    }

    @Test
    void wirePropertiesEnforceSuperconductorAndIvFoilRules() {
        WireProperties n = new WireProperties(GTValues.V[GTValues.IV], 4, 2);
        assertEquals(2, n.getLossPerBlock());
        n.setVoltage(128).setAmperage(8).setLossPerBlock(3);
        assertEquals(3, n.getLossPerBlock());
        n.setSuperconductor(true).setLossPerBlock(5).setSuperconductorCriticalTemperature(50);
        assertEquals(0, n.getLossPerBlock());
        assertEquals(50, n.getSuperconductorCriticalTemperature());
        n.setSuperconductor(false);
        assertEquals(0, n.getSuperconductorCriticalTemperature());
        Material iv = Material.builder(1, new ResourceLocation("test", "iv_wire")).dust().cableProperties(GTValues.V[GTValues.IV], 1, 1).build();
        Material sc = Material.builder(2, new ResourceLocation("test", "sc_wire")).dust().cableProperties(GTValues.V[GTValues.IV], 1, 1, true, 90).build();
        Material edge = Material.builder(3, new ResourceLocation("test", "edge_wire")).dust().cableProperties(GTValues.V[GTValues.IV] - 1, 1, 1).build();
        Material noIngot = Material.builder(4, new ResourceLocation("test", "no_ingot_w")).dust().cableProperties(GTValues.V[GTValues.IV], 1, 1).build();
        iv.setProperty(PropertyKey.INGOT, new IngotProperty());
        sc.setProperty(PropertyKey.INGOT, new IngotProperty());
        edge.setProperty(PropertyKey.INGOT, new IngotProperty());
        noIngot.verifyMaterial();
        assertTrue(iv.hasFlag(MaterialFlags.GENERATE_FOIL));
        assertFalse(sc.hasFlag(MaterialFlags.GENERATE_FOIL));
        assertFalse(edge.hasFlag(MaterialFlags.GENERATE_FOIL));
        assertFalse(noIngot.hasFlag(MaterialFlags.GENERATE_FOIL));
    }

    @Test
    void heatConductorPropertiesClampLossCopyModifyAndRequireIngot() {
        HeatConductorProperties hc = new HeatConductorProperties(1000, 100, Float.NaN);
        assertEquals(0.0f, hc.getHeatLossPerBlock());
        hc.setHeatLossPerBlock(-1.0f);
        assertEquals(0.0f, hc.getHeatLossPerBlock());
        hc.setHeatLossPerBlock(2.0f).setMaxTemperature(2000).setHeatTransfer(200);
        assertEquals(0.99f, hc.getHeatLossPerBlock());
        HeatConductorProperties copy = hc.copy();
        assertEquals(hc, copy);
        assertEquals(hc.hashCode(), copy.hashCode());
        assertNotEquals(hc, "other");
        assertNotEquals(hc, new HeatConductorProperties(1999, 200, 0.99f));
        assertNotEquals(hc, new HeatConductorProperties(2000, 201, 0.99f));
        assertNotEquals(hc, new HeatConductorProperties(2000, 200, 0.5f));
        assertEquals(1200, new HeatConductorProperties().getMaxTemperature());
        assertTrue(hc.toString().contains("maxTemperature=2000"));
        HeatConductorProperties mod = hc.modifyProperties(0.5f, 2.0f, 0.5f);
        assertEquals(1000, mod.getMaxTemperature());
        assertEquals(400, mod.getHeatTransfer());
        assertEquals(0.495f, mod.getHeatLossPerBlock(), 1e-6f);
        MaterialProperties mp = new MaterialProperties();
        hc.verifyProperty(mp);
        assertTrue(mp.hasProperty(PropertyKey.INGOT));
    }

    @Test
    void opticalCablePropertiesClampRejectNegativeDistancesAndRequireDust() {
        OpticalCableProperties oc = new OpticalCableProperties(-5, 0);
        assertEquals(0, oc.getMaxCWUt());
        assertEquals(1, oc.getDecayDistance());
        OpticalCableProperties def = new OpticalCableProperties();
        assertEquals(OpticalCableProperties.DEFAULT, def);
        assertEquals(def, def);
        assertEquals(OpticalCableProperties.DEFAULT.hashCode(), def.hashCode());
        assertNotEquals(def, "other");
        assertNotEquals(def, new OpticalCableProperties(64, 8));
        assertNotEquals(def, new OpticalCableProperties(128, 4));
        assertNotEquals(def, oc);
        assertTrue(def.toString().contains("maxCWUt=128"));
        assertEquals(128, def.getMaxCWUt());
        assertEquals(0.0d, def.getSignalStrength(-1));
        assertEquals(1.0d, def.getSignalStrength(0));
        assertEquals(0.5d, def.getSignalStrength(4));
        assertEquals(0.0d, def.getSignalStrength(9));
        assertTrue(!def.isAliveAt(-1) && def.isAliveAt(0) && def.isAliveAt(8) && !def.isAliveAt(9));
        MaterialProperties mp = new MaterialProperties();
        def.verifyProperty(mp);
        assertTrue(mp.hasProperty(PropertyKey.DUST));
    }
}
