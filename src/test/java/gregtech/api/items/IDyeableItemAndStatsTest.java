package gregtech.api.items;

import gregtech.api.capability.impl.GTFluidHandlerItemStack;
import gregtech.api.capability.impl.GTSimpleFluidHandlerItemStack;
import gregtech.api.items.metaitem.FilteredFluidStats;
import gregtech.api.items.metaitem.FoodUseManager;
import gregtech.api.items.metaitem.StandardMetaItem;
import gregtech.api.items.metaitem.stats.IFoodBehavior;
import gregtech.api.items.metaitem.stats.IItemBehaviour;
import gregtech.api.items.metaitem.stats.IUpgradeKit;
import gregtech.api.items.metaitem.stats.UpgradeKitType;
import gregtech.api.modules.IModuleManager;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.EnumAction;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.common.capabilities.ICapabilityProvider;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

class IDyeableItemAndStatsTest {

    private static IModuleManager prevModule;
    private static StandardMetaItem metaItem;

    @BeforeAll
    static void setUp() {
        prevModule = RecipeUnitTestFixtures.initHeadless();
        metaItem = new StandardMetaItem((short) 0);
        metaItem.addItem(1, "test_upgrade_kit").addComponents((IUpgradeKit) () -> UpgradeKitType.FUSE);
        metaItem.addItem(2, "test_plain_item");
        metaItem.addItem(3, "test_non_kit_behavior").addComponents(new IItemBehaviour() {});
        metaItem.addItem(4, "test_mixed_kit").addComponents(new IItemBehaviour() {},
                (IUpgradeKit) () -> UpgradeKitType.FUSE);
    }

    @AfterAll
    static void tearDown() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModule);
    }

    @Test
    void dyeableItemHandlesColorLifecycleAndDefaults() {
        IDyeableItem dyeable = new IDyeableItem() {};
        ItemStack stack = new ItemStack(Items.STICK);
        assertFalse(dyeable.hasColor(stack));
        assertEquals(0xFFFFFF, dyeable.getColor(stack));
        assertTrue(dyeable.shouldGetContainerItem());
        dyeable.removeColor(stack);
        dyeable.setColor(stack, 0x123456);
        assertTrue(dyeable.hasColor(stack));
        assertEquals(0x123456, dyeable.getColor(stack));
        dyeable.removeColor(stack);
        assertFalse(dyeable.hasColor(stack));
        assertEquals(0xFFFFFF, dyeable.getColor(stack));
        stack.setTagCompound(new NBTTagCompound());
        stack.getTagCompound().setString(IDyeableItem.COLOR_KEY, "bad");
        assertFalse(dyeable.hasColor(stack));
        NBTTagCompound existing = new NBTTagCompound();
        existing.setInteger("other", 7);
        stack.setTagCompound(existing);
        dyeable.removeColor(stack);
        assertEquals(7, stack.getTagCompound().getInteger("other"));
        dyeable.setColor(stack, 0x654321);
        assertEquals(7, stack.getTagCompound().getInteger("other"));
        assertEquals(0x654321, dyeable.getColor(stack));
    }

    @Test
    void filteredFluidStatsSelectsPartialOrSimpleHandlerAndSetsFilter() {
        ItemStack stack = new ItemStack(Items.BUCKET);
        FilteredFluidStats partial = new FilteredFluidStats(2000, true, f -> true);
        ICapabilityProvider partialProvider = partial.createProvider(stack);
        assertTrue(partialProvider instanceof GTFluidHandlerItemStack);
        assertSame(partial.filter, ((GTFluidHandlerItemStack) partialProvider).getFilter());

        FilteredFluidStats simple = new FilteredFluidStats(1000, 500, true, false, false, false, false);
        ICapabilityProvider simpleProvider = simple.createProvider(stack);
        assertTrue(simpleProvider instanceof GTSimpleFluidHandlerItemStack);
        assertSame(simple.filter, ((GTSimpleFluidHandlerItemStack) simpleProvider).getFilter());
        assertEquals(1000, simple.capacity);
        assertFalse(simple.allowPartialFill);
    }

    @Test
    void foodUseManagerDelegatesActionDurationAndTooltip() {
        IFoodBehavior food = Mockito.mock(IFoodBehavior.class);
        ItemStack stack = new ItemStack(Items.APPLE);
        when(food.getFoodAction(stack)).thenReturn(EnumAction.DRINK);
        FoodUseManager manager = new FoodUseManager(food);
        assertSame(food, manager.getFoodStats());
        assertEquals(EnumAction.DRINK, manager.getUseAction(stack));
        assertEquals(32, manager.getMaxItemUseDuration(stack));
        List<String> lines = new ArrayList<>();
        manager.addInformation(stack, lines);
        manager.onItemUseStart(stack, null);
        manager.onItemUsingTick(stack, null, 5);
        manager.onPlayerStoppedItemUsing(stack, null, 5);
        assertNotNullStack(stack);
    }

    @Test
    void upgradeKitLookupIdentifiesKitAndRejectsOthers() {
        assertNull(IUpgradeKit.getTypeOf(null));
        assertNull(IUpgradeKit.getTypeOf(ItemStack.EMPTY));
        assertNull(IUpgradeKit.getTypeOf(new ItemStack(Items.STICK)));
        assertNull(IUpgradeKit.getTypeOf(metaItem.getItem("test_plain_item").getStackForm()));
        assertNull(IUpgradeKit.getTypeOf(metaItem.getItem("test_non_kit_behavior").getStackForm()));
        assertEquals(UpgradeKitType.FUSE,
                IUpgradeKit.getTypeOf(metaItem.getItem("test_mixed_kit").getStackForm()));
        assertEquals(UpgradeKitType.FUSE,
                IUpgradeKit.getTypeOf(metaItem.getItem("test_upgrade_kit").getStackForm()));
    }

    private static void assertNotNullStack(@NotNull ItemStack stack) {
        assertFalse(stack.isEmpty());
    }
}
