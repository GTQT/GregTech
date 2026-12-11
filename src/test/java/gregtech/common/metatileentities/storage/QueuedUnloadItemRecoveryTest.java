package gregtech.common.metatileentities.storage;

import gregtech.api.GregTechAPI;
import gregtech.api.pipenet.block.BlockPipe;
import gregtech.api.pipenet.block.IPipeType;
import gregtech.api.pipenet.tile.IPipeTile;
import gregtech.api.pipenet.tile.TileEntityPipeBase;
import gregtech.api.unification.material.properties.ItemPipeProperties;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.api.util.TaskScheduler;
import gregtech.common.pipelike.itempipe.ItemPipeType;
import gregtech.common.pipelike.itempipe.net.ItemPipeNet;
import gregtech.common.pipelike.itempipe.net.WorldItemPipeNet;
import gregtech.common.pipelike.itempipe.tile.TileEntityItemPipe;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.LongDistanceTestWorld.CapabilityScope;
import gregtech.testutil.QueuedUnloadTestWorld;
import gregtech.testutil.QueuedUnloadTestWorld.TestHolder;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.NonNullList;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.items.CapabilityItemHandler;

import org.apache.commons.lang3.tuple.Pair;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertEquals;

@ExtendWith(HeadlessMteTestExtension.class)
class QueuedUnloadItemRecoveryTest {

    private static MarkerMaterialRegistry previousMarkerRegistry;
    private CapabilityScope capScope;
    private QueuedUnloadTestWorld world;

    @BeforeAll
    static void setUpClass() {
        previousMarkerRegistry = GregTechAPI.markerMaterialRegistry;
        if (GregTechAPI.markerMaterialRegistry == null) GregTechAPI.markerMaterialRegistry = MarkerMaterialRegistry.getInstance();
    }

    @AfterAll
    static void tearDownClass() { GregTechAPI.markerMaterialRegistry = previousMarkerRegistry; }

    @BeforeEach
    void setUp() { capScope = new CapabilityScope(); world = new QueuedUnloadTestWorld(); }

    @AfterEach
    void tearDown() {
        QuantumControllerRegistry.onWorldUnload(new WorldEvent.Unload(world));
        TaskScheduler.onWorldUnload(new WorldEvent.Unload(world));
        capScope.close();
    }

    @Test
    void proxyOwnChunkPendingUnloadReNotifiesItemPipeAfterUnqueue() {
        BlockPos ctrlPos = new BlockPos(15, 64, 15), proxyPos = new BlockPos(16, 64, 15), pipePos = new BlockPos(16, 64, 16);
        var controller = QuantumStorageTestHarness.newController();
        var proxy = QuantumStorageTestHarness.newProxy();
        world.placeMte(ctrlPos, controller);
        world.placeMte(new BlockPos(15, 64, 14), QuantumStorageTestHarness.newEnergyHatch(10_000L));
        world.placeMte(new BlockPos(14, 64, 15), QuantumStorageTestHarness.newChest());
        world.placeMte(proxyPos, proxy);
        controller.onPlacement(null);
        controller.update();

        TestItemPipeBlock pipeBlock = new TestItemPipeBlock();
        world.putTile(pipePos, new TestItemPipe(EnumFacing.NORTH));
        world.putState(pipePos, pipeBlock.getDefaultState());
        WorldItemPipeNet worldNet = WorldItemPipeNet.getWorldPipeNet(world);
        worldNet.addNode(pipePos, new ItemPipeProperties(1, 1.0f), 0, 0, true);
        ItemPipeNet pipeNet = worldNet.getNetFromPos(pipePos);
        assertEquals(1, pipeNet.getNetData(pipePos, EnumFacing.WEST).size());

        pipeNet.onNeighbourUpdate(proxyPos);
        world.queueUnload(proxyPos);
        assertEquals(0, pipeNet.getNetData(pipePos, EnumFacing.WEST).size());
        proxy.update();
        world.clearQueuedUnload(proxyPos);
        proxy.update();
        assertEquals(1, pipeNet.getNetData(pipePos, EnumFacing.WEST).size());
    }

    @Test
    void controllerPowerRestoreReNotifiesSkippedPendingUnloadNeighborAfterUnqueue() {
        BlockPos ctrlPos = new BlockPos(14, 64, 8), proxyPos = new BlockPos(15, 64, 8), pipePos = new BlockPos(16, 64, 8);
        var controller = QuantumStorageTestHarness.newController();
        var proxy = QuantumStorageTestHarness.newProxy();
        var hatch = QuantumStorageTestHarness.newEnergyHatch(0L);
        TestHolder ctrlHolder = world.placeMte(ctrlPos, controller);
        world.placeMte(new BlockPos(14, 64, 9), hatch);
        world.placeMte(new BlockPos(14, 64, 7), QuantumStorageTestHarness.newChest());
        world.placeMte(proxyPos, proxy);
        controller.onPlacement(null);
        TestItemPipeBlock pipeBlock = new TestItemPipeBlock();
        world.putTile(pipePos, new TestItemPipe(EnumFacing.WEST));
        world.putState(pipePos, pipeBlock.getDefaultState());
        WorldItemPipeNet worldNet = WorldItemPipeNet.getWorldPipeNet(world);
        worldNet.addNode(pipePos, new ItemPipeProperties(1, 1.0f), 0, 0, true);
        ItemPipeNet pipeNet = worldNet.getNetFromPos(pipePos);
        assertEquals(0, pipeNet.getNetData(pipePos, EnumFacing.EAST).size());

        world.queueUnload(pipePos);
        hatch.getEnergyContainer().setEnergyStored(10_000L);
        ctrlHolder.timer = 10L;
        controller.update();
        assertEquals(0, pipeNet.getNetData(pipePos, EnumFacing.EAST).size());
        world.clearQueuedUnload(pipePos);
        ctrlHolder.timer = 11L;
        controller.update();
        assertEquals(1, pipeNet.getNetData(pipePos, EnumFacing.EAST).size());
    }

    private enum StubItemType implements IPipeType<ItemPipeProperties> {
        TEST;
        @Override public float getThickness() { return 0.5f; }
        @Override public ItemPipeProperties modifyProperties(ItemPipeProperties b) { return b; }
        @Override public boolean isPaintable() { return true; }
        @Override public String getName() { return "test"; }
    }

    private static final class TestItemPipe extends TileEntityItemPipe {
        private final ItemPipeProperties props = new ItemPipeProperties(1, 1.0f);
        private final EnumFacing connectedSide;
        private TestItemPipe(EnumFacing connectedSide) { this.connectedSide = connectedSide; }
        @Override @SuppressWarnings({ "rawtypes", "unchecked" }) public Class<ItemPipeType> getPipeTypeClass() { return (Class) StubItemType.class; }
        @Override public ItemPipeProperties getNodeData() { return props; }
        @Override public boolean isConnected(EnumFacing side) { return side == connectedSide; }
    }

    private static final class TestItemPipeBlock extends BlockPipe<StubItemType, ItemPipeProperties, WorldItemPipeNet> {
        @Override public Class<StubItemType> getPipeTypeClass() { return StubItemType.class; }
        @Override public WorldItemPipeNet getWorldPipeNet(World w) { return WorldItemPipeNet.getWorldPipeNet(w); }
        @Override @SuppressWarnings({ "rawtypes", "unchecked" }) public TileEntityPipeBase<StubItemType, ItemPipeProperties> createNewTileEntity(boolean t) { return (TileEntityPipeBase) (Object) new TestItemPipe(EnumFacing.WEST); }
        @Override @SuppressWarnings({ "rawtypes", "unchecked" }) public IPipeTile<StubItemType, ItemPipeProperties> getPipeTileEntity(IBlockAccess w, BlockPos p) { return (IPipeTile) w.getTileEntity(p); }
        @Override public ItemPipeProperties createItemProperties(ItemStack s) { return new ItemPipeProperties(1, 1.0f); }
        @Override public ItemPipeProperties createProperties(IPipeTile<StubItemType, ItemPipeProperties> t) { return t.getNodeData(); }
        @Override public ItemStack getDropItem(IPipeTile<StubItemType, ItemPipeProperties> t) { return ItemStack.EMPTY; }
        @Override protected ItemPipeProperties getFallbackType() { return new ItemPipeProperties(1, 1.0f); }
        @Override public StubItemType getItemPipeType(ItemStack s) { return StubItemType.TEST; }
        @Override public void setTileEntityData(TileEntityPipeBase<StubItemType, ItemPipeProperties> t, ItemStack s) {}
        @Override public void getSubBlocks(CreativeTabs tab, NonNullList<ItemStack> items) {}
        @Override protected Pair<TextureAtlasSprite, Integer> getParticleTexture(World w, BlockPos p) { return null; }
        @Override public boolean canPipesConnect(IPipeTile<StubItemType, ItemPipeProperties> a, EnumFacing s, IPipeTile<StubItemType, ItemPipeProperties> b) { return true; }
        @Override public boolean canPipeConnectToBlock(IPipeTile<StubItemType, ItemPipeProperties> a, EnumFacing s, TileEntity t) { return t != null && t.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, s.getOpposite()) != null; }
        @Override public boolean isHoldingPipe(EntityPlayer player) { return false; }
    }
}
