package gregtech.common.command;

import gregtech.api.block.machines.MachineItemBlock;
import gregtech.api.items.materialitem.MetaPrefixItem;
import gregtech.api.items.metaitem.MetaItem;
import gregtech.api.items.metaitem.MetaItem.MetaValueItem;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.pipenet.block.material.BlockMaterialPipe;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.RecipeMap;
import gregtech.api.recipes.chance.output.impl.ChancedFluidOutput;
import gregtech.api.recipes.chance.output.impl.ChancedItemOutput;
import gregtech.api.recipes.ingredients.GTRecipeInput;
import gregtech.api.recipes.ingredients.IntCircuitIngredient;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.ore.OrePrefix;
import gregtech.api.util.GTLog;
import gregtech.api.util.GTUtility;
import gregtech.common.blocks.BlockCompressed;
import gregtech.common.blocks.BlockFrame;
import gregtech.common.items.MetaItems;

import net.minecraft.block.Block;
import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.Style;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.oredict.OreDictionary;

import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class CommandRecipeCheck extends CommandBase {

    @NotNull
    @Override
    public String getName() {
        return "recipecheck";
    }

    @NotNull
    @Override
    public String getUsage(@NotNull ICommandSender sender) {
        return "gregtech.command.util.recipecheck.usage";
    }

    @Override
    public void execute(@NotNull MinecraftServer server, @NotNull ICommandSender sender, @NotNull String[] args) {
        sender.sendMessage(new TextComponentTranslation("gregtech.command.recipecheck.begin"));

        Object2ObjectOpenHashMap<RecipeMap<?>, Object2ObjectOpenHashMap<Recipe, Set<Recipe>>> mismatchedRecipes = new Object2ObjectOpenHashMap<>();
        Object2ObjectOpenHashMap<RecipeMap<?>, Set<Recipe>> emptyInputRecipes = new Object2ObjectOpenHashMap<>();
        IntSet emptyOreDicts = new IntOpenHashSet();

        GTLog.logger.info("[Recipe Checker] Starting recipe issue check...");
        for (RecipeMap<?> recipeMap : RecipeMap.getRecipeMaps()) {
            mismatchedRecipes.put(recipeMap, new Object2ObjectOpenHashMap<>());
            emptyInputRecipes.put(recipeMap, new ObjectOpenHashSet<>());
            GTLog.logger.info("Checking Recipe Map: {}", recipeMap.unlocalizedName);
            for (Recipe currentRecipe : recipeMap.getRecipeList()) {
                // check for any empty or null inputs
                for (GTRecipeInput input : currentRecipe.getInputs()) {
                    if (input == null || input.getInputStacks().length == 0) {
                        emptyInputRecipes.get(recipeMap).add(currentRecipe);
                        if (input != null && input.isOreDict()) {
                            emptyOreDicts.add(input.getOreDict());
                        }
                    }
                }

                // set amount of itemstacks to Integer.MAX_VALUE to detect conflicts only occurring if batching the
                // recipe
                List<ItemStack> inputs = new ArrayList<>();
                for (GTRecipeInput input : currentRecipe.getInputs()) {
                    if (input == null) continue;
                    for (ItemStack stack : input.getInputStacks()) {
                        stack = stack.copy();
                        stack.setCount(Integer.MAX_VALUE);
                        inputs.add(stack);
                    }
                }

                List<FluidStack> fluidInputs = new ArrayList<>();
                for (GTRecipeInput fluidInput : currentRecipe.getFluidInputs()) {
                    if (fluidInput != null && fluidInput.getInputFluidStack() != null) {
                        fluidInputs.add(new FluidStack(fluidInput.getInputFluidStack(), Integer.MAX_VALUE));
                    }
                }

                Set<Recipe> collidingRecipeSet = recipeMap.findRecipeCollisions(
                        inputs, fluidInputs);

                if (collidingRecipeSet == null) {
                    GTLog.logger.error("This recipe returned null for findRecipeCollisions: {}",
                            prettyPrintRecipe(currentRecipe));
                    continue;
                }
                if (collidingRecipeSet.size() > 1) {
                    Object2ObjectOpenHashMap<Recipe, Set<Recipe>> conflictingRecipeMap = mismatchedRecipes
                            .get(recipeMap);
                    Set<Recipe> newCollisions = RecipeCheckHelper.deduplicateCollisions(
                            currentRecipe, collidingRecipeSet, conflictingRecipeMap);
                    if (!newCollisions.isEmpty()) {
                        conflictingRecipeMap.put(currentRecipe, newCollisions);
                    }
                }
            }
            if (mismatchedRecipes.get(recipeMap).isEmpty()) {
                GTLog.logger.info("No mismatched recipes found for recipe map: {}", recipeMap.unlocalizedName);
                mismatchedRecipes.remove(recipeMap);
            } else {
                GTLog.logger.error("Mismatched recipes found for recipe map: {}", recipeMap.unlocalizedName);
            }
            if (emptyInputRecipes.get(recipeMap).isEmpty()) {
                emptyInputRecipes.remove(recipeMap);
            } else {
                GTLog.logger.error("Recipes with empty inputs found in recipe map: {}", recipeMap.unlocalizedName);
            }
        }

        GTLog.logger.info("[Recipe Checker] Completed recipe check!");
        int count = 0;
        if (mismatchedRecipes.isEmpty()) {
            GTLog.logger.info("No recipe conflicts found in all recipe maps!");
        } else {
            count = RecipeCheckHelper.countTotalConflicts(mismatchedRecipes);
            GTLog.logger.info("[Recipe Checker] Found {} potential conflicts", count);
            for (Map.Entry<RecipeMap<?>, Object2ObjectOpenHashMap<Recipe, Set<Recipe>>> recipeMap : mismatchedRecipes
                    .entrySet()) {
                GTLog.logger.error(
                        "\n[In Recipe map] : \"{}\"", recipeMap.getKey().unlocalizedName);
                for (Map.Entry<Recipe, Set<Recipe>> reciper : mismatchedRecipes.get(recipeMap.getKey()).entrySet()) {
                    StringBuilder conflictingRecipes = new StringBuilder();
                    conflictingRecipes.append("\n[Tried matching]: ").append(prettyPrintRecipe(reciper.getKey()));
                    for (Recipe c : reciper.getValue()) {
                        conflictingRecipes.append("\n[Also Found]: ").append(prettyPrintRecipe(c));
                    }
                    GTLog.logger.error(conflictingRecipes.toString());
                }
            }
        }

        int emptyCount = 0;
        if (!emptyInputRecipes.isEmpty()) {
            emptyCount = RecipeCheckHelper.countEmptyInputRecipes(emptyInputRecipes);
            GTLog.logger.info("[Recipe Checker] Found {} recipes with empty inputs", emptyCount);
            for (Map.Entry<RecipeMap<?>, Set<Recipe>> recipeMap : emptyInputRecipes.entrySet()) {
                GTLog.logger.error("\n[In Recipe map] : \"{}\"", recipeMap.getKey().unlocalizedName);
                for (Recipe recipe : recipeMap.getValue()) {
                    GTLog.logger.error("\n" + prettyPrintRecipe(recipe));
                }
            }

            GTLog.logger.info("[Recipe Checker] Found {} empty oredicts", emptyOreDicts.size());
            if (emptyOreDicts.size() > 0) {
                StringBuilder oredicts = new StringBuilder();
                for (int dictID : emptyOreDicts) {
                    oredicts.append("\n").append(OreDictionary.getOreName(dictID));
                }
                GTLog.logger.error(oredicts.toString());
            }
        }

        if (mismatchedRecipes.size() == 0) {
            sender.sendMessage(new TextComponentTranslation("gregtech.command.recipecheck.end_no_conflicts")
                    .setStyle(new Style().setColor(TextFormatting.GREEN)));
        } else {
            sender.sendMessage(new TextComponentTranslation("gregtech.command.recipecheck.end", count));
        }
        if (emptyInputRecipes.size() != 0) {
            sender.sendMessage(new TextComponentTranslation("gregtech.command.recipecheck.end_empty_inputs", emptyCount,
                    emptyOreDicts.size()));
        }
    }

    public static String prettyPrintRecipe(Recipe recipe) {
        if (recipe == null) {
            return "null (Is something else going wrong?)\n";
        }
        StringBuilder output = new StringBuilder();
        output.append(RecipeCheckHelper.formatRecipeHeader(recipe.getEUt(), recipe.getDuration(), recipe.isHidden()));

        if (!recipe.getInputs().isEmpty()) {
            output.append("Item inputs:\n");
            for (GTRecipeInput ingredient : recipe.getInputs()) {
                output.append("    ")
                        .append(prettyPrintRecipeInput(ingredient))
                        .append("\n");
            }
        }

        if (!recipe.getFluidInputs().isEmpty()) {
            output.append("Fluid inputs:\n");
            for (GTRecipeInput fluid : recipe.getFluidInputs()) {
                String fluidName = (fluid == null || fluid.getInputFluidStack() == null)
                        ? "null"
                        : fluid.getInputFluidStack().getUnlocalizedName();
                int amount = fluid == null ? 0 : fluid.getAmount();
                output.append("    ")
                        .append(fluidName)
                        .append(" * ")
                        .append(amount)
                        .append("\n");
            }
        }

        if (!recipe.getOutputs().isEmpty()) {
            output.append("Item outputs:\n");
            for (ItemStack stack : recipe.getOutputs()) {
                output.append("    ")
                        .append(prettyPrintItemStack(stack))
                        .append("\n");
            }
        }

        if (!recipe.getChancedOutputs().getChancedEntries().isEmpty()) {
            output.append("Item chanced outputs:\n");
            for (ChancedItemOutput chanceEntry : recipe.getChancedOutputs().getChancedEntries()) {
                output.append(RecipeCheckHelper.formatChancedEntry(
                        prettyPrintItemStack(chanceEntry.getIngredient()),
                        chanceEntry.getChance(), chanceEntry.getChanceBoost()));
            }
        }

        if (!recipe.getFluidOutputs().isEmpty()) {
            output.append("Fluid outputs:\n");
            for (FluidStack fluid : recipe.getFluidOutputs()) {
                output.append("    ")
                        .append(fluid == null ? "null" : fluid.getUnlocalizedName())
                        .append(" * ")
                        .append(fluid == null ? 0 : fluid.amount)
                        .append("\n");
            }
        }

        if (!recipe.getChancedFluidOutputs().getChancedEntries().isEmpty()) {
            output.append("Fluid chanced outputs:\n");
            for (ChancedFluidOutput chanceEntry : recipe.getChancedFluidOutputs().getChancedEntries()) {
                FluidStack ingredient = chanceEntry.getIngredient();
                output.append(RecipeCheckHelper.formatChancedEntry(
                        ingredient == null ? "null" : ingredient.getUnlocalizedName(),
                        chanceEntry.getChance(), chanceEntry.getChanceBoost()));
            }
        }

        return output.toString();
    }

    public static String prettyPrintRecipeInput(GTRecipeInput recipeInput) {
        if (recipeInput == null) {
            return "null";
        }
        StringBuilder output = new StringBuilder();
        if (recipeInput.isOreDict()) {
            output.append("(OreDict: ")
                    .append("\"")
                    .append(OreDictionary.getOreName(recipeInput.getOreDict()))
                    .append("\")");
        }
        output.append(" { ");

        ItemStack[] matchingStacks = recipeInput.getInputStacks();

        for (ItemStack stack : matchingStacks) {
            output.append(" ")
                    .append(prettyPrintItemStack(stack))
                    .append(",");
        }
        if (matchingStacks.length > 0) {
            output.delete(output.lastIndexOf(","), output.length());
        }
        output.append(" } * ")
                .append(recipeInput.getAmount());
        return output.toString();
    }

    public static String prettyPrintItemStack(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return "EMPTY";
        }
        if (stack.getItem() instanceof MetaItem<?>metaItem) {
            MetaValueItem metaValueItem = metaItem.getItem(stack);
            if (metaValueItem == null) {
                if (metaItem instanceof MetaPrefixItem metaPrefixItem) {
                    Material material = metaPrefixItem.getMaterial(stack);
                    OrePrefix orePrefix = metaPrefixItem.getOrePrefix();
                    return "(MetaItem) OrePrefix: " + orePrefix.name + ", Material: " + material + " * " +
                            stack.getCount();
                }
            } else {
                if (MetaItems.INTEGRATED_CIRCUIT != null && MetaItems.INTEGRATED_CIRCUIT.isItemEqual(stack)) {
                    return "Config circuit #" + IntCircuitIngredient.getCircuitConfiguration(stack);
                }
                return "(MetaItem) " + metaValueItem.unlocalizedName + " * " + stack.getCount();
            }
        } else if (stack.getItem() instanceof MachineItemBlock) {
            MetaTileEntity mte = GTUtility.getMetaTileEntity(stack);
            if (mte != null) {
                return RecipeCheckHelper.formatMetaTileEntity(mte.metaTileEntityId.getNamespace(),
                        mte.metaTileEntityId.getPath(), stack.getCount());
            }
        } else {
            Block block = Block.getBlockFromItem(stack.getItem());
            String id = null;
            if (block instanceof BlockCompressed) {
                Material mat = ((BlockCompressed) block).getGtMaterial(stack);
                if (mat != null) {
                    id = "block" + mat.toCamelCaseString();
                }
            } else if (block instanceof BlockFrame) {
                Material mat = ((BlockFrame) block).getGtMaterial(stack);
                if (mat != null) {
                    id = "frame" + mat.toCamelCaseString();
                }
            } else if (block instanceof BlockMaterialPipe<?, ?, ?>blockMaterialPipe) {
                Material mat = blockMaterialPipe.getItemMaterial(stack);
                if (mat != null) {
                    id = blockMaterialPipe.getPrefix().name + mat.toCamelCaseString();
                }
            }

            if (id != null) {
                return "(MetaBlock) " + id + " * " + stack.getCount();
            }
        }
        ResourceLocation registryName = stack.getItem().getRegistryName();
        return RecipeCheckHelper.formatRawStack(
                registryName == null ? null : registryName.toString(),
                stack.getTranslationKey(), stack.getCount(), stack.getItemDamage());
    }
}
