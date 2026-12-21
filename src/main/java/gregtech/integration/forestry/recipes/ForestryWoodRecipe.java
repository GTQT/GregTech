package gregtech.integration.forestry.recipes;

import gregtech.api.recipes.ModHandler;
import gregtech.api.recipes.RecipeMaps;
import gregtech.api.util.Mods;
import gregtech.common.ConfigHolder;
import gregtech.loaders.recipe.WoodTypeEntry;

import net.minecraft.util.ResourceLocation;

import forestry.api.arboriculture.EnumForestryWoodType;
import forestry.api.arboriculture.EnumVanillaWoodType;

import java.util.ArrayList;
import java.util.List;

import static gregtech.api.GTValues.MODID;
import static gregtech.loaders.recipe.WoodRecipeLoader.registerWoodTypeRecipe;
import static gregtech.loaders.recipe.WoodRecipeLoader.registerWoodUnificationInfo;

public class ForestryWoodRecipe {

    private static final String mcModId = Mods.Names.FORESTRY;
    private static List<WoodTypeEntry> DEFAULT_ENTRIES;
    private static List<WoodTypeEntry> FIREPROOF_ENTRIES;
    private static List<WoodTypeEntry> VANILLA_FIREPROOF_ENTRIES;

    private static void initEntries() {
        DEFAULT_ENTRIES = new ArrayList<>();
        FIREPROOF_ENTRIES = new ArrayList<>();
        VANILLA_FIREPROOF_ENTRIES = new ArrayList<>();

        EnumForestryWoodType[] forestryWoods = EnumForestryWoodType.values();
        for (int i = 0; i < forestryWoods.length; i++) {
            String woodName = ForestryWoodHelper.normalizeWoodName(forestryWoods[i].name());
            int plankId = ForestryWoodHelper.plankBlockIndex(i);
            int plankMeta = ForestryWoodHelper.plankMeta(i);
            int logId = ForestryWoodHelper.logBlockIndex(i);
            int logMeta = ForestryWoodHelper.logMeta(i);
            int slabId = ForestryWoodHelper.slabBlockIndex(i);
            int slabMeta = ForestryWoodHelper.slabMeta(i);
            DEFAULT_ENTRIES.add(getEntry(woodName, plankMeta, logMeta, slabMeta, plankId, logId, slabId, ""));
            FIREPROOF_ENTRIES
                    .add(getEntry(woodName, plankMeta, logMeta, slabMeta, plankId, logId, slabId, "fireproof."));
        }

        EnumVanillaWoodType[] vanillaWoods = EnumVanillaWoodType.values();
        for (int i = 0; i < vanillaWoods.length; i++) {
            String woodName = ForestryWoodHelper.normalizeWoodName(vanillaWoods[i].name());
            int plankId = ForestryWoodHelper.plankBlockIndex(i);
            int plankMeta = ForestryWoodHelper.plankMeta(i);
            int logId = ForestryWoodHelper.logBlockIndex(i);
            int logMeta = ForestryWoodHelper.logMeta(i);
            int slabId = ForestryWoodHelper.slabBlockIndex(i);
            int slabMeta = ForestryWoodHelper.slabMeta(i);
            VANILLA_FIREPROOF_ENTRIES.add(getEntry(woodName, plankMeta, logMeta,
                    slabMeta, plankId, logId, slabId, "vanilla.fireproof."));
        }
    }

    private static WoodTypeEntry getEntry(String woodName, int plankMeta, int logMeta, int slabMeta, int plankId,
                                          int logId, int slabId, String separator) {
        return new WoodTypeEntry.Builder(mcModId, woodName)
                .log(Mods.Forestry.getItem("logs." + separator + logId, logMeta, 1)).removeCharcoalRecipe()
                .planks(Mods.Forestry.getItem("planks." + separator + plankId, plankMeta, 1), "planks_" + woodName)
                .door(Mods.Forestry.getItem("doors." + separator + woodName), null)
                .slab(Mods.Forestry.getItem("slabs." + separator + slabId, slabMeta, 1), null)
                .fence(Mods.Forestry.getItem("fences." + separator + plankId, plankMeta, 1), null)
                .fenceGate(Mods.Forestry.getItem("fence.gates." + separator + woodName), null)
                .stairs(Mods.Forestry.getItem("stairs." + separator + woodName), null).addStairsRecipe()
                .registerAllUnificationInfo()
                .build();
    }

    public static void init() {
        initEntries();
        String[] types = { "planks_", "slabs_", "fences_", "fence_gates_", "stairs_" };
        for (WoodTypeEntry entry : DEFAULT_ENTRIES) {
            for (String type : types) {
                ModHandler.removeRecipeByName(
                        Mods.Forestry.getResource(ForestryWoodHelper.removalRecipeName("", type, entry.woodName)));
            }

            // only for normal woods
            ModHandler.removeRecipeByName(
                    Mods.Forestry.getResource(ForestryWoodHelper.removalRecipeName("", "doors_", entry.woodName)));

            registerWoodTypeRecipe("forestry", entry);
            registerWoodUnificationInfo(entry);
        }

        for (WoodTypeEntry entry : FIREPROOF_ENTRIES) {
            for (String type : types) {
                ModHandler.removeRecipeByName(Mods.Forestry.getResource(
                        ForestryWoodHelper.removalRecipeName("fireproof_", type, entry.woodName)));
            }

            registerWoodTypeRecipe("forestry_fireproof", entry);
            registerWoodUnificationInfo(entry);
        }

        for (WoodTypeEntry entry : VANILLA_FIREPROOF_ENTRIES) {
            for (String type : types) {
                ModHandler.removeRecipeByName(Mods.Forestry.getResource(
                        ForestryWoodHelper.removalRecipeName("fireproof_", type, entry.woodName)));
            }

            registerWoodTypeRecipe("forestry_vanilla_fireproof", entry);
            registerWoodUnificationInfo(entry);
        }

        // Fireproof for vanilla wood
        String[] vanillaWoodNames = { "oak", "spruce", "birch", "jungle", "acacia", "dark_oak" };
        for (String woodName : vanillaWoodNames) {
            ModHandler.removeRecipeByName(new ResourceLocation(MODID, woodName + "_planks_saw"));
        }

        if (!Mods.ForestryCharcoal.isModLoaded()) return;
        if (!ConfigHolder.recipes.harderCharcoalRecipe) return;
        ModHandler.removeRecipeByName(Mods.Forestry.getResource("wood_pile"));

        RecipeMaps.COMPRESSOR_RECIPES.recipeBuilder()
                .input("logWood", 4)
                .outputs(Mods.Forestry.getItem("wood_pile"))
                .duration(300).EUt(2)
                .buildAndRegister();
    }
}
