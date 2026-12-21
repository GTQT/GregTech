package gregtech.integration.extratrees.recipes;

import gregtech.api.recipes.ModHandler;
import gregtech.api.util.Mods;
import gregtech.loaders.recipe.WoodTypeEntry;

import net.minecraft.util.ResourceLocation;

import binnie.extratrees.wood.EnumETLog;

import java.util.ArrayList;
import java.util.List;

import static gregtech.api.GTValues.MODID;
import static gregtech.loaders.recipe.WoodRecipeLoader.registerWoodTypeRecipe;
import static gregtech.loaders.recipe.WoodRecipeLoader.registerWoodUnificationInfo;

public class ExtraTreesWoodRecipe {

    private static final String mcModId = Mods.Names.EXTRA_TREES;

    private static List<WoodTypeEntry> DEFAULT_ENTRIES;
    private static List<WoodTypeEntry> FIREPROOF_ENTRIES;

    private static List<WoodTypeEntry> getDefaultEntries() {
        if (DEFAULT_ENTRIES == null) initEntries();
        return DEFAULT_ENTRIES;
    }

    private static List<WoodTypeEntry> getFireproofEntries() {
        if (FIREPROOF_ENTRIES == null) initEntries();
        return FIREPROOF_ENTRIES;
    }

    private static void initEntries() {
        DEFAULT_ENTRIES = new ArrayList<>();
        FIREPROOF_ENTRIES = new ArrayList<>();
        EnumETLog[] logs = EnumETLog.values();
        for (int i = 0; i < logs.length; i++) {
            String woodName = ExtraTreesWoodHelper.normalizeWoodName(logs[i].name());
            int plankId = ExtraTreesWoodHelper.plankBlockIndex(i);
            int plankMeta = ExtraTreesWoodHelper.plankMeta(i);
            int logId = ExtraTreesWoodHelper.logBlockIndex(i);
            int logMeta = ExtraTreesWoodHelper.logMeta(i);
            int slabId = ExtraTreesWoodHelper.slabBlockIndex(i);
            int slabMeta = ExtraTreesWoodHelper.slabMeta(i);
            DEFAULT_ENTRIES.add(getEntryByName(woodName, plankId, logId, slabId, plankMeta, logMeta, slabMeta));
            FIREPROOF_ENTRIES
                    .add(getFireProofEntryByName(woodName, plankId, logId, slabId, plankMeta, logMeta, slabMeta));
        }
    }

    private static WoodTypeEntry getEntryByName(String woodName, int plankId, int logId, int slabId, int plankMeta,
                                                int logMeta, int slabMeta) {
        return new WoodTypeEntry.Builder(mcModId, woodName)
                .log(Mods.ExtraTrees.getItem("logs." + logId, logMeta, 1)).removeCharcoalRecipe()
                .planks(Mods.ExtraTrees.getItem("planks." + plankId, plankMeta, 1), woodName+"_planks")
                .door(Mods.ExtraTrees.getItem("doors." + woodName), null)
                .slab(Mods.ExtraTrees.getItem("slabs." + slabId, slabMeta, 1), null)
                .fence(Mods.ExtraTrees.getItem("fences." + plankId, plankMeta, 1), null)
                .fenceGate(Mods.ExtraTrees.getItem("fence.gates." + woodName), null)
                .stairs(Mods.ExtraTrees.getItem("stairs." + woodName), null).addStairsRecipe()
                .registerAllUnificationInfo()
                .build();
    }

    private static WoodTypeEntry getFireProofEntryByName(String woodName, int plankId, int logId, int slabId,
                                                         int plankMeta, int logMeta, int slabMeta) {
        return new WoodTypeEntry.Builder(mcModId, woodName)
                .log(Mods.ExtraTrees.getItem("logs.fireproof." + logId, logMeta, 1)).removeCharcoalRecipe()
                .planks(Mods.ExtraTrees.getItem("planks.fireproof." + plankId, plankMeta, 1),
                        "fireproof_planks_" + woodName)
                .slab(Mods.ExtraTrees.getItem("slabs.fireproof." + slabId, slabMeta, 1),
                        "fireproof_slab_" + woodName)
                .fence(Mods.ExtraTrees.getItem("fences.fireproof." + plankId, plankMeta, 1),
                        "fireproof_fence_" + woodName)
                .fenceGate(Mods.ExtraTrees.getItem("fence.gates.fireproof." + woodName),
                        "fireproof_fence_gate_" + woodName)
                .stairs(Mods.ExtraTrees.getItem("stairs.fireproof." + woodName),
                        "fireproof_stair_" + woodName)
                .addStairsRecipe()
                .registerAllUnificationInfo()
                .build();
    }

    public static void init() {
        String[] types = { "_planks", "_slabs", "_fences", "_fence_gates", "_stairs" };
        for (WoodTypeEntry entry : getDefaultEntries()) {
            for (String type : types) {
                ModHandler.removeRecipeByName(
                        Mods.ExtraTrees.getResource(ExtraTreesWoodHelper.normalRecipeName(entry.woodName, type)));
            }

            // only for normal woods
            ModHandler.removeRecipeByName(
                    Mods.ExtraTrees.getResource(ExtraTreesWoodHelper.normalRecipeName(entry.woodName, "_doors")));

            registerWoodTypeRecipe("extratrees", entry);
            registerWoodUnificationInfo(entry);
        }

        for (WoodTypeEntry entry : getFireproofEntries()) {
            for (String type : types) {
                ModHandler.removeRecipeByName(
                        Mods.ExtraTrees.getResource(ExtraTreesWoodHelper.fireproofRecipeName(entry.woodName, type)));
            }

            registerWoodTypeRecipe("extratrees_fireproof", entry);
            registerWoodUnificationInfo(entry);

            ModHandler.removeRecipeByName(
                    new ResourceLocation(MODID, ExtraTreesWoodHelper.normalRecipeName(entry.woodName, "_saw")));
        }
    }
}
