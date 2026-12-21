package gregtech.integration.theoneprobe.provider;

import gregtech.api.GTValues;
import gregtech.api.capability.IQuantumController;
import gregtech.api.capability.IQuantumStorage;

import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextFormatting;

import mcjty.theoneprobe.api.TextStyleClass;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
    void offlineOrMissingControllerReportsDisconnected() {
        IQuantumController controller = Mockito.mock(IQuantumController.class);
        IQuantumStorage<?> storage = Mockito.mock(IQuantumStorage.class);
        Mockito.when(controller.isQuantumOnline()).thenReturn(false);
        Mockito.when(controller.isPowered()).thenReturn(true);
        Mockito.when(controller.isActiveMember(STORAGE_POS)).thenReturn(true);
        Mockito.when(storage.getPos()).thenReturn(STORAGE_POS);
        Mockito.when(storage.getQuantumController()).thenReturn(controller);

        assertTrue(QuantumStorageProvider.getConnectionStatus(storage)
                .contains("gregtech.top.quantum_status.disconnected"));

        Mockito.when(storage.getQuantumController()).thenReturn(null);
        assertTrue(QuantumStorageProvider.getConnectionStatus(storage)
                .contains("gregtech.top.quantum_status.disconnected"));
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

    @Test
    void configureEnergyUsageFormatsEuPerTickWithVoltageTier() {
        QuantumStorageProvider provider = new QuantumStorageProvider();
        assertEquals(":quantum_storage_provider", provider.getID());

        assertEquals(TextFormatting.RED + "32" + TextStyleClass.INFO + " EU/t" +
                TextFormatting.GREEN + " (" + GTValues.VNF[GTValues.LV] + TextFormatting.GREEN + ")",
                provider.configureEnergyUsage(32L));
        assertEquals(TextFormatting.RED + "512" + TextStyleClass.INFO + " EU/t" +
                TextFormatting.GREEN + " (" + GTValues.VNF[GTValues.HV] + TextFormatting.GREEN + ")",
                provider.configureEnergyUsage(512L));
    }
}
