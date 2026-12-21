package gregtech.loaders.recipe;

import gregtech.api.GTValues;
import gregtech.api.GregTechAPI;
import gregtech.api.recipes.ModHandler;
import gregtech.api.recipes.RecipeMaps;
import gregtech.api.unification.OreDictUnifier;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.ore.OrePrefix;
import gregtech.api.unification.stack.MaterialStack;
import gregtech.api.unification.stack.RecyclingData;
import gregtech.api.unification.stack.UnificationEntry;
import gregtech.api.util.GTUtility;
import gregtech.common.ConfigHolder;
import gregtech.common.blocks.MetaBlocks;
import gregtech.common.blocks.wood.BlockGregPlanks;
import gregtech.common.items.MetaItems;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fml.common.registry.GameRegistry;

import org.jetbrains.annotations.NotNull;

import java.util.Arrays;
import java.util.List;

import static gregtech.api.GTValues.M;
import static gregtech.api.GTValues.ULV;
import static gregtech.api.GTValues.VA;
import static gregtech.api.recipes.RecipeMaps.ASSEMBLER_RECIPES;
import static gregtech.api.recipes.RecipeMaps.PYROLYSE_RECIPES;
import static gregtech.api.recipes.RecipeMaps.TREE_GROWTH_RECIPES;
import static gregtech.api.unification.material.Materials.Ash;
import static gregtech.api.unification.material.Materials.Biomass;
import static gregtech.api.unification.material.Materials.Charcoal;
import static gregtech.api.unification.material.Materials.CharcoalByproducts;
import static gregtech.api.unification.material.Materials.Coal;
import static gregtech.api.unification.material.Materials.CoalGas;
import static gregtech.api.unification.material.Materials.CoalTar;
import static gregtech.api.unification.material.Materials.Coke;
import static gregtech.api.unification.material.Materials.Creosote;
import static gregtech.api.unification.material.Materials.DarkAsh;
import static gregtech.api.unification.material.Materials.FermentedBiomass;
import static gregtech.api.unification.material.Materials.Iron;
import static gregtech.api.unification.material.Materials.Nitrogen;
import static gregtech.api.unification.material.Materials.OilHeavy;
import static gregtech.api.unification.material.Materials.Steam;
import static gregtech.api.unification.material.Materials.Sugar;
import static gregtech.api.unification.material.Materials.TreatedWood;
import static gregtech.api.unification.material.Materials.Water;
import static gregtech.api.unification.material.Materials.Wood;
import static gregtech.api.unification.material.Materials.WoodGas;
import static gregtech.api.unification.material.Materials.WoodTar;
import static gregtech.api.unification.material.Materials.WoodVinegar;
import static gregtech.api.unification.ore.OrePrefix.block;
import static gregtech.api.unification.ore.OrePrefix.door;
import static gregtech.api.unification.ore.OrePrefix.dust;
import static gregtech.api.unification.ore.OrePrefix.fence;
import static gregtech.api.unification.ore.OrePrefix.fenceGate;
import static gregtech.api.unification.ore.OrePrefix.gem;
import static gregtech.api.unification.ore.OrePrefix.log;
import static gregtech.api.unification.ore.OrePrefix.plank;
import static gregtech.api.unification.ore.OrePrefix.ring;
import static gregtech.api.unification.ore.OrePrefix.screw;
import static gregtech.api.unification.ore.OrePrefix.slab;
import static gregtech.api.unification.ore.OrePrefix.stair;
import static gregtech.common.items.MetaItems.BIO_CHAFF;

public class WoodRecipeLoader {

    private static List<WoodTypeEntry> DEFAULT_ENTRIES;

    public static List<WoodTypeEntry> getDefaultEntries() {
        if (DEFAULT_ENTRIES == null) {
            final String mcModId = "minecraft";
            return DEFAULT_ENTRIES = Arrays.asList(
                    new WoodTypeEntry.Builder(mcModId, "oak")
                            .planks(new ItemStack(Blocks.PLANKS), "oak_planks")
                            .log(new ItemStack(Blocks.LOG)).removeCharcoalRecipe()
                            .door(new ItemStack(Items.OAK_DOOR), "wooden_door")
                            .slab(new ItemStack(Blocks.WOODEN_SLAB), "oak_wooden_slab")
                            .fence(new ItemStack(Blocks.OAK_FENCE), "fence")
                            .fenceGate(new ItemStack(Blocks.OAK_FENCE_GATE), "fence_gate")
                            .stairs(new ItemStack(Blocks.OAK_STAIRS), "oak_stairs")
                            .boat(new ItemStack(Items.BOAT), "boat")
                            .registerAllUnificationInfo()
                            .build(),
                    new WoodTypeEntry.Builder(mcModId, "spruce")
                            .planks(new ItemStack(Blocks.PLANKS, 1, 1), "spruce_planks")
                            .log(new ItemStack(Blocks.LOG, 1, 1)).removeCharcoalRecipe()
                            .door(new ItemStack(Items.SPRUCE_DOOR), "spruce_door")
                            .slab(new ItemStack(Blocks.WOODEN_SLAB, 1, 1), "spruce_wooden_slab")
                            .fence(new ItemStack(Blocks.SPRUCE_FENCE), "spruce_fence")
                            .fenceGate(new ItemStack(Blocks.SPRUCE_FENCE_GATE), "spruce_fence_gate")
                            .stairs(new ItemStack(Blocks.SPRUCE_STAIRS), "spruce_stairs")
                            .boat(new ItemStack(Items.SPRUCE_BOAT), "spruce_boat")
                            .registerAllUnificationInfo()
                            .build(),
                    new WoodTypeEntry.Builder(mcModId, "birch")
                            .planks(new ItemStack(Blocks.PLANKS, 1, 2), "birch_planks")
                            .log(new ItemStack(Blocks.LOG, 1, 2)).removeCharcoalRecipe()
                            .door(new ItemStack(Items.BIRCH_DOOR), "birch_door")
                            .slab(new ItemStack(Blocks.WOODEN_SLAB, 1, 2), "birch_wooden_slab")
                            .fence(new ItemStack(Blocks.BIRCH_FENCE), "birch_fence")
                            .fenceGate(new ItemStack(Blocks.BIRCH_FENCE_GATE), "birch_fence_gate")
                            .stairs(new ItemStack(Blocks.BIRCH_STAIRS), "birch_stairs")
                            .boat(new ItemStack(Items.BIRCH_BOAT), "birch_boat")
                            .registerAllUnificationInfo()
                            .build(),
                    new WoodTypeEntry.Builder(mcModId, "jungle")
                            .planks(new ItemStack(Blocks.PLANKS, 1, 3), "jungle_planks")
                            .log(new ItemStack(Blocks.LOG, 1, 3)).removeCharcoalRecipe()
                            .door(new ItemStack(Items.JUNGLE_DOOR), "jungle_door")
                            .slab(new ItemStack(Blocks.WOODEN_SLAB, 1, 3), "jungle_wooden_slab")
                            .fence(new ItemStack(Blocks.JUNGLE_FENCE), "jungle_fence")
                            .fenceGate(new ItemStack(Blocks.JUNGLE_FENCE_GATE), "jungle_fence_gate")
                            .stairs(new ItemStack(Blocks.JUNGLE_STAIRS), "jungle_stairs")
                            .boat(new ItemStack(Items.JUNGLE_BOAT), "jungle_boat")
                            .registerAllUnificationInfo()
                            .build(),
                    new WoodTypeEntry.Builder(mcModId, "acacia")
                            .planks(new ItemStack(Blocks.PLANKS, 1, 4), "acacia_planks")
                            .log(new ItemStack(Blocks.LOG2)).removeCharcoalRecipe()
                            .door(new ItemStack(Items.ACACIA_DOOR), "acacia_door")
                            .slab(new ItemStack(Blocks.WOODEN_SLAB, 1, 4), "acacia_wooden_slab")
                            .fence(new ItemStack(Blocks.ACACIA_FENCE), "acacia_fence")
                            .fenceGate(new ItemStack(Blocks.ACACIA_FENCE_GATE), "acacia_fence_gate")
                            .stairs(new ItemStack(Blocks.ACACIA_STAIRS), "acacia_stairs")
                            .boat(new ItemStack(Items.ACACIA_BOAT), "acacia_boat")
                            .registerAllUnificationInfo()
                            .build(),
                    new WoodTypeEntry.Builder(mcModId, "dark_oak")
                            .planks(new ItemStack(Blocks.PLANKS, 1, 5), "dark_oak_planks")
                            .log(new ItemStack(Blocks.LOG2, 1, 1)).removeCharcoalRecipe()
                            .door(new ItemStack(Items.DARK_OAK_DOOR), "dark_oak_door")
                            .slab(new ItemStack(Blocks.WOODEN_SLAB, 1, 5), "dark_oak_wooden_slab")
                            .fence(new ItemStack(Blocks.DARK_OAK_FENCE), "dark_oak_fence")
                            .fenceGate(new ItemStack(Blocks.DARK_OAK_FENCE_GATE), "dark_oak_fence_gate")
                            .stairs(new ItemStack(Blocks.DARK_OAK_STAIRS), "dark_oak_stairs")
                            .boat(new ItemStack(Items.DARK_OAK_BOAT), "dark_oak_boat")
                            .registerAllUnificationInfo()
                            .build(),
                    new WoodTypeEntry.Builder(GTValues.MODID, "rubber")
                            .planks(MetaBlocks.PLANKS.getItemVariant(BlockGregPlanks.BlockType.RUBBER_PLANK), null)
                            .log(new ItemStack(MetaBlocks.RUBBER_LOG)).addCharcoalRecipe()
                            .door(MetaItems.RUBBER_WOOD_DOOR.getStackForm(), null)
                            .slab(new ItemStack(MetaBlocks.WOOD_SLAB), null).addSlabRecipe()
                            .fence(new ItemStack(MetaBlocks.RUBBER_WOOD_FENCE), null)
                            .fenceGate(new ItemStack(MetaBlocks.RUBBER_WOOD_FENCE_GATE), null)
                            .stairs(new ItemStack(MetaBlocks.RUBBER_WOOD_STAIRS), null).addStairsRecipe()
                            .boat(MetaItems.RUBBER_WOOD_BOAT.getStackForm(), null)
                            .registerAllOres()
                            .registerAllUnificationInfo()
                            .build(),
                    new WoodTypeEntry.Builder(GTValues.MODID, "treated")
                            .planks(MetaBlocks.PLANKS.getItemVariant(BlockGregPlanks.BlockType.TREATED_PLANK), null)
                            .door(MetaItems.TREATED_WOOD_DOOR.getStackForm(), null)
                            .slab(new ItemStack(MetaBlocks.WOOD_SLAB, 1, 1), null).addSlabRecipe()
                            .fence(new ItemStack(MetaBlocks.TREATED_WOOD_FENCE), null)
                            .fenceGate(new ItemStack(MetaBlocks.TREATED_WOOD_FENCE_GATE), null)
                            .stairs(new ItemStack(MetaBlocks.TREATED_WOOD_STAIRS), null).addStairsRecipe()
                            .boat(MetaItems.TREATED_WOOD_BOAT.getStackForm(), null)
                            .material(TreatedWood)
                            .registerAllOres()
                            .registerAllUnificationInfo()
                            .build());
        }
        return DEFAULT_ENTRIES;
    }

    public static void registerUnificationInfo() {
        for (WoodTypeEntry entry : getDefaultEntries()) {
            registerWoodUnificationInfo(entry);
        }
    }

    public static void registerRecipes() {
        registerGTWoodRecipes();
        registerWoodRecipes();
        registerPyrolyseOvenRecipes();
    }

    /**
     * Standardized processing for wood types
     */
    private static void registerWoodRecipes() {
        for (WoodTypeEntry entry : getDefaultEntries()) {
            registerWoodTypeRecipe(entry);
        }
    }

    /**
     * Adds all standard unification info and ore dictionary for a wood type
     *
     * @param entry the entry to register for
     */
    public static void registerWoodUnificationInfo(@NotNull WoodTypeEntry entry) {
        if (!entry.log.isEmpty() && entry.addLogOreDict) {
            OreDictUnifier.registerOre(entry.log, log, entry.material);
        }

        if (entry.addPlanksOreDict) {
            OreDictUnifier.registerOre(entry.planks, plank, entry.material);
        }
        if (entry.addPlanksUnificationInfo) {
            GregTechAPI.RECYCLING_MANAGER.registerRecyclingData(entry.planks,
                    new RecyclingData(new MaterialStack(entry.material, M)));
        }

        if (!entry.door.isEmpty()) {
            if (entry.addDoorsOreDict) {
                OreDictUnifier.registerOre(entry.door, door, entry.material);
            }
            if (entry.addDoorsUnificationInfo) {
                GregTechAPI.RECYCLING_MANAGER.registerRecyclingData(entry.door, ConfigHolder.recipes.hardWoodRecipes ?
                        new RecyclingData(new MaterialStack(entry.material, M * 2),
                                new MaterialStack(Materials.Iron, M / 9)) : // screw
                        new RecyclingData(new MaterialStack(entry.material, M * 2)));
            }
        }

        if (!entry.slab.isEmpty()) {
            if (entry.addSlabsOreDict) {
                OreDictUnifier.registerOre(entry.slab, slab, entry.material);
            }
            if (entry.addSlabsUnificationInfo) {
                GregTechAPI.RECYCLING_MANAGER.registerRecyclingData(entry.slab,
                        new RecyclingData(new MaterialStack(entry.material, M / 2)));
            }
        }

        if (!entry.fence.isEmpty()) {
            if (entry.addFencesOreDict) {
                OreDictUnifier.registerOre(entry.fence, fence, entry.material);
            }
            if (entry.addFencesUnificationInfo) {
                GregTechAPI.RECYCLING_MANAGER.registerRecyclingData(entry.fence,
                        new RecyclingData(new MaterialStack(entry.material, M)));
            }
        }

        if (!entry.fenceGate.isEmpty()) {
            if (entry.addFenceGatesOreDict) {
                OreDictUnifier.registerOre(entry.fenceGate, fenceGate, entry.material);
            }
            if (entry.addFenceGatesUnificationInfo) {
                GregTechAPI.RECYCLING_MANAGER.registerRecyclingData(entry.fenceGate,
                        new RecyclingData(new MaterialStack(entry.material, M * 3)));
            }
        }

        if (!entry.stairs.isEmpty()) {
            if (entry.addStairsOreDict) {
                OreDictUnifier.registerOre(entry.stairs, stair, entry.material);
            }
            if (entry.addStairsUnificationInfo) {
                GregTechAPI.RECYCLING_MANAGER.registerRecyclingData(entry.stairs,
                        new RecyclingData(new MaterialStack(entry.material, (3 * M) / 2)));
            }
        }

        if (!entry.boat.isEmpty() && entry.addBoatsUnificationInfo) {
            GregTechAPI.RECYCLING_MANAGER.registerRecyclingData(entry.boat,
                    new RecyclingData(new MaterialStack(entry.material, M * 5)));
        }
    }

    /**
     * Adds all standard recipes for a wood type
     *
     * @param entry the entry to register for
     */
    public static void registerWoodTypeRecipe(@NotNull WoodTypeEntry entry) {
        registerWoodTypeRecipeInternal(null, entry, false);
    }

    public static void registerWoodTypeRecipe(@NotNull String prefix, @NotNull WoodTypeEntry entry) {
        registerWoodTypeRecipeInternal(prefix, entry, true);
    }

    private static void registerWoodTypeRecipeInternal(String prefix, @NotNull WoodTypeEntry entry,
                                                       boolean prefixedMode) {
        final String name = entry.woodName;

        if (entry.planks.isEmpty()) {
            throw new IllegalStateException("Could not find planks form of WoodTypeEntry '" + name + "'.");
        }

        boolean nerfWood = ConfigHolder.recipes.nerfWoodCrafting;
        boolean hardWood = ConfigHolder.recipes.hardWoodRecipes;
        boolean harderCharcoal = ConfigHolder.recipes.harderCharcoalRecipe;

        // log-associated recipes
        if (!entry.log.isEmpty()) {
            if (WoodRecipeHelper.shouldRemoveExistingRecipe(nerfWood, entry.planksRecipeName)) {
                ModHandler.removeRecipeByName(new ResourceLocation(entry.modid, entry.planksRecipeName));
            }
            if (WoodRecipeHelper.shouldRemoveFireproofPlanks(prefix, nerfWood, entry.planksRecipeName)) {
                ModHandler.removeRecipeByName(new ResourceLocation(entry.modid, "fireproof_" + entry.planksRecipeName));
            }
            if (nerfWood) {
                ModHandler.addShapelessRecipe(
                        WoodRecipeHelper.resolveRecipeName(prefix, entry.planksRecipeName, name, "planks"),
                        GTUtility.copy(WoodRecipeHelper.plankOutputCount(true), entry.planks), entry.log.copy());
            } else if (WoodRecipeHelper.shouldAddDefaultCraftRecipe(false, entry.planksRecipeName)) {
                ModHandler.addShapelessRecipe(
                        WoodRecipeHelper.resolveDefaultRecipeName(prefix, name, "planks"),
                        GTUtility.copy(WoodRecipeHelper.plankOutputCount(false), entry.planks), entry.log.copy());
            }

            // log -> plank saw crafting
            ModHandler.addShapedRecipe(WoodRecipeHelper.resolveDefaultRecipeName(prefix, name, "planks_saw"),
                    GTUtility.copy(WoodRecipeHelper.sawPlankOutputCount(nerfWood), entry.planks),
                    "s", "L", 'L', entry.log.copy());

            // log -> charcoal furnace recipe removal, if enabled
            if (WoodRecipeHelper.shouldRemoveCharcoal(harderCharcoal, entry.removeCharcoalRecipe)) {
                ModHandler.removeFurnaceSmelting(entry.log);
            } else if (WoodRecipeHelper.shouldAddCharcoal(harderCharcoal, entry.addCharcoalRecipe)) {
                GameRegistry.addSmelting(MetaBlocks.RUBBER_LOG, new ItemStack(Items.COAL, 1, 1), 0.15F);
            }
        }

        // door
        if (!entry.door.isEmpty()) {
            if (hardWood) {
                if (WoodRecipeHelper.shouldRemoveExistingRecipe(true, entry.doorRecipeName)) {
                    ModHandler.removeRecipeByName(new ResourceLocation(entry.modid, entry.doorRecipeName));
                }
                ModHandler.addShapedRecipe(
                        WoodRecipeHelper.resolveRecipeName(prefix, entry.doorRecipeName, name, "door"),
                        entry.door.copy(),
                        "PTd", "PRS", "PPs",
                        'P', entry.planks.copy(),
                        'T', new ItemStack(Blocks.TRAPDOOR),
                        'R', new UnificationEntry(ring, Iron),
                        'S', new UnificationEntry(screw, Iron));

                ASSEMBLER_RECIPES.recipeBuilder()
                        .inputs(new ItemStack(Blocks.TRAPDOOR))
                        .inputs(GTUtility.copy(4, entry.planks))
                        .fluidInputs(Iron.getFluid(GTValues.L / 9))
                        .outputs(entry.door.copy())
                        .duration(400).EUt(4).buildAndRegister();
            } else {
                if (WoodRecipeHelper.shouldAddDefaultCraftRecipe(false, entry.doorRecipeName)) {
                    ModHandler.addShapedRecipe(WoodRecipeHelper.resolveDefaultRecipeName(prefix, name, "door"),
                            GTUtility.copy(3, entry.door),
                            "PP", "PP", "PP",
                            'P', entry.planks.copy());
                }

                ASSEMBLER_RECIPES.recipeBuilder()
                        .inputs(GTUtility.copy(6, entry.planks))
                        .outputs(GTUtility.copy(3, entry.door))
                        .circuitMeta(6)
                        .duration(600).EUt(4)
                        .buildAndRegister();
            }
        }

        // stairs
        if (!entry.stairs.isEmpty()) {
            if (prefixedMode) {
                if (entry.stairsRecipeName != null) {
                    ModHandler.removeRecipeByName(new ResourceLocation(entry.modid, entry.stairsRecipeName));
                }
                ModHandler.addShapedRecipe(WoodRecipeHelper.resolveDefaultRecipeName(prefix, name, "stairs"),
                        GTUtility.copy(4, entry.stairs),
                        "P  ", "PP ", "PPP",
                        'P', entry.planks.copy());
            } else if (entry.addStairsCraftingRecipe) {
                ModHandler.addShapedRecipe(
                        WoodRecipeHelper.resolveRecipeName(null, entry.stairsRecipeName, name, "stairs"),
                        GTUtility.copy(4, entry.stairs),
                        "P  ", "PP ", "PPP",
                        'P', entry.planks.copy());
            }

            ASSEMBLER_RECIPES.recipeBuilder()
                    .inputs(GTUtility.copy(6, entry.planks))
                    .outputs(GTUtility.copy(4, entry.stairs))
                    .circuitMeta(7)
                    .EUt(1).duration(100).buildAndRegister();
        }

        // slab
        if (!entry.slab.isEmpty()) {
            if (WoodRecipeHelper.shouldAddSlabCraftRecipe(entry.addSlabCraftingRecipe, hardWood)) {
                ModHandler.addShapedRecipe(WoodRecipeHelper.resolveDefaultRecipeName(prefix, name, "slab"),
                        GTUtility.copy(6, entry.slab),
                        "PPP", 'P', entry.planks.copy());
            }

            ModHandler.addShapedRecipe(WoodRecipeHelper.resolveDefaultRecipeName(prefix, name, "slab_saw"),
                    GTUtility.copy(2, entry.slab),
                    "sS", 'S', entry.planks.copy());

            if (WoodRecipeHelper.shouldRemoveExistingRecipe(hardWood, entry.slabRecipeName)) {
                ModHandler.removeRecipeByName(new ResourceLocation(entry.modid, entry.slabRecipeName));
            }
        }

        // fence
        if (!entry.fence.isEmpty()) {
            if (hardWood) {
                if (WoodRecipeHelper.shouldRemoveExistingRecipe(true, entry.fenceRecipeName)) {
                    ModHandler.removeRecipeByName(new ResourceLocation(entry.modid, entry.fenceRecipeName));
                }

                ModHandler.addShapedRecipe(
                        WoodRecipeHelper.resolveRecipeName(prefix, entry.fenceRecipeName, name, "fence"),
                        entry.fence.copy(),
                        "PSP", "PSP", "PSP",
                        'P', entry.planks.copy(),
                        'S', entry.getStick());
            } else if (WoodRecipeHelper.shouldAddDefaultCraftRecipe(false, entry.fenceRecipeName)) {
                ModHandler.addShapedRecipe(WoodRecipeHelper.resolveDefaultRecipeName(prefix, name, "fence"),
                        GTUtility.copy(3, entry.fence),
                        "PSP", "PSP",
                        'P', entry.planks.copy(),
                        'S', entry.getStick());
            }

            ASSEMBLER_RECIPES.recipeBuilder()
                    .inputs(entry.planks.copy())
                    .outputs(entry.fence.copy())
                    .circuitMeta(1)
                    .duration(100).EUt(4)
                    .buildAndRegister();
        }

        // fence gate
        if (!entry.fenceGate.isEmpty()) {
            if (hardWood) {
                if (WoodRecipeHelper.shouldRemoveExistingRecipe(true, entry.fenceGateRecipeName)) {
                    ModHandler.removeRecipeByName(new ResourceLocation(entry.modid, entry.fenceGateRecipeName));
                }

                ModHandler.addShapedRecipe(
                        WoodRecipeHelper.resolveRecipeName(prefix, entry.fenceGateRecipeName, name, "fence_gate"),
                        entry.fenceGate.copy(),
                        "F F", "SPS", "SPS",
                        'P', entry.planks.copy(),
                        'S', entry.getStick(),
                        'F', new ItemStack(Items.FLINT));

                ModHandler.addShapedRecipe(WoodRecipeHelper.resolveDefaultRecipeName(prefix, name, "fence_gate_screws"),
                        GTUtility.copy(2, entry.fenceGate),
                        "IdI", "SPS", "SPS",
                        'P', entry.planks,
                        'S', entry.getStick(),
                        'I', new UnificationEntry(screw, Iron));
            } else if (WoodRecipeHelper.shouldAddDefaultCraftRecipe(false, entry.fenceGateRecipeName)) {
                ModHandler.addShapedRecipe(WoodRecipeHelper.resolveDefaultRecipeName(prefix, name, "fence_gate"),
                        entry.fenceGate.copy(),
                        "SPS", "SPS",
                        'P', entry.planks.copy(),
                        'S', entry.getStick());
            }

            ASSEMBLER_RECIPES.recipeBuilder()
                    .inputs(GTUtility.copy(2, entry.planks))
                    .input(entry.getStick().toString(), 2)
                    .outputs(entry.fenceGate.copy())
                    .circuitMeta(2)
                    .duration(100).EUt(4).buildAndRegister();
        }

        // boat
        if (!entry.boat.isEmpty()) {
            if (hardWood) {
                if (WoodRecipeHelper.shouldAddHardBoatRecipe(true, !entry.slab.isEmpty())) {
                    if (WoodRecipeHelper.shouldRemoveExistingRecipe(true, entry.boatRecipeName)) {
                        ModHandler.removeRecipeByName(new ResourceLocation(entry.modid, entry.boatRecipeName));
                    }

                    ModHandler.addShapedRecipe(
                            WoodRecipeHelper.resolveRecipeName(prefix, entry.boatRecipeName, name, "boat"),
                            entry.boat.copy(),
                            "PHP", "PkP", "SSS",
                            'P', entry.planks.copy(),
                            'S', entry.slab.copy(),
                            'H', new ItemStack(Items.WOODEN_SHOVEL));
                }
            } else if (WoodRecipeHelper.shouldAddDefaultCraftRecipe(false, entry.boatRecipeName)) {
                ModHandler.addShapedRecipe(WoodRecipeHelper.resolveDefaultRecipeName(prefix, name, "boat"),
                        entry.boat.copy(),
                        "P P", "PPP",
                        'P', entry.planks.copy());
            }

            ASSEMBLER_RECIPES.recipeBuilder()
                    .inputs(GTUtility.copy(5, entry.planks))
                    .outputs(entry.boat.copy())
                    .circuitMeta(15)
                    .duration(100).EUt(4).buildAndRegister();
        }

        // log -> planks cutting
        if (entry.log.isEmpty()) return;
        RecipeMaps.SAWMILL_RECIPES.recipeBuilder()
                .inputs(GTUtility.copy(1, entry.log))
                .outputs(GTUtility.copy(6, entry.planks))
                .output(dust, Materials.Wood, 4)
                .duration(100).EUt(VA[ULV])
                .buildAndRegister();

        // planks -> slab cutting
        if (entry.slab.isEmpty()) return;
        RecipeMaps.SAWMILL_RECIPES.recipeBuilder()
                .inputs(GTUtility.copy(1, entry.planks))
                .outputs(GTUtility.copy(2, entry.slab))
                .output(dust, Materials.Wood, 1)
                .duration(100).EUt(VA[ULV])
                .buildAndRegister();
    }

    /**
     * Standard recipes for GT woods
     */
    private static void registerGTWoodRecipes() {
        ModHandler.addShapedRecipe("treated_wood_planks",
                MetaBlocks.PLANKS.getItemVariant(BlockGregPlanks.BlockType.TREATED_PLANK, 8),
                "PPP", "PBP", "PPP",
                'P', "plankWood",
                'B', FluidUtil.getFilledBucket(Creosote.getFluid(1000)));

        ModHandler.addShapedRecipe("treated_wood_stick",
                OreDictUnifier.get(OrePrefix.stick, TreatedWood,
                        WoodRecipeHelper.treatedStickOutputCount(ConfigHolder.recipes.nerfWoodCrafting)),
                "L", "L",
                'L', MetaBlocks.PLANKS.getItemVariant(BlockGregPlanks.BlockType.TREATED_PLANK));
        if (ConfigHolder.recipes.nerfWoodCrafting) {
            ModHandler.addShapedRecipe("treated_wood_stick_saw", OreDictUnifier.get(OrePrefix.stick, TreatedWood, 4),
                    "s", "L", "L",
                    'L', MetaBlocks.PLANKS.getItemVariant(BlockGregPlanks.BlockType.TREATED_PLANK));
        }
    }

    /**
     * Pyrolyse recipes
     */
    private static void registerPyrolyseOvenRecipes() {
        // Logs ================================================

        // Charcoal Byproducts
        PYROLYSE_RECIPES.recipeBuilder().circuitMeta(4)
                .input(log, Wood, 16)
                .fluidInputs(Nitrogen.getFluid(1000))
                .outputs(new ItemStack(Items.COAL, 20, 1))
                .fluidOutputs(CharcoalByproducts.getFluid(4000))
                .duration(320).EUt(96)
                .buildAndRegister();

        // Wood Tar
        PYROLYSE_RECIPES.recipeBuilder().circuitMeta(9)
                .input(log, Wood, 16)
                .outputs(new ItemStack(Items.COAL, 20, 1))
                .fluidOutputs(WoodTar.getFluid(1500))
                .duration(640).EUt(64)
                .buildAndRegister();

        PYROLYSE_RECIPES.recipeBuilder().circuitMeta(10)
                .input(log, Wood, 16)
                .fluidInputs(Nitrogen.getFluid(1000))
                .outputs(new ItemStack(Items.COAL, 20, 1))
                .fluidOutputs(WoodTar.getFluid(1500))
                .duration(320).EUt(96)
                .buildAndRegister();

        // Wood Gas
        PYROLYSE_RECIPES.recipeBuilder().circuitMeta(5)
                .input(log, Wood, 16)
                .outputs(new ItemStack(Items.COAL, 20, 1))
                .fluidOutputs(WoodGas.getFluid(1500))
                .duration(640).EUt(64)
                .buildAndRegister();

        PYROLYSE_RECIPES.recipeBuilder().circuitMeta(6)
                .input(log, Wood, 16)
                .fluidInputs(Nitrogen.getFluid(1000))
                .outputs(new ItemStack(Items.COAL, 20, 1))
                .fluidOutputs(WoodGas.getFluid(1500))
                .duration(320).EUt(96)
                .buildAndRegister();

        // Wood Vinegar
        PYROLYSE_RECIPES.recipeBuilder().circuitMeta(7)
                .input(log, Wood, 16)
                .outputs(new ItemStack(Items.COAL, 20, 1))
                .fluidOutputs(WoodVinegar.getFluid(3000))
                .duration(640).EUt(64)
                .buildAndRegister();

        PYROLYSE_RECIPES.recipeBuilder().circuitMeta(8)
                .input(log, Wood, 16)
                .fluidInputs(Nitrogen.getFluid(1000))
                .outputs(new ItemStack(Items.COAL, 20, 1))
                .fluidOutputs(WoodVinegar.getFluid(3000))
                .duration(320).EUt(96)
                .buildAndRegister();

        // Creosote
        PYROLYSE_RECIPES.recipeBuilder().circuitMeta(1)
                .input(log, Wood, 16)
                .outputs(new ItemStack(Items.COAL, 20, 1))
                .fluidOutputs(Creosote.getFluid(4000))
                .duration(640).EUt(64)
                .buildAndRegister();

        PYROLYSE_RECIPES.recipeBuilder().circuitMeta(2)
                .input(log, Wood, 16)
                .fluidInputs(Nitrogen.getFluid(1000))
                .outputs(new ItemStack(Items.COAL, 20, 1))
                .fluidOutputs(Creosote.getFluid(4000))
                .duration(320).EUt(96)
                .buildAndRegister();

        // Heavy Oil
        PYROLYSE_RECIPES.recipeBuilder().circuitMeta(3)
                .input(log, Wood, 16)
                .output(dust, Ash, 4)
                .fluidOutputs(OilHeavy.getFluid(200))
                .duration(320).EUt(192)
                .buildAndRegister();

        // Creosote
        PYROLYSE_RECIPES.recipeBuilder().circuitMeta(1)
                .input(gem, Coal, 16)
                .output(gem, Coke, 16)
                .fluidOutputs(Creosote.getFluid(8000))
                .duration(640).EUt(64)
                .buildAndRegister();

        PYROLYSE_RECIPES.recipeBuilder().circuitMeta(2)
                .input(gem, Coal, 16)
                .fluidInputs(Nitrogen.getFluid(1000))
                .output(gem, Coke, 16)
                .fluidOutputs(Creosote.getFluid(8000))
                .duration(320).EUt(96)
                .buildAndRegister();

        PYROLYSE_RECIPES.recipeBuilder().circuitMeta(1)
                .input(block, Coal, 8)
                .output(block, Coke, 8)
                .fluidOutputs(Creosote.getFluid(32000))
                .duration(2560).EUt(64)
                .buildAndRegister();

        PYROLYSE_RECIPES.recipeBuilder().circuitMeta(2)
                .input(block, Coal, 8)
                .fluidInputs(Nitrogen.getFluid(1000))
                .output(block, Coke, 8)
                .fluidOutputs(Creosote.getFluid(32000))
                .duration(1280).EUt(96)
                .buildAndRegister();

        // Biomass
        PYROLYSE_RECIPES.recipeBuilder().EUt(10).duration(200)
                .input(BIO_CHAFF)
                .circuitMeta(2)
                .fluidInputs(Water.getFluid(1500))
                .fluidOutputs(FermentedBiomass.getFluid(1500))
                .buildAndRegister();

        PYROLYSE_RECIPES.recipeBuilder().EUt(10).duration(900)
                .input(BIO_CHAFF, 4)
                .circuitMeta(1)
                .fluidInputs(Water.getFluid(4000))
                .fluidOutputs(Biomass.getFluid(5000))
                .buildAndRegister();

        // Sugar to Charcoal
        PYROLYSE_RECIPES.recipeBuilder().circuitMeta(1)
                .input(dust, Sugar, 24)
                .output(dust, Charcoal, 12)
                .fluidOutputs(Water.getFluid(6000))
                .duration(320).EUt(64)
                .buildAndRegister();

        PYROLYSE_RECIPES.recipeBuilder().circuitMeta(2)
                .input(dust, Sugar, 24)
                .fluidInputs(Nitrogen.getFluid(500))
                .output(dust, Charcoal, 12)
                .fluidOutputs(Water.getFluid(6000))
                .duration(160).EUt(96)
                .buildAndRegister();

        // COAL GAS ============================================

        // From Log
        PYROLYSE_RECIPES.recipeBuilder().circuitMeta(20)
                .input(log, Wood, 16)
                .fluidInputs(Steam.getFluid(1000))
                .outputs(new ItemStack(Items.COAL, 20, 1))
                .fluidOutputs(CoalGas.getFluid(2000))
                .duration(640).EUt(64)
                .buildAndRegister();

        // From Coal
        PYROLYSE_RECIPES.recipeBuilder().circuitMeta(22)
                .input(gem, Coal, 16)
                .fluidInputs(Steam.getFluid(1000))
                .output(gem, Coke, 16)
                .fluidOutputs(CoalGas.getFluid(4000))
                .duration(320).EUt(96)
                .buildAndRegister();

        PYROLYSE_RECIPES.recipeBuilder().circuitMeta(22)
                .input(block, Coal, 8)
                .fluidInputs(Steam.getFluid(4000))
                .output(block, Coke, 8)
                .fluidOutputs(CoalGas.getFluid(16000))
                .duration(1280).EUt(96)
                .buildAndRegister();

        // COAL TAR ============================================
        PYROLYSE_RECIPES.recipeBuilder().circuitMeta(8)
                .inputs(new ItemStack(Items.COAL, 32, 1))
                .chancedOutput(dust, Ash, 5000, 0)
                .fluidOutputs(CoalTar.getFluid(1000))
                .duration(640).EUt(64)
                .buildAndRegister();

        PYROLYSE_RECIPES.recipeBuilder().circuitMeta(8)
                .inputs(new ItemStack(Items.COAL, 12))
                .chancedOutput(dust, DarkAsh, 5000, 0)
                .fluidOutputs(CoalTar.getFluid(3000))
                .duration(320).EUt(96)
                .buildAndRegister();

        PYROLYSE_RECIPES.recipeBuilder().circuitMeta(8)
                .input(gem, Coke, 8)
                .chancedOutput(dust, Ash, 7500, 0)
                .fluidOutputs(CoalTar.getFluid(4000))
                .duration(320).EUt(96)
                .buildAndRegister();
    }

    public static void registerTree(ItemStack sapling, ItemStack log, ItemStack leaves, ItemStack fruit) {
        // 原木配方：不同工具产出不同数量
        TREE_GROWTH_RECIPES.recipeBuilder()
                .inputs(sapling)
                .notConsumable("toolAxe")
                .outputs(log)
                .EUt(32)
                .duration(200)
                .buildAndRegister();

        TREE_GROWTH_RECIPES.recipeBuilder()
                .inputs(sapling)
                .notConsumable("toolSaw")
                .outputs(log)
                .EUt(32)
                .duration(200)
                .buildAndRegister();

        TREE_GROWTH_RECIPES.recipeBuilder()
                .inputs(sapling)
                .notConsumable("toolBuzzsaw")
                .outputs(GTUtility.copy(2, log))
                .EUt(32)
                .duration(200)
                .buildAndRegister();

        TREE_GROWTH_RECIPES.recipeBuilder()
                .inputs(sapling)
                .notConsumable("toolChainsaw")
                .outputs(GTUtility.copy(4, log))
                .EUt(32)
                .duration(200)
                .buildAndRegister();

        // 树苗配方：剪刀 -> 4个同种树苗
        TREE_GROWTH_RECIPES.recipeBuilder()
                .inputs(sapling)
                .notConsumable("toolShears")
                .outputs(GTUtility.copy(4, sapling))
                .EUt(32)
                .duration(200)
                .buildAndRegister();

        // 树叶配方：剪线钳 -> 4个同种树叶
        TREE_GROWTH_RECIPES.recipeBuilder()
                .inputs(sapling)
                .notConsumable("toolWireCutter")
                .outputs(GTUtility.copy(4, leaves))
                .EUt(32)
                .duration(200)
                .buildAndRegister();

        // 果实配方：小刀 -> 果实
        if (WoodRecipeHelper.shouldRegisterFruitGrowth(fruit == null, fruit == null || fruit.isEmpty())) {
            TREE_GROWTH_RECIPES.recipeBuilder()
                    .inputs(sapling)
                    .notConsumable("toolKnife")
                    .outputs(GTUtility.copy(4, fruit))
                    .EUt(32)
                    .duration(200)
                    .buildAndRegister();
        }
    }
}
