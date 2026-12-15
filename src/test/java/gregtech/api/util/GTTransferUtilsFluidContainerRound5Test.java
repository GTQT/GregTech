package gregtech.api.util;

import gregtech.api.capability.impl.GTFluidHandlerItemStack;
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
import net.minecraftforge.fluids.capability.templates.FluidHandlerItemStack;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.items.ItemStackHandler;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GTTransferUtilsFluidContainerRound5Test {

    private static IModuleManager previousModuleManager;
    private static Item mismatchedDrainItem;
    private static Item initCapThrowItem;
    private static boolean throwGetContainer;
    private static boolean throwInitCapabilities;

    @BeforeAll
    static void setUp() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
        mismatchedDrainItem = FluidSyncTestFixtures.registerFluidHandlerItem(
                "test_mismatched_drain_overloads_item",
                s -> new FluidHandlerItemStack(s, 1000) {
                    @Override public FluidStack drain(FluidStack r, boolean doDrain) {
                        return super.drain(new FluidStack(r, Math.min(r.amount, 400)), doDrain);
                    }
                    @Override public ItemStack getContainer() {
                        if (throwGetContainer) throw new IllegalStateException("real getContainer failed");
                        return super.getContainer();
                    }
                });
        initCapThrowItem = registerInitCapThrowingItem();
    }

    @AfterAll
    static void tearDown() {
        throwGetContainer = false; throwInitCapabilities = false;
        RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager);
    }

    @Test
    void mismatchedDrainOverloadsUsesIntProbeFallbackWithoutDuplicating() {
        try {
            FluidTank tank = new FluidTank(4000) {
                @Override public int fill(FluidStack r, boolean doFill) {
                    int filled = super.fill(r, doFill);
                    if (doFill && filled > 0) throwGetContainer = true;
                    return filled;
                }
            };
            tank.setCanDrain(false);
            ItemStackHandler inv = new ItemStackHandler(2);
            inv.setStackInSlot(0, FluidSyncTestFixtures.fluidCell(mismatchedDrainItem, FluidRegistry.WATER, 1));
            throwGetContainer = false;

            GTTransferUtils.fillInternalTankFromFluidContainer(tank, inv, 0, 1);

            throwGetContainer = false;
            int containers = inv.getStackInSlot(0).getCount() + inv.getStackInSlot(1).getCount();
            int heldFluid = FluidSyncTestFixtures.fluidAmount(inv.getStackInSlot(0), FluidRegistry.WATER) +
                    FluidSyncTestFixtures.fluidAmount(inv.getStackInSlot(1), FluidRegistry.WATER);
            assertEquals(1000, tank.getFluidAmount());
            assertEquals(1, containers);
            assertEquals(0, heldFluid);
        } finally {
            throwGetContainer = false;
        }
    }

    @Test
    void postFillInitCapabilitiesThrowOnFullFillDeliversContainerWithoutEscaping() {
        try {
            FluidTank tank = initCapTriggerTank(1000);
            ItemStackHandler inv = new ItemStackHandler(2);
            inv.setStackInSlot(0, FluidSyncTestFixtures.fluidCell(initCapThrowItem, FluidRegistry.WATER, 1));

            GTTransferUtils.fillInternalTankFromFluidContainer(tank, inv, 0, 1);

            throwInitCapabilities = false;
            assertEquals(1000, tank.getFluidAmount());
            assertTrue(inv.getStackInSlot(0).isEmpty());
            assertEquals(1, inv.getStackInSlot(1).getCount());
            assertNull(FluidUtil.getFluidContained(inv.getStackInSlot(1)));
        } finally {
            throwInitCapabilities = false;
        }
    }

    @Test
    void postFillInitCapabilitiesThrowOnPartialFillRollsBackCleanly() {
        try {
            FluidTank tank = initCapTriggerTank(400);
            ItemStackHandler inv = new ItemStackHandler(2);
            inv.setStackInSlot(0, FluidSyncTestFixtures.fluidCell(initCapThrowItem, FluidRegistry.WATER, 1));

            GTTransferUtils.fillInternalTankFromFluidContainer(tank, inv, 0, 1);

            throwInitCapabilities = false;
            assertEquals(0, tank.getFluidAmount());
            assertEquals(1000, FluidSyncTestFixtures.fluidAmount(inv.getStackInSlot(0), FluidRegistry.WATER));
            assertTrue(inv.getStackInSlot(1).isEmpty());
        } finally {
            throwInitCapabilities = false;
        }
    }

    @Test
    void restoreItemToSlotDoesNotMutateLiveStackAndNotifiesOnCopyThrow() {
        try {
            FluidTank tank = initCapTriggerTank(1000);
            int[] notifiedCount = { -1 };
            ItemStack[] remainingLiveRef = { ItemStack.EMPTY };
            ItemStackHandler inv = notifyingRejectAllInv(remainingLiveRef, notifiedCount);
            inv.setStackInSlot(0, FluidSyncTestFixtures.fluidCell(initCapThrowItem, FluidRegistry.WATER, 2));

            GTTransferUtils.fillInternalTankFromFluidContainer(tank, inv, 0, 1);

            throwInitCapabilities = false;
            assertEquals(0, tank.getFluidAmount());
            assertEquals(2, inv.getStackInSlot(0).getCount());
            assertEquals(1, remainingLiveRef[0].getCount());
            assertEquals(2, notifiedCount[0]);
        } finally {
            throwInitCapabilities = false;
        }
    }

    private static ItemStackHandler notifyingRejectAllInv(ItemStack[] liveRef, int[] notifiedCount) {
        return new ItemStackHandler(2) {
            @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
                ItemStack out = super.extractItem(slot, amount, simulate);
                if (!simulate && slot == 0) liveRef[0] = stacks.get(0);
                return out;
            }
            @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
                return !simulate ? stack : super.insertItem(slot, stack, true);
            }
            @Override public void setStackInSlot(int slot, ItemStack stack) {
                if (ItemStack.areItemStacksEqual(stacks.get(slot), stack)) return;
                super.setStackInSlot(slot, stack);
                if (slot == 0) notifiedCount[0] = stack.getCount();
            }
        };
    }

    private static FluidTank initCapTriggerTank(int realCap) {
        return new FluidTank(4000) {
            @Override public int fill(FluidStack r, boolean doFill) {
                if (!doFill) return super.fill(r, false);
                int filled = super.fill(new FluidStack(r, Math.min(r.amount, realCap)), true);
                if (filled > 0) throwInitCapabilities = true;
                return filled;
            }
        };
    }

    private static Item registerInitCapThrowingItem() {
        ResourceLocation key = new ResourceLocation("minecraft", "test_init_cap_throw_fluid_cell");
        Item existing = ForgeRegistries.ITEMS.getValue(key);
        if (existing != null) return existing;
        Item item = new Item() {
            @Override public ICapabilityProvider initCapabilities(ItemStack s, NBTTagCompound n) {
                if (throwInitCapabilities) throw new IllegalStateException("initCapabilities failed");
                return new ICapabilityProvider() {
                    @Override public boolean hasCapability(Capability<?> c, EnumFacing f) { return c == CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY; }
                    @SuppressWarnings("unchecked") @Override public <T> T getCapability(Capability<T> c, EnumFacing f) {
                        return c == CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY ? (T) new GTFluidHandlerItemStack(s, 1000) : null;
                    }
                };
            }
        }.setRegistryName(key);
        ForgeRegistries.ITEMS.register(item);
        return item;
    }
}
