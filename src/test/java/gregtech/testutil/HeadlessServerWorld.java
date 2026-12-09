package gregtech.testutil;

import gregtech.api.util.world.DummySaveHandler;

import net.minecraft.profiler.Profiler;
import net.minecraft.world.GameType;
import net.minecraft.world.World;
import net.minecraft.world.WorldProviderSurface;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.storage.WorldInfo;

public final class HeadlessServerWorld extends World {

    public HeadlessServerWorld() {
        super(new DummySaveHandler(),
                new WorldInfo(new WorldSettings(0L, GameType.SURVIVAL, false, false, WorldType.DEFAULT), "unit_test"),
                new WorldProviderSurface(), new Profiler(), false);
    }

    @Override
    protected IChunkProvider createChunkProvider() {
        throw new UnsupportedOperationException();
    }

    @Override
    protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) {
        return false;
    }
}
