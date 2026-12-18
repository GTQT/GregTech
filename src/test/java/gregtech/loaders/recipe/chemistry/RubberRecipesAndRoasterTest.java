package gregtech.loaders.recipe.chemistry;

import gregtech.api.GTValues;
import gregtech.api.GregTechAPI;
import gregtech.api.items.metaitem.MetaItem;
import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.GTRecipeHandler;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.RecipeMaps;
import gregtech.api.unification.OreDictUnifier;
import gregtech.api.unification.material.MarkerMaterial;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.registry.IMaterialRegistryManager;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.api.unification.material.registry.MaterialRegistry;
import gregtech.api.unification.ore.OrePrefix;
import gregtech.common.items.MetaItems;
import gregtech.loaders.recipe.MachineRecipeLoader;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.oredict.OreDictionary;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

class RubberRecipesAndRoasterTest {
    private static final int[] OUTPUT_COUNTS = { 4, 4, 8, 16, 16, 1 };
    private static OrePrefix[] outputPrefixes;
    private static IModuleManager prevModuleManager;
    private static MarkerMaterialRegistry prevMarkerRegistry;
    private static IMaterialRegistryManager prevMaterialManager;
    private static Material[] prevMaterials;
    private static MetaItem<?>.MetaValueItem[] prevShapes, testShapes;
    private static int nextMeta = 100;

    @BeforeAll
    static void initFixtures() {
        prevModuleManager = RecipeUnitTestFixtures.initHeadless();
        prevMarkerRegistry = GregTechAPI.markerMaterialRegistry;
        if (GregTechAPI.markerMaterialRegistry == null) GregTechAPI.markerMaterialRegistry = MarkerMaterialRegistry.getInstance();
        prevMaterialManager = GregTechAPI.materialManager;
        IMaterialRegistryManager mockManager = Mockito.mock(IMaterialRegistryManager.class);
        Mockito.when(mockManager.getRegistries()).thenReturn(Collections.singletonList(Mockito.mock(MaterialRegistry.class)));
        GregTechAPI.materialManager = mockManager;
        prevMaterials = new Material[] { Materials.Stone, Materials.RawRubber, Materials.Rubber, Materials.RawStyreneButadieneRubber,
                Materials.StyreneButadieneRubber, Materials.Polydimethylsiloxane, Materials.SiliconeRubber, Materials.Sulfur,
                Materials.Quicklime, Materials.Magnesia, Materials.Zincite, Materials.Magnesite };
        String[] names = { "raw_rubber", "rubber", "raw_styrene_butadiene_rubber", "styrene_butadiene_rubber",
                "polydimethylsiloxane", "silicone_rubber", "sulfur", "quicklime", "magnesia", "zincite", "magnesite" };
        Material[] created = new Material[names.length + 1];
        created[0] = Materials.Stone != null ? Materials.Stone : MarkerMaterials.Empty;
        for (int i = 0; i < names.length; i++) created[i + 1] = MarkerMaterial.create(names[i]);
        setMaterials(created);
        outputPrefixes = new OrePrefix[] { OrePrefix.ingot, OrePrefix.plate, OrePrefix.stick, OrePrefix.ring, OrePrefix.foil, OrePrefix.gear };
        prevShapes = new MetaItem<?>.MetaValueItem[] { MetaItems.SHAPE_EXTRUDER_INGOT, MetaItems.SHAPE_EXTRUDER_PLATE,
                MetaItems.SHAPE_EXTRUDER_ROD, MetaItems.SHAPE_EXTRUDER_RING, MetaItems.SHAPE_EXTRUDER_FOIL, MetaItems.SHAPE_EXTRUDER_GEAR };
        testShapes = new MetaItem<?>.MetaValueItem[6];
        for (int i = 0; i < 6; i++) {
            int meta = 200 + i;
            testShapes[i] = Mockito.mock(MetaItem.MetaValueItem.class);
            Mockito.when(testShapes[i].getStackForm()).thenAnswer(inv -> new ItemStack(Items.FISH, 1, meta));
        }
        setShapes(testShapes);
        for (Material m : new Material[] { Materials.RawRubber, Materials.RawStyreneButadieneRubber, Materials.Polydimethylsiloxane,
                Materials.Sulfur, Materials.Quicklime, Materials.Magnesia, Materials.Zincite, Materials.Magnesite }) registerOre(OrePrefix.dust, m);
        registerOre(OrePrefix.dustSmall, Materials.Sulfur);
        for (Material out : new Material[] { Materials.Rubber, Materials.StyreneButadieneRubber, Materials.SiliconeRubber })
            for (OrePrefix prefix : outputPrefixes) registerOre(prefix, out);
    }

    @AfterEach
    void clearRecipeMaps() {
        GTRecipeHandler.removeAllRecipes(RecipeMaps.VULCANIZING_PRESS_RECIPES);
        GTRecipeHandler.removeAllRecipes(RecipeMaps.ROASTER_RECIPES);
    }

    @AfterAll
    static void restoreFixtures() {
        setMaterials(prevMaterials); setShapes(prevShapes);
        GregTechAPI.materialManager = prevMaterialManager; GregTechAPI.markerMaterialRegistry = prevMarkerRegistry;
        RecipeUnitTestFixtures.restoreModuleManager(prevModuleManager);
    }

    @Test
    void initRegistersExact48RecipesWithTierDurationsAndSulfurForms() {
        RubberRecipes.init();
        Assertions.assertEquals(48, RecipeMaps.VULCANIZING_PRESS_RECIPES.getRecipeList().size());
        for (int i = 0; i < testShapes.length; i++) {
            ItemStack mold = testShapes[i].getStackForm();
            assertRubberRecipe(Materials.RawRubber, Materials.Rubber, GTValues.ULV, mold, i, null, OrePrefix.dustSmall, 8, 500);
            assertRubberRecipe(Materials.RawRubber, Materials.Rubber, GTValues.ULV, mold, i, Materials.Quicklime, OrePrefix.dust, 1, 300);
            assertRubberRecipe(Materials.RawRubber, Materials.Rubber, GTValues.ULV, mold, i, Materials.Magnesia, OrePrefix.dust, 1, 200);
            assertRubberRecipe(Materials.RawRubber, Materials.Rubber, GTValues.ULV, mold, i, Materials.Zincite, OrePrefix.dust, 1, 100);
            for (Material[] p : new Material[][] { { Materials.RawStyreneButadieneRubber, Materials.StyreneButadieneRubber },
                    { Materials.Polydimethylsiloxane, Materials.SiliconeRubber } }) {
                assertRubberRecipe(p[0], p[1], GTValues.LV, mold, i, Materials.Magnesia, OrePrefix.dust, 1, 400);
                assertRubberRecipe(p[0], p[1], GTValues.LV, mold, i, Materials.Zincite, OrePrefix.dust, 1, 200);
                Assertions.assertNull(findVulcanizing(GTValues.VA[GTValues.LV],
                        OreDictUnifier.get(OrePrefix.dust, p[0], 4), OreDictUnifier.get(OrePrefix.dustSmall, Materials.Sulfur, 8), mold));
                Assertions.assertNull(findVulcanizing(GTValues.VA[GTValues.LV], OreDictUnifier.get(OrePrefix.dust, p[0], 4),
                        OreDictUnifier.get(OrePrefix.dust, Materials.Sulfur, 1), mold, OreDictUnifier.get(OrePrefix.dust, Materials.Quicklime, 1)));
            }
        }
    }

    @Test
    void catalyzedLookupWinsAllSlotOrdersAndUncatalyzedRejectsDustSulfur() {
        RubberRecipes.init();
        ItemStack raw = OreDictUnifier.get(OrePrefix.dust, Materials.RawRubber, 4);
        ItemStack dustSulfur2 = OreDictUnifier.get(OrePrefix.dust, Materials.Sulfur, 2);
        ItemStack mold = MetaItems.SHAPE_EXTRUDER_PLATE.getStackForm();
        Recipe uncatalyzed = findVulcanizing(GTValues.VA[GTValues.ULV], raw, OreDictUnifier.get(OrePrefix.dustSmall, Materials.Sulfur, 8), mold);
        Assertions.assertNotNull(uncatalyzed); Assertions.assertEquals(500, uncatalyzed.getDuration());
        Assertions.assertNull(findVulcanizing(GTValues.VA[GTValues.ULV], raw, dustSulfur2, mold));
        Assertions.assertNull(findVulcanizing(GTValues.VA[GTValues.ULV], raw, OreDictUnifier.get(OrePrefix.dustSmall, Materials.Sulfur, 7), mold));
        Assertions.assertFalse(uncatalyzed.matches(false, Arrays.asList(raw, dustSulfur2, mold), Collections.emptyList()));
        Material[] cats = { Materials.Quicklime, Materials.Magnesia, Materials.Zincite }; int[] durations = { 300, 200, 100 };
        for (int c = 0; c < cats.length; c++) {
            ItemStack cat = OreDictUnifier.get(OrePrefix.dust, cats[c], 1);
            Assertions.assertFalse(uncatalyzed.matches(false, Arrays.asList(raw, dustSulfur2, mold, cat), Collections.emptyList()));
            assertAllPermutationsMatch(new ItemStack[] { raw, dustSulfur2, mold, cat }, durations[c]);
        }
    }

    @Test
    void roasterRegistersPureItemUlvMagnesiteCalcinationForSteamRoaster() {
        MachineRecipeLoader.registerRoasterRecipes();
        Assertions.assertEquals(1, RecipeMaps.ROASTER_RECIPES.getRecipeList().size());
        Recipe found = RecipeMaps.ROASTER_RECIPES.findRecipe(GTValues.VA[GTValues.ULV],
                Collections.singletonList(OreDictUnifier.get(OrePrefix.dust, Materials.Magnesite, 5)), Collections.emptyList());
        Assertions.assertNotNull(found);
        Assertions.assertEquals(GTValues.VA[GTValues.ULV], found.getEUt());
        Assertions.assertEquals(4 * GTValues.SECOND, found.getDuration());
        Assertions.assertTrue(found.getFluidInputs().isEmpty() && found.getFluidOutputs().isEmpty()
                && found.getOutputs().size() == 1
                && ItemStack.areItemStacksEqual(OreDictUnifier.get(OrePrefix.dust, Materials.Magnesia, 2), found.getOutputs().get(0)));
        Assertions.assertNull(RecipeMaps.ROASTER_RECIPES.findRecipe(GTValues.VA[GTValues.ULV],
                Collections.singletonList(OreDictUnifier.get(OrePrefix.dust, Materials.Magnesite, 4)), Collections.emptyList()));
    }

    private static void assertRubberRecipe(Material in, Material out, int tier, ItemStack mold, int shapeIdx,
                                           Material catalyst, OrePrefix sulfurPrefix, int sulfurCount, int duration) {
        ItemStack raw = OreDictUnifier.get(OrePrefix.dust, in, 4);
        ItemStack sulfur = OreDictUnifier.get(sulfurPrefix, Materials.Sulfur, sulfurCount);
        Recipe r = catalyst == null ? findVulcanizing(GTValues.VA[tier], raw, sulfur, mold)
                : findVulcanizing(GTValues.VA[tier], raw, sulfur, mold, OreDictUnifier.get(OrePrefix.dust, catalyst, 1));
        Assertions.assertNotNull(r);
        Assertions.assertEquals(duration, r.getDuration());
        Assertions.assertEquals(GTValues.VA[tier], r.getEUt());
        Assertions.assertEquals(catalyst == null ? 3 : 4, r.getInputs().size());
        Assertions.assertTrue(r.getFluidInputs().isEmpty() && r.getFluidOutputs().isEmpty()
                && ItemStack.areItemStacksEqual(OreDictUnifier.get(outputPrefixes[shapeIdx], out, OUTPUT_COUNTS[shapeIdx]), r.getOutputs().get(0)));
        int sulfurOre = OreDictionary.getOreID(sulfurPrefix.name() + Materials.Sulfur.toCamelCaseString());
        Assertions.assertTrue(r.getInputs().stream().anyMatch(
                i -> i.isOreDict() && i.getOreDict() == sulfurOre && i.getAmount() == sulfurCount && !i.isNonConsumable()));
        if (catalyst != null) {
            int catOre = OreDictionary.getOreID(OrePrefix.dust.name() + catalyst.toCamelCaseString());
            Assertions.assertTrue(r.getInputs().stream().anyMatch(i -> i.isOreDict() && i.getOreDict() == catOre && i.isNonConsumable()));
        }
    }

    private static void assertAllPermutationsMatch(ItemStack[] items, int expectedDuration) {
        for (int a = 0; a < 4; a++) for (int b = 0; b < 4; b++) if (b != a) for (int c = 0; c < 4; c++) if (c != a && c != b) {
            List<ItemStack> perm = Arrays.asList(items[a], items[b], items[c], items[6 - a - b - c]);
            Recipe hit = RecipeMaps.VULCANIZING_PRESS_RECIPES.findRecipe(GTValues.VA[GTValues.ULV], perm, Collections.emptyList());
            Assertions.assertNotNull(hit);
            Assertions.assertEquals(expectedDuration, hit.getDuration());
            Assertions.assertEquals(1, RecipeMaps.VULCANIZING_PRESS_RECIPES.findRecipeCollisions(perm, Collections.emptyList()).size());
        }
    }

    private static Recipe findVulcanizing(long eut, ItemStack... inputs) { return RecipeMaps.VULCANIZING_PRESS_RECIPES.findRecipe(eut, Arrays.asList(inputs), Collections.emptyList()); }
    private static void setMaterials(Material[] m) {
        Materials.Stone = m[0]; Materials.RawRubber = m[1]; Materials.Rubber = m[2]; Materials.RawStyreneButadieneRubber = m[3];
        Materials.StyreneButadieneRubber = m[4]; Materials.Polydimethylsiloxane = m[5]; Materials.SiliconeRubber = m[6]; Materials.Sulfur = m[7];
        Materials.Quicklime = m[8]; Materials.Magnesia = m[9]; Materials.Zincite = m[10]; Materials.Magnesite = m[11];
    }
    private static void setShapes(MetaItem<?>.MetaValueItem[] s) {
        MetaItems.SHAPE_EXTRUDER_INGOT = s[0]; MetaItems.SHAPE_EXTRUDER_PLATE = s[1]; MetaItems.SHAPE_EXTRUDER_ROD = s[2];
        MetaItems.SHAPE_EXTRUDER_RING = s[3]; MetaItems.SHAPE_EXTRUDER_FOIL = s[4]; MetaItems.SHAPE_EXTRUDER_GEAR = s[5];
    }
    private static void registerOre(OrePrefix prefix, Material material) {
        String name = prefix.name() + material.toCamelCaseString();
        ItemStack stack = new ItemStack(Items.FISH, 1, nextMeta++);
        OreDictionary.registerOre(name, stack);
        OreDictUnifier.onItemRegistration(new OreDictionary.OreRegisterEvent(name, stack));
    }
}
