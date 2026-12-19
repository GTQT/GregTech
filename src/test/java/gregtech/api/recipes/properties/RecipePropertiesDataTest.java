package gregtech.api.recipes.properties;

import gregtech.api.GregTechAPI;
import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.properties.impl.DimensionProperty;
import gregtech.api.recipes.properties.impl.ResearchProperty;
import gregtech.api.recipes.properties.impl.ResearchPropertyData;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RecipePropertiesDataTest {

    private static IModuleManager previousModuleManager;

    @BeforeAll
    static void init() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager);
    }

    @Test
    void dimensionPropertyListAddSwapMergeCheckAndCopy() {
        DimensionProperty prop = DimensionProperty.getInstance();
        assertSame(prop, GregTechAPI.RECIPE_PROPERTIES.get(DimensionProperty.KEY));
        DimensionProperty.DimensionPropertyList list = new DimensionProperty.DimensionPropertyList();
        list.add(0, false);
        list.add(-1, true);
        list.add(0, true);
        assertFalse(list.checkDimension(0));
        assertFalse(list.checkDimension(-1));
        assertFalse(list.checkDimension(999));
        list.add(0, false);
        assertTrue(list.checkDimension(0));
        DimensionProperty.DimensionPropertyList extra = new DimensionProperty.DimensionPropertyList();
        extra.add(7, false);
        list.merge(extra);
        assertEquals(Arrays.asList(0, 7), list.whiteListDimensions);
        assertEquals(Collections.singletonList(-1), list.blackListDimensions);
        DimensionProperty.DimensionPropertyList roundTripped =
                (DimensionProperty.DimensionPropertyList) prop.deserialize(prop.serialize(list));
        assertEquals(Arrays.asList(0, 7), roundTripped.whiteListDimensions);
        assertEquals(Collections.singletonList(-1), roundTripped.blackListDimensions);
        DimensionProperty.DimensionPropertyList copied = prop.copyValue(list);
        assertNotSame(list, copied);
        copied.add(42, false);
        assertFalse(list.whiteListDimensions.contains(42));
    }

    @Test
    void researchPropertyAndEntryRoundTripAndDeepCopy() {
        ResearchProperty prop = ResearchProperty.getInstance();
        assertSame(prop, GregTechAPI.RECIPE_PROPERTIES.get(ResearchProperty.KEY));

        ResearchPropertyData.ResearchEntry entry =
                new ResearchPropertyData.ResearchEntry("s2_res_1", new ItemStack(Items.PAPER, 3));
        NBTTagCompound entryTag = entry.serializeNBT();
        ResearchPropertyData.ResearchEntry loadedEntry =
                ResearchPropertyData.ResearchEntry.deserializeFromNBT(entryTag);
        assertEquals("s2_res_1", loadedEntry.researchId());
        assertEquals(3, loadedEntry.dataItem().getCount());

        ResearchPropertyData data = new ResearchPropertyData();
        data.add(entry);
        ResearchPropertyData roundTripped = (ResearchPropertyData) prop.deserialize(prop.serialize(data));
        assertEquals("s2_res_1", roundTripped.iterator().next().researchId());

        ResearchPropertyData copied = prop.copyValue(data);
        copied.iterator().next().dataItem().setCount(1);
        assertEquals(3, data.iterator().next().dataItem().getCount());
    }
}
