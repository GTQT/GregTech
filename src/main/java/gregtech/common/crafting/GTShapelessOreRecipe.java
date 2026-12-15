package gregtech.common.crafting;

import gregtech.api.items.toolitem.ItemGTToolbelt;

import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.util.NonNullList;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.common.util.RecipeMatcher;
import net.minecraftforge.oredict.ShapelessOreRecipe;

import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

public class GTShapelessOreRecipe extends ShapelessOreRecipe {

    boolean isClearing;
    final boolean hasFluidIngredient;

    public GTShapelessOreRecipe(boolean isClearing, ResourceLocation group, @NotNull ItemStack result,
                                Object... recipe) {
        super(group, result);
        this.isClearing = isClearing;
        for (Object in : recipe) {
            Ingredient ing = GTShapedOreRecipe.getIngredient(isClearing, in);
            if (ing != null) {
                input.add(ing);
                this.isSimple = this.isSimple && ing.isSimple();
            } else {
                StringBuilder ret = new StringBuilder("Invalid shapeless ore recipe: ");
                for (Object tmp : recipe) {
                    ret.append(tmp).append(", ");
                }
                ret.append(output);
                throw new RuntimeException(ret.toString());
            }
        }
        this.hasFluidIngredient = GTShapedOreRecipe.hasFluidIngredient(this.input);
    }

    @Override
    public @NotNull NonNullList<ItemStack> getRemainingItems(@NotNull InventoryCrafting inv) {
        if (isClearing) {
            return NonNullList.withSize(inv.getSizeInventory(), ItemStack.EMPTY);
        }
        if (!hasFluidIngredient) {
            return super.getRemainingItems(inv);
        }
        int size = inv.getSizeInventory();
        List<ItemStack> nonEmptyStacks = new ArrayList<>(this.input.size());
        int[] nonEmptySlots = new int[size];
        int count = 0;
        for (int i = 0; i < size; i++) {
            ItemStack stack = inv.getStackInSlot(i);
            if (!stack.isEmpty()) {
                nonEmptyStacks.add(stack);
                nonEmptySlots[count++] = i;
            }
        }
        int[] matches = count == this.input.size() ? RecipeMatcher.findMatches(nonEmptyStacks, this.input) : null;
        if (matches == null) {
            return super.getRemainingItems(inv);
        }
        NonNullList<ItemStack> ret = NonNullList.withSize(size, ItemStack.EMPTY);
        for (int i = 0; i < count; i++) {
            int slotIndex = nonEmptySlots[i];
            ItemStack stack = nonEmptyStacks.get(i);
            Ingredient target = this.input.get(matches[i]);
            if (target instanceof GTFluidCraftingIngredient fluidIng) {
                ret.set(slotIndex, fluidIng.drainMatchedContainer(stack));
            } else {
                if (stack.getItem() instanceof ItemGTToolbelt toolbelt) {
                    toolbelt.setOnCraftIngredient(stack, target);
                }
                ret.set(slotIndex, ForgeHooks.getContainerItem(stack));
            }
        }
        return ret;
    }
}
