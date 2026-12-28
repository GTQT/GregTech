package gregtech.client.mui.prospector;

import gregtech.api.util.GTLog;
import gregtech.api.util.Mods;
import gregtech.common.mui.prospector.ProspectorMode;
import gregtech.common.mui.prospector.ProspectorResults;
import gregtech.core.network.packets.PacketProspecting;
import gregtech.integration.xaero.ColorUtility;

import net.minecraft.client.Minecraft;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.awt.Color;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;
import java.util.StringJoiner;

@SideOnly(Side.CLIENT)
final class XaeroWaypoints {

    private static final int[] COLORS = {
            0x000000, 0x000080, 0x008000, 0x008080, 0x800000, 0x800080, 0x808000, 0xC0C0C0,
            0x808080, 0x0000FF, 0x00FF00, 0x00FFFF, 0xFF0000, 0xFF00FF, 0xFFFF00, 0xFFFFFF
    };

    private XaeroWaypoints() {}

    static boolean available() {
        return Loader.isModLoaded(Mods.Names.XAEROS_MINIMAP);
    }

    static boolean add(ProspectorResults results, int index, Map<String, ProspectorResource> resources) {
        PacketProspecting packet = results.chunk(index);
        if (!available() || packet == null || packet.mode == ProspectorMode.POLLUTION) return false;
        int x = (packet.chunkX << 4) + 8;
        int z = (packet.chunkZ << 4) + 8;
        int y;
        int color = 0;
        String name;
        if (packet.mode.isOreMode()) {
            ProspectorResults.Sample sample = results.sample(index);
            if (!sample.height().isPresent()) return false;
            y = sample.height().getAsInt();
            int maximum = 0;
            StringJoiner names = new StringJoiner(", ");
            for (Map.Entry<String, ProspectorResults.Heights> ore : sample.ores().entrySet()) {
                names.add(results.name(ore.getKey()));
                if (ore.getValue().count() > maximum) {
                    maximum = ore.getValue().count();
                    color = resources.get(ore.getKey()).color;
                }
            }
            name = names.toString();
        } else {
            if (packet.map[0][0] == null) return false;
            String key = packet.map[0][0].get(1);
            if (!results.matches(key)) return false;
            name = results.name(key);
            color = resources.get(key).color;
            y = Minecraft.getMinecraft().world.getHeight(x, z);
        }
        if (name.isEmpty()) return false;
        try {
            return insert(x, y, z, name, nearestColor(color));
        } catch (ReflectiveOperationException | LinkageError e) {
            GTLog.logger.error("Could not save Xaero prospector waypoint {} at {}, {}, {}", name, x, y, z, e);
            return false;
        }
    }

    @SuppressWarnings("unchecked")
    private static boolean insert(int x, int y, int z, String name, int color) throws ReflectiveOperationException {
        Class<?> sessionType = Class.forName("xaero.common.XaeroMinimapSession");
        Object session = sessionType.getMethod("getCurrentSession").invoke(null);
        if (session == null) return false;
        Object manager = sessionType.getMethod("getWaypointsManager").invoke(session);
        if (manager == null) return false;
        Object world = manager.getClass().getMethod("getCurrentWorld").invoke(manager);
        if (world == null) return false;
        Object set = manager.getClass().getMethod("getWaypoints").invoke(manager);
        if (set == null) return false;
        Object entries = set.getClass().getMethod("getList").invoke(set);
        if (!(entries instanceof List<?>)) return false;
        List<Object> list = (List<Object>) entries;
        Class<?> type = Class.forName("xaero.common.minimap.waypoints.Waypoint");
        Method getX = type.getMethod("getX");
        Method getY = type.getMethod("getY");
        Method getZ = type.getMethod("getZ");
        for (Object existing : list) {
            if (type.isInstance(existing) && getX.invoke(existing).equals(x) && getY.invoke(existing).equals(y) &&
                    getZ.invoke(existing).equals(z)) return false;
        }

        Object mod = sessionType.getMethod("getModMain").invoke(session);
        if (mod == null) return false;
        Object settings = mod.getClass().getMethod("getSettings").invoke(mod);
        if (settings == null) return false;
        Method save = settings.getClass().getMethod("saveWaypoints",
                Class.forName("xaero.common.minimap.waypoints.WaypointWorld"));
        Object waypoint = type.getConstructor(int.class, int.class, int.class, String.class, String.class, int.class)
                .newInstance(x, y, z, name, name.substring(0, 1), color);
        list.add(waypoint);
        try {
            save.invoke(settings, world);
            return true;
        } catch (ReflectiveOperationException | LinkageError e) {
            list.remove(waypoint);
            throw e;
        }
    }

    private static int nearestColor(int rgb) {
        double[] target = ColorUtility.getLab(new Color(rgb));
        int best = 0;
        double min = Double.MAX_VALUE;
        for (int i = 0; i < COLORS.length; i++) {
            double[] candidate = ColorUtility.getLab(new Color(COLORS[i]));
            double distance = 0;
            for (int j = 0; j < 3; j++) {
                double delta = target[j] - candidate[j];
                distance += delta * delta;
            }
            if (distance < min) {
                best = i;
                min = distance;
            }
        }
        return best;
    }
}
