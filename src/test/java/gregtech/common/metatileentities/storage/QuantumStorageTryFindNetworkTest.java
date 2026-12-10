package gregtech.common.metatileentities.storage;

import gregtech.common.metatileentities.storage.QuantumStorageTestHarness.QuantumTestWorld;
import gregtech.common.metatileentities.storage.QuantumStorageTestHarness.TestHolder;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class QuantumStorageTryFindNetworkTest {

    private static final BlockPos CTRL_A_POS = new BlockPos(10, 64, 1);
    private static final BlockPos CTRL_B_POS = new BlockPos(13, 65, 0);
    private static final BlockPos TARGET_POS = new BlockPos(12, 65, 0);
    private QuantumTestWorld world;

    @BeforeEach
    void setUp() { world = new QuantumTestWorld(); }

    @AfterEach
    void tearDown() { if (world != null) world.cleanup(); }

    @Test
    void tryFindNetworkSkipsDeferredMemberOnDownAndJoinsEastControllerOncePerCandidate() {
        var controllerA = new CountingController();
        var controllerB = QuantumStorageTestHarness.newController();
        var deferredDown = setupDeferredControllerA(controllerA);
        world.place(CTRL_B_POS, controllerB);
        world.place(CTRL_B_POS.east(), QuantumStorageTestHarness.newEnergyHatch(10_000L));
        controllerB.onPlacement(null);
        int rebuildsBeforePlace = controllerA.rebuildCount;

        var placedChest = QuantumStorageTestHarness.newChest();
        world.place(TARGET_POS, placedChest);
        placedChest.onPlacement(null);

        assertEquals(CTRL_B_POS, placedChest.getControllerPos());
        assertTrue(controllerB.isActiveMember(TARGET_POS));
        assertEquals(CTRL_A_POS, deferredDown.getControllerPos());
        assertEquals(rebuildsBeforePlace + 1, controllerA.rebuildCount);
    }

    private MetaTileEntityQuantumExtender setupDeferredControllerA(MetaTileEntityQuantumStorageController controllerA) {
        TestHolder ctrlAHolder = world.place(CTRL_A_POS, controllerA);
        world.place(CTRL_A_POS.west(), QuantumStorageTestHarness.newEnergyHatch(10_000L));
        world.place(new BlockPos(10, 64, 0), QuantumStorageTestHarness.newExtender());
        world.place(new BlockPos(10, 64, -1), QuantumStorageTestHarness.newExtender());
        world.place(new BlockPos(11, 64, -1), QuantumStorageTestHarness.newExtender());
        world.place(new BlockPos(12, 64, -1), QuantumStorageTestHarness.newExtender());
        var deferredDown = QuantumStorageTestHarness.newExtender();
        world.place(new BlockPos(12, 64, 0), deferredDown);
        world.place(new BlockPos(12, 64, 1), QuantumStorageTestHarness.newExtender());
        world.place(new BlockPos(12, 65, 1), QuantumStorageTestHarness.newExtender());
        controllerA.onPlacement(null);
        world.fireChunkUnload(0, -1);
        world.setChunkLoaded(0, -1, false);
        ctrlAHolder.setTimer(1L);
        controllerA.update();
        return deferredDown;
    }

    private static final class CountingController extends MetaTileEntityQuantumStorageController {
        int rebuildCount;

        private CountingController() {
            super(new ResourceLocation("gregtech", "test_counting_quantum_controller"));
        }

        @Override
        public void rebuildNetwork() {
            rebuildCount++;
            super.rebuildNetwork();
        }
    }
}
