package gregtech.integration.chisel.recipes;

import gregtech.api.recipes.GTRecipeHandler;
import gregtech.api.recipes.ModHandler;
import gregtech.api.recipes.RecipeMaps;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.stack.UnificationEntry;
import gregtech.api.util.Mods;
import gregtech.common.ConfigHolder;
import gregtech.common.blocks.BlockLamp;
import gregtech.common.blocks.MetaBlocks;
import gregtech.integration.chisel.ChiselUtil;
import gregtech.integration.chisel.ModUtility;
import gregtech.loaders.recipe.MetaTileEntityLoader;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.ItemStack;

import team.chisel.api.carving.ICarvingGroup;
import team.chisel.common.carving.Carving;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.IntStream;

import static gregtech.api.GTValues.ULV;
import static gregtech.api.GTValues.VH;
import static gregtech.api.unification.ore.OrePrefix.toolHeadBuzzSaw;
import static gregtech.integration.chisel.loaders.ChiselMachineRegistration.AUTO_CHISEL;
import static gregtech.loaders.recipe.CraftingComponent.CIRCUIT;
import static gregtech.loaders.recipe.CraftingComponent.HULL;
import static gregtech.loaders.recipe.CraftingComponent.MOTOR;
import static gregtech.loaders.recipe.CraftingComponent.SENSOR;

public class ChiselBlocksRecipe {

    public static void init() {
        // Bookshelf
        GTRecipeHandler.removeRecipesByInputs(RecipeMaps.ASSEMBLER_RECIPES, new ItemStack(Blocks.PLANKS, 6, 0),
                new ItemStack(Items.BOOK, 3));
        String[] bookshelf = new String[] { "oak", "spruce", "birch", "jungle", "acacia", "darkoak" };
        for (int i = 0; i < bookshelf.length; i++) {
            ChiselUtil.addGroup(ChiselRecipeHelper.bookshelfGroupName(bookshelf[i]));
            RecipeMaps.ASSEMBLER_RECIPES.recipeBuilder()
                    .inputs(new ItemStack(Blocks.PLANKS, 6, i))
                    .inputs(new ItemStack(Items.BOOK, 3))
                    .outputs(ModUtility.getModItem(Mods.Names.CHISEL, "bookshelf_" + bookshelf[i]))
                    .duration(100).EUt(VH[ULV])
                    .buildAndRegister();
        }

        // Material Blocks
        if (ConfigHolder.recipes.disableManualCompression) {
            Arrays.asList("charcoal_uncraft", "diamond", "emerald", "redstone", "coal", "uncraft_blocksilver",
                    "uncraft_blocklead", "uncraft_blocktin", "uncraft_blocksteel", "uncraft_blockplatinum",
                    "uncraft_blockiron", "uncraft_blockaluminium", "uncraft_blockcobalt", "uncraft_blocknickel",
                    "uncraft_blockelectrum", "uncraft_blockuranium", "uncraft_blockcopper", "uncraft_blockbronze",
                    "uncraft_blockinvar", "uncraft_blockgold").forEach(
                    block -> ModHandler
                            .removeRecipeByName(Mods.Chisel.getResource(block)));
        }

        // Glass Panes
        if (ConfigHolder.recipes.hardGlassRecipes) {
            Arrays.asList("glass/terrain-glassbubble", "glass/terrain-glassnoborder", "glass/terrain-glassshale",
                    "glass/terrain-glass-thingrid", "glass/chinese", "glass/japanese", "glass/terrain-glassdungeon",
                    "glass/terrain-glasslight", "glass/terrain-glass-ornatesteel", "glass/terrain-glass-screen",
                    "glass/terrain-glass-steelframe", "glass/terrain-glassstone", "glass/terrain-glassstreak",
                    "glass/terrain-glass-thickgrid", "glass/a1-glasswindow-ironfencemodern", "glass/chrono",
                    "glass/chinese2", "glass/japanese2").forEach(
                    block -> ModHandler
                            .removeRecipeByName(Mods.Chisel.getResource(block)));
        }

        // Auto Chisel
        ModHandler.removeRecipeByName(Mods.Chisel.getResource("autochisel"));
        ModHandler.addShapelessRecipe("normal_auto_chisel",
                ModUtility.getModItem(Mods.Names.CHISEL, "auto_chisel", 1),
                AUTO_CHISEL[2].getStackForm());
        ModHandler.addShapelessRecipe("ceu_auto_chisel", AUTO_CHISEL[2].getStackForm(),
                ModUtility.getModItem(Mods.Names.CHISEL, "auto_chisel", 1));
        MetaTileEntityLoader.registerMachineRecipe(true, AUTO_CHISEL,
                "BSB", "THT", "MCM",
                'B', new UnificationEntry(toolHeadBuzzSaw, Materials.Invar),
                'S', SENSOR,
                'T', "craftChisel",
                'H', HULL,
                'M', MOTOR,
                'C', CIRCUIT);

        // Lamp

        if (Mods.ProjectRedIllumination.isModLoaded()) {
            IntStream.range(0, 32)
                    .mapToObj(i -> ModUtility.getModItem(Mods.Names.PROJECT_RED_ILLUMINATION, "lamp", 1, i))
                    .forEach(ModHandler::removeRecipeByOutput);
        }

        int i = 0;
        while (i < Materials.CHEMICAL_DYES.length) {
            EnumDyeColor color = EnumDyeColor.byMetadata(i);
            EnumDyeColor dyeColor = EnumDyeColor.values()[i];
            String lampGroup = ChiselRecipeHelper.lampGroupName(dyeColor, false);
            BlockLamp lamp = MetaBlocks.LAMPS.get(color);

            ChiselUtil.addGroup(lampGroup);
            {
                int lampMeta = 0;
                while (lampMeta < lamp.getItemMetadataStates()) {
                    if (Mods.ProjectRedIllumination.isModLoaded()) {
                        ChiselUtil.addVariation(lampGroup,
                                ModUtility.getModItem(Mods.Names.PROJECT_RED_ILLUMINATION, "lamp", 1, i));
                        ChiselUtil.addVariation(lampGroup,
                                ModUtility.getModItem(Mods.Names.PROJECT_RED_ILLUMINATION, "lamp", 1, i + 16));
                    }
                    ChiselUtil.addVariation(lampGroup, new ItemStack(lamp, 1, lampMeta));
                    lampMeta++;
                }
            }

            lamp = MetaBlocks.BORDERLESS_LAMPS.get(color);
            String borderlessGroup = ChiselRecipeHelper.lampGroupName(dyeColor, true);
            ChiselUtil.addGroup(borderlessGroup);
            int lampMeta = 0;
            while (lampMeta < lamp.getItemMetadataStates()) {
                ChiselUtil.addVariation(borderlessGroup, new ItemStack(lamp, 1, lampMeta));
                lampMeta++;
            }
            i++;
        }

    }

    public static void registerAluminiumOreMapping() {
        ICarvingGroup group = Carving.chisel.getGroup("blockAluminum");
        if (group != null) {
            Carving.chisel.setOreName(group, "blockAluminium");
        }
    }

    public static void registerAutoChiselRecipe() {
        // GregTech IMC creates OreDict-based groups (e.g. "blockCoalCoke") that overlap
        // with Chisel's built-in groups (e.g. "block_coal_coke"), so track globally to
        // avoid registering duplicate recipes across groups.
        Set<String> registeredRecipes = new HashSet<>();

        for (String groupName : Carving.chisel.getSortedGroupNames()) {
            ICarvingGroup group = Carving.chisel.getGroup(groupName);
            if (group == null) continue;

            ChiselRecipeHelper.forEachUniqueAutoChiselPair(
                    Carving.chisel.getItemsForChiseling(group),
                    registeredRecipes,
                    (input, target) -> RecipeMaps.AUTO_CHISEL_RECIPES.recipeBuilder()
                            .inputs(input.copy())
                            .notConsumable(target.copy())
                            .outputs(target.copy())
                            .duration(10).EUt(VH[ULV])
                            .buildAndRegister());
        }
    }
}
