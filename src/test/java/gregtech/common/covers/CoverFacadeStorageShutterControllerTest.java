package gregtech.common.covers;

import gregtech.api.capability.GregtechDataCodes;
import gregtech.api.capability.GregtechTileCapabilities;
import gregtech.api.capability.IControllable;
import gregtech.api.cover.Cover;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
import gregtech.common.items.behaviors.FacadeItem;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.QueuedUnloadTestWorld;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.capabilities.Capability;

import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.io.IOException;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(HeadlessMteTestExtension.class)
class CoverFacadeStorageShutterControllerTest {

    private static final CoverDefinition FACADE_DEF = new CoverDefinition(
            new ResourceLocation("gregtech", "test_facade_m"), CoverFacade::new, new ItemStack(Items.PAPER));
    private static final CoverDefinition STORAGE_DEF = new CoverDefinition(
            new ResourceLocation("gregtech", "test_storage_m"),
            (d, v, s) -> new CoverStorage(d, v, s, 9), ItemStack.EMPTY);
    private static final CoverDefinition SHUTTER_DEF = new CoverDefinition(
            new ResourceLocation("gregtech", "test_shutter_m"), CoverShutter::new, ItemStack.EMPTY);
    private static final CoverDefinition CTRL_DEF = new CoverDefinition(
            new ResourceLocation("gregtech", "test_ctrl_m"), CoverMachineController::new, ItemStack.EMPTY);
    private static Capability<IControllable> prevCtrlCap;

    @BeforeAll
    @SuppressWarnings("unchecked")
    static void initCap() {
        prevCtrlCap = GregtechTileCapabilities.CAPABILITY_CONTROLLABLE;
        GregtechTileCapabilities.CAPABILITY_CONTROLLABLE = mock(Capability.class, CALLS_REAL_METHODS);
    }

    @AfterAll
    static void restoreCap() {
        GregtechTileCapabilities.CAPABILITY_CONTROLLABLE = prevCtrlCap;
    }

    @Test
    void facadeOnAttachmentAppliesItemAndSetFacadeWritesCustomData() throws IOException {
        CoverableView view = mock(CoverableView.class);
        when(view.getWorld()).thenReturn(new QueuedUnloadTestWorld(false));
        PacketBuffer captured = new PacketBuffer(Unpooled.buffer());
        CoverFacade facade = new CoverFacade(FACADE_DEF, view, EnumFacing.NORTH);
        doAnswer(inv -> {
            Consumer<PacketBuffer> writer = inv.getArgument(2);
            writer.accept(captured);
            return null;
        }).when(view).writeCoverData(eq(facade), eq(GregtechDataCodes.UPDATE_FACADE_STACK), any());

        ItemStack carrier = new ItemStack(Items.PAPER);
        FacadeItem.setFacadeStack(carrier, new ItemStack(Blocks.DIRT));
        facade.onAttachment(view, EnumFacing.NORTH, null, carrier);

        assertEquals(Blocks.DIRT.getDefaultState(), facade.getVisualState());
        verify(view).writeCoverData(eq(facade), eq(GregtechDataCodes.UPDATE_FACADE_STACK), any());
        assertEquals(Item.getItemFromBlock(Blocks.DIRT), captured.readItemStack().getItem());
        captured.release();
    }

    @Test
    void storageMismatchedSizeKeepsSlotZeroAndEightWithoutOverwriting() {
        CoverableView view = mock(CoverableView.class);
        when(view.getWorld()).thenReturn(new QueuedUnloadTestWorld(false));
        NBTTagList items = new NBTTagList();
        items.appendTag(slotEntry(Items.DIAMOND, 2, 0));
        items.appendTag(slotEntry(Items.STICK, 4, 8));
        items.appendTag(slotEntry(Items.COAL, 3, -1));
        items.appendTag(slotEntry(Items.GOLD_INGOT, 5, 9));
        NBTTagCompound storageTag = new NBTTagCompound();
        storageTag.setInteger("Size", 18);
        storageTag.setTag("Items", items);
        NBTTagCompound root = new NBTTagCompound();
        root.setTag("Storage", storageTag);

        CoverStorage storage = new CoverStorage(STORAGE_DEF, view, EnumFacing.WEST, 9);
        storage.readFromNBT(root);
        assertEquals(2, storage.getStorageHandler().getStackInSlot(0).getCount());
        assertEquals(4, storage.getStorageHandler().getStackInSlot(8).getCount());
    }

    @Test
    void storageMatchingSizeDeserializesIntoFreshCover() {
        CoverableView view = mock(CoverableView.class);
        when(view.getWorld()).thenReturn(new QueuedUnloadTestWorld(false));
        CoverStorage src = new CoverStorage(STORAGE_DEF, view, EnumFacing.EAST, 9);
        src.getStorageHandler().setStackInSlot(3, new ItemStack(Items.IRON_INGOT, 7));
        NBTTagCompound tag = new NBTTagCompound();
        src.writeToNBT(tag);

        CoverStorage fresh = new CoverStorage(STORAGE_DEF, view, EnumFacing.EAST, 9);
        fresh.readFromNBT(tag);
        assertEquals(Items.IRON_INGOT, fresh.getStorageHandler().getStackInSlot(3).getItem());
        assertEquals(7, fresh.getStorageHandler().getStackInSlot(3).getCount());
    }

    @Test
    void shutterWriteToNbtPersistsWorkingAllowedTrue() {
        CoverShutter shutter = new CoverShutter(SHUTTER_DEF, mock(CoverableView.class), EnumFacing.NORTH);
        NBTTagCompound tag = new NBTTagCompound();
        shutter.writeToNBT(tag);
        assertTrue(tag.hasKey("WorkingAllowed"));
        assertTrue(tag.getBoolean("WorkingAllowed"));
    }

    @Test
    void controllerSetModeResetsPreviousControllableAndReadNbtUpdatesStatus() {
        CoverableView view = mock(CoverableView.class);
        when(view.getInputRedstoneSignal(EnumFacing.NORTH, true)).thenReturn(15);
        IControllable machine = mock(IControllable.class);
        IControllable coverCtrl = mock(IControllable.class);
        Cover upCover = mock(Cover.class);
        when(upCover.getCapability(GregtechTileCapabilities.CAPABILITY_CONTROLLABLE, null)).thenReturn(coverCtrl);
        when(view.getCoverAtSide(EnumFacing.UP)).thenReturn(upCover);
        when(view.getCapability(GregtechTileCapabilities.CAPABILITY_CONTROLLABLE, EnumFacing.NORTH))
                .thenReturn(machine);

        CoverMachineController ctrl = new CoverMachineController(CTRL_DEF, view, EnumFacing.NORTH);
        ctrl.setControllerMode(CoverMachineController.ControllerMode.COVER_UP);
        verify(coverCtrl).setWorkingEnabled(false);
        ctrl.setControllerMode(CoverMachineController.ControllerMode.MACHINE);
        verify(coverCtrl).setWorkingEnabled(true);

        NBTTagCompound tag = new NBTTagCompound();
        tag.setBoolean("Inverted", false);
        tag.setInteger("ControllerMode", CoverMachineController.ControllerMode.COVER_UP.ordinal());
        CoverMachineController loaded = new CoverMachineController(CTRL_DEF, view, EnumFacing.NORTH);
        loaded.readFromNBT(tag);
        verify(coverCtrl, times(2)).setWorkingEnabled(false);
    }

    private static NBTTagCompound slotEntry(Item item, int count, int slot) {
        NBTTagCompound tag = new ItemStack(item, count).writeToNBT(new NBTTagCompound());
        tag.setInteger("Slot", slot);
        return tag;
    }
}
