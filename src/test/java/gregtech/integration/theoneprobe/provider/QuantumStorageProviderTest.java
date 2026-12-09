package gregtech.integration.theoneprobe.provider;

import gregtech.api.capability.IQuantumController;
import gregtech.api.capability.IQuantumStorage;

import net.minecraft.util.math.BlockPos;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertTrue;

class QuantumStorageProviderTest {

    private static final BlockPos STORAGE_POS = new BlockPos(32, 64, 0);

    @Test
    void inactiveMemberBehindUnloadedBridgeReportsDisconnectedEvenWhenControllerIsPowered() {
        IQuantumController controller = Mockito.mock(IQuantumController.class);
        IQuantumStorage<?> storage = Mockito.mock(IQuantumStorage.class);
        Mockito.when(controller.isQuantumOnline()).thenReturn(true);
        Mockito.when(controller.isPowered()).thenReturn(true);
        Mockito.when(controller.isActiveMember(STORAGE_POS)).thenReturn(false);
        Mockito.when(storage.getPos()).thenReturn(STORAGE_POS);
        Mockito.when(storage.getQuantumController()).thenReturn(controller);

        String status = QuantumStorageProvider.getConnectionStatus(storage);
        assertTrue(status.contains("gregtech.top.quantum_status.disconnected"));
    }

    @Test
    void offlineControllerReportsDisconnected() {
        IQuantumController controller = Mockito.mock(IQuantumController.class);
        IQuantumStorage<?> storage = Mockito.mock(IQuantumStorage.class);
        Mockito.when(controller.isQuantumOnline()).thenReturn(false);
        Mockito.when(controller.isPowered()).thenReturn(true);
        Mockito.when(controller.isActiveMember(STORAGE_POS)).thenReturn(true);
        Mockito.when(storage.getPos()).thenReturn(STORAGE_POS);
        Mockito.when(storage.getQuantumController()).thenReturn(controller);

        String status = QuantumStorageProvider.getConnectionStatus(storage);
        assertTrue(status.contains("gregtech.top.quantum_status.disconnected"));
    }

    @Test
    void activeMemberReportsConnectedOrPoweredMatchingControllerPower() {
        IQuantumController controller = Mockito.mock(IQuantumController.class);
        IQuantumStorage<?> storage = Mockito.mock(IQuantumStorage.class);
        Mockito.when(controller.isQuantumOnline()).thenReturn(true);
        Mockito.when(controller.isActiveMember(STORAGE_POS)).thenReturn(true);
        Mockito.when(storage.getPos()).thenReturn(STORAGE_POS);
        Mockito.when(storage.getQuantumController()).thenReturn(controller);

        Mockito.when(controller.isPowered()).thenReturn(false);
        assertTrue(QuantumStorageProvider.getConnectionStatus(storage)
                .contains("gregtech.top.quantum_status.connected"));

        Mockito.when(controller.isPowered()).thenReturn(true);
        assertTrue(QuantumStorageProvider.getConnectionStatus(storage)
                .contains("gregtech.top.quantum_status.powered"));
    }
}
