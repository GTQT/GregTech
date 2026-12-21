package gregtech.common.blocks.bedrock;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.common.util.Constants;

import org.jetbrains.annotations.NotNull;

/**
 * Pure Java 8 tick, coordinate, eruption-guard, and NBT helper for {@link TileEntityBedrockFluidSpring}
 * with zero static initialization.
 */
public final class BedrockFluidSpringHelper {

    public static final int MIN_INTERVAL = 500;
    public static final int MAX_INTERVAL = 800;
    public static final int INITIAL_INTERVAL = MIN_INTERVAL + 200;
    public static final int INTERVAL_SPAN = MAX_INTERVAL - MIN_INTERVAL + 1;

    public static final String NBT_TIMER = "Timer";
    public static final String NBT_TICKS_UNTIL_ERUPTION = "TicksUntilEruption";

    private BedrockFluidSpringHelper() {}

    public static boolean shouldTick(boolean worldPresent, boolean isRemote) {
        return worldPresent && !isRemote;
    }

    public static int advanceTimer(int currentTimer) {
        return currentTimer + 1;
    }

    public static boolean isEruptionReady(int timer, int ticksUntilEruption) {
        return timer >= ticksUntilEruption;
    }

    public static int computeNextInterval(int randomOffset) {
        return MIN_INTERVAL + randomOffset;
    }

    public static int chunkCoordFromBlock(int blockCoord) {
        return blockCoord >> 4;
    }

    public static boolean hasRemainingOperations(int operationsRemaining) {
        return operationsRemaining > 0;
    }

    public static boolean canEruptFluid(boolean hasFluid, boolean hasFluidBlock) {
        return hasFluid && hasFluidBlock;
    }

    public static void writeStateToNbt(@NotNull NBTTagCompound compound, int timer, int ticksUntilEruption) {
        compound.setInteger(NBT_TIMER, timer);
        compound.setInteger(NBT_TICKS_UNTIL_ERUPTION, ticksUntilEruption);
    }

    public static int readTimerFromNbt(@NotNull NBTTagCompound compound) {
        return compound.getInteger(NBT_TIMER);
    }

    public static int readTicksUntilEruptionFromNbt(@NotNull NBTTagCompound compound) {
        if (compound.hasKey(NBT_TICKS_UNTIL_ERUPTION, Constants.NBT.TAG_ANY_NUMERIC)) {
            return compound.getInteger(NBT_TICKS_UNTIL_ERUPTION);
        }
        return INITIAL_INTERVAL;
    }
}
