package gregtech.api.unification.material.registry;

import gregtech.api.GregTechAPI;
import gregtech.api.unification.material.MarkerMaterial;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mockito;

import java.util.Collection;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MaterialRegistryApiTest {

    @ParameterizedTest
    @CsvSource({
            "PRE, false",
            "OPEN, true",
            "CLOSED, true",
            "FROZEN, false"
    })
    void canModifyMaterialsMatchesPhaseContract(IMaterialRegistryManager.Phase phase, boolean expected) {
        IMaterialRegistryManager manager = Mockito.mock(IMaterialRegistryManager.class);
        Mockito.when(manager.getPhase()).thenReturn(phase);
        Mockito.when(manager.canModifyMaterials()).thenCallRealMethod();
        assertEquals(expected, manager.canModifyMaterials());
    }

    @Test
    void isolatedMarkerMaterialRegistryInsertsDeduplicatesAndReturnsUnmodifiableView() {
        MarkerMaterialRegistry isolated = new MarkerMaterialRegistry();
        MarkerMaterialRegistry prev = GregTechAPI.markerMaterialRegistry;
        GregTechAPI.markerMaterialRegistry = isolated;
        try {
            assertNull(isolated.getMarkerMaterial("ut_iso_marker"));
            MarkerMaterial first = MarkerMaterial.create("ut_iso_marker");
            MarkerMaterial second = MarkerMaterial.create("ut_iso_marker");
            assertSame(first, second);
            assertSame(first, isolated.getMarkerMaterial("ut_iso_marker"));
            Collection<MarkerMaterial> all = isolated.getAll();
            assertEquals(1, all.size());
            assertTrue(all.contains(first));
            assertThrows(UnsupportedOperationException.class, () -> all.add(first));
        } finally {
            GregTechAPI.markerMaterialRegistry = prev;
        }
    }

    @Test
    void markerMaterialRegistryGetInstanceReturnsSingleton() {
        MarkerMaterialRegistry first = MarkerMaterialRegistry.getInstance();
        MarkerMaterialRegistry second = MarkerMaterialRegistry.getInstance();
        assertNotNull(first);
        assertSame(first, second);
    }
}
