package gregtech.api.recipes;

import gregtech.api.items.metaitem.MetaItem;
import gregtech.api.items.metaitem.StandardMetaItem;
import gregtech.api.modules.IModuleManager;
import gregtech.common.items.MetaItems;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
import net.minecraftforge.fluids.capability.IFluidTankProperties;
import net.minecraftforge.fluids.capability.templates.FluidHandlerItemStack;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class FluidKeyAndCellInputTest {

    private static IModuleManager prevModules;
    private static MetaItem<?>.MetaValueItem prevFluidCell;
    private static MetaItem<?>.MetaValueItem capCell;
    private static MetaItem<?>.MetaValueItem noCapCell;
    private static Fluid fluidA;
    private static Fluid fluidB;

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
        prevFluidCell = MetaItems.FLUID_CELL;
        fluidA = RecipeUnitTestFixtures.testFluid("s1_fkey_a");
        fluidB = RecipeUnitTestFixtures.testFluid("s1_fkey_b");

        StandardMetaItem item = new StandardMetaItem() {
            @Override
            public @Nullable ICapabilityProvider initCapabilities(@NotNull ItemStack stack,
                                                                  @Nullable NBTTagCompound nbt) {
                if (stack.getMetadata() == 2) {
                    return null;
                }
                return new ICapabilityProvider() {
                    @Override
                    public boolean hasCapability(@NotNull Capability<?> capability, @Nullable EnumFacing facing) {
                        return capability == CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY;
                    }

                    @SuppressWarnings("unchecked")
                    @Override
                    public <T> T getCapability(@NotNull Capability<T> capability, @Nullable EnumFacing facing) {
                        if (capability != CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY) return null;
                        NBTTagCompound tag = stack.getTagCompound();
                        if (tag != null && tag.hasKey("mode")) {
                            IFluidHandlerItem bad = mock(IFluidHandlerItem.class);
                            String mode = tag.getString("mode");
                            if ("null".equals(mode)) when(bad.getTankProperties()).thenReturn(null);
                            else if ("empty".equals(mode)) when(bad.getTankProperties()).thenReturn(new IFluidTankProperties[0]);
                            else when(bad.getTankProperties()).thenReturn(new IFluidTankProperties[] { null });
                            return (T) bad;
                        }
                        return (T) new FluidHandlerItemStack(stack, 1000);
                    }
                };
            }
        };
        item.setRegistryName(new ResourceLocation("gt_issue13_s1_cell", "meta_item"));
        capCell = item.addItem(1, "fluid_cell");
        noCapCell = item.addItem(2, "no_cap_cell");
        ForgeRegistries.ITEMS.register(item);
        MetaItems.FLUID_CELL = capCell;
    }

    @AfterAll
    static void restore() {
        MetaItems.FLUID_CELL = prevFluidCell;
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    @Test
    void fluidKeyEqualsHashCodeCopyAndToStringCoverTagCases() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("k", 7);
        FluidKey a1 = new FluidKey(new FluidStack(fluidA, 250));
        FluidKey a2 = new FluidKey(new FluidStack(fluidA, 500));
        FluidKey aEmpty = new FluidKey(new FluidStack(fluidA, 250, new NBTTagCompound()));
        FluidKey aTag = new FluidKey(new FluidStack(fluidA, 250, tag));
        FluidKey b = new FluidKey(new FluidStack(fluidB, 250));

        assertEquals(a1, a1);
        assertEquals(a1, a2);
        assertEquals(a1.hashCode(), a2.hashCode());
        assertNotEquals(a1, b);
        assertNotEquals(a1, aTag);
        assertNotEquals(aTag, a1);
        assertNotEquals(a1, aEmpty);
        assertEquals(a1.hashCode(), aEmpty.hashCode());
        assertNotEquals(aTag.hashCode(), a1.hashCode());
        assertFalse(a1.equals("not-a-key"));
        assertEquals(aTag, aTag.copy());
        assertSame(fluidA, a1.getFluid());
        assertTrue(aTag.toString().contains(fluidA.getName()));
        assertTrue(aTag.toString().contains("tag="));
    }

    @Test
    void fluidCellInputMatchesFilledCellAndRejectsWrongStacks() {
        FluidCellInput input = new FluidCellInput(fluidA);
        ItemStack filled = FluidCellInput.getFilledCell(fluidA, 3);
        assertEquals(3, filled.getCount());
        assertTrue(input.acceptsStack(filled));
        assertFalse(input.acceptsStack(null));
        assertFalse(input.acceptsStack(ItemStack.EMPTY));
        assertFalse(input.acceptsStack(new ItemStack(Items.STICK)));
        assertFalse(input.acceptsStack(FluidCellInput.getFilledCell(fluidB)));

        ItemStack partial = capCell.getStackForm();
        partial.getCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null)
                .fill(new FluidStack(fluidA, 500), true);
        assertFalse(input.acceptsStack(partial));
    }

    @Test
    void fluidCellInputGuardsInvalidTankPropertiesAndMissingCapability() {
        FluidCellInput input = new FluidCellInput(fluidA);
        for (String mode : new String[] { "null", "empty", "nullElem" }) {
            ItemStack bad = capCell.getStackForm();
            NBTTagCompound t = new NBTTagCompound();
            t.setString("mode", mode);
            bad.setTagCompound(t);
            assertFalse(input.acceptsStack(bad));
        }

        MetaItems.FLUID_CELL = noCapCell;
        try {
            assertThrows(IllegalStateException.class, () -> FluidCellInput.getFilledCell(fluidA));
            assertFalse(input.acceptsStack(noCapCell.getStackForm()));
            assertNull(noCapCell.getStackForm().getCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null));
        } finally {
            MetaItems.FLUID_CELL = capCell;
        }
    }
}
