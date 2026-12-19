package gregtech.api.capability.impl.miner;

import gregtech.api.capability.GregtechDataCodes;
import gregtech.api.capability.IMiner;
import gregtech.api.capability.IVentable;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.testutil.HeadlessMteTestExtension;

import io.netty.buffer.Unpooled;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class MinerLogicStateTest {

    @Test
    void initPosAndCheckCanMineInitializeInvalidCoordinates() {
        StubMiner mte = new StubMiner(new BlockPos(10, 64, 20));
        MinerLogic logic = new MinerLogic(mte, 2, 10, 4, null);
        assertFalse(logic.checkCanMine());
        assertEquals(6, logic.getX().get());
        assertEquals(63, logic.getY().get());
        assertEquals(16, logic.getZ().get());
        assertEquals(6, logic.getStartX().get());
        assertEquals(64, logic.getStartY().get());
        assertEquals(16, logic.getStartZ().get());
        assertEquals(63, logic.getPipeY().get());
        assertEquals(6, logic.getMineX().get());
        assertEquals(63, logic.getMineY().get());
        assertEquals(16, logic.getMineZ().get());
        assertEquals(4, logic.getMaximumRadius());
        assertEquals(4, logic.getCurrentRadius());
        assertEquals(2, logic.getFortune());
        assertEquals(10, logic.getSpeed());
        assertTrue(logic.isWorkingEnabled());
        assertFalse(logic.wasActiveAndNeedsUpdate());
        assertTrue(logic.checkCanMine());
    }

    @Test
    void nbtRoundTripPreservesAllCoordinatesAndFlags() {
        StubMiner mte = new StubMiner(new BlockPos(0, 50, 0));
        MinerLogic src = new MinerLogic(mte, 1, 5, 3, null);
        src.initPos(mte.pos, 3);
        src.setActive(true);
        src.setWorkingEnabled(false);
        src.setWasActiveAndNeedsUpdate(true);
        src.setCurrentRadius(2);
        NBTTagCompound tag = src.writeToNBT(new NBTTagCompound());
        MinerLogic dst = new MinerLogic(mte, 1, 5, 3, null);
        dst.readFromNBT(tag);
        assertEquals(-3, dst.getX().get()); assertEquals(49, dst.getY().get());
        assertEquals(-3, dst.getZ().get()); assertEquals(-3, dst.getMineX().get());
        assertEquals(49, dst.getMineY().get()); assertEquals(-3, dst.getMineZ().get());
        assertEquals(-3, dst.getStartX().get()); assertEquals(50, dst.getStartY().get());
        assertEquals(-3, dst.getStartZ().get()); assertEquals(49, dst.getPipeY().get());
        assertEquals(2, dst.getCurrentRadius());
        assertTrue(dst.isActive());
        assertFalse(dst.isWorkingEnabled());
        assertTrue(dst.wasActiveAndNeedsUpdate());
        assertEquals(4, mte.dirtyCount);
    }

    @Test
    void initialSyncAndCustomDataUpdateMinerFlagsAndRenderCount() {
        StubMiner mte = new StubMiner(new BlockPos(0, 50, 0));
        MinerLogic src = new MinerLogic(mte, 1, 5, 3, null);
        src.setActive(true);
        src.setWorkingEnabled(false);
        src.setWasActiveAndNeedsUpdate(true);
        MinerLogic synced = new MinerLogic(mte, 1, 5, 3, null);
        PacketBuffer init = new PacketBuffer(Unpooled.buffer());
        src.writeInitialSyncData(init);
        synced.receiveInitialSyncData(init);
        assertTrue(synced.isActive());
        assertFalse(synced.isWorkingEnabled());
        assertTrue(synced.wasActiveAndNeedsUpdate());
        PacketBuffer level = new PacketBuffer(Unpooled.buffer());
        level.writeInt(7);
        synced.receiveCustomData(GregtechDataCodes.PUMP_HEAD_LEVEL, level);
        PacketBuffer act = new PacketBuffer(Unpooled.buffer());
        act.writeBoolean(false);
        synced.receiveCustomData(GregtechDataCodes.WORKABLE_ACTIVE, act);
        assertFalse(synced.isActive());
        assertEquals(2, mte.renderCount);
    }

    @Test
    void multiblockMinerChunkModeComputesAlignedStartWithoutWorld() {
        StubMiner mte = new StubMiner(new BlockPos(35, 70, -5));
        MultiblockMinerLogic logic = new MultiblockMinerLogic(mte, 3, 5, 32, null);
        assertFalse(logic.isChunkMode());
        assertFalse(logic.isSilkTouchMode());
        logic.setChunkMode(true);
        logic.setSilkTouchMode(true);
        logic.setVoltageTier(4);
        logic.setOverclockAmount(2);
        assertTrue(logic.isChunkMode());
        assertTrue(logic.isSilkTouchMode());
        assertEquals(2, logic.getOverclockAmount());
        logic.initPos(mte.pos, 32);
        assertEquals(0, logic.getX().get()); assertEquals(69, logic.getY().get());
        assertEquals(-48, logic.getZ().get()); assertEquals(0, logic.getStartX().get());
        assertEquals(70, logic.getStartY().get()); assertEquals(-48, logic.getStartZ().get());
        assertEquals(0, logic.getMineX().get()); assertEquals(69, logic.getMineY().get());
        assertEquals(-48, logic.getMineZ().get()); assertEquals(69, logic.getPipeY().get());
        NBTTagCompound tag = logic.writeToNBT(new NBTTagCompound());
        MultiblockMinerLogic dst = new MultiblockMinerLogic(mte, 3, 5, 32, null);
        dst.readFromNBT(tag);
        assertEquals(-48, dst.getStartZ().get());
        assertTrue(dst.isChunkMode());
        assertTrue(dst.isSilkTouchMode());
    }

    @Test
    void steamMinerLogicBlocksWhileVentingStuckAndMarksNeedsVentingOnMine() {
        StubMiner mte = new StubMiner(new BlockPos(0, 64, 0));
        SteamMinerLogic logic = new SteamMinerLogic(mte, 0, 10, 2, null);
        logic.initPos(mte.pos, 2);
        mte.needsVenting = true;
        mte.ventingStuck = true;
        assertFalse(logic.checkCanMine());
        assertEquals(1, mte.ventAttempts);
        mte.ventingStuck = false;
        assertTrue(logic.checkCanMine());
        mte.needsVenting = false;
        logic.onMineOperation();
        assertTrue(mte.needsVenting);
    }

    private static final class StubMiner extends MetaTileEntity implements IMiner, IVentable {
        final BlockPos pos;
        boolean full;
        boolean needsVenting;
        boolean ventingStuck;
        int ventAttempts;
        int dirtyCount;
        int renderCount;
        StubMiner(BlockPos pos) {
            super(new ResourceLocation("gregtech", "unit_test_miner"));
            this.pos = pos;
        }
        @Override public void markDirty() { dirtyCount++; }
        @Override public void scheduleRenderUpdate() { renderCount++; }
        @Override public World getWorld() { return null; }
        @Override public BlockPos getPos() { return pos; }
        @Override public boolean drainEnergy(boolean simulate) { return true; }
        @Override public boolean isInventoryFull() { return full; }
        @Override public void setInventoryFull(boolean isFull) { this.full = isFull; }
        @Override public boolean isNeedsVenting() { return needsVenting; }
        @Override public void tryDoVenting() { ventAttempts++; }
        @Override public boolean isVentingStuck() { return ventingStuck; }
        @Override public void setNeedsVenting(boolean needsVenting) { this.needsVenting = needsVenting; }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity te) { return this; }
    }
}
