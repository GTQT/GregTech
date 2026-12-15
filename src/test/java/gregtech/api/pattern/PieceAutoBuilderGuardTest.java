package gregtech.api.pattern;

import gregtech.api.metatileentity.multiblock.MultiblockWorldData;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.StructureGuardTestSupport;
import gregtech.testutil.StructureGuardTestSupport.TestController;
import gregtech.testutil.StructureGuardTestSupport.TestPlayer;
import gregtech.testutil.StructureGuardTestSupport.TestWorld;

import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class PieceAutoBuilderGuardTest {

    private static final BlockPos CONTROLLER_POS = new BlockPos(0, 64, 0);
    private static final BlockPos CASING_POS = new BlockPos(0, 65, 0);

    @Test
    void survivalBuildRejectsSpectatorAdventureAndProtectedCellWithoutConsumingItems() {
        assertSurvivalBlocked(true, false, false, false);
        assertSurvivalBlocked(false, false, false, false);
        assertSurvivalBlocked(false, false, true, true);
    }

    @Test
    void creativeBuildAndUpgradePassSkipProtectedCells() {
        TestWorld world = StructureGuardTestSupport.createWorld();
        try {
            TestController controller = StructureGuardTestSupport.placeTwoBlockController(world, CONTROLLER_POS);
            world.protect(CASING_POS);
            TestPlayer creative = StructureGuardTestSupport.createPlayer(world, false, true, true);

            StructureBuildResult buildResult = runBuild(controller, creative, true);
            assertEquals(0, buildResult.getPlacedCells());
            assertEquals(1, buildResult.getPlacementFailureCells());
            assertEquals(Blocks.AIR, world.getBlockState(CASING_POS).getBlock());
            assertEquals(0, world.setBlockCalls);

            TestWorld upgradeWorld = StructureGuardTestSupport.createWorld();
            try {
                TestController upgradeCtrl = StructureGuardTestSupport.placeUpgradeableController(
                        upgradeWorld, CONTROLLER_POS);
                upgradeWorld.putBlock(CASING_POS, Blocks.STONE.getDefaultState());
                upgradeWorld.protect(CASING_POS);
                TestPlayer upgradeCreative = StructureGuardTestSupport.createPlayer(upgradeWorld, false, true, true);

                StructureBuildResult upgradeResult = runBuild(upgradeCtrl, upgradeCreative, true);
                assertEquals(0, upgradeResult.getPlacedCells());
                assertEquals(Blocks.STONE, upgradeWorld.getBlockState(CASING_POS).getBlock());
                assertEquals(0, upgradeWorld.setBlockCalls);
            } finally {
                MultiblockWorldData.remove(upgradeWorld);
            }
        } finally {
            MultiblockWorldData.remove(world);
        }
    }

    @Test
    void dryRunStaysReadOnlyAndComputesBillForSpectatorAndProtectedCells() {
        TestWorld world = StructureGuardTestSupport.createWorld();
        try {
            TestController controller = StructureGuardTestSupport.placeTwoBlockController(world, CONTROLLER_POS);
            world.protect(CASING_POS);
            TestPlayer spectator = StructureGuardTestSupport.createPlayer(world, true, false, false);
            spectator.inventory.mainInventory.set(0, new ItemStack(Blocks.STONE, 16));

            StructureBuildResult bill = StructureBuildPlanner.evaluate(
                    spectator, controller, StructureOrientation.fromController(controller),
                    Collections.emptyMap(), Collections.emptyMap(), false);

            assertEquals(1, bill.getPlacedCells());
            assertEquals(0, bill.getPlacementFailureCells());
            assertEquals(1, bill.getRequiredItems().size());
            assertEquals(1, bill.getRequiredItems().get(0).getCount());
            assertEquals(16, spectator.inventory.mainInventory.get(0).getCount());
            assertEquals(Blocks.AIR, world.getBlockState(CASING_POS).getBlock());
            assertEquals(0, world.setBlockCalls);
        } finally {
            MultiblockWorldData.remove(world);
        }
    }

    @Test
    void legitimateSurvivalCreativeAndUpgradeBuildsSucceed() {
        TestWorld world = StructureGuardTestSupport.createWorld();
        try {
            TestController controller = StructureGuardTestSupport.placeTwoBlockController(world, CONTROLLER_POS);
            TestPlayer survival = StructureGuardTestSupport.createPlayer(world, false, false, true);
            survival.inventory.mainInventory.set(0, new ItemStack(Blocks.STONE, 4));

            StructureBuildResult survivalResult = runBuild(controller, survival, false);
            assertEquals(1, survivalResult.getPlacedCells());
            assertEquals(0, survivalResult.getPlacementFailureCells());
            assertEquals(3, survival.inventory.mainInventory.get(0).getCount());
            assertEquals(Blocks.STONE, world.getBlockState(CASING_POS).getBlock());

            TestWorld upgradeWorld = StructureGuardTestSupport.createWorld();
            try {
                TestController upgradeCtrl = StructureGuardTestSupport.placeUpgradeableController(
                        upgradeWorld, CONTROLLER_POS);
                upgradeWorld.putBlock(CASING_POS, Blocks.STONE.getDefaultState());
                TestPlayer creative = StructureGuardTestSupport.createPlayer(upgradeWorld, false, true, true);

                StructureBuildResult upgradeResult = runBuild(upgradeCtrl, creative, true);
                assertEquals(1, upgradeResult.getPlacedCells());
                assertEquals(Blocks.CHEST, upgradeWorld.getBlockState(CASING_POS).getBlock());
            } finally {
                MultiblockWorldData.remove(upgradeWorld);
            }
        } finally {
            MultiblockWorldData.remove(world);
        }
    }

    @Test
    void editPredicateNeverBlocksDryRunAndGuardsRealBuildModes() {
        int[] probes = { 0 };
        assertTrue(PieceAutoBuilder.canEditBuildCell(StructureEvaluationContext.Operation.DRY_RUN, true, false, () -> {
            probes[0]++;
            return false;
        }));
        assertFalse(PieceAutoBuilder.canEditBuildCell(StructureEvaluationContext.Operation.SURVIVAL_BUILD, true, true, () -> {
            probes[0]++;
            return true;
        }));
        assertFalse(PieceAutoBuilder.canEditBuildCell(StructureEvaluationContext.Operation.SURVIVAL_BUILD, false, false, () -> {
            probes[0]++;
            return true;
        }));
        assertEquals(0, probes[0]);
        assertTrue(PieceAutoBuilder.canEditBuildCell(StructureEvaluationContext.Operation.SURVIVAL_BUILD, false, true, () -> true));
        assertFalse(PieceAutoBuilder.canEditBuildCell(StructureEvaluationContext.Operation.CREATIVE_BUILD, false, true, () -> false));
    }

    private static void assertSurvivalBlocked(boolean spectator, boolean creative, boolean allowEdit,
                                              boolean protectCasing) {
        TestWorld world = StructureGuardTestSupport.createWorld();
        try {
            TestController controller = StructureGuardTestSupport.placeTwoBlockController(world, CONTROLLER_POS);
            if (protectCasing) {
                world.protect(CASING_POS);
            }
            TestPlayer player = StructureGuardTestSupport.createPlayer(world, spectator, creative, allowEdit);
            player.inventory.mainInventory.set(0, new ItemStack(Blocks.STONE, 10));

            StructureBuildResult result = runBuild(controller, player, false);
            assertEquals(0, result.getPlacedCells());
            assertEquals(1, result.getPlacementBudget());
            assertEquals(1, result.getPlacementFailureCells());
            assertTrue(result.getConsumedItems().isEmpty());
            assertTrue(result.getMissingItems().isEmpty());
            assertEquals(10, player.inventory.mainInventory.get(0).getCount());
            assertEquals(Blocks.AIR, world.getBlockState(CASING_POS).getBlock());
            assertEquals(0, world.setBlockCalls);
        } finally {
            MultiblockWorldData.remove(world);
        }
    }

    private static StructureBuildResult runBuild(TestController controller, TestPlayer player, boolean creative) {
        StructureOrientation orientation = StructureOrientation.fromController(controller);
        StructureOperationRequest request = creative
                ? StructureOperationRequest.creativeBuild(player, controller, orientation, Collections.emptyMap())
                : StructureOperationRequest.survivalBuild(player, controller, orientation, Collections.emptyMap(),
                        ItemStack.EMPTY);
        return controller.getOrCreateStructureRuntime().buildAllPieces(request.withNetworkStock(false));
    }
}
