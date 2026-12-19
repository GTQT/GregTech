package gregtech.api.metatileentity.multiblock;

import org.junit.jupiter.api.Test;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CleanroomTypeAndDummyTest {

    @Test
    void cleanroomTypeResolvesBuiltInsAndRejectsDuplicateName() {
        assertSame(CleanroomType.CLEANROOM, CleanroomType.getByName("cleanroom"));
        assertSame(CleanroomType.STERILE_CLEANROOM, CleanroomType.getByName("sterile_cleanroom"));
        assertSame(CleanroomType.ISO0, CleanroomType.getByName("cleanroom_iso_0"));
        assertNull(CleanroomType.getByName("nonexistent_cleanroom_type"));
        assertEquals("cleanroom", CleanroomType.CLEANROOM.getName());
        assertEquals("gregtech.recipe.cleanroom.display_name", CleanroomType.CLEANROOM.getTranslationKey());
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> new CleanroomType("cleanroom", "duplicate.key"));
        assertTrue(ex.getMessage().contains("cleanroom"));
    }

    @Test
    void dummyCleanroomForSpecificTypesChecksMembershipAndDefaults() {
        DummyCleanroom dummy = DummyCleanroom.createForTypes(Collections.singletonList(CleanroomType.CLEANROOM));

        assertTrue(dummy.isClean());
        assertTrue(dummy.drainEnergy(true));
        assertTrue(dummy.drainEnergy(false));
        assertEquals(0L, dummy.getEnergyInputPerSecond());
        assertEquals(0, dummy.getEnergyTier());
        assertEquals(Integer.MAX_VALUE, dummy.getPriority());
        assertTrue(dummy.checkCleanroomType(CleanroomType.CLEANROOM));
        assertFalse(dummy.checkCleanroomType(CleanroomType.STERILE_CLEANROOM));
        dummy.setCleanAmount(42);
        dummy.adjustCleanAmount(-10);
        assertTrue(dummy.isClean());
    }

    @Test
    void dummyCleanroomForAllTypesAllowsEveryType() {
        DummyCleanroom dummy = DummyCleanroom.createForAllTypes();

        assertTrue(dummy.checkCleanroomType(CleanroomType.CLEANROOM));
        assertTrue(dummy.checkCleanroomType(CleanroomType.STERILE_CLEANROOM));
        assertTrue(dummy.checkCleanroomType(CleanroomType.ISO3));
        assertTrue(dummy.checkCleanroomType(CleanroomType.ISO0));
        assertEquals(Integer.MAX_VALUE, dummy.getPriority());
    }

    @Test
    void cleanroomProviderDefaultPriorityIsZero() {
        ICleanroomProvider provider = new ICleanroomProvider() {
            @Override public boolean checkCleanroomType(CleanroomType type) { return false; }
            @Override public void setCleanAmount(int amount) {}
            @Override public void adjustCleanAmount(int amount) {}
            @Override public boolean isClean() { return false; }
            @Override public boolean drainEnergy(boolean simulate) { return false; }
            @Override public long getEnergyInputPerSecond() { return 0L; }
            @Override public int getEnergyTier() { return 0; }
        };

        assertEquals(0, provider.getPriority());
    }
}
