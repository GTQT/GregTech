package gregtech.api.cover;

import gregtech.api.capability.GregtechDataCodes;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.QueuedUnloadTestWorld;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.items.ItemStackHandler;

import codechicken.lib.render.CCRenderState;
import codechicken.lib.render.pipeline.IVertexOperation;
import codechicken.lib.vec.Cuboid6;
import codechicken.lib.vec.Matrix4;
import io.netty.buffer.Unpooled;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(HeadlessMteTestExtension.class)
class CoverBaseAndDefinitionTest {

    private static final ResourceLocation ID = new ResourceLocation("gregtech", "test_base_cover");

    @Test
    void definitionDefensivelyCopiesDropStackAndCreatesCover() {
        ItemStack source = new ItemStack(Items.IRON_INGOT, 3);
        CoverDefinition def = new CoverDefinition(ID, TestCover::new, source);
        source.setCount(1);

        ItemStack firstDrop = def.getDropItemStack();
        assertEquals(3, firstDrop.getCount());
        assertEquals(ID, def.getResourceLocation());
        firstDrop.setCount(7);
        assertEquals(3, def.getDropItemStack().getCount());

        CoverableView view = mock(CoverableView.class);
        Cover created = def.createCover(view, EnumFacing.NORTH);
        assertSame(def, created.getDefinition());
        assertSame(view, created.getCoverableView());
        assertEquals(EnumFacing.NORTH, created.getAttachedSide());
    }

    @Test
    void readCustomDataOnClientReadsNbtAndSchedulesRenderUpdate() {
        CoverableView view = mock(CoverableView.class);
        QueuedUnloadTestWorld clientWorld = new QueuedUnloadTestWorld(true);
        when(view.getWorld()).thenReturn(clientWorld);
        CoverDefinition def = new CoverDefinition(ID, TestCover::new, ItemStack.EMPTY);
        TestCover cover = new TestCover(def, view, EnumFacing.EAST);

        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("value", 42);
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        buf.writeCompoundTag(tag);

        cover.readCustomData(GregtechDataCodes.UPDATE_COVER_NBT, buf);

        assertEquals(42, cover.loadedValue);
        verify(view).scheduleRenderUpdate();
    }

    @Test
    void readCustomDataOnServerSkipsRenderUpdateAndHandlesNullWorld() {
        CoverableView serverView = mock(CoverableView.class);
        when(serverView.getWorld()).thenReturn(new QueuedUnloadTestWorld(false));
        CoverDefinition def = new CoverDefinition(ID, TestCover::new, ItemStack.EMPTY);
        TestCover serverCover = new TestCover(def, serverView, EnumFacing.UP);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("value", 9);
        PacketBuffer serverBuf = new PacketBuffer(Unpooled.buffer());
        serverBuf.writeCompoundTag(tag);

        serverCover.readCustomData(GregtechDataCodes.UPDATE_COVER_NBT, serverBuf);
        assertEquals(9, serverCover.loadedValue);
        verify(serverView, never()).scheduleRenderUpdate();

        CoverableView nullWorldView = mock(CoverableView.class);
        TestCover nullWorldCover = new TestCover(def, nullWorldView, EnumFacing.DOWN);
        PacketBuffer nullWorldBuf = new PacketBuffer(Unpooled.buffer());
        nullWorldBuf.writeCompoundTag(tag);
        nullWorldCover.readCustomData(GregtechDataCodes.UPDATE_COVER_NBT, nullWorldBuf);
        assertEquals(9, nullWorldCover.loadedValue);
    }

    @Test
    void readCustomDataIgnoresNullTagMalformedBufferAndOtherDiscriminator() {
        CoverableView view = mock(CoverableView.class);
        CoverDefinition def = new CoverDefinition(ID, TestCover::new, ItemStack.EMPTY);
        TestCover cover = new TestCover(def, view, EnumFacing.WEST);

        PacketBuffer nullTagBuf = new PacketBuffer(Unpooled.buffer());
        nullTagBuf.writeCompoundTag(null);
        cover.readCustomData(GregtechDataCodes.UPDATE_COVER_NBT, nullTagBuf);
        assertFalse(cover.readCalled);

        PacketBuffer ioErrBuf = new PacketBuffer(Unpooled.buffer()) {
            @Override
            public NBTTagCompound readCompoundTag() throws IOException {
                throw new IOException("corrupt tag");
            }
        };
        cover.readCustomData(GregtechDataCodes.UPDATE_COVER_NBT, ioErrBuf);
        assertFalse(cover.readCalled);

        PacketBuffer otherBuf = new PacketBuffer(Unpooled.buffer());
        cover.readCustomData(GregtechDataCodes.UPDATE_COVER_NBT + 1, otherBuf);
        assertFalse(cover.readCalled);
        verify(view, never()).scheduleRenderUpdate();
    }

    @Test
    void coverBaseDropsInventoryContentsAndDefinitionLookupsQueryRegistry() {
        QueuedUnloadTestWorld world = new QueuedUnloadTestWorld(false);
        world.chunkAt(BlockPos.ORIGIN);
        CoverableView view = mock(CoverableView.class);
        when(view.getWorld()).thenReturn(world);
        when(view.getPos()).thenReturn(BlockPos.ORIGIN);
        CoverDefinition def = new CoverDefinition(ID, TestCover::new, ItemStack.EMPTY);
        TestCover cover = new TestCover(def, view, EnumFacing.SOUTH);
        ItemStackHandler handler = new ItemStackHandler(1);
        handler.setStackInSlot(0, new ItemStack(Items.GOLD_INGOT, 2));

        cover.dropInventoryContents(handler);
        assertEquals(0, handler.getStackInSlot(0).getCount());
        assertEquals(1, world.loadedEntityList.size());
        assertNull(CoverDefinition.getCoverById(new ResourceLocation("gregtech", "missing_issue12")));
        assertNull(CoverDefinition.getCoverByNetworkId(-999));
        assertEquals(-1, CoverDefinition.getNetworkIdForCover(def));
    }

    @Test
    void coverBaseDelegatesPosTimerAndFlagsToView() {
        CoverableView view = mock(CoverableView.class);
        BlockPos pos = new BlockPos(1, 2, 3);
        when(view.getPos()).thenReturn(pos);
        when(view.getOffsetTimer()).thenReturn(77L);
        CoverDefinition def = new CoverDefinition(ID, TestCover::new, new ItemStack(Items.GOLD_INGOT));
        TestCover cover = new TestCover(def, view, EnumFacing.SOUTH);

        assertEquals(pos, cover.getPos());
        assertEquals(77L, cover.getOffsetTimer());
        assertEquals(Items.GOLD_INGOT, cover.getDrops().get(0).getItem());
        cover.markDirty();
        cover.notifyBlockUpdate();
        verify(view).markDirty();
        verify(view).notifyBlockUpdate();
    }

    private static final class TestCover extends CoverBase {

        boolean readCalled;
        int loadedValue;

        TestCover(@NotNull CoverDefinition definition, @NotNull CoverableView view, @NotNull EnumFacing side) {
            super(definition, view, side);
        }

        @Override
        public boolean canAttach(@NotNull CoverableView coverable, @NotNull EnumFacing side) {
            return true;
        }

        @Override
        public void readFromNBT(@NotNull NBTTagCompound nbt) {
            readCalled = true;
            loadedValue = nbt.getInteger("value");
        }

        @Override
        public void renderCover(@NotNull CCRenderState renderState, @NotNull Matrix4 translation,
                                @NotNull IVertexOperation[] pipeline, @NotNull Cuboid6 plateBox,
                                @NotNull BlockRenderLayer layer) {}
    }
}
