package gregtech.api.util;

import gregtech.api.capability.impl.FluidTankList;
import gregtech.api.modules.IModuleManager;
import gregtech.testutil.FluidSyncTestFixtures;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.templates.FluidHandlerItemStackSimple;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.items.ItemStackHandler;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GTTransferUtilsFluidContainerRecoveryTest {

    private static IModuleManager previousModuleManager;
    private static Item capThrowingItem;
    private static boolean throwOnGetCapability;

    @BeforeAll
    static void setUp() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
        ResourceLocation key = new ResourceLocation("minecraft", "test_throwing_cap_fluid_item");
        Item existing = ForgeRegistries.ITEMS.getValue(key);
        if (existing != null) {
            capThrowingItem = existing;
        } else {
            capThrowingItem = new Item() {
                @Override
                public ICapabilityProvider initCapabilities(ItemStack s, NBTTagCompound n) {
                    return new ICapabilityProvider() {
                        @Override public boolean hasCapability(Capability<?> c, EnumFacing f) {
                            return c == CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY;
                        }
                        @SuppressWarnings("unchecked")
                        @Override public <T> T getCapability(Capability<T> c, EnumFacing f) {
                            if (c != CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY) return null;
                            if (throwOnGetCapability) {
                                throw new IllegalStateException("capability lookup failed");
                            }
                            return (T) new FluidHandlerItemStackSimple.SwapEmpty(
                                    s, FluidSyncTestFixtures.bucketStack(null, 1), 1000);
                        }
                    };
                }
            }.setRegistryName(key);
            ForgeRegistries.ITEMS.register(capThrowingItem);
        }
    }

    @AfterAll
    static void tearDown() {
        throwOnGetCapability = false;
        RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager);
    }

    @Test
    void realFillThrowWithStackedCellsDeliversEmptyCellToOutputSlot() {
        FluidTank tank = new FluidTank(4000) {
            @Override public int fill(FluidStack r, boolean doFill) {
                if (doFill) throw new IllegalStateException("real fill failed");
                return super.fill(r, false);
            }
        };
        ItemStackHandler inv = new ItemStackHandler(2);
        inv.setStackInSlot(0, FluidSyncTestFixtures.fluidCell(FluidRegistry.WATER, 2));

        GTTransferUtils.fillInternalTankFromFluidContainer(tank, inv, 0, 1);

        assertEquals(1, inv.getStackInSlot(0).getCount());
        assertEquals(1000, FluidSyncTestFixtures.fluidAmount(inv.getStackInSlot(0), FluidRegistry.WATER));
        assertEquals(1, inv.getStackInSlot(1).getCount());
        assertNull(FluidUtil.getFluidContained(inv.getStackInSlot(1)));
    }

    @Test
    void reorderedMultiTankListNeverMisattributesUntouchedTankA() {
        FluidTank tankA = new FluidTank(new FluidStack(FluidRegistry.WATER, 1000), 1000);
        tankA.setCanDrain(true);
        FluidTank tankB = new FluidTank(1000);
        tankB.setCanDrain(false);
        FluidTankList reorderingList = reorderingTankList(tankA, tankB);
        ItemStackHandler inv = new ItemStackHandler(2) {
            @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
                return slot == 1 && !simulate ? stack : super.insertItem(slot, stack, simulate);
            }
        };
        inv.setStackInSlot(0, FluidSyncTestFixtures.bucketStack(FluidRegistry.WATER, 1));

        GTTransferUtils.fillInternalTankFromFluidContainer(reorderingList, inv, 0, 1);

        assertEquals(1000, tankA.getFluidAmount());
        assertEquals(1000, tankB.getFluidAmount());
        assertEquals(1, inv.getStackInSlot(0).getCount());
        assertNull(FluidUtil.getFluidContained(inv.getStackInSlot(0)));
        assertTrue(inv.getStackInSlot(1).isEmpty());
    }

    @Test
    void getFluidHandlerThrowingDuringPartialCopyDrainIsCaughtAndSettled() {
        try {
            FluidTank tank = new FluidTank(4000) {
                @Override public int fill(FluidStack r, boolean doFill) {
                    if (!doFill) return super.fill(r, false);
                    int filled = super.fill(new FluidStack(r, Math.min(r.amount, 400)), true);
                    throwOnGetCapability = true;
                    return filled;
                }
            };
            ItemStackHandler inv = new ItemStackHandler(2);
            throwOnGetCapability = false;
            inv.setStackInSlot(0, FluidSyncTestFixtures.fluidCell(capThrowingItem, FluidRegistry.WATER, 1));

            GTTransferUtils.fillInternalTankFromFluidContainer(tank, inv, 0, 1);

            throwOnGetCapability = false;
            assertEquals(0, tank.getFluidAmount());
            assertEquals(1000, FluidSyncTestFixtures.fluidAmount(inv.getStackInSlot(0), FluidRegistry.WATER));
            assertTrue(inv.getStackInSlot(1).isEmpty());
        } finally {
            throwOnGetCapability = false;
        }
    }

    private static FluidTankList reorderingTankList(FluidTank tankA, FluidTank tankB) {
        return new FluidTankList(true, tankA, tankB) {
            private List<ITankEntry> mutableView;
            @Override public @NotNull List<ITankEntry> getFluidTanks() {
                if (mutableView == null) mutableView = new ArrayList<>(super.getFluidTanks());
                return mutableView;
            }
            @Override public int fill(FluidStack resource, boolean doFill) {
                int filled = super.fill(resource, doFill);
                if (doFill && filled > 0) Collections.reverse(getFluidTanks());
                return filled;
            }
        };
    }
}
