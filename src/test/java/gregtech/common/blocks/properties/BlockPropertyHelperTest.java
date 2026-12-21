package gregtech.common.blocks.properties;

import gregtech.api.unification.material.Material;
import gregtech.api.unification.ore.StoneType;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.AlphaChars;
import net.jqwik.api.constraints.StringLength;
import net.minecraft.util.ResourceLocation;

import com.google.common.base.Optional;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

class BlockPropertyHelperTest {

    private static Material stubMaterial(String modid, String name) {
        return new Material(new ResourceLocation(modid, name)) {};
    }

    @Test
    void decodeAndFormatMaterialNameHandleSeparatorsAndPlainNames() {
        assertEquals("gregtech__iron", BlockPropertyHelper.formatMaterialName("gregtech", "iron"));
        assertEquals("gtqtcore__naquadah_alloy",
                BlockPropertyHelper.formatMaterialName("gtqtcore", "naquadah_alloy"));

        assertEquals("gregtech:iron", BlockPropertyHelper.decodeMaterialName("gregtech__iron"));
        assertEquals("gregtech:iron__extra", BlockPropertyHelper.decodeMaterialName("gregtech__iron__extra"));
        assertEquals(":iron", BlockPropertyHelper.decodeMaterialName("__iron"));
        assertEquals("gregtech:", BlockPropertyHelper.decodeMaterialName("gregtech__"));
        assertEquals("plain_iron", BlockPropertyHelper.decodeMaterialName("plain_iron"));
        assertEquals("", BlockPropertyHelper.decodeMaterialName(""));
    }

    @Test
    void resolveMaterialValueReturnsAllowedCandidateOrFallback() {
        Material iron = stubMaterial("gregtech", "iron");
        Material copper = stubMaterial("gregtech", "copper");
        Material fallback = stubMaterial("gregtech", "null");
        List<Material> allowed = Collections.singletonList(iron);

        Optional<Material> matched = BlockPropertyHelper.resolveMaterialValue(iron, allowed, fallback);
        assertTrue(matched.isPresent());
        assertSame(iron, matched.get());

        Optional<Material> disallowed = BlockPropertyHelper.resolveMaterialValue(copper, allowed, fallback);
        assertTrue(disallowed.isPresent());
        assertSame(fallback, disallowed.get());

        Optional<Material> missing = BlockPropertyHelper.resolveMaterialValue(null, allowed, fallback);
        assertTrue(missing.isPresent());
        assertSame(fallback, missing.get());
    }

    @Test
    void resolveStoneTypeValueReturnsAllowedCandidateOrAbsent() {
        StoneType stone = mock(StoneType.class);
        StoneType basalt = mock(StoneType.class);
        StoneType marble = mock(StoneType.class);
        List<StoneType> allowed = Arrays.asList(stone, basalt);

        Optional<StoneType> matched = BlockPropertyHelper.resolveStoneTypeValue(basalt, allowed);
        assertTrue(matched.isPresent());
        assertSame(basalt, matched.get());

        assertFalse(BlockPropertyHelper.resolveStoneTypeValue(marble, allowed).isPresent());
        assertFalse(BlockPropertyHelper.resolveStoneTypeValue(null, allowed).isPresent());
    }

    @Property(tries = 120)
    void formattedModidAndNameAlwaysDecodeToResourceLocationKey(
            @ForAll @AlphaChars @StringLength(min = 1, max = 16) String modid,
            @ForAll @AlphaChars @StringLength(min = 1, max = 24) String name) {
        String encoded = BlockPropertyHelper.formatMaterialName(modid, name);
        String decoded = BlockPropertyHelper.decodeMaterialName(encoded);
        assertEquals(modid + "__" + name, encoded);
        assertEquals(modid + ":" + name, decoded);
        assertEquals(name, BlockPropertyHelper.decodeMaterialName(name));
    }
}
