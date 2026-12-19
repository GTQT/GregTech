package gregtech.common.covers;

import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
import gregtech.api.items.metaitem.StandardMetaItem;
import gregtech.api.modules.IModuleManager;
import gregtech.common.covers.CoverPump.PumpMode;
import gregtech.common.covers.filter.IFilter;
import gregtech.common.covers.filter.SimpleFluidFilter;
import gregtech.common.covers.filter.SimpleItemFilter;
import gregtech.testutil.ItemHandlerTestSupport;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.items.IItemHandler;

import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class CoverFilterVoidMutantKillR4Test {

    private static IModuleManager prevModuleManager;
    private static Capability<IItemHandler> prevItemCap;
    private static ItemStack itemFilterStack;
    private static ItemStack fluidFilterStack;

    @BeforeAll
    static void init() {
        prevModuleManager = RecipeUnitTestFixtures.initHeadless();
        prevItemCap = ItemHandlerTestSupport.initItemHandlerCapability();
        StandardMetaItem meta = new StandardMetaItem();
        meta.setRegistryName(new ResourceLocation("gt_issue12_s1_r4_mk", "meta_item"));
        meta.addItem(1, "item_filter").addComponents(IFilter.factory(SimpleItemFilter::new));
        meta.addItem(2, "fluid_filter").addComponents(IFilter.factory(SimpleFluidFilter::new));
        ForgeRegistries.ITEMS.register(meta);
        itemFilterStack = new ItemStack(meta, 1, 1);
        fluidFilterStack = new ItemStack(meta, 1, 2);
    }

    @AfterAll
    static void restore() {
        ItemHandlerTestSupport.restoreItemHandlerCapability(prevItemCap);
        RecipeUnitTestFixtures.restoreModuleManager(prevModuleManager);
    }

    private static CoverDefinition def(String name, ItemStack drop) {
        return new CoverDefinition(new ResourceLocation("gregtech", name), (d, v, s) -> null, drop);
    }

    @Test
    void fluidVoidingAdvancedPersistsTransferAmountAndLegacyFallback() {
        CoverableView view = mock(CoverableView.class);
        CoverFluidVoidingAdvanced any = new CoverFluidVoidingAdvanced(def("test_fva_any", ItemStack.EMPTY), view, EnumFacing.NORTH);
        any.setPumpMode(PumpMode.IMPORT);
        any.setWorkingEnabled(true);
        any.transferAmount = 777;
        NBTTagCompound tag = new NBTTagCompound();
        any.writeToNBT(tag);
        assertEquals(777, tag.getInteger("TransferAmount"));
        assertEquals(PumpMode.IMPORT.ordinal(), tag.getInteger("PumpMode"));

        NBTTagCompound legacy = new NBTTagCompound();
        legacy.setInteger("VoidingMode", VoidingMode.VOID_OVERFLOW.ordinal());
        legacy.setInteger("TransferAmount", 777);
        CoverFluidVoidingAdvanced dst = new CoverFluidVoidingAdvanced(def("test_fva_leg", ItemStack.EMPTY), view, EnumFacing.NORTH);
        dst.readFromNBT(legacy);
        assertEquals(777, dst.getTransferAmount());

        legacy.setInteger("TransferAmount", 0);
        dst.getFluidFilterContainer().setTransferSize(10);
        dst.readFromNBT(legacy);
        assertEquals(10, dst.getTransferAmount());
    }

    @Test
    void fluidVoidingAdvancedModeNbtAndSyncResetMaxTransferSize() {
        CoverFluidVoidingAdvanced any = new CoverFluidVoidingAdvanced(def("test_fva_m1", ItemStack.EMPTY), mock(CoverableView.class), EnumFacing.NORTH);
        any.setWorkingEnabled(false);
        any.setPumpMode(PumpMode.IMPORT);
        NBTTagCompound tag = new NBTTagCompound();
        any.writeToNBT(tag);
        CoverableView dstView = mock(CoverableView.class);
        CoverFluidVoidingAdvanced dst = new CoverFluidVoidingAdvanced(def("test_fva_m2", ItemStack.EMPTY), dstView, EnumFacing.NORTH);
        dst.setVoidingMode(VoidingMode.VOID_OVERFLOW);
        verify(dstView, atLeastOnce()).markDirty();
        dst.setVoidingMode(VoidingMode.VOID_ANY);
        assertEquals(1, dst.getFluidFilterContainer().getMaxTransferSize());
        dst.setVoidingMode(VoidingMode.VOID_OVERFLOW);
        dst.readFromNBT(tag);
        assertEquals(1, dst.getFluidFilterContainer().getMaxTransferSize());
        assertFalse(dst.isWorkingEnabled());
        assertEquals(PumpMode.IMPORT, dst.getPumpMode());
        dst.setVoidingMode(VoidingMode.VOID_OVERFLOW);
        dst.setPumpMode(PumpMode.EXPORT);
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        try {
            any.writeInitialSyncData(buf);
            dst.readInitialSyncData(buf);
            assertEquals(1, dst.getFluidFilterContainer().getMaxTransferSize());
            assertEquals(PumpMode.IMPORT, dst.getPumpMode());
        } finally { buf.release(); }
    }

    @Test
    void itemVoidingAdvancedResetsMaxTransferSizeAndPreservesSuperNbt() {
        CoverItemVoidingAdvanced any = new CoverItemVoidingAdvanced(def("test_iva_any", ItemStack.EMPTY), mock(CoverableView.class), EnumFacing.NORTH);
        assertEquals(1, any.getItemFilterContainer().getMaxTransferSize());
        any.setWorkingEnabled(false);
        NBTTagCompound tag = new NBTTagCompound();
        any.writeToNBT(tag);
        assertTrue(tag.hasKey("WorkingAllowed") && !tag.getBoolean("WorkingAllowed"));
        CoverableView modeView = mock(CoverableView.class);
        CoverItemVoidingAdvanced dst = new CoverItemVoidingAdvanced(def("test_iva_dst", ItemStack.EMPTY), modeView, EnumFacing.NORTH);
        dst.setVoidingMode(VoidingMode.VOID_OVERFLOW);
        verify(modeView, atLeastOnce()).markDirty();
        dst.readFromNBT(tag);
        assertEquals(1, dst.getItemFilterContainer().getMaxTransferSize());
        assertFalse(dst.isWorkingEnabled());
        dst.setVoidingMode(VoidingMode.VOID_OVERFLOW);
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        try {
            any.writeInitialSyncData(buf);
            dst.readInitialSyncData(buf);
            assertEquals(1, dst.getItemFilterContainer().getMaxTransferSize());
        } finally { buf.release(); }
    }

    @Test
    void itemFilterModernAndLegacyBlacklistNbtRoundTrip() {
        CoverItemFilter src = new CoverItemFilter(def("test_if_mk", itemFilterStack.copy()), mock(CoverableView.class), EnumFacing.NORTH, "t", null);
        src.getFilterContainer().setFilterStack(itemFilterStack.copy());
        NBTTagCompound tag = new NBTTagCompound();
        src.writeToNBT(tag);
        assertTrue(tag.hasKey("Filter"));
        CoverItemFilter dst = new CoverItemFilter(def("test_if_mk2", itemFilterStack.copy()), mock(CoverableView.class), EnumFacing.NORTH, "t", null);
        dst.readFromNBT(tag);
        assertTrue(dst.getFilterContainer().hasFilter());
        assertFalse(dst.getFilterContainer().isBlacklistFilter());
        NBTTagCompound legacy = new NBTTagCompound();
        legacy.setBoolean("IsBlacklist", true);
        dst.readFromNBT(legacy);
        assertTrue(dst.getFilterContainer().isBlacklistFilter());
        CoverItemFilter fromInv = new CoverItemFilter(def("test_if_mk3", ItemStack.EMPTY), mock(CoverableView.class), EnumFacing.NORTH, "t", null);
        legacy.setTag("FilterInventory", tag.getCompoundTag("Filter").getCompoundTag("FilterInventory"));
        fromInv.readFromNBT(legacy);
        assertTrue(fromInv.getFilterContainer().hasFilter());
        assertTrue(fromInv.getFilterContainer().isBlacklistFilter());
    }

    @Test
    void fluidFilterModernAndLegacyBlacklistNbtRoundTrip() {
        CoverFluidFilter src = new CoverFluidFilter(def("test_ff_mk", fluidFilterStack.copy()), mock(CoverableView.class), EnumFacing.NORTH, "t", null);
        src.getFilterContainer().setFilterStack(fluidFilterStack.copy());
        NBTTagCompound tag = new NBTTagCompound();
        src.writeToNBT(tag);
        assertTrue(tag.hasKey("Filter"));
        CoverFluidFilter dst = new CoverFluidFilter(def("test_ff_mk2", fluidFilterStack.copy()), mock(CoverableView.class), EnumFacing.NORTH, "t", null);
        dst.readFromNBT(tag);
        assertTrue(dst.getFilterContainer().hasFilter());
        assertFalse(dst.getFilterContainer().isBlacklistFilter());
        NBTTagCompound legacy = new NBTTagCompound();
        legacy.setBoolean("IsBlacklist", true);
        dst.readFromNBT(legacy);
        assertTrue(dst.getFilterContainer().isBlacklistFilter());
        CoverFluidFilter fromInv = new CoverFluidFilter(def("test_ff_mk3", ItemStack.EMPTY), mock(CoverableView.class), EnumFacing.NORTH, "t", null);
        legacy.setTag("FilterInventory", tag.getCompoundTag("Filter").getCompoundTag("FilterInventory"));
        fromInv.readFromNBT(legacy);
        assertTrue(fromInv.getFilterContainer().hasFilter());
        assertTrue(fromInv.getFilterContainer().isBlacklistFilter());
    }
}
