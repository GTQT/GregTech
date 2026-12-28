package gregtech.api.metatileentity;

import gregtech.api.GTValues;
import gregtech.api.unification.material.properties.FluidPipeProperties;
import gregtech.common.metatileentities.MetaTileEntityClipboard;
import gregtech.common.metatileentities.electric.MetaTileEntityTeleporter;
import gregtech.common.metatileentities.multi.electric.centralmonitor.MetaTileEntityCentralMonitor;
import gregtech.common.metatileentities.multi.electric.centralmonitor.MetaTileEntityMonitorScreen;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityDataAccessHatch;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityHeatSensor;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityPassthroughHatchComputation;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityPassthroughHatchLaser;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntitySubstationEnergyHatch;
import gregtech.common.metatileentities.storage.MetaTileEntityDrum;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.StructureGuardTestSupport;

import net.minecraft.util.ResourceLocation;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class MachineUIAvailabilityTest {

    private static final ResourceLocation ID = new ResourceLocation("gregtech", "machine_ui_test");

    @Test
    void machinesWithoutPanelsOptOutOfRightClickAndIndirectOpening() {
        MetaTileEntity[] machines = {
                new MetaTileEntityTeleporter(ID, GTValues.EV),
                new MetaTileEntityHeatSensor(ID),
                new MetaTileEntityPassthroughHatchComputation(ID, GTValues.IV),
                new MetaTileEntityPassthroughHatchLaser(ID, GTValues.IV),
                new MetaTileEntityDrum(ID, new FluidPipeProperties(), false, 0xFFFFFF, 16000)
        };
        for (MetaTileEntity machine : machines) {
            assertFalse(machine.openGUIOnRightClick(), machine.getClass().getSimpleName());
            assertFalse(machine.hasMachineUI(), machine.getClass().getSimpleName());
        }
    }

    @Test
    void unpoweredScreensAndPartsWithoutPanelsDeclineOpening() {
        MetaTileEntity part = new StructureGuardTestSupport.TestAbilityPart();
        assertTrue(part.openGUIOnRightClick());
        assertFalse(part.hasMachineUI());

        MetaTileEntity unpowered = new MetaTileEntityMonitorScreen(ID);
        assertTrue(unpowered.usesMui2());
        assertTrue(unpowered.openGUIOnRightClick());
        assertFalse(unpowered.hasMachineUI());
    }

    @Test
    void creativeDataHatchesOptOutPerInstance() {
        MetaTileEntity creative = new MetaTileEntityDataAccessHatch(ID, GTValues.MAX, true);
        MetaTileEntity regular = new MetaTileEntityDataAccessHatch(ID, GTValues.MV, false);
        assertTrue(creative.usesMui2());
        assertTrue(regular.usesMui2());
        assertFalse(creative.openGUIOnRightClick());
        assertFalse(creative.hasMachineUI());
        assertTrue(regular.openGUIOnRightClick());
        assertTrue(regular.hasMachineUI());
        assertFalse(creative.hasMachineUI());
    }

    @Test
    void poweredMonitorAndOtherMui2PanelsAreAvailable() {
        MetaTileEntity clipboard = new MetaTileEntityClipboard(ID);
        MetaTileEntity screen = new MetaTileEntityMonitorScreen(ID) {
            @Override
            public boolean isMonitorPowered() {
                return true;
            }
        };
        MetaTileEntity energy = new MetaTileEntitySubstationEnergyHatch(ID, GTValues.IV, 16, false);
        MetaTileEntity controller = new MetaTileEntityCentralMonitor(ID);
        assertTrue(clipboard.usesMui2());
        assertTrue(screen.usesMui2());
        assertTrue(clipboard.hasMachineUI());
        assertTrue(screen.hasMachineUI());
        assertTrue(energy.usesMui2());
        assertTrue(energy.hasMachineUI());
        assertTrue(controller.usesMui2());
        assertTrue(controller.hasMachineUI());
    }

    @Test
    void disablingRightClickAlsoHidesAnInheritedDisplayPanel() {
        MetaTileEntity disabled = new MetaTileEntityCentralMonitor(ID) {
            @Override
            protected boolean openGUIOnRightClick() {
                return false;
            }
        };
        assertTrue(disabled.usesMui2());
        assertFalse(disabled.hasMachineUI());
    }
}
