package gregtech.api.recipes.chance.output.impl;

import gregtech.api.recipes.chance.output.BoostableChanceOutput;
import gregtech.api.util.GTStringUtils;
import gregtech.api.util.NetworkUtil;

import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketBuffer;

import org.jetbrains.annotations.NotNull;

/**
 * Implementation for a chanced item output
 */
public class ChancedItemOutput extends BoostableChanceOutput<ItemStack> {

    private final int trials;

    public ChancedItemOutput(@NotNull ItemStack ingredient, int chance, int chanceBoost) {
        this(ingredient, chance, chanceBoost, 1);
    }

    public ChancedItemOutput(@NotNull ItemStack ingredient, int chance, int chanceBoost, int trials) {
        super(ingredient, chance, chanceBoost);
        if (trials < 1) {
            throw new IllegalArgumentException("Chanced output trials must be positive, got " + trials);
        }
        this.trials = trials;
    }

    /**
     * @return the number of independent rolls this entry represents
     */
    public int getTrials() {
        return trials;
    }

    @Override
    public @NotNull ChancedItemOutput copy() {
        return new ChancedItemOutput(getIngredient().copy(), getChance(), getChanceBoost(), trials);
    }

    @Override
    public String toString() {
        return "ChancedItemOutput{" +
                "ingredient=" + GTStringUtils.prettyPrintItemStack(getIngredient()) +
                ", chance=" + getChance() +
                ", chanceBoost=" + getChanceBoost() +
                ", trials=" + trials +
                '}';
    }

    public static ChancedItemOutput fromBuffer(PacketBuffer buffer) {
        return new ChancedItemOutput(NetworkUtil.readItemStack(buffer), buffer.readVarInt(), buffer.readVarInt());
    }

    public static void toBuffer(PacketBuffer buffer, ChancedItemOutput value) {
        NetworkUtil.writeItemStack(buffer, value.getIngredient());
        buffer.writeVarInt(value.getChance());
        buffer.writeVarInt(value.getChanceBoost());
    }
}
