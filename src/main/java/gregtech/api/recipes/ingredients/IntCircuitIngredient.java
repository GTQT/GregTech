package gregtech.api.recipes.ingredients;

import gregtech.api.items.gui.PlayerInventoryHolder;
import gregtech.api.items.metaitem.MetaItem;
import gregtech.api.recipes.ingredients.nbtmatch.NBTCondition;
import gregtech.api.recipes.ingredients.nbtmatch.NBTMatcher;
import gregtech.api.util.GTUtility;
import gregtech.common.items.MetaItems;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;

public class IntCircuitIngredient extends GTRecipeInput {

    public static final int CIRCUIT_MIN = 0;
    public static final int CIRCUIT_MAX = 32;

    private static final IntCircuitIngredient[] INGREDIENTS = new IntCircuitIngredient[CIRCUIT_MAX + 1];

    public static IntCircuitIngredient circuitInput(int meta) {
        if (meta < CIRCUIT_MIN || meta > CIRCUIT_MAX) {
            throw new IndexOutOfBoundsException("Circuit meta " + meta + " is out of range");
        }
        IntCircuitIngredient ingredient = INGREDIENTS[meta];
        if (ingredient == null) {
            INGREDIENTS[meta] = ingredient = new IntCircuitIngredient(meta);
            ingredient.isConsumable = false;
            ingredient.setCached();
        }
        return ingredient;
    }

    /**
     * @deprecated Calling this function is unnecessary. Use the ingredient directly.
     */
    @Deprecated
    public static IntCircuitIngredient getOrCreate(IntCircuitIngredient ri) {
        return ri;
    }

    private final int matchingConfigurations;
    private ItemStack[] inputStacks;

    public IntCircuitIngredient(int matchingConfigurations) {
        this.amount = 1;
        this.matchingConfigurations = matchingConfigurations;
    }

    @Override
    protected IntCircuitIngredient copy() {
        IntCircuitIngredient copy = new IntCircuitIngredient(this.matchingConfigurations);
        copy.isConsumable = this.isConsumable;
        return copy;
    }

    @Override
    public GTRecipeInput copyWithAmount(int amount) {
        return copy(); // Amount of IntCircuitIngredient is always 1
    }

    @Override
    public GTRecipeInput setNBTMatchingCondition(NBTMatcher nbtMatcher, NBTCondition nbtCondition) {
        return this; // IntCircuitIngredient ignores nbt conditions
    }

    @Override
    public int getAmount() {
        return 1;
    }

    @Override
    public ItemStack[] getInputStacks() {
        if (this.inputStacks == null) {
            this.inputStacks = new ItemStack[] { getIntegratedCircuit(this.matchingConfigurations) };
        }
        return this.inputStacks;
    }

    @Override
    public boolean acceptsStack(@Nullable ItemStack itemStack) {
        return acceptsStack(itemStack, MetaItems.INTEGRATED_CIRCUIT);
    }

    boolean acceptsStack(@Nullable ItemStack itemStack,
                         @Nullable MetaItem<?>.MetaValueItem integratedCircuit) {
        return itemStack != null && isIntegratedCircuit(itemStack, integratedCircuit) &&
                matchingConfigurations == getCircuitConfiguration(itemStack, integratedCircuit);
    }

    @Override
    protected int computeHash() {
        return Objects.hash(matchingConfigurations, isConsumable);
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (!(obj instanceof IntCircuitIngredient other)) return false;
        return this.isConsumable == other.isConsumable && this.matchingConfigurations == other.matchingConfigurations;
    }

    @Override
    public boolean equalIgnoreAmount(GTRecipeInput input) {
        if (this == input) return true;
        if (!(input instanceof IntCircuitIngredient other)) return false;
        return this.matchingConfigurations == other.matchingConfigurations;
    }

    @Override
    public int getSortingOrder() {
        return this.isNonConsumable() ? SORTING_ORDER_INT_CIRCUIT : super.getSortingOrder();
    }

    @Override
    public String toString() {
        return "1xcircuit(" + matchingConfigurations + ")";
    }

    public static @NotNull ItemStack getIntegratedCircuit(int configuration) {
        ItemStack stack = MetaItems.INTEGRATED_CIRCUIT.getStackForm();
        setCircuitConfiguration(stack, configuration);
        return stack;
    }

    public static void setCircuitConfiguration(@NotNull ItemStack itemStack, int configuration) {
        setCircuitConfiguration(itemStack, configuration, MetaItems.INTEGRATED_CIRCUIT);
    }

    static void setCircuitConfiguration(@NotNull ItemStack itemStack, int configuration,
                                        @Nullable MetaItem<?>.MetaValueItem integratedCircuit) {
        if (!isIntegratedCircuit(itemStack, integratedCircuit))
            throw new IllegalArgumentException("Given item stack is not an integrated circuit!");
        if (configuration < CIRCUIT_MIN || configuration > CIRCUIT_MAX)
            throw new IllegalArgumentException("Given configuration number is out of range!");
        NBTTagCompound tagCompound = GTUtility.getOrCreateNbtCompound(itemStack);
        tagCompound.setInteger("Configuration", configuration);
    }

    public static int getCircuitConfiguration(@NotNull ItemStack itemStack) {
        return getCircuitConfiguration(itemStack, MetaItems.INTEGRATED_CIRCUIT);
    }

    static int getCircuitConfiguration(@NotNull ItemStack itemStack,
                                       @Nullable MetaItem<?>.MetaValueItem integratedCircuit) {
        if (!isIntegratedCircuit(itemStack, integratedCircuit)) return 0;
        NBTTagCompound tagCompound = itemStack.getTagCompound();
        return tagCompound != null ? tagCompound.getInteger("Configuration") : 0;
    }

    public static boolean isIntegratedCircuit(@NotNull ItemStack itemStack) {
        return isIntegratedCircuit(itemStack, MetaItems.INTEGRATED_CIRCUIT);
    }

    static boolean isIntegratedCircuit(@NotNull ItemStack itemStack,
                                       @Nullable MetaItem<?>.MetaValueItem integratedCircuit) {
        return integratedCircuit != null && integratedCircuit.isItemEqual(itemStack);
    }

    public static void adjustConfiguration(PlayerInventoryHolder holder, int amount) {
        adjustConfiguration(holder.getCurrentItem(), amount);
        holder.markAsDirty();
    }

    public static void adjustConfiguration(ItemStack stack, int amount) {
        adjustConfiguration(stack, amount, MetaItems.INTEGRATED_CIRCUIT);
    }

    static void adjustConfiguration(ItemStack stack, int amount,
                                    @Nullable MetaItem<?>.MetaValueItem integratedCircuit) {
        if (!isIntegratedCircuit(stack, integratedCircuit)) return;
        int configuration = getCircuitConfiguration(stack, integratedCircuit);
        long adjusted = (long) configuration + amount;
        int clamped = (int) Math.max(CIRCUIT_MIN, Math.min(CIRCUIT_MAX, adjusted));
        setCircuitConfiguration(stack, clamped, integratedCircuit);
    }
}
