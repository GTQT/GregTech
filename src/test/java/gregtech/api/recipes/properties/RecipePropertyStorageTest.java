package gregtech.api.recipes.properties;

import gregtech.api.recipes.builders.SimpleRecipeBuilder;
import gregtech.api.recipes.properties.impl.DimensionProperty;
import gregtech.api.recipes.properties.impl.ImplosionExplosiveProperty;
import gregtech.api.recipes.properties.impl.ResearchProperty;
import gregtech.api.recipes.properties.impl.ResearchPropertyData;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RecipePropertyStorageTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void dimensionPropertyRoundTripsNbtAndIsolatesCopiedStorage() {
        DimensionProperty.DimensionPropertyList originalDims = new SimpleRecipeBuilder()
                .dimension(0, false).dimension(7, false)
                .dimension(-1, true).dimension(1, true)
                .getCompleteDimensionIDs();
        assertNotNull(originalDims);

        RecipePropertyStorageImpl saved = new RecipePropertyStorageImpl();
        assertTrue(saved.store(DimensionProperty.getInstance(), originalDims));
        RecipePropertyStorageImpl loaded = new RecipePropertyStorageImpl();
        loaded.deserializeNBT(saved.serializeNBT());
        RecipePropertyStorage copied = loaded.copy();
        assertEquals(1, copied.size());

        DimensionProperty.DimensionPropertyList loadedList = loaded.get(DimensionProperty.getInstance(), null);
        DimensionProperty.DimensionPropertyList copiedList = copied.get(DimensionProperty.getInstance(), null);
        assertNotNull(loadedList);
        assertNotNull(copiedList);
        assertEquals(Arrays.asList(0, 7), copiedList.whiteListDimensions);
        assertEquals(Arrays.asList(-1, 1), copiedList.blackListDimensions);
        assertTrue(copiedList.checkDimension(0));
        assertFalse(copiedList.checkDimension(-1));

        copiedList.add(42, false);
        copiedList.add(-99, true);
        assertEquals(Arrays.asList(0, 7), loadedList.whiteListDimensions);
        assertEquals(Arrays.asList(-1, 1), loadedList.blackListDimensions);
    }

    @Test
    void mutableExplosiveAndResearchPropertiesDeepCopyIndependently() {
        ItemStack explosive = new ItemStack(Items.GUNPOWDER, 4);
        ResearchPropertyData research = new ResearchPropertyData();
        research.add(new ResearchPropertyData.ResearchEntry("test_research", new ItemStack(Items.PAPER, 2)));

        RecipePropertyStorageImpl storage = new RecipePropertyStorageImpl();
        assertTrue(storage.store(ImplosionExplosiveProperty.getInstance(), explosive));
        assertTrue(storage.store(ResearchProperty.getInstance(), research));

        RecipePropertyStorage copied = storage.copy();
        ItemStack copiedExplosive = copied.get(ImplosionExplosiveProperty.getInstance(), ItemStack.EMPTY);
        ResearchPropertyData copiedResearch = copied.get(ResearchProperty.getInstance(), null);
        assertNotNull(copiedResearch);

        copiedExplosive.setCount(1);
        copiedResearch.iterator().next().dataItem().setCount(1);
        copiedResearch.add(new ResearchPropertyData.ResearchEntry("extra", new ItemStack(Items.STICK)));

        assertEquals(4, storage.get(ImplosionExplosiveProperty.getInstance(), ItemStack.EMPTY).getCount());
        int originalCount = 0;
        for (ResearchPropertyData.ResearchEntry entry : storage.get(ResearchProperty.getInstance(), research)) {
            originalCount++;
            assertEquals(2, entry.dataItem().getCount());
        }
        assertEquals(1, originalCount);
    }
}
