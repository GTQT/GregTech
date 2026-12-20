package gregtech.api.pattern;

import gregtech.api.metatileentity.multiblock.MultiblockWorldData;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.StructureGuardTestSupport;
import gregtech.testutil.StructureGuardTestSupport.TestController;
import gregtech.testutil.StructureGuardTestSupport.TestWorld;

import net.minecraft.util.math.BlockPos;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class StructureExternalDependenciesExtraTest {

    @Test
    void standardKeysAndFactoriesHandleNullAndRealController() {
        assertNullOrRealSnapshots(null);
        assertEquals(StructureExternalDependencies.CONTROLLER_MODE, StructureExternalDependencies.controllerMode().getExternalKey());
        assertEquals(StructureExternalDependencies.CHANNEL_VALUES, StructureExternalDependencies.channelValues().getExternalKey());
        assertEquals(StructureExternalDependencies.CONFIGURATION, StructureExternalDependencies.configuration().getExternalKey());
        assertEquals(StructureExternalDependencies.UPGRADES, StructureExternalDependencies.upgrades().getExternalKey());
        TestWorld world = StructureGuardTestSupport.createWorld();
        try {
            assertNullOrRealSnapshots(StructureGuardTestSupport.placeTwoBlockController(world, BlockPos.ORIGIN));
        } finally {
            MultiblockWorldData.remove(world);
        }
    }

    private static void assertNullOrRealSnapshots(TestController controller) {
        assertEquals(StructureExternalDependencies.ControllerModeSnapshot.empty(),
                StructureExternalDependencies.CONTROLLER_MODE.snapshot(controller));
        assertEquals(StructureExternalDependencies.VersionedSnapshot.empty(),
                StructureExternalDependencies.CHANNEL_VALUES.snapshot(controller));
        assertEquals(StructureExternalDependencies.VersionedSnapshot.empty(),
                StructureExternalDependencies.UPGRADES.snapshot(controller));
        if (controller == null) {
            assertEquals(StructureExternalDependencies.VersionedSnapshot.empty(),
                    StructureExternalDependencies.CONFIGURATION.snapshot(null));
        } else {
            assertNotEquals(StructureExternalDependencies.VersionedSnapshot.empty(),
                    StructureExternalDependencies.CONFIGURATION.snapshot(controller));
        }
    }

    @Test
    void controllerModeSnapshotNormalizesPosAndChecksAllFields() {
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos(1, 2, 3);
        StructureExternalDependencies.ControllerModeSnapshot s1 =
                new StructureExternalDependencies.ControllerModeSnapshot(cursor, true, false, 7L);
        cursor.setPos(9, 9, 9);
        StructureExternalDependencies.ControllerModeSnapshot s1Copy =
                new StructureExternalDependencies.ControllerModeSnapshot(new BlockPos(1, 2, 3), true, false, 7L);

        assertEquals(s1, s1);
        assertEquals(s1, s1Copy);
        assertEquals(s1.hashCode(), s1Copy.hashCode());
        assertNotEquals(s1, "other");
        assertNotEquals(s1, new StructureExternalDependencies.ControllerModeSnapshot(
                new BlockPos(1, 2, 3), false, false, 7L));
        assertNotEquals(s1, new StructureExternalDependencies.ControllerModeSnapshot(
                new BlockPos(1, 2, 3), true, true, 7L));
        assertNotEquals(s1, new StructureExternalDependencies.ControllerModeSnapshot(
                new BlockPos(1, 2, 3), true, false, 8L));
        assertNotEquals(s1, new StructureExternalDependencies.ControllerModeSnapshot(
                new BlockPos(4, 5, 6), true, false, 7L));
        assertTrue(s1.toString().contains("generation=7"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void versionedSnapshotNormalizesContainersAndFreezesPositions() {
        assertNull(StructureExternalDependencies.VersionedSnapshot.normalize(null));
        assertEquals("scalar", StructureExternalDependencies.VersionedSnapshot.normalize("scalar"));

        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos(1, 2, 3);
        Map<Object, Object> rawMap = new LinkedHashMap<>();
        rawMap.put("pos", cursor);
        Set<Object> rawSet = new LinkedHashSet<>(Collections.singletonList(cursor));
        List<Object> rawList = new ArrayList<>(Collections.singletonList(cursor));
        Object[] rawArr = {cursor, new int[]{4, 5}};
        Map<Object, Object> normMap = (Map<Object, Object>) StructureExternalDependencies.VersionedSnapshot.normalize(rawMap);
        Set<Object> normSet = (Set<Object>) StructureExternalDependencies.VersionedSnapshot.normalize(rawSet);
        List<Object> normList = (List<Object>) StructureExternalDependencies.VersionedSnapshot.normalize(rawList);
        List<Object> normArr = (List<Object>) StructureExternalDependencies.VersionedSnapshot.normalize(rawArr);
        cursor.setPos(9, 9, 9);
        assertEquals(new BlockPos(1, 2, 3), normMap.get("pos"));
        assertTrue(normSet.contains(new BlockPos(1, 2, 3)));
        assertEquals(Collections.singletonList(new BlockPos(1, 2, 3)), normList);
        assertEquals(Arrays.asList(new BlockPos(1, 2, 3), Arrays.asList(4, 5)), normArr);
        assertThrows(UnsupportedOperationException.class, normMap::clear);
        assertThrows(UnsupportedOperationException.class, normSet::clear);
        assertThrows(UnsupportedOperationException.class, normList::clear);
        assertThrows(UnsupportedOperationException.class, normArr::clear);
    }

    @Test
    void versionedSnapshotRejectsCyclesAndImplementsEqualsHashCodeToString() {
        List<Object> cycleList = new ArrayList<>();
        cycleList.add(cycleList);
        assertThrows(IllegalArgumentException.class,
                () -> StructureExternalDependencies.VersionedSnapshot.of(1L, cycleList));
        Map<Object, Object> cycleMap = new LinkedHashMap<>();
        cycleMap.put("self", cycleMap);
        assertThrows(IllegalArgumentException.class,
                () -> StructureExternalDependencies.VersionedSnapshot.of(1L, cycleMap));
        Object[] cycleArr = new Object[1];
        cycleArr[0] = cycleArr;
        assertThrows(IllegalArgumentException.class,
                () -> StructureExternalDependencies.VersionedSnapshot.of(1L, cycleArr));

        StructureExternalDependencies.VersionedSnapshot v1 =
                StructureExternalDependencies.VersionedSnapshot.of(3L, "val");
        StructureExternalDependencies.VersionedSnapshot v1Copy =
                StructureExternalDependencies.VersionedSnapshot.of(3L, "val");
        assertEquals(v1, v1);
        assertEquals(v1, v1Copy);
        assertEquals(v1.hashCode(), v1Copy.hashCode());
        assertNotEquals(v1, "other");
        assertNotEquals(v1, StructureExternalDependencies.VersionedSnapshot.of(4L, "val"));
        assertNotEquals(v1, StructureExternalDependencies.VersionedSnapshot.of(3L, "diff"));
        assertNotNull(v1.toString());
        assertTrue(v1.toString().contains("generation=3, value=val"));
    }
}
