package gregtech.common.covers;

import gregtech.api.capability.GregtechTileCapabilities;
import gregtech.api.capability.IControllable;
import gregtech.api.cover.Cover;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.capabilities.Capability;

import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CoverMachineControllerTest {

    private static final CoverDefinition DEF = new CoverDefinition(
            new ResourceLocation("gregtech", "test_machine_ctrl"), CoverMachineController::new, ItemStack.EMPTY);
    private static Capability<IControllable> prevCtrlCap;

    @BeforeAll
    @SuppressWarnings("unchecked")
    static void setUpCap() {
        prevCtrlCap = GregtechTileCapabilities.CAPABILITY_CONTROLLABLE;
        GregtechTileCapabilities.CAPABILITY_CONTROLLABLE = mock(Capability.class, CALLS_REAL_METHODS);
    }

    @AfterAll
    static void tearDownCap() {
        GregtechTileCapabilities.CAPABILITY_CONTROLLABLE = prevCtrlCap;
    }

    @Test
    void allowedModesAndCanAttachCheckMachineAndCoverCapabilities() {
        CoverableView view = mock(CoverableView.class);
        IControllable machineCtrl = mock(IControllable.class);
        IControllable northCtrl = mock(IControllable.class);
        Cover northCover = mock(Cover.class);
        when(northCover.getCapability(GregtechTileCapabilities.CAPABILITY_CONTROLLABLE, null)).thenReturn(northCtrl);

        CoverMachineController controller = new CoverMachineController(DEF, view, EnumFacing.WEST);
        assertFalse(controller.canAttach(view, EnumFacing.WEST));

        when(view.getCapability(GregtechTileCapabilities.CAPABILITY_CONTROLLABLE, EnumFacing.WEST))
                .thenReturn(machineCtrl);
        when(view.getCoverAtSide(EnumFacing.NORTH)).thenReturn(northCover);
        List<CoverMachineController.ControllerMode> modes = controller.getAllowedModes(view, EnumFacing.WEST);
        assertTrue(controller.canAttach(view, EnumFacing.WEST));
        assertEquals(2, modes.size());
        assertTrue(modes.contains(CoverMachineController.ControllerMode.MACHINE));
        assertTrue(modes.contains(CoverMachineController.ControllerMode.COVER_NORTH));
        assertTrue(controller.canConnectRedstone());
    }

    @Test
    void controllerTargetingDifferentModeDoesNotDisableUnrelatedMachine() {
        CoverableView view = mock(CoverableView.class);
        IControllable machineCtrl = mock(IControllable.class);
        when(view.getCapability(GregtechTileCapabilities.CAPABILITY_CONTROLLABLE, EnumFacing.WEST))
                .thenReturn(machineCtrl);
        when(view.getInputRedstoneSignal(EnumFacing.WEST, true)).thenReturn(0);
        when(view.getInputRedstoneSignal(EnumFacing.EAST, true)).thenReturn(15);

        CoverMachineController machineController = new CoverMachineController(DEF, view, EnumFacing.WEST);
        CoverMachineController coverController = new CoverMachineController(DEF, view, EnumFacing.EAST);
        coverController.setControllerMode(CoverMachineController.ControllerMode.COVER_NORTH);
        when(view.getCoverAtSide(EnumFacing.WEST)).thenReturn(machineController);
        when(view.getCoverAtSide(EnumFacing.EAST)).thenReturn(coverController);

        machineController.onRedstoneInputSignalChange(0);
        verify(machineCtrl).setWorkingEnabled(true);
    }

    @Test
    void secondControllerTargetingSameModeVetoesWorkingWhenActive() {
        CoverableView view = mock(CoverableView.class);
        IControllable machineCtrl = mock(IControllable.class);
        when(view.getCapability(GregtechTileCapabilities.CAPABILITY_CONTROLLABLE, EnumFacing.WEST))
                .thenReturn(machineCtrl);
        when(view.getInputRedstoneSignal(EnumFacing.WEST, true)).thenReturn(0);
        when(view.getInputRedstoneSignal(EnumFacing.EAST, true)).thenReturn(15);

        CoverMachineController first = new CoverMachineController(DEF, view, EnumFacing.WEST);
        CoverMachineController second = new CoverMachineController(DEF, view, EnumFacing.EAST);
        when(view.getCoverAtSide(EnumFacing.WEST)).thenReturn(first);
        when(view.getCoverAtSide(EnumFacing.EAST)).thenReturn(second);

        first.onRedstoneInputSignalChange(0);
        verify(machineCtrl).setWorkingEnabled(false);
    }

    @Test
    void invertedModeAndOnRemovalUpdateTargetCorrectly() {
        CoverableView view = mock(CoverableView.class);
        IControllable machineCtrl = mock(IControllable.class);
        when(view.getCapability(GregtechTileCapabilities.CAPABILITY_CONTROLLABLE, EnumFacing.UP))
                .thenReturn(machineCtrl);
        when(view.getInputRedstoneSignal(EnumFacing.UP, true)).thenReturn(15);

        CoverMachineController ctrl = new CoverMachineController(DEF, view, EnumFacing.UP);
        ctrl.setInverted(true);
        assertTrue(ctrl.isInverted());
        verify(machineCtrl).setWorkingEnabled(true);
        verify(view).markDirty();

        ctrl.onRemoval();
        verify(machineCtrl, times(2)).setWorkingEnabled(true);
    }

    @Test
    void nbtAndInitialSyncRoundTripModeAndInvertedFlag() {
        CoverableView view = mock(CoverableView.class);
        CoverMachineController src = new CoverMachineController(DEF, view, EnumFacing.SOUTH);
        src.setInverted(true);
        src.setControllerMode(CoverMachineController.ControllerMode.COVER_EAST);

        NBTTagCompound tag = new NBTTagCompound();
        src.writeToNBT(tag);
        CoverMachineController fromNbt = new CoverMachineController(DEF, view, EnumFacing.SOUTH);
        fromNbt.readFromNBT(tag);
        assertTrue(fromNbt.isInverted());
        assertEquals(CoverMachineController.ControllerMode.COVER_EAST, fromNbt.getControllerMode());

        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        src.writeInitialSyncData(buf);
        CoverMachineController fromSync = new CoverMachineController(DEF, view, EnumFacing.SOUTH);
        fromSync.readInitialSyncData(buf);
        assertTrue(fromSync.isInverted());
        assertEquals(CoverMachineController.ControllerMode.COVER_EAST, fromSync.getControllerMode());
        assertEquals("cover.machine_controller.mode.cover_east", fromSync.getControllerMode().getName());
    }

    @Test
    void onAttachmentSelectsFirstAllowedModeAndHandlesMissingCoverTarget() {
        CoverableView view = mock(CoverableView.class);
        IControllable northCtrl = mock(IControllable.class);
        Cover northCover = mock(Cover.class);
        when(northCover.getCapability(GregtechTileCapabilities.CAPABILITY_CONTROLLABLE, null)).thenReturn(northCtrl);
        when(view.getCoverAtSide(EnumFacing.NORTH)).thenReturn(northCover);
        when(view.getInputRedstoneSignal(EnumFacing.WEST, true)).thenReturn(0);

        CoverMachineController ctrl = new CoverMachineController(DEF, view, EnumFacing.WEST);
        ctrl.onAttachment(view, EnumFacing.WEST, null, ItemStack.EMPTY);
        assertEquals(CoverMachineController.ControllerMode.COVER_NORTH, ctrl.getControllerMode());
        assertFalse(ctrl.isInverted());
        verify(northCtrl).setWorkingEnabled(true);

        ctrl.setControllerMode(CoverMachineController.ControllerMode.COVER_SOUTH);
        verify(view).markDirty();
        ctrl.onRedstoneInputSignalChange(15);
        when(view.getInputRedstoneSignal(EnumFacing.WEST, true)).thenReturn(1);
        ctrl.setControllerMode(CoverMachineController.ControllerMode.COVER_NORTH);
        verify(northCtrl).setWorkingEnabled(false);
    }
}
