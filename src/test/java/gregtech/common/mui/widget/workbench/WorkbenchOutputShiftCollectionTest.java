package gregtech.common.mui.widget.workbench;

import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.common.metatileentities.workbench.CraftingRecipeLogic;
import gregtech.common.metatileentities.workbench.CraftingRecipeMemory;
import gregtech.common.metatileentities.workbench.IWorkbenchHolder;
import gregtech.testutil.ItemHandlerTestSupport;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketBuffer;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.items.wrapper.PlayerMainInvWrapper;

import com.cleanroommc.modularui.utils.MouseData;
import com.cleanroommc.modularui.value.sync.IntSyncValue;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.widgets.slot.ModularSlot;
import com.cleanroommc.modularui.widgets.slot.PlayerSlotGroup;
import com.cleanroommc.modularui.widgets.slot.SlotGroup;
import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Arrays;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkbenchOutputShiftCollectionTest {

    private static final int MOUSE_CLICK = 2;

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void defersSlotGroupCollectionUntilFirstTransferAndPreservesPriorityOrder() {
        EntityPlayer player = ItemHandlerTestSupport.createMinimalPlayer();
        ItemStackHandler internal = new ItemStackHandler(1);
        internal.setStackInSlot(0, new ItemStack(Blocks.STONE, 64));
        ItemStackHandler connected = new ItemStackHandler(1);

        SlotGroup internalGroup = new SlotGroup("internal_slots", 1, -100, true);
        new ModularSlot(internal, 0).slotGroup(internalGroup);
        SlotGroup connectedGroup = new SlotGroup("connected_inventory", 1, 100, true);
        new ModularSlot(connected, 0).slotGroup(connectedGroup);
        PlayerSlotGroup playerGroup = new PlayerSlotGroup(PlayerSlotGroup.NAME);

        PanelSyncManager sync = Mockito.mock(PanelSyncManager.class);
        Mockito.when(sync.getPlayer()).thenReturn(player);
        Mockito.when(sync.getSlotGroups()).thenReturn(Arrays.asList(connectedGroup, playerGroup, internalGroup));

        CraftingOutputSlot.CraftingSlotSH sh = createHandler(internal, sync);
        PlayerMainInvWrapper playerWrapper = new PlayerMainInvWrapper(player.inventory);
        for (int i = 0; i < 36; i++) {
            new ModularSlot(playerWrapper, i).slotGroup(playerGroup);
        }

        assertTrue(sh.quickTransfer(new ItemStack(Items.STICK, 4), false));
        assertEquals(4, player.inventory.getStackInSlot(0).getCount());
        assertTrue(connected.getStackInSlot(0).isEmpty());
    }

    @Test
    void failedRefreshDoesNotLatchAndEmptyCollectionLatchesOnFirstValidClick() {
        EntityPlayer player = ItemHandlerTestSupport.createMinimalPlayer();
        ItemStackHandler internal = new ItemStackHandler(1);
        AtomicBoolean refreshOk = new AtomicBoolean(false);
        AtomicInteger slotGroupReads = new AtomicInteger();

        IWorkbenchHolder holder = mockHolder(internal, refreshOk);
        PanelSyncManager sync = Mockito.mock(PanelSyncManager.class);
        Mockito.when(sync.getPlayer()).thenReturn(player);
        Mockito.when(sync.getSlotGroups()).thenAnswer(inv -> {
            slotGroupReads.incrementAndGet();
            return Collections.emptyList();
        });

        CraftingOutputSlot.CraftingSlotSH sh = new CraftingOutputSlot.CraftingSlotSH(
                new IntSyncValue(() -> 0, v -> {}), holder);
        sh.init("output", sync);
        assertEquals(0, slotGroupReads.get());

        sendClick(sh, true);
        assertEquals(0, slotGroupReads.get());

        refreshOk.set(true);
        sendClick(sh, true);
        assertEquals(1, slotGroupReads.get());

        sendClick(sh, true);
        assertEquals(1, slotGroupReads.get());
        assertFalse(sh.quickTransfer(new ItemStack(Items.STICK, 1), true));
        assertEquals(1, slotGroupReads.get());
    }

    @Test
    void repeatedClicksDoNotDuplicateShiftSlotsOrRequerySlotGroups() {
        EntityPlayer player = ItemHandlerTestSupport.createMinimalPlayer();
        ItemStackHandler internal = new ItemStackHandler(1);
        AtomicBoolean refreshOk = new AtomicBoolean(true);
        AtomicInteger slotGroupReads = new AtomicInteger();

        PlayerSlotGroup playerGroup = new PlayerSlotGroup(PlayerSlotGroup.NAME);
        IWorkbenchHolder holder = mockHolder(internal, refreshOk);
        PanelSyncManager sync = Mockito.mock(PanelSyncManager.class);
        Mockito.when(sync.getPlayer()).thenReturn(player);
        Mockito.when(sync.getSlotGroups()).thenAnswer(inv -> {
            slotGroupReads.incrementAndGet();
            return Collections.singletonList(playerGroup);
        });

        CraftingOutputSlot.CraftingSlotSH sh = new CraftingOutputSlot.CraftingSlotSH(
                new IntSyncValue(() -> 0, v -> {}), holder);
        sh.init("output", sync);
        PlayerMainInvWrapper wrapper = new PlayerMainInvWrapper(player.inventory);
        for (int i = 0; i < 36; i++) {
            new ModularSlot(wrapper, i).slotGroup(playerGroup);
        }

        sendClick(sh, true);
        sendClick(sh, true);
        assertEquals(1, slotGroupReads.get());
        assertTrue(sh.quickTransfer(new ItemStack(Items.STICK, 2), false));
        assertTrue(sh.quickTransfer(new ItemStack(Items.STICK, 2), false));
        assertEquals(4, player.inventory.getStackInSlot(0).getCount());
        assertEquals(1, slotGroupReads.get());
    }

    private static CraftingOutputSlot.CraftingSlotSH createHandler(ItemStackHandler internal, PanelSyncManager sync) {
        IWorkbenchHolder holder = mockHolder(internal, new AtomicBoolean(true));
        CraftingOutputSlot.CraftingSlotSH sh = new CraftingOutputSlot.CraftingSlotSH(
                new IntSyncValue(() -> 0, v -> {}), holder);
        sh.init("output", sync);
        return sh;
    }

    private static IWorkbenchHolder mockHolder(ItemStackHandler internal, AtomicBoolean refreshOk) {
        IWorkbenchHolder holder = Mockito.mock(IWorkbenchHolder.class);
        ItemStackHandler grid = new ItemStackHandler(9);
        ItemHandlerList available = new ItemHandlerList(Collections.singletonList(internal));
        CraftingRecipeLogic logic = new CraftingRecipeLogic(null, available, grid);
        CraftingRecipeMemory memory = new CraftingRecipeMemory(1, grid);
        Mockito.when(holder.getCraftingRecipeLogic()).thenReturn(logic);
        Mockito.when(holder.getRecipeMemory()).thenReturn(memory);
        Mockito.when(holder.getCraftingGrid()).thenReturn(grid);
        Mockito.when(holder.getAvailableHandlers()).thenReturn(available);
        Mockito.when(holder.refreshConnectedInventoryForClick()).thenAnswer(inv -> refreshOk.get());
        return holder;
    }

    private static void sendClick(CraftingOutputSlot.CraftingSlotSH sh, boolean shift) {
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        try {
            new MouseData(Side.CLIENT, 0, shift, false, false).writeToPacket(buf);
            sh.readOnServer(MOUSE_CLICK, buf);
        } finally {
            buf.release();
        }
    }
}
