package gregtech.integration.chisel.recipes;

import gregtech.api.modules.IModuleManager;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChiselRecipeHelperTest {

    private static IModuleManager prevModules;

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    @Test
    void groupNameHelpersHandleSilverLightGrayAndRootLocale() {
        Locale prev = Locale.getDefault();
        try {
            Locale.setDefault(new Locale("tr", "TR"));
            assertEquals("bookshelfBIRCH", ChiselRecipeHelper.bookshelfGroupName("birch"));
            assertEquals("LightGray", ChiselRecipeHelper.dyeColorGroupSuffix(EnumDyeColor.SILVER));
            assertEquals("LightBlue", ChiselRecipeHelper.dyeColorGroupSuffix(EnumDyeColor.LIGHT_BLUE));
            assertEquals("lampLightGray", ChiselRecipeHelper.lampGroupName(EnumDyeColor.SILVER, false));
            assertEquals("lampBorderlessRed", ChiselRecipeHelper.lampGroupName(EnumDyeColor.RED, true));
        } finally {
            Locale.setDefault(prev);
        }
    }

    @Test
    void itemKeyAndDeduplicateStacksHandleEmptyNullAndUnregisteredItems() {
        ItemStack stone = new ItemStack(Blocks.STONE, 1, 0);
        ItemStack granite = new ItemStack(Blocks.STONE, 1, 1);
        ItemStack stoneDup = new ItemStack(Blocks.STONE, 64, 0);
        Item unregistered = new Item();
        ItemStack unregisteredStack = new ItemStack(unregistered, 1, 3);

        assertEquals("minecraft:stone@0", ChiselRecipeHelper.itemKey(stone));
        assertTrue(ChiselRecipeHelper.itemKey(unregisteredStack).endsWith("@3"));

        List<ItemStack> unique = ChiselRecipeHelper.deduplicateStacks(
                Arrays.asList(null, ItemStack.EMPTY, stone, granite, stoneDup, unregisteredStack));
        assertEquals(3, unique.size());
        assertEquals(0, unique.get(0).getMetadata());
        assertEquals(1, unique.get(1).getMetadata());
        assertEquals(3, unique.get(2).getMetadata());
    }

    @Test
    void autoChiselPairsExcludeSelfPairsAndDeduplicateAcrossGroups() {
        ItemStack stone = new ItemStack(Blocks.STONE, 1, 0);
        ItemStack granite = new ItemStack(Blocks.STONE, 1, 1);
        ItemStack stick = new ItemStack(Items.STICK, 1, 0);
        Set<String> registered = new HashSet<>();
        List<String> emitted = new ArrayList<>();

        ChiselRecipeHelper.forEachUniqueAutoChiselPair(
                Arrays.asList(stone, granite, stone.copy()), registered,
                (in, out) -> emitted.add(ChiselRecipeHelper.itemKey(in) + "->" + ChiselRecipeHelper.itemKey(out)));
        assertEquals(2, emitted.size());
        assertTrue(emitted.contains("minecraft:stone@0->minecraft:stone@1"));
        assertTrue(emitted.contains("minecraft:stone@1->minecraft:stone@0"));

        ChiselRecipeHelper.forEachUniqueAutoChiselPair(
                Arrays.asList(stone, granite, stick), registered,
                (in, out) -> emitted.add(ChiselRecipeHelper.itemKey(in) + "->" + ChiselRecipeHelper.itemKey(out)));
        assertEquals(6, emitted.size());
    }
}
