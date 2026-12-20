package gregtech.api.fluids;

import gregtech.api.fluids.attribute.FluidAttribute;
import gregtech.api.unification.material.Material;

import net.minecraft.block.material.MapColor;
import net.minecraft.init.Bootstrap;
import net.minecraft.util.ResourceLocation;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class FluidBuilderAndGTFluidTest {

    @BeforeAll
    static void init() {
        Bootstrap.register();
    }

    @Test
    void fluidBuilderValidatesArgumentsAndChainsFluentMethods() {
        FluidBuilder b = new FluidBuilder();
        assertThrows(IllegalArgumentException.class, () -> b.temperature(0));
        assertThrows(IllegalArgumentException.class, () -> b.luminosity(-1));
        assertThrows(IllegalArgumentException.class, () -> b.luminosity(16));
        assertThrows(IllegalArgumentException.class, () -> b.viscosity(-1));
        assertThrows(IllegalArgumentException.class, () -> b.density(0.0));
        FluidAttribute attr = new FluidAttribute(new ResourceLocation("gt", "a"), l -> {}, l -> {});
        assertSame(b, b.name("n").translation("t").tooltip("tip").state(FluidState.GAS)
                .temperature(300).color(0xFFFFFF).disableColor().density(100).density(1.2)
                .luminosity(5).viscosity(100).viscosity(0.5).attribute(attr).attributes(attr)
                .alternativeName("alt").customStill().customFlow().textures(true, true).block().disableBucket());
        assertThrows(IllegalArgumentException.class, () -> new FluidBuilder().build("gt", null, null));
    }

    @Test
    void gtFluidMaterialAndStateAndAttributesBehaveCorrectly() {
        ResourceLocation rl = new ResourceLocation("gt", "still");
        FluidAttribute a = new FluidAttribute(new ResourceLocation("gt", "acid"),
                l -> l.add("fluid"), l -> l.add("container"));
        GTFluid liquid = new GTFluid("liq", rl, rl, FluidState.LIQUID);
        assertFalse(liquid.isGaseous());
        assertEquals(FluidState.LIQUID, liquid.getState());
        liquid.addAttribute(a);
        assertEquals(1, liquid.getAttributes().size());
        Material mat = mock(Material.class);
        when(mat.getUnlocalizedName()).thenReturn("material.test");
        GTFluid.GTMaterialFluid mf = new GTFluid.GTMaterialFluid("mat_gas", rl, rl, FluidState.GAS, "key.gas", mat);
        assertTrue(mf.isGaseous());
        assertSame(mat, mf.getMaterial());
        assertEquals("key.gas", mf.toTextComponentTranslation().getKey());
        assertNotNull(mf.getLocalizedKey());
        GTFluid.GTMaterialFluid noKey = new GTFluid.GTMaterialFluid("mat_p", rl, rl, FluidState.PLASMA, null, mat);
        assertEquals("material.test", noKey.toTextComponentTranslation().getKey());
        assertNotNull(noKey.getLocalizedKey());
        assertTrue(new GTFluidMaterial(MapColor.WATER, true).blocksMovement());
        assertFalse(new GTFluidMaterial(MapColor.WATER, false).blocksMovement());
        assertEquals(Arrays.asList("gregtech.fluid.state_liquid", "gregtech.fluid.state_gas", "gregtech.fluid.state_plasma"),
                Arrays.asList(FluidState.LIQUID.getTranslationKey(), FluidState.GAS.getTranslationKey(),
                        FluidState.PLASMA.getTranslationKey()));
    }

    @Test
    void fluidAttributeAppendsTooltipsAndComparesByResourceLocation() {
        ResourceLocation rl1 = new ResourceLocation("gt", "x");
        FluidAttribute a = new FluidAttribute(rl1, l -> l.add("f"), l -> l.add("c"));
        FluidAttribute b = new FluidAttribute(rl1, l -> {}, l -> {});
        FluidAttribute c = new FluidAttribute(new ResourceLocation("gt", "y"), l -> {}, l -> {});
        List<String> tip = new ArrayList<>();
        a.appendFluidTooltips(tip);
        a.appendContainerTooltips(tip);
        assertEquals(Arrays.asList("f", "c"), tip);
        assertEquals(rl1, a.getResourceLocation());
        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
        assertNotEquals(a, c);
        assertNotEquals(a, null);
        assertNotEquals(a, "other");
        assertTrue(a.toString().contains("gt:x"));
    }

    @Property
    void fluidAttributeEqualsMatchesResourceLocation(@ForAll boolean same) {
        FluidAttribute a = new FluidAttribute(new ResourceLocation("gt", "same"), l -> {}, l -> {});
        FluidAttribute b = new FluidAttribute(new ResourceLocation("gt", same ? "same" : "diff"), l -> {}, l -> {});
        assertEquals(same, a.equals(b));
        if (same) assertEquals(a.hashCode(), b.hashCode());
    }
}
