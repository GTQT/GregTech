package gregtech.common.metatileentities.storage;

import gregtech.api.GregTechAPI;
import gregtech.api.metatileentity.MetaTileEntityHolder;
import gregtech.api.metatileentity.registry.MTEManager;
import gregtech.api.metatileentity.registry.MTERegistry;
import gregtech.api.pipenet.longdist.ILDEndpoint.IOType;
import gregtech.api.pipenet.longdist.LongDistanceNetwork;
import gregtech.api.util.TaskScheduler;
import gregtech.api.util.world.DummyChunkProvider;
import gregtech.api.util.world.DummySaveHandler;
import gregtech.common.pipelike.itempipe.longdistance.LDItemPipeType;
import gregtech.common.pipelike.itempipe.longdistance.MetaTileEntityLDItemEndpoint;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.profiler.Profiler;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldProviderSurface;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.storage.MapStorage;
import net.minecraft.world.storage.WorldInfo;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

@ExtendWith(HeadlessMteTestExtension.class)
class LongDistanceEndpointReplacementTest {
    private static final BlockPos INPUT_POS = new BlockPos(15, 64, 0);
    private static final ResourceLocation ENDPOINT_ID = new ResourceLocation("gregtech", "ld_replacement_endpoint");
    private final Fixture line = new Fixture();
    @AfterEach
    void unloadWorld() {
        TaskScheduler.onWorldUnload(new WorldEvent.Unload(line.world));
    }

    @Test
    void turningAwayRemovesOldPairAndInputCapability() {
        assertSame(line.output.endpoint(), line.input.endpoint().getLink());
        assertSame(line.inventory, line.capability(line.input.endpoint(), EnumFacing.WEST));
        line.output.endpoint().onUnload();
        line.network.onPlacePipe(INPUT_POS.north());
        line.world.onlyInputChunkLoaded = true;
        MetaTileEntityLDItemEndpoint replacement = replaceInput(line.input, EnumFacing.UP);
        assertNotSame(line.network, LongDistanceNetwork.get(line.world, INPUT_POS));
        LongDistanceNetwork east = LongDistanceNetwork.get(line.world, INPUT_POS.east());
        assertNotSame(east, LongDistanceNetwork.get(line.world, INPUT_POS.north()));
        assertSame(east, LongDistanceNetwork.get(line.world, line.output.getPos()));
        assertEquals(1, east.getEndpointAmount());
        assertEquals(IOType.NONE, replacement.getIoType());
        assertEquals(INPUT_POS, line.world.dirtyPos);
        assertNull(replacement.getLink());
        assertNull(line.network.getActiveInputPos());
        assertNull(line.network.getActiveOutputPos());
        assertNull(line.capability(replacement, EnumFacing.WEST));
    }

    @Test
    void unchangedFacingPreservesPairWithoutMarkingNetworkDirty() {
        assertSame(line.output.endpoint(), line.input.endpoint().getLink());
        LongDistanceNetwork.WorldData data = LongDistanceNetwork.WorldData.get(line.world);
        data.setDirty(false);
        MetaTileEntityLDItemEndpoint replacement = replaceInput(line.input, EnumFacing.WEST);
        assertFalse(data.isDirty());
        assertNull(line.world.dirtyPos);
        assertSame(line.network, LongDistanceNetwork.get(line.world, INPUT_POS));
        assertEquals(IOType.INPUT, replacement.getIoType());
        assertSame(line.output.endpoint(), replacement.getLink());
        assertSame(replacement, line.output.endpoint().getLink());
    }

    @Test
    void reversingFacingSwapsRoleAndInvalidatesTheOldPair() {
        assertSame(line.input.endpoint(), line.output.endpoint().getLink());
        MetaTileEntityLDItemEndpoint replacement = replaceInput(line.input, EnumFacing.EAST);
        assertSame(line.network, LongDistanceNetwork.get(line.world, INPUT_POS));
        assertEquals(IOType.OUTPUT, replacement.getIoType());
        assertEquals(INPUT_POS, line.world.dirtyPos);
        assertNull(line.network.getActiveInputPos());
        assertNull(line.network.getActiveOutputPos());
        assertNull(line.output.endpoint().getLink());
        assertNull(replacement.getLink());
    }

    private static MetaTileEntityLDItemEndpoint replaceInput(Holder input, EnumFacing facing) {
        MTEManager manager = mock(MTEManager.class, withSettings().mockMaker("mock-maker-inline"));
        MTERegistry registry = new MTERegistry("gregtech", 1);
        registry.register(0, ENDPOINT_ID, input.endpoint());
        when(manager.getRegistry("gregtech")).thenReturn(registry);
        MTEManager previous = GregTechAPI.mteManager;
        GregTechAPI.mteManager = manager;
        try {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setInteger("x", input.getPos().getX());
            tag.setInteger("y", input.getPos().getY());
            tag.setInteger("z", input.getPos().getZ());
            tag.setString("MetaId", ENDPOINT_ID.toString());
            tag.setString("CustomName", "replacement");
            NBTTagCompound endpointTag = input.endpoint().writeToNBT(new NBTTagCompound());
            endpointTag.setInteger("FrontFacing", facing.getIndex());
            tag.setTag("MetaTileEntity", endpointTag);
            input.readFromNBT(tag);
            return input.endpoint();
        } finally {
            GregTechAPI.mteManager = previous;
        }
    }

    private static final class Fixture {
        private final EndpointWorld world = new EndpointWorld();
        private final LongDistanceNetwork network = LDItemPipeType.INSTANCE.createNetwork(world);
        private final Holder input = new Holder(world, INPUT_POS, IOType.INPUT);
        private final Holder output;
        private final IItemHandler inventory = new ItemStackHandler(1);
        private Fixture() {
            int distance = Math.max(2, LDItemPipeType.INSTANCE.getMinLength());
            output = new Holder(world, INPUT_POS.east(distance), IOType.OUTPUT);
            for (int x = 1; x < distance; x++) {
                network.onPlacePipe(INPUT_POS.east(x));
            }
            network.onPlaceEndpoint(input.endpoint());
            network.onPlaceEndpoint(output.endpoint());
        }
        private IItemHandler capability(MetaTileEntityLDItemEndpoint endpoint, EnumFacing side) {
            ICapabilityProvider remote = mock(ICapabilityProvider.class);
            when(remote.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.WEST))
                    .thenReturn(inventory);
            return MetaTileEntityLongDistanceEndpoint.resolveLinkedCapability(
                    true, side, endpoint.getFrontFacing(), endpoint.isInput(),
                    CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, endpoint::getLink,
                    MetaTileEntityLongDistanceEndpoint::isTargetBlockLoaded, (linked, face) -> remote,
                    handler -> handler, null);
        }
    }

    private static final class Holder extends MetaTileEntityHolder {
        private Holder(World world, BlockPos pos, IOType role) {
            setWorld(world);
            setPos(pos);
            MetaTileEntityLDItemEndpoint endpoint = new MetaTileEntityLDItemEndpoint(ENDPOINT_ID);
            NBTTagCompound tag = endpoint.writeToNBT(new NBTTagCompound());
            tag.setInteger("FrontFacing", EnumFacing.WEST.getIndex());
            tag.setByte("Type", (byte) role.ordinal());
            endpoint.readFromNBT(tag);
            setRawMetaTileEntity(endpoint);
        }
        private MetaTileEntityLDItemEndpoint endpoint() {
            return (MetaTileEntityLDItemEndpoint) getMetaTileEntity();
        }
    }

    private static final class EndpointWorld extends World {
        private boolean onlyInputChunkLoaded;
        private BlockPos dirtyPos;
        private EndpointWorld() {
            super(new DummySaveHandler(), new WorldInfo(new NBTTagCompound()), new WorldProviderSurface(),
                    new Profiler(), false);
            mapStorage = new MapStorage(null);
            chunkProvider = createChunkProvider();
        }
        @Override
        protected DummyChunkProvider createChunkProvider() {
            return new DummyChunkProvider(this) {
                @Override
                public Chunk provideChunk(int x, int z) {
                    throw new AssertionError("Unexpected chunk fetch at " + x + ", " + z);
                }
            };
        }
        @Override
        protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) {
            return !onlyInputChunkLoaded || (x == 0 && z == 0);
        }
        @Override
        public void markChunkDirty(BlockPos pos, TileEntity tile) {
            assertNull(dirtyPos);
            assertEquals(INPUT_POS, pos);
            dirtyPos = pos;
        }
    }
}
