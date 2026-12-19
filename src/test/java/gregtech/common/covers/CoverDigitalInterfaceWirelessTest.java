package gregtech.common.covers;

import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.QueuedUnloadTestWorld;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTUtil;
import net.minecraft.network.PacketBuffer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;

import codechicken.lib.raytracer.CuboidRayTraceResult;
import codechicken.lib.raytracer.IndexedCuboid6;
import codechicken.lib.vec.Cuboid6;
import codechicken.lib.vec.Vector3;
import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(HeadlessMteTestExtension.class)
class CoverDigitalInterfaceWirelessTest {

    private static CoverDefinition def;

    @BeforeAll
    static void setUpDef() {
        def = new CoverDefinition(
                new ResourceLocation("gregtech", "test_cdi_wireless"),
                CoverDigitalInterfaceWireless::new,
                new ItemStack(Items.ENDER_PEARL));
    }

    @Test
    void setModeIsNoOpAndNbtRoundTripsRemotePosition() {
        CoverableView view = mock(CoverableView.class);
        when(view.getWorld()).thenReturn(new QueuedUnloadTestWorld(false));
        CoverDigitalInterfaceWireless cover = new CoverDigitalInterfaceWireless(def, view, EnumFacing.NORTH);
        cover.setMode(CoverDigitalInterface.MODE.ITEM, 5, EnumFacing.EAST);
        assertEquals(CoverDigitalInterface.MODE.PROXY, cover.getMode());
        assertEquals(0, cover.slot);
        assertEquals(EnumFacing.NORTH, cover.spin);

        BlockPos remote = new BlockPos(12, 64, -30);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setTag("cdiRemote", NBTUtil.createPosTag(remote));
        tag.setInteger("cdiSlot", 6);
        cover.readFromNBT(tag);

        NBTTagCompound written = new NBTTagCompound();
        cover.writeToNBT(written);
        assertEquals(remote, NBTUtil.getPosFromTag(written.getCompoundTag("cdiRemote")));
        assertEquals(6, written.getInteger("cdiSlot"));
        assertEquals(remote, NBTUtil.getPosFromTag(cover.getPickItem().getTagCompound()));

        cover.readFromNBT(new NBTTagCompound());
        assertNull(cover.getPickItem().getTagCompound());
    }

    @Test
    void initialSyncClearsRemoteWhenRemoteFlagIsFalse() {
        CoverableView view = mock(CoverableView.class);
        when(view.getWorld()).thenReturn(new QueuedUnloadTestWorld(false));
        CoverDigitalInterfaceWireless src = new CoverDigitalInterfaceWireless(def, view, EnumFacing.UP);
        NBTTagCompound setRemote = new NBTTagCompound();
        setRemote.setTag("cdiRemote", NBTUtil.createPosTag(new BlockPos(1, 2, 3)));
        setRemote.setInteger("cdiSlot", 4);
        src.readFromNBT(setRemote);

        PacketBuffer withRemote = new PacketBuffer(Unpooled.buffer());
        src.writeInitialSyncData(withRemote);
        CoverDigitalInterfaceWireless dst = new CoverDigitalInterfaceWireless(def, view, EnumFacing.UP);
        dst.readInitialSyncData(withRemote);
        assertEquals(new BlockPos(1, 2, 3), NBTUtil.getPosFromTag(dst.getPickItem().getTagCompound()));
        assertEquals(4, dst.slot);

        src.readFromNBT(new NBTTagCompound());
        PacketBuffer withoutRemote = new PacketBuffer(Unpooled.buffer());
        src.writeInitialSyncData(withoutRemote);
        dst.readInitialSyncData(withoutRemote);
        assertNull(dst.getPickItem().getTagCompound());
    }

    @Test
    void updateDoesNotLoadUnloadedRemoteChunk() {
        BlockPos unloaded = new BlockPos(500, 64, 500);
        QueuedUnloadTestWorld world = new QueuedUnloadTestWorld(false);
        CoverableView view = mock(CoverableView.class);
        when(view.getWorld()).thenReturn(world);
        when(view.getOffsetTimer()).thenReturn(20L);
        when(view.getPos()).thenReturn(BlockPos.ORIGIN);

        CoverDigitalInterfaceWireless cover = new CoverDigitalInterfaceWireless(def, view, EnumFacing.SOUTH);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setTag("cdiRemote", NBTUtil.createPosTag(unloaded));
        cover.readFromNBT(tag);
        assertFalse(world.isBlockLoaded(unloaded));
        cover.update();
        assertFalse(world.isBlockLoaded(unloaded));

        world.putTile(unloaded, new TileEntity() {});
        assertTrue(world.isBlockLoaded(unloaded));
        cover.update();
    }

    @Test
    void onAttachmentReadsRemoteFromItemStack() {
        CoverableView view = mock(CoverableView.class);
        CoverDigitalInterfaceWireless cover = new CoverDigitalInterfaceWireless(def, view, EnumFacing.WEST);
        ItemStack stack = new ItemStack(Items.ENDER_PEARL);
        BlockPos target = new BlockPos(7, 8, 9);
        stack.setTagCompound(NBTUtil.createPosTag(target));

        cover.onAttachment(view, EnumFacing.WEST, null, stack);

        assertEquals(target, NBTUtil.getPosFromTag(cover.getPickItem().getTagCompound()));
        CuboidRayTraceResult hit = new CuboidRayTraceResult(
                Vector3.center, BlockPos.ORIGIN, EnumFacing.WEST, new IndexedCuboid6(null, Cuboid6.full), 1.0);
        assertEquals(EnumActionResult.SUCCESS, cover.onScrewdriverClick(null, EnumHand.MAIN_HAND, hit));
    }
}
