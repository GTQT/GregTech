package gregtech.api.pattern.element;

import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StructureElementCapabilityTest {

    @Test
    void exhaustive64SubsetsPreserveCopyImmutabilityAndStripPlacement() {
        StructureElementCapability[] all = StructureElementCapability.values();
        int total = 1 << all.length;
        for (int mask = 0; mask < total; mask++) {
            EnumSet<StructureElementCapability> source = EnumSet.noneOf(StructureElementCapability.class);
            for (int bit = 0; bit < all.length; bit++) {
                if ((mask & (1 << bit)) != 0) {
                    source.add(all[bit]);
                }
            }
            Set<StructureElementCapability> copy = StructureElementCapability.copyOf(source);
            assertEquals(source, copy);
            if (!copy.isEmpty()) {
                assertThrows(UnsupportedOperationException.class, copy::clear);
            }
            Set<StructureElementCapability> noPlace = StructureElementCapability.withoutPlacement(source);
            assertFalse(noPlace.contains(StructureElementCapability.CREATIVE_PLACEMENT));
            assertFalse(noPlace.contains(StructureElementCapability.SURVIVAL_PLACEMENT));
            for (StructureElementCapability cap : source) {
                if (cap != StructureElementCapability.CREATIVE_PLACEMENT
                        && cap != StructureElementCapability.SURVIVAL_PLACEMENT) {
                    assertTrue(noPlace.contains(cap));
                }
            }
        }
    }

    @Test
    void standardAndSnapshotSafeMatchExpectedCapabilities() {
        Set<StructureElementCapability> std = StructureElementCapability.standard();
        assertEquals(5, std.size());
        assertFalse(std.contains(StructureElementCapability.SNAPSHOT_MATCH));
        Set<StructureElementCapability> safe = StructureElementCapability.snapshotSafe();
        assertEquals(6, safe.size());
        assertTrue(safe.contains(StructureElementCapability.SNAPSHOT_MATCH));
    }
}
