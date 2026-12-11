package gregtech.common.pipelike;

import gregtech.common.pipelike.cable.net.EnergyNetWalker;
import gregtech.common.pipelike.heat.net.HeatNetWalker;
import gregtech.common.pipelike.itempipe.net.ItemNetWalker;
import gregtech.common.pipelike.laser.net.LaserNetWalker;
import gregtech.common.pipelike.optical.net.OpticalNetWalker;
import gregtech.common.pipelike.optical.net.OpticalRoutePath;
import gregtech.testutil.HeadlessServerWorld;

import net.minecraft.init.Bootstrap;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertFalse;

class WalkerUnloadedNeighborContractTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void updatedGregTechWalkersDoNotFailOnUnloadedNeighbor() {
        World world = new HeadlessServerWorld();
        BlockPos origin = BlockPos.ORIGIN;
        assertFalse(new EnergyWalkerProbe(world, origin).declaresFailOnUnload());
        assertFalse(new HeatWalkerProbe(world, origin).declaresFailOnUnload());
        assertFalse(new ItemWalkerProbe(world, origin).declaresFailOnUnload());
        assertFalse(new LaserWalkerProbe(world, origin).declaresFailOnUnload());
        assertFalse(new OpticalWalkerProbe(world, origin).declaresFailOnUnload());
    }

    private static final class EnergyWalkerProbe extends EnergyNetWalker {
        private EnergyWalkerProbe(World w, BlockPos p) { super(w, p, 1, Collections.emptyList()); }
        boolean declaresFailOnUnload() { return failOnUnloadedNeighbor(); }
    }

    private static final class HeatWalkerProbe extends HeatNetWalker {
        private HeatWalkerProbe(World w, BlockPos p) { super(w, p, 1, Collections.emptyList()); }
        boolean declaresFailOnUnload() { return failOnUnloadedNeighbor(); }
    }

    private static final class ItemWalkerProbe extends ItemNetWalker {
        private ItemWalkerProbe(World w, BlockPos p) { super(w, p, 1, Collections.emptyList(), null); }
        boolean declaresFailOnUnload() { return failOnUnloadedNeighbor(); }
    }

    private static final class LaserWalkerProbe extends LaserNetWalker {
        private LaserWalkerProbe(World w, BlockPos p) { super(w, p, 1); }
        boolean declaresFailOnUnload() { return failOnUnloadedNeighbor(); }
    }

    private static final class OpticalWalkerProbe extends OpticalNetWalker {
        private OpticalWalkerProbe(World w, BlockPos p) { super(w, p, 0, 1, OpticalRoutePath.Kind.DATA); }
        boolean declaresFailOnUnload() { return failOnUnloadedNeighbor(); }
    }
}
