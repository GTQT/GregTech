package gregtech.common.mui.widget.workbench;

import gregtech.api.GregTechAPI;
import gregtech.api.capability.GregtechDataCodes;
import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
import gregtech.api.metatileentity.MetaTileEntityHolder;
import gregtech.api.metatileentity.registry.MTEManager;
import gregtech.common.covers.CoverCraftingTable;
import gregtech.common.metatileentities.workbench.MetaTileEntityWorkbench;
import gregtech.testutil.ItemHandlerTestSupport;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import io.netty.buffer.Unpooled;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

class WorkbenchHolderResizeAndNeighborSyncTest {

    private static Capability<IItemHandler> previousItemCap;
    private static MTEManager previousMteManager;

    @BeforeAll
    static void bootstrap() {
        previousItemCap = ItemHandlerTestSupport.initItemHandlerCapability();
        previousMteManager = GregTechAPI.mteManager;
        if (GregTechAPI.mteManager == null) GregTechAPI.mteManager = MTEManager.getInstance();
    }

    @AfterAll
    static void tearDown() {
        GregTechAPI.mteManager = previousMteManager;
        ItemHandlerTestSupport.restoreItemHandlerCapability(previousItemCap);
    }

    @Test
    void workbenchAndCoverSkipReallocationOnUnchangedSizeAndPreserveItems() {
        MetaTileEntityWorkbench wb = new MetaTileEntityWorkbench(new ResourceLocation("gregtech", "wb_test"));
        wb.resizeClientConnectedInventory(27);
        ItemHandlerList wbInitial = wb.getConnectedInventory();
        wbInitial.setStackInSlot(0, new ItemStack(Items.DIAMOND, 16));
        wb.receiveCustomData(GregtechDataCodes.UPDATE_CLIENT_HANDLER, varIntBuf(27));
        wb.resizeClientConnectedInventory(27);
        assertSame(wbInitial, wb.getConnectedInventory());
        assertEquals(16, wb.getConnectedInventory().getStackInSlot(0).getCount());
        wb.resizeClientConnectedInventory(54);
        assertEquals(54, wb.getConnectedInventory().getSlots());

        CoverDefinition def = new CoverDefinition(new ResourceLocation("gregtech", "ct_test"), (d, v, s) -> null, ItemStack.EMPTY);
        CoverCraftingTable cover = new CoverCraftingTable(def, Mockito.mock(CoverableView.class), EnumFacing.NORTH);
        cover.readCustomData(GregtechDataCodes.UPDATE_CLIENT_HANDLER, varIntBuf(27));
        ItemHandlerList coverInitial = cover.getConnectedInventory();
        coverInitial.setStackInSlot(0, new ItemStack(Items.EMERALD, 12));
        cover.readCustomData(GregtechDataCodes.UPDATE_CLIENT_HANDLER, varIntBuf(27));
        cover.resizeClientConnectedInventory(27);
        assertSame(coverInitial, cover.getConnectedInventory());
        assertEquals(12, cover.getConnectedInventory().getStackInSlot(0).getCount());
        cover.resizeClientConnectedInventory(54);
        assertEquals(54, cover.getConnectedInventory().getSlots());
    }

    @Test
    void neighborChangedSendsUpdateClientHandlerOnlyWhenSlotCountChanges() {
        Map<BlockPos, TileEntity> tiles = new HashMap<>();
        tiles.put(BlockPos.ORIGIN.east(), chestTile(new ItemStackHandler(27)));
        EntityPlayer worldCarrier = ItemHandlerTestSupport.createMinimalPlayer();
        World world = new World(null, worldCarrier.world.getWorldInfo(), worldCarrier.world.provider,
                worldCarrier.world.profiler, false) {
            @Override protected net.minecraft.world.chunk.IChunkProvider createChunkProvider() { return null; }
            @Override protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) { return true; }
            @Override public TileEntity getTileEntity(@NotNull BlockPos pos) { return tiles.get(pos); }
        };
        TestHolder holder = new TestHolder(world);
        MetaTileEntityWorkbench wb = new MetaTileEntityWorkbench(new ResourceLocation("gregtech", "wb_neighbor"));
        holder.attach(wb);
        wb.getCraftingRecipeLogic();
        holder.getUpdatePacket();
        wb.onNeighborChanged();
        assertNull(holder.getUpdatePacket());
        tiles.put(BlockPos.ORIGIN.west(), chestTile(new ItemStackHandler(27)));
        wb.onNeighborChanged();
        SPacketUpdateTileEntity pkt = holder.getUpdatePacket();
        assertNotNull(pkt);
        MetaTileEntityWorkbench clientWb = new MetaTileEntityWorkbench(new ResourceLocation("gregtech", "wb_client"));
        TestHolder clientHolder = new TestHolder(world);
        clientHolder.attach(clientWb);
        clientHolder.onDataPacket(null, pkt);
        assertEquals(54, clientWb.getConnectedInventory().getSlots());
    }

    private static PacketBuffer varIntBuf(int... values) {
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        for (int v : values) buf.writeVarInt(v);
        return buf;
    }

    private static TileEntity chestTile(IItemHandler handler) {
        return new TileEntity() {
            @Override public boolean hasCapability(@NotNull Capability<?> c, @Nullable EnumFacing f) {
                return c == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY;
            }
            @SuppressWarnings("unchecked")
            @Nullable @Override public <T> T getCapability(@NotNull Capability<T> c, @Nullable EnumFacing f) {
                return c == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY ? (T) handler : null;
            }
        };
    }

    private static final class TestHolder extends MetaTileEntityHolder {
        TestHolder(World world) { setWorld(world); setPos(BlockPos.ORIGIN); }
        void attach(MetaTileEntityWorkbench wb) { setRawMetaTileEntity(wb); }
        @Override public @NotNull Block getBlockType() { return Blocks.AIR; }
        @Override public int getBlockMetadata() { return 0; }
    }
}
