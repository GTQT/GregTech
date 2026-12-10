package gregtech.common.metatileentities.storage;

import gregtech.api.pipenet.longdist.LongDistanceNetwork;
import gregtech.api.util.TaskScheduler;
import gregtech.common.pipelike.fluidpipe.longdistance.LDFluidPipeType;
import gregtech.common.pipelike.fluidpipe.longdistance.MetaTileEntityLDFluidEndpoint;
import gregtech.common.pipelike.itempipe.longdistance.LDItemPipeType;
import gregtech.common.pipelike.itempipe.longdistance.MetaTileEntityLDItemEndpoint;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.LongDistanceTestWorld;
import gregtech.testutil.LongDistanceTestWorld.CapTile;
import gregtech.testutil.LongDistanceTestWorld.CapabilityScope;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidTankProperties;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class LongDistanceCrossChunkUnloadTest {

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
    void crossChunkNeighborOnUnloadRejectsCachedItemInsert() {
        BlockPos posIn = new BlockPos(0, 64, 0), posOut = new BlockPos(31, 64, 0), targetPos = new BlockPos(32, 64, 0);
        ItemStackHandler chestInv = new ItemStackHandler(1);
        CapTile<IItemHandler> chestTile = new CapTile<>(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, chestInv);
        world.putTile(targetPos, chestTile, true);
        MetaTileEntityLDItemEndpoint epIn = new MetaTileEntityLDItemEndpoint(new ResourceLocation("gregtech", "cc_in"));
        MetaTileEntityLDItemEndpoint epOut = new MetaTileEntityLDItemEndpoint(new ResourceLocation("gregtech", "cc_out"));
        world.wirePair(LDItemPipeType.INSTANCE, posIn, epIn, posOut, epOut);

        IItemHandler cached = epIn.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.WEST);
        assertTrue(cached.insertItem(0, new ItemStack(Items.IRON_INGOT, 2), false).isEmpty());
        assertEquals(2, chestInv.getStackInSlot(0).getCount());

        Chunk targetChunk = world.chunkAt(targetPos, false);
        targetChunk.onUnload();
        assertTrue(world.isBlockLoaded(targetPos, false));
        assertFalse(targetChunk.isLoaded());
        assertFalse(chestTile.isInvalid());
        assertTrue(epOut.isEndpointOnline() && MetaTileEntityLongDistanceEndpoint.isTargetBlockLoaded(epOut, posOut));
        assertFalse(MetaTileEntityLongDistanceEndpoint.isTargetBlockLoaded(epOut, targetPos));
        assertEquals(0, cached.getSlots());
        assertEquals(3, cached.insertItem(0, new ItemStack(Items.IRON_INGOT, 3), false).getCount());
        assertEquals(2, chestInv.getStackInSlot(0).getCount());
    }

    @Test
    void crossChunkNeighborOnUnloadRejectsCachedFluidFillAndTankProperties() {
        Fluid testFluid = RecipeUnitTestFixtures.testFluid("gt_unit_ld_cross_chunk_unload_fluid");
        BlockPos posIn = new BlockPos(0, 64, 0), posOut = new BlockPos(31, 64, 0), targetPos = new BlockPos(32, 64, 0);
        FluidTank tank = new FluidTank(4000);
        CapTile<IFluidHandler> tankTile = new CapTile<>(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, tank);
        world.putTile(targetPos, tankTile, true);
        MetaTileEntityLDFluidEndpoint epIn = new MetaTileEntityLDFluidEndpoint(new ResourceLocation("gregtech", "ccf_in"));
        MetaTileEntityLDFluidEndpoint epOut = new MetaTileEntityLDFluidEndpoint(new ResourceLocation("gregtech", "ccf_out"));
        world.wirePair(LDFluidPipeType.INSTANCE, posIn, epIn, posOut, epOut);

        IFluidHandler cached = epIn.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, EnumFacing.WEST);
        assertEquals(500, cached.fill(new FluidStack(testFluid, 500), true));
        IFluidTankProperties prop = cached.getTankProperties()[0];
        assertEquals(4000, prop.getCapacity());

        Chunk targetChunk = world.chunkAt(targetPos, false);
        targetChunk.onUnload();
        assertTrue(world.isBlockLoaded(targetPos, false));
        assertFalse(targetChunk.isLoaded());
        assertFalse(tankTile.isInvalid());
        assertTrue(epOut.isEndpointOnline());
        assertFalse(MetaTileEntityLongDistanceEndpoint.isTargetBlockLoaded(epOut, targetPos));
        assertEquals(0, cached.fill(new FluidStack(testFluid, 500), true));
        assertEquals(0, cached.getTankProperties().length);
        assertEquals(4000, prop.getCapacity());
        assertEquals(500, prop.getContents().amount);
        assertFalse(prop.canFillFluidType(new FluidStack(testFluid, 500)));
        assertFalse(prop.canDrain());
        assertEquals(500, tank.getFluidAmount());
    }

    @Test
    void crossChunkNeighborOnUnloadNeverCallsWorldGetTileEntity() {
        LongDistanceTestWorld strictWorld = new LongDistanceTestWorld(false);
        try {
            BlockPos posIn = new BlockPos(0, 64, 0), posOut = new BlockPos(31, 64, 0), targetPos = new BlockPos(32, 64, 0);
            strictWorld.putTile(targetPos, new CapTile<>(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY,
                    new ItemStackHandler(1)), true);
            MetaTileEntityLDItemEndpoint epIn = new MetaTileEntityLDItemEndpoint(new ResourceLocation("gregtech", "ccs_in"));
            MetaTileEntityLDItemEndpoint epOut = new MetaTileEntityLDItemEndpoint(new ResourceLocation("gregtech", "ccs_out"));
            strictWorld.wirePair(LDItemPipeType.INSTANCE, posIn, epIn, posOut, epOut);

            IItemHandler cached = epIn.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.WEST);
            strictWorld.forbidGetTileEntityInChunk(targetPos);
            Chunk targetChunk = strictWorld.chunkAt(targetPos, false);
            targetChunk.onUnload();
            assertTrue(strictWorld.isBlockLoaded(targetPos, false));
            assertFalse(targetChunk.isLoaded());
            assertEquals(0, cached.getSlots());
            assertEquals(2, cached.insertItem(0, new ItemStack(Items.IRON_INGOT, 2), false).getCount());
        } finally {
            LongDistanceNetwork.WorldData.onWorldUnload(strictWorld);
            TaskScheduler.onWorldUnload(new WorldEvent.Unload(strictWorld));
        }
    }
}
