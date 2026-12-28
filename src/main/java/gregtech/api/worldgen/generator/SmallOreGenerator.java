package gregtech.api.worldgen.generator;

import gregtech.api.unification.material.Material;
import gregtech.api.unification.ore.StoneType;
import gregtech.api.worldgen.config.OreDepositDefinition;
import gregtech.api.worldgen.config.SmallOreDefinition;
import gregtech.api.worldgen.config.WorldGenRegistry;
import gregtech.api.worldgen.filler.BlockFiller;
import gregtech.api.worldgen.filler.FillerEntry;
import gregtech.api.worldgen.filler.LayeredBlockFiller;
import gregtech.common.ConfigHolder;
import gregtech.common.blocks.BlockLeanOre;
import gregtech.common.blocks.BlockOre;
import gregtech.common.blocks.MetaBlocks;

import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.BlockPos.MutableBlockPos;
import net.minecraft.util.math.Vec3i;
import net.minecraft.world.World;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.function.BiFunction;
import java.util.function.Function;

/**
 * Shared small-ore generation used by the independent small-ore layer and by vein placer small ores.
 */
public final class SmallOreGenerator {

    private static final Function<BlockLeanOre, Material> BLOCK_MATERIAL = block -> block.material;
    private static final Function<BlockLeanOre, Collection<StoneType>> BLOCK_ALLOWED_STONES =
            block -> block.STONE_TYPE.getAllowedValues();
    private static final Function<IBlockState, @Nullable Material> STATE_ORE_MATERIAL =
            state -> state.getBlock() instanceof BlockOre oreBlock ? oreBlock.material : null;

    private SmallOreGenerator() {}

    /**
     * Generates independent small ores for one chunk. This is the GT5U small-ore layer and does not depend on veins.
     */
    public static void generateChunk(World world, int chunkX, int chunkZ) {
        List<SmallOreDefinition> definitions = WorldGenRegistry.getSmallOreDefinitions();
        if (definitions.isEmpty()) return;

        long seed = world.getSeed();
        seed = seed * 31L + chunkX;
        seed = seed * 31L + chunkZ;
        Random random = new Random(seed);
        int chunkBaseX = chunkX * 16;
        int chunkBaseZ = chunkZ * 16;
        MutableBlockPos pos = new MutableBlockPos();
        List<BlockLeanOre> candidates = new ArrayList<>(4);

        for (SmallOreDefinition definition : definitions) {
            if (!definition.getDimensionFilter().test(world.provider)) continue;

            collectForMaterial(MetaBlocks.LEAN_ORES, BLOCK_MATERIAL, definition.getMaterial(), candidates);
            if (candidates.isEmpty()) continue;

            int amount = definition.getAmount();
            int smallOresToGenerate = Math.max(1, amount / 2 + random.nextInt(amount) / 2);
            int minY = definition.getMinY();
            int maxY = definition.getMaxY();
            for (int i = 0; i < smallOresToGenerate; i++) {
                int x = chunkBaseX + 8 + random.nextInt(16);
                int z = chunkBaseZ + 8 + random.nextInt(16);
                int y = minY + random.nextInt(Math.max(1, maxY - minY));
                place(world, candidates, x, y, z, pos);
            }
        }
    }

    /**
     * Port of GT5U's placer small ores. For a successfully placed vein, the count is based on the overlap of the
     * vein's bounding box with the chunk's 16x16 placement window (biased by GT5U's +2 offset) and the equivalent
     * integer density modulus. Each count attempt places up to four small ores using the vein's
     * primary/secondary/between/sporadic materials and GT5U's fixed Y ranges.
     */
    public static void generateOreVeinSmallOres(World world, OreDepositDefinition definition, BlockPos veinCenter,
                                                int chunkX, int chunkZ) {
        BlockFiller filler = definition.getBlockFiller();
        if (!(filler instanceof LayeredBlockFiller layered)) return;

        Vec3i maxSize = definition.getShapeGenerator().getMaxSize();
        int chunkBaseX = chunkX * 16;
        int chunkBaseZ = chunkZ * 16;
        int limitWestX = Math.max(veinCenter.getX() - maxSize.getX() / 2, chunkBaseX + 2);
        int limitEastX = Math.min(veinCenter.getX() + maxSize.getX() / 2 + 1, chunkBaseX + 18);
        int limitNorthZ = Math.max(veinCenter.getZ() - maxSize.getZ() / 2, chunkBaseZ + 2);
        int limitSouthZ = Math.min(veinCenter.getZ() + maxSize.getZ() / 2 + 1, chunkBaseZ + 18);
        if (limitWestX >= limitEastX || limitNorthZ >= limitSouthZ) return;

        // GT5U 的伴生小矿按整数密度模数计算数量；当前定义的 density 是填充率，取倒数还原为等价模数。
        float density = definition.getDensity();
        if (density <= 0.0f) return;
        int densityModulus = Math.max(1, Math.round(1.0f / density));
        int smallOresToGenerate = (limitEastX - limitWestX) * (limitSouthZ - limitNorthZ)
                * densityModulus / 10 * ConfigHolder.worldgen.oreveinPlacerOresMultiplier;
        if (smallOresToGenerate <= 0) return;

        List<BlockLeanOre> primary = findLeanOreBlocks(layered.getPrimary());
        List<BlockLeanOre> secondary = findLeanOreBlocks(layered.getSecondary());
        List<BlockLeanOre> between = findLeanOreBlocks(layered.getBetween());
        List<BlockLeanOre> sporadic = findLeanOreBlocks(layered.getSporadic());
        if (primary.isEmpty() && secondary.isEmpty() && between.isEmpty() && sporadic.isEmpty()) return;

        long seed = world.getSeed();
        seed = seed * 31L + chunkX;
        seed = seed * 31L + chunkZ;
        seed = seed * 31L + veinCenter.getX();
        seed = seed * 31L + veinCenter.getY();
        seed = seed * 31L + veinCenter.getZ();
        seed = seed * 31L + definition.getDepositName().hashCode();
        Random random = new Random(seed);
        MutableBlockPos pos = new MutableBlockPos();
        for (int i = 0; i < smallOresToGenerate; i++) {
            int tX = random.nextInt(16) + chunkBaseX + 2;
            int tZ = random.nextInt(16) + chunkBaseZ + 2;
            int tY = random.nextInt(160) + 10;
            place(world, primary, tX, tY, tZ, pos);

            tX = random.nextInt(16) + chunkBaseX + 2;
            tZ = random.nextInt(16) + chunkBaseZ + 2;
            tY = random.nextInt(160) + 10;
            place(world, secondary, tX, tY, tZ, pos);

            tX = random.nextInt(16) + chunkBaseX + 2;
            tZ = random.nextInt(16) + chunkBaseZ + 2;
            tY = random.nextInt(160) + 10;
            place(world, between, tX, tY, tZ, pos);

            tX = random.nextInt(16) + chunkBaseX + 2;
            tZ = random.nextInt(16) + chunkBaseZ + 2;
            tY = random.nextInt(190) + 10;
            place(world, sporadic, tX, tY, tZ, pos);
        }
    }

    private static boolean place(World world, List<BlockLeanOre> candidates, int x, int y, int z,
                                 MutableBlockPos pos) {
        if (candidates.isEmpty() || y < WorldHeightCompat.minY(world) || y >= world.getActualHeight()) return false;
        pos.setPos(x, y, z);
        IBlockState currentState = world.getBlockState(pos);
        StoneType stoneType = StoneType.computeStoneType(currentState, world, pos);
        IBlockState oreState = resolveOreState(candidates, BLOCK_ALLOWED_STONES, BlockLeanOre::getOreBlock, stoneType);
        if (oreState == null) return false;
        world.setBlockState(pos, oreState, 16);
        return true;
    }

    private static List<BlockLeanOre> findLeanOreBlocks(FillerEntry layer) {
        return findForLayerEntries(layer.getPossibleResults(), STATE_ORE_MATERIAL, MetaBlocks.LEAN_ORES,
                BLOCK_MATERIAL);
    }

    static <T> void collectForMaterial(List<? extends T> allBlocks, Function<? super T, Material> materialOf,
                                       @Nullable Material target, List<T> out) {
        out.clear();
        if (target == null) return;
        for (int i = 0, size = allBlocks.size(); i < size; i++) {
            T block = allBlocks.get(i);
            if (materialOf.apply(block) == target) {
                out.add(block);
            }
        }
    }

    static <S, T> List<T> findForLayerEntries(Iterable<? extends S> entries,
                                              Function<? super S, @Nullable Material> entryMaterial,
                                              List<? extends T> allBlocks,
                                              Function<? super T, Material> blockMaterial) {
        List<T> out = new ArrayList<>(4);
        for (S entry : entries) {
            Material material = entryMaterial.apply(entry);
            if (material == null) continue;
            collectForMaterial(allBlocks, blockMaterial, material, out);
            if (!out.isEmpty()) return out;
        }
        return Collections.emptyList();
    }

    static <T> @Nullable IBlockState resolveOreState(List<? extends T> candidates,
                                                     Function<? super T, ? extends Collection<StoneType>> allowedStones,
                                                     BiFunction<? super T, StoneType, IBlockState> stateForStone,
                                                     @Nullable StoneType stoneType) {
        if (stoneType == null) return null;
        for (int i = 0, size = candidates.size(); i < size; i++) {
            T candidate = candidates.get(i);
            if (allowedStones.apply(candidate).contains(stoneType)) {
                return stateForStone.apply(candidate, stoneType);
            }
        }
        return null;
    }
}
