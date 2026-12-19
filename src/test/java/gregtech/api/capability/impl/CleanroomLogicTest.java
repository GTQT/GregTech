package gregtech.api.capability.impl;

import gregtech.api.capability.GregtechDataCodes;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.CleanroomType;
import gregtech.api.metatileentity.multiblock.ICleanroomProvider;
import gregtech.api.metatileentity.multiblock.IMaintenance;
import gregtech.common.ConfigHolder;
import gregtech.testutil.HeadlessMteTestExtension;

import io.netty.buffer.Unpooled;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class CleanroomLogicTest {

    @Test
    void zeroMaxProgressNeverDividesByZeroOnLowEnergyOrRunningTick() {
        StubCleanroom mte = new StubCleanroom();
        mte.energyTier = 2;
        mte.canDrain = false;
        CleanroomLogic logic = new CleanroomLogic(mte, 1);
        logic.setMaxProgress(0);
        logic.updateLogic();
        assertEquals(0, mte.lastDelta);
        assertEquals(0, logic.getProgressPercent());

        mte.canDrain = true;
        logic.updateLogic();
        assertEquals(1, logic.getProgressTime());
        assertEquals(0, mte.lastDelta);
        assertTrue(logic.isActive());
    }

    @Test
    void lowEnergyFlagRecoversWhenPowerReturnsAndCleansOnCycleCompletion() {
        boolean prevMaint = ConfigHolder.machines.enableMaintenance;
        boolean prevLow = ConfigHolder.machines.recipeProgressLowEnergy;
        ConfigHolder.machines.enableMaintenance = true;
        ConfigHolder.machines.recipeProgressLowEnergy = false;
        try {
            StubCleanroom mte = new StubCleanroom();
            mte.energyTier = 2;
            mte.maintenanceProblems = 1;
            CleanroomLogic logic = new CleanroomLogic(mte, 1);
            logic.setMaxProgress(2);
            logic.updateLogic();
            mte.canDrain = false;
            logic.updateLogic();
            assertFalse(logic.isWorking());
            mte.canDrain = true;
            logic.updateLogic();
            assertTrue(logic.isWorking());
            assertEquals(CleanroomLogic.BASE_CLEAN_AMOUNT * 2 - 1, mte.lastDelta);
            mte.maintenanceProblems = 5;
            logic.updateLogic();
            mte.canDrain = false; mte.lastDelta = 0;
            logic.updateLogic();
            assertEquals(-(CleanroomLogic.BASE_CLEAN_AMOUNT * 2) - 5, mte.lastDelta);
        } finally {
            ConfigHolder.machines.enableMaintenance = prevMaint;
            ConfigHolder.machines.recipeProgressLowEnergy = prevLow;
        }
    }

    @Test
    void lowEnergyRespectsConfigAndMaintenanceOrVoltageGuards() {
        boolean prevMaint = ConfigHolder.machines.enableMaintenance;
        boolean prevLow = ConfigHolder.machines.recipeProgressLowEnergy;
        ConfigHolder.machines.enableMaintenance = true;
        ConfigHolder.machines.recipeProgressLowEnergy = true;
        try {
            StubCleanroom mte = new StubCleanroom();
            mte.energyTier = 1;
            CleanroomLogic logic = new CleanroomLogic(mte, 2);
            logic.setMaxProgress(10);
            logic.updateLogic();
            assertFalse(logic.isVoltageHighEnough());
            logic.setMinEnergyTier(1);
            mte.maintenanceProblems = 6;
            logic.updateLogic();
            assertFalse(logic.isActive());
            mte.maintenanceProblems = 0;
            logic.setWorkingEnabled(false);
            logic.updateLogic();
            assertFalse(logic.isActive());
        } finally {
            ConfigHolder.machines.enableMaintenance = prevMaint;
            ConfigHolder.machines.recipeProgressLowEnergy = prevLow;
        }
    }

    @Test
    void nbtRoundTripWritesExpectedKeysAndMarksDirty() {
        StubCleanroom mte = new StubCleanroom();
        CleanroomLogic src = new CleanroomLogic(mte, 1);
        assertFalse(src.wasActiveAndNeedsUpdate());
        src.setActive(true);
        src.setWorkingEnabled(false);
        assertEquals(2, mte.dirtyCount);
        src.setWasActiveAndNeedsUpdate(true);
        src.setMaxProgress(40);
        NBTTagCompound tag = src.writeToNBT(new NBTTagCompound());
        assertTrue(tag.getBoolean("isActive"));
        assertFalse(tag.getBoolean("isWorkingEnabled"));
        assertTrue(tag.getBoolean("wasActiveAndNeedsUpdate"));
        assertEquals(40, tag.getInteger("maxProgress"));
        CleanroomLogic dst = new CleanroomLogic(mte, 1);
        dst.readFromNBT(tag);
        assertEquals(40, dst.getMaxProgress());
        assertTrue(dst.wasActiveAndNeedsUpdate());
    }

    @Test
    void initialSyncAndCustomDataRoundTripExpectedCodes() {
        StubCleanroom mte = new StubCleanroom();
        CleanroomLogic src = new CleanroomLogic(mte, 1);
        src.setActive(true);
        src.setWorkingEnabled(false);
        src.setWasActiveAndNeedsUpdate(true);
        CleanroomLogic synced = new CleanroomLogic(mte, 1);
        PacketBuffer init = new PacketBuffer(Unpooled.buffer());
        src.writeInitialSyncData(init);
        synced.receiveInitialSyncData(init);
        assertFalse(synced.isActive());
        assertFalse(synced.isWorkingEnabled());
        assertTrue(synced.wasActiveAndNeedsUpdate());
        PacketBuffer enableBuf = new PacketBuffer(Unpooled.buffer());
        enableBuf.writeBoolean(true);
        synced.receiveCustomData(GregtechDataCodes.WORKING_ENABLED, enableBuf);
        assertTrue(synced.isWorkingEnabled());
        assertTrue(synced.isActive());
        PacketBuffer activeBuf = new PacketBuffer(Unpooled.buffer());
        activeBuf.writeBoolean(false);
        synced.receiveCustomData(GregtechDataCodes.WORKABLE_ACTIVE, activeBuf);
        assertFalse(synced.isActive());
        assertEquals(2, mte.renderCount);
    }

    @Test
    void invalidateResetsProgressMaxProgressAndActiveFlag() {
        StubCleanroom mte = new StubCleanroom();
        mte.energyTier = 2;
        CleanroomLogic logic = new CleanroomLogic(mte, 1);
        logic.setMaxProgress(4);
        logic.updateLogic();
        logic.updateLogic();
        assertEquals(50, logic.getProgressPercent());
        logic.invalidate();
        assertEquals(0, logic.getProgressTime());
        assertEquals(0, logic.getMaxProgress());
        assertFalse(logic.isActive());
    }

    private static final class StubCleanroom extends MetaTileEntity implements ICleanroomProvider, IMaintenance {

        int energyTier = 1;
        int maintenanceProblems;
        boolean canDrain = true;
        int lastDelta;
        int dirtyCount;
        int renderCount;

        StubCleanroom() { super(new ResourceLocation("gregtech", "unit_test_cleanroom")); }

        @Override public void markDirty() { dirtyCount++; }
        @Override public void scheduleRenderUpdate() { renderCount++; }

        @Override public World getWorld() { return null; }
        @Override public long getOffsetTimer() { return 0L; }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity te) { return this; }
        @Override public boolean checkCleanroomType(@NotNull CleanroomType type) { return true; }
        @Override public boolean isClean() { return true; }
        @Override public void setCleanAmount(int amount) {}
        @Override public void adjustCleanAmount(int amount) { lastDelta = amount; }
        @Override public long getEnergyInputPerSecond() { return 0L; }
        @Override public byte getMaintenanceProblems() { return NO_PROBLEMS; }
        @Override public void setMaintenance(byte maintenance) {}
        @Override public void storeTaped(boolean isTaped) {}
        @Override public boolean hasMaintenanceMechanics() { return true; }
        @Override public int getNumMaintenanceProblems() { return maintenanceProblems; }
        @Override public boolean drainEnergy(boolean simulate) { return canDrain; }
        @Override public int getEnergyTier() { return energyTier; }
    }
}
