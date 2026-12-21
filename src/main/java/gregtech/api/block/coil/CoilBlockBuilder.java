package gregtech.api.block.coil;

import gregtech.api.GregTechAPI;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;

public class CoilBlockBuilder {

    public static final int ACTIVE_META_LIMIT = 8;

    private final List<CustomCoilStats> stats = new ArrayList<>(ACTIVE_META_LIMIT);
    private final String modid;
    private final Consumer<CustomCoilBlock> onBuild;

    CoilBlockBuilder(String modid, Consumer<CustomCoilBlock> onBuild) {
        this.modid = modid;
        this.onBuild = onBuild;
    }

    public CoilBlockBuilder addCoilType(UnaryOperator<CoilStatBuilder> builder) {
        CoilHelper.validateCanAddCoilType(stats.size());
        stats.add(builder.apply(new CoilStatBuilder(this.modid)).build());
        return this;
    }

    public CustomCoilBlock build() {
        CoilHelper.validateNonEmptyVariants(this.stats);
        var block = new CustomCoilBlock(this.stats);
        for (var stat : this.stats) {
            GregTechAPI.HEATING_COILS.put(block.getState(stat), stat);
        }

        this.onBuild.accept(block);

        return block;
    }
}
