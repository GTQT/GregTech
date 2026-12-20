package gregtech.api.pattern;

import gregtech.api.pattern.element.IStructureElement;
import gregtech.api.pattern.element.StructureElementCapability;
import gregtech.api.pattern.element.impl.ChainElement;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import org.mockito.Mockito;

import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

class StructureElementsChainPropertyTest {

    @Provide
    Arbitrary<List<Set<StructureElementCapability>>> capabilityLists() {
        return Arbitraries.of(StructureElementCapability.values())
                .set().ofMaxSize(StructureElementCapability.values().length)
                .list().ofMinSize(1).ofMaxSize(4);
    }

    @Provide
    Arbitrary<List<StructureIncrementalSupport>> supportLists() {
        return Arbitraries.of(StructureIncrementalSupport.values())
                .list().ofMinSize(1).ofMaxSize(4);
    }

    @Property(tries = 100)
    void chainIntersectsCapabilitiesAndTakesLatticeMinimumSupport(
            @ForAll("capabilityLists") List<Set<StructureElementCapability>> capLists,
            @ForAll("supportLists") List<StructureIncrementalSupport> supList) {
        int count = Math.min(capLists.size(), supList.size());
        IStructureElement<?>[] children = new IStructureElement<?>[count];
        Set<StructureElementCapability> expectedCaps = EnumSet.allOf(StructureElementCapability.class);
        StructureIncrementalSupport expectedSupport = StructureIncrementalSupport.TYPED_CONTRIBUTION;

        for (int i = 0; i < count; i++) {
            IStructureElement<?> child = Mockito.mock(IStructureElement.class);
            when(child.getCapabilities()).thenReturn(capLists.get(i));
            when(child.getIncrementalSupport()).thenReturn(supList.get(i));
            when(child.getDependencies()).thenReturn(Collections.emptySet());
            when(child.hasExplicitIncrementalContract()).thenReturn(true);
            children[i] = child;
            expectedCaps.retainAll(capLists.get(i));
            if (supList.get(i) == StructureIncrementalSupport.OPAQUE) {
                expectedSupport = StructureIncrementalSupport.OPAQUE;
            } else if (supList.get(i) == StructureIncrementalSupport.MATCH_ONLY
                    && expectedSupport != StructureIncrementalSupport.OPAQUE) {
                expectedSupport = StructureIncrementalSupport.MATCH_ONLY;
            }
        }

        ChainElement chain = new ChainElement(children);
        assertEquals(expectedCaps, chain.getCapabilities());
        assertEquals(expectedSupport, chain.getIncrementalSupport());
        assertTrue(chain.hasExplicitIncrementalContract());
    }
}
