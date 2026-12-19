package gregtech.common.metatileentities.multi;

import gregtech.api.capability.DualHandler;
import gregtech.api.capability.IMultipleTankHandler;
import gregtech.api.capability.impl.GhostCircuitItemStackHandler;
import gregtech.api.capability.impl.ItemHandlerList;

import net.minecraft.item.ItemStack;
import net.minecraftforge.common.BiomeDictionary;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.IFluidTank;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Pure stateless math and transfer helpers for auxiliary multiblocks (Large Boiler, Logistics Material Distributor,
 * Huge Transformer, and Primitive Water Pump).
 */
public final class MultiblockAuxiliaryHelper {

    public static final int MIN_THROTTLE = 20;
    public static final int MAX_THROTTLE = 100;
    public static final int DEFAULT_THROTTLE = 100;

    private MultiblockAuxiliaryHelper() {}

    public static int clampThrottle(int amount) {
        return Math.max(MIN_THROTTLE, Math.min(amount, MAX_THROTTLE));
    }

    public static int parseThrottleInput(@Nullable String raw, int fallback) {
        String digits = stripThrottleSuffix(raw);
        if (digits == null) {
            return clampThrottle(fallback);
        }
        try {
            return (int) parseThrottleLong(digits);
        } catch (NumberFormatException ignored) {
            return clampThrottle(fallback);
        }
    }

    @NotNull
    public static String validateThrottleText(@Nullable String raw, @NotNull String fallback) {
        String digits = stripThrottleSuffix(raw);
        if (digits == null) {
            return fallback;
        }
        try {
            return String.valueOf(parseThrottleLong(digits));
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    @Nullable
    private static String stripThrottleSuffix(@Nullable String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.endsWith("%")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1).trim();
        }
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static long parseThrottleLong(@NotNull String digits) {
        long parsed = Long.parseLong(digits);
        if (parsed < MIN_THROTTLE) {
            return MIN_THROTTLE;
        }
        if (parsed > MAX_THROTTLE) {
            return MAX_THROTTLE;
        }
        return parsed;
    }

    public static int readThrottleFromNbt(boolean hasKey, int rawValue) {
        return hasKey ? clampThrottle(rawValue) : DEFAULT_THROTTLE;
    }

    public static int sumBoilerWater(@Nullable List<? extends IFluidTank> tanks,
                                     @NotNull Predicate<FluidStack> filter,
                                     boolean sumCapacity) {
        if (tanks == null || tanks.isEmpty()) {
            return 0;
        }
        long total = 0L;
        for (IFluidTank tank : tanks) {
            if (tank == null) {
                continue;
            }
            FluidStack fluid = tank.getFluid();
            if (fluid == null || !filter.test(fluid)) {
                continue;
            }
            int value = sumCapacity ? tank.getCapacity() : tank.getFluidAmount();
            if (value > 0) {
                total += value;
                if (total >= Integer.MAX_VALUE) {
                    return Integer.MAX_VALUE;
                }
            }
        }
        return (int) total;
    }

    @NotNull
    public static List<IItemHandlerModifiable> collectItemStorageHandlers(
            @NotNull List<? extends IItemHandlerModifiable> importPorts) {
        List<IItemHandlerModifiable> storageHandlers = new ArrayList<>(importPorts.size());
        for (IItemHandlerModifiable port : importPorts) {
            collectItemStorageHandlers(port, storageHandlers);
        }
        return storageHandlers;
    }

    private static void collectItemStorageHandlers(@Nullable IItemHandler handler,
                                                   @NotNull List<IItemHandlerModifiable> storageHandlers) {
        if (handler instanceof GhostCircuitItemStackHandler) {
            return;
        }
        if (handler instanceof ItemHandlerList) {
            ItemHandlerList handlerList = (ItemHandlerList) handler;
            for (IItemHandler backingHandler : handlerList.getBackingHandlers()) {
                collectItemStorageHandlers(backingHandler, storageHandlers);
            }
            return;
        }
        if (handler instanceof DualHandler) {
            DualHandler dualHandler = (DualHandler) handler;
            collectItemStorageHandlers(dualHandler.getItemDelegate(), storageHandlers);
            return;
        }
        if (handler instanceof IItemHandlerModifiable) {
            storageHandlers.add((IItemHandlerModifiable) handler);
        }
    }

    @NotNull
    public static ItemStack insertItem(@Nullable IItemHandler handler, @NotNull ItemStack stack, boolean simulate) {
        if (handler == null || stack.isEmpty()) {
            return stack;
        }
        ItemStack remaining = stack.copy();
        int slots = handler.getSlots();
        for (int i = 0; i < slots && !remaining.isEmpty(); i++) {
            remaining = handler.insertItem(i, remaining, simulate);
        }
        return remaining;
    }

    public static void distributeItems(@Nullable IItemHandlerModifiable inputInventory,
                                       @Nullable List<? extends IItemHandler> outputItemHandlers) {
        if (inputInventory == null || outputItemHandlers == null || outputItemHandlers.isEmpty()) {
            return;
        }
        int slotLimit = Math.min(inputInventory.getSlots(), outputItemHandlers.size());
        for (int slot = 0; slot < slotLimit; slot++) {
            ItemStack source = inputInventory.getStackInSlot(slot);
            if (source.isEmpty()) {
                continue;
            }
            IItemHandler target = outputItemHandlers.get(slot);
            ItemStack simulatedRemainder = insertItem(target, source.copy(), true);
            int movable = source.getCount() - simulatedRemainder.getCount();
            if (movable <= 0) {
                continue;
            }
            ItemStack extracted = inputInventory.extractItem(slot, movable, false);
            if (extracted.isEmpty()) {
                continue;
            }
            ItemStack leftover = insertItem(target, extracted, false);
            if (!leftover.isEmpty()) {
                inputInventory.insertItem(slot, leftover, false);
            }
        }
    }

    public static void distributeFluids(@Nullable IMultipleTankHandler inputFluidInventory,
                                        @Nullable List<? extends IFluidTank> outputFluidTanks) {
        if (inputFluidInventory == null || outputFluidTanks == null || outputFluidTanks.isEmpty()) {
            return;
        }
        int tankLimit = Math.min(inputFluidInventory.getTanks(), outputFluidTanks.size());
        for (int index = 0; index < tankLimit; index++) {
            IMultipleTankHandler.ITankEntry sourceTank = inputFluidInventory.getTankAt(index);
            FluidStack source = sourceTank.getFluid();
            if (source == null || source.amount <= 0) {
                continue;
            }
            IFluidTank targetTank = outputFluidTanks.get(index);
            long capacity = (long) targetTank.getCapacity() - (long) targetTank.getFluidAmount();
            if (capacity <= 0L) {
                continue;
            }
            FluidStack targetContents = targetTank.getFluid();
            if (targetContents != null && !targetContents.isFluidEqual(source)) {
                continue;
            }
            int amount = (int) Math.min(source.amount, capacity);
            FluidStack simulatedDrain = sourceTank.drain(amount, false);
            if (simulatedDrain == null || simulatedDrain.amount <= 0) {
                continue;
            }
            int simulatedFill = targetTank.fill(simulatedDrain.copy(), false);
            if (simulatedFill <= 0) {
                continue;
            }
            int toTransfer = Math.min(simulatedDrain.amount, simulatedFill);
            FluidStack drained = sourceTank.drain(toTransfer, true);
            if (drained == null || drained.amount <= 0) {
                continue;
            }
            int filled = targetTank.fill(drained.copy(), true);
            if (filled < drained.amount) {
                FluidStack refund = drained.copy();
                refund.amount = drained.amount - filled;
                sourceTank.fill(refund, true);
            }
        }
    }

    public static long computeMaxTransferRate(long voltage, long amperage) {
        if (voltage <= 0L || amperage <= 0L) {
            return 0L;
        }
        if (voltage > Long.MAX_VALUE / amperage) {
            return Long.MAX_VALUE;
        }
        return voltage * amperage;
    }

    public static long accumulateNetIO(long currentNet, long transferred) {
        long base = Math.max(0L, currentNet);
        if (transferred <= 0L) {
            return base;
        }
        if (base > Long.MAX_VALUE - transferred) {
            return Long.MAX_VALUE;
        }
        return base + transferred;
    }

    public static long computeAverageIO(long netIO, int ticks) {
        if (netIO <= 0L || ticks <= 0) {
            return 0L;
        }
        return netIO / ticks;
    }

    public static int computeBiomeWaterModifier(boolean isNetherOrVaporizes,
                                                @NotNull Set<BiomeDictionary.Type> biomeTypes) {
        if (isNetherOrVaporizes || biomeTypes.contains(BiomeDictionary.Type.NETHER)) {
            return -1;
        }
        if (biomeTypes.contains(BiomeDictionary.Type.WATER)) {
            return 1000;
        } else if (biomeTypes.contains(BiomeDictionary.Type.SWAMP) || biomeTypes.contains(BiomeDictionary.Type.WET)) {
            return 800;
        } else if (biomeTypes.contains(BiomeDictionary.Type.JUNGLE)) {
            return 350;
        } else if (biomeTypes.contains(BiomeDictionary.Type.SNOWY)) {
            return 300;
        } else if (biomeTypes.contains(BiomeDictionary.Type.PLAINS) ||
                biomeTypes.contains(BiomeDictionary.Type.FOREST)) {
            return 250;
        } else if (biomeTypes.contains(BiomeDictionary.Type.COLD)) {
            return 175;
        } else if (biomeTypes.contains(BiomeDictionary.Type.BEACH)) {
            return 170;
        }
        return 100;
    }

    public static int computeHatchModifier(boolean hasPumpHatch, int exportHatchCapacity) {
        if (hasPumpHatch) {
            return 1;
        }
        return exportHatchCapacity == 8000 ? 2 : 4;
    }

    public static int computeWaterProduction(int biomeModifier, int hatchModifier, boolean rainingInBiome) {
        if (biomeModifier <= 0 || hatchModifier <= 0) {
            return 0;
        }
        long base = (long) biomeModifier * (long) hatchModifier;
        long total = rainingInBiome ? (base * 3L) / 2L : base;
        return total > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) total;
    }
}
