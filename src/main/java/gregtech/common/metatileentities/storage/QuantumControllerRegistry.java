package gregtech.common.metatileentities.storage;

import gregtech.api.GTValues;
import gregtech.api.capability.IQuantumController;
import gregtech.api.capability.IQuantumStorage;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.util.GTUtility;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.event.world.ChunkEvent;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongSet;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Consumer;

@Mod.EventBusSubscriber(modid = GTValues.MODID)
public final class QuantumControllerRegistry {

    private static final WeakHashMap<World, Long2ObjectMap<Set<MetaTileEntityQuantumStorageController>>> BY_WORLD = new WeakHashMap<>();

    private QuantumControllerRegistry() {}

    static long chunkKey(@NotNull BlockPos pos) {
        return ChunkPos.asLong(pos.getX() >> 4, pos.getZ() >> 4);
    }

    static long chunkKey(@NotNull ChunkPos pos) {
        return ChunkPos.asLong(pos.x, pos.z);
    }

    static void updateRegistration(@Nullable World world,
                                   @NotNull MetaTileEntityQuantumStorageController controller,
                                   @NotNull LongSet previousChunks,
                                   @NotNull LongSet nextChunks) {
        if (world == null || world.isRemote) return;
        Long2ObjectMap<Set<MetaTileEntityQuantumStorageController>> byChunk = BY_WORLD.get(world);
        if (byChunk != null && !previousChunks.isEmpty()) {
            LongIterator it = previousChunks.iterator();
            while (it.hasNext()) {
                long key = it.nextLong();
                if (!nextChunks.contains(key)) removeFromChunk(byChunk, key, controller);
            }
            if (byChunk.isEmpty() && nextChunks.isEmpty()) BY_WORLD.remove(world);
        }
        if (!nextChunks.isEmpty()) {
            if (byChunk == null) {
                byChunk = new Long2ObjectOpenHashMap<>();
                BY_WORLD.put(world, byChunk);
            }
            LongIterator it = nextChunks.iterator();
            while (it.hasNext()) {
                byChunk.computeIfAbsent(it.nextLong(), k -> Collections.newSetFromMap(new WeakHashMap<>())).add(controller);
            }
        }
        previousChunks.clear();
        previousChunks.addAll(nextChunks);
    }

    static void unregister(@Nullable World world,
                           @NotNull MetaTileEntityQuantumStorageController controller,
                           @NotNull LongSet registeredChunks) {
        if (registeredChunks.isEmpty()) return;
        if (world != null) {
            Long2ObjectMap<Set<MetaTileEntityQuantumStorageController>> byChunk = BY_WORLD.get(world);
            if (byChunk != null) {
                LongIterator it = registeredChunks.iterator();
                while (it.hasNext()) removeFromChunk(byChunk, it.nextLong(), controller);
                if (byChunk.isEmpty()) BY_WORLD.remove(world);
            }
        }
        registeredChunks.clear();
    }

    public static void markDirtyAround(@Nullable World world, @Nullable BlockPos pos) {
        if (world == null || world.isRemote || pos == null) return;
        Long2ObjectMap<Set<MetaTileEntityQuantumStorageController>> byChunk = BY_WORLD.get(world);
        if (byChunk == null) return;
        Set<MetaTileEntityQuantumStorageController> controllers = byChunk.get(chunkKey(pos));
        if (controllers == null || controllers.isEmpty()) return;
        for (MetaTileEntityQuantumStorageController controller : controllers) {
            if (controller != null && controller.isQuantumOnline() && controller.isInRange(pos)) {
                controller.markTopologyDirty();
            }
        }
    }

    public static @Nullable IQuantumController resolveController(@NotNull IQuantumStorage<?> member,
                                                                 @Nullable IQuantumController cached,
                                                                 @NotNull Consumer<@Nullable IQuantumController> cacheUpdater) {
        BlockPos controllerPos = member.getControllerPos();
        if (controllerPos == null) return null;
        if (cached != null) {
            if (cached.isQuantumOnline()) return cached;
            cacheUpdater.accept(null);
        }
        World world = member.getWorld();
        if (world == null || !world.isBlockLoaded(controllerPos, false)) return null;
        MetaTileEntity mte = GTUtility.getMetaTileEntity(world, controllerPos);
        if (mte instanceof IQuantumController quantumController) {
            if (!quantumController.isQuantumOnline()) return null;
            cacheUpdater.accept(quantumController);
            return quantumController;
        }
        if (!world.isRemote && member.isQuantumOnline()) {
            member.setDisconnected();
            member.tryFindNetwork();
        }
        return null;
    }

    public static void notifyMemberUnloading(@NotNull IQuantumStorage<?> member, @Nullable IQuantumController owner) {
        BlockPos pos = member.getPos();
        if (owner != null && pos != null) owner.onMemberChunkUnloading(pos, member);
    }

    public static void notifyMemberDetached(@NotNull IQuantumStorage<?> member, @Nullable IQuantumController owner) {
        World world = member.getWorld();
        BlockPos pos = member.getPos();
        if (world == null || world.isRemote || pos == null) return;
        if (owner != null) owner.onMemberRemoved(pos, member);
        else if (member.canConnectToQuantumNetwork()) markDirtyAround(world, pos);
    }

    static boolean isRegistered(@NotNull World world, @NotNull MetaTileEntityQuantumStorageController controller) {
        Long2ObjectMap<Set<MetaTileEntityQuantumStorageController>> byChunk = BY_WORLD.get(world);
        if (byChunk == null) return false;
        for (Set<MetaTileEntityQuantumStorageController> controllers : byChunk.values()) {
            if (controllers.contains(controller)) return true;
        }
        return false;
    }

    static boolean hasWorld(@NotNull World world) {
        return BY_WORLD.containsKey(world);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onChunkUnload(ChunkEvent.Unload event) {
        World world = event.getWorld();
        Chunk chunk = event.getChunk();
        if (world == null || world.isRemote || chunk == null) return;
        for (TileEntity te : chunk.getTileEntityMap().values()) {
            if (te instanceof IGregTechTileEntity gtte) {
                MetaTileEntity mte = gtte.getMetaTileEntity();
                if (mte instanceof MetaTileEntityQuantumStorageController controller) controller.onChunkUnloading();
                else if (mte instanceof IQuantumStorage<?> storage) storage.onChunkUnloading();
            }
        }
        Long2ObjectMap<Set<MetaTileEntityQuantumStorageController>> byChunk = BY_WORLD.get(world);
        if (byChunk == null) return;
        long chunkKey = chunkKey(chunk.getPos());
        Set<MetaTileEntityQuantumStorageController> controllers = byChunk.get(chunkKey);
        if (controllers == null || controllers.isEmpty()) return;
        for (MetaTileEntityQuantumStorageController controller : controllers) {
            if (controller != null) controller.onTrackedChunkUnloading(chunkKey);
        }
    }

    @SubscribeEvent
    public static void onChunkLoad(ChunkEvent.Load event) {
        World world = event.getWorld();
        Chunk chunk = event.getChunk();
        if (world == null || world.isRemote || chunk == null) return;
        Long2ObjectMap<Set<MetaTileEntityQuantumStorageController>> byChunk = BY_WORLD.get(world);
        if (byChunk == null) return;
        Set<MetaTileEntityQuantumStorageController> controllers = byChunk.get(chunkKey(chunk.getPos()));
        if (controllers == null || controllers.isEmpty()) return;
        for (MetaTileEntityQuantumStorageController controller : controllers) {
            if (controller != null && controller.isQuantumOnline()) controller.markTopologyDirty();
        }
    }

    @SubscribeEvent
    public static void onWorldUnload(WorldEvent.Unload event) {
        World world = event.getWorld();
        if (world == null || world.isRemote) return;
        Long2ObjectMap<Set<MetaTileEntityQuantumStorageController>> byChunk = BY_WORLD.remove(world);
        if (byChunk == null) return;
        for (Set<MetaTileEntityQuantumStorageController> controllers : byChunk.values()) {
            for (MetaTileEntityQuantumStorageController controller : controllers) {
                if (controller != null) controller.onChunkUnloading();
            }
        }
    }

    private static void removeFromChunk(Long2ObjectMap<Set<MetaTileEntityQuantumStorageController>> byChunk,
                                        long chunkKey,
                                        MetaTileEntityQuantumStorageController controller) {
        Set<MetaTileEntityQuantumStorageController> controllers = byChunk.get(chunkKey);
        if (controllers != null) {
            controllers.remove(controller);
            if (controllers.isEmpty()) byChunk.remove(chunkKey);
        }
    }
}
