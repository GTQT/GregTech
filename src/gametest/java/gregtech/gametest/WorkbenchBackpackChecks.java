package gregtech.gametest;

import gregtech.common.items.MetaItems;
import gregtech.common.metatileentities.workbench.MetaTileEntityWorkbench;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.ClickType;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.play.client.CPacketClickWindow;
import net.minecraft.network.play.server.SPacketSetSlot;
import net.minecraft.network.play.server.SPacketWindowItems;

import com.cleanroommc.modularui.widgets.slot.ModularSlot;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.util.ReferenceCountUtil;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

import static gregtech.gametest.QuantumWorkbenchGameTests.BENCH;
import static gregtech.gametest.WorkbenchGameTests.withWorkbench;

final class WorkbenchBackpackChecks {

    enum Backpack {
        UNUSED, EMPTY, MERGE, FULL, SHIFT_SWAP, SWAP_BUCKET
    }

    static void checkBackpack(GTGameTestHelper test, MetaTileEntityWorkbench bench, Backpack backpack)
            throws IOException {
        var internal = bench.getInternalInventory();
        for (int i = 0; i < internal.getSlots(); i++) {
            ItemStack stack = internal.getStackInSlot(i).copy();
            if (stack.isEmpty()) stack = new ItemStack(Blocks.STONE, 64);
            else stack.setCount(2);
            internal.setStackInSlot(i, stack);
        }
        boolean swapBucket = backpack == Backpack.SWAP_BUCKET;
        boolean shift = swapBucket || backpack == Backpack.SHIFT_SWAP;
        boolean merge = shift || backpack == Backpack.MERGE;
        if (shift) internal.setStackInSlot(4, MetaItems.COIN_CHOCOLATE.getStackForm());
        withWorkbench(test, BENCH, (player, output, id, channel) -> {
            var inventory = player.inventory;
            if (backpack != Backpack.EMPTY) {
                for (int i = 0; i < 36; i++) inventory.setInventorySlotContents(i, new ItemStack(Blocks.STONE, 64));
                if (merge) inventory.setInventorySlotContents(35, new ItemStack(Items.BUCKET));
                if (shift) inventory.setInventorySlotContents(10, new ItemStack(Items.APPLE));
            }
            player.openContainer.detectAndSendChanges();
            WorkbenchGameTests.clickOutput(output, id, player.connection, shift);
            if (shift) {
                swapBeforeNextTick(player, swapBucket ? 35 : 10);
                checkSwap(test, player, channel, swapBucket);
                test.assertEquals(2, internal.getStackInSlot(4).getCount(), "Shift result");
            }
            player.openContainer.detectAndSendChanges();
            int crafts = backpack == Backpack.FULL ? 0 : 1;
            test.assertEquals(crafts, bench.getItemsCrafted(), "Craft count");
            var result = crafts == 0 || shift ? ItemStack.EMPTY : MetaItems.COIN_CHOCOLATE.getStackForm();
            test.assertTrue(ItemStack.areItemStacksEqual(result, inventory.getItemStack()), "Cursor");
            test.assertEquals(crafts + (merge ? 1 : 0), inventory.mainInventory.stream()
                    .filter(stack -> stack.getItem() == Items.BUCKET).mapToInt(ItemStack::getCount).sum(), "Buckets");
            test.assertTrue(inventory.offHandInventory.get(0).isEmpty(), "Used offhand");
            for (int slot : new int[] { 0, 1, 3 }) {
                test.assertEquals(2 - crafts, internal.getStackInSlot(slot).getCount(), "Ingredient count");
            }
        });
    }

    static int playerSlot(EntityPlayerMP player, int index) {
        return player.openContainer.inventorySlots.stream()
                .filter(slot -> slot instanceof ModularSlot m && ModularSlot.isPlayerSlot(m) &&
                        m.getSlotIndex() == index)
                .findFirst().orElseThrow(AssertionError::new).slotNumber;
    }

    private static void swapBeforeNextTick(EntityPlayerMP player, int target) throws IOException {
        var packet = new CPacketClickWindow();
        var wire = new PacketBuffer(Unpooled.buffer());
        try {
            wire.writeByte(player.openContainer.windowId).writeShort(playerSlot(player, target)).writeByte(0).writeShort(7);
            wire.writeEnumValue(ClickType.SWAP);
            wire.writeItemStack(ItemStack.EMPTY);
            packet.readPacketData(wire);
        } finally {
            wire.release();
        }
        player.connection.processClickWindow(packet);
    }

    private static void checkSwap(GTGameTestHelper test, EntityPlayerMP player, EmbeddedChannel channel,
                                  boolean swapBucket) throws IOException {
        var buckets = new ItemStack(Items.BUCKET, 2);
        var hotbar = swapBucket ? buckets : new ItemStack(Items.APPLE);
        var last = swapBucket ? new ItemStack(Blocks.STONE, 64) : buckets;
        test.assertTrue(ItemStack.areItemStacksEqual(hotbar, player.inventory.getStackInSlot(0)), "Server hotbar");
        test.assertTrue(ItemStack.areItemStacksEqual(last, player.inventory.getStackInSlot(35)), "Server last slot");
        var updates = lastSlotUpdates(channel, player.openContainer.windowId);
        test.assertTrue(ItemStack.areItemStacksEqual(hotbar, updates.getOrDefault(playerSlot(player, 0), ItemStack.EMPTY)),
                "Stale hotbar after swap");
        test.assertTrue(ItemStack.areItemStacksEqual(last, updates.getOrDefault(playerSlot(player, 35), ItemStack.EMPTY)),
                "Stale last slot after swap");
    }

    static Map<Integer, ItemStack> lastSlotUpdates(EmbeddedChannel channel, int window) throws IOException {
        return lastSlotUpdates(channel, window, false);
    }

    static Map<Integer, ItemStack> lastSlotUpdates(EmbeddedChannel channel, int window, boolean targeted)
            throws IOException {
        Map<Integer, ItemStack> updates = new HashMap<>();
        Object message;
        while ((message = channel.readOutbound()) != null) {
            try {
                if (targeted && message instanceof SPacketWindowItems) {
                    throw new AssertionError("Unexpected full-window sync for an internal quick move");
                }
                if (!(message instanceof SPacketSetSlot update)) continue;
                var wire = new PacketBuffer(Unpooled.buffer());
                try {
                    update.writePacketData(wire);
                    if (wire.readUnsignedByte() == window) updates.put((int) wire.readShort(), wire.readItemStack());
                } finally {
                    wire.release();
                }
            } finally {
                ReferenceCountUtil.release(message);
            }
        }
        return updates;
    }
}
