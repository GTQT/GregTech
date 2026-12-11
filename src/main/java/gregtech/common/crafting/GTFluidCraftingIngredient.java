package gregtech.common.crafting;

import gregtech.api.block.machines.MachineItemBlock;

import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.Ingredient;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class GTFluidCraftingIngredient extends Ingredient {

    private final FluidStack fluidStack;

    GTFluidCraftingIngredient(ItemStack... stacks) {
        super(stacks);
        IFluidHandlerItem handler = stacks[0].getCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null);
        if (handler != null) {
            this.fluidStack = handler.drain(Integer.MAX_VALUE, false);
        } else {
            throw new IllegalArgumentException("The ItemStack " + stacks[0] + " has no FLUID_HANDLER_ITEM_CAPABILITY!");
        }
    }

    @Override
    public boolean isSimple() {
        return false;
    }

    public static boolean hasSupportedContainer(@NotNull ItemStack stack) {
        return !stack.isEmpty() && (stack.getItem().hasContainerItem(stack) ||
                (stack.getItem() instanceof MachineItemBlock &&
                        stack.hasCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null)));
    }

    public static boolean isConsumedByRecipe(@Nullable IRecipe recipe, @NotNull ItemStack stack) {
        if (recipe == null || stack.isEmpty()) {
            return false;
        }
        if ((recipe instanceof GTShapedOreRecipe shaped && shaped.isClearing) ||
                (recipe instanceof GTShapelessOreRecipe shapeless && shapeless.isClearing)) {
            return true;
        }
        return recipe instanceof FluidReplaceRecipe &&
                stack.hasCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null);
    }

    public static boolean isReusableInRecipe(@NotNull IRecipe recipe, @NotNull ItemStack stack) {
        if (!hasSupportedContainer(stack) || recipe instanceof FluidReplaceRecipe) {
            return false;
        }
        boolean supportedRecipe = (recipe instanceof GTShapedOreRecipe shaped && !shaped.isClearing &&
                shaped.hasFluidIngredient) ||
                (recipe instanceof GTShapelessOreRecipe shapeless && !shapeless.isClearing &&
                        shapeless.hasFluidIngredient);
        if (!supportedRecipe) {
            return false;
        }
        for (Ingredient ing : recipe.getIngredients()) {
            if (ing instanceof GTFluidCraftingIngredient && ing.apply(stack)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean apply(@Nullable ItemStack testedStack) {
        if (testedStack == null || testedStack.isEmpty()) return false;
        IFluidHandlerItem handler = null;
        if (!hasSupportedContainer(testedStack)) {
            return false;
        }
        if (testedStack.hasCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null)) {
            if (testedStack.getCount() > 1) {
                testedStack = testedStack.copy();
                testedStack.setCount(1);
            }
            handler = testedStack.getCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null);
        }
        if (handler != null) {
            FluidStack drained = handler.drain(fluidStack, false);
            if (drained != null && drained.amount >= fluidStack.amount) {
                return drained.isFluidEqual(fluidStack);
            }
        }
        return false;
    }

    @NotNull
    ItemStack drainMatchedContainer(@NotNull ItemStack stack) {
        if (stack.isEmpty() || !hasSupportedContainer(stack)) {
            return ItemStack.EMPTY;
        }
        ItemStack single = stack.copy();
        single.setCount(1);
        IFluidHandlerItem handler = single.getCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null);
        if (handler == null || this.fluidStack == null) {
            return ForgeHooks.getContainerItem(stack);
        }
        FluidStack simulated = handler.drain(this.fluidStack, false);
        if (simulated == null || simulated.amount != this.fluidStack.amount ||
                !simulated.isFluidEqual(this.fluidStack)) {
            return ForgeHooks.getContainerItem(stack);
        }
        FluidStack drained = handler.drain(this.fluidStack, true);
        if (drained == null || drained.amount != this.fluidStack.amount || !drained.isFluidEqual(this.fluidStack)) {
            return ForgeHooks.getContainerItem(stack);
        }
        ItemStack container = handler.getContainer();
        return container == null || container.isEmpty() ? ItemStack.EMPTY : container.copy();
    }

    public FluidStack getFluidStack() {
        return fluidStack;
    }
}
