package gregtech.api.capability.impl;

import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;

class RecipeFailureEdgeTest {

    @Test
    void factoryHandlesNullArgsValidationAndCustomNull() {
        assertSame(RecipeFailure.NONE, RecipeFailure.of(RecipeFailureCode.NONE, (Object[]) null));
        assertSame(RecipeFailure.of(RecipeFailureCode.LOW_POWER),
                RecipeFailure.of(RecipeFailureCode.LOW_POWER, (Object[]) null));
        assertSame(RecipeFailure.NONE, RecipeFailure.of(RecipeFailureCode.CUSTOM, (Object) null));
        assertSame(RecipeFailure.NONE, RecipeFailure.custom(null));
        assertSame(RecipeFailure.NONE, RecipeFailure.custom(""));

        assertThrows(NullPointerException.class, () -> RecipeFailure.of(null));
        assertThrows(IllegalArgumentException.class, () -> RecipeFailure.of(RecipeFailureCode.NONE, "extra"));
        assertThrows(IllegalArgumentException.class, () -> RecipeFailure.of(RecipeFailureCode.CUSTOM));
        assertThrows(IllegalArgumentException.class, () -> RecipeFailure.of(RecipeFailureCode.CUSTOM, "a", "b"));
        assertThrows(IllegalArgumentException.class, () -> RecipeFailure.of(RecipeFailureCode.LOW_POWER, 1));
    }

    @Test
    void fromLegacyMessageCoversEmptyNoRecipeAndCustomText() {
        assertSame(RecipeFailure.NONE, RecipeFailure.fromLegacyMessage(null));
        assertSame(RecipeFailure.NONE, RecipeFailure.fromLegacyMessage(""));
        assertEquals(RecipeFailureCode.NO_RECIPE, RecipeFailure.fromLegacyMessage("NoneRecipes").getCode());
        RecipeFailure custom = RecipeFailure.fromLegacyMessage("custom msg");
        assertEquals(RecipeFailureCode.CUSTOM, custom.getCode());
        assertEquals("custom msg", custom.getCustomMessage());
        assertNull(custom.getTranslationKey());
        assertFalse(custom.isNone());
    }

    @Test
    void toLegacyMessageFormatsAllDetailedAndZeroArgCodes() {
        assertEquals("", RecipeFailure.NONE.toLegacyMessage());
        assertEquals("boom", RecipeFailure.custom("boom").toLegacyMessage());
        assertEquals(RecipeFailureCode.LOW_POWER.getLegacyMessage(),
                RecipeFailure.of(RecipeFailureCode.LOW_POWER).toLegacyMessage());
        assertTrue(RecipeFailure.of(RecipeFailureCode.OUTPUT_LIMIT, 3, 2).toLegacyMessage().contains("3"));
        assertTrue(RecipeFailure.of(RecipeFailureCode.OUTPUT_LIMIT, 3, 2).toLegacyMessage().contains("2"));
        assertTrue(RecipeFailure.of(RecipeFailureCode.LOW_TEMPERATURE, 2700).toLegacyMessage().contains("2700"));
        assertTrue(RecipeFailure.of(RecipeFailureCode.LOW_HEAT, 600).toLegacyMessage().contains("600"));
    }

    @Test
    void toTextComponentCreatesExpectedComponentTypes() {
        ITextComponent noneComp = RecipeFailure.NONE.toTextComponent();
        assertInstanceOf(TextComponentString.class, noneComp);
        assertEquals("", ((TextComponentString) noneComp).getText());

        ITextComponent customComp = RecipeFailure.custom("literal.text").toTextComponent();
        assertInstanceOf(TextComponentString.class, customComp);
        assertEquals("literal.text", ((TextComponentString) customComp).getText());

        ITextComponent structuredComp = RecipeFailure.of(RecipeFailureCode.OUTPUT_LIMIT, 4, 1).toTextComponent();
        assertInstanceOf(TextComponentTranslation.class, structuredComp);
        TextComponentTranslation tr = (TextComponentTranslation) structuredComp;
        assertEquals(RecipeFailureCode.OUTPUT_LIMIT.getDetailedTranslationKey(), tr.getKey());
        assertEquals(2, tr.getFormatArgs().length);
    }

    @Test
    void equalsHashCodeAndToStringCoverAllBranches() {
        RecipeFailure temp1800 = RecipeFailure.of(RecipeFailureCode.LOW_TEMPERATURE, 1800);
        RecipeFailure temp2400 = RecipeFailure.of(RecipeFailureCode.LOW_TEMPERATURE, 2400);
        RecipeFailure customA = RecipeFailure.custom("a");
        RecipeFailure customB = RecipeFailure.custom("b");

        assertEquals(temp1800, temp1800);
        assertNotEquals(temp1800, "not a failure");
        assertNotEquals(temp1800, RecipeFailure.of(RecipeFailureCode.LOW_HEAT, 1800));
        assertNotEquals(temp1800, RecipeFailure.of(RecipeFailureCode.LOW_TEMPERATURE));
        assertNotEquals(temp1800, temp2400);
        assertNotEquals(customA, customB);
        assertEquals(customA, RecipeFailure.custom("a"));
        assertEquals(customA.hashCode(), RecipeFailure.custom("a").hashCode());
        assertNotEquals(0, temp1800.hashCode());
        assertNotEquals(temp1800.hashCode(), customA.hashCode());
        assertTrue(customA.toString().contains("customMessage='a'"));
        assertTrue(temp1800.toString().contains("LOW_TEMPERATURE"));
        assertTrue(temp1800.toString().contains("1800"));
    }

    @Test
    void failureCodeKeysAndFailureArgsReturnExactValues() {
        assertNull(RecipeFailureCode.NONE.getTranslationKey());
        assertNull(RecipeFailureCode.NONE.getDetailedTranslationKey());
        assertNull(RecipeFailureCode.CUSTOM.getTranslationKey());
        assertEquals("gregtech.top.recipe_failure.low_power", RecipeFailureCode.LOW_POWER.getTranslationKey());
        assertNull(RecipeFailureCode.LOW_POWER.getDetailedTranslationKey());
        assertEquals("gregtech.top.recipe_failure.output_limit", RecipeFailureCode.OUTPUT_LIMIT.getTranslationKey());
        assertEquals("gregtech.top.recipe_failure.output_limit_detail",
                RecipeFailureCode.OUTPUT_LIMIT.getDetailedTranslationKey());
        assertEquals("gregtech.top.recipe_failure.low_temperature_amount",
                RecipeFailureCode.LOW_TEMPERATURE.getDetailedTranslationKey());
        assertEquals("gregtech.top.recipe_failure.low_heat_amount",
                RecipeFailureCode.LOW_HEAT.getDetailedTranslationKey());
        assertEquals(Arrays.asList("3", "2"), RecipeFailure.of(RecipeFailureCode.OUTPUT_LIMIT, 3, 2).getArgs());
    }
}
