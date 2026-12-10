package gregtech.api.mui.sync;

import gregtech.api.capability.impl.FilteredFluidHandler;
import gregtech.api.modules.IModuleManager;
import gregtech.testutil.FluidSyncTestFixtures;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.IFluidTank;
import net.minecraftforge.fluids.capability.templates.FluidHandlerItemStack;
import net.minecraftforge.fluids.capability.templates.FluidHandlerItemStackSimple;

import com.cleanroommc.modularui.api.IPacketWriter;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static gregtech.api.mui.sync.GTFluidSyncHandler.TRY_CLICK_CONTAINER;
import static gregtech.testutil.FluidSyncTestFixtures.fluidCell;
import static gregtech.testutil.FluidSyncTestFixtures.mouseBuf;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class GTFluidSyncHandlerTransferGuardTest {

    private static IModuleManager previousModuleManager;
    private static Item bucketItem;
    private static Item overdrainingItem;

    @BeforeAll
    static void setUp() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
        bucketItem = FluidSyncTestFixtures.registerFluidHandlerItem("test_bucket_guard",
                s -> new FluidHandlerItemStackSimple.SwapEmpty(s, new ItemStack(Items.BUCKET), 1000));
        overdrainingItem = FluidSyncTestFixtures.registerFluidHandlerItem("test_overdrain_guard",
                s -> new FluidHandlerItemStack(s, 1000) {
                    @Override public FluidStack drain(int maxDrain, boolean doDrain) { return super.drain(1000, doDrain); }
                });
    }

    @AfterAll
    static void tearDown() { RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager); }

    @Test
    void rejectingEmptyTankPreservesWaterBucketAndEmitsNoCursorPacket() {
        IFluidTank steamOnlyTank = new FilteredFluidHandler(64000).setFilter(fluid -> false);
        GuardRig rig = new GuardRig(steamOnlyTank, fluidCell(bucketItem, FluidRegistry.WATER, 1));
        rig.handler.readOnServer(TRY_CLICK_CONTAINER, mouseBuf(0));
        assertEquals(0, steamOnlyTank.getFluidAmount());
        assertEquals(bucketItem, rig.player.inventory.getItemStack().getItem());
        assertEquals(1000, FluidUtil.getFluidContained(rig.player.inventory.getItemStack()).amount);
        assertEquals(0, rig.setCursorCalls);
    }

    @Test
    void partialCapacityTankRejectsWaterBucketAndOverdrainingContainer() {
        FluidTank tank = new FluidTank(new FluidStack(FluidRegistry.WATER, 500), 1000);
        GuardRig bucketRig = new GuardRig(tank, fluidCell(bucketItem, FluidRegistry.WATER, 1));
        bucketRig.handler.readOnServer(TRY_CLICK_CONTAINER, mouseBuf(0));
        assertEquals(500, tank.getFluidAmount());
        assertEquals(bucketItem, bucketRig.player.inventory.getItemStack().getItem());
        assertEquals(0, bucketRig.setCursorCalls);
        GuardRig overRig = new GuardRig(tank, fluidCell(overdrainingItem, FluidRegistry.WATER, 1));
        overRig.handler.readOnServer(TRY_CLICK_CONTAINER, mouseBuf(0));
        assertEquals(500, tank.getFluidAmount());
        assertEquals(1000, FluidUtil.getFluidContained(overRig.player.inventory.getItemStack()).amount);
        assertEquals(0, overRig.setCursorCalls);
    }

    @Test
    void voidingTankOverfillAndTryFillAllRespectAcceptedCapacity() {
        FluidTank voidingTank = new FluidTank(new FluidStack(FluidRegistry.WATER, 3500), 4000) {
            @Override public int fill(FluidStack resource, boolean doFill) {
                if (resource == null || (fluid != null && !fluid.isFluidEqual(resource))) return 0;
                super.fill(resource, doFill);
                return resource.amount;
            }
        };
        GuardRig voidRig = new GuardRig(voidingTank, fluidCell(overdrainingItem, FluidRegistry.WATER, 1));
        voidRig.handler.readOnServer(TRY_CLICK_CONTAINER, mouseBuf(0));
        assertEquals(4000, voidingTank.getFluidAmount());
        assertNull(FluidUtil.getFluidContained(voidRig.player.inventory.getItemStack()));
        FluidTank cappedTank = new FluidTank(4000) {
            @Override public int fill(FluidStack r, boolean doFill) {
                return super.fill(r == null ? null : new FluidStack(r, Math.min(r.amount, 2000)), doFill);
            }
        };
        GuardRig capRig = new GuardRig(cappedTank, fluidCell(FluidRegistry.WATER, 3));
        capRig.handler.readOnServer(TRY_CLICK_CONTAINER, mouseBuf(0));
        assertEquals(2000, cappedTank.getFluidAmount());
        assertEquals(1, capRig.player.inventory.getItemStack().getCount());
        assertEquals(1000, FluidUtil.getFluidContained(capRig.player.inventory.getItemStack()).amount);
    }

    @Test
    void partialCommitOnFillPreservesUnconsumedCellsAndRejectsShortBucket() {
        FluidTank oneCellOnCommit = new FluidTank(4000) {
            @Override public int fill(FluidStack r, boolean doFill) {
                if (r == null) return 0;
                return doFill ? super.fill(new FluidStack(r, Math.min(r.amount, 1000)), true) : super.fill(r, false);
            }
        };
        GuardRig cellsRig = new GuardRig(oneCellOnCommit, fluidCell(FluidRegistry.WATER, 3));
        cellsRig.player.inventory.mainInventory.set(0, ItemStack.EMPTY);
        cellsRig.handler.readOnServer(TRY_CLICK_CONTAINER, mouseBuf(0));
        assertEquals(1000, oneCellOnCommit.getFluidAmount());
        assertEquals(2, cellsRig.player.inventory.getItemStack().getCount());
        assertEquals(1000, FluidUtil.getFluidContained(cellsRig.player.inventory.getItemStack()).amount);
        assertEquals(1, cellsRig.player.inventory.mainInventory.get(0).getCount());
        assertNull(FluidUtil.getFluidContained(cellsRig.player.inventory.mainInventory.get(0)));
        FluidTank halfOnCommit = new FluidTank(4000) {
            @Override public int fill(FluidStack r, boolean doFill) {
                if (r == null) return 0;
                return doFill ? super.fill(new FluidStack(r, Math.min(r.amount, 500)), true) : super.fill(r, false);
            }
        };
        GuardRig bucketRig = new GuardRig(halfOnCommit, fluidCell(bucketItem, FluidRegistry.WATER, 1));
        bucketRig.handler.readOnServer(TRY_CLICK_CONTAINER, mouseBuf(0));
        assertEquals(bucketItem, bucketRig.player.inventory.getItemStack().getItem());
        assertEquals(1000, FluidUtil.getFluidContained(bucketRig.player.inventory.getItemStack()).amount);
        assertEquals(0, bucketRig.setCursorCalls);
    }

    @Test
    void drainTankIntoStackGuardsAgainstRefusedOrFailedDrain() {
        FluidTank noDrain = new FluidTank(new FluidStack(FluidRegistry.WATER, 2000), 4000);
        noDrain.setCanDrain(false);
        GuardRig refusedRig = new GuardRig(noDrain, fluidCell(bucketItem, null, 1));
        refusedRig.handler.readOnServer(TRY_CLICK_CONTAINER, mouseBuf(0));
        assertEquals(2000, noDrain.getFluidAmount());
        assertNull(FluidUtil.getFluidContained(refusedRig.player.inventory.getItemStack()));
        assertEquals(0, refusedRig.setCursorCalls);
        FluidTank nullOnCommit = new FluidTank(new FluidStack(FluidRegistry.WATER, 2000), 4000) {
            @Override public FluidStack drain(int maxDrain, boolean doDrain) {
                return doDrain ? null : super.drain(maxDrain, false);
            }
        };
        GuardRig brokenRig = new GuardRig(nullOnCommit, fluidCell(bucketItem, null, 1));
        brokenRig.handler.readOnServer(TRY_CLICK_CONTAINER, mouseBuf(0));
        assertEquals(2000, nullOnCommit.getFluidAmount());
        assertNull(FluidUtil.getFluidContained(brokenRig.player.inventory.getItemStack()));
        assertEquals(0, brokenRig.setCursorCalls);
    }

    private static final class GuardRig {
        final EntityPlayer player = FluidSyncTestFixtures.newPlayer(false);
        final PanelSyncManager syncManager = Mockito.mock(PanelSyncManager.class);
        final GTFluidSyncHandler handler;
        int setCursorCalls;

        GuardRig(IFluidTank tank, ItemStack cursor) {
            player.inventory.setItemStack(cursor);
            handler = new GTFluidSyncHandler(tank) {
                @Override protected void sendClientPacket(int id, IPacketWriter writer) {}
                @Override protected void playSound(FluidStack fluid, boolean fill) {}
            };
            handler.init("fluid:0", syncManager);
            Mockito.when(syncManager.isClient()).thenReturn(false);
            Mockito.when(syncManager.getPlayer()).thenReturn(player);
            Mockito.when(syncManager.getCursorItem()).thenAnswer(inv -> player.inventory.getItemStack());
            Mockito.doAnswer(inv -> { setCursorCalls++; player.inventory.setItemStack(inv.getArgument(0)); return null; }).when(syncManager).setCursorItem(Mockito.any());
        }
    }
}
