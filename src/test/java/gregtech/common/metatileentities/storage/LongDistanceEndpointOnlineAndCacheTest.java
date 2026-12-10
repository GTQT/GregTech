package gregtech.common.metatileentities.storage;

import gregtech.api.pipenet.longdist.ILDEndpoint;
import gregtech.api.pipenet.longdist.LongDistanceNetwork;
import gregtech.api.util.TaskScheduler;
import gregtech.common.pipelike.itempipe.longdistance.LDItemPipeType;
import gregtech.common.pipelike.itempipe.longdistance.MetaTileEntityLDItemEndpoint;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.LongDistanceTestWorld;
import gregtech.testutil.LongDistanceTestWorld.CapTile;
import gregtech.testutil.LongDistanceTestWorld.CapabilityScope;
import gregtech.testutil.LongDistanceTestWorld.OneShotTickTile;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class LongDistanceEndpointOnlineAndCacheTest {

    private LongDistanceTestWorld world;
    private CapabilityScope capScope;

    @BeforeEach
    void setUp() {
        capScope = new CapabilityScope();
        world = new LongDistanceTestWorld(false);
    }

    @AfterEach
    void tearDown() {
        LongDistanceNetwork.WorldData.onWorldUnload(world);
        TaskScheduler.onWorldUnload(new WorldEvent.Unload(world));
        capScope.close();
    }

    @Test
    void sameTickSetTileEntityRejectsStaleOutputAndInputHoldersBeforeFlush() {
        BlockPos posIn1 = new BlockPos(0, 64, 0), posOut1 = new BlockPos(2, 64, 0);
        BlockPos posIn2 = new BlockPos(0, 64, 4), posOut2 = new BlockPos(2, 64, 4);
        ItemStackHandler inv1 = new ItemStackHandler(1), inv2 = new ItemStackHandler(1);
        world.putTile(new BlockPos(3, 64, 0), capTile(inv1), true);
        world.putTile(new BlockPos(3, 64, 4), capTile(inv2), true);
        MetaTileEntityLDItemEndpoint in1 = itemEp("st1_in"), out1 = itemEp("st1_out");
        MetaTileEntityLDItemEndpoint in2 = itemEp("st2_in"), out2 = itemEp("st2_out");
        world.wirePair(LDItemPipeType.INSTANCE, posIn1, in1, posOut1, out1);
        world.wirePair(LDItemPipeType.INSTANCE, posIn2, in2, posOut2, out2);
        IItemHandler h1 = in1.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.WEST);
        IItemHandler h2 = in2.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.WEST);
        assertSame(out1, in1.getLink());
        assertSame(out2, in2.getLink());

        AtomicBoolean ran = new AtomicBoolean();
        world.addTileEntity(new OneShotTickTile(world, new BlockPos(5, 64, 0), () -> {
            ran.set(true);
            world.setTileEntity(posOut1, capTile(new ItemStackHandler(1)));
            assertTrue(out1.isValid() && !out1.isEndpointOnline() && in1.getLink() == null);
            assertEquals(3, h1.insertItem(0, new ItemStack(Items.IRON_INGOT, 3), false).getCount());
            world.setTileEntity(posIn2, capTile(new ItemStackHandler(1)));
            assertTrue(in2.isValid() && !in2.isEndpointOnline() && in2.getLink() == null);
            assertEquals(3, h2.insertItem(0, new ItemStack(Items.IRON_INGOT, 3), false).getCount());
        }));
        world.updateEntities();
        assertTrue(ran.get() && inv1.getStackInSlot(0).isEmpty() && inv2.getStackInSlot(0).isEmpty());
    }

    @Test
    void unloadingEndpointChunkFailsOnlineCheckWithoutCallingWorldGetTileEntity() {
        BlockPos posIn = new BlockPos(0, 64, 0), posOut = new BlockPos(31, 64, 0);
        MetaTileEntityLDItemEndpoint epIn = itemEp("uc_in"), epOut = itemEp("uc_out");
        world.wirePair(LDItemPipeType.INSTANCE, posIn, epIn, posOut, epOut);
        assertSame(epOut, epIn.getLink());

        world.forbidGetTileEntityInChunk(posOut);
        world.chunkAt(posOut, false).onUnload();
        assertTrue(world.isBlockLoaded(posOut, false));
        assertFalse(epOut.isEndpointOnline());
        assertNull(epIn.getLink());
    }

    @Test
    void getLinkUsesHotPathCacheAndClearsOnRotationRoleAndConflict() {
        BlockPos posIn = new BlockPos(0, 64, 0), pipePos = new BlockPos(1, 64, 0), posOut = new BlockPos(2, 64, 0);
        MetaTileEntityLDItemEndpoint epIn = itemEp("hc_in"), epOut = itemEp("hc_out");
        world.wirePair(LDItemPipeType.INSTANCE, posIn, epIn, posOut, epOut);
        assertSame(epOut, epIn.getLink());

        int before = world.loadDataCalls;
        assertSame(epOut, epIn.getLink());
        assertSame(epOut, epIn.getLink());
        assertEquals(before, world.loadDataCalls);

        epOut.setFrontFacing(EnumFacing.NORTH);
        assertNull(epIn.getLink());
        epOut.setFrontFacing(EnumFacing.WEST);
        assertSame(epOut, epIn.getLink());

        epOut.setIoType(ILDEndpoint.IOType.INPUT);
        assertNull(epIn.getLink());
        epOut.setIoType(ILDEndpoint.IOType.OUTPUT);
        assertSame(epOut, epIn.getLink());

        LongDistanceNetwork.get(world, pipePos).onPlacePipe(posIn.offset(EnumFacing.WEST));
        epIn.onNeighborChanged();
        assertNull(epIn.getLink());
    }

    @Test
    void getLinkClearsOnThirdEndpointPipeRemovalAndChunkUnload() {
        BlockPos posIn = new BlockPos(0, 64, 0), pipePos = new BlockPos(1, 64, 0), posOut = new BlockPos(2, 64, 0);
        MetaTileEntityLDItemEndpoint epIn = itemEp("tm_in"), epOut = itemEp("tm_out"), ep3 = itemEp("tm_3");
        world.wirePair(LDItemPipeType.INSTANCE, posIn, epIn, posOut, epOut);
        assertSame(epOut, epIn.getLink());

        epOut.onChunkUnloading();
        assertNull(epIn.getLink());
        epOut.onLoad();
        assertSame(epOut, epIn.getLink());

        world.placeMte(new BlockPos(1, 64, 1), ep3, true);
        ep3.setFrontFacing(EnumFacing.NORTH);
        assertNull(epIn.getLink());
        ep3.onRemoval();
        assertSame(epOut, epIn.getLink());

        LongDistanceNetwork.get(world, pipePos).onRemovePipe(pipePos);
        assertNull(epIn.getLink());
    }

    private static MetaTileEntityLDItemEndpoint itemEp(String name) {
        return new MetaTileEntityLDItemEndpoint(new ResourceLocation("gregtech", name));
    }

    private static CapTile<IItemHandler> capTile(ItemStackHandler handler) {
        return new CapTile<>(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, handler);
    }
}
