package gregtech.common.pipelike.laser.net;

import gregtech.api.pipenet.WorldPipeNet;
import gregtech.common.pipelike.laser.LaserPipeProperties;

import net.minecraft.world.World;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.function.BiConsumer;
import java.util.function.Function;

public class WorldLaserPipeNet extends WorldPipeNet<LaserPipeProperties, LaserPipeNet> {

    private static final String DATA_ID_BASE = "gregtech.laser_pipe_net";

    public WorldLaserPipeNet(String name) {
        super(name);
    }

    @NotNull
    public static WorldLaserPipeNet getWorldPipeNet(@NotNull World world) {
        if (world == null) {
            throw new IllegalArgumentException("world must not be null");
        }
        final String dataID = getDataID(DATA_ID_BASE, world);
        WorldLaserPipeNet netWorldData = resolveOrCreate(
                dataID,
                id -> (WorldLaserPipeNet) world.loadData(WorldLaserPipeNet.class, id),
                world::setData);
        netWorldData.setWorldAndInit(world);
        return netWorldData;
    }

    @NotNull
    static WorldLaserPipeNet resolveOrCreate(@NotNull String dataID,
                                             @NotNull Function<String, @Nullable WorldLaserPipeNet> loader,
                                             @NotNull BiConsumer<String, WorldLaserPipeNet> registrar) {
        WorldLaserPipeNet netWorldData = loader.apply(dataID);
        if (netWorldData == null) {
            netWorldData = new WorldLaserPipeNet(dataID);
            registrar.accept(dataID, netWorldData);
        }
        return netWorldData;
    }

    @Override
    protected LaserPipeNet createNetInstance() {
        return new LaserPipeNet(this);
    }
}
