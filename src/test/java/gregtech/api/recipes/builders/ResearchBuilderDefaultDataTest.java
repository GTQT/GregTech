package gregtech.api.recipes.builders;

import gregtech.api.items.metaitem.MetaItem;
import gregtech.api.items.metaitem.StandardMetaItem;
import gregtech.api.items.metaitem.stats.IDataItem;
import gregtech.api.items.metaitem.stats.IItemBehaviour;
import gregtech.api.metatileentity.multiblock.CleanroomType;
import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.RecipeMap;
import gregtech.api.recipes.properties.impl.CleanroomProperty;
import gregtech.api.recipes.properties.impl.ResearchProperty;
import gregtech.common.ConfigHolder;
import gregtech.common.items.MetaItems;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ResearchBuilderDefaultDataTest {

    private static final class TestDataBehaviour implements IItemBehaviour, IDataItem {
        @Override public boolean requireDataBank() { return false; }
    }

    private static IModuleManager prevModules;
    private static MetaItem<?>.MetaValueItem prevStick;
    private static MetaItem<?>.MetaValueItem prevOrb;
    private static boolean prevResearch;
    private static boolean prevCleanroom;

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
        prevStick = MetaItems.TOOL_DATA_STICK;
        prevOrb = MetaItems.TOOL_DATA_ORB;
        prevResearch = ConfigHolder.machines.enableResearch;
        prevCleanroom = ConfigHolder.machines.enableCleanroom;
        StandardMetaItem meta = new StandardMetaItem();
        MetaItem<?>.MetaValueItem stick = meta.addItem(1, "s1_default_stick");
        stick.addComponents(new TestDataBehaviour());
        MetaItem<?>.MetaValueItem orb = meta.addItem(2, "s1_default_orb");
        orb.addComponents(new TestDataBehaviour());
        MetaItems.TOOL_DATA_STICK = stick;
        MetaItems.TOOL_DATA_ORB = orb;
    }

    @AfterEach
    void restoreConfig() {
        ConfigHolder.machines.enableResearch = prevResearch;
        ConfigHolder.machines.enableCleanroom = prevCleanroom;
    }

    @AfterAll
    static void restore() {
        MetaItems.TOOL_DATA_STICK = prevStick;
        MetaItems.TOOL_DATA_ORB = prevOrb;
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    @Test
    void applyPropertyCTAndDefaultScannerAndStationDataItemsWork() {
        ConfigHolder.machines.enableResearch = true;
        ConfigHolder.machines.enableCleanroom = true;
        RecipeMap<AssemblyLineRecipeBuilder> map = new RecipeMap<>(
                "s1_al_defaults", new AssemblyLineRecipeBuilder(), r -> null, 2, 2, 2, 2);
        AssemblyLineRecipeBuilder b = map.recipeBuilder().duration(20).EUt(120);
        assertTrue(b.applyPropertyCT(ResearchProperty.KEY, new ItemStack(Items.DIAMOND)));
        assertTrue(b.applyPropertyCT(CleanroomProperty.KEY, CleanroomType.CLEANROOM));
        b.stationResearch(s -> s.researchStack(new ItemStack(Items.EMERALD)).CWUt(4));
        assertEquals(2, b.getRecipeEntries().size());
    }
}
