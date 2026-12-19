package gregtech.common.crafting;

import gregtech.api.modules.IModuleManager;
import gregtech.api.util.DummyContainer;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
import net.minecraftforge.fluids.capability.IFluidTankProperties;
import net.minecraftforge.fluids.capability.templates.FluidHandlerItemStack;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class FluidReplaceRecipeBucketAndEdgeTest {

    private static final class ContainerOnlyItem extends Item {
        @Override public boolean hasContainerItem(ItemStack stack) { return true; }
        @Override public ItemStack getContainerItem(ItemStack stack) { return new ItemStack(Items.BOWL); }
    }

    private static ICapabilityProvider capProvider(IFluidHandlerItem handler) {
        return new ICapabilityProvider() {
            @Override public boolean hasCapability(@NotNull Capability<?> c, @Nullable EnumFacing f) { return c == CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY; }
            @SuppressWarnings("unchecked")
            @Override public <T> @Nullable T getCapability(@NotNull Capability<T> c, @Nullable EnumFacing f) { return c == CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY ? (T) handler : null; }
        };
    }

    private static final class TankItem extends Item {
        @Override public @Nullable ICapabilityProvider initCapabilities(@NotNull ItemStack s, @Nullable NBTTagCompound n) { return capProvider(new FluidHandlerItemStack(s, 1000)); }
    }

    private static final class MockTankItem extends Item {
        private final IFluidHandlerItem handler;
        private MockTankItem(IFluidHandlerItem handler) { this.handler = handler; }
        @Override public @Nullable ICapabilityProvider initCapabilities(@NotNull ItemStack s, @Nullable NBTTagCompound n) { return capProvider(handler); }
    }

    private static IModuleManager prevModules;
    private static Capability<IFluidHandlerItem> prevItemFluidCap;
    private static TankItem tankItem;
    private static ContainerOnlyItem containerOnly;
    private static Fluid milk;
    private static Fluid plain;

    @SuppressWarnings("unchecked")
    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
        prevItemFluidCap = CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY;
        if (prevItemFluidCap == null) {
            CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY = mock(Capability.class, CALLS_REAL_METHODS);
        }
        tankItem = new TankItem();
        containerOnly = new ContainerOnlyItem();
        milk = RecipeUnitTestFixtures.testFluid("milk");
        plain = RecipeUnitTestFixtures.testFluid("s3_fr_plain");
    }

    @AfterAll
    static void restore() {
        CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY = prevItemFluidCap;
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    private static ItemStack filled(Fluid fluid, int amount) {
        ItemStack s = new ItemStack(tankItem);
        s.getCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null).fill(new FluidStack(fluid, amount), true);
        return s;
    }

    private static ItemStack mockOutput(FluidStack fluid) {
        IFluidHandlerItem h = mock(IFluidHandlerItem.class);
        when(h.drain(Integer.MAX_VALUE, false)).thenReturn(fluid);
        return new ItemStack(new MockTankItem(h));
    }

    private static IFluidHandlerItem singleTankHandler(FluidStack propStack, FluidStack simDrain,
                                                       FluidStack actDrain, int fillResult) {
        IFluidHandlerItem h = mock(IFluidHandlerItem.class);
        IFluidTankProperties p = mock(IFluidTankProperties.class);
        when(p.getContents()).thenReturn(propStack);
        when(h.getTankProperties()).thenReturn(new IFluidTankProperties[] { p });
        when(h.drain(Integer.MAX_VALUE, false)).thenReturn(simDrain);
        when(h.drain(Integer.MAX_VALUE, true)).thenReturn(actDrain);
        when(h.fill(any(FluidStack.class), eq(true))).thenReturn(fillResult);
        return h;
    }

    private static InventoryCrafting grid(ItemStack... stacks) {
        InventoryCrafting inv = new InventoryCrafting(new DummyContainer(), 2, 1);
        for (int i = 0; i < stacks.length; i++) inv.setInventorySlotContents(i, stacks[i]);
        return inv;
    }

    @Test
    void bucketOutputsHandleWaterLavaAndMilk() {
        FluidReplaceRecipe toWater = new FluidReplaceRecipe(false, null, filled(FluidRegistry.WATER, 1000),
                "A", 'A', Items.LAVA_BUCKET);
        assertEquals(Items.WATER_BUCKET, toWater.getCraftingResult(grid(new ItemStack(Items.LAVA_BUCKET))).getItem());
        assertTrue(toWater.canReplaceContainer(new ItemStack(Items.MILK_BUCKET)));
        FluidReplaceRecipe toLava = new FluidReplaceRecipe(false, null, filled(FluidRegistry.LAVA, 1000),
                "A", 'A', Items.WATER_BUCKET);
        assertEquals(Items.LAVA_BUCKET, toLava.getCraftingResult(grid(new ItemStack(Items.WATER_BUCKET))).getItem());
        FluidReplaceRecipe toMilk = new FluidReplaceRecipe(false, null, filled(milk, 1000),
                "A", 'A', Items.WATER_BUCKET);
        assertEquals(Items.MILK_BUCKET, toMilk.getCraftingResult(grid(new ItemStack(Items.WATER_BUCKET))).getItem());
    }

    @Test
    void bucketOutputsHandleEmptyTagNonEmptyTagAndPlainFluid() {
        FluidReplaceRecipe emptyTag = new FluidReplaceRecipe(false, null,
                mockOutput(new FluidStack(FluidRegistry.WATER, 1000, new NBTTagCompound())),
                "A", 'A', Items.LAVA_BUCKET);
        assertEquals(Items.WATER_BUCKET, emptyTag.getCraftingResult(grid(new ItemStack(Items.LAVA_BUCKET))).getItem());
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("k", "v");
        FluidReplaceRecipe tagged = new FluidReplaceRecipe(false, null,
                mockOutput(new FluidStack(FluidRegistry.WATER, 1000, tag)), "A", 'A', Items.LAVA_BUCKET);
        assertTrue(tagged.getCraftingResult(grid(new ItemStack(Items.LAVA_BUCKET))).isEmpty());
        FluidReplaceRecipe unsupported = new FluidReplaceRecipe(false, null, filled(plain, 1000),
                "A", 'A', Items.WATER_BUCKET);
        assertFalse(unsupported.canReplaceContainer(new ItemStack(Items.WATER_BUCKET)));
    }

    @Test
    void remainingItemsRespectIsClearingForNonFluidContainers() {
        FluidReplaceRecipe keep = new FluidReplaceRecipe(false, null, filled(FluidRegistry.WATER, 1000),
                "AB", 'A', tankItem, 'B', containerOnly);
        var rem = keep.getRemainingItems(grid(filled(FluidRegistry.LAVA, 1000), new ItemStack(containerOnly)));
        assertTrue(rem.get(0).isEmpty());
        assertEquals(Items.BOWL, rem.get(1).getItem());

        FluidReplaceRecipe clear = new FluidReplaceRecipe(true, null, filled(FluidRegistry.WATER, 1000),
                "A", 'A', containerOnly);
        assertTrue(clear.getRemainingItems(grid(new ItemStack(containerOnly))).get(0).isEmpty());
    }

    @Test
    void nonBucketPartialDrainFillAndMatchesRejectInvalidContainers() {
        FluidReplaceRecipe r = new FluidReplaceRecipe(false, null, filled(FluidRegistry.WATER, 1000),
                "A", 'A', tankItem);
        assertFalse(r.matches(grid(filled(FluidRegistry.LAVA, 500)), null));
        assertFalse(r.canReplaceContainer(new ItemStack(Items.STICK)));

        FluidStack lava = new FluidStack(FluidRegistry.LAVA, 1000);
        assertFalse(r.canReplaceContainer(new ItemStack(new MockTankItem(
                singleTankHandler(lava, lava, null, 1000)))));
        assertFalse(r.canReplaceContainer(new ItemStack(new MockTankItem(
                singleTankHandler(lava, lava, new FluidStack(FluidRegistry.LAVA, 500), 1000)))));
        assertFalse(r.canReplaceContainer(new ItemStack(new MockTankItem(
                singleTankHandler(lava, lava, lava, 500)))));
    }

    @Test
    void hasSingle1000mBFluidHandlesNullPropsZeroAmountAndBadDrain() {
        IFluidHandlerItem nullProps = mock(IFluidHandlerItem.class);
        assertFalse(FluidReplaceRecipe.hasSingle1000mBFluid(nullProps));

        IFluidTankProperties zero = mock(IFluidTankProperties.class);
        when(zero.getContents()).thenReturn(new FluidStack(FluidRegistry.WATER, 0));
        IFluidTankProperties full = mock(IFluidTankProperties.class);
        when(full.getContents()).thenReturn(new FluidStack(FluidRegistry.WATER, 1000));
        IFluidHandlerItem zeroAndFull = mock(IFluidHandlerItem.class);
        when(zeroAndFull.getTankProperties()).thenReturn(new IFluidTankProperties[] { zero, full });
        when(zeroAndFull.drain(Integer.MAX_VALUE, false)).thenReturn(new FluidStack(FluidRegistry.WATER, 1000));
        assertTrue(FluidReplaceRecipe.hasSingle1000mBFluid(zeroAndFull));

        FluidStack water = new FluidStack(FluidRegistry.WATER, 1000);
        assertFalse(FluidReplaceRecipe.hasSingle1000mBFluid(singleTankHandler(water, null, null, 0)));
        assertFalse(FluidReplaceRecipe.hasSingle1000mBFluid(
                singleTankHandler(water, new FluidStack(FluidRegistry.WATER, 500), null, 0)));
    }
}
