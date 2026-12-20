package gregtech.api.unification.stack;

import gregtech.api.modules.IModuleManager;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.ore.OrePrefix;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.util.ResourceLocation;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MaterialStackAndRecyclingDataTest {

    private static IModuleManager prevModules;

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
    }

    @AfterAll
    static void cleanup() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    private static Material mat(String name, String formula) {
        Material m = new Material(new ResourceLocation("test", name)) {};
        m.setFormula(formula, false);
        return m;
    }

    @Test
    void materialStackCopyEqualsAndHashCodeIncludeAmount() {
        Material iron = mat("ms_iron", "Fe");
        MaterialStack s1 = new MaterialStack(iron, 2);
        MaterialStack s2 = s1.copy();
        MaterialStack s3 = s1.copy(5);
        assertEquals(s1, s2);
        assertEquals(s1.hashCode(), s2.hashCode());
        assertNotEquals(s1, s3);
        assertNotEquals(s1.hashCode(), s3.hashCode());
        assertNotEquals(s1, null);
        assertNotEquals(s1, "str");
        assertTrue(s1.toString().contains("ms_iron"));
    }

    @Test
    void materialStackToFormattedHandlesNullEmptySingleAndSubscripts() {
        Material nullFormula = mat("ms_null", null);
        Material emptyFormula = mat("ms_empty", "");
        Material iron = mat("ms_fe", "Fe");
        assertEquals("?", new MaterialStack(nullFormula, 1).toFormatted());
        assertEquals("?₃", new MaterialStack(emptyFormula, 3).toFormatted());
        assertEquals("Fe", new MaterialStack(iron, 1).toFormatted());
        assertEquals("Fe₂", new MaterialStack(iron, 2).toFormatted());
        Material compound = new Material(new ResourceLocation("test", "ms_cmp")) {};
        compound.setComponents(new MaterialStack(iron, 1), new MaterialStack(emptyFormula, 1));
        compound.setFormula("FeO", false);
        assertEquals("(FeO)₂", new MaterialStack(compound, 2).toFormatted());
    }

    @Test
    void recyclingDataExposesUnmodifiableViewAndValueEquality() {
        MaterialStack fe = new MaterialStack(mat("rd_fe", "Fe"), 1);
        RecyclingData d1 = new RecyclingData(fe);
        RecyclingData d2 = new RecyclingData(Collections.singletonList(fe));
        assertEquals(d1, d2);
        assertEquals(d1.hashCode(), d2.hashCode());
        assertNotEquals(d1, "other");
        List<MaterialStack> view = d1.getMaterials();
        assertEquals(1, view.size());
        assertThrows(UnsupportedOperationException.class, () -> view.add(fe));
        assertTrue(d1.toString().contains("RecyclingData"));
    }

    @Test
    void unificationEntryHandlesNullableMaterialAndValueEquality() {
        Material iron = mat("ue_iron", "Fe");
        UnificationEntry withMat = new UnificationEntry(OrePrefix.ingot, iron);
        UnificationEntry same = new UnificationEntry(OrePrefix.ingot, iron);
        UnificationEntry noMat = new UnificationEntry(OrePrefix.stone);
        assertEquals(withMat, same);
        assertEquals(withMat.hashCode(), same.hashCode());
        assertNotEquals(withMat, noMat);
        assertNotEquals(withMat, new UnificationEntry(OrePrefix.dust, iron));
        assertNotEquals(withMat, null);
        assertEquals("ingotUeIron", withMat.toString());
        assertEquals("stone", noMat.toString());
        assertEquals(OrePrefix.stone.hashCode() * 31, noMat.hashCode());
    }
}
