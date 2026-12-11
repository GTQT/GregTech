package gregtech.api.mui.sync;

import gregtech.api.modules.IModuleManager;
import gregtech.testutil.FluidSyncTestFixtures;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketBuffer;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.FluidUtil;

import com.cleanroommc.modularui.api.IPacketWriter;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static gregtech.api.mui.sync.GTFluidSyncHandler.LOCK_FLUID;
import static gregtech.api.mui.sync.GTFluidSyncHandler.PHANTOM_SCROLL;
import static gregtech.api.mui.sync.GTFluidSyncHandler.TRY_CLICK_CONTAINER;
import static gregtech.api.mui.sync.GTFluidSyncHandler.UPDATE_TANK;
import static gregtech.testutil.FluidSyncTestFixtures.fluidCell;
import static gregtech.testutil.FluidSyncTestFixtures.mouseBuf;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GTFluidSyncHandlerAuthorityAndFillLockTest {

    private static final int CURSOR_SYNC = -1;
    private static IModuleManager previousModuleManager;

    @BeforeAll
    static void setUp() { previousModuleManager = RecipeUnitTestFixtures.initHeadless(); }

    @AfterAll
    static void tearDown() { RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager); }

    @Test
    void nonPhantomRejectsUpdateTankPacketWithoutReadingBufferOrMutatingTank() {
        SlotHarness harness = new SlotHarness(false, true, true);
        harness.tank.setFluid(new FluidStack(FluidRegistry.WATER, 1000));
        PacketBuffer lavaBuf = fluidBuf(new FluidStack(FluidRegistry.LAVA, 2000));
        harness.handler.readOnServer(UPDATE_TANK, lavaBuf);
        assertEquals(0, lavaBuf.readerIndex());
        assertEquals(FluidRegistry.WATER, harness.tank.getFluid().getFluid());
        assertEquals(1000, harness.tank.getFluidAmount());
        PacketBuffer clearBuf = fluidBuf(null);
        harness.handler.readOnServer(UPDATE_TANK, clearBuf);
        assertEquals(0, clearBuf.readerIndex());
        assertEquals(1000, harness.tank.getFluidAmount());
        assertTrue(harness.packetIds.isEmpty());
    }

    @Test
    void nonPhantomRejectsPhantomScrollPacketWithoutReadingBufferOrMutatingTank() {
        SlotHarness harness = new SlotHarness(false, true, true);
        harness.tank.setFluid(new FluidStack(FluidRegistry.WATER, 1000));
        PacketBuffer scrollUp = mouseBuf(1);
        harness.handler.readOnServer(PHANTOM_SCROLL, scrollUp);
        assertEquals(0, scrollUp.readerIndex());
        assertEquals(1000, harness.tank.getFluidAmount());
        PacketBuffer scrollDown = mouseBuf(-1);
        harness.handler.readOnServer(PHANTOM_SCROLL, scrollDown);
        assertEquals(0, scrollDown.readerIndex());
        assertEquals(1000, harness.tank.getFluidAmount());
        assertTrue(harness.packetIds.isEmpty());
    }

    @Test
    void phantomSlotAcceptsUpdateTankAndScrollWithoutTogglingLockOnClick() {
        SlotHarness harness = new SlotHarness(true, true, true);
        harness.setLock(true, new FluidStack(FluidRegistry.WATER, 1));
        harness.handler.readOnServer(UPDATE_TANK, fluidBuf(new FluidStack(FluidRegistry.WATER, 1000)));
        assertEquals(1000, harness.tank.getFluidAmount());
        harness.handler.readOnServer(PHANTOM_SCROLL, mouseBuf(1));
        assertEquals(1001, harness.tank.getFluidAmount());
        harness.player.inventory.setItemStack(ItemStack.EMPTY);
        harness.handler.readOnServer(TRY_CLICK_CONTAINER, mouseBuf(0));
        assertEquals(1, harness.tank.getFluidAmount());
        assertTrue(harness.locked);
        assertNotNull(harness.lockedFluid);
        assertTrue(harness.packetIds.isEmpty());
    }

    @Test
    void lockedFillableTankStaysLockedOnFillAndDrainAndUnlocksOnEmptyHand() {
        SlotHarness harness = new SlotHarness(false, true, true);
        harness.tank.setFluid(new FluidStack(FluidRegistry.WATER, 1000));
        harness.setLock(true, new FluidStack(FluidRegistry.WATER, 1));
        harness.player.inventory.setItemStack(fluidCell(FluidRegistry.WATER, 1));
        harness.handler.readOnServer(TRY_CLICK_CONTAINER, mouseBuf(0));
        assertEquals(2000, harness.tank.getFluidAmount());
        assertTrue(harness.locked && FluidRegistry.WATER.equals(harness.lockedFluid.getFluid()));
        assertEquals(Arrays.asList(CURSOR_SYNC, UPDATE_TANK), harness.packetIds);
        harness.packetIds.clear();
        harness.player.inventory.setItemStack(fluidCell(FluidRegistry.LAVA, 1));
        harness.handler.readOnServer(TRY_CLICK_CONTAINER, mouseBuf(0));
        assertEquals(2000, harness.tank.getFluidAmount());
        assertTrue(harness.locked && harness.packetIds.isEmpty());
        harness.player.inventory.setItemStack(fluidCell(null, 1));
        harness.handler.readOnServer(TRY_CLICK_CONTAINER, mouseBuf(0));
        assertEquals(1000, harness.tank.getFluidAmount());
        assertTrue(harness.locked && !harness.packetIds.contains(LOCK_FLUID));
        harness.packetIds.clear();
        harness.player.inventory.setItemStack(ItemStack.EMPTY);
        harness.handler.readOnServer(TRY_CLICK_CONTAINER, mouseBuf(0));
        assertFalse(harness.locked);
        assertNull(harness.lockedFluid);
        assertEquals(Arrays.asList(LOCK_FLUID), harness.packetIds);
    }

    @Test
    void emptyLockedFillableTankBindsFluidLockAndSyncsClientOnFill() {
        SlotHarness harness = new SlotHarness(false, true, true);
        harness.setLock(true, null);
        harness.player.inventory.setItemStack(fluidCell(FluidRegistry.WATER, 1));
        harness.handler.readOnServer(TRY_CLICK_CONTAINER, mouseBuf(0));
        assertEquals(1000, harness.tank.getFluidAmount());
        assertNull(FluidUtil.getFluidContained(harness.player.inventory.getItemStack()));
        assertTrue(harness.locked);
        assertNotNull(harness.lockedFluid);
        assertEquals(FluidRegistry.WATER, harness.lockedFluid.getFluid());
        assertEquals(1, harness.lockedFluid.amount);
        assertEquals(Arrays.asList(LOCK_FLUID, CURSOR_SYNC, UPDATE_TANK), harness.packetIds);
        harness.packetIds.clear();
        harness.handler.detectAndSendChanges(false);
        assertFalse(harness.packetIds.contains(LOCK_FLUID));
    }

    @Test
    void nonFillableLockedTankStillTogglesLockWithMatchingFluidContainer() {
        SlotHarness harness = new SlotHarness(false, true, false);
        harness.player.inventory.setItemStack(fluidCell(FluidRegistry.WATER, 1));
        harness.handler.readOnServer(TRY_CLICK_CONTAINER, mouseBuf(0));
        assertTrue(harness.locked && FluidRegistry.WATER.equals(harness.lockedFluid.getFluid()));
        assertEquals(0, harness.tank.getFluidAmount());
        assertTrue(harness.packetIds.contains(LOCK_FLUID));
        harness.packetIds.clear();
        harness.handler.readOnServer(TRY_CLICK_CONTAINER, mouseBuf(0));
        assertFalse(harness.locked);
        assertNull(harness.lockedFluid);
        assertTrue(harness.packetIds.contains(LOCK_FLUID));
    }

    private static PacketBuffer fluidBuf(FluidStack stack) {
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        GTFluidSyncHandler.writeFluidStack(buf, stack);
        return buf;
    }

    private static final class SlotHarness {
        final FluidTank tank = new FluidTank(4000);
        final EntityPlayer player = FluidSyncTestFixtures.newPlayer(false);
        final PanelSyncManager syncManager = Mockito.mock(PanelSyncManager.class);
        final List<Integer> packetIds = new ArrayList<>();
        boolean locked;
        FluidStack lockedFluid;
        final GTFluidSyncHandler handler;

        SlotHarness(boolean phantom, boolean canDrain, boolean canFill) {
            handler = new GTFluidSyncHandler(tank) {
                @Override protected void sendClientPacket(int id, IPacketWriter writer) {
                    PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
                    try { writer.write(buf); } catch (IOException e) { throw new IllegalStateException(e); }
                    packetIds.add(id);
                }
                @Override protected void playSound(FluidStack fluid, boolean fill) {}
            }.phantom(phantom).accessibility(canDrain, canFill).handleLocking(
                    () -> lockedFluid, s -> setLock(s != null, s), v -> setLock(v, v ? lockedFluid : null), () -> locked);
            handler.init("fluid:0", syncManager);
            Mockito.when(syncManager.isClient()).thenReturn(false);
            Mockito.when(syncManager.getPlayer()).thenReturn(player);
            Mockito.when(syncManager.getCursorItem()).thenAnswer(inv -> player.inventory.getItemStack());
            Mockito.doAnswer(inv -> { player.inventory.setItemStack(inv.getArgument(0)); packetIds.add(CURSOR_SYNC); return null; })
                    .when(syncManager).setCursorItem(Mockito.any());
        }

        void setLock(boolean isLocked, FluidStack fluid) { locked = isLocked; lockedFluid = fluid; }
    }
}
