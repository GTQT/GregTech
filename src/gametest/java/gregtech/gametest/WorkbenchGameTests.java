package gregtech.gametest;

import gregtech.api.mui.factory.MetaTileEntityGuiFactory;
import gregtech.common.metatileentities.MetaTileEntities;
import gregtech.common.metatileentities.workbench.MetaTileEntityWorkbench;
import gregtech.common.mui.widget.workbench.CraftingOutputSlot;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.network.EnumConnectionState;
import net.minecraft.network.EnumPacketDirection;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.PacketBuffer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.PlayerInteractionManager;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.common.network.handshake.NetworkDispatcher;
import net.minecraftforge.fml.common.network.internal.FMLProxyPacket;
import net.minecraftforge.fml.relauncher.Side;

import com.cleanroommc.modularui.api.IGuiHolder;
import com.cleanroommc.modularui.api.widget.IWidget;
import com.cleanroommc.modularui.factory.AbstractUIFactory;
import com.cleanroommc.modularui.factory.GuiManager;
import com.cleanroommc.modularui.factory.PosGuiData;
import com.cleanroommc.modularui.network.packets.PacketSyncHandler;
import com.cleanroommc.modularui.screen.ModularContainer;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.utils.MouseData;
import com.cleanroommc.modularui.value.sync.CursorSlotSyncHandler;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.value.sync.SyncHandler;
import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.util.ReferenceCountUtil;

import java.io.IOException;
import java.util.UUID;
import java.util.function.Supplier;

public final class WorkbenchGameTests {

    // Forge's shared codec uses the last of ModularUI 3.1.5's two registrations for encoding.
    private static final int OPEN_GUI_PACKET = 3;
    private static final int WIDGET_UPDATE_PACKET = 11;

    @GTGameTest(batch = "world")
    public static void workbenchCraftsFromChestAndSynchronizesCursor(GTGameTestHelper test) throws IOException {
        BlockPos benchPos = new BlockPos(8, 0, 8);
        BlockPos chestPos = benchPos.east();
        test.setBlock(chestPos, Blocks.CHEST.getDefaultState());
        TileEntityChest chest = (TileEntityChest) test.tile(chestPos);
        test.insertItem(chestPos, EnumFacing.WEST, 0, new ItemStack(Blocks.PLANKS, 2));
        MetaTileEntityWorkbench bench = test.placeMTE(benchPos, MetaTileEntities.WORKBENCH, EnumFacing.NORTH);
        checkStickCraft(test, benchPos, bench, () -> chest.getStackInSlot(0));
        test.succeedWhen(() -> true);
    }

    static void checkStickCraft(GTGameTestHelper test, BlockPos benchPos, MetaTileEntityWorkbench bench,
                                Supplier<ItemStack> planks) throws IOException {
        bench.getCraftingGrid().setStackInSlot(0, new ItemStack(Blocks.PLANKS));
        bench.getCraftingGrid().setStackInSlot(3, new ItemStack(Blocks.PLANKS));

        withWorkbench(test, benchPos, (player, output, networkId, channel) -> {
            ItemStack expected = output.getIngredient().copy();
            test.assertEquals(Items.STICK, expected.getItem(), "The stick recipe is missing");
            PanelSyncManager panel = ((ModularContainer) player.openContainer).getSyncManager().getMainPSM();
            SyncHandler cursorSync = panel.findSyncHandlerNullable(PanelSyncManager.makeSyncKey("cursor_slot", 255255), 0);
            test.assertTrue(cursorSync instanceof CursorSlotSyncHandler, "The workbench cursor is not synchronized");

            player.inventory.setItemStack(new ItemStack(Items.APPLE));
            clickOutput(output, networkId, player.connection);
            test.assertEquals(2, planks.get().getCount(), "Blocked cursor consumed the chest ingredients");
            test.assertEquals(Items.APPLE, player.inventory.getItemStack().getItem(), "Blocked cursor was overwritten");

            player.inventory.setItemStack(ItemStack.EMPTY);
            clickOutput(output, networkId, player.connection);
            test.assertTrue(planks.get().isEmpty(), "Crafting did not consume both chest ingredients");
            test.assertEquals(expected.getCount(), bench.getItemsCrafted(), "The workbench did not count the craft");
            ItemStack cursor = player.inventory.getItemStack();
            test.assertTrue(ItemStack.areItemStacksEqual(expected, cursor), "Wrong result on the server cursor");
            test.assertTrue(ItemStack.areItemStacksEqual(cursor, readCursorUpdate(channel, networkId, cursorSync.getKey())),
                    "Server did not send its cursor stack to the client");
        });
    }

    @FunctionalInterface
    interface WorkbenchAction {
        void run(EntityPlayerMP player, CraftingOutputSlot output, int networkId, EmbeddedChannel channel)
                throws IOException;
    }

    static void withWorkbench(GTGameTestHelper test, BlockPos benchPos, WorkbenchAction action) throws IOException {
        MinecraftServer server = test.world().getMinecraftServer();
        EntityPlayerMP player = new EntityPlayerMP(server, test.world(), new GameProfile(
                UUID.fromString("6d4c858e-d03b-405a-be17-14df69047fec"), "GTGameTest"),
                new PlayerInteractionManager(test.world()));
        BlockPos position = test.absolute(benchPos);
        player.setPosition(position.getX() + 0.5, position.getY(), position.getZ() + 0.5);
        NetworkManager network = new NetworkManager(EnumPacketDirection.SERVERBOUND);
        EmbeddedChannel channel = new EmbeddedChannel(network);
        try {
            network.setConnectionState(EnumConnectionState.PLAY);
            NetworkDispatcher.allocAndSet(network, server.getPlayerList());
            new NetHandlerPlayServer(server, network, player);

            CapturingFactory factory = new CapturingFactory();
            GuiManager.open(factory, new PosGuiData(player, position), player);
            test.assertTrue(player.openContainer instanceof ModularContainer, "The workbench container did not open");
            test.assertTrue(factory.output != null, "The real workbench UI has no crafting output slot");
            action.run(player, factory.output, readNetworkId(test, channel, player.openContainer.windowId), channel);
        } finally {
            player.closeContainer();
            channel.finishAndReleaseAll();
        }
    }

    static void clickOutput(CraftingOutputSlot output, int networkId, NetHandlerPlayServer connection) {
        clickOutput(output, networkId, connection, false);
    }

    static void clickOutput(CraftingOutputSlot output, int networkId, NetHandlerPlayServer connection, boolean shift) {
        PacketBuffer payload = new PacketBuffer(Unpooled.buffer());
        try {
            payload.writeVarInt(2); // CraftingOutputSlot's mouse-click message discriminator.
            new MouseData(Side.CLIENT, 0, shift, false, false).writeToPacket(payload);
            SyncHandler sync = output.getSyncHandler();
            new PacketSyncHandler(networkId, sync.getSyncManager().getPanelName(), sync.getKey(), false, payload)
                    .executeServer(connection);
        } finally {
            payload.release();
        }
    }

    private static int readNetworkId(GTGameTestHelper test, EmbeddedChannel channel, int windowId) {
        PacketBuffer payload = nextPacket(channel, OPEN_GUI_PACKET);
        test.assertTrue(payload != null, "The server did not send ModularUI's open packet");
        try {
            test.assertEquals(windowId, payload.readVarInt(), "Incorrect open packet window ID");
            return payload.readVarInt();
        } finally {
            payload.release();
        }
    }

    private static ItemStack readCursorUpdate(EmbeddedChannel channel, int networkId, String cursorKey)
                                              throws IOException {
        PacketBuffer update = readUpdate(channel, networkId, cursorKey, 0);
        if (update == null) return ItemStack.EMPTY;
        try {
            return update.readItemStack();
        } finally {
            update.release();
        }
    }

    static PacketBuffer readUpdate(EmbeddedChannel channel, int networkId, String key, int type) throws IOException {
        PacketBuffer payload;
        while ((payload = nextPacket(channel, WIDGET_UPDATE_PACKET)) != null) {
            try {
                PacketSyncHandler packet = new PacketSyncHandler();
                packet.read(payload);
                try {
                    if (packet.networkId == networkId && !packet.action && key.equals(packet.key) &&
                            packet.packet.readVarInt() == type) {
                        return new PacketBuffer(packet.packet.copy());
                    }
                } finally {
                    packet.packet.release();
                }
            } finally {
                payload.release();
            }
        }
        return null;
    }

    private static PacketBuffer nextPacket(EmbeddedChannel channel, int discriminator) {
        Object outbound;
        while ((outbound = channel.readOutbound()) != null) {
            if (outbound instanceof FMLProxyPacket) {
                FMLProxyPacket proxy = (FMLProxyPacket) outbound;
                PacketBuffer payload = new PacketBuffer(proxy.payload());
                if ("modularui".equals(proxy.channel()) && payload.readUnsignedByte() == discriminator) {
                    return payload;
                }
                payload.release();
            } else {
                ReferenceCountUtil.release(outbound);
            }
        }
        return null;
    }

    private static CraftingOutputSlot findOutput(IWidget widget) {
        if (widget instanceof CraftingOutputSlot) return (CraftingOutputSlot) widget;
        for (IWidget child : widget.getChildren()) {
            CraftingOutputSlot output = findOutput(child);
            if (output != null) return output;
        }
        return null;
    }

    private static final class CapturingFactory extends AbstractUIFactory<PosGuiData> {

        CraftingOutputSlot output;

        CapturingFactory() {
            super(MetaTileEntityGuiFactory.INSTANCE.getFactoryName());
        }

        @Override
        public ModularPanel createPanel(PosGuiData data, PanelSyncManager sync, UISettings settings) {
            ModularPanel panel = MetaTileEntityGuiFactory.INSTANCE.createPanel(data, sync, settings);
            output = findOutput(panel);
            return panel;
        }

        @Override
        public IGuiHolder<PosGuiData> getGuiHolder(PosGuiData data) {
            return MetaTileEntityGuiFactory.INSTANCE.getGuiHolder(data);
        }

        @Override
        public void writeGuiData(PosGuiData data, PacketBuffer buffer) {
            MetaTileEntityGuiFactory.INSTANCE.writeGuiData(data, buffer);
        }

        @Override
        public PosGuiData readGuiData(EntityPlayer player, PacketBuffer buffer) {
            return MetaTileEntityGuiFactory.INSTANCE.readGuiData(player, buffer);
        }
    }
}
