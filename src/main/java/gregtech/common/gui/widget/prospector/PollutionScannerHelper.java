package gregtech.common.gui.widget.prospector;

import gregtech.api.util.GTLog;

import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

/**
 * Optional bridge to Thaumcraft's aura flux, which is the pollution source used by the downstream Pollution addon.
 */
public final class PollutionScannerHelper {

    private static final String AURA_HELPER = "thaumcraft.api.aura.AuraHelper";
    private static boolean resolved;
    private static Method getFlux;

    private PollutionScannerHelper() {}

    public static int getChunkPollution(World world, int chunkX, int chunkZ) {
        resolve();
        if (getFlux == null) return 0;

        int x = chunkX * 16 + 8;
        int z = chunkZ * 16 + 8;
        int y = Math.min(world.getHeight(x, z), world.getActualHeight() - 1);
        try {
            Object result = getFlux.invoke(null, world, new BlockPos(x, y, z));
            return result instanceof Number ? Math.max(0, ((Number) result).intValue()) : 0;
        } catch (ReflectiveOperationException e) {
            GTLog.logger.error("Failed to query Thaumcraft aura flux for prospector pollution mode", e);
            getFlux = null;
            return 0;
        }
    }

    private static synchronized void resolve() {
        if (resolved) return;
        resolved = true;
        try {
            Class<?> helper = Class.forName(AURA_HELPER);
            Method method = helper.getMethod("getFlux", World.class, BlockPos.class);
            if (!Modifier.isStatic(method.getModifiers())) {
                GTLog.logger.error("Thaumcraft AuraHelper.getFlux is no longer static; prospector pollution mode is disabled");
                return;
            }
            getFlux = method;
        } catch (ClassNotFoundException ignored) {
            // Thaumcraft is optional.
        } catch (NoSuchMethodException e) {
            GTLog.logger.error("Thaumcraft AuraHelper.getFlux signature changed; prospector pollution mode is disabled", e);
        }
    }
}
