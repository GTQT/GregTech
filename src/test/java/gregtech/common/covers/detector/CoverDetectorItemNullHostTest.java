package gregtech.common.covers.detector;

import gregtech.api.capability.GregtechDataCodes;
import gregtech.api.capability.GregtechTileCapabilities;
import gregtech.api.capability.IControllable;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityPassthroughHatchFluid;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(HeadlessMteTestExtension.class)
class CoverDetectorItemNullHostTest {

    private static final EnumFacing SIDE = EnumFacing.EAST;
    private static final CoverDefinition NORMAL_DEF = new CoverDefinition(new ResourceLocation("gregtech", "test_item_detector"), CoverDetectorItem::new, ItemStack.EMPTY);
    private static final CoverDefinition ADVANCED_DEF = new CoverDefinition(new ResourceLocation("gregtech", "test_item_detector_advanced"), CoverDetectorItemAdvanced::new, ItemStack.EMPTY);
    private static Capability<IItemHandler> prevItemCap;
    private static Capability<IFluidHandler> prevFluidCap;
    private static Capability<IControllable> prevCtrlCap;

    @BeforeAll
    @SuppressWarnings("unchecked")
    static void setUpStaticState() {
        prevItemCap = CapabilityItemHandler.ITEM_HANDLER_CAPABILITY;
        prevFluidCap = CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY;
        prevCtrlCap = GregtechTileCapabilities.CAPABILITY_CONTROLLABLE;
        CapabilityItemHandler.ITEM_HANDLER_CAPABILITY = mock(Capability.class, CALLS_REAL_METHODS);
        CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY = mock(Capability.class, CALLS_REAL_METHODS);
        GregtechTileCapabilities.CAPABILITY_CONTROLLABLE = mock(Capability.class, CALLS_REAL_METHODS);
    }

    @AfterAll
    static void tearDownStaticState() {
        CapabilityItemHandler.ITEM_HANDLER_CAPABILITY = prevItemCap;
        CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY = prevFluidCap;
        GregtechTileCapabilities.CAPABILITY_CONTROLLABLE = prevCtrlCap;
    }

    @Test
    void advancedDetectorClearsStaleSignalAndNotifiesOnceOnFluidHatch() {
        FluidHatchHost host = new FluidHatchHost();
        CoverDetectorItemAdvanced cover = newAdvanced(host, 15, false, false, 0L, 1L);
        assertEquals(15, cover.getRedstoneSignalOutput());
        host.tick(cover, 1L, 20L);
        assertEquals(0, cover.getRedstoneSignalOutput());
        assertEquals(1, host.notifyCalls);
        host.tick(cover, 21L, 40L);
        assertEquals(0, cover.getRedstoneSignalOutput());
        assertEquals(1, host.notifyCalls);
        assertEquals(1, host.dirtyCalls);
    }

    @Test
    void advancedDetectorLatchedModeEvaluatesZeroOnceOnFluidHatch() {
        FluidHatchHost normalHost = new FluidHatchHost();
        CoverDetectorItemAdvanced normalLatched = newAdvanced(normalHost, 0, false, true, 1L, 5L);
        normalHost.tick(normalLatched, 1L, 40L);
        assertEquals(15, normalLatched.getRedstoneSignalOutput());
        assertEquals(1, normalHost.notifyCalls);
        FluidHatchHost invertedHost = new FluidHatchHost();
        CoverDetectorItemAdvanced invertedLatched = newAdvanced(invertedHost, 15, true, true, 1L, 5L);
        invertedHost.tick(invertedLatched, 1L, 40L);
        assertEquals(0, invertedLatched.getRedstoneSignalOutput());
        assertEquals(1, invertedHost.notifyCalls);
    }

    @Test
    void normalDetectorUpdatesSignalOnceOnFluidHatchAcrossModes() {
        FluidHatchHost host = new FluidHatchHost();
        CoverDetectorItem cover = newNormal(host, 15, true);
        host.tick(cover, 1L, 20L);
        assertEquals(15, cover.getRedstoneSignalOutput());
        assertEquals(0, host.notifyCalls);
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        buf.writeBoolean(false);
        cover.readCustomData(GregtechDataCodes.UPDATE_INVERTED, buf);
        host.tick(cover, 21L, 60L);
        assertEquals(0, cover.getRedstoneSignalOutput());
        assertEquals(1, host.notifyCalls);
        assertEquals(1, host.dirtyCalls);
    }

    @Test
    void latchedAdvancedAndNormalDetectorPreserveOutputAcrossTransientNullHost() {
        AtomicLong advTimer = new AtomicLong(1L);
        AtomicReference<IItemHandler> advStock = new AtomicReference<>(stock(40));
        CoverDetectorItemAdvanced adv = newAdvanced(mockHost(advTimer, advStock), 0, false, true, 10L, 30L);
        tick(advTimer, adv, 1L, 20L);
        assertEquals(0, adv.getRedstoneSignalOutput());
        advStock.set(stock(20));
        tick(advTimer, adv, 21L, 40L);
        assertEquals(0, adv.getRedstoneSignalOutput());
        advStock.set(null);
        tick(advTimer, adv, 41L, 60L);
        assertEquals(0, adv.getRedstoneSignalOutput());
        advStock.set(stock(20));
        tick(advTimer, adv, 61L, 80L);
        assertEquals(0, adv.getRedstoneSignalOutput());
        AtomicLong normalTimer = new AtomicLong(1L);
        AtomicReference<IItemHandler> normalStock = new AtomicReference<>(stock(64));
        CoverDetectorItem normal = newNormal(mockHost(normalTimer, normalStock), 0, false);
        tick(normalTimer, normal, 1L, 20L);
        assertEquals(15, normal.getRedstoneSignalOutput());
        normalStock.set(null);
        tick(normalTimer, normal, 21L, 40L);
        assertEquals(15, normal.getRedstoneSignalOutput());
    }

    @Test
    void realHostInventoryStillOutputsExpectedSignalOnBothDetectors() {
        AtomicLong normalTimer = new AtomicLong(1L);
        CoverDetectorItem normal = newNormal(mockHost(normalTimer, new AtomicReference<>(stock(64))), 0, false);
        tick(normalTimer, normal, 1L, 20L);
        assertEquals(15, normal.getRedstoneSignalOutput());
        AtomicLong advTimer = new AtomicLong(1L);
        CoverDetectorItemAdvanced adv = newAdvanced(mockHost(advTimer, new AtomicReference<>(stock(1))), 0, false, false, 0L, 1L);
        tick(advTimer, adv, 1L, 20L);
        assertEquals(15, adv.getRedstoneSignalOutput());
    }

    private static ItemStackHandler stock(int ironCount) {
        ItemStackHandler h = new ItemStackHandler(1);
        h.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, ironCount));
        return h;
    }

    private static CoverableView mockHost(AtomicLong timer, AtomicReference<IItemHandler> handler) {
        CoverableView host = mock(CoverableView.class);
        when(host.getOffsetTimer()).thenAnswer(inv -> timer.get());
        when(host.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null)).thenAnswer(inv -> handler.get());
        return host;
    }

    private static CoverDetectorItem newNormal(CoverableView host, int signal, boolean inverted) {
        CoverDetectorItem cover = new CoverDetectorItem(NORMAL_DEF, host, SIDE);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("RedstoneSignal", signal);
        tag.setBoolean("isInverted", inverted);
        cover.readFromNBT(tag);
        return cover;
    }

    private static CoverDetectorItemAdvanced newAdvanced(CoverableView host, int signal, boolean inverted, boolean latched, long min, long max) {
        CoverDetectorItemAdvanced cover = new CoverDetectorItemAdvanced(ADVANCED_DEF, host, SIDE);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("RedstoneSignal", signal);
        tag.setBoolean("isInverted", inverted);
        tag.setBoolean("isLatched", latched);
        tag.setLong("min", min);
        tag.setLong("max", max);
        tag.setTag("filter", new NBTTagCompound());
        cover.readFromNBT(tag);
        return cover;
    }

    private static void tick(AtomicLong timer, CoverDetectorItem cover, long from, long to) {
        for (long t = from; t <= to; t++) { timer.set(t); cover.update(); }
    }

    private static final class FluidHatchHost extends MetaTileEntityPassthroughHatchFluid {
        long timer = 1L;
        int notifyCalls, dirtyCalls;
        FluidHatchHost() { super(new ResourceLocation("gregtech", "test_detector_fluid_hatch"), 3); }
        @Override public long getOffsetTimer() { return timer; }
        @Override public void notifyBlockUpdate() { notifyCalls++; }
        @Override public void markDirty() { dirtyCalls++; }
        void tick(CoverDetectorItem cover, long from, long to) { for (long t = from; t <= to; t++) { timer = t; cover.update(); } }
    }
}
