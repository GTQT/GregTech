package gregtech.api.block.coil;

import gregtech.api.GTValues;
import gregtech.api.unification.material.Material;
import gregtech.client.model.ActiveVariantBlockBakedModel;

import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.util.ResourceLocation;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CoilStatBuilderAndStatsTest {

    @Test
    void builderDefaultsPopulateExpectedInitialValues() {
        CustomCoilStats defaults = new CoilStatBuilder("testmod").build();

        assertNull(defaults.getName());
        assertEquals(-1, defaults.getCoilTemperature());
        assertEquals(-1, defaults.getLevel());
        assertEquals(0, defaults.getEnergyDiscount());
        assertEquals(GTValues.ULV, defaults.getTier());
        assertFalse(defaults.isGeneric());
    }

    @Test
    void builderVariantSpecificModelsAndPropertiesPopulateCustomCoilStats() {
        Material mat = new Material(new ResourceLocation("gregtech", "test_kanthal")) {};
        mat.setMaterialRGB(0xC2D2DF);

        CustomCoilStats built = new CoilStatBuilder("testmod")
                .material(mat)
                .coilTemp(2700)
                .tier(GTValues.MV)
                .multiSmelter(2, 1)
                .build();
        ActiveVariantBlockBakedModel model = built.createModel(() -> true);

        assertEquals("test_kanthal", built.getName());
        assertSame(mat, built.getMaterial());
        assertEquals(0xC2D2DF, built.getColor());
        assertEquals(2700, built.getCoilTemperature());
        assertEquals(2, built.getLevel());
        assertEquals(1, built.getEnergyDiscount());
        assertEquals(GTValues.MV, built.getTier());
        assertEquals(new ModelResourceLocation("gregtech:wire_coil", "active=false,variant=test_kanthal"),
                model.getInactiveModelLocation());
        assertEquals(new ModelResourceLocation("gregtech:wire_coil", "active=true,variant=test_kanthal"),
                model.getActiveModelLocation());
    }

    @Test
    void builderGenericTextureCustomNameAndNegativeTierClampWork() {
        Material mat = new Material(new ResourceLocation("testmod", "custom_alloy")) {};
        mat.setMaterialRGB(0x112233);

        CustomCoilStats genericStats = new CoilStatBuilder("testmod")
                .material(mat, "custom_variant")
                .tier(-5)
                .texture("custom_coil", true)
                .build();
        ActiveVariantBlockBakedModel genericModel = genericStats.createModel(() -> false);

        assertEquals("custom_variant", genericStats.getName());
        assertEquals(0, genericStats.getTier());
        assertTrue(genericStats.isGeneric());
        assertEquals(new ModelResourceLocation("testmod:custom_coil", "normal"),
                genericModel.getInactiveModelLocation());
        assertEquals(new ModelResourceLocation("testmod:custom_coil", "active"),
                genericModel.getActiveModelLocation());

        CustomCoilStats toggledGeneric = new CoilStatBuilder("testmod")
                .material(null, "toggled")
                .texture("other_coil")
                .generic()
                .build();
        assertTrue(toggledGeneric.isGeneric());
        assertEquals(0xFFFFFFFF, toggledGeneric.getColor());
    }

    @Test
    void compareToOrdersDescendingByTier() {
        CustomCoilStats low = new CoilStatBuilder("testmod").tier(1).build();
        CustomCoilStats sameLow = new CoilStatBuilder("testmod").tier(1).build();
        CustomCoilStats high = new CoilStatBuilder("testmod").tier(4).build();

        assertTrue(high.compareTo(low) < 0);
        assertTrue(low.compareTo(high) > 0);
        assertEquals(0, low.compareTo(sameLow));
    }

    @Test
    void addInformationInvokesTooltipCallbackOnlyWhenConfigured() {
        ITooltipFlag normalFlag = Mockito.mock(ITooltipFlag.class);
        ITooltipFlag advancedFlag = Mockito.mock(ITooltipFlag.class);
        Mockito.when(normalFlag.isAdvanced()).thenReturn(false);
        Mockito.when(advancedFlag.isAdvanced()).thenReturn(true);

        List<String> lines = new ArrayList<>();
        CustomCoilStats withoutCallback = new CoilStatBuilder("testmod").build();
        withoutCallback.addInformation(null, null, lines, advancedFlag);
        assertTrue(lines.isEmpty());

        CustomCoilStats withCallback = new CoilStatBuilder("testmod")
                .tooltip((stack, world, tooltip, advanced) -> tooltip.add("adv=" + advanced))
                .build();
        withCallback.addInformation(null, null, lines, normalFlag);
        withCallback.addInformation(null, null, lines, advancedFlag);
        assertEquals(2, lines.size());
        assertEquals("adv=false", lines.get(0));
        assertEquals("adv=true", lines.get(1));
    }
}
