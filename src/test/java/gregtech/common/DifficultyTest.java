package gregtech.common;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DifficultyTest {

    @Test
    void constantsExposeExpectedLevelsAndDisplayNames() {
        assertEquals(3, Difficulty.values().length);
        assertEquals(0, Difficulty.EASY.getLevel());
        assertEquals("简单", Difficulty.EASY.getDisplayName());
        assertEquals(1, Difficulty.NORMAL.getLevel());
        assertEquals("普通", Difficulty.NORMAL.getDisplayName());
        assertEquals(2, Difficulty.HARD.getLevel());
        assertEquals("困难", Difficulty.HARD.getDisplayName());

        Set<Integer> levels = new HashSet<>();
        for (Difficulty difficulty : Difficulty.values()) {
            assertTrue(levels.add(difficulty.getLevel()));
            assertFalse(difficulty.getDisplayName().isEmpty());
        }
    }

    @Test
    void fromLevelResolvesAllKnownDifficultyLevels() {
        assertEquals(Difficulty.EASY, Difficulty.fromLevel(0));
        assertEquals(Difficulty.NORMAL, Difficulty.fromLevel(1));
        assertEquals(Difficulty.HARD, Difficulty.fromLevel(2));
        for (Difficulty difficulty : Difficulty.values()) {
            assertEquals(difficulty, Difficulty.fromLevel(difficulty.getLevel()));
        }
        assertEquals(Difficulty.EASY, Difficulty.fromLevel(-1));
        assertEquals(Difficulty.EASY, Difficulty.fromLevel(3));
        assertEquals(Difficulty.EASY, Difficulty.fromLevel(Integer.MIN_VALUE));
        assertEquals(Difficulty.EASY, Difficulty.fromLevel(Integer.MAX_VALUE));
    }

    @Property
    void fromLevelMatchesKnownOrDefaultsToEasy(@ForAll int level) {
        Difficulty actual = Difficulty.fromLevel(level);
        if (level == 0) {
            assertEquals(Difficulty.EASY, actual);
        } else if (level == 1) {
            assertEquals(Difficulty.NORMAL, actual);
        } else if (level == 2) {
            assertEquals(Difficulty.HARD, actual);
        } else {
            assertEquals(Difficulty.EASY, actual);
        }
    }
}
