package gregtech.common.metatileentities.multi.electric;

import gregtech.api.GregTechAPI;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Bootstrap;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class BatteryAccumulatorFluidMappingTest {

    private static MarkerMaterialRegistry prevMarkerRegistry;
    private static Material[] prevMaterials;
    private static Fluid unknownFluid;
    private static Fluid nmcUnchargedFluid;
    private static Fluid nmcChargedFluid;

    @BeforeAll
    static void init() {
        Bootstrap.register();
        prevMarkerRegistry = GregTechAPI.markerMaterialRegistry;
        if (GregTechAPI.markerMaterialRegistry == null) {
            GregTechAPI.markerMaterialRegistry = MarkerMaterialRegistry.getInstance();
        }
        prevMaterials = new Material[] {
                Materials.ZincManganeseElectrolyte, Materials.ChargedZincManganeseElectrolyte,
                Materials.LithiumManganeseElectrolyte, Materials.ChargedLithiumManganeseElectrolyte,
                Materials.NickelCadmiumElectrolyte, Materials.ChargedNickelCadmiumElectrolyte,
                Materials.LeadAcidElectrolyte, Materials.ChargedLeadAcidElectrolyte,
                Materials.VanadiumElectrolyte, Materials.ChargedVanadiumElectrolyte,
                Materials.LithiumBisoxalatoborate, Materials.ChargedLithiumBisoxalatoborate,
                Materials.LithiumBistriflimide, Materials.ChargedLithiumBistriflimide,
                Materials.LithiumHexafluorophosphate, Materials.ChargedLithiumHexafluorophosphate
        };
        Materials.ZincManganeseElectrolyte = stub("ba_map_zn_u");
        Materials.ChargedZincManganeseElectrolyte = stub("ba_map_zn_c");
        Materials.LithiumManganeseElectrolyte = stub("ba_map_li_u");
        Materials.ChargedLithiumManganeseElectrolyte = stub("ba_map_li_c");
        Materials.NickelCadmiumElectrolyte = stub("ba_map_nicd_u");
        Materials.ChargedNickelCadmiumElectrolyte = stub("ba_map_nicd_c");
        Materials.LeadAcidElectrolyte = stub("ba_map_pb_u");
        Materials.ChargedLeadAcidElectrolyte = stub("ba_map_pb_c");
        Materials.VanadiumElectrolyte = stub("ba_map_v_u");
        Materials.ChargedVanadiumElectrolyte = stub("ba_map_v_c");
        Materials.LithiumBisoxalatoborate = stub("ba_map_lfp_u");
        Materials.ChargedLithiumBisoxalatoborate = stub("ba_map_lfp_c");
        Materials.LithiumBistriflimide = stub("ba_map_lco_u");
        Materials.ChargedLithiumBistriflimide = stub("ba_map_lco_c");
        Materials.LithiumHexafluorophosphate = stub("ba_map_nmc_u");
        Materials.ChargedLithiumHexafluorophosphate = stub("ba_map_nmc_c");
        nmcUnchargedFluid = Materials.LithiumHexafluorophosphate.getFluid();
        nmcChargedFluid = Materials.ChargedLithiumHexafluorophosphate.getFluid();
        unknownFluid = RecipeUnitTestFixtures.testFluid("ba_map_unknown");
        assertEquals(8, BatteryAccumulatorFluidMapping.values().length);
    }

    @AfterAll
    static void restore() {
        Materials.ZincManganeseElectrolyte = prevMaterials[0];
        Materials.ChargedZincManganeseElectrolyte = prevMaterials[1];
        Materials.LithiumManganeseElectrolyte = prevMaterials[2];
        Materials.ChargedLithiumManganeseElectrolyte = prevMaterials[3];
        Materials.NickelCadmiumElectrolyte = prevMaterials[4];
        Materials.ChargedNickelCadmiumElectrolyte = prevMaterials[5];
        Materials.LeadAcidElectrolyte = prevMaterials[6];
        Materials.ChargedLeadAcidElectrolyte = prevMaterials[7];
        Materials.VanadiumElectrolyte = prevMaterials[8];
        Materials.ChargedVanadiumElectrolyte = prevMaterials[9];
        Materials.LithiumBisoxalatoborate = prevMaterials[10];
        Materials.ChargedLithiumBisoxalatoborate = prevMaterials[11];
        Materials.LithiumBistriflimide = prevMaterials[12];
        Materials.ChargedLithiumBistriflimide = prevMaterials[13];
        Materials.LithiumHexafluorophosphate = prevMaterials[14];
        Materials.ChargedLithiumHexafluorophosphate = prevMaterials[15];
        GregTechAPI.markerMaterialRegistry = prevMarkerRegistry;
    }

    @Test
    void lookupByMaterialRejectsNullAndResolvesAllMappings() {
        assertNull(BatteryAccumulatorFluidMapping.fromUnchargedFluid(null));
        assertNull(BatteryAccumulatorFluidMapping.fromChargedFluid(null));
        Material unrelated = mock(Material.class);
        assertNull(BatteryAccumulatorFluidMapping.fromUnchargedFluid(unrelated));
        assertNull(BatteryAccumulatorFluidMapping.fromChargedFluid(unrelated));

        for (BatteryAccumulatorFluidMapping m : BatteryAccumulatorFluidMapping.values()) {
            assertSame(m, BatteryAccumulatorFluidMapping.fromUnchargedFluid(m.getUnchargedFluid()));
            assertSame(m, BatteryAccumulatorFluidMapping.fromChargedFluid(m.getChargedFluid()));
            assertNull(BatteryAccumulatorFluidMapping.fromUnchargedFluid(m.getChargedFluid()));
            assertNull(BatteryAccumulatorFluidMapping.fromChargedFluid(m.getUnchargedFluid()));
        }
    }

    @Test
    void lookupByFluidStackAndClassificationHandleNullAndUnknown() {
        assertNull(BatteryAccumulatorFluidMapping.fromFluidStack(null));
        FluidStack unknown = new FluidStack(unknownFluid, 100);
        assertNull(BatteryAccumulatorFluidMapping.fromFluidStack(unknown));
        assertFalse(BatteryAccumulatorFluidMapping.isUnchargedFluid(null));
        assertFalse(BatteryAccumulatorFluidMapping.isChargedFluid(null));
        assertFalse(BatteryAccumulatorFluidMapping.isUnchargedFluid(unknown));
        assertFalse(BatteryAccumulatorFluidMapping.isChargedFluid(unknown));

        for (BatteryAccumulatorFluidMapping m : BatteryAccumulatorFluidMapping.values()) {
            FluidStack u = m.getUnchargedFluidStack(250);
            FluidStack c = m.getChargedFluidStack(250);
            assertNotNull(u);
            assertNotNull(c);
            assertSame(m, BatteryAccumulatorFluidMapping.fromFluidStack(u));
            assertSame(m, BatteryAccumulatorFluidMapping.fromFluidStack(c));
            assertTrue(BatteryAccumulatorFluidMapping.isUnchargedFluid(u));
            assertFalse(BatteryAccumulatorFluidMapping.isChargedFluid(u));
            assertTrue(BatteryAccumulatorFluidMapping.isChargedFluid(c));
            assertFalse(BatteryAccumulatorFluidMapping.isUnchargedFluid(c));
        }
    }

    @Test
    void euAndAmountConversionsDelegateOverflowSafeMath() {
        assertEquals(2_000_000L, BatteryAccumulatorFluidMapping.ZINC_MANGANESE.getEuPerBucket());
        assertEquals(32_000_000_000L, BatteryAccumulatorFluidMapping.NMC.getEuPerBucket());
        assertEquals(32_000_000_000_000_000L,
                BatteryAccumulatorFluidMapping.NMC.getEuForAmount(1_000_000_000));
        assertEquals(312_500_000,
                BatteryAccumulatorFluidMapping.NMC.getAmountForEu(10_000_000_000_000_000L));
        assertEquals(0L, BatteryAccumulatorFluidMapping.ZINC_MANGANESE.getEuForAmount(0));
        assertEquals(0, BatteryAccumulatorFluidMapping.ZINC_MANGANESE.getAmountForEu(-5L));
    }

    @Test
    void fluidStackFactoriesReturnNullWhenMaterialFluidMissing() {
        Material unch = BatteryAccumulatorFluidMapping.NMC.getUnchargedFluid();
        Material chg = BatteryAccumulatorFluidMapping.NMC.getChargedFluid();
        try {
            when(unch.getFluid()).thenReturn(null);
            when(chg.getFluid()).thenReturn(null);
            assertNull(BatteryAccumulatorFluidMapping.NMC.getUnchargedFluidStack(100));
            assertNull(BatteryAccumulatorFluidMapping.NMC.getChargedFluidStack(100));
        } finally {
            when(unch.getFluid()).thenReturn(nmcUnchargedFluid);
            when(chg.getFluid()).thenReturn(nmcChargedFluid);
        }
    }

    private static Material stub(String name) {
        Fluid fluid = RecipeUnitTestFixtures.testFluid(name);
        Material mat = mock(Material.class);
        when(mat.getFluid()).thenReturn(fluid);
        when(mat.getFluid(anyInt())).thenAnswer(inv -> {
            int amount = inv.getArgument(0);
            return new FluidStack(fluid, amount);
        });
        return mat;
    }
}
