package gregtech.api.wireless;

import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WirelessApiValueObjectsTest {

    @Test
    void transferContextExposesAllFiveSources() {
        assertEquals(TransferContext.Source.HATCH, TransferContext.HATCH.getSource());
        assertEquals(TransferContext.Source.MACHINE, TransferContext.MACHINE.getSource());
        assertEquals(TransferContext.Source.PSS_REBALANCE, TransferContext.PSS_REBALANCE.getSource());
        assertEquals(TransferContext.Source.LEGACY_BRIDGE, TransferContext.LEGACY_BRIDGE.getSource());
        assertEquals(TransferContext.Source.ADMIN, TransferContext.ADMIN.getSource());
        assertEquals(5, TransferContext.Source.values().length);
        assertEquals(TransferContext.Source.PSS_REBALANCE, TransferContext.Source.valueOf("PSS_REBALANCE"));
    }

    @Test
    void transferResultLongFactoriesReportStatusSuccessAndAmount() {
        TransferResult zero = TransferResult.success(0L);
        TransferResult exact = TransferResult.success(250L);
        TransferResult partial = TransferResult.partial(75L);

        assertSame(zero, TransferResult.success(0L));
        assertEquals(TransferResult.Status.SUCCESS, zero.getStatus());
        assertTrue(zero.isSuccess());
        assertEquals(0L, zero.getAmountLong());
        assertEquals(BigInteger.ZERO, zero.getAmount());

        assertEquals(TransferResult.Status.SUCCESS, exact.getStatus());
        assertTrue(exact.isSuccess());
        assertEquals(250L, exact.getAmountLong());
        assertEquals(BigInteger.valueOf(250L), exact.getAmount());

        assertEquals(TransferResult.Status.PARTIAL, partial.getStatus());
        assertTrue(partial.isSuccess());
        assertEquals(75L, partial.getAmountLong());
        assertEquals(BigInteger.valueOf(75L), partial.getAmount());
    }

    @Test
    void transferResultBigIntegerFactoriesHandleZeroSingletonAndValues() {
        TransferResult zero = TransferResult.success(BigInteger.ZERO);
        BigInteger amount = BigInteger.valueOf(9_000_000_000L);
        TransferResult exact = TransferResult.success(amount);
        TransferResult partial = TransferResult.partial(BigInteger.valueOf(42L));

        assertSame(TransferResult.success(0L), zero);
        assertEquals(TransferResult.Status.SUCCESS, exact.getStatus());
        assertTrue(exact.isSuccess());
        assertEquals(amount, exact.getAmount());
        assertEquals(9_000_000_000L, exact.getAmountLong());

        assertEquals(TransferResult.Status.PARTIAL, partial.getStatus());
        assertTrue(partial.isSuccess());
        assertEquals(BigInteger.valueOf(42L), partial.getAmount());
        assertEquals(42L, partial.getAmountLong());
    }

    @Test
    void transferResultFailureFactoriesReturnInactiveSingletons() {
        TransferResult insufficient = TransferResult.insufficientEnergy();
        TransferResult full = TransferResult.networkFull();
        TransferResult missing = TransferResult.noNetwork();

        assertSame(insufficient, TransferResult.insufficientEnergy());
        assertSame(full, TransferResult.networkFull());
        assertSame(missing, TransferResult.noNetwork());

        assertEquals(TransferResult.Status.INSUFFICIENT_ENERGY, insufficient.getStatus());
        assertEquals(TransferResult.Status.NETWORK_FULL, full.getStatus());
        assertEquals(TransferResult.Status.NO_NETWORK, missing.getStatus());
        assertFalse(insufficient.isSuccess());
        assertFalse(full.isSuccess());
        assertFalse(missing.isSuccess());
        assertEquals(0L, full.getAmountLong());
        assertEquals(BigInteger.ZERO, missing.getAmount());
    }

    @Test
    void transferResultGetAmountLongRejectsBigIntegerOverflow() {
        BigInteger overflow = BigInteger.ONE.shiftLeft(64);
        TransferResult exact = TransferResult.success(overflow);
        TransferResult partial = TransferResult.partial(overflow);

        assertEquals(overflow, exact.getAmount());
        assertThrows(ArithmeticException.class, exact::getAmountLong);
        assertEquals(overflow, partial.getAmount());
        assertThrows(ArithmeticException.class, partial::getAmountLong);
    }

    @Test
    void wirelessNetworkViewEmptyAndPopulatedExposeAllFields() {
        WirelessNetworkView empty = WirelessNetworkView.EMPTY;
        assertTrue(empty.isEmpty());
        assertNull(empty.getNetworkId());
        assertEquals(-1, empty.getChannelId());
        assertEquals("No Network", empty.getNetworkName());
        assertEquals(BigInteger.ZERO, empty.getStored());
        assertEquals(BigInteger.ZERO, empty.getInputPerSecond());
        assertEquals(BigInteger.ZERO, empty.getOutputPerSecond());
        assertFalse(empty.isWirelessChargingEnabled());
        assertEquals(0, empty.getWirelessChargingSlots());

        UUID id = UUID.randomUUID();
        WirelessNetworkView view = new WirelessNetworkView(id, 3, "Grid", BigInteger.TEN,
                BigInteger.valueOf(5), BigInteger.valueOf(2), true, 2);
        assertFalse(view.isEmpty());
        assertEquals(id, view.getNetworkId());
        assertEquals(3, view.getChannelId());
        assertEquals("Grid", view.getNetworkName());
        assertEquals(BigInteger.TEN, view.getStored());
        assertEquals(BigInteger.valueOf(5), view.getInputPerSecond());
        assertEquals(BigInteger.valueOf(2), view.getOutputPerSecond());
        assertTrue(view.isWirelessChargingEnabled());
        assertEquals(2, view.getWirelessChargingSlots());
    }

    @Test
    void wirelessComputationViewEmptyAndPopulatedExposeAllFields() {
        WirelessComputationView empty = WirelessComputationView.EMPTY;
        assertTrue(empty.isEmpty());
        assertNull(empty.getNetworkId());
        assertEquals(-1, empty.getChannelId());
        assertEquals("No Network", empty.getNetworkName());
        assertEquals(0, empty.getMaxCWUt());
        assertEquals(0, empty.getAllocatedCWUt());
        assertEquals(0, empty.getAllocatedPerSecond());
        assertEquals(0, empty.getNodeCount());

        UUID id = UUID.randomUUID();
        WirelessComputationView view = new WirelessComputationView(id, 2, "Cloud", 128, 64, 1280, 4);
        assertFalse(view.isEmpty());
        assertEquals(id, view.getNetworkId());
        assertEquals(2, view.getChannelId());
        assertEquals("Cloud", view.getNetworkName());
        assertEquals(128, view.getMaxCWUt());
        assertEquals(64, view.getAllocatedCWUt());
        assertEquals(1280, view.getAllocatedPerSecond());
        assertEquals(4, view.getNodeCount());
    }
}
