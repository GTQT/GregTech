package gregtech.api.recipes.crafting;

import gregtech.api.GTValues;
import gregtech.api.items.metaitem.MetaItem;
import gregtech.api.items.metaitem.StandardMetaItem;
import gregtech.api.modules.IModuleManager;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.ore.OrePrefix;
import gregtech.api.unification.stack.UnificationEntry;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ComponentTest {

    private static IModuleManager prevModules;
    private static MetaItem<?>.MetaValueItem metaVal;

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
        StandardMetaItem meta = new StandardMetaItem();
        meta.setRegistryName(new ResourceLocation("gt_issue13_s1_comp", "meta_item"));
        metaVal = meta.addItem(1, "comp_test_item");
        ForgeRegistries.ITEMS.register(meta);
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    @Test
    void builderConstructorsEntriesAndPrecedenceWork() {
        ItemStack stick = new ItemStack(Items.STICK);
        ItemStack coal = new ItemStack(Items.COAL);
        Component noFallback = new Component.Builder()
                .entry(1, stick)
                .entry(2, Blocks.STONE)
                .entry(3, Blocks.DIRT, 1)
                .entry(4, "ingotIron")
                .entry(4, coal)
                .entry(5, stick)
                .entry(5, "plankWood")
                .build();

        assertNull(noFallback.getIngredient(0));
        assertEquals(stick, noFallback.getIngredient(1));
        assertEquals(GTValues.W, ((ItemStack) noFallback.getIngredient(2)).getMetadata());
        assertEquals(1, ((ItemStack) noFallback.getIngredient(3)).getMetadata());
        assertEquals(coal, noFallback.getIngredient(4));
        assertEquals("plankWood", noFallback.getIngredient(5));

        Component itemFallback = new Component.Builder(stick).build();
        assertEquals(stick, itemFallback.getIngredient(9));
        Component blockFallback = new Component.Builder(Blocks.STONE).build();
        assertEquals(GTValues.W, ((ItemStack) blockFallback.getIngredient(9)).getMetadata());
        Component metaFallback = new Component.Builder(Blocks.DIRT, 1).build();
        assertEquals(1, ((ItemStack) metaFallback.getIngredient(9)).getMetadata());
        Component oreFallback = new Component.Builder("plateIron").build();
        assertEquals("plateIron", oreFallback.getIngredient(9));
    }

    @Test
    void builderSupportsMetaValueItemUnificationEntryAndOrePrefix() {
        UnificationEntry entry = new UnificationEntry(OrePrefix.ingot, MarkerMaterials.Empty);
        Component metaComp = new Component.Builder(metaVal).entry(0, metaVal).build();
        assertTrue(metaComp.getIngredient(0) instanceof ItemStack);
        assertTrue(metaComp.getIngredient(9) instanceof ItemStack);
        Component uniComp = new Component.Builder(entry).entry(0, entry).build();
        assertEquals(entry.toString(), uniComp.getIngredient(0));
        assertEquals(entry.toString(), uniComp.getIngredient(9));
        Component prefixComp = new Component.Builder(OrePrefix.ingot, MarkerMaterials.Empty)
                .entry(0, OrePrefix.ingot, MarkerMaterials.Empty).build();
        assertEquals(entry.toString(), prefixComp.getIngredient(0));
        assertEquals(entry.toString(), prefixComp.getIngredient(9));
    }

    @Test
    void updateIngredientsEvictsOppositeMapBothDirectionsAndValidatesFallback() {
        ItemStack stick = new ItemStack(Items.STICK);
        ItemStack coal = new ItemStack(Items.COAL);
        Component target = new Component.Builder("fallbackOld")
                .entry(1, stick)
                .entry(2, "oldOre")
                .build();
        Component patch = new Component.Builder("fallbackNew")
                .entry(1, "newOre")
                .entry(2, coal)
                .build();

        target.updateIngredients(patch);
        assertEquals("newOre", target.getIngredient(1));
        assertEquals(coal, target.getIngredient(2));
        assertEquals("fallbackOld", target.getIngredient(9));

        target.updateIngredients(patch, true);
        assertEquals("fallbackNew", target.getIngredient(9));

        Component nullFb = new Component.Builder().entry(3, stick).build();
        assertThrows(IllegalArgumentException.class, () -> target.updateIngredients(nullFb, true));
        assertTrue(target.getIngredient(3) instanceof ItemStack);
    }
}
