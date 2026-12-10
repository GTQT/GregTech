package gregtech.common.mui.widget.workbench;

import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.testutil.ItemHandlerTestSupport;

import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.entity.player.PlayerCapabilities;
import net.minecraft.init.Items;
import net.minecraft.inventory.ClickType;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.network.EnumPacketDirection;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.SPacketSetSlot;
import net.minecraft.network.play.server.SPacketWindowItems;
import net.minecraft.world.World;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.items.wrapper.PlayerMainInvWrapper;

import com.cleanroommc.modularui.ModularUI;
import com.cleanroommc.modularui.core.mixins.early.minecraft.ContainerAccessor;
import com.cleanroommc.modularui.screen.ModularContainer;
import com.cleanroommc.modularui.widgets.slot.ModularSlot;
import com.cleanroommc.modularui.widgets.slot.SlotGroup;
import org.jetbrains.annotations.NotNull;
import sun.misc.Unsafe;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

final class WorkbenchTestHarness {

    private WorkbenchTestHarness() {}

    static boolean[] disableNeaModCheck() {
        try {
            Field initF = ModularUI.Mods.class.getDeclaredField("initialized");
            Field loadedF = ModularUI.Mods.class.getDeclaredField("loaded");
            initF.setAccessible(true);
            loadedF.setAccessible(true);
            boolean[] prev = { initF.getBoolean(ModularUI.Mods.NEA), loadedF.getBoolean(ModularUI.Mods.NEA) };
            initF.setBoolean(ModularUI.Mods.NEA, true);
            loadedF.setBoolean(ModularUI.Mods.NEA, false);
            return prev;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    static void restoreNeaModCheck(boolean[] prev) {
        try {
            Field initF = ModularUI.Mods.class.getDeclaredField("initialized");
            Field loadedF = ModularUI.Mods.class.getDeclaredField("loaded");
            initF.setAccessible(true);
            loadedF.setAccessible(true);
            initF.setBoolean(ModularUI.Mods.NEA, prev[0]);
            loadedF.setBoolean(ModularUI.Mods.NEA, prev[1]);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    static InventoryViewSlot viewSlot(IItemHandler handler) {
        return new InventoryViewSlot(new InventoryViewHandler(() -> new ItemHandlerList(handler), 1, 1), 0);
    }

    static WorkbenchContainer createContainer(EntityPlayer player, InventoryViewSlot viewSlot,
                                            ModularSlot... extraSlots) {
        return new TestWorkbenchContainer(player, viewSlot, extraSlots);
    }

    static ModularContainer clientMirror(EntityPlayer player, int diamondCount) {
        ItemStackHandler dummy = new ItemStackHandler(1);
        dummy.setStackInSlot(0, new ItemStack(Items.DIAMOND, Math.min(64, diamondCount)));
        return new TestWorkbenchContainer(player, viewSlot(dummy));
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

    static EntityPlayerMP createServerPlayer(List<Packet<?>> packets, boolean remote) {
        RecordingPlayerMP mp = allocatePlayerMP();
        if (remote) {
            EntityPlayer base = ItemHandlerTestSupport.createMinimalPlayer();
            mp.world = new World(null, base.world.getWorldInfo(), base.world.provider, base.world.profiler, true) {
                @Override protected IChunkProvider createChunkProvider() { return null; }
                @Override protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) { return false; }
            };
        }
        mp.inventory = new InventoryPlayer(mp);
        mp.capabilities = new PlayerCapabilities();
        if (packets != null) {
            mp.connection = new NetHandlerPlayServer(null, new NetworkManager(EnumPacketDirection.SERVERBOUND), mp) {
                @Override public void sendPacket(@NotNull Packet<?> packetIn) { packets.add(packetIn); }
            };
        }
        return mp;
    }

    private static RecordingPlayerMP allocatePlayerMP() {
        try {
            Field f = Unsafe.class.getDeclaredField("theUnsafe");
            f.setAccessible(true);
            return (RecordingPlayerMP) ((Unsafe) f.get(null)).allocateInstance(RecordingPlayerMP.class);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static final class RecordingPlayerMP extends EntityPlayerMP {
        private RecordingPlayerMP() { super(null, null, null, null); }
        @Override public boolean isSpectator() { return false; }
        @Override public boolean isCreative() { return false; }
        @Override public EntityItem dropItem(@NotNull ItemStack stack, boolean unused) { return null; }
    }

    private static final class TestWorkbenchContainer extends WorkbenchContainer implements ContainerAccessor {
        private final List<ModularSlot> shiftSlots = new ArrayList<>();
        private int dragEvent;

        TestWorkbenchContainer(EntityPlayer player, InventoryViewSlot viewSlot, ModularSlot... extraSlots) {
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

        @Override
        public @NotNull ItemStack slotClick(int id, int drag, @NotNull ClickType type, @NotNull EntityPlayer p) {
            if (type == ClickType.QUICK_CRAFT && Container.getDragEvent(drag) == 0 && !p.inventory.getItemStack().isEmpty()) {
                dragEvent = 1;
            }
            return super.slotClick(id, drag, type, p);
        }
    }
}
