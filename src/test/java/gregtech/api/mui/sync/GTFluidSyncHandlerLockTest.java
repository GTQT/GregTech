package gregtech.api.mui.sync;

import gregtech.api.capability.impl.GTFluidHandlerItemStack;
import gregtech.api.modules.IModuleManager;
import gregtech.common.mui.widget.GTFluidSlot;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;

import com.cleanroommc.modularui.integration.jei.GhostIngredientTarget;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GTFluidSyncHandlerLockTest {

    private static IModuleManager previousModuleManager;
    private static Item cellItem;

    @BeforeAll
    static void setUp() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
        cellItem = new Item() {
            @Override public ICapabilityProvider initCapabilities(ItemStack s, NBTTagCompound n) {
                return new ICapabilityProvider() {
                    @Override public boolean hasCapability(Capability<?> c, EnumFacing f) { return c == CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY; }
                    @SuppressWarnings("unchecked") @Override public <T> T getCapability(Capability<T> c, EnumFacing f) { return c == CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY ? (T) new GTFluidHandlerItemStack(s, 1000) : null; }
                };
            }
        };
    }

    @AfterAll
    static void tearDown() { RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager); }

    @Test
    void readOnServerLockFluidLocksEmptyAndMatchingTankAndRejectsMismatch() {
        LockFixture f = new LockFixture();
        f.tank.setFluid(fs(FluidRegistry.LAVA, 500));
        f.handler.readOnServer(GTFluidSyncHandler.LOCK_FLUID, buf(null, fs(FluidRegistry.WATER, 1000)));
        assertLock(f, false, null);
        f.tank.setFluid(fs(FluidRegistry.WATER, 500));
        f.handler.readOnServer(GTFluidSyncHandler.LOCK_FLUID, buf(null, fs(FluidRegistry.WATER, 1000)));
        assertLock(f, true, FluidRegistry.WATER);
        assertEquals(1, f.lockedFluid.amount);
        f.handler.readOnServer(GTFluidSyncHandler.LOCK_FLUID, buf(null, fs(FluidRegistry.LAVA, 1000)));
        assertLock(f, true, FluidRegistry.WATER);
        assertEquals("false:null,true:water,true:water", String.join(",", f.sentLocks));
        LockFixture empty = new LockFixture();
        empty.handler.readOnServer(GTFluidSyncHandler.LOCK_FLUID, buf(null, fs(FluidRegistry.LAVA, 1000)));
        assertLock(empty, true, FluidRegistry.LAVA);
        assertEquals(1, empty.lockedFluid.amount);
    }

    @Test
    void toggleLockFluidUnlocksWithSameFluidOrEmptyHandOnly() {
        LockFixture f = new LockFixture();
        f.setLock(true, fs(FluidRegistry.WATER, 1));
        Mockito.when(f.syncManager.getCursorItem()).thenReturn(cell(null), cell(FluidRegistry.LAVA),
                cell(FluidRegistry.WATER), ItemStack.EMPTY);
        f.handler.toggleLockFluid();
        assertLock(f, true, FluidRegistry.WATER);
        f.handler.toggleLockFluid();
        assertLock(f, true, FluidRegistry.WATER);
        f.handler.toggleLockFluid();
        assertLock(f, false, null);
        f.setLock(true, fs(FluidRegistry.WATER, 1));
        f.handler.toggleLockFluid();
        assertLock(f, false, null);
    }

    @Test
    void toggleLockFluidLocksUnlockedTankUnlessTankHoldsDifferentFluid() {
        LockFixture f = new LockFixture();
        f.tank.setFluid(fs(FluidRegistry.LAVA, 500));
        Mockito.when(f.syncManager.getCursorItem()).thenReturn(cell(FluidRegistry.WATER));
        f.handler.toggleLockFluid();
        assertLock(f, false, null);
        assertTrue(f.sentLocks.isEmpty());
        f.tank.setFluid(null);
        f.handler.toggleLockFluid();
        assertLock(f, true, FluidRegistry.WATER);
        assertEquals("true:water", String.join(",", f.sentLocks));
    }

    @Test
    void detectAndSendChangesSyncsLockWhileFluidVolumeChangesOnSameTick() {
        LockFixture f = new LockFixture();
        f.tank.setFluid(fs(FluidRegistry.WATER, 1000));
        f.handler.detectAndSendChanges(true);
        assertEquals("false:null", String.join(",", f.sentLocks));
        f.tank.fill(fs(FluidRegistry.WATER, 500), true);
        f.setLock(true, fs(FluidRegistry.WATER, 1));
        f.handler.detectAndSendChanges(false);
        f.handler.detectAndSendChanges(false);
        assertEquals("false:null,true:water", String.join(",", f.sentLocks));
        f.tank.drain(250, true);
        f.setLock(false, null);
        f.handler.detectAndSendChanges(false);
        assertEquals("false:null,true:water,false:null", String.join(",", f.sentLocks));
    }

    @Test
    void ghostIngredientDoesNotBypassServerAndRejectsMismatchedFluid() {
        LockFixture f = new LockFixture();
        GTFluidSlot slot = new GTFluidSlot().syncHandler(f.handler);
        GhostIngredientTarget<FluidStack> target = GhostIngredientTarget.of(slot);
        FluidStack water = fs(FluidRegistry.WATER, 1000), lava = fs(FluidRegistry.LAVA, 1000);
        f.setLock(true, fs(FluidRegistry.WATER, 1));
        assertNotNull(slot.castGhostIngredientIfValid(lava));
        target.accept(lava);
        Mockito.verifyNoInteractions(f.syncManager);
        f.setLock(false, null);
        f.tank.setFluid(fs(FluidRegistry.WATER, 500));
        assertNotNull(slot.castGhostIngredientIfValid(lava));
        target.accept(lava);
        Mockito.verifyNoInteractions(f.syncManager);
        f.tank.setFluid(null);
        target.accept(water);
        assertLock(f, false, null);
        assertFalse(Mockito.mockingDetails(f.syncManager).getInvocations().isEmpty());
    }

    @Test
    void readOnClientClearsStaleLockedFluidAndPreservesEmptyGlobalLock() {
        LockFixture f = new LockFixture();
        List<FluidStack> changes = new ArrayList<>();
        f.handler.setChangeConsumer(changes::add);
        f.handler.readOnClient(GTFluidSyncHandler.LOCK_FLUID, buf(true, fs(FluidRegistry.WATER, 1)));
        assertLock(f, true, FluidRegistry.WATER);
        f.handler.readOnClient(GTFluidSyncHandler.LOCK_FLUID, buf(true, null));
        assertLock(f, true, null);
        f.handler.readOnClient(GTFluidSyncHandler.LOCK_FLUID, buf(true, null));
        assertLock(f, true, null);
        f.handler.readOnClient(GTFluidSyncHandler.LOCK_FLUID, buf(false, null));
        assertLock(f, false, null);
        assertEquals(4, changes.size());
        assertNull(changes.get(3));
    }

    private static void assertLock(LockFixture f, boolean expectedLocked, Fluid expectedFluid) {
        assertEquals(expectedLocked, f.locked);
        if (expectedFluid == null) assertNull(f.lockedFluid);
        else { assertNotNull(f.lockedFluid); assertEquals(expectedFluid, f.lockedFluid.getFluid()); }
    }
    private static FluidStack fs(Fluid fluid, int amount) { return new FluidStack(fluid, amount); }
    private static ItemStack cell(Fluid fluid) {
        ItemStack stack = new ItemStack(cellItem);
        if (fluid != null) stack.getCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null).fill(fs(fluid, 1000), true);
        return stack;
    }
    private static PacketBuffer buf(Boolean locked, FluidStack fluid) {
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        if (locked != null) buf.writeBoolean(locked);
        GTFluidSyncHandler.writeFluidStack(buf, fluid);
        return buf;
    }
    private static final class LockFixture {
        final FluidTank tank = new FluidTank(4000);
        final PanelSyncManager syncManager = Mockito.mock(PanelSyncManager.class);
        final List<String> sentLocks = new ArrayList<>();
        boolean locked;
        FluidStack lockedFluid;
        final GTFluidSyncHandler handler = new GTFluidSyncHandler(tank) {
            @Override protected void syncLockStateToClient() {
                super.syncLockStateToClient();
                sentLocks.add(locked + ":" + (lockedFluid == null ? "null" : lockedFluid.getFluid().getName()));
            }
        };
        LockFixture() {
            handler.handleLocking(() -> lockedFluid, s -> setLock(s != null, s), v -> setLock(v, v ? lockedFluid : null), () -> locked);
            handler.init("fluid:0", syncManager);
        }
        void setLock(boolean isLocked, FluidStack fluid) { locked = isLocked; lockedFluid = fluid; }
    }
}
