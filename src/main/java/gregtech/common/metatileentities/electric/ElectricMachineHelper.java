package gregtech.common.metatileentities.electric;

import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.ingredients.GTRecipeInput;
import gregtech.api.util.GTHashMaps;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.items.IItemHandlerModifiable;

import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Pure Java 8 helper routines for singleblock electric machines.
 * Kept free of static initializers, non-constant static fields, and enum switches.
 */
public final class ElectricMachineHelper {

    private static final int MAX_SQUARE_ROOT_TIER = 46340;
    private static final int ACCELERATOR_MAX_LIMIT_TIER = 14;
    private static final int PUMP_BASE_RANGE = 32;
    private static final int PUMP_EXTRA_RANGE = 8;
    private static final int PUMP_SPEED_BASE = 80;
    private static final int TELEPORTER_BASE_RANGE = 16;
    private static final long FISHING_BASE_TICKS = 1000L;
    private static final long FISHING_TICKS_PER_TIER = 100L;
    private static final long DRAGON_EGG_ENERGY_PER_TICK = 128L;

    private ElectricMachineHelper() {}

    public static int clampAmpIndex(int index, int length) {
        if (length <= 0 || index < 0) {
            return 0;
        }
        return Math.min(index, length - 1);
    }

    public static int nextAmpIndex(int currentIndex, int length) {
        if (length <= 1) {
            return 0;
        }
        int clamped = clampAmpIndex(currentIndex, length);
        int next = clamped + 1;
        return next >= length ? 0 : next;
    }

    public static long computeTransformerBufferCapacity(long tierVoltage, int lowAmperage) {
        if (tierVoltage <= 0L || lowAmperage <= 0) {
            return 0L;
        }
        long perAmp = tierVoltage > Long.MAX_VALUE / 8L ? Long.MAX_VALUE : tierVoltage * 8L;
        return perAmp > Long.MAX_VALUE / lowAmperage ? Long.MAX_VALUE : perAmp * lowAmperage;
    }

    public static long computeHighSideVoltage(long tierVoltage) {
        if (tierVoltage <= 0L) {
            return 0L;
        }
        return tierVoltage > Long.MAX_VALUE / 4L ? Long.MAX_VALUE : tierVoltage * 4L;
    }

    public static int normalizeDiodeAmps(int amps, int maxAmps) {
        if (maxAmps <= 1 || amps <= 0) {
            return 1;
        }
        return Math.min(Integer.highestOneBit(amps), maxAmps);
    }

    public static int nextDiodeAmps(int currentAmps, int maxAmps) {
        if (maxAmps <= 1) {
            return 1;
        }
        int normalized = normalizeDiodeAmps(currentAmps, maxAmps);
        if (normalized > maxAmps / 2) {
            return 1;
        }
        return normalized << 1;
    }

    public static int computeAcceleratorSpeed(int tier) {
        if (tier <= 0) {
            return 1;
        }
        if (tier >= 30) {
            return 1 << 30;
        }
        return 1 << tier;
    }

    public static int computeAcceleratorSuccessLimit(int tier) {
        int clamped = Math.max(1, Math.min(tier, ACCELERATOR_MAX_LIMIT_TIER));
        return clamped * clamped * clamped;
    }

    public static boolean isValidAccelerationY(int y, int maxHeight) {
        return y >= 0 && y < maxHeight;
    }

    public static int calculateTeleporterRange(int tier) {
        if (tier <= 0) {
            return TELEPORTER_BASE_RANGE / 2;
        }
        if (tier >= 28) {
            return Integer.MAX_VALUE;
        }
        return TELEPORTER_BASE_RANGE << (tier - 1);
    }

    public static int calculateTeleporterEuCost(double range, int baseCost) {
        if (baseCost <= 0) {
            return 0;
        }
        if (!Double.isFinite(range)) {
            return Integer.MAX_VALUE;
        }
        double scaled = range <= 0.0D ? 1.0D : Math.max(1.0D, range / 16.0D);
        double maxSteps = (double) Integer.MAX_VALUE / baseCost;
        if (scaled >= maxSteps) {
            return Integer.MAX_VALUE;
        }
        long energyTier = Math.max(1L, (long) scaled);
        long cost = energyTier * baseCost;
        return (int) Math.min(Integer.MAX_VALUE, cost);
    }

    public static boolean isWithinRange(double range, int maxRange) {
        return Double.isFinite(range) && range >= 0.0D && range <= maxRange;
    }

    public static float computeBlockBreakerEfficiency(int tier) {
        float remaining = 1.0F - 0.2F * (tier - 1.0F);
        if (remaining < 0.1F) {
            remaining = 0.1F;
        } else if (remaining > 1.0F) {
            remaining = 1.0F;
        }
        return 1.0F - remaining;
    }

    public static int computeBlockBreakerTicks(float blockHardness, float efficiencyMultiplier) {
        if (Float.isNaN(blockHardness) || blockHardness < 0.0F) {
            return 0;
        }
        int totalTicksPerBlock = (int) Math.ceil(5.0D * blockHardness);
        float remainingMultiplier = Math.max(0.0F, 1.0F - efficiencyMultiplier);
        int ticks = (int) Math.ceil(totalTicksPerBlock * remainingMultiplier);
        return Math.max(1, ticks);
    }

    public static int computeSquareInventorySize(int tier) {
        int clampedTier = Math.max(0, tier);
        if (clampedTier >= MAX_SQUARE_ROOT_TIER) {
            return Integer.MAX_VALUE;
        }
        int sizeRoot = 1 + clampedTier;
        return sizeRoot * sizeRoot;
    }

    public static long computeFishingTicks(int tier) {
        long clampedTier = Math.max(0, tier);
        return Math.max(1L, FISHING_BASE_TICKS - clampedTier * FISHING_TICKS_PER_TIER);
    }

    public static int computeMaxPumpRange(int tier) {
        if (tier <= 0) {
            return PUMP_BASE_RANGE;
        }
        long range = PUMP_BASE_RANGE + (long) PUMP_EXTRA_RANGE * tier;
        return range > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) range;
    }

    public static int computePumpingCycleLength(int tier) {
        if (tier <= 1) {
            return PUMP_SPEED_BASE;
        }
        if (tier >= 7) {
            return 1;
        }
        return Math.max(1, PUMP_SPEED_BASE / (1 << (tier - 1)));
    }

    public static boolean isStraightInPumpRange(int checkX, int checkY, int checkZ,
                                                int pumpX, int pumpY, int pumpZ, int pumpHeadY) {
        if (pumpHeadY <= 0) {
            return false;
        }
        return checkX == pumpX &&
                checkZ == pumpZ &&
                checkY < pumpY &&
                checkY >= (long) pumpY - pumpHeadY;
    }

    public static long computeCrystalEnergyPerTick(int tier, boolean hasDragonEggAmplifier,
                                                   @Nullable long[] voltages) {
        if (hasDragonEggAmplifier) {
            return DRAGON_EGG_ENERGY_PER_TICK;
        }
        if (voltages == null || voltages.length == 0) {
            return 0L;
        }
        int index = Math.max(0, Math.min(tier - 1, voltages.length - 1));
        return Math.max(0L, voltages[index]);
    }

    public static double computeAbsorberRangeSq(int range) {
        if (range <= 0) {
            return 0.0D;
        }
        double value = range;
        return value * value;
    }

    public static int computeNextMinerRadius(int currentRadius, int maximumRadius, boolean sneaking) {
        int max = Math.max(1, maximumRadius);
        if (currentRadius <= 1) {
            return max;
        }
        if (sneaking) {
            return Math.max(1, Math.round(currentRadius / 2.0F));
        }
        return Math.max(1, currentRadius - 1);
    }

    public static int computeDustCollectorInventorySize(int tier, int maxTier) {
        return computeSquareInventorySize(Math.min(maxTier, tier));
    }

    public static void collapseInventorySlotContents(@NotNull IItemHandlerModifiable inventory) {
        int slots = inventory.getSlots();
        if (slots <= 0) {
            return;
        }
        Object2IntMap<ItemStack> inventoryContents = GTHashMaps.fromItemHandler(inventory, true);
        List<ItemStack> inventoryItemContents = new ArrayList<>();

        for (Object2IntMap.Entry<ItemStack> entry : inventoryContents.object2IntEntrySet()) {
            ItemStack stack = entry.getKey();
            int count = entry.getIntValue();
            int maxStackSize = Math.max(1, stack.getMaxStackSize());
            while (count >= maxStackSize) {
                ItemStack copy = stack.copy();
                copy.setCount(maxStackSize);
                inventoryItemContents.add(copy);
                count -= maxStackSize;
            }
            if (count > 0) {
                ItemStack copy = stack.copy();
                copy.setCount(count);
                inventoryItemContents.add(copy);
            }
        }

        for (int i = 0; i < slots; i++) {
            ItemStack stackToMove = i >= inventoryItemContents.size() ? ItemStack.EMPTY : inventoryItemContents.get(i);
            inventory.setStackInSlot(i, stackToMove);
        }
    }

    @NotNull
    public static Map<Item, List<Recipe>> buildAutoChiselInputIndex(@Nullable Iterable<Recipe> recipes) {
        if (recipes == null) {
            return Collections.emptyMap();
        }
        Map<Item, Set<Recipe>> uniqueByItem = new HashMap<>();
        for (Recipe recipe : recipes) {
            if (recipe == null) {
                continue;
            }
            for (GTRecipeInput input : recipe.getInputs()) {
                if (input.isNonConsumable()) {
                    continue;
                }
                ItemStack[] matches = input.getInputStacks();
                if (matches != null) {
                    for (ItemStack match : matches) {
                        if (match != null && !match.isEmpty()) {
                            uniqueByItem.computeIfAbsent(match.getItem(), k -> new ReferenceOpenHashSet<>())
                                    .add(recipe);
                        }
                    }
                }
                break; // index by first consumable input only
            }
        }
        Map<Item, List<Recipe>> result = new HashMap<>(uniqueByItem.size());
        for (Map.Entry<Item, Set<Recipe>> entry : uniqueByItem.entrySet()) {
            result.put(entry.getKey(), Collections.unmodifiableList(new ArrayList<>(entry.getValue())));
        }
        return Collections.unmodifiableMap(result);
    }
}
