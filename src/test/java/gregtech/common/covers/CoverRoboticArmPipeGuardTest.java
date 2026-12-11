package gregtech.common.covers;

import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
import gregtech.common.pipelike.itempipe.net.ItemNetHandler;

import net.minecraft.init.Bootstrap;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.items.ItemStackHandler;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CoverRoboticArmPipeGuardTest {

    private static Item testItem;

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
        testItem = new Item();
    }

    private static CoverRoboticArm createArm(CoverConveyor.ConveyorMode mode) {
        CoverDefinition def = new CoverDefinition(new ResourceLocation("gregtech", "test_arm_guard"),
                (d, v, s) -> null, ItemStack.EMPTY);
        CoverRoboticArm arm = new CoverRoboticArm(def, Mockito.mock(CoverableView.class), EnumFacing.NORTH, 1, 64);
        arm.setConveyorMode(mode);
        arm.setTransferMode(TransferMode.TRANSFER_EXACT);
        arm.getItemFilterContainer().setTransferSize(64);
        arm.buffer(16);
        return arm;
    }

    @Test
    void exportFromPipeSourceDoesNotClearExactBuffer() {
        CoverRoboticArm arm = createArm(CoverConveyor.ConveyorMode.EXPORT);
        ItemStackHandler dest = new ItemStackHandler(1);
        ItemNetHandler pipeSource = Mockito.mock(ItemNetHandler.class);

        assertEquals(0, arm.doTransferItems(dest, pipeSource, 64));
        assertEquals(16, arm.getBuffer());
    }

    @Test
    void importFromPipeSourceDoesNotClearExactBuffer() {
        CoverRoboticArm arm = createArm(CoverConveyor.ConveyorMode.IMPORT);
        ItemNetHandler pipeSource = Mockito.mock(ItemNetHandler.class);
        ItemStackHandler dest = new ItemStackHandler(1);

        assertEquals(0, arm.doTransferItems(pipeSource, dest, 64));
        assertEquals(16, arm.getBuffer());
    }

    @Test
    void exportIntoPipeStillRunsExactTransferFromMachineSource() {
        CoverRoboticArm arm = createArm(CoverConveyor.ConveyorMode.EXPORT);
        ItemNetHandler pipeDest = Mockito.mock(ItemNetHandler.class);
        Mockito.when(pipeDest.getSlots()).thenReturn(1);
        Mockito.when(pipeDest.getStackInSlot(0)).thenReturn(ItemStack.EMPTY);
        Mockito.when(pipeDest.getSlotLimit(0)).thenReturn(64);
        Mockito.when(pipeDest.insertItem(Mockito.anyInt(), Mockito.any(), Mockito.anyBoolean()))
                .thenReturn(ItemStack.EMPTY);
        ItemStackHandler machineSource = new ItemStackHandler(1);
        machineSource.setStackInSlot(0, new ItemStack(testItem, 64));

        assertEquals(48, arm.doTransferItems(pipeDest, machineSource, 48));
        assertEquals(0, machineSource.getStackInSlot(0).getCount());
        assertEquals(0, arm.getBuffer());
    }
}
