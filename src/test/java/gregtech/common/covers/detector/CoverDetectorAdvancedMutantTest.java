package gregtech.common.covers.detector;

import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
import gregtech.api.items.metaitem.StandardMetaItem;
import gregtech.api.modules.IModuleManager;
import gregtech.common.covers.filter.IFilter;
import gregtech.common.covers.filter.SimpleFluidFilter;
import gregtech.common.covers.filter.SimpleItemFilter;
import gregtech.testutil.ItemHandlerTestSupport;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidTankProperties;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CoverDetectorAdvancedMutantTest {

    private static IModuleManager prevModuleManager;
    private static Capability<IItemHandler> prevItemCap;
    private static Capability<IFluidHandler> prevFluidCap;
    private static ItemStack itemFilterStack;
    private static ItemStack fluidFilterStack;
    private static final CoverDefinition FLUID_ADV = new CoverDefinition(
            new ResourceLocation("gregtech", "test_det_fa_m"), CoverDetectorFluidAdvanced::new, ItemStack.EMPTY);
    private static final CoverDefinition ITEM_ADV = new CoverDefinition(
            new ResourceLocation("gregtech", "test_det_ia_m"), CoverDetectorItemAdvanced::new, ItemStack.EMPTY);

    @BeforeAll
    @SuppressWarnings("unchecked")
    static void init() {
        prevModuleManager = RecipeUnitTestFixtures.initHeadless();
        prevItemCap = ItemHandlerTestSupport.initItemHandlerCapability();
        prevFluidCap = CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY;
        if (CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY == null) {
            CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY = mock(Capability.class, CALLS_REAL_METHODS);
        }
        StandardMetaItem meta = new StandardMetaItem();
        meta.setRegistryName(new ResourceLocation("gt_issue12_det_adv_m", "meta_item"));
        meta.addItem(1, "item_filter").addComponents(IFilter.factory(SimpleItemFilter::new));
        meta.addItem(2, "fluid_filter").addComponents(IFilter.factory(SimpleFluidFilter::new));
        ForgeRegistries.ITEMS.register(meta);
        itemFilterStack = new ItemStack(meta, 1, 1);
        fluidFilterStack = new ItemStack(meta, 1, 2);
    }

    @AfterAll
    static void restore() {
        CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY = prevFluidCap;
        ItemHandlerTestSupport.restoreItemHandlerCapability(prevItemCap);
        RecipeUnitTestFixtures.restoreModuleManager(prevModuleManager);
    }

    @Test
    void fluidAdvancedReadFromNbtHandlesLegacyIntAndLongAndRestoresFilter() {
        CoverableView view = mock(CoverableView.class);
        CoverDetectorFluidAdvanced src = new CoverDetectorFluidAdvanced(FLUID_ADV, view, EnumFacing.NORTH);
        src.fluidFilter.setFilterStack(fluidFilterStack.copy());
        NBTTagCompound tag = new NBTTagCompound();
        src.writeToNBT(tag);
        tag.setLong("min", 5_000_000_000L);
        tag.setLong("max", 9_000_000_000L);

        CoverDetectorFluidAdvanced longLoaded = new CoverDetectorFluidAdvanced(FLUID_ADV, view, EnumFacing.NORTH);
        longLoaded.readFromNBT(tag);
        assertEquals(5_000_000_000L, longLoaded.getMinValue());
        assertEquals(9_000_000_000L, longLoaded.getMaxValue());
        assertTrue(longLoaded.fluidFilter.hasFilter());

        NBTTagCompound intTag = new NBTTagCompound();
        intTag.setInteger("min", 250);
        intTag.setInteger("max", 750);
        CoverDetectorFluidAdvanced intLoaded = new CoverDetectorFluidAdvanced(FLUID_ADV, view, EnumFacing.NORTH);
        intLoaded.readFromNBT(intTag);
        assertEquals(250L, intLoaded.getMinValue());
        assertEquals(750L, intLoaded.getMaxValue());
    }

    @Test
    void itemAdvancedReadFromNbtHandlesLegacyIntAndLongAndRestoresFilter() {
        CoverableView view = mock(CoverableView.class);
        CoverDetectorItemAdvanced src = new CoverDetectorItemAdvanced(ITEM_ADV, view, EnumFacing.NORTH);
        src.itemFilter.setFilterStack(itemFilterStack.copy());
        NBTTagCompound tag = new NBTTagCompound();
        src.writeToNBT(tag);
        tag.setLong("min", 6_000_000_000L);
        tag.setLong("max", 8_000_000_000L);

        CoverDetectorItemAdvanced longLoaded = new CoverDetectorItemAdvanced(ITEM_ADV, view, EnumFacing.NORTH);
        longLoaded.readFromNBT(tag);
        assertEquals(6_000_000_000L, longLoaded.getMinValue());
        assertEquals(8_000_000_000L, longLoaded.getMaxValue());
        assertTrue(longLoaded.itemFilter.hasFilter());

        NBTTagCompound intTag = new NBTTagCompound();
        intTag.setInteger("min", 12);
        intTag.setInteger("max", 48);
        CoverDetectorItemAdvanced intLoaded = new CoverDetectorItemAdvanced(ITEM_ADV, view, EnumFacing.NORTH);
        intLoaded.readFromNBT(intTag);
        assertEquals(12L, intLoaded.getMinValue());
        assertEquals(48L, intLoaded.getMaxValue());
    }

    @Test
    void itemAdvancedUpdateRunsOnlyOnMultipleOfTwenty() {
        CoverableView view = mock(CoverableView.class);
        ItemStackHandler inv = new ItemStackHandler(1);
        inv.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 64));
        when(view.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null)).thenReturn(inv);
        CoverDetectorItemAdvanced cover = new CoverDetectorItemAdvanced(ITEM_ADV, view, EnumFacing.NORTH);
        cover.setMinValue(10L);
        cover.setMaxValue(50L);

        when(view.getOffsetTimer()).thenReturn(1L);
        cover.update();
        assertEquals(0, cover.getRedstoneSignalOutput());

        when(view.getOffsetTimer()).thenReturn(20L);
        cover.update();
        assertEquals(15, cover.getRedstoneSignalOutput());
    }

    @Test
    void fluidAdvancedUpdateRespectsRestoredFluidFilter() {
        CoverableView view = mock(CoverableView.class);
        IFluidTankProperties water = mock(IFluidTankProperties.class);
        when(water.getContents()).thenReturn(new FluidStack(FluidRegistry.WATER, 2000));
        when(water.getCapacity()).thenReturn(4000);
        IFluidHandler handler = mock(IFluidHandler.class);
        when(handler.getTankProperties()).thenReturn(new IFluidTankProperties[] { water });
        when(view.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, null)).thenReturn(handler);
        when(view.getOffsetTimer()).thenReturn(20L);

        CoverDetectorFluidAdvanced cover = new CoverDetectorFluidAdvanced(FLUID_ADV, view, EnumFacing.NORTH);
        cover.setMinValue(0L);
        cover.setMaxValue(2000L);
        cover.update();
        assertEquals(15, cover.getRedstoneSignalOutput());
    }
}
