package gregtech.api.mui.sync;

import gregtech.api.capability.impl.FilteredFluidHandler;
import gregtech.api.modules.IModuleManager;
import gregtech.testutil.FluidSyncTestFixtures;
import gregtech.testutil.FluidSyncTestFixtures.FluidSlotRig;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.FluidTankInfo;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.IFluidTank;
import net.minecraftforge.fluids.capability.templates.FluidHandlerItemStack;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static gregtech.api.mui.sync.GTFluidSyncHandler.TRY_CLICK_CONTAINER;
import static gregtech.testutil.FluidSyncTestFixtures.bucketStack;
import static gregtech.testutil.FluidSyncTestFixtures.fluidAmount;
import static gregtech.testutil.FluidSyncTestFixtures.fluidCell;
import static gregtech.testutil.FluidSyncTestFixtures.mouseBuf;
import static gregtech.testutil.FluidSyncTestFixtures.partialFillTank;
import static gregtech.testutil.FluidSyncTestFixtures.totalFluid;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;

class GTFluidSyncHandlerSettlementEdgeTest {

    private static IModuleManager previousModuleManager;

    @BeforeAll
    static void setUp() { previousModuleManager = RecipeUnitTestFixtures.initHeadless(); }

    @AfterAll
    static void tearDown() { RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager); }

    @Test
    void filteredTankPartialDrainAndLyingFillRollBackViaInternal() {
        FilteredFluidHandler lyingTank = new FilteredFluidHandler(
                new FluidStack(FluidRegistry.WATER, 2000), 4000).setFilter(f -> false);
        Item lying = FluidSyncTestFixtures.registerFluidHandlerItem("test_lying_fill_edge",
                s -> new FluidHandlerItemStack(s, 1000) {
                    @Override public int fill(FluidStack r, boolean doFill) { return doFill ? 0 : super.fill(r, false); }
                });
        FluidSlotRig lyingRig = new FluidSlotRig(lyingTank, fluidCell(lying, null, 2), 1);
        int beforeLying = totalFluid(lyingTank, lyingRig.player, FluidRegistry.WATER);
        lyingRig.handler.readOnServer(TRY_CLICK_CONTAINER, mouseBuf(0));
        assertEquals(2000, lyingTank.getFluidAmount());
        assertEquals(beforeLying, totalFluid(lyingTank, lyingRig.player, FluidRegistry.WATER));
        FilteredFluidHandler partialDrain = new FilteredFluidHandler(
                new FluidStack(FluidRegistry.WATER, 2000), 4000) {
            @Override public FluidStack drain(int maxDrain, boolean doDrain) {
                return doDrain ? super.drain(Math.min(maxDrain, 500), true) : super.drain(maxDrain, false);
            }
        }.setFilter(f -> false);
        FluidSlotRig drainRig = new FluidSlotRig(partialDrain, bucketStack(null, 1), 0);
        int beforeDrain = totalFluid(partialDrain, drainRig.player, FluidRegistry.WATER);
        drainRig.handler.readOnServer(TRY_CLICK_CONTAINER, mouseBuf(0));
        assertEquals(2000, partialDrain.getFluidAmount());
        assertEquals(beforeDrain, totalFluid(partialDrain, drainRig.player, FluidRegistry.WATER));
    }

    @Test
    void typeGatedFillTankRollsBackViaDrainInternal() {
        FluidTank noDrainTypeFill = new FluidTank(new FluidStack(FluidRegistry.WATER, 1000), 4000) {
            @Override public boolean canDrainFluidType(FluidStack f) { return false; }
            @Override public int fill(FluidStack r, boolean doFill) {
                return doFill ? super.fill(new FluidStack(r, Math.min(r.amount, 500)), true) : super.fill(r, false);
            }
        };
        FluidSlotRig fillRig = new FluidSlotRig(noDrainTypeFill, bucketStack(FluidRegistry.WATER, 1), 0);
        int beforeFill = totalFluid(noDrainTypeFill, fillRig.player, FluidRegistry.WATER);
        fillRig.handler.readOnServer(TRY_CLICK_CONTAINER, mouseBuf(0));
        assertEquals(1000, noDrainTypeFill.getFluidAmount());
        assertEquals(beforeFill, totalFluid(noDrainTypeFill, fillRig.player, FluidRegistry.WATER));
    }

    @Test
    void nonFluidTankUnrecoverableRollbackDoesNotCrashAndPreservesCursor() {
        IFluidTank nonFluidTank = new IFluidTank() {
            private final FluidTank backing = new FluidTank(new FluidStack(FluidRegistry.WATER, 1000), 4000);
            @Override public FluidStack getFluid() { return backing.getFluid(); }
            @Override public int getFluidAmount() { return backing.getFluidAmount(); }
            @Override public int getCapacity() { return backing.getCapacity(); }
            @Override public FluidTankInfo getInfo() { return backing.getInfo(); }
            @Override public int fill(FluidStack r, boolean doFill) {
                return doFill ? backing.fill(new FluidStack(r, Math.min(r.amount, 500)), true) : backing.fill(r, false);
            }
            @Override public FluidStack drain(int maxDrain, boolean doDrain) { return null; }
        };
        FluidSlotRig rig = new FluidSlotRig(nonFluidTank, bucketStack(FluidRegistry.WATER, 1), 0);
        rig.handler.readOnServer(TRY_CLICK_CONTAINER, mouseBuf(0));
        assertEquals(1500, nonFluidTank.getFluidAmount());
        assertEquals(1000, fluidAmount(rig.player.inventory.getItemStack(), FluidRegistry.WATER));
        assertEquals(0, rig.setCursorCalls);
    }

    @Test
    void tryClickContainerReturnValueIsCleanCopyAndNeverZeroedOrAliased() {
        FluidTank normal = new FluidTank(new FluidStack(FluidRegistry.WATER, 1000), 4000);
        FluidSlotRig drainRig = new FluidSlotRig(normal, fluidCell(null, 3), 1);
        ItemStack drainRet = drainRig.handler.tryClickContainer(true);
        assertFalse(drainRet.isEmpty());
        assertEquals(1, drainRet.getCount());
        assertEquals(1000, fluidAmount(drainRet, FluidRegistry.WATER));
        FluidTank splitTank = partialFillTank(1500);
        FluidSlotRig dropRig = new FluidSlotRig(splitTank, fluidCell(FluidRegistry.WATER, 2), 0);
        ItemStack splitRet = dropRig.handler.tryClickContainer(true);
        assertFalse(splitRet.isEmpty());
        assertEquals(1, splitRet.getCount());
        assertNotSame(dropRig.player.capturedDrops.get(0).getItem(), splitRet);
        assertEquals(1, dropRig.setCursorCalls);
    }

    @Test
    void multiCountPartialContainerOutputIsClampedToOneAndConservesTotal() {
        FluidTank tank = partialFillTank(1500);
        Item multiCountItem = FluidSyncTestFixtures.registerFluidHandlerItem("test_multicount_partial_edge",
                s -> new FluidHandlerItemStack(s, 1000) {
                    @Override public ItemStack getContainer() {
                        FluidStack f = getFluid();
                        if (f != null && f.amount > 0 && f.amount < 1000) container.setCount(2);
                        return container;
                    }
                });
        FluidSlotRig rig = new FluidSlotRig(tank, fluidCell(multiCountItem, FluidRegistry.WATER, 3), 2);
        int before = totalFluid(tank, rig.player, FluidRegistry.WATER);
        rig.handler.readOnServer(TRY_CLICK_CONTAINER, mouseBuf(0));
        assertEquals(1500, tank.getFluidAmount());
        assertEquals(1, rig.player.inventory.getItemStack().getCount());
        assertEquals(1000, fluidAmount(rig.player.inventory.getItemStack(), FluidRegistry.WATER));
        assertEquals(1, rig.player.inventory.mainInventory.get(1).getCount());
        assertEquals(500, fluidAmount(rig.player.inventory.mainInventory.get(1), FluidRegistry.WATER));
        assertEquals(1, rig.setCursorCalls);
        assertEquals(before, totalFluid(tank, rig.player, FluidRegistry.WATER));
    }

    @Test
    void voidingTankAcceptsAtomicBucketAndFullVoidingTankVoidsWithoutWipingStack() {
        FluidTank voiding = new FluidTank(new FluidStack(FluidRegistry.WATER, 3500), 4000) {
            @Override public int fill(FluidStack r, boolean doFill) {
                if (r == null || (fluid != null && !fluid.isFluidEqual(r))) return 0;
                super.fill(r, doFill);
                return r.amount;
            }
        };
        FluidSlotRig partialRig = new FluidSlotRig(voiding, bucketStack(FluidRegistry.WATER, 1), 0);
        partialRig.handler.readOnServer(TRY_CLICK_CONTAINER, mouseBuf(0));
        assertEquals(4000, voiding.getFluidAmount());
        assertNull(FluidUtil.getFluidContained(partialRig.player.inventory.getItemStack()));
        assertEquals(1, partialRig.setCursorCalls);
        FluidSlotRig fullVoidRig = new FluidSlotRig(voiding, bucketStack(FluidRegistry.WATER, 3), 1);
        fullVoidRig.handler.readOnServer(TRY_CLICK_CONTAINER, mouseBuf(0));
        assertEquals(4000, voiding.getFluidAmount());
        assertEquals(2, fullVoidRig.player.inventory.getItemStack().getCount());
        assertEquals(1, fullVoidRig.player.inventory.mainInventory.get(0).getCount());
        assertNull(FluidUtil.getFluidContained(fullVoidRig.player.inventory.mainInventory.get(0)));
        FluidTank normalFull = new FluidTank(new FluidStack(FluidRegistry.WATER, 4000), 4000);
        FluidSlotRig rejectRig = new FluidSlotRig(normalFull, bucketStack(FluidRegistry.WATER, 1), 0);
        rejectRig.handler.readOnServer(TRY_CLICK_CONTAINER, mouseBuf(0));
        assertEquals(1000, fluidAmount(rejectRig.player.inventory.getItemStack(), FluidRegistry.WATER));
        assertEquals(0, rejectRig.setCursorCalls);
    }
}
