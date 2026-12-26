package gregtech.common.blocks.wood;

import net.minecraft.block.BlockSlab.EnumBlockHalf;

import java.util.function.BiConsumer;

public final class WoodSlabModel {

    private WoodSlabModel() {}

    public static String variant(int meta) {
        return "half=bottom,variant=" + WoodBlockHelper.slabBlockTypeFromMeta(meta).getName();
    }

    public static void forEachItemVariant(BiConsumer<Integer, String> register) {
        for (BlockGregPlanks.BlockType type : BlockGregPlanks.BlockType.values()) {
            for (EnumBlockHalf half : EnumBlockHalf.values()) {
                int meta = WoodBlockHelper.encodeHalfSlabMeta(type, half);
                register.accept(meta, variant(meta));
            }
        }
    }
}
