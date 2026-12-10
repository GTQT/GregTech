package gregtech.common.mui.widget.workbench;

import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.testutil.ItemHandlerTestSupport;

import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.init.Items;
import net.minecraft.inventory.ClickType;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.SPacketSetSlot;
import net.minecraft.network.play.server.SPacketWindowItems;
import net.minecraft.world.World;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.items.wrapper.PlayerMainInvWrapper;

import com.cleanroommc.modularui.core.mixins.early.minecraft.ContainerAccessor;
import com.cleanroommc.modularui.screen.ModularContainer;
import com.cleanroommc.modularui.widgets.slot.ModularSlot;
import com.cleanroommc.modularui.widgets.slot.SlotGroup;
import com.mojang.authlib.GameProfile;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

final class WorkbenchTestHarness {

    private WorkbenchTestHarness() {}

    static InventoryViewSlot viewSlot(IItemHandler handler) {
        return new InventoryViewSlot(new InventoryViewHandler(() -> new ItemHandlerList(handler), 1, 1), 0);
    }

    static WorkbenchContainer createContainer(EntityPlayer player, InventoryViewSlot viewSlot,
                                              ModularSlot... extraSlots) {
        return new TestWorkbenchContainer(player, null, viewSlot, extraSlots);
    }

    static WorkbenchContainer createContainer(EntityPlayer player, @Nullable List<Packet<?>> packets,
                                              InventoryViewSlot viewSlot, ModularSlot... extraSlots) {
        return new TestWorkbenchContainer(player, packets, viewSlot, extraSlots);
    }

    static ModularContainer clientMirror(EntityPlayer player, int diamondCount) {
        ItemStackHandler dummy = new ItemStackHandler(1);
        dummy.setStackInSlot(0, new ItemStack(Items.DIAMOND, Math.min(64, diamondCount)));
        return new TestWorkbenchContainer(player, null, viewSlot(dummy));
    }

    static EntityPlayer createPlayer(boolean remote) {
        EntityPlayer base = ItemHandlerTestSupport.createMinimalPlayer();
        if (!remote) {
            return base;
        }
        World remoteWorld = new World(null, base.world.getWorldInfo(), base.world.provider, base.world.profiler, true) {
            @Override protected IChunkProvider createChunkProvider() { return null; }
            @Override protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) { return false; }
        };
        return new EntityPlayer(remoteWorld, new GameProfile(UUID.randomUUID(), "remote")) {
            @Override public boolean isSpectator() { return false; }
            @Override public boolean isCreative() { return false; }
            @Override public EntityItem dropItem(@NotNull ItemStack stack, boolean unused) { return null; }
        };
    }

    static void applyPackets(ModularContainer client, InventoryPlayer inv, List<Packet<?>> packets) {
        for (Packet<?> pkt : packets) {
            if (pkt instanceof SPacketSetSlot s) {
                if (s.getWindowId() == -1) inv.setItemStack(s.getStack().copy());
                else if (s.getWindowId() == -2) inv.setInventorySlotContents(s.getSlot(), s.getStack().copy());
                else client.putStackInSlot(s.getSlot(), s.getStack().copy());
            } else if (pkt instanceof SPacketWindowItems w) {
                client.setAll(w.getItemStacks());
            }
        }
    }

    static void assertTargetedSetSlots(List<Packet<?>> packets, Integer... expectedSlots) {
        List<Integer> actual = new ArrayList<>(packets.size());
        for (Packet<?> pkt : packets) {
            if (pkt instanceof SPacketWindowItems) {
                throw new AssertionError("Unexpected SPacketWindowItems in " + packets);
            }
            actual.add(((SPacketSetSlot) pkt).getSlot());
        }
        List<Integer> expected = Arrays.asList(expectedSlots);
        if (!actual.equals(expected)) {
            throw new AssertionError("Expected SPacketSetSlot slots " + expected + " but got " + actual);
        }
    }

    private static final class TestWorkbenchContainer extends WorkbenchContainer implements ContainerAccessor {

        private final EntityPlayer packetOwner;
        private final @Nullable List<Packet<?>> packets;
        private final List<ModularSlot> shiftSlots = new ArrayList<>();
        private int dragEvent;

        TestWorkbenchContainer(EntityPlayer player, @Nullable List<Packet<?>> packets,
                               InventoryViewSlot viewSlot, ModularSlot... extraSlots) {
            this.packetOwner = player;
            this.packets = packets;
            SlotGroup viewGroup = new SlotGroup("connected_inventory", 1, 100, true);
            SlotGroup playerGroup = new SlotGroup("player_inventory", 9, 0, true);
            addSlotAndTrack(viewSlot.slotGroup(viewGroup));
            for (ModularSlot extra : extraSlots) addSlotAndTrack(extra.slotGroup(viewGroup));
            PlayerMainInvWrapper inv = new PlayerMainInvWrapper(player.inventory);
            for (int i = 0; i < 36; i++) addSlotAndTrack(new ModularSlot(inv, i).slotGroup(playerGroup));
        }

        private void addSlotAndTrack(ModularSlot s) { addSlotToContainer(s); shiftSlots.add(s); }
        @Override public int getDragEvent() { return dragEvent; }
        @Override protected void resetDrag() { super.resetDrag(); dragEvent = 0; }
        @Override protected Slot findPlayerSlot(EntityPlayer player, int index) { return findExternalPlayerSlot(player, index); }
        @Override public List<ModularSlot> getShiftClickSlots() { return shiftSlots; }

        private boolean capturesFor(@Nullable EntityPlayer player) {
            return packets != null && player == packetOwner && player != null
                    && player.world != null && !player.world.isRemote;
        }

        @Override
        boolean canSendSyncPackets(@Nullable EntityPlayer player) {
            return capturesFor(player) || super.canSendSyncPackets(player);
        }

        @Override
        void sendSlotPacket(@NotNull EntityPlayer player, int windowId, int slotId, @NotNull ItemStack stack) {
            if (capturesFor(player)) {
                packets.add(new SPacketSetSlot(windowId, slotId, stack));
                return;
            }
            super.sendSlotPacket(player, windowId, slotId, stack);
        }

        @Override
        void sendAllContentsPacket(@NotNull EntityPlayer player) {
            if (capturesFor(player)) {
                packets.add(new SPacketWindowItems(this.windowId, this.getInventory()));
                packets.add(new SPacketSetSlot(-1, -1, player.inventory.getItemStack()));
                return;
            }
            super.sendAllContentsPacket(player);
        }

        @Override
        ItemStack delegateSlotClick(int slotId, int dragType, @NotNull ClickType clickTypeIn,
                                    @NotNull EntityPlayer player) {
            if (clickTypeIn == ClickType.QUICK_MOVE && (dragType == 0 || dragType == 1)
                    && this.acc().getDragEvent() == 0 && slotId >= 0) {
                Slot slot = getSlot(slotId);
                if (!slot.canTakeStack(player)) {
                    return ItemStack.EMPTY;
                }
                ItemStack moved = handleQuickMove(player, slotId, slot);
                detectAndSendChanges();
                return moved;
            }
            return super.delegateSlotClick(slotId, dragType, clickTypeIn, player);
        }

        @Override
        public @NotNull ItemStack slotClick(int id, int drag, @NotNull ClickType type, @NotNull EntityPlayer p) {
            if (type == ClickType.QUICK_CRAFT && Container.getDragEvent(drag) == 0 && !p.inventory.getItemStack().isEmpty()) {
                dragEvent = 1;
            }
            return super.slotClick(id, drag, type, p);
        }
    }
}
