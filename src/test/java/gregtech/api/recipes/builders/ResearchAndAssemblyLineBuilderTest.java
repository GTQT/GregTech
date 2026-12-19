package gregtech.api.recipes.builders;

import gregtech.api.items.metaitem.MetaItem;
import gregtech.api.items.metaitem.StandardMetaItem;
import gregtech.api.items.metaitem.stats.IDataItem;
import gregtech.api.items.metaitem.stats.IItemBehaviour;
import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.RecipeMap;
import gregtech.api.recipes.properties.impl.ResearchProperty;
import gregtech.api.recipes.properties.impl.ResearchPropertyData;
import gregtech.api.util.EnumValidationResult;
import gregtech.common.ConfigHolder;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ResearchAndAssemblyLineBuilderTest {

    private static final class TestDataBehaviour implements IItemBehaviour, IDataItem {
        @Override
        public boolean requireDataBank() {
            return false;
        }
    }

    private static IModuleManager prevModules;
    private static boolean prevEnableResearch;
    private static ItemStack dataStack;

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
        prevEnableResearch = ConfigHolder.machines.enableResearch;
        StandardMetaItem meta = new StandardMetaItem();
        MetaItem<?>.MetaValueItem item = meta.addItem(1, "s3_research_data");
        item.addComponents(new TestDataBehaviour());
        dataStack = item.getStackForm(4);
    }

    @AfterEach
    void restoreConfig() {
        ConfigHolder.machines.enableResearch = prevEnableResearch;
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    @Test
    void scannerRecipeBuilderAppliesDefaultsOverridesAndNormalizesDataStackCount() {
        ConfigHolder.machines.enableResearch = true;
        RecipeMap<AssemblyLineRecipeBuilder> map = new RecipeMap<>(
                "s3_al_scan", new AssemblyLineRecipeBuilder(), r -> null, 2, 2, 2, 2);
        AssemblyLineRecipeBuilder b = map.recipeBuilder().duration(20).EUt(120)
                .scannerResearch(s -> s.researchStack(new ItemStack(Items.DIAMOND), false)
                        .dataStack(dataStack).researchId("custom_scan").duration(400));

        assertEquals(1, b.getRecipeEntries().size());
        AssemblyLineRecipeBuilder.ResearchRecipeEntry entry = b.getRecipeEntries().iterator().next();
        assertEquals("custom_scan", entry.getResearchId());
        assertFalse(entry.getIgnoreNBT());
        assertEquals(1, entry.getDataStack().getCount());
        assertEquals(400, entry.getDuration());
        assertEquals(ResearchRecipeBuilder.ScannerRecipeBuilder.DEFAULT_SCANNER_EUT, entry.getEUt());
        assertEquals(0, entry.getCWUt());
    }

    @Test
    void scannerAndStationBuildersRejectInvalidArguments() {
        ConfigHolder.machines.enableResearch = true;
        RecipeMap<AssemblyLineRecipeBuilder> map = new RecipeMap<>(
                "s3_al_bad", new AssemblyLineRecipeBuilder(), r -> null, 2, 2, 2, 2);
        assertThrows(IllegalArgumentException.class, () -> map.recipeBuilder().scannerResearch(s -> s));
        assertThrows(IllegalArgumentException.class, () -> map.recipeBuilder().scannerResearch(
                s -> s.researchStack(Blocks.STONE).dataStack(new ItemStack(Items.STICK))));
        assertThrows(IllegalArgumentException.class, () -> map.recipeBuilder().stationResearch(
                s -> s.researchStack(new ItemStack(Items.GOLD_INGOT)).dataStack(dataStack).CWUt(0)));
        assertThrows(IllegalArgumentException.class, () -> map.recipeBuilder().stationResearch(
                s -> s.researchStack(new ItemStack(Items.GOLD_INGOT)).dataStack(dataStack).CWUt(0, 10)));
        assertThrows(IllegalArgumentException.class, () -> map.recipeBuilder().stationResearch(
                s -> s.researchStack(new ItemStack(Items.GOLD_INGOT)).dataStack(dataStack).CWUt(10, 0)));
        assertThrows(IllegalArgumentException.class, () -> map.recipeBuilder().stationResearch(
                s -> s.researchStack(new ItemStack(Items.GOLD_INGOT)).dataStack(dataStack).CWUt(20, 10)));
        assertThrows(IllegalArgumentException.class, () -> map.recipeBuilder().stationResearch(
                s -> s.dataStack(dataStack).CWUt(1, 1)));
        AssemblyLineRecipeBuilder eq = map.recipeBuilder().duration(20).EUt(120)
                .stationResearch(s -> s.researchStack(new ItemStack(Items.GOLD_INGOT))
                        .dataStack(dataStack).CWUt(1, 1));
        assertEquals(1, eq.getRecipeEntries().iterator().next().getCWUt());
        assertEquals(1, eq.getRecipeEntries().iterator().next().getDuration());
    }

    @Test
    void stationRecipeBuilderComputesTotalCwuAndRespectsCustomOverrides() {
        ConfigHolder.machines.enableResearch = true;
        RecipeMap<AssemblyLineRecipeBuilder> map = new RecipeMap<>(
                "s3_al_station", new AssemblyLineRecipeBuilder(), r -> null, 2, 2, 2, 2);
        AssemblyLineRecipeBuilder b = map.recipeBuilder().duration(20).EUt(120)
                .stationResearch(s -> s.researchStack(new ItemStack(Items.EMERALD))
                        .dataStack(dataStack).CWUt(4).EUt(960));

        AssemblyLineRecipeBuilder.ResearchRecipeEntry entry = b.getRecipeEntries().iterator().next();
        assertEquals(4, entry.getCWUt());
        assertEquals(4 * ResearchRecipeBuilder.StationRecipeBuilder.DEFAULT_STATION_TOTAL_CWUT, entry.getDuration());
        assertEquals(960L, entry.getEUt());
        assertTrue(entry.getIgnoreNBT());

        AssemblyLineRecipeBuilder custom = map.recipeBuilder().duration(20).EUt(120)
                .stationResearch(s -> s.researchStack(new ItemStack(Items.EMERALD))
                        .dataStack(dataStack).CWUt(4, 100));
        AssemblyLineRecipeBuilder.ResearchRecipeEntry ce = custom.getRecipeEntries().iterator().next();
        assertEquals(100, ce.getDuration());
        assertEquals(ResearchRecipeBuilder.StationRecipeBuilder.DEFAULT_STATION_EUT, ce.getEUt());
    }

    @Test
    void researchWithoutRecipeAndConfigDisableAndCopyWorkProperly() {
        ConfigHolder.machines.enableResearch = true;
        RecipeMap<AssemblyLineRecipeBuilder> map = new RecipeMap<>(
                "s3_al_misc", new AssemblyLineRecipeBuilder(), r -> null, 2, 2, 2, 2);
        AssemblyLineRecipeBuilder b = map.recipeBuilder().duration(20).EUt(120)
                .researchWithoutRecipe("r1", dataStack);
        assertEquals(EnumValidationResult.VALID, b.copy().build().getType());

        Recipe built = b.build().getResult();
        ResearchPropertyData prop = built.getProperty(ResearchProperty.getInstance(), null);
        assertEquals("r1", prop.iterator().next().researchId());
        assertFalse(b.applyPropertyCT(ResearchProperty.KEY, "invalid"));

        b.researchWithoutRecipe("r2", dataStack);
        assertEquals(EnumValidationResult.INVALID, b.build().getType());

        ConfigHolder.machines.enableResearch = false;
        AssemblyLineRecipeBuilder disabled = map.recipeBuilder().duration(20).EUt(120)
                .researchWithoutRecipe("r3", dataStack);
        assertEquals(EnumValidationResult.VALID, disabled.build().getType());

        AssemblyLineRecipeBuilder.ResearchRecipeEntry sixArg = new AssemblyLineRecipeBuilder.ResearchRecipeEntry(
                "id6", new ItemStack(Items.STICK), dataStack, 10, 20L, 2);
        assertTrue(sixArg.getIgnoreNBT());
        assertEquals("id6", sixArg.getResearchId());
        assertEquals(Items.STICK, sixArg.getResearchStack().getItem());
        assertTrue(new AssemblyLineRecipeBuilder(built, map).getRecipeEntries().isEmpty());
    }

    @Test
    void researchStackOverloadsAcceptMetaItemsAndBlocks() {
        ConfigHolder.machines.enableResearch = true;
        RecipeMap<AssemblyLineRecipeBuilder> map = new RecipeMap<>(
                "s3_al_overloads", new AssemblyLineRecipeBuilder(), r -> null, 2, 2, 2, 2);
        StandardMetaItem meta = new StandardMetaItem();
        MetaItem<?>.MetaValueItem mv = meta.addItem(2, "s3_res_mv");
        AssemblyLineRecipeBuilder b = map.recipeBuilder().duration(20).EUt(120)
                .scannerResearch(s -> s.researchStack(mv).researchStack(mv, 2).researchStack(mv, 2, false)
                        .researchStack(Blocks.STONE, 2).researchStack(Blocks.STONE, 2, 1)
                        .researchStack(Blocks.STONE, 2, false).researchStack(Blocks.STONE, 2, 1, false)
                        .dataStack(dataStack));
        assertEquals(1, b.getRecipeEntries().size());
        assertEquals(ResearchRecipeBuilder.ScannerRecipeBuilder.DEFAULT_SCANNER_DURATION,
                b.getRecipeEntries().iterator().next().getDuration());
    }
}
