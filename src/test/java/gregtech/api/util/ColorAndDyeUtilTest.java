package gregtech.api.util;

import net.minecraft.init.Bootstrap;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import org.apache.commons.lang3.tuple.Pair;
import org.junit.jupiter.api.Test;

import java.awt.Color;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ColorAndDyeUtilTest {

    @Test
    void colorUtilMapsAllSixteenDyeColorsAndRejectsUnknown() {
        assertEquals(0x112233, ColorUtil.combineRGB(0x11, 0x22, 0x33));
        assertNull(ColorUtil.getDyeColorFromRGB(-1));
        assertNull(ColorUtil.getDyeColorFromRGB(0x123456));
        assertNull(ColorUtil.getTextFormatting(-1));
        assertNull(ColorUtil.getTextFormatting(0x123456));
        for (EnumDyeColor dye : EnumDyeColor.values()) {
            assertEquals(dye, ColorUtil.getDyeColorFromRGB(dye.colorValue));
            assertNotNull(ColorUtil.getTextFormatting(dye.colorValue));
        }
        assertEquals(TextFormatting.RED, ColorUtil.getTextFormatting(EnumDyeColor.RED.colorValue));
        assertEquals(0xFF00BE00, ColorUtil.ARGBHelper.GREEN.isolateWithFullAlpha(0xDEADBEEF));
        assertEquals(0x0000BE00, ColorUtil.ARGBHelper.GREEN.replace(0xBE));
    }

    @Test
    void fluidDisplayColorsUseVanillaIdentitiesAndPreserveCustomAlpha() {
        Bootstrap.register();
        Fluid custom = new Fluid("water", null, null) {
            @Override
            public int getColor(FluidStack stack) {
                return 0xFFEEDDCC;
            }
        }.setColor(0x80345678);

        assertEquals(0x3094CF, ColorUtil.getFluidColor(FluidRegistry.WATER));
        assertEquals(0xFFD700, ColorUtil.getFluidColor(FluidRegistry.LAVA));
        assertEquals(0x80345678, ColorUtil.getFluidColor(custom));
    }

    @Test
    void dyeUtilDeterminesExactMatchesAndUniqueOreDictNames() {
        Set<String> names = new HashSet<>();
        for (EnumDyeColor dye : EnumDyeColor.values()) {
            assertEquals(dye, DyeUtil.determineDyeColor(dye.colorValue));
            String oreName = DyeUtil.getOredictColorName(dye);
            assertTrue(oreName.startsWith("dye"));
            assertTrue(names.add(oreName));
        }
        assertEquals(16, names.size());
        assertEquals("dyeLightGray", DyeUtil.getOredictColorName(EnumDyeColor.SILVER));
        assertEquals(EnumDyeColor.BLACK, DyeUtil.determineDyeColor(0x000000));
        assertEquals(EnumDyeColor.WHITE, DyeUtil.determineDyeColor(0xFFFFFF));
        assertEquals(EnumDyeColor.RED, DyeUtil.determineDyeColor(0xFF0000));
        assertEquals(EnumDyeColor.LIME, DyeUtil.determineDyeColor(0x00FF00));
        assertEquals(EnumDyeColor.BLUE, DyeUtil.determineDyeColor(0x0000FF));
    }

    @Test
    void gradientUtilHandlesGrayscaleRgbBranchesAndNegativeLuminance() {
        float[] gray = GradientUtil.RGBtoHSL(new Color(128, 128, 128));
        assertEquals(0.0f, gray[0], 0.01f);
        assertEquals(0.0f, gray[1], 0.01f);
        assertEquals(0.0f, GradientUtil.RGBtoHSL(Color.RED)[0], 0.5f);
        assertEquals(120.0f, GradientUtil.RGBtoHSL(Color.GREEN)[0], 0.5f);
        assertEquals(240.0f, GradientUtil.RGBtoHSL(Color.BLUE)[0], 0.5f);
        assertTrue(GradientUtil.RGBtoHSL(new Color(200, 100, 100))[1] > 0.0f);
        assertTrue(GradientUtil.RGBtoHSL(new Color(255, 200, 200))[1] > 0.0f);
        Pair<Color, Color> extreme = GradientUtil.getGradient(0x804020, 150);
        assertEquals(Color.BLACK, extreme.getLeft());
        assertEquals(Color.WHITE, extreme.getRight());
        Pair<Color, Color> negative = GradientUtil.getGradient(new Color(0x804020), -150);
        assertEquals(Color.WHITE, negative.getLeft());
        assertEquals(Color.BLACK, negative.getRight());
        Pair<Color, Color> mild = GradientUtil.getGradient(new Color(50, 200, 100), 10);
        float[] lowHsl = GradientUtil.RGBtoHSL(mild.getLeft());
        float[] highHsl = GradientUtil.RGBtoHSL(mild.getRight());
        assertEquals(140.0f, lowHsl[0], 2.0f);
        assertEquals(140.0f, highHsl[0], 2.0f);
        assertTrue(lowHsl[2] < highHsl[2]);
    }

    @Property
    void gradientUtilRoundTripsRgbAndHandlesArbitraryHue(@ForAll @IntRange(min = 0, max = 255) int r,
                                                        @ForAll @IntRange(min = 0, max = 255) int g,
                                                        @ForAll @IntRange(min = 0, max = 255) int b) {
        Color original = new Color(r, g, b);
        float[] hsl = GradientUtil.RGBtoHSL(original);
        Color roundTripped = GradientUtil.toRGB(hsl);
        assertTrue(Math.abs(original.getRed() - roundTripped.getRed()) <= 1);
        assertTrue(Math.abs(original.getGreen() - roundTripped.getGreen()) <= 1);
        assertTrue(Math.abs(original.getBlue() - roundTripped.getBlue()) <= 1);
    }

    @Property
    void toRgbNormalizesNegativeAndLargeHues(@ForAll @IntRange(min = -1000, max = 1000) int hue) {
        Color fromRaw = GradientUtil.toRGB(hue, 80.0f, 50.0f);
        float normalized = ((hue % 360.0f) + 360.0f) % 360.0f;
        assertEquals(GradientUtil.toRGB(normalized, 80.0f, 50.0f), fromRaw);
    }
}
