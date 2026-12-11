package gregtech.api.mui.sync;

import gregtech.api.capability.impl.GTFluidHandlerItemStack;
import gregtech.api.modules.IModuleManager;
import gregtech.common.mui.widget.GTFluidSlot;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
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
import net.minecraftforge.fluids.FluidUtil;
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

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GTFluidSyncHandlerContainerClickTest {

    private static IModuleManager previousModuleManager;
    private static Item containerItem;

    @BeforeAll
    static void setUp() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
        containerItem = new Item() {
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
    void emptyContainerDrainsLockedTankWithoutUnlocking() {
        ClickFixture f = new ClickFixture();
        f.handler.accessibility(true, false);
        f.tank.setFluid(new FluidStack(FluidRegistry.WATER, 3000));
        f.setLock(true, new FluidStack(FluidRegistry.WATER, 1));
        f.cursor = container(null);
        ItemStack drained = f.handler.tryClickContainer(false);
        assertEquals(FluidRegistry.WATER, FluidUtil.getFluidContained(drained).getFluid());
        assertEquals(2000, f.tank.getFluidAmount());
        f.cursor = container(null);
        f.handler.readOnServer(GTFluidSyncHandler.TRY_CLICK_CONTAINER, mouseBuf(0));
        assertTrue(f.locked);
        assertNotNull(f.lockedFluid);
        assertEquals(FluidRegistry.WATER, f.lockedFluid.getFluid());
        assertTrue(f.sentLocks.isEmpty());
        assertEquals(1000, f.tank.getFluidAmount());
        FluidStack cursorFluid = FluidUtil.getFluidContained(f.cursor);
        assertNotNull(cursorFluid);
        assertEquals(FluidRegistry.WATER, cursorFluid.getFluid());
        assertEquals(1000, cursorFluid.amount);
    }

    @Test
    void mismatchedFluidContainerIsRejectedWhenTankLocked() {
        ClickFixture f = new ClickFixture();
        f.handler.accessibility(true, true);
        f.tank.setFluid(new FluidStack(FluidRegistry.WATER, 2000));
        f.setLock(true, new FluidStack(FluidRegistry.WATER, 1));
        f.cursor = container(FluidRegistry.LAVA);
        assertTrue(f.handler.tryClickContainer(true).isEmpty());
        f.handler.readOnServer(GTFluidSyncHandler.TRY_CLICK_CONTAINER, mouseBuf(0));
        assertTrue(f.locked);
        assertNotNull(f.lockedFluid);
        assertEquals(FluidRegistry.WATER, f.lockedFluid.getFluid());
        assertEquals(2000, f.tank.getFluidAmount());
        assertEquals(FluidRegistry.WATER, f.tank.getFluid().getFluid());
        assertEquals(FluidRegistry.LAVA, FluidUtil.getFluidContained(f.cursor).getFluid());
    }

    @Test
    void matchingFluidContainerFillsLockedTankWhenFillEnabled() {
        ClickFixture f = new ClickFixture();
        f.handler.accessibility(true, true);
        f.tank.setFluid(new FluidStack(FluidRegistry.WATER, 1000));
        f.setLock(true, new FluidStack(FluidRegistry.WATER, 1));
        f.cursor = container(FluidRegistry.WATER);
        ItemStack result = f.handler.tryClickContainer(true);
        assertNull(FluidUtil.getFluidContained(result));
        assertNull(FluidUtil.getFluidContained(f.cursor));
        assertEquals(2000, f.tank.getFluidAmount());
        assertTrue(f.locked);
        assertEquals(FluidRegistry.WATER, f.lockedFluid.getFluid());
    }

    @Test
    void ghostIngredientTargetSurvivesMidDragStateChangeWithoutCrash() {
        ClickFixture f = new ClickFixture();
        GTFluidSlot lockSlot = new GTFluidSlot().syncHandler(f.handler);
        FluidStack lava = new FluidStack(FluidRegistry.LAVA, 1000);
        GhostIngredientTarget<FluidStack> target = GhostIngredientTarget.of(lockSlot);
        assertNotNull(lockSlot.castGhostIngredientIfValid(lava));
        assertNotNull(lockSlot.castGhostIngredientIfValid(container(FluidRegistry.WATER)));
        f.tank.setFluid(new FluidStack(FluidRegistry.WATER, 500));
        f.setLock(true, new FluidStack(FluidRegistry.WATER, 1));
        assertNotNull(lockSlot.castGhostIngredientIfValid(lava));
        assertDoesNotThrow(() -> target.accept(lava));
        Mockito.verify(f.syncManager, Mockito.never()).getPanelName();
        assertTrue(f.sentLocks.isEmpty());
        assertTrue(f.locked);
        assertEquals(FluidRegistry.WATER, f.lockedFluid.getFluid());
        GTFluidSlot plainSlot = new GTFluidSlot().syncHandler(new GTFluidSyncHandler(new FluidTank(1000)));
        assertNull(plainSlot.castGhostIngredientIfValid(lava));
        assertNull(lockSlot.castGhostIngredientIfValid(new FluidStack(FluidRegistry.WATER, 0)));
        assertNull(lockSlot.castGhostIngredientIfValid(container(null)));
        assertNull(lockSlot.castGhostIngredientIfValid(new ItemStack(Items.APPLE)));
    }

    private static ItemStack container(Fluid fluid) {
        ItemStack stack = new ItemStack(containerItem);
        if (fluid != null) {
            FluidUtil.getFluidHandler(stack).fill(new FluidStack(fluid, 1000), true);
        }
        return stack;
    }

    private static PacketBuffer mouseBuf(int mouseButton) {
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        buf.writeVarInt(mouseButton);
        buf.writeByte(0);
        return buf;
    }

    private static final class ClickFixture {
        final FluidTank tank = new FluidTank(4000);
        final PanelSyncManager syncManager = Mockito.mock(PanelSyncManager.class);
        final List<String> sentLocks = new ArrayList<>();
        ItemStack cursor = ItemStack.EMPTY;
        boolean locked;
        FluidStack lockedFluid;
        final GTFluidSyncHandler handler = new GTFluidSyncHandler(tank) {
            @Override protected void syncLockStateToClient() {
                super.syncLockStateToClient();
                sentLocks.add(locked + ":" + (lockedFluid == null ? "null" : lockedFluid.getFluid().getName()));
            }
            @Override protected void playSound(FluidStack fluid, boolean fill) {}
        };
        ClickFixture() {
            handler.handleLocking(() -> lockedFluid, s -> setLock(s != null, s), v -> setLock(v, v ? lockedFluid : null), () -> locked);
            handler.init("fluid:0", syncManager);
            Mockito.when(syncManager.getCursorItem()).thenAnswer(inv -> cursor);
            Mockito.doAnswer(inv -> { cursor = inv.getArgument(0); return null; }).when(syncManager).setCursorItem(Mockito.any());
        }
        void setLock(boolean isLocked, FluidStack fluid) { locked = isLocked; lockedFluid = fluid; }
    }
}
