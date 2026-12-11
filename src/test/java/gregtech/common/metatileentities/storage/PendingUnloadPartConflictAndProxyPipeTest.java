package gregtech.common.metatileentities.storage;

import gregtech.api.GregTechAPI;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.MultiblockControllerBase;
import gregtech.api.metatileentity.multiblock.MultiblockWorldData;
import gregtech.api.pattern.casing.DeclarativePatternBuilder;
import gregtech.api.pattern.element.Elements;
import gregtech.api.pattern.element.StructureDefinition;
import gregtech.api.pipenet.block.BlockPipe;
import gregtech.api.pipenet.block.IPipeType;
import gregtech.api.pipenet.tile.IPipeTile;
import gregtech.api.pipenet.tile.TileEntityPipeBase;
import gregtech.api.unification.material.properties.ItemPipeProperties;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.api.util.TaskScheduler;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityRotorHolder;
import gregtech.common.pipelike.itempipe.ItemPipeType;
import gregtech.common.pipelike.itempipe.net.ItemPipeNet;
import gregtech.common.pipelike.itempipe.net.WorldItemPipeNet;
import gregtech.common.pipelike.itempipe.tile.TileEntityItemPipe;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.LongDistanceTestWorld.CapabilityScope;
import gregtech.testutil.QueuedUnloadTestWorld;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.NonNullList;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class PendingUnloadPartConflictAndProxyPipeTest {

    private static MarkerMaterialRegistry previousMarkerRegistry;
    private CapabilityScope capScope;
    private QueuedUnloadTestWorld world;

    @BeforeAll
    static void setUpClass() {
        previousMarkerRegistry = GregTechAPI.markerMaterialRegistry;
        if (GregTechAPI.markerMaterialRegistry == null) GregTechAPI.markerMaterialRegistry = MarkerMaterialRegistry.getInstance();
    }
    @AfterAll
    static void tearDownClass() {
        GregTechAPI.markerMaterialRegistry = previousMarkerRegistry;
    }
    @BeforeEach
    void setUp() {
        capScope = new CapabilityScope();
        world = new QueuedUnloadTestWorld();
    }
    @AfterEach
    void tearDown() {
        MultiblockWorldData.remove(world);
        QuantumControllerRegistry.onWorldUnload(new WorldEvent.Unload(world));
        TaskScheduler.onWorldUnload(new WorldEvent.Unload(world));
        capScope.close();
    }

    @Test
    void pendingUnloadOwnerPreventsSecondControllerFromStealingNonShareablePart() {
        BlockPos ctrlAPos = new BlockPos(15, 64, 8);
        BlockPos partPos = new BlockPos(16, 64, 8);
        BlockPos ctrlBPos = new BlockPos(17, 64, 8);
        MetaTileEntityRotorHolder sharedRotor = new MetaTileEntityRotorHolder(
                new ResourceLocation("gregtech", "non_share_rotor"), 0);
        world.placeMte(partPos, sharedRotor);
        TwoBlockController ctrlA = new TwoBlockController("ctrl_a", sharedRotor);
        world.placeMte(ctrlAPos, ctrlA);
        ctrlA.setFrontFacing(EnumFacing.EAST);
        ctrlA.checkStructurePattern();
        assertTrue(ctrlA.isStructureFormed());

        Chunk ctrlAChunk = world.queueUnload(ctrlAPos);
        assertFalse(sharedRotor.isAttachedToMultiBlock());
        assertTrue(sharedRotor.isAttachedIncludingPendingUnload());

        TwoBlockController ctrlB = new TwoBlockController("ctrl_b", sharedRotor);
        world.placeMte(ctrlBPos, ctrlB);
        ctrlB.setFrontFacing(EnumFacing.WEST);
        ctrlB.checkStructurePattern();
        assertFalse(ctrlB.isStructureFormed());
        assertTrue(ctrlAChunk.unloadQueued);

        world.clearQueuedUnload(ctrlAPos);
        assertSame(ctrlA, sharedRotor.getController());
    }

    @Test
    void proxyClearsCachedEmptyItemPipeNetRouteWhenControllerPendingUnloadRecovers() {
        BlockPos ctrlPos = new BlockPos(15, 64, 8);
        BlockPos proxyPos = new BlockPos(16, 64, 8);
        BlockPos pipePos = new BlockPos(17, 64, 8);
        var controller = QuantumStorageTestHarness.newController();
        var proxy = QuantumStorageTestHarness.newProxy();
        world.placeMte(ctrlPos, controller);
        world.placeMte(new BlockPos(15, 64, 9), QuantumStorageTestHarness.newEnergyHatch(10_000L));
        world.placeMte(proxyPos, proxy);
        world.placeMte(new BlockPos(16, 64, 9), QuantumStorageTestHarness.newChest());
        controller.onPlacement(null);
        controller.update();

        TestItemPipeBlock pipeBlock = new TestItemPipeBlock();
        world.putTile(pipePos, new TestItemPipe());
        world.putState(pipePos, pipeBlock.getDefaultState());
        WorldItemPipeNet worldNet = WorldItemPipeNet.getWorldPipeNet(world);
        worldNet.addNode(pipePos, new ItemPipeProperties(1, 1.0f), 0, 0, true);
        ItemPipeNet pipeNet = worldNet.getNetFromPos(pipePos);
        assertEquals(1, pipeNet.getNetData(pipePos, EnumFacing.EAST).size());

        pipeNet.onNeighbourUpdate(proxyPos);
        Chunk ctrlChunk = world.queueUnload(ctrlPos);
        assertEquals(0, pipeNet.getNetData(pipePos, EnumFacing.EAST).size());
        proxy.update();
        assertTrue(ctrlChunk.unloadQueued);

        world.clearQueuedUnload(ctrlPos);
        proxy.update();
        assertEquals(1, pipeNet.getNetData(pipePos, EnumFacing.EAST).size());
    }

    private static final class TwoBlockController extends MultiblockControllerBase {
        private final MetaTileEntity part;
        private TwoBlockController(String id, MetaTileEntity part) {
            super(new ResourceLocation("gregtech", id));
            this.part = part;
        }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity h) { return new TwoBlockController("copy", part); }
        @Override protected void updateFormedValid() {}
        @Override protected StructureDefinition<?> createStructureDefinition() {
            return DeclarativePatternBuilder.start().aisle("S").aisle("P").self('S', TwoBlockController.class)
                    .where('P', Elements.metaTileEntities(part)).buildStructureDefinition();
        }
    }

    private enum StubPipeType implements IPipeType<ItemPipeProperties> {
        TEST;
        @Override public float getThickness() { return 0.5f; }
        @Override public ItemPipeProperties modifyProperties(ItemPipeProperties base) { return base; }
        @Override public boolean isPaintable() { return true; }
        @Override public String getName() { return "test"; }
    }

    private static final class TestItemPipe extends TileEntityItemPipe {
        private final ItemPipeProperties props = new ItemPipeProperties(1, 1.0f);
        @Override @SuppressWarnings({ "rawtypes", "unchecked" })
        public Class<ItemPipeType> getPipeTypeClass() { return (Class) StubPipeType.class; }
        @Override public ItemPipeProperties getNodeData() { return props; }
        @Override public boolean isConnected(EnumFacing side) { return side == EnumFacing.WEST || side == EnumFacing.EAST; }
    }

    private static final class TestItemPipeBlock extends BlockPipe<StubPipeType, ItemPipeProperties, WorldItemPipeNet> {
        @Override public Class<StubPipeType> getPipeTypeClass() { return StubPipeType.class; }
        @Override public WorldItemPipeNet getWorldPipeNet(World w) { return WorldItemPipeNet.getWorldPipeNet(w); }
        @Override @SuppressWarnings({ "rawtypes", "unchecked" })
        public TileEntityPipeBase<StubPipeType, ItemPipeProperties> createNewTileEntity(boolean t) { return (TileEntityPipeBase) (Object) new TestItemPipe(); }
        @Override @SuppressWarnings({ "rawtypes", "unchecked" })
        public IPipeTile<StubPipeType, ItemPipeProperties> getPipeTileEntity(IBlockAccess w, BlockPos p) { return (IPipeTile) w.getTileEntity(p); }
        @Override public ItemPipeProperties createItemProperties(ItemStack s) { return new ItemPipeProperties(1, 1.0f); }
        @Override public ItemPipeProperties createProperties(IPipeTile<StubPipeType, ItemPipeProperties> t) { return t.getNodeData(); }
        @Override public ItemStack getDropItem(IPipeTile<StubPipeType, ItemPipeProperties> t) { return ItemStack.EMPTY; }
        @Override protected ItemPipeProperties getFallbackType() { return new ItemPipeProperties(1, 1.0f); }
        @Override public StubPipeType getItemPipeType(ItemStack s) { return StubPipeType.TEST; }
        @Override public void setTileEntityData(TileEntityPipeBase<StubPipeType, ItemPipeProperties> t, ItemStack s) {}
        @Override public void getSubBlocks(CreativeTabs tab, NonNullList<ItemStack> items) {}
        @Override protected Pair<TextureAtlasSprite, Integer> getParticleTexture(World w, BlockPos p) { return null; }
        @Override public boolean canPipesConnect(IPipeTile<StubPipeType, ItemPipeProperties> a, EnumFacing s, IPipeTile<StubPipeType, ItemPipeProperties> b) { return true; }
        @Override public boolean canPipeConnectToBlock(IPipeTile<StubPipeType, ItemPipeProperties> a, EnumFacing s, TileEntity t) {
            return t != null && t.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, s.getOpposite()) != null;
        }
        @Override public boolean isHoldingPipe(EntityPlayer player) { return false; }
    }
}
