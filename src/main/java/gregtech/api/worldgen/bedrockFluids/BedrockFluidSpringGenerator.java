package gregtech.api.worldgen.bedrockFluids;

import gregtech.api.util.random.XoShiRo256PlusPlusRandom;
import gregtech.api.worldgen.config.BedrockFluidDepositDefinition;
import gregtech.api.worldgen.generator.WorldHeightCompat;
import gregtech.common.blocks.MetaBlocks;

import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.gen.IChunkGenerator;
import net.minecraftforge.fml.common.IWorldGenerator;

import java.util.Random;

/**
 * 基岩流体泉生成器：在基岩流体矿脉单位（8x8 区块）中心位置的基岩层生成 12~16 个泉喷口。
 * 喷口以矿脉单位中心为基准呈高斯分布（越靠近中心密度越高），替换所在位置的基岩。
 * <p>
 * 仅在矿脉单位中心区块 populate 时运行一次；位置由世界种子 + 矿脉单位坐标确定性决定，
 * 同一世界多次生成结果一致，无需存档记录喷口位置。
 */
public class BedrockFluidSpringGenerator implements IWorldGenerator {

    public static final BedrockFluidSpringGenerator INSTANCE = new BedrockFluidSpringGenerator();

    private BedrockFluidSpringGenerator() {}

    @Override
    public void generate(Random random, int chunkX, int chunkZ, World world, IChunkGenerator chunkGenerator,
                         IChunkProvider chunkProvider) {
        // 只在矿脉单位中心区块生成，避免重复
        if (!BedrockSpringLayout.isCenterChunk(chunkX, chunkZ)) return;

        BedrockFluidVeinHandler.FluidVeinWorldEntry entry = BedrockFluidVeinHandler
                .getFluidVeinWorldEntry(world, chunkX, chunkZ);
        if (entry == null) return;
        BedrockFluidDepositDefinition definition = entry.getDefinition();
        if (definition == null || !definition.getDimensionFilter().test(world.provider)) return;

        int veinX = Math.floorDiv(chunkX, BedrockSpringLayout.VEIN_CHUNK_SIZE);
        int veinZ = Math.floorDiv(chunkZ, BedrockSpringLayout.VEIN_CHUNK_SIZE);
        Random springRandom = new XoShiRo256PlusPlusRandom(
                BedrockSpringLayout.springSeed(world.getSeed(), veinX, veinZ));

        int count = BedrockSpringLayout.sampleSpringCount(springRandom);
        int centerBlockX = chunkX * 16 + 8;
        int centerBlockZ = chunkZ * 16 + 8;
        // 基岩层位于世界最低 Y：普通世界为 0，Farmer's Future Delight 的拓展高度世界为 -64
        int bedrockY = WorldHeightCompat.minY(world);

        BlockPos.MutableBlockPos mpos = new BlockPos.MutableBlockPos();
        for (long packed : BedrockSpringLayout.generateUniqueOffsets(springRandom, count)) {
            mpos.setPos(centerBlockX + BedrockSpringLayout.unpackDx(packed), bedrockY,
                    centerBlockZ + BedrockSpringLayout.unpackDz(packed));
            // 只替换基岩（超平坦等无基岩的世界天然跳过）
            if (world.getBlockState(mpos).getBlock() != Blocks.BEDROCK) continue;

            world.setBlockState(mpos, MetaBlocks.BEDROCK_FLUID_SPRING.getDefaultState(), 3);
        }
    }
}
