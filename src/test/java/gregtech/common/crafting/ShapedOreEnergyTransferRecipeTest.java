package gregtech.common.crafting;

import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.IElectricItem;
import gregtech.api.capability.impl.ElectricItem;
import gregtech.api.items.toolitem.IGTTool;
import gregtech.api.items.toolitem.IGTToolDefinition;
import gregtech.api.modules.IModuleManager;
import gregtech.api.unification.material.Material;
import gregtech.api.util.DummyContainer;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.SoundEvent;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilityProvider;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ShapedOreEnergyTransferRecipeTest {

    private static final class BatteryItem extends Item {
        private final long max;
        private BatteryItem(long max) { this.max = max; }
        @Override public @Nullable ICapabilityProvider initCapabilities(@NotNull ItemStack stack,
                                                                        @Nullable NBTTagCompound nbt) {
            return new ElectricItem(stack, max, 1, true, true);
        }
    }

    private static final class MockCapItem extends Item {
        private final IElectricItem cap;
        private MockCapItem(IElectricItem cap) { this.cap = cap; }
        @Override public @Nullable ICapabilityProvider initCapabilities(@NotNull ItemStack s, @Nullable NBTTagCompound n) {
            return new ICapabilityProvider() {
                @Override public boolean hasCapability(@NotNull Capability<?> c, @Nullable EnumFacing f) { return c == GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM; }
                @SuppressWarnings("unchecked")
                @Override public <T> @Nullable T getCapability(@NotNull Capability<T> c, @Nullable EnumFacing f) { return c == GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM ? (T) cap : null; }
            };
        }
    }

    private static final class ElectricToolItem extends Item implements IGTTool {
        @Override public String getDomain() { return "gregtech"; }
        @Override public String getToolId() { return "s3_etool"; }
        @Override public boolean isElectric() { return true; }
        @Override public int getElectricTier() { return 1; }
        @Override public IGTToolDefinition getToolStats() { return null; }
        @Override public @Nullable SoundEvent getSound() { return null; }
        @Override public boolean playSoundOnBlockDestroy() { return false; }
        @Override public @Nullable String getOreDictName() { return null; }
        @Override public @NotNull List<String> getSecondaryOreDicts() { return Collections.emptyList(); }
        @Override public @Nullable Supplier<ItemStack> getMarkerItem() { return null; }
        @Override public Set<String> getToolClasses(ItemStack s) { return Collections.emptySet(); }
        @Override public long getCharge(ItemStack s) { return 0L; }
        @Override public long getMaxCharge(ItemStack s) { return 5000L; }
        @Override public ItemStack get(Material m, long c, long max) { return new ItemStack(this); }
        @Override public @Nullable ICapabilityProvider initCapabilities(@NotNull ItemStack s, @Nullable NBTTagCompound n) { return new ElectricItem(s, 5000L, 1, true, true); }
    }

    private static IModuleManager prevModules;
    private static BatteryItem battery;
    private static BatteryItem zeroMaxBattery;
    private static ElectricToolItem electricTool;

    @BeforeAll
    static void init() { prevModules = RecipeUnitTestFixtures.initHeadless(); battery = new BatteryItem(1000L); zeroMaxBattery = new BatteryItem(0L); electricTool = new ElectricToolItem(); }

    @AfterAll
    static void restore() { RecipeUnitTestFixtures.restoreModuleManager(prevModules); }

    private static ItemStack charged(long amount) {
        ItemStack s = new ItemStack(battery);
        ((ElectricItem) s.getCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null)).setCharge(amount);
        return s;
    }

    @Test
    void nonElectricToolStackReturnsWithoutNpe() {
        InventoryCrafting inv = new InventoryCrafting(new DummyContainer(), 2, 1);
        inv.setInventorySlotContents(0, charged(500L));
        assertDoesNotThrow(() -> ShapedOreEnergyTransferRecipe.chargeStackFromComponents(
                new ItemStack(Items.STICK), inv, s -> true, true));
    }

    @Test
    void overrideChargeAndTransferMaxChargeWorkAcrossCraftingGrid() {
        ItemStack bat1 = charged(400L);
        ItemStack bat2 = charged(300L);
        ItemStack output = new ItemStack(battery);
        ShapedOreEnergyTransferRecipe recipe = new ShapedOreEnergyTransferRecipe(
                null, output, s -> s.getItem() == battery, true, true, "AB", 'A', bat1, 'B', bat2);
        InventoryCrafting inv = new InventoryCrafting(new DummyContainer(), 2, 1);
        inv.setInventorySlotContents(0, bat1);
        inv.setInventorySlotContents(1, bat2);

        ItemStack result = recipe.getCraftingResult(inv);
        IElectricItem resCap = result.getCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null);
        assertEquals(2000L, resCap.getMaxCharge());
        assertEquals(700L, resCap.getCharge());
    }

    @Test
    void chargePredicateAndZeroMaxChargeLimitTransferredEnergy() {
        ItemStack out = new ItemStack(battery);
        InventoryCrafting inv = new InventoryCrafting(new DummyContainer(), 2, 1);
        inv.setInventorySlotContents(0, charged(400L));
        inv.setInventorySlotContents(1, new ItemStack(Items.STICK));
        ShapedOreEnergyTransferRecipe.chargeStackFromComponents(out, inv, s -> false, false);
        assertEquals(0L, out.getCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null).getCharge());

        ItemStack zeroOut = new ItemStack(zeroMaxBattery);
        ShapedOreEnergyTransferRecipe.chargeStackFromComponents(zeroOut, inv, s -> true, true);
        assertEquals(0L, zeroOut.getCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null).getMaxCharge());

        ItemStack noOverrideOut = new ItemStack(battery);
        ShapedOreEnergyTransferRecipe noOverride = new ShapedOreEnergyTransferRecipe(
                null, noOverrideOut, s -> true, false, false, "A", 'A', Items.STICK);
        InventoryCrafting stickGrid = new InventoryCrafting(new DummyContainer(), 1, 1);
        stickGrid.setInventorySlotContents(0, new ItemStack(Items.STICK));
        ItemStack res = noOverride.getCraftingResult(stickGrid);
        assertEquals(1000L, res.getCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null).getMaxCharge());
    }

    @Test
    void saturatingAdditionPreventsLongOverflow() {
        IElectricItem huge = mock(IElectricItem.class);
        when(huge.getMaxCharge()).thenReturn(Long.MAX_VALUE - 5L);
        when(huge.discharge(Long.MAX_VALUE, Integer.MAX_VALUE, true, true, true)).thenReturn(Long.MAX_VALUE - 5L);
        ItemStack hugeStack = new ItemStack(new MockCapItem(huge));
        InventoryCrafting inv = new InventoryCrafting(new DummyContainer(), 2, 1);
        inv.setInventorySlotContents(0, hugeStack);
        inv.setInventorySlotContents(1, hugeStack);

        ItemStack out = new ItemStack(battery);
        ShapedOreEnergyTransferRecipe.chargeStackFromComponents(out, inv, s -> true, true);
        IElectricItem outCap = out.getCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null);
        assertEquals(Long.MAX_VALUE, outCap.getMaxCharge());
        assertEquals(Long.MAX_VALUE, outCap.getCharge());
    }

    @Test
    void overrideChargeUpdatesInitialOutputMaxChargeOnlyWhenEnabled() {
        ShapedOreEnergyTransferRecipe enabled = new ShapedOreEnergyTransferRecipe(null, new ItemStack(battery),
                s -> true, true, false, "AB", 'A', new ItemStack(battery), 'B', new ItemStack(battery));
        assertEquals(2000L, maxCharge(enabled.getRecipeOutput()));
        ShapedOreEnergyTransferRecipe disabled = new ShapedOreEnergyTransferRecipe(null, new ItemStack(battery),
                s -> true, false, false, "AB", 'A', new ItemStack(battery), 'B', new ItemStack(battery));
        assertEquals(1000L, maxCharge(disabled.getRecipeOutput()));
    }

    @Test
    void fixOutputMaxChargeExcludesIgttToolsAndHandlesNonElectricItemCap() {
        Ingredient mixed = Ingredient.fromStacks(new ItemStack(electricTool), new ItemStack(battery));
        ShapedOreEnergyTransferRecipe mixedRecipe = new ShapedOreEnergyTransferRecipe(
                null, new ItemStack(battery), s -> true, true, false, "A", 'A', mixed);
        assertEquals(1000L, maxCharge(mixedRecipe.getRecipeOutput()));
        ShapedOreEnergyTransferRecipe toolOnly = new ShapedOreEnergyTransferRecipe(
                null, new ItemStack(battery), s -> true, true, false, "A", 'A', electricTool);
        assertEquals(1000L, maxCharge(toolOnly.getRecipeOutput()));
        IElectricItem nonImpl = mock(IElectricItem.class);
        when(nonImpl.getMaxCharge()).thenReturn(1000L);
        ItemStack nonImplOut = new ItemStack(new MockCapItem(nonImpl));
        new ShapedOreEnergyTransferRecipe(null, nonImplOut, s -> true, true, true, "A", 'A', battery);
        InventoryCrafting inv = new InventoryCrafting(new DummyContainer(), 1, 1);
        inv.setInventorySlotContents(0, charged(400L));
        ShapedOreEnergyTransferRecipe.chargeStackFromComponents(nonImplOut, inv, s -> true, true);
        assertEquals(1000L, maxCharge(nonImplOut));
    }

    private static long maxCharge(ItemStack stack) {
        return stack.getCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null).getMaxCharge();
    }
}
