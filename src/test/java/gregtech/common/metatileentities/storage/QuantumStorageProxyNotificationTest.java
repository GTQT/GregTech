package gregtech.common.metatileentities.storage;

import gregtech.common.metatileentities.storage.QuantumStorageBoundaryAndOwnershipTest.TestWorld;
import gregtech.common.pipelike.laser.BlockLaserPipe;
import gregtech.common.pipelike.laser.LaserPipeType;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.concurrent.atomic.AtomicInteger;

import static gregtech.common.metatileentities.storage.QuantumStorageTopologyAndPendingTest.BRIDGE;
import static gregtech.common.metatileentities.storage.QuantumStorageTopologyAndPendingTest.FAR;
import static gregtech.common.metatileentities.storage.QuantumStorageTopologyAndPendingTest.ORIGIN;
import static gregtech.common.metatileentities.storage.QuantumStorageUnloadConservationTest.chest;
import static gregtech.common.metatileentities.storage.QuantumStorageUnloadConservationTest.controller;
import static gregtech.common.metatileentities.storage.QuantumStorageUnloadConservationTest.hatch;
import static gregtech.common.metatileentities.storage.QuantumStorageUnloadConservationTest.id;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class QuantumStorageProxyNotificationTest {

    private final TestWorld world = new TestWorld();

    @AfterEach
    void disposeWorld() {
        world.dispose();
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void notifiesRetainedProxyOnceWhenTheBridgeGoesOffline(boolean reloadController) {
        var owner = world.place(ORIGIN, controller());
        var proxy = world.place(FAR, proxy());
        var notifications = watchProxy();
        connect(owner);
        assertTrue(owner.isActiveStorage(FAR));
        notifications.set(0);

        if (reloadController) {
            var savedOwner = owner.writeToNBT(new NBTTagCompound());
            world.unload(ORIGIN);
            world.unload(BRIDGE);
            owner = world.reload(ORIGIN, controller(), savedOwner);
        } else {
            world.unload(BRIDGE);
            owner.update();
        }

        assertFalse(owner.isActiveStorage(FAR));
        assertTrue(owner.containsStorage(FAR));
        assertEquals(ORIGIN, proxy.getControllerPos());
        assertEquals(1, notifications.get());
        owner.rebuildNetwork();
        assertEquals(1, notifications.get());
    }

    @Test
    void notifiesProxyThatLoadsAfterItsControllerWhileTheBridgeRemainsOffline() {
        var owner = world.place(ORIGIN, controller());
        var proxy = world.place(FAR, proxy());
        connect(owner);
        var savedOwner = owner.writeToNBT(new NBTTagCompound());
        var savedProxy = proxy.writeToNBT(new NBTTagCompound());
        world.unload(ORIGIN);
        world.unload(BRIDGE);
        world.unload(FAR);

        var restored = world.reload(ORIGIN, controller(), savedOwner);
        assertTrue(restored.containsStorage(FAR));
        var notifications = watchProxy();
        var reloadedProxy = world.reload(FAR, proxy(), savedProxy);
        assertFalse(restored.isActiveStorage(FAR));
        assertEquals(ORIGIN, reloadedProxy.getControllerPos());
        assertEquals(1, notifications.get());
        restored.rebuildNetwork();
        assertEquals(1, notifications.get());
    }

    @Test
    void notifiesReplacementProxyAtAlreadyNotifiedPosition() {
        var owner = world.place(ORIGIN, controller());
        var proxy = world.place(FAR, proxy());
        var notifications = watchProxy();
        connect(owner);
        notifications.set(0);
        world.unload(BRIDGE);
        owner.update();
        assertEquals(1, notifications.get());
        var savedProxy = proxy.writeToNBT(new NBTTagCompound());

        world.unload(FAR);
        var replacementNotifications = watchProxy();
        var replacement = world.reload(FAR, proxy(), savedProxy);
        assertFalse(owner.isActiveStorage(FAR));
        assertEquals(ORIGIN, replacement.getControllerPos());
        assertEquals(1, replacementNotifications.get());
        replacement.onLoad();
        owner.rebuildNetwork();
        assertEquals(1, replacementNotifications.get());
    }

    private void connect(MetaTileEntityQuantumStorageController owner) {
        world.place(ORIGIN.up(), hatch()).getTypeValue().insertEnergy(2000);
        world.place(ORIGIN.west(), chest());
        world.place(BRIDGE, new MetaTileEntityQuantumExtender(id("bridge")));
        owner.update();
    }

    private static MetaTileEntityQuantumProxy proxy() {
        return new MetaTileEntityQuantumProxy(id("proxy"));
    }

    private AtomicInteger watchProxy() {
        var notifications = new AtomicInteger();
        var watched = FAR.up();
        world.place(watched, controller());
        world.states.put(watched, new BlockLaserPipe(LaserPipeType.NORMAL) {

            @Override
            public void onNeighborCapabilityChange(World world, BlockPos pipePos, BlockPos sourcePos) {
                if (FAR.equals(sourcePos)) notifications.incrementAndGet();
            }
        }.getDefaultState());
        return notifications;
    }
}
