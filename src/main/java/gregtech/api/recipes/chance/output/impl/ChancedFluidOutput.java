package gregtech.api.recipes.chance.output.impl;

import gregtech.api.recipes.chance.output.BoostableChanceOutput;
import gregtech.api.util.GTLog;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraftforge.fluids.FluidStack;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.util.Objects;

/**
 * Implementation for a chanced fluid output
 */
public class ChancedFluidOutput extends BoostableChanceOutput<FluidStack> {

    private final int trials;

    public ChancedFluidOutput(@NotNull FluidStack ingredient, int chance, int chanceBoost) {
        this(ingredient, chance, chanceBoost, 1);
    }

    public ChancedFluidOutput(@NotNull FluidStack ingredient, int chance, int chanceBoost, int trials) {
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
    public @NotNull ChancedFluidOutput copy() {
        return new ChancedFluidOutput(getIngredient().copy(), getChance(), getChanceBoost(), trials);
    }

    @Override
    public String toString() {
        return "ChancedFluidOutput{" +
                "ingredient=FluidStack{" + getIngredient().getUnlocalizedName() +
                ", amount=" + getIngredient().amount +
                "}, chance=" + getChance() +
                ", chanceBoost=" + getChanceBoost() +
                ", trials=" + trials +
                '}';
    }

    public static ChancedFluidOutput fromBuffer(PacketBuffer buffer) {
        return new ChancedFluidOutput(Objects.requireNonNull(readFluidStack(buffer)), buffer.readVarInt(),
                buffer.readVarInt());
    }

    public static void toBuffer(PacketBuffer buffer, ChancedFluidOutput value) {
        writeFluidStack(buffer, value.getIngredient());
        buffer.writeVarInt(value.getChance());
        buffer.writeVarInt(value.getChanceBoost());
    }

    // Matches ModularUI NetworkUtils wire format: true = null, false + NBT compound = non-null
    static void writeFluidStack(@NotNull PacketBuffer buffer, @Nullable FluidStack stack) {
        if (stack == null) {
            buffer.writeBoolean(true);
        } else {
            buffer.writeBoolean(false);
            buffer.writeCompoundTag(stack.writeToNBT(new NBTTagCompound()));
        }
    }

    static @Nullable FluidStack readFluidStack(@NotNull PacketBuffer buffer) {
        if (buffer.readBoolean()) {
            return null;
        }
        try {
            return FluidStack.loadFluidStackFromNBT(buffer.readCompoundTag());
        } catch (IOException e) {
            GTLog.logger.error("Exception reading a FluidStack from a PacketBuffer!", e);
            return null;
        }
    }
}
