package gregtech.api.mui.sync;

import gregtech.api.modules.IModuleManager;
import gregtech.testutil.FluidSyncTestFixtures;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.inventory.ClickType;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketBuffer;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.IFluidTank;

import com.cleanroommc.modularui.core.mixins.early.minecraft.ContainerAccessor;
import com.cleanroommc.modularui.screen.ModularContainer;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.value.sync.CursorSlotSyncHandler;
import com.cleanroommc.modularui.value.sync.ModularSyncManager;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import static gregtech.api.mui.sync.GTFluidSyncHandler.TRY_CLICK_CONTAINER;
import static gregtech.testutil.FluidSyncTestFixtures.decodeStack;
import static gregtech.testutil.FluidSyncTestFixtures.encodeStack;
import static gregtech.testutil.FluidSyncTestFixtures.fluidCell;
import static gregtech.testutil.FluidSyncTestFixtures.mouseBuf;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GTFluidSyncHandlerTransferAndSyncTest {

    private static IModuleManager previousModuleManager;

    @BeforeAll
    static void setUp() { previousModuleManager = RecipeUnitTestFixtures.initHeadless(); }

    @AfterAll
    static void tearDown() { RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager); }

    @Test
    void drainEmitsSingleCursorPacketAndSubsequentSlotClickEmitsNone() {
        FluidTank tank = new FluidTank(new FluidStack(FluidRegistry.WATER, 1000), 4000);
        GuiRig rig = new GuiRig(tank, new FluidTank(4000));
        rig.container.detectAndSendChanges();
        rig.serverPlayer.inventory.mainInventory.set(0, ItemStack.EMPTY);
        rig.serverPlayer.inventory.setItemStack(fluidCell(null, 1));
        rig.handler0.readOnServer(TRY_CLICK_CONTAINER, mouseBuf(0));
        assertEquals(1, rig.cursorPackets.size());
        assertEquals(1000, FluidUtil.getFluidContained(decodeStack(rig.cursorPackets.get(0))).amount);
        ItemStack clicked = rig.container.slotClick(0, 0, ClickType.PICKUP, rig.serverPlayer);
        assertTrue(clicked.isEmpty());
        rig.container.detectAndSendChanges();
        assertEquals(1, rig.cursorPackets.size());
        assertTrue(rig.serverPlayer.inventory.getItemStack().isEmpty());
        assertEquals(1000, FluidUtil.getFluidContained(rig.serverPlayer.inventory.mainInventory.get(0)).amount);
        rig.replayAllClientCursorPackets();
        assertEquals(1000, FluidUtil.getFluidContained(rig.clientPlayer.inventory.getItemStack()).amount);
        assertEquals(0, rig.clientBounceCalls);
        rig.close();
    }

    @Test
    void normalSlotClicksAfterFluidDrainEmitZeroSpuriousCursorPackets() {
        FluidTank tank = new FluidTank(new FluidStack(FluidRegistry.WATER, 1000), 4000);
        GuiRig rig = new GuiRig(tank, new FluidTank(4000));
        rig.container.detectAndSendChanges();
        rig.serverPlayer.inventory.mainInventory.set(0, ItemStack.EMPTY);
        rig.serverPlayer.inventory.mainInventory.set(1, new ItemStack(Items.DIAMOND));
        rig.serverPlayer.inventory.setItemStack(fluidCell(null, 1));
        rig.handler0.readOnServer(TRY_CLICK_CONTAINER, mouseBuf(0));
        assertTrue(rig.container.slotClick(0, 0, ClickType.PICKUP, rig.serverPlayer).isEmpty());
        rig.container.detectAndSendChanges();
        assertTrue(rig.container.slotClick(1, 0, ClickType.PICKUP, rig.serverPlayer).isEmpty());
        assertEquals(Items.DIAMOND, rig.serverPlayer.inventory.getItemStack().getItem());
        rig.container.detectAndSendChanges();
        assertEquals(1, rig.cursorPackets.size());
        rig.replayAllClientCursorPackets();
        assertEquals(1000, FluidUtil.getFluidContained(rig.clientPlayer.inventory.getItemStack()).amount);
        assertEquals(0, rig.clientBounceCalls);
        rig.close();
    }

    @Test
    void untouchedGuiAndIdleTicksEmitZeroExtraCursorPackets() {
        FluidTank tank = new FluidTank(new FluidStack(FluidRegistry.WATER, 1000), 4000);
        GuiRig rig = new GuiRig(tank, new FluidTank(4000));
        rig.container.detectAndSendChanges();
        rig.serverPlayer.inventory.mainInventory.set(0, ItemStack.EMPTY);
        rig.serverPlayer.inventory.setItemStack(new ItemStack(Items.DIAMOND));
        assertTrue(rig.container.slotClick(0, 0, ClickType.PICKUP, rig.serverPlayer).isEmpty());
        rig.container.detectAndSendChanges();
        assertTrue(rig.cursorPackets.isEmpty());
        rig.serverPlayer.inventory.setItemStack(fluidCell(null, 1));
        rig.handler0.readOnServer(TRY_CLICK_CONTAINER, mouseBuf(0));
        rig.container.detectAndSendChanges();
        rig.container.detectAndSendChanges();
        assertEquals(1, rig.cursorPackets.size());
        rig.close();
    }

    @Test
    void multiFluidSlotGuiEmitsOnlyTransferCursorPacketsAndNoneOnNormalClick() {
        FluidTank t0 = new FluidTank(new FluidStack(FluidRegistry.WATER, 1000), 4000);
        FluidTank t1 = new FluidTank(new FluidStack(FluidRegistry.LAVA, 1000), 4000);
        GuiRig rig = new GuiRig(t0, t1);
        rig.container.detectAndSendChanges();
        rig.serverPlayer.inventory.mainInventory.set(0, ItemStack.EMPTY);
        rig.serverPlayer.inventory.setItemStack(fluidCell(null, 1));
        rig.handler0.readOnServer(TRY_CLICK_CONTAINER, mouseBuf(0));
        rig.serverPlayer.inventory.setItemStack(fluidCell(null, 1));
        rig.handler1.readOnServer(TRY_CLICK_CONTAINER, mouseBuf(0));
        assertEquals(2, rig.cursorPackets.size());
        assertTrue(rig.container.slotClick(0, 0, ClickType.PICKUP, rig.serverPlayer).isEmpty());
        rig.container.detectAndSendChanges();
        assertEquals(2, rig.cursorPackets.size());
        assertTrue(rig.serverPlayer.inventory.getItemStack().isEmpty());
        assertEquals(FluidRegistry.LAVA, FluidUtil.getFluidContained(rig.serverPlayer.inventory.mainInventory.get(0)).getFluid());
        rig.replayAllClientCursorPackets();
        assertEquals(FluidRegistry.LAVA, FluidUtil.getFluidContained(rig.clientPlayer.inventory.getItemStack()).getFluid());
        assertEquals(0, rig.clientBounceCalls);
        rig.close();
    }

    @Test
    void preInitFluidDrainThenEmptySlotClickEmitsOnlyTransferCursorPacket() {
        FluidTank tank = new FluidTank(new FluidStack(FluidRegistry.WATER, 1000), 4000);
        GuiRig rig = new GuiRig(tank, new FluidTank(4000));
        rig.serverPlayer.inventory.mainInventory.set(0, ItemStack.EMPTY);
        rig.serverPlayer.inventory.setItemStack(fluidCell(null, 1));
        rig.handler0.readOnServer(TRY_CLICK_CONTAINER, mouseBuf(0));
        assertTrue(rig.container.slotClick(0, 0, ClickType.PICKUP, rig.serverPlayer).isEmpty());
        assertEquals(1, rig.cursorPackets.size());
        assertEquals(1000, FluidUtil.getFluidContained(decodeStack(rig.cursorPackets.get(0))).amount);
        assertTrue(rig.serverPlayer.inventory.getItemStack().isEmpty());
        assertNull(FluidUtil.getFluidContained(rig.serverPlayer.inventory.getItemStack()));
        assertEquals(1000, FluidUtil.getFluidContained(rig.serverPlayer.inventory.mainInventory.get(0)).amount);
        rig.close();
    }

    private static final class TestContainer extends ModularContainer implements ContainerAccessor { @Override public int getDragEvent() { return 0; } }

    private static final class GuiRig {
        final EntityPlayer serverPlayer = FluidSyncTestFixtures.newPlayer(false);
        final EntityPlayer clientPlayer = FluidSyncTestFixtures.newPlayer(true);
        final ModularSyncManager serverMsm = new ModularSyncManager(false);
        final List<byte[]> cursorPackets = new ArrayList<>();
        final PanelSyncManager serverPsm = new PanelSyncManager(serverMsm, true) {
            @Override public void setCursorItem(ItemStack stack) {
                super.setCursorItem(stack);
                cursorPackets.add(encodeStack(getCursorItem()));
            }
        };
        final ModularContainer container = new TestContainer();
        final GTFluidSyncHandler handler0, handler1;
        final CursorSlotSyncHandler clientCursor = new CursorSlotSyncHandler();
        int clientBounceCalls;

        GuiRig(IFluidTank t0, IFluidTank t1) {
            handler0 = new GTFluidSyncHandler(t0) { @Override protected void playSound(FluidStack f, boolean fill) {} };
            handler1 = new GTFluidSyncHandler(t1) { @Override protected void playSound(FluidStack f, boolean fill) {} };
            serverPsm.syncValue("fluid", 0, handler0);
            serverPsm.syncValue("fluid", 1, handler1);
            container.construct(serverPlayer, serverMsm, new UISettings(null), "main", null);
            serverMsm.onOpen();
            PanelSyncManager clientPsm = new PanelSyncManager(new ModularSyncManager(true), true) {
                @Override public EntityPlayer getPlayer() { return clientPlayer; }
                @Override public String getPanelName() { clientBounceCalls++; return super.getPanelName(); }
                @Override public void setCursorItem(ItemStack s) { clientBounceCalls++; super.setCursorItem(s); }
            };
            clientCursor.init("cursor_slot:255255", clientPsm);
        }

        void replayAllClientCursorPackets() {
            for (byte[] bytes : cursorPackets) {
                try { clientCursor.readOnClient(0, new PacketBuffer(Unpooled.wrappedBuffer(bytes))); }
                catch (IOException e) { throw new IllegalStateException(e); }
            }
        }

        void close() { serverMsm.onClose(); serverMsm.dispose(); }
    }
}
