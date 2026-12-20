package gregtech.api.unification.material.info;

import net.minecraft.util.ResourceLocation;

import com.google.common.collect.HashBasedTable;
import com.google.common.collect.Table;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MaterialIconSetAndTypeTest {

    @Test
    void iconSetRegistersNormalizesNameAndRejectsDuplicateOrNullParent() {
        MaterialIconSet custom = new MaterialIconSet("UT_Custom_Set", MaterialIconSet.SHINY);
        try {
            assertEquals("ut_custom_set", custom.getName());
            assertEquals("ut_custom_set", custom.toString());
            assertSame(custom, MaterialIconSet.getByName("UT_CUSTOM_SET"));
            assertNull(MaterialIconSet.getByName("ut_missing_set"));
            assertSame(MaterialIconSet.SHINY, custom.parentIconset);
            assertTrue(custom.id >= 0);
            assertThrows(IllegalArgumentException.class, () -> new MaterialIconSet("ut_custom_set"));
            assertThrows(IllegalArgumentException.class, () -> new MaterialIconSet("ut_bad_root", null, false));
        } finally {
            MaterialIconSet.ICON_SETS.remove(custom.name);
        }
    }

    @Test
    void iconSetDefaultConstructorUsesDullParent() {
        MaterialIconSet child = new MaterialIconSet("ut_default_parent");
        try {
            assertSame(MaterialIconSet.DULL, child.parentIconset);
        } finally {
            MaterialIconSet.ICON_SETS.remove(child.name);
        }
    }

    @Test
    void iconPathResolverNormalizesNamesAndCachesNonClientPaths() {
        assertEquals("dust_tiny", MaterialIconPathResolver.normalizeIconTypeName("dustTiny"));
        assertEquals("tool_head_pickaxe", MaterialIconPathResolver.normalizeIconTypeName("toolHeadPickaxe"));
        Table<MaterialIconType, MaterialIconSet, ResourceLocation> cache = HashBasedTable.create();
        AtomicInteger checks = new AtomicInteger();
        ResourceLocation first = MaterialIconPathResolver.resolveIconsetPath(
                MaterialIconType.dust, MaterialIconSet.SHINY, cache,
                "textures/%s/%s.png", "items/%s/%s", false, rl -> {
                    checks.incrementAndGet();
                    return false;
                });
        ResourceLocation cached = MaterialIconPathResolver.resolveIconsetPath(
                MaterialIconType.dust, MaterialIconSet.SHINY, cache,
                "textures/%s/%s.png", "items/%s/%s", true, rl -> {
                    checks.incrementAndGet();
                    return false;
                });
        assertEquals(new ResourceLocation("gregtech", "items/shiny/dust"), first);
        assertSame(first, cached);
        assertEquals(0, checks.get());
    }

    @Test
    void iconPathResolverRecursesToParentUntilResourceExistsOrRoot() {
        Table<MaterialIconType, MaterialIconSet, ResourceLocation> cache = HashBasedTable.create();
        ResourceLocation hit = MaterialIconPathResolver.resolveIconsetPath(
                MaterialIconType.ingot, MaterialIconSet.BRIGHT, cache,
                "textures/%s/%s.png", "items/%s/%s", true,
                rl -> rl.getPath().contains("metallic"));
        assertEquals(new ResourceLocation("gregtech", "items/metallic/ingot"), hit);
        assertEquals(hit, cache.get(MaterialIconType.ingot, MaterialIconSet.SHINY));

        cache.clear();
        ResourceLocation root = MaterialIconPathResolver.resolveIconsetPath(
                MaterialIconType.ingot, MaterialIconSet.BRIGHT, cache,
                "textures/%s/%s.png", "items/%s/%s", true, rl -> false);
        assertEquals(new ResourceLocation("gregtech", "items/dull/ingot"), root);
    }

    @Test
    void iconTypeRegistersNormalizesRejectsDuplicateAndClearsCaches() {
        MaterialIconType custom = new MaterialIconType("utCustomIcon");
        try {
            assertEquals("ut_custom_icon", custom.name);
            assertEquals("ut_custom_icon", custom.toString());
            assertTrue(custom.id >= 0);
            assertThrows(IllegalArgumentException.class, () -> new MaterialIconType("utCustomIcon"));
            assertEquals(new ResourceLocation("gregtech", "blocks/material_sets/dull/ut_custom_icon"),
                    custom.getBlockTexturePath(MaterialIconSet.DULL));
            assertEquals(new ResourceLocation("gregtech", "material_sets/dull/ut_custom_icon"),
                    custom.getItemModelPath(MaterialIconSet.DULL));
            assertEquals(new ResourceLocation("gregtech", "block/material_sets/dull/ut_custom_icon"),
                    custom.getBlockModelPath(MaterialIconSet.DULL));
            MaterialIconType.clearCache();
        } finally {
            MaterialIconType.ICON_TYPES.remove(custom.name);
            MaterialIconType.clearCache();
        }
    }
}
