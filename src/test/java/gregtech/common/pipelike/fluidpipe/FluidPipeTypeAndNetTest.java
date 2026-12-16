package gregtech.common.pipelike.fluidpipe;

import gregtech.api.GregTechAPI;
import gregtech.api.fluids.attribute.FluidAttribute;
import gregtech.api.fluids.attribute.FluidAttributes;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.properties.FluidPipeProperties;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.api.unification.ore.OrePrefix;
import gregtech.common.pipelike.fluidpipe.net.FluidPipeNet;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FluidPipeTypeAndNetTest {

    private static MarkerMaterialRegistry prevMarkerRegistry;
    private static Material prevStone;

    @BeforeAll
    static void initOrePrefix() {
        prevMarkerRegistry = GregTechAPI.markerMaterialRegistry;
        if (GregTechAPI.markerMaterialRegistry == null) {
            GregTechAPI.markerMaterialRegistry = MarkerMaterialRegistry.getInstance();
        }
        prevStone = Materials.Stone;
        if (Materials.Stone == null) {
            Materials.Stone = MarkerMaterials.Empty;
        }
    }

    @AfterAll
    static void restoreOrePrefix() {
        Materials.Stone = prevStone;
        GregTechAPI.markerMaterialRegistry = prevMarkerRegistry;
    }

    @ParameterizedTest
    @CsvSource({
            "TINY, tiny, 0.25, 1, 1",
            "SMALL, small, 0.375, 2, 1",
            "NORMAL, normal, 0.5, 6, 1",
            "LARGE, large, 0.75, 12, 1",
            "HUGE, huge, 0.875, 24, 1",
            "QUADRUPLE, quadruple, 0.9375, 2, 4",
            "NONUPLE, nonuple, 0.9375, 2, 9"
    })
    void pipeTypeExposesExpectedMetadataAndScaling(
            FluidPipeType type, String name, float thickness, int multiplier, int channels) {
        FluidPipeProperties base = new FluidPipeProperties(1200, 50, true, false, true, false, false, 1);
        FluidPipeProperties scaled = type.modifyProperties(base);

        assertEquals(name, type.getName());
        assertEquals(thickness, type.getThickness(), 1e-6f);
        assertEquals(channels, type.channels);
        assertTrue(type.isPaintable());
        assertEquals(50 * multiplier, scaled.getThroughput());
        assertEquals(channels, scaled.getTanks());
        assertEquals(1200, scaled.getMaxFluidTemperature());
        assertTrue(scaled.isGasProof());
        assertTrue(scaled.isCryoProof());
        assertFalse(scaled.isAcidProof());
        assertFalse(scaled.isPlasmaProof());
        assertFalse(scaled.isBaseProof());
    }

    @Test
    void pipeTypePreservesOrePrefixAndCustomFluidAttributes() {
        FluidAttribute customAllow = new FluidAttribute(new ResourceLocation("gregtech", "test_allow"), l -> {}, l -> {});
        FluidAttribute customDeny = new FluidAttribute(new ResourceLocation("gregtech", "test_deny"), l -> {}, l -> {});
        FluidPipeProperties base = new FluidPipeProperties(900, 10, false, true, false, true, true, 1);
        base.setCanContain(customAllow, true);
        base.setCanContain(customDeny, false);

        FluidPipeProperties modified = FluidPipeType.QUADRUPLE.modifyProperties(base);

        assertEquals(OrePrefix.pipeTinyFluid, FluidPipeType.TINY.getOrePrefix());
        assertEquals(OrePrefix.pipeQuadrupleFluid, FluidPipeType.QUADRUPLE.getOrePrefix());
        assertEquals(OrePrefix.pipeNonupleFluid, FluidPipeType.NONUPLE.getOrePrefix());
        assertEquals(20, modified.getThroughput());
        assertEquals(4, modified.getTanks());
        assertTrue(modified.isAcidProof());
        assertTrue(modified.isBaseProof());
        assertTrue(modified.isPlasmaProof());
        assertTrue(modified.canContain(customAllow));
        assertFalse(modified.canContain(customDeny));
    }

    @Test
    void fluidPipeNetWritesAndReadsExpectedNbtKeys() {
        ProbeFluidPipeNet net = new ProbeFluidPipeNet();
        FluidPipeProperties original = new FluidPipeProperties(2500, 480, true, true, false, true, true, 9);
        NBTTagCompound tag = new NBTTagCompound();

        net.write(original, tag);
        FluidPipeProperties restored = net.read(tag);

        assertEquals(2500, tag.getInteger("max_temperature"));
        assertEquals(480, tag.getInteger("throughput"));
        assertTrue(tag.getBoolean("gas_proof"));
        assertTrue(tag.getBoolean("acid_proof"));
        assertTrue(tag.getBoolean("base_proof"));
        assertFalse(tag.getBoolean("cryo_proof"));
        assertTrue(tag.getBoolean("plasma_proof"));
        assertEquals(9, tag.getInteger("channels"));
        assertEquals(original, restored);
    }

    @Property
    void fluidPipeNetRoundTripsArbitraryProperties(
            @ForAll @IntRange(min = 0, max = 100000) int maxTemp,
            @ForAll @IntRange(min = 1, max = 50000) int throughput,
            @ForAll boolean gasProof,
            @ForAll boolean acidProof,
            @ForAll boolean cryoProof,
            @ForAll boolean plasmaProof,
            @ForAll boolean baseProof,
            @ForAll @IntRange(min = 1, max = 9) int channels) {
        ProbeFluidPipeNet net = new ProbeFluidPipeNet();
        FluidPipeProperties input = new FluidPipeProperties(
                maxTemp, throughput, gasProof, acidProof, cryoProof, plasmaProof, baseProof, channels);
        NBTTagCompound tag = new NBTTagCompound();

        net.write(input, tag);
        FluidPipeProperties output = net.read(tag);

        assertEquals(input.getMaxFluidTemperature(), output.getMaxFluidTemperature());
        assertEquals(input.getThroughput(), output.getThroughput());
        assertEquals(input.isGasProof(), output.isGasProof());
        assertEquals(input.isAcidProof(), output.isAcidProof());
        assertEquals(input.isBaseProof(), output.isBaseProof());
        assertEquals(input.isCryoProof(), output.isCryoProof());
        assertEquals(input.isPlasmaProof(), output.isPlasmaProof());
        assertEquals(input.getTanks(), output.getTanks());
        assertEquals(acidProof, output.canContain(FluidAttributes.ACID));
        assertEquals(baseProof, output.canContain(FluidAttributes.BASE));
    }

    private static final class ProbeFluidPipeNet extends FluidPipeNet {

        ProbeFluidPipeNet() { super(null); }
        void write(FluidPipeProperties data, NBTTagCompound tag) { writeNodeData(data, tag); }
        FluidPipeProperties read(NBTTagCompound tag) { return readNodeData(tag); }
    }
}
