package gregtech.common.covers;

import gregtech.api.capability.GregtechTileCapabilities;
import gregtech.api.capability.IControllable;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
import gregtech.api.heat.IHeatRegulatorCover.ThermalStatus;
import gregtech.common.covers.CoverHeatRegulator.RedstoneMode;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.QueuedUnloadTestWorld;

import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.capabilities.Capability;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(HeadlessMteTestExtension.class)
class CoverHeatRegulatorRedstoneTest {

    private static final CoverDefinition REGULATOR = new CoverDefinition(
            new ResourceLocation("gregtech", "test_heat_regulator"), CoverHeatRegulator::new, ItemStack.EMPTY);
    private static final CoverDefinition CONTROLLER = new CoverDefinition(
            new ResourceLocation("gregtech", "test_heat_controller"), CoverMachineController::new, ItemStack.EMPTY);
    private final CoverableView host = mock(CoverableView.class);
    private final CoverHeatRegulator cover = new CoverHeatRegulator(REGULATOR, host, EnumFacing.NORTH);

    private void setSignal(int strength) {
        when(host.getInputRedstoneSignal(EnumFacing.EAST, true)).thenReturn(strength);
        cover.onRedstoneInputSignalChange(strength);
    }

    @Test
    void nativeModesReadPowerOnAFreeFaceWhenTheAttachedFaceIsUnpowered() {
        assertEquals(RedstoneMode.IGNORE, cover.getRedstoneMode());
        assertFalse(cover.canConnectRedstone());
        assertTrue(cover.isPassAllowed());
        setSignal(1);
        assertEquals(0, host.getInputRedstoneSignal(EnumFacing.NORTH, true));
        assertTrue(cover.isPassAllowed());
        cover.setRedstoneMode(RedstoneMode.HIGH);
        assertTrue(cover.canConnectRedstone());
        assertTrue(cover.isPassAllowed());
        setSignal(0);
        assertFalse(cover.isPassAllowed());
        assertTrue(cover.isWorkingEnabled());
        cover.setRedstoneMode(RedstoneMode.LOW);
        assertTrue(cover.canConnectRedstone());
        assertTrue(cover.isPassAllowed());
        setSignal(15);
        assertFalse(cover.isPassAllowed());
        cover.setRedstoneMode(RedstoneMode.IGNORE);
        assertFalse(cover.canConnectRedstone());
        assertTrue(cover.isPassAllowed());
    }

    @Test
    void lostWorldPowerOverridesAStaleHighInputInTheSameTick() {
        QueuedUnloadTestWorld world = new QueuedUnloadTestWorld();
        BlockPos pos = new BlockPos(8, 64, 8);
        world.putState(pos.east(), Blocks.REDSTONE_BLOCK.getDefaultState());
        when(host.getWorld()).thenReturn(world);
        when(host.getPos()).thenReturn(pos);
        setSignal(15);
        cover.setMaxFluxHuPerTick(10);
        cover.setRedstoneMode(RedstoneMode.HIGH);
        assertEquals(4, cover.filterHeatOffer(4, 600, 0, false));
        world.putState(pos.east(), Blocks.AIR.getDefaultState());
        assertFalse(cover.isPassAllowed());
        assertEquals(0, cover.filterHeatOffer(10, 600, 0, false));
        cover.setRedstoneMode(RedstoneMode.LOW);
        assertEquals(6, cover.filterHeatOffer(10, 600, 0, false));
        assertEquals(10, cover.getLastPassedHu(0));
    }

    @Test
    void unknownNeighborsCloseBothGatesUnlessALoadedFaceIsPowered() {
        QueuedUnloadTestWorld world = new QueuedUnloadTestWorld();
        BlockPos pos = new BlockPos(8, 64, 0);
        world.chunkAt(pos);
        when(host.getWorld()).thenReturn(world);
        when(host.getPos()).thenReturn(pos);
        assertFalse(world.serverChunks.chunkExists(0, -1));
        cover.setRedstoneMode(RedstoneMode.LOW);
        assertFalse(cover.isPassAllowed());
        setSignal(15);
        cover.setRedstoneMode(RedstoneMode.HIGH);
        assertFalse(cover.isPassAllowed());
        assertFalse(world.serverChunks.chunkExists(0, -1));
        setSignal(0);
        world.putState(pos.south(), Blocks.REDSTONE_BLOCK.getDefaultState());
        assertTrue(cover.isPassAllowed());
        cover.setRedstoneMode(RedstoneMode.LOW);
        assertFalse(cover.isPassAllowed());
        cover.setRedstoneMode(RedstoneMode.IGNORE);
        assertTrue(cover.isPassAllowed());
        assertFalse(world.serverChunks.chunkExists(0, -1));
    }

    @Test
    void closingAndReopeningEitherGateNeverReplenishesTheSameTick() {
        cover.setMaxFluxHuPerTick(90L);
        cover.setRedstoneMode(RedstoneMode.LOW);
        assertEquals(60L, cover.filterHeatOffer(60L, 673, 8L, false));
        setSignal(15);
        assertEquals(ThermalStatus.REDSTONE_OFF, cover.getThermalStatus(8L));
        assertEquals(0L, cover.getRemainingQuota(8L));
        assertEquals(0L, cover.filterHeatOffer(45L, 673, 8L, true));
        assertEquals(0L, cover.filterHeatOffer(45L, 673, 8L, false));
        cover.setWorkingEnabled(false);
        setSignal(0);
        assertFalse(cover.isPassAllowed());
        assertEquals(ThermalStatus.MANUAL_OFF, cover.getThermalStatus(8L));
        assertEquals(0L, cover.getRemainingQuota(8L));
        assertEquals(0L, cover.filterHeatOffer(45L, 673, 8L, false));
        assertEquals(60.0, cover.getLastPassedHu(8L));
        cover.setWorkingEnabled(true);
        assertEquals(30L, cover.getRemainingQuota(8L));
        assertEquals(30L, cover.filterHeatOffer(45L, 673, 8L, false));
        assertEquals(90.0, cover.getLastPassedHu(8L));
        assertEquals(ThermalStatus.FLUX_CAPPED, cover.getThermalStatus(8L));
    }

    @Test
    @SuppressWarnings("unchecked")
    void machineControllerControlsTheManualGateIndependentlyOfNativeRedstone() {
        Capability<IControllable> previous = GregtechTileCapabilities.CAPABILITY_CONTROLLABLE;
        try {
            GregtechTileCapabilities.CAPABILITY_CONTROLLABLE = mock(Capability.class, CALLS_REAL_METHODS);
            when(host.getCoverAtSide(EnumFacing.NORTH)).thenReturn(cover);
            cover.setRedstoneMode(RedstoneMode.HIGH);
            setSignal(15);
            CoverMachineController controller = new CoverMachineController(CONTROLLER, host, EnumFacing.WEST);
            controller.setControllerMode(CoverMachineController.ControllerMode.COVER_NORTH);
            assertTrue(cover.isPassAllowed());
            when(host.getInputRedstoneSignal(EnumFacing.WEST, true)).thenReturn(15);
            controller.onRedstoneInputSignalChange(15);
            assertFalse(cover.isWorkingEnabled());
            assertFalse(cover.isPassAllowed());
            setSignal(0);
            assertEquals(ThermalStatus.MANUAL_OFF, cover.getThermalStatus(8L));
            when(host.getInputRedstoneSignal(EnumFacing.WEST, true)).thenReturn(0);
            controller.onRedstoneInputSignalChange(0);
            assertTrue(cover.isWorkingEnabled());
            assertEquals(ThermalStatus.REDSTONE_OFF, cover.getThermalStatus(8L));
            assertFalse(cover.isPassAllowed());
            setSignal(1);
            assertTrue(cover.isPassAllowed());
        } finally {
            GregtechTileCapabilities.CAPABILITY_CONTROLLABLE = previous;
        }
    }

    @Test
    void legacySettingsIgnoreRedstoneWithoutPersistingTelemetry() {
        NBTTagCompound legacy = new NBTTagCompound();
        legacy.setBoolean("WorkingAllowed", true);
        legacy.setLong("MaxFluxHu", 250L);
        legacy.setInteger("MaxTargetTempK", 770);
        setSignal(15);
        cover.setRedstoneMode(RedstoneMode.LOW);
        cover.readFromNBT(legacy);
        assertEquals(RedstoneMode.IGNORE, cover.getRedstoneMode());
        assertTrue(cover.isPassAllowed());
        assertEquals(770, cover.getMaxAllowedTargetTempK());
        assertEquals(250L, cover.getRemainingQuota(10L));
        NBTTagCompound before = new NBTTagCompound();
        cover.writeToNBT(before);
        assertEquals(30L, cover.filterHeatOffer(30L, 673, 10L, false));
        NBTTagCompound after = new NBTTagCompound();
        cover.writeToNBT(after);
        assertEquals(before, after);
        CoverHeatRegulator restored = new CoverHeatRegulator(REGULATOR, host, EnumFacing.NORTH);
        restored.readFromNBT(after);
        assertEquals(0.0, restored.getLastPassedHu(10L));
        assertEquals(ThermalStatus.IDLE, restored.getThermalStatus(10L));
        assertEquals(250L, restored.getRemainingQuota(10L));
    }
}
