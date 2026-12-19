package gregtech.common.covers.filter;

import gregtech.api.GregTechAPI;
import gregtech.api.modules.IModuleManager;
import gregtech.api.mui.GTGuiTextures;
import gregtech.api.unification.OreDictUnifier;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.registry.IMaterialRegistryManager;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.api.util.oreglob.OreGlob;
import gregtech.common.covers.filter.oreglob.impl.OreGlobParser;
import gregtech.common.covers.filter.oreglob.impl.OreGlobParserTest;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.oredict.OreDictionary.OreRegisterEvent;

import com.cleanroommc.modularui.widget.Widget;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class OreDictionaryItemFilterTest {

    private static IModuleManager prevModules;
    private static Item noOreItem;
    private static Item singleOreItem;
    private static Item variantOreItem;

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
        OreGlob.setCompiler(OreGlobParserTest::compileWithStub);
        noOreItem = new Item().setRegistryName("gt_issue12_filter_test", "no_ore");
        singleOreItem = new Item().setRegistryName("gt_issue12_filter_test", "single_ore");
        variantOreItem = new Item().setHasSubtypes(true).setRegistryName("gt_issue12_filter_test", "variant_ore");
        MarkerMaterialRegistry prevMarkers = GregTechAPI.markerMaterialRegistry;
        IMaterialRegistryManager prevMaterials = GregTechAPI.materialManager;
        IMaterialRegistryManager stubMaterials = mock(IMaterialRegistryManager.class);
        when(stubMaterials.getRegistries()).thenReturn(Collections.emptyList());
        Material prevStone = null;
        boolean stoneSaved = false;
        if (GregTechAPI.markerMaterialRegistry == null) {
            GregTechAPI.markerMaterialRegistry = MarkerMaterialRegistry.getInstance();
        }
        GregTechAPI.materialManager = stubMaterials;
        try {
            prevStone = Materials.Stone;
            stoneSaved = true;
            if (Materials.Stone == null) {
                Materials.Stone = MarkerMaterials.Empty;
            }
            OreDictUnifier.onItemRegistration(new OreRegisterEvent("gtIssue12Alpha", new ItemStack(singleOreItem)));
            OreDictUnifier.onItemRegistration(new OreRegisterEvent("gtIssue12Beta", new ItemStack(variantOreItem, 1, 0)));
            OreDictUnifier.onItemRegistration(new OreRegisterEvent("gtIssue12Gamma", new ItemStack(variantOreItem, 1, 0)));
            OreDictUnifier.onItemRegistration(new OreRegisterEvent("gtIssue12Delta", new ItemStack(variantOreItem, 1, 1)));
        } finally {
            GregTechAPI.materialManager = prevMaterials;
            if (stoneSaved) {
                Materials.Stone = prevStone;
            }
            GregTechAPI.markerMaterialRegistry = prevMarkers;
        }
    }

    @AfterAll
    static void cleanup() {
        OreGlob.setCompiler((expr, ignoreCase) -> new OreGlobParser(expr, ignoreCase).compile());
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    @Test
    void emptyAndInvalidExpressionsFailAndValidLimitReturnsTransferSize() {
        OreDictionaryItemFilter filter = new OreDictionaryItemFilter(new ItemStack(Items.PAPER));
        ItemStack stack = new ItemStack(singleOreItem);

        assertEquals(IFilter.FilterType.ITEM, filter.getType());
        assertTrue(filter.showGlobalTransferLimitSlider());
        assertEquals(19, filter.getTransferLimit(stack, 19));
        assertEquals("", filter.getExpression());
        assertFalse(filter.matchesItemStack(stack));
        assertEquals("\u00a7e\\\u00a7r", filter.highlightRule("\\"));

        filter.getFilterReader().setExpression("gtIssue12* &");
        assertEquals("gtIssue12* &", filter.getExpression());
        assertFalse(filter.matchesItemStack(stack));
        assertFalse(filter.testItem(stack));
    }

    @Test
    void noOreDictItemMatchesNegatedExpressionAndCachesResult() {
        OreDictionaryItemFilter filter = new OreDictionaryItemFilter(new ItemStack(Items.PAPER));
        filter.getFilterReader().setExpression("!gtIssue12Alpha");
        ItemStack plain = new ItemStack(noOreItem);

        assertTrue(filter.matchesItemStack(plain));
        filter.getFilterReader().setExpression("gtIssue12Alpha");
        assertTrue(filter.matchesItemStack(plain));

        filter.clearCache();
        assertFalse(filter.matchesItemStack(plain));
        assertFalse(filter.matchItem(plain).isMatched());
        filter.setBlacklistFilter(true);
        assertTrue(filter.matchItem(plain).isMatched());
    }

    @Test
    void matchAllAndMatchAnyDistinguishMultiEntryVariants() {
        OreDictionaryItemFilter filter = new OreDictionaryItemFilter(new ItemStack(Items.PAPER));
        ItemStack meta0 = new ItemStack(variantOreItem, 1, 0);
        ItemStack meta1 = new ItemStack(variantOreItem, 1, 1);

        filter.getFilterReader().setExpression("gtIssue12Beta");
        filter.clearCache();
        assertFalse(filter.matchesItemStack(meta0));
        assertFalse(filter.matchesItemStack(meta1));

        filter.getFilterReader().setMatchAll(false);
        filter.clearCache();
        assertTrue(filter.matchesItemStack(meta0));
        assertFalse(filter.matchesItemStack(meta1));
        assertTrue(filter.matchItem(meta0).isMatched());
        assertEquals(variantOreItem, filter.matchItem(meta0).getItemStack().getItem());
    }

    @Test
    void readFromNbtClearsCacheForUpdatedExpressionCaseAndMatchAll() {
        OreDictionaryItemFilter filter = new OreDictionaryItemFilter(new ItemStack(Items.PAPER));
        ItemStack single = new ItemStack(singleOreItem);
        filter.getFilterReader().setExpression("gtIssue12Alpha");
        assertTrue(filter.matchesItemStack(single));
        assertTrue(filter.testItem(single));
        filter.getFilterReader().setExpression("gtIssue12Other");
        assertTrue(filter.matchesItemStack(single));

        NBTTagCompound caseTag = new NBTTagCompound();
        caseTag.setString("OreDictionaryFilter", "gtissue12alpha");
        caseTag.setBoolean("caseSensitive", true);
        filter.readFromNBT(caseTag);
        assertFalse(filter.matchesItemStack(single));
        assertFalse(filter.matchesItemStack(single));

        NBTTagCompound ciTag = new NBTTagCompound();
        ciTag.setBoolean("caseSensitive", false);
        filter.readFromNBT(ciTag);
        assertTrue(filter.matchesItemStack(single));

        NBTTagCompound multiTag = new NBTTagCompound();
        multiTag.setString("OreDictionaryFilter", "gtIssue12Beta");
        multiTag.setBoolean("matchAll", true);
        filter.readFromNBT(multiTag);
        assertFalse(filter.matchesItemStack(new ItemStack(variantOreItem, 1, 0)));
    }

    @Test
    void getStatusIconSelectsTextureForAllFourCompilationStates() {
        OreDictionaryItemFilter filter = new OreDictionaryItemFilter(new ItemStack(Items.PAPER));
        Widget<?> widget = new Widget<>();

        filter.getStatusIcon(widget);
        assertSame(GTGuiTextures.OREDICT_WAITING, widget.getBackground());

        filter.getFilterReader().setExpression("gtIssue12Alpha");
        filter.getStatusIcon(widget);
        assertSame(GTGuiTextures.OREDICT_SUCCESS, widget.getBackground());

        filter.getFilterReader().setExpression("!a!b");
        filter.getStatusIcon(widget);
        assertSame(GTGuiTextures.OREDICT_WARN, widget.getBackground());

        filter.getFilterReader().setExpression("a &");
        filter.getStatusIcon(widget);
        assertSame(GTGuiTextures.OREDICT_ERROR, widget.getBackground());
    }
}
