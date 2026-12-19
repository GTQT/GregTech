package gregtech.common.covers;

import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
import gregtech.api.items.metaitem.StandardMetaItem;
import gregtech.api.modules.IModuleManager;
import gregtech.common.covers.CoverConveyor.GroupItemInfo;
import gregtech.common.covers.filter.IFilter;
import gregtech.common.covers.filter.SimpleItemFilter;
import gregtech.testutil.ItemHandlerTestSupport;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class CoverConveyorMutantTest {

    private static IModuleManager prevModuleManager;
    private static Capability<IItemHandler> prevItemCap;
    private static ItemStack itemFilterStack;

    @BeforeAll
    static void init() {
        prevModuleManager = RecipeUnitTestFixtures.initHeadless();
        prevItemCap = ItemHandlerTestSupport.initItemHandlerCapability();
        StandardMetaItem meta = new StandardMetaItem();
        meta.setRegistryName(new ResourceLocation("gt_issue12_conv_m", "meta_item"));
        meta.addItem(1, "item_filter").addComponents(IFilter.factory(SimpleItemFilter::new));
        ForgeRegistries.ITEMS.register(meta);
        itemFilterStack = new ItemStack(meta, 1, 1);
    }

    @AfterAll
    static void restore() {
        ItemHandlerTestSupport.restoreItemHandlerCapability(prevItemCap);
        RecipeUnitTestFixtures.restoreModuleManager(prevModuleManager);
    }

    private static CoverConveyor conveyor(CoverableView view) {
        CoverDefinition def = new CoverDefinition(new ResourceLocation("gregtech", "test_conv_m"),
                (d, v, s) -> null, ItemStack.EMPTY);
        return new CoverConveyor(def, view, EnumFacing.NORTH, 1, 64);
    }

    @Test
    void setUpdateTimeMarksDirtyLegacyNbtLoadsAndWrapperChecksValidity() {
        CoverableView view = mock(CoverableView.class);
        CoverConveyor conv = conveyor(view);
        conv.setUpdateTime(12);
        assertEquals(12, conv.getUpdateTime());
        verify(view).markDirty();

        CoverConveyor src = conveyor(mock(CoverableView.class));
        src.getItemFilterContainer().setFilterStack(itemFilterStack.copy());
        NBTTagCompound tag = new NBTTagCompound();
        src.writeToNBT(tag);
        tag.getCompoundTag("Filter").setBoolean("IsBlacklist", true);
        CoverConveyor loaded = conveyor(mock(CoverableView.class));
        loaded.readFromNBT(tag);
        assertTrue(loaded.getItemFilterContainer().isBlacklistFilter());

        IItemHandler restricted = new ItemStackHandler(1) {
            @Override public boolean isItemValid(int slot, @NotNull ItemStack stack) {
                return stack.getItem() == Items.STICK;
            }
        };
        conv.setManualImportExportMode(ManualImportExportMode.UNFILTERED);
        IItemHandler wrapped = conv.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, restricted);
        assertTrue(wrapped.isItemValid(0, new ItemStack(Items.STICK)));
        assertFalse(wrapped.isItemValid(0, new ItemStack(Items.COAL)));
    }

    @Test
    void moveInventoryItemsSubtractsPartialRemainderAndDoesNotOverExtract() {
        ItemStackHandler src = new ItemStackHandler(1);
        src.setStackInSlot(0, new ItemStack(Items.STICK, 5));
        AtomicInteger requested = new AtomicInteger();
        IItemHandler capTwo = new ItemStackHandler(1) {
            @NotNull @Override public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean sim) {
                if (!sim) requested.set(stack.getCount());
                int accept = Math.min(2, stack.getCount());
                if (accept == stack.getCount()) return ItemStack.EMPTY;
                ItemStack rem = stack.copy();
                rem.shrink(accept);
                return rem;
            }
        };
        assertEquals(2, conveyor(mock(CoverableView.class)).moveInventoryItems(src, capTwo, 5));
        assertEquals(2, requested.get());
        assertEquals(3, src.getStackInSlot(0).getCount());
    }

    @Test
    void moveInventoryItemsStopsOnZeroLeftAndZeroDelivered() {
        AtomicInteger slot1 = new AtomicInteger();
        ItemStackHandler src = new ItemStackHandler(2) {
            @NotNull @Override public ItemStack extractItem(int slot, int amount, boolean sim) {
                if (slot == 1) slot1.incrementAndGet();
                return super.extractItem(slot, amount, sim);
            }
        };
        src.setStackInSlot(0, new ItemStack(Items.STICK, 4));
        src.setStackInSlot(1, new ItemStack(Items.STICK, 4));
        assertEquals(2, conveyor(mock(CoverableView.class)).moveInventoryItems(src, new ItemStackHandler(1), 2));
        assertEquals(0, slot1.get());

        ItemStackHandler rejectReal = new ItemStackHandler(1) {
            @NotNull @Override public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean sim) {
                return sim ? ItemStack.EMPTY : stack;
            }
        };
        assertEquals(0, conveyor(mock(CoverableView.class)).moveInventoryItems(src, rejectReal, 4));
        assertEquals(0, slot1.get());
    }

    @Test
    void moveInventoryItemsByGroupSubtractsRemainderAndBreaksWhenEmpty() {
        ItemStackHandler src = new ItemStackHandler(2);
        src.setStackInSlot(0, new ItemStack(Items.STICK, 5));
        src.setStackInSlot(1, new ItemStack(Items.STICK, 5));
        AtomicInteger slot1Reads = new AtomicInteger();
        AtomicInteger requested = new AtomicInteger();
        IItemHandler trackingSrc = new ItemStackHandler(2) {
            @NotNull @Override public ItemStack getStackInSlot(int slot) {
                if (slot == 1) slot1Reads.incrementAndGet();
                return src.getStackInSlot(slot);
            }
            @NotNull @Override public ItemStack extractItem(int slot, int amount, boolean sim) {
                if (!sim) requested.set(amount);
                return src.extractItem(slot, amount, sim);
            }
        };
        ItemStackHandler capTwo = capHandler(2);
        Map<Integer, GroupItemInfo> groups = new Int2ObjectOpenHashMap<>();
        groups.put(-1, new GroupItemInfo(-1, Collections.singleton(new ItemStack(Items.STICK)), 5));
        assertEquals(2, conveyor(mock(CoverableView.class)).moveInventoryItems(trackingSrc, capTwo, groups, 5));
        assertEquals(2, requested.get());
        assertEquals(3, src.getStackInSlot(0).getCount());

        groups.clear();
        groups.put(-1, new GroupItemInfo(-1, Collections.singleton(new ItemStack(Items.STICK)), 2));
        slot1Reads.set(0);
        assertEquals(2, conveyor(mock(CoverableView.class)).moveInventoryItems(trackingSrc, new ItemStackHandler(1), groups, 5));
        assertEquals(0, slot1Reads.get());
    }

    private static ItemStackHandler capHandler(int limit) {
        return new ItemStackHandler(1) {
            private int left = limit;
            @NotNull @Override public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean sim) {
                int accept = Math.min(left, stack.getCount());
                if (!sim) left -= accept;
                if (accept == stack.getCount()) return ItemStack.EMPTY;
                ItemStack rem = stack.copy();
                rem.shrink(accept);
                return rem;
            }
        };
    }
}
