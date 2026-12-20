package gregtech.api.util.oreglob;

import gregtech.common.covers.filter.oreglob.impl.OreGlobParser;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.text.TextFormatting;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import org.junit.jupiter.api.BeforeAll;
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

class OreGlobApiTest {

    @BeforeAll
    static void init() {
        Bootstrap.register();
    }

    private static OreGlob prefixGlob(String prefix) {
        return new OreGlob() {
            @Override
            public <V extends OreGlobTextBuilder> V visualize(V visualizer) {
                visualizer.getStringBuilder().append("prefix:").append(prefix);
                visualizer.newLine(1);
                visualizer.getStringBuilder().append("end");
                return visualizer;
            }

            @Override
            public boolean matches(String input) {
                return input.startsWith(prefix);
            }
        };
    }

    @Test
    void compileDelegatesToInstalledCompilerAndRestoresParser() {
        OreGlobCompiler custom = (expr, ignoreCase) -> new OreGlobCompileResult(prefixGlob(expr),
                Collections.singletonList(new OreGlobCompileResult.Report("warn", false)));
        try {
            OreGlob.setCompiler(custom);
            OreGlobCompileResult res = OreGlob.compile("ingot", false);
            assertFalse(res.hasError());
            assertTrue(res.getInstance().matches("ingotIron"));
            assertFalse(res.getInstance().matches("dustIron"));
        } finally {
            OreGlob.setCompiler((expr, ignoreCase) -> new OreGlobParser(expr, ignoreCase).compile());
        }
    }

    @Test
    void matchingAndVisualizationCoverEmptyAndFormattedModes() {
        OreGlob glob = prefixGlob("");
        assertTrue(glob.matchesAny(Collections.emptyList(), true));
        assertFalse(glob.matchesAny(Collections.emptyList(), false));
        assertTrue(glob.matchesAll(Collections.emptyList(), true));
        assertTrue(glob.matchesAll(Collections.emptyList(), false));
        OreGlob ingot = prefixGlob("ingot");
        assertFalse(ingot.matchesAny(Collections.emptyList(), true));
        assertFalse(ingot.matchesAll(Collections.emptyList(), true));
        assertFalse(ingot.matchesAny(Arrays.asList("dust", "plate"), false));
        assertTrue(ingot.matchesAny(Arrays.asList("dust", "ingotGold"), false));
        assertFalse(ingot.matchesAll(Arrays.asList("ingotIron", "dust"), false));
        assertTrue(ingot.matchesAll(Arrays.asList("ingotIron", "ingotGold"), false));
        ItemStack iron = new ItemStack(Items.IRON_INGOT);
        assertTrue(glob.matchesAny(iron) && glob.matchesAll(iron));
        assertFalse(ingot.matchesAny(iron) || ingot.matchesAll(iron));
        assertEquals(Arrays.asList("prefix:ingot", "  end"), ingot.toFormattedString());
        assertEquals(Arrays.asList("prefix:ingot", "\tend"), ingot.toFormattedString("\t"));
        assertEquals("prefix:ingot\n  end", ingot.toString());
        assertNull(OreGlobTextFormatting.NO_FORMATTING.getFormat(VisualizationHint.TEXT));
        assertEquals(TextFormatting.GRAY, OreGlobTextFormatting.DEFAULT_FORMATTING.getFormat(VisualizationHint.LABEL));
        assertEquals(TextFormatting.WHITE, OreGlobTextFormatting.DEFAULT_FORMATTING.getFormat(VisualizationHint.NODE));
        assertEquals(TextFormatting.YELLOW, OreGlobTextFormatting.DEFAULT_FORMATTING.getFormat(VisualizationHint.VALUE));
        assertEquals(TextFormatting.GOLD, OreGlobTextFormatting.DEFAULT_FORMATTING.getFormat(VisualizationHint.LOGIC));
        assertEquals(TextFormatting.RED, OreGlobTextFormatting.DEFAULT_FORMATTING.getFormat(VisualizationHint.NOT));
        assertEquals(TextFormatting.RED, OreGlobTextFormatting.DEFAULT_FORMATTING.getFormat(VisualizationHint.ERROR));
    }

    @Test
    void compileResultSortsReportsAndFormatsMessages() {
        OreGlobCompileResult.Report warnPos = new OreGlobCompileResult.Report("w1", false, 4, 2);
        OreGlobCompileResult.Report errNoPos = new OreGlobCompileResult.Report("e1", true);
        OreGlobCompileResult.Report warnNoPos = new OreGlobCompileResult.Report("w0", false);
        OreGlob glob = prefixGlob("a");
        OreGlobCompileResult res = new OreGlobCompileResult(glob, Arrays.asList(warnPos, warnNoPos, errNoPos));
        assertSame(glob, res.getInstance());
        assertTrue(res.hasError());
        List<OreGlobCompileResult.Report> sorted = Arrays.asList(res.getReports());
        assertEquals("[!] e1", sorted.get(0).toString());
        assertEquals("[?] w0", sorted.get(1).toString());
        assertEquals("[?] [5] w1", sorted.get(2).toString());
        assertEquals("[?] [1] m", new OreGlobCompileResult.Report("m", false, 0, 1).toString());
        assertEquals("w1", sorted.get(2).getMessage());
        assertEquals(4, sorted.get(2).getStart());
        assertEquals(2, sorted.get(2).getLength());
        OreGlobTextBuilder tb = new OreGlobTextBuilder(OreGlobTextFormatting.NO_FORMATTING);
        assertNotNull(tb.getFormatting());
    }

    @Property
    void reportCompareToIsAntisymmetric(@ForAll boolean e1, @ForAll boolean e2,
                                        @ForAll int s1, @ForAll int s2) {
        OreGlobCompileResult.Report a = new OreGlobCompileResult.Report("a", e1, s1, 0);
        OreGlobCompileResult.Report b = new OreGlobCompileResult.Report("b", e2, s2, 0);
        assertEquals(0, Integer.signum(a.compareTo(b)) + Integer.signum(b.compareTo(a)));
    }
}
