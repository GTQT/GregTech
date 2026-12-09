package gregtech.common.mui.widget.workbench;

import gregtech.testutil.ItemHandlerTestSupport;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketBuffer;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemStackHandler;

import com.cleanroommc.modularui.screen.ModularContainer;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.value.sync.ItemSlotSH;
import com.cleanroommc.modularui.value.sync.ModularSyncManager;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.widgets.slot.SlotGroup;
import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;

class InventoryViewResizeForceSyncTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void syncHandlerForceSyncsMappedViewportSlotsOnInitResizeAndScroll() {
        AtomicReference<IItemHandlerModifiable> serverBacking = new AtomicReference<>(new ItemStackHandler(2));
        serverBacking.get().setStackInSlot(0, new ItemStack(Items.DIAMOND, 8));
        InventoryViewHandler serverView = new InventoryViewHandler(serverBacking::get, 4, 2);
        InventoryViewSyncHandler serverSync = new InventoryViewSyncHandler(serverView, 4, 2);
        List<AtomicInteger> counts = new ArrayList<>();
        ModularSyncManager msm = setupServerSync(serverView, serverSync, counts);

        msm.detectAndSendChanges(true);
        assertEquals(Arrays.asList(1, 1, 0, 0), countsOf(counts));
        counts.forEach(c -> c.set(0));
        msm.detectAndSendChanges(false);
        assertEquals(Arrays.asList(0, 0, 0, 0), countsOf(counts));

        serverBacking.set(new ItemStackHandler(6));
        serverBacking.get().setStackInSlot(0, new ItemStack(Items.DIAMOND, 8));
        msm.detectAndSendChanges(false);
        assertEquals(Arrays.asList(1, 1, 1, 1), countsOf(counts));

        counts.forEach(c -> c.set(0));
        serverView.setScrollRow(1);
        msm.detectAndSendChanges(false);
        assertEquals(Arrays.asList(1, 1, 1, 1), countsOf(counts));
    }

    @Test
    void syncViewResizesClientBackingBeforeUpdatingSlotMapping() {
        InventoryViewHandler serverView = new InventoryViewHandler(() -> new ItemStackHandler(6), 4, 2);
        InventoryViewSyncHandler serverSync = new InventoryViewSyncHandler(serverView, 4, 2);
        serverView.forceRebuild();
        AtomicReference<IItemHandlerModifiable> clientBacking = new AtomicReference<>(new ItemStackHandler(2));
        InventoryViewHandler clientView = new InventoryViewHandler(clientBacking::get, 4, 2);
        List<Integer> seenSlot3BeforeMapping = new ArrayList<>();
        InventoryViewSyncHandler clientSync = new InventoryViewSyncHandler(clientView, 4, 2, size -> {
            seenSlot3BeforeMapping.add(clientView.getBackingSlot(3));
            clientBacking.set(new ItemStackHandler(size));
        });

        PacketBuffer pkt = new PacketBuffer(Unpooled.buffer());
        serverSync.writeSyncView(pkt, 6, 3, 0, serverView.copySlotMapping());
        clientSync.readOnClient(2, pkt);
        assertEquals(Collections.singletonList(-1), seenSlot3BeforeMapping);
        assertEquals(6, clientBacking.get().getSlots());
        assertEquals(3, clientView.getBackingSlot(3));
    }

    private static ModularSyncManager setupServerSync(InventoryViewHandler view, InventoryViewSyncHandler sync,
                                                      List<AtomicInteger> counts) {
        ModularSyncManager msm = new ModularSyncManager(false);
        PanelSyncManager psm = new PanelSyncManager(msm, true);
        SlotGroup group = new SlotGroup("connected_inventory", 2, true);
        psm.registerSlotGroup(group);
        psm.syncValue("inventory_view", sync);
        for (int i = 0; i < 4; i++) {
            AtomicInteger c = new AtomicInteger();
            counts.add(c);
            psm.syncValue("slot_" + i, new ItemSlotSH(new InventoryViewSlot(view, i).slotGroup(group)) {
                @Override public void forceSyncItem() { c.incrementAndGet(); super.forceSyncItem(); }
            });
        }
        new ModularContainer().construct(ItemHandlerTestSupport.createMinimalPlayer(), msm, new UISettings(), "main", null);
        return msm;
    }

    private static List<Integer> countsOf(List<AtomicInteger> counts) {
        return Arrays.asList(counts.get(0).get(), counts.get(1).get(), counts.get(2).get(), counts.get(3).get());
    }
}
