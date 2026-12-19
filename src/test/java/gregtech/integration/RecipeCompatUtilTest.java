package gregtech.integration;

import gregtech.api.items.metaitem.StandardMetaItem;
import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.RecipeMap;
import gregtech.api.recipes.builders.SimpleRecipeBuilder;
import gregtech.api.unification.material.Material;
import gregtech.integration.RecipeCompatUtil.TweakerType;
import gregtech.modules.GregTechModules;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RecipeCompatUtilTest {

    private static IModuleManager prevModules;
    private static Fluid fluid;
    private static ItemStack gtMeta;
    private static ItemStack customMeta;

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
        fluid = RecipeUnitTestFixtures.testFluid("s1_compat_fluid");
        StandardMetaItem m1 = new StandardMetaItem();
        m1.setRegistryName(new ResourceLocation("gregtech", "s1_compat_meta_gt"));
        gtMeta = m1.addItem(1, "test_gt_item").getStackForm();
        ForgeRegistries.ITEMS.register(m1);

        StandardMetaItem m2 = new StandardMetaItem();
        m2.setRegistryName(new ResourceLocation("gt_issue13_s1_compat", "meta_custom"));
        customMeta = m2.addItem(1, "test_custom_item").getStackForm();
        ForgeRegistries.ITEMS.register(m2);
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    @Test
    void firstOutputStringMetaItemIdAndRlPrefixCoverStandardBranches() {
        ItemStack stick = new ItemStack(Items.STICK, 3);
        Recipe itemRec = RecipeUnitTestFixtures.recipeWithStacks(
                Collections.emptyList(), Collections.emptyList(),
                Collections.singletonList(stick), Collections.emptyList());
        assertEquals(stick.getDisplayName() + " * 3", RecipeCompatUtil.getFirstOutputString(itemRec));

        FluidStack fs = new FluidStack(fluid, 250);
        Recipe fluidRec = RecipeUnitTestFixtures.recipeWithStacks(
                Collections.emptyList(), Collections.emptyList(),
                Collections.emptyList(), Collections.singletonList(fs));
        assertEquals(fs.getLocalizedName() + " * 250", RecipeCompatUtil.getFirstOutputString(fluidRec));
        assertEquals("", RecipeCompatUtil.getFirstOutputString(RecipeUnitTestFixtures.recipe(10, 8)));

        assertEquals("test_gt_item", RecipeCompatUtil.getMetaItemId(gtMeta));
        assertEquals("gt_issue13_s1_compat:test_custom_item", RecipeCompatUtil.getMetaItemId(customMeta));
        assertNull(RecipeCompatUtil.getMetaItemId(new ItemStack(customMeta.getItem(), 1, 999)));
        assertNull(RecipeCompatUtil.getMetaItemId(new ItemStack(Items.STICK)));
        assertNull(RecipeCompatUtil.getMetaItemId(new ItemStack(Blocks.STONE)));

        Material gtMat = mock(Material.class);
        when(gtMat.getModid()).thenReturn("gregtech");
        Material extMat = mock(Material.class);
        when(extMat.getModid()).thenReturn("mymod");
        assertEquals("", RecipeCompatUtil.getRLPrefix(gtMat));
        assertEquals("mymod:", RecipeCompatUtil.getRLPrefix(extMat));
    }

    @Test
    void tweakerHelpersReflectModuleStateAndNoneRemoveLineIsNull() {
        IModuleManager mm = gregtech.api.GregTechAPI.moduleManager;
        when(mm.isModuleEnabled(GregTechModules.MODULE_GRS)).thenReturn(false);
        assertEquals(TweakerType.NONE, RecipeCompatUtil.getPriorityTweaker());
        assertFalse(RecipeCompatUtil.isTweakerLoaded());
        assertEquals("", RecipeCompatUtil.getTweakerName());
        assertNull(RecipeCompatUtil.getRecipeRemoveLine(
                new RecipeMap<>("s1_compat_map", new SimpleRecipeBuilder(), r -> null, 1, 1, 0, 0),
                RecipeUnitTestFixtures.recipe(10, 8)));

        when(mm.isModuleEnabled(GregTechModules.MODULE_GRS)).thenReturn(true);
        try {
            assertEquals(TweakerType.GROOVYSCRIPT, RecipeCompatUtil.getPriorityTweaker());
            assertTrue(RecipeCompatUtil.isTweakerLoaded());
            assertEquals("GroovyScript", RecipeCompatUtil.getTweakerName());
        } finally {
            when(mm.isModuleEnabled(GregTechModules.MODULE_GRS)).thenReturn(false);
        }
    }
}
