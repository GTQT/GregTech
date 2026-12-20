package gregtech.api.unification.material;

import gregtech.api.GregTechAPI;
import gregtech.api.fluids.FluidBuilder;
import gregtech.api.fluids.store.FluidStorageKeys;
import gregtech.api.unification.Elements;
import gregtech.api.unification.material.info.MaterialFlags;
import gregtech.api.unification.material.info.MaterialIconSet;
import gregtech.api.unification.material.properties.BlastProperty;
import gregtech.api.unification.material.properties.ExtraToolProperty;
import gregtech.api.unification.material.properties.MaterialToolProperty;
import gregtech.api.unification.material.properties.PropertyKey;
import gregtech.api.unification.material.registry.IMaterialRegistryManager;
import gregtech.api.unification.material.registry.MaterialRegistry;
import gregtech.api.unification.stack.MaterialStack;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.util.ResourceLocation;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MaterialBuilderTest {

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
    void builderValidatesNamesAndAppliesDefaultsForIconSetAndColor() {
        assertThrows(IllegalArgumentException.class, () -> Material.builder(1, new ResourceLocation("test", "")));
        assertThrows(IllegalArgumentException.class, () -> Material.builder(1, new ResourceLocation("test", "bad_")));
        assertThrows(IllegalArgumentException.class, () -> Material.builder(1, new ResourceLocation("test", "mat1")));
        Material gem = Material.builder(1, new ResourceLocation("test", "b_gem")).gem().build();
        Material wood = Material.builder(2, new ResourceLocation("test", "b_wood")).wood(1).build();
        Material dust = Material.builder(4, new ResourceLocation("test", "b_dust")).dust(1).build();
        Material ingot = Material.builder(5, new ResourceLocation("test", "b_ingot")).ingot(1).build();
        Material gemOne = Material.builder(6, new ResourceLocation("test", "b_gem_one")).gem(1).build();
        Material fluid = Material.builder(3, new ResourceLocation("test", "b_fluid")).liquid().build();
        assertEquals(1, dust.getProperty(PropertyKey.DUST).getHarvestLevel());
        assertEquals(1, ingot.getProperty(PropertyKey.DUST).getHarvestLevel());
        assertEquals(1, gemOne.getProperty(PropertyKey.DUST).getHarvestLevel());
        assertSame(MaterialIconSet.GEM_VERTICAL, gem.getMaterialIconSet());
        assertSame(MaterialIconSet.DULL, wood.getMaterialIconSet());
        assertSame(MaterialIconSet.FLUID, fluid.getMaterialIconSet());
        assertEquals(0xFFFFFF, gem.getMaterialRGB());
        assertEquals(300, wood.getProperty(PropertyKey.DUST).getBurnTime());
    }

    @Test
    void builderOverridesDustDefaultsAndSupportsColorAverage() {
        Material r = Material.builder(1, new ResourceLocation("test", "c_r")).color(255, 0, 0).dust().build();
        Material b = Material.builder(2, new ResourceLocation("test", "c_b")).color(0, 0, 255).dust().build();
        Material mixed = Material.builder(3, new ResourceLocation("test", "c_mix"))
                .dust().ingot(3, 500).burnTime(600).components(r, 1, b, 1).colorAverage().build();
        assertEquals(0x7F007F, mixed.getMaterialRGB());
        assertEquals(3, mixed.getProperty(PropertyKey.DUST).getHarvestLevel());
        assertEquals(600, mixed.getProperty(PropertyKey.DUST).getBurnTime());
        Material gem = Material.builder(4, new ResourceLocation("test", "c_gem"))
                .dust().gem(4, 200).build();
        Material poly = Material.builder(5, new ResourceLocation("test", "c_poly"))
                .dust().polymer(1).build();
        assertEquals(4, gem.getProperty(PropertyKey.DUST).getHarvestLevel());
        assertEquals(200, gem.getProperty(PropertyKey.DUST).getBurnTime());
        assertEquals(1, poly.getProperty(PropertyKey.DUST).getHarvestLevel());
    }

    @Test
    void builderComponentsStayMutableAndValidateObjectOverload() {
        Material a = Material.builder(1, new ResourceLocation("test", "comp_a")).dust().build();
        Material b = Material.builder(2, new ResourceLocation("test", "comp_b")).dust().build();
        Material fromVarargs = Material.builder(3, new ResourceLocation("test", "comp_v"))
                .dust().components(new MaterialStack(a, 1)).components(b, 2L).build();
        Material fromImmutable = Material.builder(4, new ResourceLocation("test", "comp_i"))
                .dust().components(ImmutableList.of(new MaterialStack(a, 2))).components(b, 3).build();
        assertEquals(2, fromVarargs.getMaterialComponents().size());
        assertEquals(2, fromImmutable.getMaterialComponents().size());
        assertThrows(IllegalArgumentException.class,
                () -> Material.builder(5, new ResourceLocation("test", "odd")).components(a));
        assertThrows(IllegalArgumentException.class,
                () -> Material.builder(6, new ResourceLocation("test", "bad_mat")).components("notMat", 1));
        assertThrows(IllegalArgumentException.class,
                () -> Material.builder(7, new ResourceLocation("test", "bad_amt")).components(a, "notNum"));
    }

    @Test
    void builderPreservesLongCableVoltageAboveIntMax() {
        long highVoltage = 3_000_000_000L;
        Material m1 = Material.builder(1, new ResourceLocation("test", "wire_a"))
                .ingot().cableProperties(highVoltage, 4, 2).build();
        Material m2 = Material.builder(2, new ResourceLocation("test", "wire_b"))
                .ingot().cableProperties(highVoltage, 8, 5, true, 120).build();
        assertEquals(highVoltage, m1.getProperty(PropertyKey.WIRE).getVoltage());
        assertEquals(highVoltage, m2.getProperty(PropertyKey.WIRE).getVoltage());
        assertEquals(0, m2.getProperty(PropertyKey.WIRE).getLossPerBlock());
        assertEquals(120, m2.getProperty(PropertyKey.WIRE).getSuperconductorCriticalTemperature());
    }

    @Test
    void builderWiresOreIngotBlastMixToolRotorAndPipeProperties() {
        Material target = Material.builder(1, new ResourceLocation("test", "target")).ingot().liquid().build();
        Material m = Material.builder(2, new ResourceLocation("test", "kitchen"))
                .ingot().element(Elements.Fe).flags(Collections.singletonList(MaterialFlags.GLOWING))
                .toolStats(MaterialToolProperty.Builder.of(2f, 3f, 200, 2).build())
                .overrideToolStats("sword", ExtraToolProperty.Builder.of(500).build())
                .rotorStats(2f, 3f, 400).blast(1500).blast(1600, BlastProperty.GasTier.MID)
                .blast(b -> b.temp(1700, BlastProperty.GasTier.HIGH))
                .mix().mix(16, 40).mix(1).mix(32, 80, 2)
                .ore().ore(true).ore(2, 3).ore(2, 3, true)
                .washedIn(target).washedIn(target, 200).separatedInto(target)
                .oreSmeltInto(target).addOreByproducts(target)
                .polarizesInto(target).arcSmeltInto(target).macerateInto(target).ingotSmeltInto(target)
                .heatConductorProperties(1000, 100, 0.1f).opticalCableProperties(64, 16)
                .fluidPipeProperties(1200, 50, true)
                .fluidPipeProperties(1200, 50, true, true, false, false, true)
                .gas().plasma().fluid(FluidStorageKeys.LIQUID, new FluidBuilder())
                .workingTier(4).build();
        Material itemPipe = Material.builder(3, new ResourceLocation("test", "kitchen_ip"))
                .ingot().itemPipeProperties(1, 2.0f).build();
        assertNotNull(m.getProperty(PropertyKey.ORE));
        assertNotNull(m.getProperty(PropertyKey.EXTRATOOL));
        assertNotNull(m.getProperty(PropertyKey.OPTICAL_CABLE));
        assertNotNull(itemPipe.getProperty(PropertyKey.ITEM_PIPE));
    }

    @Test
    @SuppressWarnings("deprecation")
    void deprecatedAddDefaultEnchantRequiresToolProperty() {
        Enchantment enchant = Mockito.mock(Enchantment.class);
        assertThrows(IllegalArgumentException.class,
                () -> Material.builder(1, new ResourceLocation("test", "no_tool")).addDefaultEnchant(enchant, 1));
        Material withTool = Material.builder(2, new ResourceLocation("test", "with_tool"))
                .ingot().toolStats(new MaterialToolProperty()).addDefaultEnchant(enchant, 2).build();
        assertEquals(1, withTool.getProperty(PropertyKey.TOOL).getEnchantments().size());
    }
}
