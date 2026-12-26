package gregtech.common.blocks.wood;

public final class RubberLeavesModel {

    public static final int MAX_META = WoodBlockHelper.LEAVES_NON_DECAYABLE_BIT | WoodBlockHelper.LEAVES_CHECK_DECAY_BIT;

    private RubberLeavesModel() {}

    public static String variant(int meta) {
        return "check_decay=" + WoodBlockHelper.isLeavesCheckDecay(meta) +
                ",decayable=" + WoodBlockHelper.isLeavesDecayable(meta);
    }
}
