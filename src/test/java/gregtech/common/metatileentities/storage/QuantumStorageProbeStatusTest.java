package gregtech.common.metatileentities.storage;

import gregtech.api.pipenet.longdist.LongDistanceUnloadQueueAndBoundaryMergeTest.TestWorld;
import gregtech.api.util.TaskScheduler;
import gregtech.integration.theoneprobe.provider.QuantumStorageProvider;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.event.world.WorldEvent;

import mcjty.theoneprobe.api.IProbeHitData;
import mcjty.theoneprobe.api.IProbeInfo;
import mcjty.theoneprobe.api.ProbeMode;
import mcjty.theoneprobe.api.TextStyleClass;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static gregtech.common.metatileentities.storage.QuantumStorageBoundaryAndOwnershipTest.putInChunk;
import static gregtech.common.metatileentities.storage.QuantumStorageTopologyAndPendingTest.BRIDGE;
import static gregtech.common.metatileentities.storage.QuantumStorageTopologyAndPendingTest.FAR;
import static gregtech.common.metatileentities.storage.QuantumStorageTopologyAndPendingTest.ORIGIN;
import static gregtech.common.metatileentities.storage.QuantumStorageTopologyAndPendingTest.power;
import static gregtech.common.metatileentities.storage.QuantumStorageUnloadConservationTest.chest;
import static gregtech.common.metatileentities.storage.QuantumStorageUnloadConservationTest.controller;
import static gregtech.common.metatileentities.storage.QuantumStorageUnloadConservationTest.id;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(HeadlessMteTestExtension.class)
class QuantumStorageProbeStatusTest {

    private final TestWorld world = TestWorld.create();

    @AfterEach
    void disposeWorld() {
        TaskScheduler.onWorldUnload(new WorldEvent.Unload(world));
    }

    @Test
    void queuedBridgeDisplaysDisconnectedWhileTheChestRetainsItsOwner() {
        var owner = putInChunk(world, world.chunk(ORIGIN), ORIGIN, controller());
        var bridge = world.chunk(BRIDGE);
        putInChunk(world, bridge, BRIDGE, new MetaTileEntityQuantumExtender(id("bridge")));
        var chest = putInChunk(world, world.chunk(FAR), FAR, chest());
        power(world, owner);
        assertStatus(FAR, "powered");

        bridge.unloadQueued = true;
        assertSame(owner, chest.getQuantumController());
        assertStatus(FAR, "disconnected");
        assertEquals(ORIGIN, chest.getControllerPos());
        assertTrue(bridge.unloadQueued);

        bridge.unloadQueued = false;
        assertStatus(FAR, "powered");
    }

    @Test
    void activeStorageDisplaysConnectedWhenItsControllerHasNoPower() {
        var owner = putInChunk(world, world.chunk(ORIGIN), ORIGIN, controller());
        BlockPos pos = ORIGIN.west();
        var chest = putInChunk(world, world.chunk(pos), pos, chest());
        owner.rebuildNetwork();
        assertSame(owner, chest.getQuantumController());
        assertFalse(owner.isPowered());
        assertTrue(owner.isActiveStorage(pos));

        assertStatus(pos, "connected");
    }

    private void assertStatus(BlockPos pos, String status) {
        var hit = mock(IProbeHitData.class);
        when(hit.getPos()).thenReturn(pos);
        var probe = mock(IProbeInfo.class);
        new QuantumStorageProvider().addProbeInfo(ProbeMode.NORMAL, probe, null, world,
                Blocks.FURNACE.getDefaultState(), hit);
        verify(probe).text(TextStyleClass.INFO + "{*gregtech.top.quantum_status.label*} " +
                "{*gregtech.top.quantum_status." + status + "*}");
    }
}
