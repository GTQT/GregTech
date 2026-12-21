package gregtech.common.blocks;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Random;

/**
 * Pure Java 8 registration and fire-spread algorithm helper for {@link BlockMoltenCorium}
 * with zero static initialization.
 */
public final class BlockMoltenCoriumHelper {

    public static final int VISCOSITY_TICK_RATE_DIVISOR = 200;
    public static final int MAX_BURNING_SCAN_Y = 256;
    public static final int LATERAL_FIRE_ATTEMPTS = 3;

    public static final int BLOCK_AIR = 0;
    public static final int BLOCK_SOLID = 1;
    public static final int BLOCK_NON_BLOCKING = 2;

    private BlockMoltenCoriumHelper() {}

    /**
     * Narrow world probe used by {@link #spreadFire} and {@link #isSurroundingFlammable}.
     */
    public interface CoriumFireWorld {

        int getWorldHeight();

        boolean isBlockLoaded(int x, int y, int z);

        int classifyBlock(int x, int y, int z);

        boolean isAirBlock(int x, int y, int z);

        boolean isMaterialFlammable(int x, int y, int z);

        void ignite(int targetX, int targetY, int targetZ, int sourceX, int sourceY, int sourceZ);
    }

    public static int computeTickRate(int viscosity) {
        return viscosity / VISCOSITY_TICK_RATE_DIVISOR;
    }

    @NotNull
    public static String buildFluidRegistryPath(@NotNull String fluidName) {
        return "fluid." + fluidName;
    }

    @Nullable
    public static Boolean isEntityInsideLava(boolean isLavaMaterial) {
        return isLavaMaterial ? Boolean.TRUE : null;
    }

    public static boolean canBlockBurn(@NotNull CoriumFireWorld world, int x, int y, int z) {
        return (y < 0 || y >= MAX_BURNING_SCAN_Y || world.isBlockLoaded(x, y, z)) &&
                world.isMaterialFlammable(x, y, z);
    }

    public static boolean isSurroundingFlammable(@NotNull CoriumFireWorld world, int x, int y, int z) {
        return canBlockBurn(world, x, y - 1, z) ||
                canBlockBurn(world, x, y + 1, z) ||
                canBlockBurn(world, x, y, z - 1) ||
                canBlockBurn(world, x, y, z + 1) ||
                canBlockBurn(world, x - 1, y, z) ||
                canBlockBurn(world, x + 1, y, z);
    }

    public static void spreadFire(@NotNull CoriumFireWorld world, int sourceX, int sourceY, int sourceZ,
                                  @NotNull Random rand) {
        int verticalSteps = rand.nextInt(3);
        if (verticalSteps > 0) {
            int x = sourceX;
            int y = sourceY;
            int z = sourceZ;
            for (int step = 0; step < verticalSteps; step++) {
                x += rand.nextInt(3) - 1;
                y += 1;
                z += rand.nextInt(3) - 1;

                if (y >= 0 && y < world.getWorldHeight() && !world.isBlockLoaded(x, y, z)) {
                    return;
                }

                int kind = world.classifyBlock(x, y, z);
                if (kind == BLOCK_AIR) {
                    if (isSurroundingFlammable(world, x, y, z)) {
                        world.ignite(x, y, z, sourceX, sourceY, sourceZ);
                        return;
                    }
                } else if (kind == BLOCK_SOLID) {
                    return;
                }
            }
        } else {
            for (int attempt = 0; attempt < LATERAL_FIRE_ATTEMPTS; attempt++) {
                int x = sourceX + rand.nextInt(3) - 1;
                int z = sourceZ + rand.nextInt(3) - 1;

                if (sourceY >= 0 && sourceY < MAX_BURNING_SCAN_Y && !world.isBlockLoaded(x, sourceY, z)) {
                    return;
                }

                if (world.isAirBlock(x, sourceY + 1, z) && canBlockBurn(world, x, sourceY, z)) {
                    world.ignite(x, sourceY + 1, z, sourceX, sourceY, sourceZ);
                }
            }
        }
    }
}
