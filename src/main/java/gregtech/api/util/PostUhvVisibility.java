package gregtech.api.util;

import gregtech.api.GTValues;
import gregtech.api.block.IGlassTier;
import gregtech.api.block.IHeatingCoilBlockStats;
import gregtech.api.block.VariantBlock;
import gregtech.api.block.machines.MachineItemBlock;
import gregtech.api.items.metaitem.MetaItem;
import gregtech.api.metatileentity.ITieredMetaTileEntity;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.multiblock.IBatteryData;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.chance.output.impl.ChancedItemOutput;
import gregtech.api.recipes.ingredients.GTRecipeInput;
import gregtech.api.unification.OreDictUnifier;
import gregtech.common.ConfigHolder;
import gregtech.common.blocks.BlockBatteryPart.BatteryPartType;
import gregtech.common.blocks.BlockMachineCasing.MachineCasingType;
import gregtech.common.pipelike.cable.BlockCable;

import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.IntSupplier;
import java.util.function.Predicate;

public final class PostUhvVisibility {

    private static final Set<ResourceLocation> MACHINES = new HashSet<>();
    private static final Set<ResourceLocation> VISIBLE_MACHINES = new HashSet<>();
    private static final Set<String> CATEGORIES = new HashSet<>();
    private static final List<Predicate<ItemStack>> STACK_RULES = new ArrayList<>();

    static {
        // These sandbox machines use MAX for casing or compatibility, independently of survival progression.
        for (String name : Arrays.asList("infinite_energy", "creative_chest", "creative_tank",
                "data_access_hatch.creative", "creative_input_bus", "creative_input_hatch",
                "creative_uncertainty_hatch", "creative_parallel_hatch", "creative_overclock_hatch",
                "creative_accelerate_hatch", "creative_thread_hatch", "creative_cross_parallel_hatch")) {
            registerVisibleMetaTileEntity(new ResourceLocation(GTValues.MODID, name));
        }
    }

    private PostUhvVisibility() {}

    public static void registerVisibleMetaTileEntity(ResourceLocation id) {
        VISIBLE_MACHINES.add(Objects.requireNonNull(id));
    }

    public static void registerMetaTileEntity(ResourceLocation id) {
        MACHINES.add(Objects.requireNonNull(id));
    }

    public static void registerCategory(String uid) {
        CATEGORIES.add(Objects.requireNonNull(uid));
    }

    // Register before JEI builds its index. Closing the handle removes the rule for subsequent lookups.
    public static AutoCloseable registerStackPredicate(Predicate<ItemStack> predicate) {
        STACK_RULES.add(Objects.requireNonNull(predicate));
        return () -> STACK_RULES.remove(predicate);
    }

    public static boolean isPostUhvHidden() {
        return !ConfigHolder.client.showPostUhvContent;
    }

    public static boolean isTierVisible(int tier) {
        return tier < GTValues.UEV || !isPostUhvHidden();
    }

    public static boolean isCategoryHidden(String uid) {
        return isPostUhvHidden() && CATEGORIES.contains(uid);
    }

    public static boolean isMetaTileEntityHidden(@Nullable MetaTileEntity mte) {
        if (mte == null || !isPostUhvHidden()) return false;
        return isPostUhvMachine(mte) || (!STACK_RULES.isEmpty() && matchesStackRule(mte.getStackForm()));
    }

    private static boolean isPostUhvMachine(MetaTileEntity mte) {
        int tier = mte instanceof ITieredMetaTileEntity ? ((ITieredMetaTileEntity) mte).getTier() : -1;
        return isPostUhvMachine(mte.metaTileEntityId, tier);
    }

    static boolean isPostUhvMachine(ResourceLocation id, int tier) {
        return !VISIBLE_MACHINES.contains(id) &&
                (tier >= GTValues.UEV || MACHINES.contains(id) || hasPostUhvSuffix(id.getPath()));
    }

    static boolean hasPostUhvSuffix(String path) {
        int separator = Math.max(path.lastIndexOf('.'), Math.max(path.lastIndexOf('_'), path.lastIndexOf('-')));
        return separator > 0 && tierByName(path.substring(separator + 1)) >= GTValues.UEV;
    }

    private static boolean matchesStackRule(ItemStack stack) {
        for (Predicate<ItemStack> rule : STACK_RULES) {
            if (rule.test(stack)) return true;
        }
        return false;
    }

    public static boolean isStackHidden(ItemStack stack) {
        if (!isPostUhvHidden() || stack.isEmpty()) return false;
        if (matchesStackRule(stack)) return true;
        Item item = stack.getItem();
        if (item instanceof MachineItemBlock) {
            MetaTileEntity mte = GTUtility.getMetaTileEntity(stack);
            return mte != null && isPostUhvMachine(mte);
        }
        if (item instanceof ItemBlock && isBlockHidden(((ItemBlock) item).getBlock(), stack)) return true;

        int tier = resolveItemTier(OreDictUnifier.getOreDictionaryNames(stack),
                () -> item instanceof MetaItem<?> ? ((MetaItem<?>) item).getTier(stack) : -1);
        return !isTierVisible(tier);
    }

    static int resolveItemTier(Set<String> oreNames, IntSupplier fallbackTier) {
        // Circuit markers encode the finished circuit's tier. The MetaItem tier can describe its production line.
        int batteryTier = -1;
        for (String name : oreNames) {
            if (name.startsWith("circuit")) {
                int tier = tierByName(name.substring("circuit".length()));
                if (tier >= 0) return tier;
            } else if (name.startsWith("battery")) {
                batteryTier = Math.max(batteryTier, tierByName(name.substring("battery".length())));
            }
        }
        return Math.max(batteryTier, fallbackTier.getAsInt());
    }

    private static int tierByName(String name) {
        for (int tier = 0; tier < GTValues.VN.length; tier++) {
            if (name.equalsIgnoreCase(GTValues.VN[tier])) return tier;
        }
        return -1;
    }

    private static boolean isBlockHidden(Block block, ItemStack stack) {
        if (block instanceof BlockCable) {
            return ((BlockCable) block).createItemProperties(stack).getVoltage() > GTValues.V[GTValues.UHV];
        }
        return block instanceof VariantBlock<?> && isVariantHidden(((VariantBlock<?>) block).getState(stack));
    }

    static boolean isVariantHidden(Object variant) {
        if (variant instanceof MachineCasingType) return !isTierVisible(((MachineCasingType) variant).ordinal());
        if (variant instanceof IGlassTier) return !isTierVisible(((IGlassTier) variant).getGlassTier());
        if (variant instanceof IHeatingCoilBlockStats) {
            return !isTierVisible(((IHeatingCoilBlockStats) variant).getTier());
        }
        if (variant instanceof IBatteryData) {
            return variant == BatteryPartType.EMPTY_TIER_IV || variant == BatteryPartType.EMPTY_TIER_V ||
                    !isTierVisible(((IBatteryData) variant).getTier());
        }
        return false;
    }

    public static boolean isRecipeHidden(Recipe recipe) {
        if (!isPostUhvHidden()) return false;
        if (recipe.getEUt() > GTValues.V[GTValues.UHV] || isCategoryHidden(recipe.getRecipeCategory().getUniqueID())) {
            return true;
        }
        for (ItemStack output : recipe.getOutputs()) {
            if (isStackHidden(output)) return true;
        }
        for (ChancedItemOutput output : recipe.getChancedOutputs().getChancedEntries()) {
            if (isStackHidden(output.getIngredient())) return true;
        }
        for (GTRecipeInput input : recipe.getInputs()) {
            if (input.getAmount() > 0 && isInputHidden(input.getInputStacks())) return true;
        }
        return false;
    }

    public static boolean isInputHidden(@Nullable ItemStack[] candidates) {
        if (candidates == null || !isPostUhvHidden()) return false;
        boolean nonEmpty = false;
        for (ItemStack candidate : candidates) {
            if (candidate.isEmpty()) continue;
            if (!isStackHidden(candidate)) return false;
            nonEmpty = true;
        }
        return nonEmpty;
    }
}
