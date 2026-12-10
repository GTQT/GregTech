package gregtech.common.crafting;

import gregtech.api.util.GTUtility;

import net.minecraft.init.Items;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.util.NonNullList;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.common.ForgeModContainer;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
import net.minecraftforge.fluids.capability.IFluidTankProperties;

import org.jetbrains.annotations.NotNull;

/**
 * A recipe which inputs a single Fluid Container, and outputs the same Fluid Container with a new contained Fluid
 */
public class FluidReplaceRecipe extends GTShapedOreRecipe {

    public FluidReplaceRecipe(boolean isClearing, ResourceLocation group, @NotNull ItemStack result, Object... recipe) {
        super(isClearing, group, result, recipe);
    }

    @Override
    public boolean matches(@NotNull InventoryCrafting inv, @NotNull World world) {
        if (!super.matches(inv, world)) {
            return false;
        }
        for (int i = 0; i < inv.getSizeInventory(); i++) {
            ItemStack stack = inv.getStackInSlot(i);
            if (stack.isEmpty()) {
                continue;
            }
            IFluidHandlerItem cap = stack.getCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null);
            if (cap != null && !canReplaceContainer(stack)) {
                return false;
            }
        }
        return true;
    }

    @NotNull
    @Override
    public NonNullList<ItemStack> getRemainingItems(@NotNull InventoryCrafting inv) {
        if (isClearing) {
            return NonNullList.withSize(inv.getSizeInventory(), ItemStack.EMPTY);
        } else {
            // modified behavior from net.minecraftforge.common.ForgeHooks.defaultRecipeGetRemainingItems(inv)
            NonNullList<ItemStack> ret = NonNullList.withSize(inv.getSizeInventory(), ItemStack.EMPTY);
            for (int i = 0; i < ret.size(); i++) {
                ItemStack stack = inv.getStackInSlot(i);
                // fluid containers are always consumed
                if (stack.hasCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null)) {
                    ret.set(i, ItemStack.EMPTY);
                } else ret.set(i, ForgeHooks.getContainerItem(stack));
            }
            return ret;
        }
    }

    @NotNull
    @Override
    public ItemStack getCraftingResult(@NotNull InventoryCrafting inv) {
        FluidStack outputFluid = getRequiredOutputFluid();

        for (int i = 0; i < inv.getSizeInventory(); i++) {
            ItemStack input = inv.getStackInSlot(i);
            if (input.isEmpty()) continue;
            ItemStack singleInput = GTUtility.copy(1, input);
            IFluidHandlerItem inputCap = singleInput.getCapability(
                    CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null);
            if (inputCap == null) continue;

            if (!hasSingle1000mBFluid(inputCap) || !matchesRequiredFluidIngredient(singleInput)) {
                return ItemStack.EMPTY;
            }
            if (isBucket(singleInput.getItem())) {
                return tryFillBucketOutput(outputFluid);
            }
            return tryReplaceNonBucketContainer(inputCap, outputFluid);
        }

        return ItemStack.EMPTY;
    }

    public boolean canReplaceContainer(@NotNull ItemStack candidate) {
        if (candidate.isEmpty()) {
            return false;
        }
        ItemStack copy = GTUtility.copy(1, candidate);
        IFluidHandlerItem cap = copy.getCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null);
        if (cap == null || !hasSingle1000mBFluid(cap)) {
            return false;
        }
        FluidStack outputFluid = getRequiredOutputFluid();
        if (isBucket(copy.getItem())) {
            return !tryFillBucketOutput(outputFluid).isEmpty();
        }
        return !tryReplaceNonBucketContainer(cap, outputFluid).isEmpty();
    }

    @NotNull
    private static ItemStack tryFillBucketOutput(@NotNull FluidStack outputFluid) {
        Fluid fluid = outputFluid.getFluid();
        if (fluid == null) {
            return ItemStack.EMPTY;
        }
        if (outputFluid.tag == null || outputFluid.tag.isEmpty()) {
            if (fluid == FluidRegistry.WATER) {
                return new ItemStack(Items.WATER_BUCKET);
            }
            if (fluid == FluidRegistry.LAVA) {
                return new ItemStack(Items.LAVA_BUCKET);
            }
            if ("milk".equals(fluid.getName())) {
                return new ItemStack(Items.MILK_BUCKET);
            }
        }
        ForgeModContainer forgeMod = ForgeModContainer.getInstance();
        if (FluidRegistry.isUniversalBucketEnabled() && FluidRegistry.hasBucket(fluid) &&
                forgeMod != null && forgeMod.universalBucket != null) {
            return FluidUtil.getFilledBucket(outputFluid.copy());
        }
        return ItemStack.EMPTY;
    }

    @NotNull
    private FluidStack getRequiredOutputFluid() {
        IFluidHandlerItem recipeCap = output.getCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null);
        if (recipeCap == null)
            throw new IllegalStateException("FluidReplaceRecipe output did not have an IFluidHandlerItem capability");

        FluidStack outputFluid = recipeCap.drain(Integer.MAX_VALUE, false);
        if (outputFluid == null) throw new IllegalStateException("FluidReplaceRecipe output did not have a fluid");
        if (outputFluid.amount != 1000)
            throw new IllegalStateException("FluidReplaceRecipe output must have exactly 1000mB of fluid");
        return outputFluid;
    }

    @NotNull
    private static ItemStack tryReplaceNonBucketContainer(@NotNull IFluidHandlerItem cap,
                                                          @NotNull FluidStack outputFluid) {
        FluidStack drained = cap.drain(Integer.MAX_VALUE, true);
        if (drained != null && drained.amount == 1000 && cap.fill(outputFluid.copy(), true) == 1000) {
            return cap.getContainer();
        }
        return ItemStack.EMPTY;
    }

    private boolean matchesRequiredFluidIngredient(@NotNull ItemStack stack) {
        if (!hasFluidIngredient) {
            return true;
        }
        for (Ingredient ing : this.input) {
            if (ing instanceof GTFluidCraftingIngredient && ing.apply(stack)) {
                return true;
            }
        }
        return false;
    }

    public static boolean hasSingle1000mBFluid(@NotNull IFluidHandlerItem handler) {
        IFluidTankProperties[] props = handler.getTankProperties();
        if (props == null) {
            return false;
        }
        int occupiedTanks = 0;
        for (IFluidTankProperties prop : props) {
            if (prop == null) {
                continue;
            }
            FluidStack contents = prop.getContents();
            if (contents != null && contents.amount > 0) {
                occupiedTanks++;
                if (occupiedTanks > 1) {
                    return false;
                }
            }
        }
        if (occupiedTanks != 1) {
            return false;
        }
        FluidStack drained = handler.drain(Integer.MAX_VALUE, false);
        return drained != null && drained.amount == 1000;
    }

    private static boolean isBucket(@NotNull Item item) {
        if (item == Items.WATER_BUCKET || item == Items.LAVA_BUCKET || item == Items.MILK_BUCKET) {
            return true;
        }
        ForgeModContainer forgeMod = ForgeModContainer.getInstance();
        return forgeMod != null && item == forgeMod.universalBucket;
    }
}
