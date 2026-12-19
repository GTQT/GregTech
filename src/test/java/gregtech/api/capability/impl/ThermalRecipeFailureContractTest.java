package gregtech.api.capability.impl;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ThermalRecipeFailureContractTest {

    private static final RecipeFailureCode[] CODES = {
            RecipeFailureCode.LOW_HEAT_FLUX,
            RecipeFailureCode.PIPE_THROTTLED,
            RecipeFailureCode.PIPE_TEMP_MISMATCH,
            RecipeFailureCode.THERMAL_DERATED,
            RecipeFailureCode.NO_WATER,
            RecipeFailureCode.LOW_PRESSURE,
            RecipeFailureCode.HIGH_PRESSURE,
            RecipeFailureCode.VACUUM_PUMPING,
            RecipeFailureCode.EXCESS_DEAD_VOLUME,
            RecipeFailureCode.PRESSURE_CONFLICT,
            RecipeFailureCode.NO_PRESSURE_CONTAINER,
            RecipeFailureCode.PRESSURE_LIMIT
    };
    private static final int[] DETAIL_COUNTS = { 2, 1, 2, 1, 0, 2, 2, 2, 1, 0, 0, 2 };

    @Test
    void appendedCodesHaveCachedZeroArgumentFailures() {
        for (int i = 0; i < CODES.length; i++) {
            RecipeFailureCode code = CODES[i];
            assertEquals(RecipeFailureCode.CUSTOM.ordinal() + 1 + i, code.ordinal());
            RecipeFailure failure = RecipeFailure.of(code);
            assertSame(failure, RecipeFailure.of(code));
            assertEquals(code, failure.getCode());
            assertEquals("gregtech.top.recipe_failure." + code.name().toLowerCase(Locale.ROOT),
                    failure.getTranslationKey());
            assertTrue(failure.getArgs().isEmpty());
            assertFalse(failure.toLegacyMessage().isEmpty());
        }
    }

    @Test
    void detailedFailuresPreserveArgumentsInOrder() {
        for (int i = 0; i < CODES.length; i++) {
            RecipeFailureCode code = CODES[i];
            int count = DETAIL_COUNTS[i];
            assertEquals(count, code.getDetailedArgCount());
            if (count == 0) {
                assertNull(code.getDetailedTranslationKey());
                continue;
            }
            RecipeFailure failure = count == 1 ? RecipeFailure.of(code, 125) : RecipeFailure.of(code, 125, 250);
            assertEquals(code, failure.getCode());
            assertEquals(code.getTranslationKey() + "_detail", failure.getTranslationKey());
            assertEquals(count == 1 ? Collections.singletonList("125") : Arrays.asList("125", "250"),
                    failure.getArgs());
            for (String arg : failure.getArgs()) {
                assertTrue(failure.toLegacyMessage().contains(arg));
            }
            assertThrows(UnsupportedOperationException.class, () -> failure.getArgs().add("500"));
        }
    }

    @Test
    void unsupportedDetailArgumentCountsAreRejected() {
        for (int i = 0; i < CODES.length; i++) {
            RecipeFailureCode code = CODES[i];
            if (DETAIL_COUNTS[i] != 1) {
                assertThrows(IllegalArgumentException.class, () -> RecipeFailure.of(code, 1));
            }
            if (DETAIL_COUNTS[i] != 2) {
                assertThrows(IllegalArgumentException.class, () -> RecipeFailure.of(code, 1, 2));
            }
            assertThrows(IllegalArgumentException.class, () -> RecipeFailure.of(code, 1, 2, 3));
        }
    }
}
