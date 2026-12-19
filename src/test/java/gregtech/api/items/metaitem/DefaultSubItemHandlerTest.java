package gregtech.api.items.metaitem;

import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.IElectricItem;
import gregtech.api.capability.impl.GTFluidHandlerItemStack;
import gregtech.api.modules.IModuleManager;
import gregtech.common.ConfigHolder;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.NonNullList;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;

class DefaultSubItemHandlerTest {

    private static IModuleManager prevModule;
    private static Capability<IElectricItem> prevElectricCap;
    private static Capability<IFluidHandlerItem> prevFluidCap;
    private static Fluid testFluid;

    @SuppressWarnings("unchecked")
    @BeforeAll
    static void setUp() {
        prevModule = RecipeUnitTestFixtures.initHeadless();
        prevElectricCap = GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM;
        prevFluidCap = CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY;
        if (GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM == null) {
            GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM = Mockito.mock(Capability.class);
        }
        if (CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY == null) {
            CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY = Mockito.mock(Capability.class);
        }
        testFluid = RecipeUnitTestFixtures.testFluid("test_subitem_fluid_14d");
    }

    @AfterAll
    static void tearDown() {
        GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM = prevElectricCap;
        CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY = prevFluidCap;
        RecipeUnitTestFixtures.restoreModuleManager(prevModule);
    }

    @Test
    void getItemSubTypeFormatsPlainEmptyAndFilledFluidContainers() {
        ItemStack plain = new ItemStack(Items.STICK);
        assertEquals("", DefaultSubItemHandler.INSTANCE.getItemSubType(plain));
        assertEquals("", DefaultSubItemHandler.getFluidContainerSubType(plain));

        ItemStack cell = restrictedCellStack();
        assertEquals("f=empty", DefaultSubItemHandler.INSTANCE.getItemSubType(cell));
        IFluidHandlerItem handler = cell.getCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null);
        handler.fill(new FluidStack(testFluid, 1000), true);
        assertEquals("f=test_subitem_fluid_14d", DefaultSubItemHandler.INSTANCE.getItemSubType(cell));
    }

    @Test
    void getSubItemsRespectsSearchTabCapabilityAndHideFilledConfig() {
        boolean prevHide = ConfigHolder.compat.hideFilledCellsInJEI;
        try {
            ItemStack plain = new ItemStack(Items.STICK);
            NonNullList<ItemStack> plainSubs = NonNullList.create();
            ConfigHolder.compat.hideFilledCellsInJEI = false;
            DefaultSubItemHandler.INSTANCE.getSubItems(plain, CreativeTabs.SEARCH, plainSubs);
            assertEquals(1, plainSubs.size());

            ItemStack cell = restrictedCellStack();
            NonNullList<ItemStack> miscSubs = NonNullList.create();
            DefaultSubItemHandler.INSTANCE.getSubItems(cell, CreativeTabs.MISC, miscSubs);
            assertEquals(1, miscSubs.size());

            ConfigHolder.compat.hideFilledCellsInJEI = true;
            NonNullList<ItemStack> hiddenSubs = NonNullList.create();
            DefaultSubItemHandler.INSTANCE.getSubItems(cell, CreativeTabs.SEARCH, hiddenSubs);
            assertEquals(1, hiddenSubs.size());

            ConfigHolder.compat.hideFilledCellsInJEI = false;
            NonNullList<ItemStack> shownSubs = NonNullList.create();
            DefaultSubItemHandler.INSTANCE.getSubItems(cell, CreativeTabs.SEARCH, shownSubs);
            assertEquals(2, shownSubs.size());
            assertEquals("f=empty", DefaultSubItemHandler.getFluidContainerSubType(shownSubs.get(0)));
            assertEquals("f=test_subitem_fluid_14d", DefaultSubItemHandler.getFluidContainerSubType(shownSubs.get(1)));
        } finally {
            ConfigHolder.compat.hideFilledCellsInJEI = prevHide;
        }
    }

    @Test
    void addFluidContainerVariantsSkipsMissingCapNullDrainAndZeroAmount() {
        NonNullList<ItemStack> plainOut = NonNullList.create();
        DefaultSubItemHandler.addFluidContainerVariants(new ItemStack(Items.STICK), plainOut);
        assertTrue(plainOut.isEmpty());

        IFluidHandlerItem zeroDrain = Mockito.mock(IFluidHandlerItem.class);
        when(zeroDrain.drain(anyInt(), anyBoolean())).thenReturn(new FluidStack(testFluid, 0));
        NonNullList<ItemStack> zeroOut = NonNullList.create();
        DefaultSubItemHandler.addFluidContainerVariants(mockFluidCapStack(zeroDrain), zeroOut);
        assertTrue(zeroOut.isEmpty());

        NonNullList<ItemStack> singleOut = NonNullList.create();
        DefaultSubItemHandler.addFluidContainerVariants(restrictedCellStack(), singleOut);
        assertEquals(1, singleOut.size());
        assertEquals("f=test_subitem_fluid_14d", DefaultSubItemHandler.getFluidContainerSubType(singleOut.get(0)));
    }

    private static ItemStack restrictedCellStack() {
        Item item = new Item() {
            @Override
            public ICapabilityProvider initCapabilities(ItemStack s, NBTTagCompound n) {
                return new GTFluidHandlerItemStack(s, 1000) {
                    @Override
                    public boolean canFillFluidType(FluidStack fluid) {
                        return fluid != null && fluid.getFluid() == testFluid;
                    }
                };
            }
        };
        return new ItemStack(item);
    }

    private static ItemStack mockFluidCapStack(IFluidHandlerItem handler) {
        Item item = new Item() {
            @Override
            public ICapabilityProvider initCapabilities(ItemStack s, NBTTagCompound n) {
                return new ICapabilityProvider() {
                    @Override
                    public boolean hasCapability(Capability<?> c, EnumFacing f) {
                        return c == CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY;
                    }
                    @SuppressWarnings("unchecked")
                    @Override
                    public <T> T getCapability(Capability<T> c, EnumFacing f) {
                        return c == CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY ? (T) handler : null;
                    }
                };
            }
        };
        return new ItemStack(item);
    }
}
