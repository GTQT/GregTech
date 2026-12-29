package gregtech.gametest;

import gregtech.common.metatileentities.MetaTileEntities;
import gregtech.common.metatileentities.MetaTileEntityClipboard;
import gregtech.common.mui.clipboard.ClipboardLayout;
import gregtech.core.network.packets.PacketClipboardNBTUpdate;
import gregtech.core.network.packets.PacketRecoverMTE;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.EnumPacketDirection;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.PacketBuffer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.PlayerInteractionManager;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;

import codechicken.lib.raytracer.RayTracer;
import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;

import java.util.UUID;

public final class NetworkGameTests {

    @GTGameTest(batch = "world")
    public static void clipboardChecksSenderAndRecoveryNeverLoadsRemoteChunks(GTGameTestHelper test) {
        BlockPos local = new BlockPos(8, 0, 8);
        BlockPos pos = test.absolute(local);
        MetaTileEntityClipboard clipboard = test.placeMTE(local, MetaTileEntities.CLIPBOARD_TILE, EnumFacing.NORTH);
        MinecraftServer server = test.world().getMinecraftServer();
        EntityPlayerMP player = new EntityPlayerMP(server, test.world(), new GameProfile(
                UUID.fromString("a569bb37-b719-4d75-aada-2648b21c397f"), "GTNetworkTest"),
                new PlayerInteractionManager(test.world()));
        NetHandlerPlayServer handler = new NetHandlerPlayServer(server,
                new NetworkManager(EnumPacketDirection.SERVERBOUND), player);
        player.setPosition(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        NBTTagCompound accepted = sendClipboard(handler, player.dimension, pos, "local", true);
        NBTTagCompound stored = clipboard.getClipboard().getTagCompound();
        test.assertEquals(accepted, stored, "Local clipboard write failed or retained forged non-schema keys");
        test.assertTrue(stored != null && !stored.hasKey("entry") && !stored.hasKey("Unbreakable"),
                "Forged non-schema clipboard NBT keys must be stripped");
        sendClipboard(handler, player.dimension + 1, pos, "wrong-dimension", false);
        test.assertEquals(accepted, clipboard.getClipboard().getTagCompound(), "Cross-dimension clipboard write");
        player.setPosition(pos.getX() + 20.5, pos.getY(), pos.getZ() + 0.5);
        test.assertTrue(!clipboard.canEdit(player), "Out-of-reach player must not be able to edit the clipboard");
        test.assertEquals(null, ClipboardLayout.paper(clipboard.getFrontFacing()).offset(pos)
                .calculateIntercept(RayTracer.getStartVec(player), RayTracer.getEndVec(player)),
                "Out-of-reach ray must miss the page");
        clipboard.onLeftClick(player, clipboard.getFrontFacing().getOpposite(), null);
        test.assertEquals(accepted, clipboard.getClipboard().getTagCompound(), "Out-of-reach clipboard click");
        sendClipboard(handler, player.dimension, pos, "too-far", false);
        test.assertEquals(accepted, clipboard.getClipboard().getTagCompound(), "Out-of-reach clipboard write");

        BlockPos remote = pos.add(16000, 0, 16000);
        test.assertTrue(!test.world().isBlockLoaded(remote, false), "Remote test chunk is already loaded");
        new PacketRecoverMTE(player.dimension, remote).executeServer(handler);
        new PacketRecoverMTE(Integer.MAX_VALUE, remote).executeServer(handler);
        test.assertTrue(!test.world().isBlockLoaded(remote, false), "Recovery request forced chunk loading");
        test.succeedWhen(() -> true);
    }

    private static NBTTagCompound sendClipboard(NetHandlerPlayServer handler, int dimension, BlockPos pos, String title,
                                                boolean includeForgedKeys) {
        NBTTagCompound expected = clipboardSchemaTag(title);
        NBTTagCompound wire = expected.copy();
        if (includeForgedKeys) {
            wire.setString("entry", "forged");
            wire.setBoolean("Unbreakable", true);
        }
        PacketBuffer buffer = new PacketBuffer(Unpooled.buffer());
        try {
            buffer.writeCompoundTag(wire);
            new PacketClipboardNBTUpdate(dimension, pos, 1, buffer).executeServer(handler);
            return expected;
        } finally {
            buffer.release();
        }
    }

    private static NBTTagCompound clipboardSchemaTag(String title) {
        NBTTagCompound page = new NBTTagCompound();
        page.setShort("ButStat", (short) 0);
        page.setString("Title", title);
        for (int i = 0; i < 8; i++) {
            page.setString("Task" + i, "");
        }
        NBTTagCompound tag = new NBTTagCompound();
        tag.setShort("PageIndex", (short) 0);
        tag.setShort("TotalPages", (short) 1);
        tag.setTag("Page0", page);
        return tag;
    }
}
