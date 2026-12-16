package gregtech.common.metatileentities.storage;

import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.pipenet.longdist.ILDEndpoint;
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
import gregtech.testutil.LongDistanceTestWorld.Holder;
import gregtech.testutil.LongDistanceTestWorld.OneShotTickTile;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraftforge.event.world.ChunkEvent;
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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class LongDistanceUnloadAndReplacementTest {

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
    void chunkUnloadEventCutsOffCachedItemHandlerBeforeSave() {
        BlockPos posIn = new BlockPos(0, 64, 0), posOut = new BlockPos(16, 64, 0), targetPos = new BlockPos(17, 64, 0);
        ItemStackHandler chestInv = new ItemStackHandler(1);
        world.putTile(targetPos, new CapTile<>(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, chestInv), true);
        MetaTileEntityLDItemEndpoint epIn = new MetaTileEntityLDItemEndpoint(new ResourceLocation("gregtech", "u_in"));
        MetaTileEntityLDItemEndpoint epOut = new MetaTileEntityLDItemEndpoint(new ResourceLocation("gregtech", "u_out"));
        world.wirePair(LDItemPipeType.INSTANCE, posIn, epIn, posOut, epOut);

        IItemHandler cached = epIn.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.WEST);
        assertSame(cached, epIn.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.WEST));
        assertTrue(cached.insertItem(0, new ItemStack(Items.IRON_INGOT, 2), false).isEmpty());
        assertEquals(2, chestInv.getStackInSlot(0).getCount());

        LongDistanceEventHandler.onChunkUnload(new ChunkEvent.Unload(world.chunkAt(posIn, true)));
        assertTrue(world.isBlockLoaded(posIn, false) && epIn.isValid());
        assertEquals(0, cached.getSlots());
        assertEquals(3, cached.insertItem(0, new ItemStack(Items.IRON_INGOT, 3), false).getCount());
        assertEquals(2, chestInv.getStackInSlot(0).getCount());
        assertNull(epIn.getLink());
        assertNull(epOut.getLink());
        assertEquals(ILDEndpoint.IOType.INPUT.ordinal(), epIn.writeToNBT(new NBTTagCompound()).getByte("Type"));
    }

    @Test
    void chunkUnloadEventCutsOffCachedFluidHandlerAndTankPropertiesBeforeSave() {
        Fluid testFluid = RecipeUnitTestFixtures.testFluid("gt_unit_ld_unload_fluid");
        BlockPos posIn = new BlockPos(0, 64, 0), posOut = new BlockPos(16, 64, 0), targetPos = new BlockPos(17, 64, 0);
        FluidTank tank = new FluidTank(4000);
        world.putTile(targetPos, new CapTile<>(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, tank), true);
        MetaTileEntityLDFluidEndpoint epIn = new MetaTileEntityLDFluidEndpoint(new ResourceLocation("gregtech", "f_in"));
        MetaTileEntityLDFluidEndpoint epOut = new MetaTileEntityLDFluidEndpoint(new ResourceLocation("gregtech", "f_out"));
        world.wirePair(LDFluidPipeType.INSTANCE, posIn, epIn, posOut, epOut);

        IFluidHandler cached = epIn.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, EnumFacing.WEST);
        assertSame(cached, epIn.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, EnumFacing.WEST));
        assertEquals(500, cached.fill(new FluidStack(testFluid, 500), true));
        IFluidTankProperties prop = cached.getTankProperties()[0];
        assertEquals(4000, prop.getCapacity());

        LongDistanceEventHandler.onChunkUnload(new ChunkEvent.Unload(world.chunkAt(posOut, true)));
        assertTrue(world.isBlockLoaded(posOut, false));
        assertEquals(0, cached.fill(new FluidStack(testFluid, 500), true));
        assertEquals(0, cached.getTankProperties().length);
        assertEquals(4000, prop.getCapacity());
        assertEquals(500, prop.getContents().amount);
        assertFalse(prop.canFillFluidType(new FluidStack(testFluid, 500)));
        assertFalse(prop.canDrain());
        assertEquals(500, tank.getFluidAmount());
    }

    @Test
    void sameTickTargetReplacementRoutesToNewChestViaOfficialGetTileEntity() {
        BlockPos posIn = new BlockPos(0, 64, 0), posOut = new BlockPos(2, 64, 0), targetPos = new BlockPos(3, 64, 0);
        ItemStackHandler oldInv = new ItemStackHandler(1), newInv = new ItemStackHandler(1);
        CapTile<IItemHandler> oldTile = new CapTile<>(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, oldInv);
        CapTile<IItemHandler> newTile = new CapTile<>(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, newInv);
        world.putTile(targetPos, oldTile, true);
        MetaTileEntityLDItemEndpoint epIn = new MetaTileEntityLDItemEndpoint(new ResourceLocation("gregtech", "st_in"));
        MetaTileEntityLDItemEndpoint epOut = new MetaTileEntityLDItemEndpoint(new ResourceLocation("gregtech", "st_out"));
        world.wirePair(LDItemPipeType.INSTANCE, posIn, epIn, posOut, epOut);
        IItemHandler cached = epIn.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.WEST);

        world.addTileEntity(new OneShotTickTile(world, new BlockPos(5, 64, 0), () -> {
            oldTile.invalidate();
            world.setTileEntity(targetPos, newTile);
            assertTrue(cached.insertItem(0, new ItemStack(Items.IRON_INGOT, 4), false).isEmpty());
        }));
        world.updateEntities();
        assertTrue(oldInv.getStackInSlot(0).isEmpty());
        assertEquals(4, newInv.getStackInSlot(0).getCount());

        world.loadedChunks.remove(ChunkPos.asLong(targetPos.getX() >> 4, targetPos.getZ() >> 4));
        assertEquals(2, cached.insertItem(0, new ItemStack(Items.IRON_INGOT, 2), false).getCount());
    }

    @Test
    void spareRotationPreservesActivePairAndOnReplacedCleansUp() {
        BlockPos posIn = new BlockPos(0, 64, 0), posOut = new BlockPos(2, 64, 0), targetPos = new BlockPos(3, 64, 0);
        ItemStackHandler chestInv = new ItemStackHandler(1);
        world.putTile(targetPos, new CapTile<>(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, chestInv), true);
        MetaTileEntityLDItemEndpoint epIn = new MetaTileEntityLDItemEndpoint(new ResourceLocation("gregtech", "sp_in"));
        MetaTileEntityLDItemEndpoint epOut = new MetaTileEntityLDItemEndpoint(new ResourceLocation("gregtech", "sp_out"));
        Holder holderOut = world.wirePair(LDItemPipeType.INSTANCE, posIn, epIn, posOut, epOut);
        IItemHandler cached = epIn.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.WEST);

        MetaTileEntityLDItemEndpoint spare = new MetaTileEntityLDItemEndpoint(new ResourceLocation("gregtech", "spare"));
        world.placeMte(new BlockPos(1, 64, 1), spare, true);
        spare.setFrontFacing(EnumFacing.EAST);
        spare.setFrontFacing(EnumFacing.WEST);
        assertSame(epOut, epIn.getLink());
        assertTrue(cached.insertItem(0, new ItemStack(Items.IRON_INGOT, 2), false).isEmpty());

        MetaTileEntityLDItemEndpoint sameType = new MetaTileEntityLDItemEndpoint(new ResourceLocation("gregtech", "sp_out2"));
        sameType.setFrontFacing(EnumFacing.WEST);
        holderOut.replace(sameType);
        sameType.onLoad();
        assertSame(sameType, epIn.getLink());

        holderOut.replace(new DummyMte());
        assertNull(LongDistanceNetwork.get(world, posOut));
        assertNull(epIn.getLink());
        assertEquals(2, cached.insertItem(0, new ItemStack(Items.IRON_INGOT, 2), false).getCount());
    }

    @Test
    void voidingQuantumChestBehindLongDistanceVoidsOverflowOnDirectInsert() {
        BlockPos posIn = new BlockPos(0, 64, 0), posOut = new BlockPos(31, 64, 0), dstPos = new BlockPos(32, 64, 0);
        MetaTileEntityQuantumChest chest = QuantumStorageTestHarness.newChest();
        world.placeMte(dstPos, chest, true);
        chest.setFrontFacing(EnumFacing.NORTH);
        chest.setVoiding(true);
        int limit = chest.getTypeValue().getSlotLimit(1);
        assertTrue(chest.getTypeValue().insertItem(1, new ItemStack(Items.BUCKET, limit - 1), false).isEmpty());
        MetaTileEntityLDItemEndpoint epIn = new MetaTileEntityLDItemEndpoint(new ResourceLocation("gregtech", "qv_in"));
        MetaTileEntityLDItemEndpoint epOut = new MetaTileEntityLDItemEndpoint(new ResourceLocation("gregtech", "qv_out"));
        world.wirePair(LDItemPipeType.INSTANCE, posIn, epIn, posOut, epOut);
        IItemHandler linked = epIn.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.WEST);

        assertTrue(linked.insertItem(1, new ItemStack(Items.BUCKET, 2), false).isEmpty());
        assertEquals(limit, chest.getTypeValue().getStackInSlot(1).getCount());
    }

    private static final class DummyMte extends MetaTileEntity {
        private DummyMte() { super(new ResourceLocation("gregtech", "ld_dummy")); }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity h) { return new DummyMte(); }
    }
}
