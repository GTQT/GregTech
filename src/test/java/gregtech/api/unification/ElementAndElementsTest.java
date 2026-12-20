package gregtech.api.unification;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ElementAndElementsTest {

    @Test
    void elementGettersExposeConstructorFieldsAndMassSum() {
        Element el = new Element(92, 146, 1.4e17, "Th", "Testium", "TsT", true);
        assertEquals("Testium", el.getName());
        assertEquals("TsT", el.getSymbol());
        assertEquals(92, el.getProtons());
        assertEquals(146, el.getNeutrons());
        assertEquals(238, el.getMass());
        assertEquals(1.4e17, el.getHalfLiveSeconds());
        assertEquals("Testium", el.toString());
        assertTrue(el.isIsotope);
        assertEquals("Th", el.decayTo);
    }

    @Test
    void lookupResolvesBuiltInElementsByNameSymbolAndFallback() {
        assertSame(Elements.Fe, Elements.getByName("Iron"));
        assertSame(Elements.Fe, Elements.getBySymbol("Fe"));
        assertSame(Elements.Fe, Elements.get("Fe"));
        assertSame(Elements.Fe, Elements.get("Iron"));
        assertNull(Elements.getByName(""));
        assertNull(Elements.getByName(null));
        assertNull(Elements.getBySymbol(""));
        assertNull(Elements.getBySymbol(null));
        assertNull(Elements.get(""));
        assertNull(Elements.get(null));
        assertNull(Elements.get("MissingElem"));
    }

    @Test
    void allElementsViewsAreUnmodifiableAndMatchArray() {
        List<Element> all = Elements.getAllElements();
        Element[] array = Elements.getAllElementsCT();
        assertFalse(all.isEmpty());
        assertEquals(all.size(), array.length);
        assertSame(all.get(0), array[0]);
        assertThrows(UnsupportedOperationException.class, () -> all.add(Elements.H));
    }

    @Test
    void addRejectsInvalidNameAndSymbolFormats() {
        assertThrows(IllegalArgumentException.class, () -> Elements.add(1, 1, null, "Xx"));
        assertThrows(IllegalArgumentException.class, () -> Elements.add(1, 1, "", "Xx"));
        assertThrows(IllegalArgumentException.class, () -> Elements.add(1, 1, "lowercase", "Xx"));
        assertThrows(IllegalArgumentException.class, () -> Elements.add(1, 1, "Bad_Name", "Xx"));
        assertThrows(IllegalArgumentException.class, () -> Elements.add(1, 1, "ValidName", null));
        assertThrows(IllegalArgumentException.class, () -> Elements.add(1, 1, "ValidName", ""));
    }

    @Test
    void addRegistersIsotopeAndCleansUpCleanly() {
        Element created = Elements.add(150, 200, "TestIsotope-350", "Ti-350", true);
        try {
            assertSame(created, Elements.getByName("TestIsotope-350"));
            assertSame(created, Elements.getBySymbol("Ti-350"));
            assertTrue(created.isIsotope);
            assertEquals(350, created.getMass());
        } finally {
            Elements.unregisterElement(created);
        }
        assertNull(Elements.getByName("TestIsotope-350"));
        assertNull(Elements.getBySymbol("Ti-350"));
    }

    @Test
    void overwritingByNamePreservesReassignedSymbolMapping() {
        Element first = Elements.add(160, 200, "OverwriteAlpha", "OaSym");
        Element other = Elements.add(161, 201, "OverwriteBeta", "OaSym");
        Element replacement = Elements.add(162, 202, "OverwriteAlpha", "OaNew");
        try {
            assertNotNull(other);
            assertSame(other, Elements.getBySymbol("OaSym"));
            assertSame(replacement, Elements.getByName("OverwriteAlpha"));
            assertSame(replacement, Elements.getBySymbol("OaNew"));
        } finally {
            Elements.unregisterElement(first);
            Elements.unregisterElement(other);
            Elements.unregisterElement(replacement);
        }
    }

    @Test
    void overwritingByNameRemovesOldUnreassignedSymbol() {
        Element first = Elements.add(170, 210, "ReplaceMe", "RmOld");
        Element replacement = Elements.add(171, 211, "ReplaceMe", "RmNew");
        try {
            assertNull(Elements.getBySymbol("RmOld"));
            assertSame(replacement, Elements.getBySymbol("RmNew"));
            assertSame(replacement, Elements.getByName("ReplaceMe"));
        } finally {
            Elements.unregisterElement(first);
            Elements.unregisterElement(replacement);
        }
    }
}
