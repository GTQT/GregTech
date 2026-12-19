package gregtech.api.recipes.chance;

import gregtech.api.recipes.chance.boost.ChanceBoostFunction;
import gregtech.api.recipes.chance.output.BoostableChanceOutput;
import gregtech.api.recipes.chance.output.ChancedOutput;
import gregtech.api.recipes.chance.output.ChancedOutputList;
import gregtech.api.recipes.chance.output.ChancedOutputLogic;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChancedOutputLogicTest {

    private static BoostableChanceOutput<String> boostable(String id, int chance, int boost) {
        return new BoostableChanceOutput<String>(id, chance, boost) {
            @Override
            public @NotNull ChancedOutput<String> copy() {
                return boostable(getIngredient(), getChance(), getChanceBoost());
            }
        };
    }

    private static ChancedOutput<String> plain(String id, int chance) {
        return new ChancedOutput<String>(id, chance) {
            @Override
            public @NotNull ChancedOutput<String> copy() {
                return plain(getIngredient(), getChance());
            }
        };
    }

    @Test
    void baseEntriesAndListAccessorsAndEmptyRoll() {
        BoostableChanceOutput<String> b = boostable("a", 2500, 500);
        assertEquals("a", b.getIngredient());
        assertEquals(2500, b.getChance());
        assertEquals(500, b.getChanceBoost());
        assertEquals("BoostableChanceOutput{ingredient=a, chance=2500, chanceBoost=500}", b.toString());

        ChancedOutputList<String, ChancedOutput<String>> empty = ChancedOutputList.empty();
        assertSame(ChancedOutputLogic.NONE, empty.getChancedOutputLogic());
        assertTrue(empty.getChancedEntries().isEmpty());
        assertNull(empty.roll(ChanceBoostFunction.OVERCLOCK, 1, 2));
        assertEquals("[]", empty.toString());
    }

    @Test
    void orAndXorNoneDeterministicOutcomes() {
        ChancedOutput<String> zero = plain("zero", 0);
        ChancedOutput<String> sure1 = plain("sure1", 10_000);
        ChancedOutput<String> sure2 = plain("sure2", 10_000);
        List<ChancedOutput<String>> mixed = Arrays.asList(zero, sure1, sure2);

        assertNull(ChancedOutputLogic.OR.roll(Collections.singletonList(zero), ChanceBoostFunction.NONE, 1, 1));
        List<ChancedOutput<String>> orRes = ChancedOutputLogic.OR.roll(mixed, ChanceBoostFunction.NONE, 1, 1);
        assertEquals(Arrays.asList(sure1, sure2), orRes);

        assertNull(ChancedOutputLogic.AND.roll(mixed, ChanceBoostFunction.NONE, 1, 1));
        List<ChancedOutput<String>> andEmpty = ChancedOutputLogic.AND.roll(
                Collections.emptyList(), ChanceBoostFunction.NONE, 1, 1);
        assertNotNull(andEmpty);
        assertTrue(andEmpty.isEmpty());
        assertEquals(Arrays.asList(sure1, sure2),
                ChancedOutputLogic.AND.roll(Arrays.asList(sure1, sure2), ChanceBoostFunction.NONE, 1, 1));

        assertNull(ChancedOutputLogic.XOR.roll(Collections.singletonList(zero), ChanceBoostFunction.NONE, 1, 1));
        assertEquals(Collections.singletonList(sure1),
                ChancedOutputLogic.XOR.roll(mixed, ChanceBoostFunction.NONE, 1, 1));

        assertNull(ChancedOutputLogic.NONE.roll(mixed, ChanceBoostFunction.NONE, 1, 1));
    }

    @Test
    void getChancePassesChanceAndMetadataStrings() {
        BoostableChanceOutput<String> b = boostable("b", 9000, 1000);
        ChancedOutput<String> p = plain("p", 9000);
        assertEquals(10_000, ChancedOutputLogic.getChance(b, ChanceBoostFunction.OVERCLOCK, 1, 2));
        assertEquals(9000, ChancedOutputLogic.getChance(p, ChanceBoostFunction.OVERCLOCK, 1, 2));

        assertEquals(10_000, ChancedOutputLogic.getMaxChancedValue());
        assertFalse(ChancedOutputLogic.passesChance(-1));
        assertFalse(ChancedOutputLogic.passesChance(0));
        assertTrue(ChancedOutputLogic.passesChance(10_000));
        boolean sawTrue = false;
        boolean sawFalse = false;
        for (int i = 0; i < 100 && !(sawTrue && sawFalse); i++) {
            boolean pass = ChancedOutputLogic.passesChance(5000);
            sawTrue |= pass;
            sawFalse |= !pass;
        }
        assertTrue(sawTrue && sawFalse);

        assertEquals("gregtech.chance_logic.or", ChancedOutputLogic.OR.getTranslationKey());
        assertEquals("gregtech.chance_logic.and", ChancedOutputLogic.AND.getTranslationKey());
        assertEquals("gregtech.chance_logic.xor", ChancedOutputLogic.XOR.getTranslationKey());
        assertEquals("gregtech.chance_logic.none", ChancedOutputLogic.NONE.getTranslationKey());
        assertEquals("ChancedOutputLogic{OR}", ChancedOutputLogic.OR.toString());
        assertEquals("ChancedOutputLogic{AND}", ChancedOutputLogic.AND.toString());
        assertEquals("ChancedOutputLogic{XOR}", ChancedOutputLogic.XOR.toString());
        assertEquals("ChancedOutputLogic{NONE}", ChancedOutputLogic.NONE.toString());
    }
}
