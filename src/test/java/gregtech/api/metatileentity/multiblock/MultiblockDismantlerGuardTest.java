package gregtech.api.metatileentity.multiblock;

import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.StructureGuardTestSupport;
import gregtech.testutil.StructureGuardTestSupport.TestController;
import gregtech.testutil.StructureGuardTestSupport.TestPlayer;
import gregtech.testutil.StructureGuardTestSupport.TestWorld;

import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class MultiblockDismantlerGuardTest {

    private static final BlockPos CONTROLLER_POS = new BlockPos(0, 64, 0);
    private static final BlockPos CASING_POS = new BlockPos(0, 65, 0);

    @Test
    void dismantleAbortsCleanlyForSpectatorAndAdventurePlayers() {
        TestWorld world = StructureGuardTestSupport.createWorld();
        try {
            TestController controller = formStructure(world);

            TestPlayer spectator = StructureGuardTestSupport.createPlayer(world, true, false, false);
            assertFalse(MultiblockDismantler.dismantle(controller, spectator));
            assertFormedAndIntact(world, controller);

            TestPlayer adventure = StructureGuardTestSupport.createPlayer(world, false, false, false);
            assertFalse(MultiblockDismantler.dismantle(controller, adventure));
            assertFormedAndIntact(world, controller);
        } finally {
            MultiblockWorldData.remove(world);
        }
    }

    @Test
    void dismantleAbortsCleanlyWhenPartOrControllerIsProtected() {
        TestWorld world = StructureGuardTestSupport.createWorld();
        try {
            TestController controller = formStructure(world);
            TestPlayer survival = StructureGuardTestSupport.createPlayer(world, false, false, true);

            world.protect(CASING_POS);
            assertFalse(MultiblockDismantler.dismantle(controller, survival));
            assertFormedAndIntact(world, controller);

            world.unprotect(CASING_POS);
            world.protect(CONTROLLER_POS);
            assertFalse(MultiblockDismantler.dismantle(controller, survival));
            assertFormedAndIntact(world, controller);
        } finally {
            MultiblockWorldData.remove(world);
        }
    }

    @Test
    void dismantleSucceedsForAllowedPlayerWhenAllPositionsAreModifiable() {
        TestWorld world = StructureGuardTestSupport.createWorld();
        try {
            TestController controller = formStructure(world);
            TestPlayer survival = StructureGuardTestSupport.createPlayer(world, false, false, true);

            assertTrue(MultiblockDismantler.dismantle(controller, survival));
            assertFalse(controller.isStructureFormed());
            assertEquals(Blocks.AIR, world.getBlockState(CASING_POS).getBlock());
            assertEquals(Blocks.AIR, world.getBlockState(CONTROLLER_POS).getBlock());
            assertFalse(world.spawnedDrops.isEmpty());
        } finally {
            MultiblockWorldData.remove(world);
        }
    }

    @Test
    void editPermissionHelpersCheckPlayerModeControllerAndEveryPartPosition() {
        assertTrue(MultiblockDismantler.canPlayerEditWorld(false, true));
        assertFalse(MultiblockDismantler.canPlayerEditWorld(true, true));
        assertFalse(MultiblockDismantler.canPlayerEditWorld(false, false));

        BlockPos partA = new BlockPos(1, 64, 0);
        BlockPos partB = new BlockPos(2, 64, 0);
        assertNull(MultiblockDismantler.findUnmodifiablePosition(
                CONTROLLER_POS, Arrays.asList(partA, partB), pos -> true));
        assertEquals(CONTROLLER_POS, MultiblockDismantler.findUnmodifiablePosition(
                CONTROLLER_POS, Collections.singletonList(partA), pos -> !pos.equals(CONTROLLER_POS)));
        assertEquals(partB, MultiblockDismantler.findUnmodifiablePosition(
                CONTROLLER_POS, Arrays.asList(partA, partB), pos -> !pos.equals(partB)));
    }

    private static TestController formStructure(TestWorld world) {
        TestController controller = StructureGuardTestSupport.placeTwoBlockController(world, CONTROLLER_POS);
        world.putBlock(CASING_POS, Blocks.STONE.getDefaultState());
        controller.checkStructurePattern();
        assertTrue(controller.isStructureFormed());
        return controller;
    }

    private static void assertFormedAndIntact(TestWorld world, TestController controller) {
        assertTrue(controller.isStructureFormed());
        assertEquals(Blocks.STONE, world.getBlockState(CASING_POS).getBlock());
        assertEquals(Blocks.IRON_BLOCK, world.getBlockState(CONTROLLER_POS).getBlock());
        assertTrue(world.spawnedDrops.isEmpty());
    }
}
