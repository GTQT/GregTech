package gregtech.loaders.recipe;

import gregtech.api.GTValues;
import gregtech.api.GregTechAPI;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.recipes.RecipeBuilder;
import gregtech.api.recipes.RecipeMaps;
import gregtech.api.recipes.builders.SimpleRecipeBuilder;
import gregtech.api.recipes.category.RecipeCategories;
import gregtech.api.recipes.ingredients.nbtmatch.NBTCondition;
import gregtech.api.recipes.ingredients.nbtmatch.NBTMatcher;
import gregtech.api.recipes.ingredients.nbtmatch.NBTTagType;
import gregtech.api.unification.OreDictUnifier;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.info.MaterialFlags;
import gregtech.api.unification.material.properties.BlastProperty;
import gregtech.api.unification.material.properties.PropertyKey;
import gregtech.api.unification.ore.OrePrefix;
import gregtech.api.unification.stack.MaterialStack;
import gregtech.api.unification.stack.UnificationEntry;
import gregtech.api.util.GTUtility;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Tuple;

import com.google.common.collect.ImmutableList;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

import static gregtech.api.GTValues.L;
import static gregtech.api.GTValues.M;
import static gregtech.api.unification.material.info.MaterialFlags.EXPLOSIVE;
import static gregtech.api.unification.material.info.MaterialFlags.FLAMMABLE;
import static gregtech.api.unification.material.info.MaterialFlags.IS_MAGNETIC;
import static gregtech.api.unification.material.info.MaterialFlags.NO_SMELTING;

public class RecyclingRecipes {

    private static final NBTCondition RENAMED_NBT = NBTCondition.create(NBTTagType.COMPOUND, "display", "");
    private static final NBTCondition REPAIRCOST_NBT = NBTCondition.create(NBTTagType.INT, "RepairCost", "");

    // TODO - Fix recipe order with some things (noticed Hermetic Casings)
    // TODO - Figure out solution to LuV+ components
    // TODO - (to remember) Do NOT calculate any material component lists for circuits, they are simply totally lost
    // TODO - Work on durations and EUt's

    public static void init() {
        GregTechAPI.RECYCLING_MANAGER.iterate((itemAndMetadata, materialInfo) -> {
            registerRecyclingRecipes(itemAndMetadata.toItemStack(), materialInfo.getMaterials(), false, null);
        });
    }

    public static void registerRecyclingRecipes(ItemStack input, List<MaterialStack> components,
                                                boolean ignoreArcSmelting, @Nullable OrePrefix prefix) {
        List<MaterialStack> materials = RecyclingRecipeHelper.filterAndSortRecyclable(
                components, M / 9, material -> material.hasProperty(PropertyKey.DUST));

        // Exit if no Materials matching the above requirements exist.
        if (materials.isEmpty()) return;

        // Calculate the voltage multiplier based on if a Material has a Blast Property
        int voltageMultiplier = calculateVoltageMultiplier(components);

        if (prefix != OrePrefix.dust) {
            registerMaceratorRecycling(input, components, voltageMultiplier);
        }
        if (prefix != null) {
            registerExtractorRecycling(input, components, voltageMultiplier, prefix);
        }
        if (ignoreArcSmelting) return;

        if (components.size() == 1) {
            Material m = components.get(0).material;
            boolean hasIngot = m.hasProperty(PropertyKey.INGOT);
            boolean ingotSmeltsIntoSelf = hasIngot && OreDictUnifier.getPrefix(input) == OrePrefix.ingot &&
                    m.getProperty(PropertyKey.INGOT).getArcSmeltInto() == m;
            boolean dustMagnetic = prefix == OrePrefix.dust && m.hasFlag(IS_MAGNETIC);
            if (RecyclingRecipeHelper.shouldSkipSingleComponentArc(hasIngot, ingotSmeltsIntoSelf, dustMagnetic)) {
                return;
            }
        }
        registerArcRecycling(input, components, prefix);
    }

    private static void registerMaceratorRecycling(ItemStack input, List<MaterialStack> materials, int multiplier) {
        // Finalize the output list.
        List<ItemStack> outputs = finalizeOutputs(
                materials,
                RecipeMaps.MACERATOR_RECIPES.getMaxOutputs(),
                OreDictUnifier::getDust);

        // Exit if no valid Materials exist for this recycling Recipe.
        if (outputs.size() == 0) return;

        // Build the final Recipe.
        RecipeBuilder<SimpleRecipeBuilder> recipe = RecipeMaps.MACERATOR_RECIPES.recipeBuilder()
                .inputs(input.copy())
                .outputs(outputs)
                .duration(calculateDuration(outputs))
                .EUt(2 * multiplier)
                .category(RecipeCategories.MACERATOR_RECYCLING);

        cleanInputNBT(input, recipe);

        recipe.buildAndRegister();
    }

    private static void registerExtractorRecycling(ItemStack input, List<MaterialStack> materials, int multiplier,
                                                   @Nullable OrePrefix prefix) {
        // Handle simple materials separately
        if (prefix != null && prefix.secondaryMaterials.isEmpty()) {
            MaterialStack ms = OreDictUnifier.getMaterial(input);
            if (ms == null || ms.material == null) {
                return;
            }
            Material m = ms.material;
            if (m.hasProperty(PropertyKey.INGOT) && m.getProperty(PropertyKey.INGOT).getMacerateInto() != m) {
                m = m.getProperty(PropertyKey.INGOT).getMacerateInto();
            }
            if (!m.hasProperty(PropertyKey.FLUID) || m.getFluid() == null) {
                return;
            }
            if(m.hasFlags(MaterialFlags.NO_RECYCLING)){
                return;
            }
            if (prefix == OrePrefix.dust && m.hasProperty(PropertyKey.BLAST)) {
                return;
            }
            int fluidAmount = RecyclingRecipeHelper.computeExtractorFluidAmount(ms.amount, L, M);
            if (fluidAmount <= 0) {
                return;
            }
            long weighted = RecyclingRecipeHelper.accumulateWeightedDuration(0L, ms.amount, ms.material.getMass(), 1);
            RecipeMaps.EXTRACTOR_RECIPES.recipeBuilder()
                    .inputs(input.copy())
                    .fluidOutputs(m.getFluid(fluidAmount))
                    .duration(RecyclingRecipeHelper.computeRecyclingDuration(weighted, M))
                    .EUt(GTValues.VA[GTValues.LV] * multiplier)
                    .category(RecipeCategories.EXTRACTOR_RECYCLING)
                    .buildAndRegister();

            return;
        }

        // Find the first Material which can create a Fluid.
        // If no Material in the list can create a Fluid, return.
        MaterialStack fluidMs = materials.stream()
                .filter(ms -> ms.material.hasProperty(PropertyKey.FLUID) && ms.material.getFluid() != null)
                .findFirst().orElse(null);
        if (fluidMs == null) return;

        // Find the next MaterialStack, which will be the Item output.
        // This can sometimes be before the Fluid output in the list, so we have to
        // assume it can be anywhere in the list.
        MaterialStack itemMs = materials.stream().filter(ms -> !ms.material.equals(fluidMs.material)).findFirst()
                .orElse(null);

        // Calculate the duration based off of those two possible outputs.
        long weighted = RecyclingRecipeHelper.accumulateWeightedDuration(
                0L, fluidMs.amount, fluidMs.material.getMass(), 1);
        if (itemMs != null) {
            weighted = RecyclingRecipeHelper.accumulateWeightedDuration(
                    weighted, itemMs.amount, itemMs.material.getMass(), 1);
        }
        int fluidAmount = RecyclingRecipeHelper.computeExtractorFluidAmount(fluidMs.amount, L, M);
        if (fluidAmount <= 0) return;

        // Build the final Recipe.
        RecipeBuilder<?> extractorBuilder = RecipeMaps.EXTRACTOR_RECIPES.recipeBuilder()
                .inputs(input.copy())
                .fluidOutputs(fluidMs.material.getFluid(fluidAmount))
                .duration(RecyclingRecipeHelper.computeRecyclingDuration(weighted, M))
                .EUt(GTValues.VA[GTValues.LV] * multiplier)
                .category(RecipeCategories.EXTRACTOR_RECYCLING);

        // Null check the Item before adding it to the Builder.
        // - Try to output an Ingot, otherwise output a Dust.
        if (itemMs != null) {
            extractorBuilder.outputs(OreDictUnifier.getIngotOrDust(itemMs));
        }

        cleanInputNBT(input, extractorBuilder);
        extractorBuilder.buildAndRegister();
    }

    private static void registerArcRecycling(ItemStack input, List<MaterialStack> materials,
                                             @Nullable OrePrefix prefix) {
        // Block dusts from being arc'd instead of EBF'd
        MaterialStack ms = OreDictUnifier.getMaterial(input);
        if (prefix == OrePrefix.dust && ms != null && ms.material.hasProperty(PropertyKey.BLAST)) {
            return;
        } else if (prefix == OrePrefix.block) {
            if (ms != null && !ms.material.hasProperty(PropertyKey.GEM) && ms.material.hasProperty(PropertyKey.INGOT)) {
                Material arcSmeltInto = ms.material.getProperty(PropertyKey.INGOT).getArcSmeltInto();

                // Check results to see if the material does not arc smelt into itself
                MaterialStack materialOutput = getArcSmeltingResult(ms);

                if (materialOutput == null) {
                    return;
                }

                RecipeBuilder<?> builder;

                // short circuit. Assuming ingot if material is the same
                if (materialOutput.material == ms.material) {
                    ItemStack output = OreDictUnifier.get(OrePrefix.ingot, arcSmeltInto, 9);
                    builder = RecipeMaps.ARC_FURNACE_RECIPES.recipeBuilder()
                            .inputs(input.copy())
                            .outputs(output)
                            .duration(calculateDuration(Collections.singletonList(output)))
                            .EUt(GTValues.VA[GTValues.LV]);
                } else {
                    // Finalize the output List
                    List<ItemStack> outputs = finalizeOutputs(
                            Collections.singletonList(materialOutput),
                            RecipeMaps.ARC_FURNACE_RECIPES.getMaxOutputs(),
                            RecyclingRecipes::getArcIngotOrDust);

                    builder = RecipeMaps.ARC_FURNACE_RECIPES.recipeBuilder()
                            .inputs(input.copy())
                            .outputs(outputs)
                            .duration(calculateDuration(outputs))
                            .EUt(GTValues.VA[GTValues.LV]);
                }

                // separate special arc smelting recipes into the regular category
                // i.e. Iron -> Wrought Iron, Copper -> Annealed Copper
                if (ms.material.hasFlag(IS_MAGNETIC) || ms.material == arcSmeltInto) {
                    builder.category(RecipeCategories.ARC_FURNACE_RECYCLING);
                }
                builder.buildAndRegister();
            }
            return;
        }

        // Filter down the materials list.
        // - Map to the Arc Smelting result as defined below
        // - Combine any MaterialStacks that have the same Material
        materials = combineStacks(materials.stream()
                .map(RecyclingRecipes::getArcSmeltingResult)
                .filter(Objects::nonNull)
                .collect(Collectors.toList()));

        // Finalize the output List
        List<ItemStack> outputs = finalizeOutputs(
                materials,
                RecipeMaps.ARC_FURNACE_RECIPES.getMaxOutputs(),
                RecyclingRecipes::getArcIngotOrDust);

        // Exit if no valid outputs exist for this recycling Recipe.
        if (outputs.size() == 0) return;

        // Build the final Recipe.
        RecipeBuilder<SimpleRecipeBuilder> builder = RecipeMaps.ARC_FURNACE_RECIPES.recipeBuilder()
                .inputs(input.copy())
                .outputs(outputs)
                .duration(calculateDuration(outputs))
                .EUt(GTValues.VA[GTValues.LV]);

        if (needsRecyclingCategory(prefix, ms, outputs)) {
            // all other recipes are recycling here
            builder.category(RecipeCategories.ARC_FURNACE_RECYCLING);
        }

        cleanInputNBT(input, builder);
        builder.buildAndRegister();
    }

    private static boolean needsRecyclingCategory(@Nullable OrePrefix prefix, @Nullable MaterialStack inputStack,
                                                  @NotNull List<ItemStack> outputs) {
        // separate special arc smelting recipes into the regular category
        // i.e. Iron -> Wrought Iron, Copper -> Annealed Copper
        if (prefix == OrePrefix.nugget || prefix == OrePrefix.ingot || prefix == OrePrefix.block) {
            if (outputs.size() == 1) {
                UnificationEntry entry = OreDictUnifier.getUnificationEntry(outputs.get(0));
                if (entry != null && inputStack != null) {
                    Material material = inputStack.material;
                    if (!material.hasFlag(IS_MAGNETIC) && material.hasProperty(PropertyKey.INGOT)) {
                        // use default category for separation
                        return material.getProperty(PropertyKey.INGOT).getArcSmeltInto() != entry.material;
                    }
                }
            }
        }
        return true;
    }

    private static MaterialStack getArcSmeltingResult(MaterialStack materialStack) {
        Material material = materialStack.material;
        long amount = materialStack.amount;

        boolean hasGem = material.hasProperty(PropertyKey.GEM);
        boolean gemHasOxygen = hasGem && material.getMaterialComponents().stream()
                .anyMatch(stack -> stack.material == Materials.Oxygen);
        boolean gemHasCarbon = hasGem && !gemHasOxygen && material.getMaterialComponents().stream()
                .anyMatch(stack -> stack.material == Materials.Carbon);
        Material arcTarget = material.hasProperty(PropertyKey.INGOT) ?
                material.getProperty(PropertyKey.INGOT).getArcSmeltInto() : null;

        int rule = RecyclingRecipeHelper.selectArcSmeltRule(
                material.hasFlag(EXPLOSIVE),
                material.hasFlag(FLAMMABLE),
                hasGem, gemHasOxygen, gemHasCarbon,
                material.hasFlag(NO_SMELTING),
                arcTarget != null);
        if (rule == RecyclingRecipeHelper.ARC_NONE) {
            return null;
        }
        long outAmount = RecyclingRecipeHelper.computeArcSmeltAmount(rule, amount);
        if (rule == RecyclingRecipeHelper.ARC_ASH_DIV_16 || rule == RecyclingRecipeHelper.ARC_ASH_DIV_8) {
            return new MaterialStack(Materials.Ash, outAmount);
        }
        if (rule == RecyclingRecipeHelper.ARC_CARBON_DIV_8) {
            return new MaterialStack(Materials.Carbon, outAmount);
        }
        if (rule == RecyclingRecipeHelper.ARC_DARK_ASH_DIV_8) {
            return new MaterialStack(Materials.DarkAsh, outAmount);
        }
        if (rule == RecyclingRecipeHelper.ARC_TARGET) {
            return new MaterialStack(arcTarget, outAmount);
        }
        return materialStack;
    }

    private static ItemStack getArcIngotOrDust(@NotNull MaterialStack stack) {
        if (stack.material == Materials.Carbon) {
            return OreDictUnifier.getDust(stack);
        }
        return OreDictUnifier.getIngotOrDust(stack);
    }

    private static int calculateVoltageMultiplier(List<MaterialStack> materials) {
        // Gather the highest blast temperature of any material in the list
        int highestTemp = 0;
        for (MaterialStack ms : materials) {
            Material m = ms.material;
            if (m.hasProperty(PropertyKey.BLAST)) {
                BlastProperty prop = m.getProperty(PropertyKey.BLAST);
                if (prop.getBlastTemperature() > highestTemp) {
                    highestTemp = prop.getBlastTemperature();
                }
            } else if (m.hasFlag(IS_MAGNETIC) && m.hasProperty(PropertyKey.INGOT)) {
                Material smeltInto = m.getProperty(PropertyKey.INGOT).getSmeltingInto();
                if (smeltInto != null && smeltInto.hasProperty(PropertyKey.BLAST)) {
                    BlastProperty prop = smeltInto.getProperty(PropertyKey.BLAST);
                    if (prop.getBlastTemperature() > highestTemp) {
                        highestTemp = prop.getBlastTemperature();
                    }
                }
            }
        }
        return RecyclingRecipeHelper.computeVoltageMultiplier(highestTemp);
    }

    /**
     * This method calculates the duration for a recycling method. It:
     * - Sums the amount of material times the mass of the material for the List
     * - Divides that by M
     */
    private static int calculateDuration(List<ItemStack> materials) {
        long duration = 0;
        for (ItemStack is : materials) {
            MaterialStack ms = OreDictUnifier.getMaterial(is);
            if (ms != null) {
                duration = RecyclingRecipeHelper.accumulateWeightedDuration(
                        duration, ms.amount, ms.material.getMass(), is.getCount());
            }
        }
        return RecyclingRecipeHelper.computeRecyclingDuration(duration, M);
    }

    /**
     * Combines any matching Materials in the List into one MaterialStack
     */
    private static List<MaterialStack> combineStacks(List<MaterialStack> rawList) {
        return RecyclingRecipeHelper.combineMaterialAmounts(rawList);
    }

    private static List<ItemStack> finalizeOutputs(List<MaterialStack> materials, int maxOutputs,
                                                   Function<MaterialStack, ItemStack> toItemStackMapper) {
        // Map of ItemStack, Long to properly sort by the true material amount for outputs
        List<Tuple<ItemStack, MaterialStack>> outputs = new ArrayList<>();

        for (MaterialStack ms : materials) {
            ItemStack stack = toItemStackMapper.apply(ms);
            if (stack.isEmpty()) continue;
            if (stack.getCount() > RecyclingRecipeHelper.MAX_STACK_SIZE) {
                UnificationEntry entry = OreDictUnifier.getUnificationEntry(stack);
                if (entry != null) { // should always be true
                    OrePrefix prefix = entry.orePrefix;

                    // These are the highest forms that a Material can have (for Ingot and Dust, respectively),
                    // so simply split the stacks and continue.
                    if (prefix == OrePrefix.block || prefix == OrePrefix.dust) {
                        splitStacks(outputs, stack, entry);
                    } else {
                        // Attempt to split and to shrink the stack, and choose the option that creates the
                        // "larger" single stack, in terms of raw material amount.
                        List<Tuple<ItemStack, MaterialStack>> split = new ArrayList<>();
                        List<Tuple<ItemStack, MaterialStack>> shrink = new ArrayList<>();
                        splitStacks(split, stack, entry);
                        shrinkStacks(shrink, stack, entry);

                        if (shrink.isEmpty() || (!split.isEmpty() &&
                                split.get(0).getSecond().amount > shrink.get(0).getSecond().amount)) {
                            outputs.addAll(split);
                        } else {
                            outputs.addAll(shrink);
                        }
                    }
                }
            } else {
                outputs.add(new Tuple<>(stack, ms));
            }
        }

        List<Tuple<ItemStack, MaterialStack>> prioritized = RecyclingRecipeHelper.prioritizeAndLimitOutputs(
                outputs,
                tuple -> tuple.getSecond().material,
                tuple -> tuple.getSecond().amount,
                RecyclingRecipes::isAshMaterial,
                maxOutputs);

        List<ItemStack> returnValues = new ArrayList<>(prioritized.size());
        for (Tuple<ItemStack, MaterialStack> tuple : prioritized) {
            returnValues.add(tuple.getFirst());
        }
        return returnValues;
    }

    private static void splitStacks(List<Tuple<ItemStack, MaterialStack>> list, ItemStack originalStack,
                                    UnificationEntry entry) {
        long unitAmount = entry.orePrefix.getMaterialAmount(entry.material);
        for (int chunk : RecyclingRecipeHelper.splitCountChunks(originalStack.getCount())) {
            list.add(new Tuple<>(GTUtility.copy(chunk, originalStack),
                    new MaterialStack(entry.material, unitAmount * chunk)));
        }
    }

    private static final List<OrePrefix> DUST_ORDER = ImmutableList.of(OrePrefix.dust, OrePrefix.dustSmall,
            OrePrefix.dustTiny);
    private static final List<OrePrefix> INGOT_ORDER = ImmutableList.of(OrePrefix.block, OrePrefix.ingot,
            OrePrefix.nugget);

    private static void shrinkStacks(List<Tuple<ItemStack, MaterialStack>> list, ItemStack originalStack,
                                     UnificationEntry entry) {
        Material material = entry.material;
        long materialAmount = originalStack.getCount() * entry.orePrefix.getMaterialAmount(material);

        // noinspection ConstantConditions
        final List<OrePrefix> chosenList = material.hasProperty(PropertyKey.INGOT) ? INGOT_ORDER : DUST_ORDER;
        OrePrefix largePrefix = chosenList.get(0);
        OrePrefix mediumPrefix = chosenList.get(1);
        OrePrefix smallestPrefix = chosenList.get(2);
        long largeUnit = largePrefix.getMaterialAmount(material);
        long mediumUnit = mediumPrefix.getMaterialAmount(material);
        long smallUnit = smallestPrefix.getMaterialAmount(material);

        int[] counts = RecyclingRecipeHelper.computeShrunkTierCounts(materialAmount, largeUnit, mediumUnit, smallUnit);

        if (counts[0] > 0) {
            splitStacks(list, OreDictUnifier.get(largePrefix, material, counts[0]),
                    new UnificationEntry(largePrefix, material));
        }
        if (counts[1] > 0) {
            list.add(new Tuple<>(OreDictUnifier.get(mediumPrefix, material, counts[1]),
                    new MaterialStack(material, mediumUnit * counts[1])));
        }
        if (counts[2] > 0) {
            list.add(new Tuple<>(OreDictUnifier.get(smallestPrefix, material, counts[2]),
                    new MaterialStack(material, smallUnit * counts[2])));
        }
    }

    private static boolean isAshMaterial(Material material) {
        return material == Materials.Ash || material == Materials.DarkAsh || material == Materials.Carbon;
    }

    /**
     * Performs various NBT matching on the provided input and adds the result to the provided RecipeBuilder
     *
     * @param input   The input itemStack
     * @param builder The RecipeBuilder to add the NBT condition to
     */
    private static void cleanInputNBT(ItemStack input, RecipeBuilder<?> builder) {
        // Ignore String tag from naming machines
        MetaTileEntity mte = GTUtility.getMetaTileEntity(input);
        if (mte != null) {
            builder.clearInputs();
            // Don't use ANY to avoid issues with Drums, Super Chests, and other MTEs that hold an inventory
            builder.inputNBT(mte, NBTMatcher.NOT_PRESENT_OR_HAS_KEY, RENAMED_NBT);
        }

        Item inputItem = input.getItem();
        // Check to see if we can recycle tools. Only allow Tools at full durability
        if (inputItem.isDamageable()) {
            if (inputItem.getDamage(input) == 0) {
                builder.clearInputs();
                builder.inputNBT(inputItem, NBTMatcher.NOT_PRESENT_OR_HAS_KEY, REPAIRCOST_NBT);
            }
        }
    }
}
