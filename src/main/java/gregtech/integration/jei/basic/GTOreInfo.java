package gregtech.integration.jei.basic;

import gregtech.api.unification.OreDictUnifier;
import gregtech.api.unification.material.Material;
import gregtech.api.util.FileUtility;
import gregtech.api.util.GTUtility;
import gregtech.api.util.Mods;
import gregtech.api.worldgen.config.FillerConfigUtils;
import gregtech.api.worldgen.config.OreDepositDefinition;
import gregtech.api.worldgen.filler.BlockFiller;
import gregtech.api.worldgen.filler.FillerEntry;
import gregtech.api.worldgen.filler.LayeredBlockFiller;
import gregtech.api.worldgen.populator.FluidBallPopulator;
import gregtech.api.worldgen.populator.FluidSpringPopulator;
import gregtech.api.worldgen.populator.IVeinPopulator;
import gregtech.api.worldgen.populator.SurfaceBlockPopulator;
import gregtech.api.worldgen.populator.SurfaceRockPopulator;
import gregtech.common.blocks.BlockOre;
import gregtech.integration.jei.utils.JEIResourceDepositCategoryUtils;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.resources.I18n;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.world.biome.Biome;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.IFluidBlock;

import com.google.common.collect.ImmutableList;
import mezz.jei.api.ingredients.IIngredients;
import mezz.jei.api.ingredients.VanillaTypes;
import mezz.jei.api.recipe.IRecipeWrapper;
import org.apache.commons.lang3.tuple.Pair;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.function.Function;

import static gregtech.api.GTValues.M;

public class GTOreInfo implements IRecipeWrapper {

    private final OreDepositDefinition definition;
    private final int maxHeight;
    private final int minHeight;
    private final String name;
    private final String description;
    private final int weight;
    private final IVeinPopulator veinPopulator;
    private final BlockFiller blockFiller;
    private final List<List<ItemStack>> groupedInputsAsItemStacks = new ArrayList<>();
    private final List<List<ItemStack>> groupedOutputsAsItemStacks;
    private final Function<Biome, Integer> biomeFunction;
    private final List<Integer> oreWeights = new ArrayList<>();
    private int totalWeight = 0;

    public GTOreInfo(OreDepositDefinition definition) {
        this.definition = definition;

        boolean cubicChunks = Mods.CubicChunks.isModLoaded();
        this.maxHeight = OreVeinMathHelper.resolveMaxHeight(definition.getMaximumHeight(), cubicChunks);
        this.minHeight = OreVeinMathHelper.resolveMinHeight(definition.getMinimumHeight(), cubicChunks);

        // Get the Name and trim unneeded information
        if (definition.getAssignedName() == null) {
            this.name = FileUtility.trimFileName(definition.getDepositName());
        } else {
            this.name = definition.getAssignedName();
        }

        this.description = definition.getDescription();

        this.weight = definition.getWeight();

        // Find the Vein Populator and use it to define the Surface Indicator
        veinPopulator = definition.getVeinPopulator();
        ItemStack identifierStack = findSurfaceBlock(veinPopulator);

        this.blockFiller = definition.getBlockFiller();

        this.biomeFunction = definition.getBiomeWeightModifier();

        // Group the input ores and the Surface Identifier
        List<ItemStack> generatedBlocksAsItemStacks = findComponentBlocksAsItemStacks();
        groupedInputsAsItemStacks.add(generatedBlocksAsItemStacks);
        groupedInputsAsItemStacks.add(Collections.singletonList(identifierStack));

        // Different behavior if this is a Layered Vein
        if (blockFiller instanceof LayeredBlockFiller) {
            groupedOutputsAsItemStacks = getLayeredVeinOutputStacks();
        } else {
            // Group the output Ores
            groupedOutputsAsItemStacks = findUniqueBlocksAsItemStack(generatedBlocksAsItemStacks);
        }

        // Generate list of weights for overlay text
        List<FillerEntry> fillerEntries = blockFiller.getAllPossibleStates();
        for (FillerEntry entries : fillerEntries) {
            if (entries != null && entries.getEntries() != null && !entries.getEntries().isEmpty()) {
                for (Pair<Integer, FillerEntry> entry : entries.getEntries()) {
                    totalWeight += entry.getKey();
                }
            }
        }

        if (!fillerEntries.isEmpty() && fillerEntries.get(0) != null && fillerEntries.get(0).getEntries() != null) {
            List<Integer> rawWeights = new ArrayList<>();
            for (Pair<Integer, FillerEntry> pair : fillerEntries.get(0).getEntries()) {
                rawWeights.add(pair.getKey());
            }
            oreWeights.addAll(OreVeinMathHelper.computeOreWeightPercents(rawWeights, totalWeight, getOutputCount()));
        }
    }

    @Override
    public void getIngredients(IIngredients ingredients) {
        ingredients.setInputLists(VanillaTypes.ITEM, groupedInputsAsItemStacks);
        ingredients.setOutputLists(VanillaTypes.ITEM, groupedOutputsAsItemStacks);
    }

    // Finds the possible blocks from the Filler definition, and returns them as ItemStacks.
    public List<ItemStack> findComponentBlocksAsItemStacks() {
        Collection<IBlockState> containedStates = new ArrayList<>();
        List<ItemStack> containedBlocksAsItemStacks = new ArrayList<>();

        // Find all possible states in the Filler.
        // Needed because one generation option returns all possible blockStates.
        blockFiller.getAllPossibleStates().forEach(e -> getPossibleStates(e, containedStates));

        // Check to see if we are dealing with a fluid generation case, before transforming states.
        if (veinPopulator instanceof FluidSpringPopulator || veinPopulator instanceof FluidBallPopulator) {
            for (IBlockState state : containedStates) {
                Block temp = state.getBlock();
                if (temp instanceof IFluidBlock) {
                    Fluid fluid = ((IFluidBlock) temp).getFluid();
                    FluidStack fStack = new FluidStack(fluid, 1000);
                    ItemStack stack = FluidUtil.getFilledBucket(fStack);
                    containedBlocksAsItemStacks.add(stack);
                }
            }
        } else {
            // Transform the list of BlockStates to a list of ItemStacks.
            getStacksFromStates(containedStates, containedBlocksAsItemStacks);
        }
        return containedBlocksAsItemStacks;
    }

    private static Collection<IBlockState> getPossibleStates(FillerEntry entry, Collection<IBlockState> collection) {
        for (IBlockState state : entry.getPossibleResults()) {
            if (state.getBlock() instanceof BlockOre) {
                if (!state.getValue(((BlockOre) state.getBlock()).STONE_TYPE).shouldBeDroppedAsItem) {
                    continue;
                }
            }
            collection.add(state);
        }
        return collection;
    }

    private static List<ItemStack> getStacksFromStates(Collection<IBlockState> states, List<ItemStack> list) {
        for (IBlockState state : states) {
            list.add(GTUtility.toItem(state));
        }
        return list;
    }

    private List<List<ItemStack>> getLayeredVeinOutputStacks() {
        // We can assume we are a LayeredBlockFiller.
        LayeredBlockFiller filler = (LayeredBlockFiller) blockFiller;
        return ImmutableList.of(
                getStacksFromStates(getPossibleStates(filler.getPrimary(), new ArrayList<>()), new ArrayList<>()),
                getStacksFromStates(getPossibleStates(filler.getSecondary(), new ArrayList<>()), new ArrayList<>()),
                getStacksFromStates(getPossibleStates(filler.getBetween(), new ArrayList<>()), new ArrayList<>()),
                getStacksFromStates(getPossibleStates(filler.getSporadic(), new ArrayList<>()), new ArrayList<>()));
    }

    // Condenses the List of ores down to group together ores that share the same material but only vary in stone type.
    public List<List<ItemStack>> findUniqueBlocksAsItemStack(List<ItemStack> itemList) {
        boolean singleGroup = veinPopulator instanceof FluidSpringPopulator ||
                veinPopulator instanceof FluidBallPopulator;
        return OreVeinMathHelper.groupByConsecutiveKey(itemList, ItemStack::getItem, singleGroup);
    }

    // Finds the generated surface block or material. In the case of Fluid generation, finds a bucket of the fluid.
    public static ItemStack findSurfaceBlock(IVeinPopulator veinPopulator) {
        Material mat;
        IBlockState state;
        ItemStack stack = new ItemStack(Items.AIR);
        FluidStack fStack;

        // Surface rock Support
        if (veinPopulator instanceof SurfaceRockPopulator) {
            mat = ((SurfaceRockPopulator) veinPopulator).getMaterial();
            // Create a Tiny Dust for the Identifier.
            stack = OreDictUnifier.getDust(mat.multiply(M / 9));
            return stack.isEmpty() ? new ItemStack(Items.AIR) : stack;
        }
        // Surface Block support
        else if (veinPopulator instanceof SurfaceBlockPopulator) {
            state = ((SurfaceBlockPopulator) veinPopulator).getBlockState();
            stack = GTUtility.toItem(state);
            return stack;
        }
        // Fluid generation support
        else if (veinPopulator instanceof FluidSpringPopulator) {
            state = ((FluidSpringPopulator) veinPopulator).getFluidState();
            if (state != null && state.getBlock() instanceof IFluidBlock fluidBlock) {
                Fluid fluid = fluidBlock.getFluid();
                fStack = new FluidStack(fluid, 1000);
                stack = FluidUtil.getFilledBucket(fStack);
                return stack;
            }
        }
        else if (veinPopulator instanceof FluidBallPopulator) {
            state = ((FluidBallPopulator) veinPopulator).getFluidState();
            if (state != null && state.getBlock() instanceof IFluidBlock fluidBlock) {
                Fluid fluid = fluidBlock.getFluid();
                fStack = new FluidStack(fluid, 1000);
                stack = FluidUtil.getFilledBucket(fStack);
                return stack;
            }
        }
        // No defined surface rock.
        return stack;
    }

    // Creates a tooltip based on the specific slots
    public void addTooltip(int slotIndex, boolean input, Object ingredient, List<String> tooltip) {
        // Only add the Biome Information to the selected Ore
        if (slotIndex == 0) {
            tooltip.addAll(JEIResourceDepositCategoryUtils.createSpawnPageBiomeTooltip(biomeFunction, weight));
            if (description != null) {
                tooltip.add(description);
            }
        }
        // Surface Indicator slot
        else if (slotIndex == 1) {
            // Only add the special tooltip to the Material rock piles
            if (veinPopulator instanceof SurfaceRockPopulator) {
                tooltip.add(I18n.format("gregtech.jei.ore.surface_rock_1"));
                tooltip.add(I18n.format("gregtech.jei.ore.surface_rock_2"));
            }
        } else {
            if (blockFiller instanceof LayeredBlockFiller) {
                tooltip.addAll(createOreLayeringTooltip(slotIndex));
            } else {
                tooltip.addAll(createOreWeightingTooltip(slotIndex));
            }
        }
    }

    // Creates a tooltip show the weighting of the individual ores in the ore vein
    public List<String> createOreWeightingTooltip(int slotIndex) {
        List<String> tooltip = new ArrayList<>();
        List<FillerEntry> fillerEntries = blockFiller.getAllPossibleStates();

        for (FillerEntry entry : fillerEntries) {
            if (entry != null && entry.getEntries() != null && !entry.getEntries().isEmpty()) {
                int idx = OreVeinMathHelper.computeWeightTooltipEntryIndex(slotIndex, entry.getEntries().size());
                if (idx >= 0) {
                    Pair<Integer, FillerEntry> entryWithWeight = entry.getEntries().get(idx);
                    double pct = OreVeinMathHelper.computeWeightPercent(entryWithWeight.getKey(), totalWeight);
                    tooltip.add(I18n.format("gregtech.jei.ore.ore_weight", pct));
                }
            }
        }

        return tooltip;
    }

    private List<String> createOreLayeringTooltip(int slotIndex) {
        List<String> tooltip = new ArrayList<>();
        String headerKey = OreVeinMathHelper.layeredTooltipHeaderKey(slotIndex);
        String detailKey = OreVeinMathHelper.layeredTooltipDetailKey(slotIndex);
        if (headerKey == null || detailKey == null) {
            return tooltip;
        }
        FillerConfigUtils.LayeredFillerEntry filler = (FillerConfigUtils.LayeredFillerEntry) blockFiller
                .getAllPossibleStates().get(0);
        tooltip.add(I18n.format(headerKey));
        switch (slotIndex) {
            case 2:
                tooltip.add(I18n.format(detailKey, filler.getPrimaryLayers()));
                break;
            case 3:
                tooltip.add(I18n.format(detailKey, filler.getSecondaryLayers()));
                break;
            case 4:
                tooltip.add(I18n.format(detailKey, filler.getBetweenLayers()));
                break;
            case 5:
                tooltip.add(I18n.format(detailKey));
                break;
            default:
                break;
        }
        return tooltip;
    }

    public int getOutputCount() {
        return groupedOutputsAsItemStacks.size();
    }

    public String getVeinName() {
        // assignedName is a translation key; resolve it at display time
        return I18n.format(name);
    }

    public int getMaxHeight() {
        return maxHeight;
    }

    public int getMinHeight() {
        return minHeight;
    }

    public int getWeight() {
        return weight;
    }

    public OreDepositDefinition getDefinition() {
        return definition;
    }

    public int getOreWeight(int index) {
        return OreVeinMathHelper.safeGetOreWeight(oreWeights, index);
    }
}
