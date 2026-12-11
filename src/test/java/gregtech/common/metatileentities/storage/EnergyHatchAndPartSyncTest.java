package gregtech.common.metatileentities.storage;

import gregtech.api.GTValues;
import gregtech.api.GregTechAPI;
import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.IEnergyContainer;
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
import gregtech.api.unification.material.properties.WireProperties;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.api.util.TaskScheduler;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityEnergyHatch;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityRotorHolder;
import gregtech.common.pipelike.cable.Insulation;
import gregtech.common.pipelike.cable.net.EnergyNet;
import gregtech.common.pipelike.cable.net.WorldENet;
import gregtech.common.pipelike.cable.tile.TileEntityCable;
import gregtech.testutil.HeadlessMteTestExtension;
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
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.event.world.WorldEvent;

import org.apache.commons.lang3.tuple.Pair;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

@ExtendWith(HeadlessMteTestExtension.class)
class EnergyHatchAndPartSyncTest {

    private static MarkerMaterialRegistry previousMarkerRegistry;
    private static Capability<IEnergyContainer> previousEnergyCap;
    private QueuedUnloadTestWorld world;

    @SuppressWarnings("unchecked")
    @BeforeAll
    static void setUpClass() {
        previousMarkerRegistry = GregTechAPI.markerMaterialRegistry;
        if (GregTechAPI.markerMaterialRegistry == null) GregTechAPI.markerMaterialRegistry = MarkerMaterialRegistry.getInstance();
        previousEnergyCap = GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER;
        if (GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER == null) {
            GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER = Mockito.mock(Capability.class, Mockito.CALLS_REAL_METHODS);
        }
    }

    @AfterAll
    static void tearDownClass() {
        GregTechAPI.markerMaterialRegistry = previousMarkerRegistry;
        GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER = previousEnergyCap;
    }

    @BeforeEach
    void setUp() { world = new QueuedUnloadTestWorld(); }

    @AfterEach
    void tearDown() {
        MultiblockWorldData.remove(world);
        QuantumControllerRegistry.onWorldUnload(new WorldEvent.Unload(world));
        TaskScheduler.onWorldUnload(new WorldEvent.Unload(world));
    }

    @Test
    void energyHatchPendingUnloadReNotifiesEnergyNetAfterUnqueue() {
        BlockPos cablePos = new BlockPos(15, 64, 8), hatchPos = new BlockPos(16, 64, 8);
        MetaTileEntityEnergyHatch hatch = QuantumStorageTestHarness.newEnergyHatch(1_000L);
        world.placeMte(hatchPos, hatch);
        TestCableBlock cableBlock = new TestCableBlock();
        world.putTile(cablePos, new TestCable());
        world.putState(cablePos, cableBlock.getDefaultState());
        WorldENet worldNet = WorldENet.getWorldENet(world);
        worldNet.addNode(cablePos, new WireProperties(GTValues.V[1], 2, 0), 0, 0, true);
        EnergyNet eNet = worldNet.getNetFromPos(cablePos);
        assertEquals(1, eNet.getNetData(cablePos).size());

        eNet.onNeighbourUpdate(hatchPos);
        world.queueUnload(hatchPos);
        assertEquals(0, eNet.getNetData(cablePos).size());
        hatch.update();
        world.clearQueuedUnload(hatchPos);
        hatch.update();
        assertEquals(1, eNet.getNetData(cablePos).size());
    }

    @Test
    void clientAddToMultiBlockPopulatesControllerPosBeforeSyncPacket() {
        QueuedUnloadTestWorld clientWorld = new QueuedUnloadTestWorld(true);
        BlockPos ctrlPos = new BlockPos(15, 64, 8), partPos = new BlockPos(16, 64, 8);
        var part = new MetaTileEntityRotorHolder(new ResourceLocation("gregtech", "c6_part"), 0);
        clientWorld.placeMte(partPos, part);
        var ctrl = new TwoBlockController(part);
        clientWorld.placeMte(ctrlPos, ctrl);
        part.addToMultiBlock(ctrl);
        assertSame(ctrl, part.getController());
    }

    private static final class TwoBlockController extends MultiblockControllerBase {
        private final MetaTileEntity part;
        private TwoBlockController(MetaTileEntity part) { super(new ResourceLocation("gregtech", "c6_ctrl")); this.part = part; }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity h) { return new TwoBlockController(part); }
        @Override protected void updateFormedValid() {}
        @Override protected StructureDefinition<?> createStructureDefinition() {
            return DeclarativePatternBuilder.start().aisle("S").aisle("P").self('S', TwoBlockController.class)
                    .where('P', Elements.metaTileEntities(part)).buildStructureDefinition();
        }
    }

    private enum StubWireType implements IPipeType<WireProperties> {
        TEST;
        @Override public float getThickness() { return 0.5f; }
        @Override public WireProperties modifyProperties(WireProperties b) { return b; }
        @Override public boolean isPaintable() { return true; }
        @Override public String getName() { return "test_wire"; }
    }

    private static final class TestCable extends TileEntityCable {
        private final WireProperties props = new WireProperties(GTValues.V[1], 2, 0);
        @Override @SuppressWarnings({ "rawtypes", "unchecked" }) public Class<Insulation> getPipeTypeClass() { return (Class) StubWireType.class; }
        @Override public WireProperties getNodeData() { return props; }
        @Override public boolean isConnected(EnumFacing side) { return side == EnumFacing.WEST || side == EnumFacing.EAST; }
    }

    private static final class TestCableBlock extends BlockPipe<StubWireType, WireProperties, WorldENet> {
        @Override public Class<StubWireType> getPipeTypeClass() { return StubWireType.class; }
        @Override public WorldENet getWorldPipeNet(World w) { return WorldENet.getWorldENet(w); }
        @Override @SuppressWarnings({ "rawtypes", "unchecked" }) public TileEntityPipeBase<StubWireType, WireProperties> createNewTileEntity(boolean t) { return (TileEntityPipeBase) (Object) new TestCable(); }
        @Override @SuppressWarnings({ "rawtypes", "unchecked" }) public IPipeTile<StubWireType, WireProperties> getPipeTileEntity(IBlockAccess w, BlockPos p) { return (IPipeTile) w.getTileEntity(p); }
        @Override public WireProperties createItemProperties(ItemStack s) { return new WireProperties(GTValues.V[1], 2, 0); }
        @Override public WireProperties createProperties(IPipeTile<StubWireType, WireProperties> t) { return t.getNodeData(); }
        @Override public ItemStack getDropItem(IPipeTile<StubWireType, WireProperties> t) { return ItemStack.EMPTY; }
        @Override protected WireProperties getFallbackType() { return new WireProperties(GTValues.V[1], 2, 0); }
        @Override public StubWireType getItemPipeType(ItemStack s) { return StubWireType.TEST; }
        @Override public void setTileEntityData(TileEntityPipeBase<StubWireType, WireProperties> t, ItemStack s) {}
        @Override public void getSubBlocks(CreativeTabs tab, NonNullList<ItemStack> items) {}
        @Override protected Pair<TextureAtlasSprite, Integer> getParticleTexture(World w, BlockPos p) { return null; }
        @Override public boolean canPipesConnect(IPipeTile<StubWireType, WireProperties> a, EnumFacing s, IPipeTile<StubWireType, WireProperties> b) { return true; }
        @Override public boolean canPipeConnectToBlock(IPipeTile<StubWireType, WireProperties> a, EnumFacing s, TileEntity t) { return t != null && t.getCapability(GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER, s.getOpposite()) != null; }
        @Override public boolean isHoldingPipe(EntityPlayer player) { return false; }
    }
}
