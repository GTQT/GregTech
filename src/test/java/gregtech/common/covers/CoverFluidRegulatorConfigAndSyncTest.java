package gregtech.common.covers;

import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
import gregtech.api.items.metaitem.StandardMetaItem;
import gregtech.api.modules.IModuleManager;
import gregtech.common.covers.CoverPump.PumpMode;
import gregtech.common.covers.filter.IFilter;
import gregtech.common.covers.filter.SimpleFluidFilter;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class CoverFluidRegulatorConfigAndSyncTest {

    private static IModuleManager prevModuleManager;
    private static Fluid water;
    private static ItemStack fluidFilterStack;

    @BeforeAll
    static void init() {
        prevModuleManager = RecipeUnitTestFixtures.initHeadless();
        water = RecipeUnitTestFixtures.testFluid("gt_unit_reg_cfg_water");
        StandardMetaItem meta = new StandardMetaItem();
        meta.setRegistryName(new ResourceLocation("gt_issue12_s1_reg_test", "meta_item"));
        meta.addItem(1, "fluid_filter").addComponents(IFilter.factory(SimpleFluidFilter::new));
        ForgeRegistries.ITEMS.register(meta);
        fluidFilterStack = new ItemStack(meta, 1, 1);
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModuleManager);
    }

    private static CoverFluidRegulator createRegulator(CoverableView view, int maxRate) {
        CoverDefinition def = new CoverDefinition(new ResourceLocation("gregtech", "test_reg_cfg"),
                (d, v, s) -> null, ItemStack.EMPTY);
        return new CoverFluidRegulator(def, view, EnumFacing.NORTH, 4, maxRate);
    }

    @Test
    void readFromNbtPreservesTransferExactSizeAboveLegacy1024Cap() {
        CoverableView view = mock(CoverableView.class);
        CoverFluidRegulator src = createRegulator(view, 81_920);
        src.setTransferMode(TransferMode.TRANSFER_EXACT);
        src.getFluidFilterContainer().setTransferSize(40_000);

        NBTTagCompound tag = new NBTTagCompound();
        src.writeToNBT(tag);
        CoverFluidRegulator loaded = createRegulator(view, 81_920);
        loaded.readFromNBT(tag);

        assertEquals(TransferMode.TRANSFER_EXACT, loaded.getTransferMode());
        assertEquals(81_920, loaded.getMaxTransferRate());
        assertEquals(81_920, loaded.getFluidFilterContainer().getMaxTransferSize());
        assertEquals(40_000, loaded.getFluidFilterContainer().getTransferSize());
    }

    @Test
    void readInitialSyncDataUpdatesFilterMaxTransferSizeForMode() {
        CoverFluidRegulator src = createRegulator(mock(CoverableView.class), 81_920);
        src.setTransferMode(TransferMode.KEEP_EXACT);
        CoverFluidRegulator dst = createRegulator(mock(CoverableView.class), 81_920);
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        try {
            src.writeInitialSyncData(buf);
            dst.readInitialSyncData(buf);
            assertEquals(TransferMode.KEEP_EXACT, dst.getTransferMode());
            assertEquals(Integer.MAX_VALUE, dst.getFluidFilterContainer().getMaxTransferSize());
        } finally {
            buf.release();
        }
    }

    @Test
    void setTransferModeUpdatesMaxRateAndMarksDirtyOnlyOnChange() {
        CoverableView view = mock(CoverableView.class);
        CoverFluidRegulator regulator = createRegulator(view, 81_920);

        assertEquals(1, regulator.getMaxTransferRate());
        regulator.setTransferMode(TransferMode.TRANSFER_EXACT);
        assertEquals(81_920, regulator.getMaxTransferRate());
        regulator.setTransferMode(TransferMode.KEEP_EXACT);
        assertEquals(Integer.MAX_VALUE, regulator.getMaxTransferRate());
        regulator.setTransferMode(TransferMode.RETAIN_EXACT);
        assertEquals(Integer.MAX_VALUE, regulator.getMaxTransferRate());
        regulator.setTransferMode(TransferMode.RETAIN_EXACT);
        verify(view, atLeastOnce()).markDirty();
    }

    @Test
    void doTransferFluidsInternalDispatchesImportAndExportAcrossModes() {
        CoverFluidRegulator regulator = createRegulator(mock(CoverableView.class), 4000);
        FluidTank myTank = new FluidTank(new FluidStack(water, 2000), 4000);
        FluidTank other = new FluidTank(new FluidStack(water, 500), 4000);

        regulator.setPumpMode(PumpMode.EXPORT);
        regulator.setTransferMode(TransferMode.KEEP_EXACT);
        regulator.getFluidFilterContainer().setTransferSize(1000);
        assertEquals(500, regulator.doTransferFluidsInternal(myTank, other, 2000));
        assertEquals(1000, other.getFluidAmount());

        regulator.setPumpMode(PumpMode.IMPORT);
        regulator.setTransferMode(TransferMode.RETAIN_EXACT);
        regulator.getFluidFilterContainer().setTransferSize(600);
        assertEquals(400, regulator.doTransferFluidsInternal(myTank, other, 2000));
        assertEquals(600, other.getFluidAmount());
    }

    @Test
    void legacyNbtWithoutFilterV2ConfiguresSimpleFluidFilterTanks() {
        CoverFluidRegulator regulator = createRegulator(mock(CoverableView.class), 10_000);
        regulator.setTransferMode(TransferMode.TRANSFER_EXACT);
        regulator.getFluidFilterContainer().setFilterStack(fluidFilterStack.copy());
        SimpleFluidFilter filter = (SimpleFluidFilter) regulator.getFluidFilterContainer().getFilter();
        filter.getFilterReader().getFluidTank(0).setFluid(new FluidStack(water, 100));

        NBTTagCompound tag = new NBTTagCompound();
        regulator.writeToNBT(tag);
        tag.removeTag("filterv2");
        tag.setInteger("TransferAmount", 750);

        regulator.readFromNBT(tag);
        SimpleFluidFilter loaded = (SimpleFluidFilter) regulator.getFluidFilterContainer().getFilter();
        assertEquals(750, loaded.getFilterReader().getFluidStack(0).amount);
    }
}
