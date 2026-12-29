package gregtech.api.metatileentity;

import gregtech.api.GTValues;
import gregtech.api.metatileentity.multiblock.MultiblockControllerBase;
import gregtech.api.mui.widget.SidePanel;
import gregtech.api.unification.material.properties.FluidPipeProperties;
import gregtech.common.metatileentities.MetaTileEntityClipboard;
import gregtech.common.metatileentities.electric.MetaTileEntityTeleporter;
import gregtech.common.metatileentities.multi.MetaTileEntityPrimitiveWaterPump;
import gregtech.common.metatileentities.multi.MetaTileEntityPumpHatch;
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

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.ResourceLocation;

import com.cleanroommc.modularui.factory.PosGuiData;
import com.cleanroommc.modularui.value.sync.ModularSyncManager;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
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
        assertTrue(part.usesMui2());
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
    void legacyFlagOverridesDoNotDisableAnInheritedPanel() {
        MetaTileEntity controller = new MetaTileEntityCentralMonitor(ID) {
            @Override
            public boolean usesMui2() {
                return false;
            }
        };
        assertFalse(controller.usesMui2());
        assertTrue(controller.hasMachineUI());
    }

    @Test
    void pumpHatchHidesAndRejectsOpenControllerWhenThePumpHasNoPanel() {
        var world = StructureGuardTestSupport.createWorld();
        EntityPlayer player = StructureGuardTestSupport.createPlayer(world, false, false, true);
        ObservedPump pump = new ObservedPump();
        MetaTileEntityHolder holder = new MetaTileEntityHolder();
        holder.setWorld(world);
        holder.setRawMetaTileEntity(pump);
        MetaTileEntity hatch = new MetaTileEntityPumpHatch(ID) {
            @Override
            public MultiblockControllerBase getController() {
                return pump;
            }
        };
        PanelSyncManager manager = serverSyncManager(player);
        SidePanel panel = new SidePanel(new PosGuiData(player, 1, 0, 0), manager);
        hatch.registerSidePanelButtons(panel);
        assertTrue(hatch.hasMachineUI());
        assertTrue(pump.isValid());
        assertFalse(pump.hasMachineUI());
        assertTrue(panel.isEmpty());
        pump.availabilityChecked = false;
        manager.callSyncedAction("open_controller");
        assertTrue(pump.availabilityChecked);
    }

    private static final class ObservedPump extends MetaTileEntityPrimitiveWaterPump {
        private boolean availabilityChecked;

        private ObservedPump() {
            super(ID);
        }

        @Override
        public boolean hasMachineUI() {
            availabilityChecked = true;
            return super.hasMachineUI();
        }
    }

    private static PanelSyncManager serverSyncManager(EntityPlayer player) {
        return new PanelSyncManager(new ModularSyncManager(false), true) {
            @Override
            public EntityPlayer getPlayer() {
                return player;
            }
        };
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
