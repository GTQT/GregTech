package gregtech.common.covers;

import gregtech.api.capability.GregtechDataCodes;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
import gregtech.common.items.behaviors.FacadeItem;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.QueuedUnloadTestWorld;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.items.IItemHandlerModifiable;

import io.netty.buffer.Unpooled;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.io.IOException;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(HeadlessMteTestExtension.class)
class CoverFacadeAndStorageTest {

    private static CoverDefinition facadeDef;
    private static final CoverDefinition STORAGE_DEF = new CoverDefinition(
            new ResourceLocation("gregtech", "test_storage"),
            (d, v, s) -> new CoverStorage(d, v, s, 9), ItemStack.EMPTY);

    @BeforeAll
    static void setUpDef() {
        facadeDef = new CoverDefinition(
                new ResourceLocation("gregtech", "test_facade"), CoverFacade::new, new ItemStack(Items.PAPER));
    }

    @Test
    void facadeCopiesStackMarksDirtyAndSchedulesRenderOnClientOnly() {
        CoverableView server = mock(CoverableView.class);
        when(server.getWorld()).thenReturn(new QueuedUnloadTestWorld(false));
        CoverFacade serverFacade = new CoverFacade(facadeDef, server, EnumFacing.NORTH);
        assertTrue(serverFacade.canAttach(server, EnumFacing.NORTH));
        ItemStack input = new ItemStack(Blocks.DIRT);
        serverFacade.onAttachment(server, EnumFacing.NORTH, null, facadeWith(Blocks.DIRT));
        serverFacade.setFacadeStack(input);
        verify(server, atLeastOnce()).markDirty();
        verify(server, never()).scheduleRenderUpdate();
        assertEquals(Blocks.DIRT.getDefaultState(), serverFacade.getVisualState());
        assertTrue(serverFacade.canPipePassThrough());
        assertTrue(serverFacade.canRenderInLayer(BlockRenderLayer.TRANSLUCENT));
        assertFalse(serverFacade.shouldAutoConnectToPipes());
        assertFalse(serverFacade.canRenderBackside());
        assertEquals(new ItemStack(Blocks.DIRT).getItem(),
                FacadeItem.getFacadeStack(serverFacade.getPickItem()).getItem());

        CoverableView client = mock(CoverableView.class);
        when(client.getWorld()).thenReturn(new QueuedUnloadTestWorld(true));
        CoverFacade clientFacade = new CoverFacade(facadeDef, client, EnumFacing.NORTH);
        clientFacade.setFacadeStack(new ItemStack(Blocks.COBBLESTONE));
        verify(client).scheduleRenderUpdate();
    }

    @Test
    void facadeNbtSyncAndMalformedPacketResetStateToStone() {
        CoverableView client = mock(CoverableView.class);
        when(client.getWorld()).thenReturn(new QueuedUnloadTestWorld(true));
        CoverFacade src = new CoverFacade(facadeDef, client, EnumFacing.UP);
        src.setFacadeStack(new ItemStack(Blocks.DIRT));

        NBTTagCompound tag = new NBTTagCompound();
        src.writeToNBT(tag);
        CoverFacade fromNbt = new CoverFacade(facadeDef, client, EnumFacing.UP);
        fromNbt.readFromNBT(tag);
        assertEquals(Blocks.DIRT.getDefaultState(), fromNbt.getVisualState());

        PacketBuffer init = new PacketBuffer(Unpooled.buffer());
        src.writeInitialSyncData(init);
        CoverFacade fromSync = new CoverFacade(facadeDef, client, EnumFacing.UP);
        fromSync.readInitialSyncData(init);
        assertEquals(Blocks.DIRT.getDefaultState(), fromSync.getVisualState());

        PacketBuffer bad = new PacketBuffer(Unpooled.buffer()) {
            @Override
            public ItemStack readItemStack() throws IOException {
                throw new IOException("corrupt facade stack");
            }
        };
        fromSync.readCustomData(GregtechDataCodes.UPDATE_FACADE_STACK, bad);
        assertEquals(Blocks.STONE.getDefaultState(), fromSync.getVisualState());
    }

    @Test
    void facadeReadCustomDataUpdatesValidStackAndIgnoresOtherDiscriminator() {
        CoverableView client = mock(CoverableView.class);
        when(client.getWorld()).thenReturn(new QueuedUnloadTestWorld(true));
        CoverFacade facade = new CoverFacade(facadeDef, client, EnumFacing.UP);

        PacketBuffer valid = new PacketBuffer(Unpooled.buffer());
        valid.writeItemStack(new ItemStack(Blocks.COBBLESTONE));
        facade.readCustomData(GregtechDataCodes.UPDATE_FACADE_STACK, valid);
        assertEquals(Blocks.COBBLESTONE.getDefaultState(), facade.getVisualState());

        PacketBuffer other = new PacketBuffer(Unpooled.buffer());
        other.writeItemStack(new ItemStack(Blocks.DIRT));
        facade.readCustomData(GregtechDataCodes.UPDATE_FACADE_STACK + 1, other);
        assertEquals(Blocks.COBBLESTONE.getDefaultState(), facade.getVisualState());
    }

    @Test
    void storageMarksDirtyOnMutationDisallowsCopyPasteAndDropsOnRemoval() {
        CoverableView view = mock(CoverableView.class);
        AtomicReference<IItemHandlerModifiable> dropped = new AtomicReference<>();
        CoverStorage storage = new CoverStorage(STORAGE_DEF, view, EnumFacing.EAST, 9) {
            @Override
            protected void dropInventoryContents(@NotNull IItemHandlerModifiable inventory) {
                dropped.set(inventory);
            }
        };
        assertTrue(storage.canAttach(view, EnumFacing.EAST));
        assertFalse(storage.allowsCopyPasteTool());
        storage.getStorageHandler().setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 4));
        verify(view).markDirty();

        storage.onRemoval();
        assertSame(storage.getStorageHandler(), dropped.get());
    }

    @Test
    void storageReadFromNbtClampsMismatchedSizeAndKeepsValidSlots() {
        CoverableView view = mock(CoverableView.class);
        when(view.getWorld()).thenReturn(new QueuedUnloadTestWorld(false));
        CoverStorage storage = new CoverStorage(STORAGE_DEF, view, EnumFacing.WEST, 9);

        NBTTagCompound oversized = new NBTTagCompound();
        oversized.setInteger("Size", 18);
        NBTTagList items = new NBTTagList();
        items.appendTag(slotEntry(Items.IRON_INGOT, 3, 2));
        items.appendTag(slotEntry(Items.GOLD_INGOT, 5, 9));
        items.appendTag(slotEntry(Items.COAL, 2, -1));
        items.appendTag(slotEntry(Items.STICK, 4, 8));
        oversized.setTag("Items", items);
        NBTTagCompound root = new NBTTagCompound();
        root.setTag("Storage", oversized);

        storage.readFromNBT(root);
        assertEquals(9, storage.getStorageHandler().getSlots());
        assertEquals(3, storage.getStorageHandler().getStackInSlot(2).getCount());
        assertEquals(4, storage.getStorageHandler().getStackInSlot(8).getCount());

        NBTTagCompound roundTrip = new NBTTagCompound();
        storage.writeToNBT(roundTrip);
        assertEquals(9, roundTrip.getCompoundTag("Storage").getInteger("Size"));
        storage.readFromNBT(roundTrip);
        assertEquals(9, storage.getStorageHandler().getSlots());
    }

    private static NBTTagCompound slotEntry(Item item, int count, int slot) {
        NBTTagCompound tag = new ItemStack(item, count).writeToNBT(new NBTTagCompound());
        tag.setInteger("Slot", slot);
        return tag;
    }

    private static ItemStack facadeWith(Block block) {
        ItemStack stack = new ItemStack(Items.PAPER);
        FacadeItem.setFacadeStack(stack, new ItemStack(block));
        return stack;
    }
}
