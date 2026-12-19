package gregtech.common.wireless;

import gregtech.api.wireless.TransferContext;
import gregtech.api.wireless.TransferResult;
import gregtech.testutil.LongDistanceTestWorld;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.event.world.WorldEvent;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.api.constraints.IntRange;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WirelessEnergyPropertyTest {

    @Property
    void insertThenExtractUpToConservesArbitraryBigInteger(@ForAll("nonNegativeBig") BigInteger deposit,
                                                           @ForAll("nonNegativeBig") BigInteger withdraw) {
        WirelessEnergyChannel channel = new WirelessEnergyChannel(0, "Main");
        channel.insert(deposit);
        BigInteger extracted = channel.extractUpTo(withdraw);

        assertEquals(deposit, channel.getStored().add(extracted));
        assertEquals(deposit.min(withdraw), extracted);
        assertTrue(channel.getStored().signum() >= 0);
    }

    @Property
    void channelTransferConservesTotalAcrossNetwork(@ForAll("nonNegativeBig") BigInteger balanceA,
                                                    @ForAll("nonNegativeBig") BigInteger balanceB,
                                                    @ForAll("signedBig") BigInteger transferAmount) {
        UUID owner = UUID.randomUUID();
        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        WirelessEnergyServiceImpl service = new WirelessEnergyServiceImpl();
        try {
            service.onWorldLoad(new WorldEvent.Load(world));
            WirelessTeamResolver.setOverride(owner, owner);
            int target = service.createChannel(owner, "Target");
            service.insert(owner, 0, balanceA, TransferContext.ADMIN);
            service.insert(owner, target, balanceB, TransferContext.ADMIN);

            TransferResult result = service.transfer(owner, 0, target, transferAmount, TransferContext.ADMIN);
            boolean expectedOk = transferAmount.signum() <= 0 || transferAmount.compareTo(balanceA) <= 0;
            assertEquals(expectedOk, result.isSuccess());
            assertEquals(balanceA.add(balanceB),
                    service.getView(owner, 0).getStored().add(service.getView(owner, target).getStored()));
        } finally {
            service.onWorldUnload(new WorldEvent.Unload(world));
        }
    }

    @Property
    void deleteChannelAcrossNChannelsConservesBalanceAndBoundsSpread(
            @ForAll @IntRange(min = 2, max = 8) int remainingCount,
            @ForAll("nonNegativeBig") BigInteger deletedBalance) {
        WirelessEnergyNetwork network = new WirelessEnergyNetwork(UUID.randomUUID(), "Net");
        List<WirelessEnergyChannel> keepers = new ArrayList<>();
        keepers.add(network.getDefaultChannel());
        for (int i = 1; i < remainingCount; i++) keepers.add(network.createChannel("Keep" + i));
        WirelessEnergyChannel doomed = network.createChannel("Doomed");
        doomed.insert(deletedBalance);

        assertTrue(network.deleteChannel(doomed.getChannelId()));
        BigInteger[] div = deletedBalance.divideAndRemainder(BigInteger.valueOf(remainingCount));
        int rem = div[1].intValue();
        BigInteger total = BigInteger.ZERO;
        for (int i = 0; i < keepers.size(); i++) {
            BigInteger expected = i < rem ? div[0].add(BigInteger.ONE) : div[0];
            assertEquals(expected, keepers.get(i).getStored());
            total = total.add(keepers.get(i).getStored());
        }
        assertEquals(deletedBalance, total);
    }

    @Property
    void energyNbtRoundTripPreservesBalancesAndSettings(@ForAll("nonNegativeBig") BigInteger mainBalance,
                                                        @ForAll("nonNegativeBig") BigInteger auxBalance,
                                                        @ForAll("channelName") String auxName,
                                                        @ForAll boolean chargingEnabled,
                                                        @ForAll @IntRange(min = 0, max = 2) int slotMask) {
        WirelessEnergyNetwork network = new WirelessEnergyNetwork(UUID.randomUUID(), "Factory");
        network.getDefaultChannel().insert(mainBalance);
        WirelessEnergyChannel aux = network.createChannel(auxName);
        aux.insert(auxBalance);
        aux.setWirelessChargingEnabled(chargingEnabled);
        aux.setWirelessChargingSlots(slotMask);

        NBTTagCompound saved = network.writeToNBT();
        WirelessEnergyNetwork loaded = WirelessEnergyNetwork.readFromNBT(saved);
        WirelessEnergyChannel loadedAux = loaded.getChannel(aux.getChannelId());

        assertFalse(loaded.writeToNBT().hasKey("rejectedChannels"));
        assertEquals(mainBalance, loaded.getStored());
        assertEquals(auxBalance, loadedAux.getStored());
        assertEquals(aux.getName(), loadedAux.getName());
        assertEquals(chargingEnabled, loadedAux.isWirelessChargingEnabled());
        assertEquals(slotMask, loadedAux.getWirelessChargingSlots());
    }

    @Property
    void longAndBigIntegerInsertExtractAgree(@ForAll long deposit, @ForAll long request) {
        WirelessEnergyChannel longCh = new WirelessEnergyChannel(0, "Long");
        WirelessEnergyChannel bigCh = new WirelessEnergyChannel(0, "Big");
        BigInteger bigDeposit = BigInteger.valueOf(deposit);
        BigInteger bigRequest = BigInteger.valueOf(request);

        assertEquals(BigInteger.valueOf(longCh.insert(deposit)), bigCh.insert(bigDeposit));
        assertEquals(BigInteger.valueOf(longCh.extract(request)), bigCh.extract(bigRequest));
        assertEquals(BigInteger.valueOf(longCh.extractUpTo(request)), bigCh.extractUpTo(bigRequest));
        assertEquals(bigCh.getStored(), longCh.getStored());
    }

    @Property
    void endpointLegacyKeyNormalizationIsIdempotent(@ForAll("endpointKey") String key,
                                                    @ForAll @IntRange(min = -1, max = 2) int dim,
                                                    @ForAll long pos) {
        NBTTagCompound firstTag = new WirelessEndpointRecord(key, "test", dim, pos).writeToNBT();
        WirelessEndpointRecord once = WirelessEndpointRecord.readFromNBT(firstTag);
        WirelessEndpointRecord twice = WirelessEndpointRecord.readFromNBT(once.writeToNBT());

        assertEquals(once.getKey(), twice.getKey());
    }

    @Provide
    Arbitrary<BigInteger> nonNegativeBig() {
        return Arbitraries.bigIntegers().between(BigInteger.ZERO, BigInteger.ONE.shiftLeft(160));
    }

    @Provide
    Arbitrary<BigInteger> signedBig() {
        BigInteger bound = BigInteger.ONE.shiftLeft(160);
        return Arbitraries.bigIntegers().between(bound.negate(), bound);
    }

    @Provide
    Arbitrary<String> channelName() {
        return Arbitraries.strings().alpha().numeric().withChars(' ', '_').ofMinLength(0).ofMaxLength(40);
    }

    @Provide
    Arbitrary<String> endpointKey() {
        return Arbitraries.oneOf(
                Arbitraries.longs().map(p -> "hatch:" + p),
                Arbitraries.longs().map(p -> "pss:" + p),
                Arbitraries.longs().map(p -> "cover:" + p + ":up"),
                Arbitraries.longs().map(p -> "cover:" + p + ":"),
                Arbitraries.longs().map(p -> "cover:" + p + ":a:b"),
                Arbitraries.strings().ascii().ofMaxLength(20));
    }
}
