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

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.BlockPos.MutableBlockPos;
import net.minecraft.util.math.Vec3i;
import net.minecraft.world.World;

import java.util.List;
import java.util.Random;

/**
 * Shared small-ore generation used by the independent small-ore layer and by vein placer small ores.
 */
public final class SmallOreGenerator {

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

        for (SmallOreDefinition definition : definitions) {
            if (!definition.getDimensionFilter().test(world.provider)) continue;

            BlockLeanOre leanBlock = findLeanOreBlock(definition.getMaterial());
            if (leanBlock == null) continue;

            int amount = definition.getAmount();
            int smallOresToGenerate = Math.max(1, amount / 2 + random.nextInt(amount) / 2);
            int minY = definition.getMinY();
            int maxY = definition.getMaxY();
            for (int i = 0; i < smallOresToGenerate; i++) {
                int x = chunkBaseX + 8 + random.nextInt(16);
                int z = chunkBaseZ + 8 + random.nextInt(16);
                int y = minY + random.nextInt(Math.max(1, maxY - minY));
                place(world, leanBlock, x, y, z, pos);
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

        BlockLeanOre primary = findLeanOreBlock(layered.getPrimary());
        BlockLeanOre secondary = findLeanOreBlock(layered.getSecondary());
        BlockLeanOre between = findLeanOreBlock(layered.getBetween());
        BlockLeanOre sporadic = findLeanOreBlock(layered.getSporadic());
        if (primary == null && secondary == null && between == null && sporadic == null) return;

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

    private static boolean place(World world, BlockLeanOre leanBlock, int x, int y, int z, MutableBlockPos pos) {
        if (leanBlock == null || y < WorldHeightCompat.minY(world) || y >= world.getActualHeight()) return false;
        pos.setPos(x, y, z);
        IBlockState currentState = world.getBlockState(pos);
        StoneType stoneType = StoneType.computeStoneType(currentState, world, pos);
        if (stoneType == null) return false;
        world.setBlockState(pos, leanBlock.getOreBlock(stoneType), 16);
        return true;
    }

    private static BlockLeanOre findLeanOreBlock(FillerEntry layer) {
        for (IBlockState state : layer.getPossibleResults()) {
            Block block = state.getBlock();
            if (block instanceof BlockOre oreBlock) {
                BlockLeanOre leanBlock = findLeanOreBlock(oreBlock.material);
                if (leanBlock != null) return leanBlock;
            }
        }
        return null;
    }

    private static BlockLeanOre findLeanOreBlock(Material material) {
        for (BlockLeanOre block : MetaBlocks.LEAN_ORES) {
            if (block.material == material) {
                return block;
            }
        }
        return null;
    }
}
