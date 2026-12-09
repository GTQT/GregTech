package gregtech.common.metatileentities;

import gregtech.api.GregTechAPI;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.MetaTileEntityHolder;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.MultiblockControllerBase;
import gregtech.api.metatileentity.multiblock.MultiblockWorldData;
import gregtech.api.metatileentity.registry.MTEManager;
import gregtech.api.metatileentity.registry.MTERegistry;
import gregtech.api.pattern.casing.DeclarativePatternBuilder;
import gregtech.api.pattern.element.Elements;
import gregtech.api.pattern.element.StructureDefinition;
import gregtech.api.pipenet.longdist.ILDEndpoint.IOType;
import gregtech.api.util.TaskScheduler;
import gregtech.api.util.world.DummyChunkProvider;
import gregtech.api.util.world.DummySaveHandler;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityRotorHolder;
import gregtech.common.metatileentities.storage.MetaTileEntityQuantumExtender;
import gregtech.common.metatileentities.storage.MetaTileEntityQuantumStorageController;
import gregtech.common.pipelike.itempipe.longdistance.LDItemPipeType;
import gregtech.common.pipelike.itempipe.longdistance.MetaTileEntityLDItemEndpoint;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.profiler.Profiler;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldProviderSurface;
import net.minecraft.world.storage.MapStorage;
import net.minecraft.world.storage.WorldInfo;
import net.minecraftforge.event.world.WorldEvent;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

@ExtendWith(HeadlessMteTestExtension.class)
class MetaTileEntityReplacedLifecycleTest {
    private static final BlockPos ORIGIN = new BlockPos(0, 64, 0);
    private final TileWorld world = new TileWorld();
    private final MTEManager previousManager = GregTechAPI.mteManager;
    private IGregTechTileEntity holderAtUnload;
    @AfterEach
    void unloadWorld() {
        GregTechAPI.mteManager = previousManager;
        MultiblockWorldData.remove(world);
        TaskScheduler.onWorldUnload(new WorldEvent.Unload(world));
    }
    @Test
    void replacingAFormedPartInvalidatesItsControllerAndAllowsLateDetach() {
        var oldPart = new MetaTileEntityRotorHolder(new ResourceLocation("gregtech", "replacement_part"), 0) {
            @Override
            public void onUnload() {
                holderAtUnload = getHolder();
            }
        };
        var holder = world.place(ORIGIN.up(), oldPart);
        var controller = new Controller(oldPart);
        world.place(ORIGIN, controller);
        controller.checkStructurePattern();
        assertTrue(controller.isStructureFormed());
        assertSame(controller, oldPart.getController());
        holder.replace(oldPart.createMetaTileEntity(holder));
        assertFalse(controller.isStructureFormed());
        assertNull(oldPart.getController());
        assertSame(holder, holderAtUnload);
        oldPart.removeFromMultiBlock(controller);
    }
    @Test
    void quantumStorageRefreshesSamePositionReferencesAndResolvesAnInvalidCache() {
        var storage = new MetaTileEntityQuantumExtender(new ResourceLocation("gregtech", "replacement_storage"));
        var first = new MetaTileEntityQuantumStorageController(new ResourceLocation("gregtech", "replacement_controller"));
        var next = new MetaTileEntityQuantumStorageController(first.metaTileEntityId);
        var firstHolder = world.place(ORIGIN, first);
        world.place(ORIGIN.up(), storage);
        first.rebuildNetwork();
        assertSame(first, storage.getQuantumController());
        world.place(ORIGIN, next);
        next.rebuildNetwork();
        assertSame(next, storage.getQuantumController());
        storage.setConnected(first);
        firstHolder.invalidate();
        assertSame(next, storage.getQuantumController());
    }
    @Test
    void endpointRestoresItsNetworkLinkAfterNbtReplacement() {
        var input = new MetaTileEntityLDItemEndpoint(new ResourceLocation("gregtech", "replacement_endpoint"));
        var network = LDItemPipeType.INSTANCE.createNetwork(world);
        var output = new MetaTileEntityLDItemEndpoint(input.metaTileEntityId) {
            @Override
            public void invalidate() {
                assertTrue(isValid());
                assertNull(network.getActiveOutputIndex());
                super.invalidate();
            }
        };
        input.setFrontFacing(EnumFacing.WEST);
        output.setFrontFacing(EnumFacing.WEST);
        int distance = Math.max(2, LDItemPipeType.INSTANCE.getMinLength());
        world.place(BlockPos.ORIGIN, input);
        var holder = world.place(BlockPos.ORIGIN.east(distance), output);
        input.setIoType(IOType.INPUT);
        output.setIoType(IOType.OUTPUT);
        network.onPlaceEndpoint(input);
        network.onPlaceEndpoint(output);
        BlockPos.getAllInBox(BlockPos.ORIGIN.east(), holder.getPos().west()).forEach(network::onPlacePipe);
        assertSame(output, input.getLink());
        replaceFromNbt(holder, output);
        assertSame(holder.getMetaTileEntity(), input.getLink());
    }
    private static void replaceFromNbt(Holder holder, MetaTileEntity output) {
        MTEManager manager = mock(MTEManager.class, withSettings().mockMaker("mock-maker-inline"));
        MTERegistry registry = new MTERegistry("gregtech", 1);
        registry.register(0, output.metaTileEntityId, output);
        when(manager.getRegistry("gregtech")).thenReturn(registry);
        GregTechAPI.mteManager = manager;
        NBTTagCompound nbt = new NBTTagCompound();
        nbt.setInteger("x", holder.getPos().getX());
        nbt.setString("MetaId", output.metaTileEntityId.toString());
        nbt.setTag("MetaTileEntity", output.writeToNBT(new NBTTagCompound()));
        holder.readFromNBT(nbt);
    }
    private static final class Holder extends MetaTileEntityHolder {
        private void replace(MetaTileEntity machine) {
            setRawMetaTileEntity(machine);
        }
    }

    private static final class TileWorld extends World {
        private final Map<BlockPos, Holder> tiles = new HashMap<>();
        private TileWorld() {
            super(new DummySaveHandler(), new WorldInfo(new NBTTagCompound()), new WorldProviderSurface(),
                    new Profiler(), false);
            mapStorage = new MapStorage(null);
            chunkProvider = createChunkProvider();
        }
        @Override
        protected DummyChunkProvider createChunkProvider() {
            return new DummyChunkProvider(this);
        }
        @Override
        protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) {
            return true;
        }
        private Holder place(BlockPos pos, MetaTileEntity machine) {
            Holder holder = new Holder();
            holder.setWorld(this);
            holder.setPos(pos);
            holder.replace(machine);
            tiles.put(pos, holder);
            return holder;
        }
        @Override
        public Holder getTileEntity(BlockPos pos) {
            return tiles.get(pos);
        }
        @Override
        public IBlockState getBlockState(BlockPos pos) {
            return Blocks.STONE.getDefaultState();
        }
    }

    private static final class Controller extends MultiblockControllerBase {
        private final MetaTileEntityRotorHolder part;
        private Controller(MetaTileEntityRotorHolder part) {
            super(new ResourceLocation("gregtech", "replacement_controller"));
            this.part = part;
        }
        @Override
        public MetaTileEntity createMetaTileEntity(IGregTechTileEntity holder) {
            return new Controller(part);
        }
        @Override
        protected void updateFormedValid() {}
        @Override
        protected StructureDefinition<?> createStructureDefinition() {
            return DeclarativePatternBuilder.start()
                    .aisle("S", "P")
                    .self('S', Controller.class)
                    .where('P', Elements.metaTileEntities(part))
                    .buildStructureDefinition();
        }
    }
}
