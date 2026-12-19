package gregtech.api.recipes;

import gregtech.api.GTValues;
import gregtech.api.GregTechAPI;
import gregtech.api.items.metaitem.MetaItem;
import gregtech.api.items.metaitem.StandardMetaItem;
import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.ingredients.GTRecipeFluidInput;
import gregtech.api.recipes.ingredients.GTRecipeInput;
import gregtech.api.recipes.ingredients.GTRecipeItemInput;
import gregtech.api.unification.material.MarkerMaterial;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.registry.IMaterialRegistryManager;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.api.unification.material.registry.MaterialRegistry;
import gregtech.api.unification.ore.OrePrefix;
import gregtech.api.unification.stack.MaterialStack;
import gregtech.api.unification.stack.RecyclingData;
import gregtech.api.unification.stack.UnificationEntry;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.Fluid;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

class RecyclingHandlerTest {

    private static IModuleManager prevModules;
    private static IMaterialRegistryManager prevMaterials;
    private static MarkerMaterialRegistry prevMarkers;
    private static Material matA;
    private static Material matB;
    private static Material matLiquidOnly;
    private static MarkerMaterial marker;
    private static OrePrefix secPrefix;
    private static Fluid dustFluid;
    private static Fluid gasFluid;

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
        prevMarkers = GregTechAPI.markerMaterialRegistry;
        if (GregTechAPI.markerMaterialRegistry == null) {
            GregTechAPI.markerMaterialRegistry = MarkerMaterialRegistry.getInstance();
        }
        prevMaterials = GregTechAPI.materialManager;
        IMaterialRegistryManager manager = Mockito.mock(IMaterialRegistryManager.class);
        MaterialRegistry reg = new MaterialRegistry() {
            @Override public void register(Material material) {}
            @Override public @NotNull Collection<Material> getAllMaterials() { return Collections.emptyList(); }
            @Override public void setFallbackMaterial(@NotNull Material material) {}
            @Override public @NotNull Material getFallbackMaterial() { return matA; }
            @Override public int getNetworkId() { return 0; }
            @Override public @NotNull String getModid() { return "gregtech"; }
        };
        when(manager.getRegistry(anyString())).thenReturn(reg);
        GregTechAPI.materialManager = manager;
        matA = Material.builder(32001, new ResourceLocation("gregtech", "rec_test_a")).dust().build();
        matB = Material.builder(32002, new ResourceLocation("gregtech", "rec_test_b")).dust().build();
        matLiquidOnly = Material.builder(32003, new ResourceLocation("gregtech", "rec_test_liq")).build();
        marker = MarkerMaterial.create("rec_test_marker");
        secPrefix = new OrePrefix("recTestSecPrefix", -1, null, null, 0L, null);
        secPrefix.secondaryMaterials.add(new MaterialStack(matB, GTValues.M / 2));
        dustFluid = RecipeUnitTestFixtures.testFluid("s3_rec_dust_fluid");
        gasFluid = RecipeUnitTestFixtures.testFluid("s3_rec_gas_fluid");
    }

    @AfterAll
    static void restore() {
        GregTechAPI.materialManager = prevMaterials;
        GregTechAPI.markerMaterialRegistry = prevMarkers;
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    @Test
    void shapedRecipeSkipsUnusedSymbolBadEntriesAndSortsByOutputCount() {
        MetaItem<?>.MetaValueItem mv = new StandardMetaItem().addItem(1, "s1_rec_mv");
        Object[] recipe = new Object[] { "AA", "BG", 'A', Items.STICK, 'B', Blocks.STONE, 'G', mv,
                'C', Items.COAL, 'D', 999, 'E', new UnificationEntry(OrePrefix.dust), 'F', "ingotIron" };
        RecyclingData data = RecyclingHandler.getRecyclingIngredients(2, recipe,
                s -> null,
                s -> {
                    if (s.getItem() == Items.STICK) return new MaterialStack(matA, GTValues.M);
                    if (s.getItem() == Items.COAL) return new MaterialStack(matLiquidOnly, GTValues.M);
                    return new MaterialStack(matB, GTValues.M * 4);
                },
                s -> null,
                e -> new ItemStack(Items.COAL),
                o -> new ItemStack(Items.COAL));
        assertEquals(2, data.getMaterials().size());
        assertEquals(matB, data.getMaterials().get(0).material);
        assertEquals(GTValues.M * 4, data.getMaterials().get(0).amount);
        assertEquals(matA, data.getMaterials().get(1).material);
        assertEquals(GTValues.M, data.getMaterials().get(1).amount);
    }

    @Test
    void shapedRecipeHandlesAllStringsAndMissingLeadingSymbol() {
        RecyclingData allStrings = RecyclingHandler.getRecyclingIngredients(1, new Object[] { "AA", "BB" },
                s -> null, s -> null, s -> null, e -> ItemStack.EMPTY, o -> ItemStack.EMPTY);
        assertTrue(allStrings.getMaterials().isEmpty());

        RecyclingData noSymbol = RecyclingHandler.getRecyclingIngredients(1, new Object[] { "A", Items.STICK },
                s -> null, s -> null, s -> null, e -> ItemStack.EMPTY, o -> ItemStack.EMPTY);
        assertNull(noSymbol);
    }

    @Test
    void listOverloadHandlesRecyclingDataSecondaryMaterialsFluidsAndSkipsMarkerOrNonConsumable() {
        ItemStack withData = new ItemStack(Items.STICK, 2);
        ItemStack withMat = new ItemStack(Items.COAL, 1);
        List<GTRecipeInput> items = Arrays.asList(
                null,
                new GTRecipeItemInput(new ItemStack(Items.APPLE)).setNonConsumable(),
                new GTRecipeItemInput(withData),
                new GTRecipeItemInput(withMat));
        List<GTRecipeInput> fluids = Arrays.asList(
                new GTRecipeFluidInput(dustFluid, GTValues.L),
                new GTRecipeFluidInput(gasFluid, GTValues.L));

        RecyclingData data = RecyclingHandler.getRecyclingIngredients(1, items, fluids,
                s -> s.getItem() == Items.STICK ? new RecyclingData(
                        new MaterialStack(matA, GTValues.M), new MaterialStack(marker, GTValues.M)) : null,
                s -> s.getItem() == Items.COAL ? new MaterialStack(marker, GTValues.M) : null,
                s -> s.getItem() == Items.COAL ? secPrefix : null,
                f -> f == dustFluid ? matB : matLiquidOnly);

        assertEquals(2, data.getMaterials().size());
        assertEquals(matA, data.getMaterials().get(0).material);
        assertEquals(GTValues.M * 2, data.getMaterials().get(0).amount);
        assertEquals(matB, data.getMaterials().get(1).material);
        assertEquals(GTValues.M + GTValues.M / 2, data.getMaterials().get(1).amount);
    }

    @Test
    void listOverloadReturnsNullWhenNothingRecycles() {
        assertNull(RecyclingHandler.getRecyclingIngredients(1,
                Collections.singletonList(new GTRecipeFluidInput(gasFluid, GTValues.L)),
                Collections.singletonList(new GTRecipeFluidInput(dustFluid, 0)),
                s -> null, s -> null, s -> null, f -> f == dustFluid ? matB : null));
    }
}
