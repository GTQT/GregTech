package gregtech.common.metatileentities.storage;

import gregtech.api.GregTechAPI;
import gregtech.api.metatileentity.registry.MTEManager;
import gregtech.api.modules.IModuleManager;
import gregtech.api.mui.sync.GTFluidSyncHandler;
import gregtech.common.mui.widget.GTFluidSlot;
import gregtech.testutil.FluidSyncTestFixtures;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

import com.cleanroommc.modularui.api.widget.IWidget;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.ArrayList;
import java.util.List;

import static gregtech.api.mui.sync.GTFluidSyncHandler.LOCK_FLUID;
import static gregtech.api.mui.sync.GTFluidSyncHandler.TRY_CLICK_CONTAINER;
import static gregtech.testutil.FluidSyncTestFixtures.mouseBuf;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class QuantumTankLockPersistenceTest {

    private static IModuleManager previousModuleManager;
    private static MTEManager previousMteManager;

    @BeforeAll
    static void setUp() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
        previousMteManager = GregTechAPI.mteManager;
        if (GregTechAPI.mteManager == null) {
            GregTechAPI.mteManager = MTEManager.getInstance();
        }
    }

    @AfterAll
    static void tearDown() {
        GregTechAPI.mteManager = previousMteManager;
        RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager);
    }

    @Test
    void multiTankJeiLockNormalizesMarksDirtyAndPersistsWhenGloballyUnlocked() {
        TestMultiTank tank = new TestMultiTank(FluidSyncTestFixtures.newPlayer(false).world);
        List<GTFluidSyncHandler> slots = bindFluidSlots(tank, false);
        FluidStack input = new FluidStack(FluidRegistry.WATER, 2500);
        slots.get(2).readOnServer(LOCK_FLUID, fluidBuf(input));
        input.amount = 9999;
        assertFalse(tank.isLocked());
        assertTrue(tank.isSlotLocked(2));
        assertEquals(1, tank.dirtyCalls);
        assertEquals(1, slots.get(2).getLockedFluid().amount);
        slots.get(2).readOnServer(LOCK_FLUID, fluidBuf(new FluidStack(FluidRegistry.WATER, 1000)));
        assertEquals(1, tank.dirtyCalls);
        NBTTagCompound tag = tank.writeToNBT(new NBTTagCompound());
        assertTrue(tag.hasKey("LockedFluids"));
        TestMultiTank reloaded = new TestMultiTank(tank.testWorld);
        reloaded.readFromNBT(tag);
        assertFalse(reloaded.isLocked());
        assertTrue(reloaded.isSlotLocked(2));
        assertFalse(reloaded.isSlotLocked(0));
        assertEquals(0, reloaded.getTankAt(2).fill(new FluidStack(FluidRegistry.LAVA, 1000), true));
        assertEquals(1000, reloaded.getTankAt(2).fill(new FluidStack(FluidRegistry.WATER, 1000), true));
    }

    @Test
    void multiTankSetSlotLockedGuardsBoundsMarksDirtyAndClearsPersistenceOnUnlock() {
        TestMultiTank tank = new TestMultiTank(FluidSyncTestFixtures.newPlayer(false).world);
        List<GTFluidSyncHandler> slots = bindFluidSlots(tank, false);
        tank.getTankAt(1).setFluid(new FluidStack(FluidRegistry.WATER, 5000));
        tank.setSlotLocked(1, true);
        assertEquals(1, tank.dirtyCalls);
        assertTrue(tank.isSlotLocked(1));
        assertEquals(1, slots.get(1).getLockedFluid().amount);
        tank.setSlotLocked(-1, true);
        tank.setSlotLocked(4, true);
        assertFalse(tank.isSlotLocked(-1));
        assertFalse(tank.isSlotLocked(4));
        assertEquals(1, tank.dirtyCalls);
        slots.get(1).readOnServer(TRY_CLICK_CONTAINER, mouseBuf(0));
        assertFalse(tank.isSlotLocked(1));
        assertEquals(2, tank.dirtyCalls);
        NBTTagCompound tag = tank.writeToNBT(new NBTTagCompound());
        assertFalse(tag.hasKey("LockedFluids"));
        TestMultiTank reloaded = new TestMultiTank(tank.testWorld);
        reloaded.readFromNBT(tag);
        assertFalse(reloaded.isSlotLocked(1));
    }

    @Test
    void multiTankClientAndNullWorldLockChangesDoNotMarkDirty() {
        TestMultiTank clientTank = new TestMultiTank(FluidSyncTestFixtures.newPlayer(true).world);
        List<GTFluidSyncHandler> clientSlots = bindFluidSlots(clientTank, true);
        clientSlots.get(0).readOnServer(LOCK_FLUID, fluidBuf(new FluidStack(FluidRegistry.LAVA, 1000)));
        assertTrue(clientTank.isSlotLocked(0));
        clientTank.setSlotLocked(0, false);
        assertFalse(clientTank.isSlotLocked(0));
        assertEquals(0, clientTank.dirtyCalls);
        TestMultiTank detachedTank = new TestMultiTank(null);
        List<GTFluidSyncHandler> detachedSlots = bindFluidSlots(detachedTank, false);
        detachedSlots.get(0).readOnServer(LOCK_FLUID, fluidBuf(new FluidStack(FluidRegistry.WATER, 1000)));
        assertTrue(detachedTank.isSlotLocked(0));
        detachedTank.setSlotLocked(0, false);
        assertFalse(detachedTank.isSlotLocked(0));
        assertEquals(0, detachedTank.dirtyCalls);
    }

    @Test
    void quantumTankJeiBindingWhileLockedMarksDirtyOnServerOnly() {
        TestQuantumTank serverTank = new TestQuantumTank(FluidSyncTestFixtures.newPlayer(false).world);
        GTFluidSyncHandler serverSlot = bindFluidSlots(serverTank, false).get(0);
        serverTank.setLocked(true);
        assertEquals(1, serverTank.dirtyCalls);
        serverSlot.readOnServer(LOCK_FLUID, fluidBuf(new FluidStack(FluidRegistry.WATER, 1000)));
        assertNotNull(serverSlot.getLockedFluid());
        assertEquals(FluidRegistry.WATER, serverSlot.getLockedFluid().getFluid());
        assertEquals(2, serverTank.dirtyCalls);
        serverSlot.readOnServer(LOCK_FLUID, fluidBuf(new FluidStack(FluidRegistry.WATER, 500)));
        assertEquals(2, serverTank.dirtyCalls);
        TestQuantumTank unlockedTank = new TestQuantumTank(FluidSyncTestFixtures.newPlayer(false).world);
        bindFluidSlots(unlockedTank, false).get(0)
                .readOnServer(LOCK_FLUID, fluidBuf(new FluidStack(FluidRegistry.LAVA, 1000)));
        assertTrue(unlockedTank.isLocked());
        assertEquals(1, unlockedTank.dirtyCalls);
        TestQuantumTank clientTank = new TestQuantumTank(FluidSyncTestFixtures.newPlayer(true).world);
        GTFluidSyncHandler clientSlot = bindFluidSlots(clientTank, true).get(0);
        clientTank.setLocked(true);
        clientSlot.readOnServer(LOCK_FLUID, fluidBuf(new FluidStack(FluidRegistry.WATER, 1000)));
        assertEquals(0, clientTank.dirtyCalls);
    }

    private static List<GTFluidSyncHandler> bindFluidSlots(MetaTileEntityQuantumStorage<?> mte, boolean client) {
        PanelSyncManager syncManager = Mockito.mock(PanelSyncManager.class);
        Mockito.when(syncManager.isClient()).thenReturn(client);
        Mockito.when(syncManager.getCursorItem()).thenReturn(ItemStack.EMPTY);
        ModularPanel panel = ModularPanel.defaultPanel("test");
        mte.createWidgets(panel, syncManager);
        List<GTFluidSyncHandler> handlers = new ArrayList<>();
        int index = 0;
        for (IWidget child : panel.getChildren()) {
            if (child instanceof GTFluidSlot slot) {
                GTFluidSyncHandler handler = (GTFluidSyncHandler) slot.getSyncHandler();
                handler.init("fluid:" + index++, syncManager);
                handlers.add(handler);
            }
        }
        return handlers;
    }

    private static PacketBuffer fluidBuf(FluidStack stack) {
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        GTFluidSyncHandler.writeFluidStack(buf, stack);
        return buf;
    }

    private static final class TestMultiTank extends MetaTileEntityQuantumMultiTank {
        final World testWorld;
        int dirtyCalls;

        TestMultiTank(World world) {
            super(new ResourceLocation("gregtech", "test_multi_tank"), 1, 16000);
            this.testWorld = world;
        }

        @Override public World getWorld() { return testWorld; }
        @Override public void markDirty() { dirtyCalls++; }
    }

    private static final class TestQuantumTank extends MetaTileEntityQuantumTank {
        final World testWorld;
        int dirtyCalls;

        TestQuantumTank(World world) {
            super(new ResourceLocation("gregtech", "test_quantum_tank"), 1, 16000);
            this.testWorld = world;
        }

        @Override public World getWorld() { return testWorld; }
        @Override public void markDirty() { dirtyCalls++; }
    }
}
