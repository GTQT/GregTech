package gregtech.api.mui.sync;

import net.minecraft.init.Bootstrap;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.FluidTankInfo;
import net.minecraftforge.fluids.IFluidTank;
import net.minecraftforge.fml.relauncher.Side;

import com.cleanroommc.modularui.utils.MouseData;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GTFluidSyncHandlerTest {

    @BeforeAll
    static void bootstrap() { Bootstrap.register(); }

    @Test
    void serverRejectsClientFluidStateAndPhantomScrollForAnActualTank() {
        var tank = new FluidTank(new FluidStack(FluidRegistry.WATER, 1_000), 4_000);
        var handler = new GTFluidSyncHandler(tank);
        PacketBuffer packet = new PacketBuffer(Unpooled.buffer());
        try {
            packet.writeByte(0xFF);
            handler.readOnServer(GTFluidSyncHandler.UPDATE_TANK, packet);
            handler.readOnServer(GTFluidSyncHandler.PHANTOM_SCROLL, packet);
            assertEquals(0, packet.readerIndex());
        } finally { packet.release(); }
        assertSame(FluidRegistry.WATER, tank.getFluid().getFluid());
        assertEquals(1_000, tank.getFluidAmount());
    }

    @Test
    void ghostIngredientUsesTheServerCapacityAndRetainsFluidTagsAndUnitMode() {
        var tank = new FluidTank(4_000);
        var handler = new GTFluidSyncHandler(tank).phantom(true);
        var requested = new FluidStack(FluidRegistry.LAVA, 20_000);
        requested.tag = new NBTTagCompound();
        requested.tag.setString("variant", "test");
        sendGhostIngredient(handler, requested);
        assertSame(FluidRegistry.LAVA, tank.getFluid().getFluid());
        assertEquals(4_000, tank.getFluidAmount());
        assertEquals("test", tank.getFluid().tag.getString("variant"));
        assertEquals(20_000, requested.amount);

        var unitTank = new FluidTank(4_000);
        var unitHandler = new GTFluidSyncHandler(unitTank).phantom(true).showAmount(false, false);
        sendGhostIngredient(unitHandler, new FluidStack(FluidRegistry.WATER, 3_000));
        assertSame(FluidRegistry.WATER, unitTank.getFluid().getFluid());
        assertEquals(1, unitTank.getFluidAmount());
    }

    @Test
    void ghostIngredientHonorsInputAndExtractionPermissionsAndRejectsMalformedFlag() {
        var tank = new FluidTank(new FluidStack(FluidRegistry.WATER, 1_000), 4_000);
        var handler = new GTFluidSyncHandler(tank).phantom(true).accessibility(true, false);
        sendGhostIngredient(handler, new FluidStack(FluidRegistry.LAVA, 800));
        assertSame(FluidRegistry.WATER, tank.getFluid().getFluid());
        handler.accessibility(false, true);
        sendGhostIngredient(handler, new FluidStack(FluidRegistry.WATER, 500));
        assertEquals(1_000, tank.getFluidAmount());
        sendGhostIngredient(handler, new FluidStack(FluidRegistry.LAVA, 1_000));
        assertSame(FluidRegistry.WATER, tank.getFluid().getFluid());
        sendGhostIngredient(handler, new FluidStack(FluidRegistry.WATER, 2_000));
        assertEquals(2_000, tank.getFluidAmount());
        handler.accessibility(true, true);
        sendRaw(handler, GTFluidSyncHandler.UPDATE_TANK, buf -> buf.writeByte(0xFF));
        assertEquals(2_000, tank.getFluidAmount());
    }

    @Test
    void malformedLockFluidPayloadsNeverUnlockExistingLockWhileExplicitNullUnlocks() {
        AtomicReference<FluidStack> lockedRef = new AtomicReference<>(new FluidStack(FluidRegistry.WATER, 1));
        AtomicInteger syncCount = new AtomicInteger();
        GTFluidSyncHandler handler = new GTFluidSyncHandler(new FluidTank(4_000)) {
            @Override protected void syncLockStateToClient() { syncCount.incrementAndGet(); }
        };
        handler.handleLocking(lockedRef::get, lockedRef::set, v -> { if (!v) lockedRef.set(null); },
                () -> lockedRef.get() != null);
        handler.init("fluid:0", Mockito.mock(PanelSyncManager.class));
        NBTTagCompound zeroAmt = new FluidStack(FluidRegistry.WATER, 1).writeToNBT(new NBTTagCompound());
        zeroAmt.setInteger("Amount", 0);
        sendRaw(handler, GTFluidSyncHandler.LOCK_FLUID, buf -> {});
        sendRaw(handler, GTFluidSyncHandler.LOCK_FLUID, buf -> buf.writeByte(0xFF));
        sendRaw(handler, GTFluidSyncHandler.LOCK_FLUID, buf -> { buf.writeByte(1); buf.writeByte(0); });
        sendRaw(handler, GTFluidSyncHandler.LOCK_FLUID, buf -> { buf.writeByte(0); buf.writeByte(10); buf.writeByte(1); });
        sendRaw(handler, GTFluidSyncHandler.LOCK_FLUID, buf -> { buf.writeByte(0); buf.writeCompoundTag(zeroAmt); });
        sendRaw(handler, GTFluidSyncHandler.LOCK_FLUID, buf -> {
            GTFluidSyncHandler.writeFluidStack(buf, new FluidStack(FluidRegistry.LAVA, 1_000));
            buf.writeByte(0x7F);
        });
        assertNotNull(lockedRef.get());
        assertSame(FluidRegistry.WATER, lockedRef.get().getFluid());
        assertEquals(0, syncCount.get());
        sendRaw(handler, GTFluidSyncHandler.LOCK_FLUID, buf -> GTFluidSyncHandler.writeFluidStack(buf, null));
        assertNull(lockedRef.get());
        assertEquals(1, syncCount.get());
    }

    @Test
    void phantomScrollEnforcesServerFillDrainPermissionsAndClampsModifierOverflow() {
        FluidTank tank = new FluidTank(new FluidStack(FluidRegistry.WATER, 500), 10_000);
        GTFluidSyncHandler handler = new GTFluidSyncHandler(tank).phantom(true).accessibility(false, true);
        handler.tryScrollPhantom(new MouseData(Side.CLIENT, -200, false, false, false));
        assertEquals(500, tank.getFluidAmount());
        handler.tryScrollPhantom(new MouseData(Side.CLIENT, 5_000, true, true, true));
        assertEquals(10_000, tank.getFluidAmount());
        handler.accessibility(true, false);
        tank.setFluid(new FluidStack(FluidRegistry.WATER, 2_000));
        handler.tryScrollPhantom(new MouseData(Side.CLIENT, 500, false, false, false));
        assertEquals(2_000, tank.getFluidAmount());
        handler.tryScrollPhantom(new MouseData(Side.CLIENT, Integer.MIN_VALUE, true, true, true));
        assertEquals(0, tank.getFluidAmount());
        tank.setFluid(new FluidStack(FluidRegistry.WATER, 500));
        handler.showAmount(false, false).accessibility(false, true);
        handler.tryScrollPhantom(new MouseData(Side.CLIENT, -1, false, false, false));
        handler.tryScrollPhantom(new MouseData(Side.CLIENT, 1, false, false, false));
        assertEquals(500, tank.getFluidAmount());
    }

    @Test
    void emptyFilterScrollCapsCapacityCopiesPhantomFluidAndDeltaFillsNonFluidTank() {
        FluidTank unitTank = new FluidTank(1);
        GTFluidSyncHandler unitHandler = new GTFluidSyncHandler(unitTank).phantom(true).showAmount(false, false);
        unitHandler.setFluid(new FluidStack(FluidRegistry.WATER, 1));
        unitTank.drain(1, true);
        assertEquals(1, unitHandler.getPhantomFluid().amount);

        FluidStack[] raw = { new FluidStack(FluidRegistry.WATER, 400) };
        IFluidTank customTank = new IFluidTank() {
            @Override public FluidStack getFluid() { return raw[0]; }
            @Override public int getFluidAmount() { return raw[0] == null ? 0 : raw[0].amount; }
            @Override public int getCapacity() { return 1_500; }
            @Override public FluidTankInfo getInfo() { return new FluidTankInfo(this); }
            @Override public int fill(FluidStack r, boolean doFill) {
                if (raw[0] == null) raw[0] = r.copy(); else raw[0].amount += r.amount;
                return r.amount;
            }
            @Override public FluidStack drain(int maxDrain, boolean doDrain) { return null; }
        };
        GTFluidSyncHandler custom = new GTFluidSyncHandler(customTank).phantom(true).accessibility(false, true);
        sendGhostIngredient(custom, new FluidStack(FluidRegistry.WATER, 1_000));
        assertEquals(1_000, customTank.getFluidAmount());
        raw[0] = null;
        custom.accessibility(true, true);
        custom.tryScrollPhantom(new MouseData(Side.CLIENT, -50, false, false, false));
        assertNull(customTank.getFluid());
        custom.tryScrollPhantom(new MouseData(Side.CLIENT, 5_000, true, true, true));
        assertEquals(1_500, customTank.getFluidAmount());
    }

    @Test
    void emptyLockedRealTankHidesDummyLockAmountWhileFilledLockedTankShowsRealVolume() {
        FluidTank tank = new FluidTank(16_000);
        AtomicReference<FluidStack> lockedRef = new AtomicReference<>();
        boolean[] lockedFlag = { false };
        GTFluidSyncHandler handler = new GTFluidSyncHandler(tank).showAmount(true, true)
                .handleLocking(lockedRef::get, s -> { lockedRef.set(s); lockedFlag[0] = s != null; },
                        v -> lockedFlag[0] = v, () -> lockedFlag[0]);
        PacketBuffer packet = new PacketBuffer(Unpooled.buffer());
        try {
            packet.writeBoolean(true);
            GTFluidSyncHandler.writeFluidStack(packet, new FluidStack(FluidRegistry.WATER, 1));
            handler.readOnClient(GTFluidSyncHandler.LOCK_FLUID, packet);
        } finally { packet.release(); }
        assertFalse(handler.showAmountInTooltip());
        assertFalse(handler.showAmountOnSlot());
        tank.fill(new FluidStack(FluidRegistry.WATER, 4_000), true);
        assertTrue(handler.showAmountInTooltip());
        assertTrue(handler.showAmountOnSlot());
    }

    private static void sendGhostIngredient(GTFluidSyncHandler handler, FluidStack fluid) {
        sendRaw(handler, GTFluidSyncHandler.UPDATE_TANK, buf -> GTFluidSyncHandler.writeFluidStack(buf, fluid));
    }
    private static void sendRaw(GTFluidSyncHandler handler, int id, Consumer<PacketBuffer> writer) {
        PacketBuffer packet = new PacketBuffer(Unpooled.buffer());
        try { writer.accept(packet); handler.readOnServer(id, packet); } finally { packet.release(); }
    }
}
