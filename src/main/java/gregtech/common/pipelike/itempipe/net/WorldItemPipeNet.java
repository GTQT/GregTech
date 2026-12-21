package gregtech.common.pipelike.itempipe.net;

import gregtech.api.pipenet.WorldPipeNet;
import gregtech.api.unification.material.properties.ItemPipeProperties;

import net.minecraft.world.World;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.function.BiConsumer;
import java.util.function.Function;

public class WorldItemPipeNet extends WorldPipeNet<ItemPipeProperties, ItemPipeNet> {

    private static final String DATA_ID_BASE = "gregtech.item_pipe_net";

    public static WorldItemPipeNet getWorldPipeNet(World world) {
        if (world == null) {
            throw new IllegalArgumentException("world must not be null");
        }
        final String dataID = getDataID(DATA_ID_BASE, world);
        WorldItemPipeNet netWorldData = resolveOrCreate(
                dataID,
                id -> (WorldItemPipeNet) world.loadData(WorldItemPipeNet.class, id),
                world::setData);
        netWorldData.setWorldAndInit(world);
        return netWorldData;
    }

    @NotNull
    static WorldItemPipeNet resolveOrCreate(@NotNull String dataID,
                                            @NotNull Function<String, @Nullable WorldItemPipeNet> loader,
                                            @NotNull BiConsumer<String, WorldItemPipeNet> registrar) {
        WorldItemPipeNet netWorldData = loader.apply(dataID);
        if (netWorldData == null) {
            netWorldData = new WorldItemPipeNet(dataID);
            registrar.accept(dataID, netWorldData);
        }
        return netWorldData;
    }

    public WorldItemPipeNet(String name) {
        super(name);
    }

    @Override
    protected ItemPipeNet createNetInstance() {
        return new ItemPipeNet(this);
    }
}
