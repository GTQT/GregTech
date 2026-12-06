package gregtech.common.metatileentities.multi;

import gregtech.api.modules.IModuleManager;
import gregtech.common.metatileentities.multi.electric.MetaTileEntityPowerSubstation;
import gregtech.common.metatileentities.multi.electric.generator.nuclearReactor.MetaTileEntityFissionReactor;
import gregtech.common.metatileentities.multi.electric.godforge.MetaTileEntityForgeOfGods;
import gregtech.common.metatileentities.multi.electric.godforge.upgrade.ForgeOfGodsUpgrade;
import gregtech.common.metatileentities.multi.electric.godforge.util.ForgeOfGodsData;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.math.BigInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FissionGodforgeSubstationMathTest {

    private static IModuleManager previousModuleManager;

    @BeforeAll
    static void initialize() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager);
    }

    @Test
    void reactorDiameterClampsAndRoundsDown() {
        int[] expected = { 5, 5, 5, 7, 7, 9, 9, 11, 11, 13, 13, 15, 15 };
        for (int diameter = 4; diameter <= 16; diameter++) {
            int normalized = MetaTileEntityFissionReactor.normalizeReactorDiameter(diameter);
            assertEquals(expected[diameter - 4], normalized);
            assertTrue(normalized >= 5 && normalized <= 15);
            assertEquals(1, normalized % 2);
        }
    }

    @Test
    void rearWallCountsTheSameWithCasingOrMaintenanceHatch() {
        BlockPos controller = BlockPos.ORIGIN;
        EnumFacing inward = EnumFacing.SOUTH;
        BlockPos rearWall = controller.offset(inward, 6);
        int shellDiameter = MetaTileEntityFissionReactor.countDiameter(controller, inward,
                rearWall::equals, pos -> false);
        int hatchDiameter = MetaTileEntityFissionReactor.countDiameter(controller, inward,
                pos -> false, rearWall::equals);
        assertEquals(7, shellDiameter);
        assertEquals(shellDiameter, hatchDiameter);
    }

    @Test
    void reactorSlicesKeepInteriorCellsAwayFromTheEdges() {
        for (int diameter = 5; diameter <= 15; diameter += 2) {
            String[][] slices = MetaTileEntityFissionReactor.createFissionAisles(diameter, 2, 2);
            for (String[] slice : slices) {
                assertEquals(diameter, slice.length);
                assertEquals(-1, slice[0].indexOf('A'));
                assertEquals(-1, slice[diameter - 1].indexOf('A'));
                for (String row : slice) {
                    assertEquals(diameter, row.length());
                    assertNotEquals('A', row.charAt(0));
                    assertNotEquals('A', row.charAt(diameter - 1));
                }
            }
        }
    }

    @Test
    void shardAbsorptionPreservesActiveUpgradeCosts() {
        ForgeOfGodsData data = new ForgeOfGodsData();
        data.setGravitonShardsAvailable(101);
        data.unlockUpgrade(ForgeOfGodsUpgrade.START);
        data.unlockUpgrade(ForgeOfGodsUpgrade.IGCC);
        assertTrue(data.isUpgradeActive(ForgeOfGodsUpgrade.IGCC));
        int activeCost = data.getGravitonShardsSpent();
        int ejected = 7;
        data.setGravitonShardsSpent(activeCost + ejected);
        data.setGravitonShardsAvailable(data.getGravitonShardsAvailable() - ejected);
        int absorbed = Math.min(64, MetaTileEntityForgeOfGods.computeMaxShardAbsorption(data));
        assertEquals(ejected, absorbed);
        data.setGravitonShardsSpent(data.getGravitonShardsSpent() - absorbed);
        assertEquals(activeCost, data.getGravitonShardsSpent());
        assertEquals(0, MetaTileEntityForgeOfGods.computeMaxShardAbsorption(data));
    }

    @Test
    void shardAbsorptionRespectsRemainingCounterCapacity() {
        ForgeOfGodsData data = new ForgeOfGodsData();
        data.setGravitonShardsSpent(10);
        data.setGravitonShardsAvailable(Integer.MAX_VALUE - 2);
        assertEquals(2, MetaTileEntityForgeOfGods.computeMaxShardAbsorption(data));
        data.setGravitonShardsAvailable(Integer.MAX_VALUE);
        assertEquals(0, MetaTileEntityForgeOfGods.computeMaxShardAbsorption(data));
    }

    @Test
    void substationAveragesStayExactAndLongReadingsSaturate() {
        BigInteger transferPerTick = BigInteger.valueOf(Long.MAX_VALUE / 4);
        BigInteger secondTotal = transferPerTick.multiply(BigInteger.valueOf(20));
        assertTrue(secondTotal.compareTo(BigInteger.valueOf(Long.MAX_VALUE)) > 0);
        assertEquals(transferPerTick, MetaTileEntityPowerSubstation.averagePerTick(secondTotal));
        assertEquals(transferPerTick.longValueExact(),
                MetaTileEntityPowerSubstation.saturateEnergyRate(transferPerTick));
        BigInteger multipleTransfersPerTick = transferPerTick.multiply(BigInteger.valueOf(5));
        assertEquals(Long.MAX_VALUE, MetaTileEntityPowerSubstation.saturateEnergyRate(multipleTransfersPerTick));
    }

    @Test
    void substationStoredEnergyAndCapacitySaturateAtTwoToTheSixtyThird() {
        NBTTagCompound bankData = new NBTTagCompound();
        bankData.setInteger("Size", 2);
        long[] batteryValues = { Long.MAX_VALUE, 1L };
        for (int index = 0; index < batteryValues.length; index++) {
            NBTTagCompound battery = new NBTTagCompound();
            battery.setLong("Stored", batteryValues[index]);
            battery.setLong("Max", batteryValues[index]);
            bankData.setTag(Integer.toString(index), battery);
        }
        MetaTileEntityPowerSubstation.PowerStationEnergyBank bank =
                new MetaTileEntityPowerSubstation.PowerStationEnergyBank(bankData);
        BigInteger expected = BigInteger.ONE.shiftLeft(63);
        assertEquals(expected, bank.getStored());
        assertEquals(expected, bank.getCapacity());
        assertEquals(Long.MAX_VALUE, MetaTileEntityPowerSubstation.saturateEnergyRate(bank.getStored()));
        assertEquals(Long.MAX_VALUE, MetaTileEntityPowerSubstation.saturateEnergyRate(bank.getCapacity()));
    }

    @Test
    void substationTimeHandlesLargeRatesAndEqualRates() {
        BigInteger rate = BigInteger.valueOf(Long.MAX_VALUE / 4);
        BigInteger amount = rate.multiply(BigInteger.valueOf(60));
        assertEquals(BigInteger.valueOf(3),
                MetaTileEntityPowerSubstation.secondsToFillOrDrain(amount, rate, BigInteger.ZERO));
        assertEquals(BigInteger.valueOf(3),
                MetaTileEntityPowerSubstation.secondsToFillOrDrain(amount, BigInteger.ZERO, rate));
        assertEquals(BigInteger.ZERO, MetaTileEntityPowerSubstation.secondsToFillOrDrain(amount, rate, rate));
        BigInteger exactPowerOfTwoRate = BigInteger.ONE.shiftLeft(62);
        BigInteger oneSecondOfEnergy = exactPowerOfTwoRate.multiply(BigInteger.valueOf(20));
        assertEquals(BigInteger.ONE,
                MetaTileEntityPowerSubstation.secondsToFillOrDrain(oneSecondOfEnergy, exactPowerOfTwoRate,
                        BigInteger.ZERO));
    }
}
