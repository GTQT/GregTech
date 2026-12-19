package gregtech.common.crafting;

import gregtech.api.GTValues;
import gregtech.api.items.toolitem.IGTTool;
import gregtech.api.items.toolitem.IGTToolDefinition;
import gregtech.api.modules.IModuleManager;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.ore.OrePrefix;
import gregtech.api.unification.stack.UnificationEntry;
import gregtech.api.util.DummyContainer;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.SoundEvent;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ToolHeadReplaceRecipeTest {

    private static final class StubTool extends Item implements IGTTool {
        private final boolean electric;
        private final int tier;
        private StubTool(boolean electric, int tier) { this.electric = electric; this.tier = tier; }
        @Override public String getDomain() { return "gregtech"; }
        @Override public String getToolId() { return "stub_tool"; }
        @Override public boolean isElectric() { return electric; }
        @Override public int getElectricTier() { return tier; }
        @Override public IGTToolDefinition getToolStats() { return null; }
        @Override public @Nullable SoundEvent getSound() { return null; }
        @Override public boolean playSoundOnBlockDestroy() { return false; }
        @Override public @Nullable String getOreDictName() { return null; }
        @Override public @NotNull List<String> getSecondaryOreDicts() { return Collections.emptyList(); }
        @Override public @Nullable Supplier<ItemStack> getMarkerItem() { return null; }
        @Override public Set<String> getToolClasses(ItemStack stack) { return Collections.emptySet(); }
        @Override public long getCharge(ItemStack stack) {
            return stack.hasTagCompound() ? stack.getTagCompound().getLong("c") : 0L;
        }
        @Override public long getMaxCharge(ItemStack stack) {
            return stack.hasTagCompound() ? stack.getTagCompound().getLong("m") : 0L;
        }
        @Override public ItemStack get(Material material, long charge, long maxCharge) {
            ItemStack s = new ItemStack(this);
            NBTTagCompound tag = new NBTTagCompound();
            tag.setLong("c", charge);
            tag.setLong("m", maxCharge);
            s.setTagCompound(tag);
            return s;
        }
    }

    private static IModuleManager prevModules;
    private static StubTool zeroTierTool;
    private static StubTool maxTierTool;
    private static StubTool lowTierTool;
    private static StubTool nonElectricTool;
    private static StubTool negTierTool;
    private static StubTool oobTool;
    private static Map<OrePrefix, IGTTool[]> toolMap;
    private static ToolHeadReplaceRecipe recipe;

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
        zeroTierTool = new StubTool(true, 0);
        maxTierTool = new StubTool(true, GTValues.MAX);
        lowTierTool = new StubTool(true, 1);
        nonElectricTool = new StubTool(false, 1);
        negTierTool = new StubTool(true, -1);
        oobTool = new StubTool(true, GTValues.MAX + 1);
    }

    @BeforeEach
    void initRecipe() {
        toolMap = new HashMap<>();
        recipe = new ToolHeadReplaceRecipe(s -> {
            if (s.getItem() == Items.STICK) return new UnificationEntry(OrePrefix.toolHeadDrill);
            if (s.getItem() == Items.COAL) return new UnificationEntry(OrePrefix.toolHeadBuzzSaw);
            return null;
        }, toolMap);
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    private static InventoryCrafting grid(ItemStack... stacks) {
        InventoryCrafting inv = new InventoryCrafting(new DummyContainer(), 2, 2);
        for (int i = 0; i < stacks.length; i++) inv.setInventorySlotContents(i, stacks[i]);
        return inv;
    }

    @Test
    void setToolHeadAcceptsZeroAndMaxTiersIgnoresNonElectricAndRejectsOob() {
        ToolHeadReplaceRecipe.setToolHeadForTool(OrePrefix.toolHeadDrill, nonElectricTool);
        ToolHeadReplaceRecipe.setToolHeadForTool(toolMap, OrePrefix.toolHeadDrill, nonElectricTool);
        ToolHeadReplaceRecipe.setToolHeadForTool(toolMap, OrePrefix.toolHeadDrill, zeroTierTool);
        ToolHeadReplaceRecipe.setToolHeadForTool(toolMap, OrePrefix.toolHeadDrill, maxTierTool);
        assertTrue(recipe.matches(grid(new ItemStack(zeroTierTool), new ItemStack(Items.STICK)), null));
        assertTrue(recipe.matches(grid(new ItemStack(maxTierTool), new ItemStack(Items.STICK)), null));
        assertThrows(IllegalArgumentException.class,
                () -> ToolHeadReplaceRecipe.setToolHeadForTool(toolMap, OrePrefix.toolHeadDrill, negTierTool));
        assertThrows(IllegalArgumentException.class,
                () -> ToolHeadReplaceRecipe.setToolHeadForTool(toolMap, OrePrefix.toolHeadDrill, oobTool));
        assertTrue(new ToolHeadReplaceRecipe().getRecipeOutput().isEmpty());
    }

    @Test
    void matchesHandlesInvalidCountsOrdersMissingPrefixesAndOobTiers() {
        ToolHeadReplaceRecipe.setToolHeadForTool(toolMap, OrePrefix.toolHeadDrill, lowTierTool);
        ItemStack tool = new ItemStack(lowTierTool);
        ItemStack head = new ItemStack(Items.STICK);
        assertFalse(recipe.matches(grid(), null));
        assertFalse(recipe.matches(grid(tool), null));
        assertFalse(recipe.matches(grid(head, head), null));
        assertFalse(recipe.matches(grid(tool, head, head), null));
        assertFalse(recipe.matches(grid(new ItemStack(nonElectricTool), head), null));
        assertFalse(recipe.matches(grid(tool, new ItemStack(Items.APPLE)), null));
        assertFalse(recipe.matches(grid(tool, new ItemStack(Items.COAL)), null));
        assertFalse(recipe.matches(grid(new ItemStack(negTierTool), head), null));
        assertFalse(recipe.matches(grid(new ItemStack(zeroTierTool), head), null));
        assertFalse(recipe.matches(grid(new ItemStack(oobTool), head), null));
        assertFalse(recipe.matches(grid(new ItemStack(maxTierTool), head), null));
        assertTrue(recipe.matches(grid(tool, head), null));
        assertTrue(recipe.matches(grid(head, tool), null));
    }

    @Test
    void getCraftingResultPreservesChargeAtZeroMaxAndIntermediateTiers() {
        ToolHeadReplaceRecipe.setToolHeadForTool(toolMap, OrePrefix.toolHeadDrill, zeroTierTool);
        ToolHeadReplaceRecipe.setToolHeadForTool(toolMap, OrePrefix.toolHeadDrill, lowTierTool);
        ToolHeadReplaceRecipe.setToolHeadForTool(toolMap, OrePrefix.toolHeadDrill, maxTierTool);
        ItemStack head = new ItemStack(Items.STICK);

        ItemStack zeroRes = recipe.getCraftingResult(grid(zeroTierTool.get(null, 10L, 50L), head));
        assertEquals(10L, zeroTierTool.getCharge(zeroRes));
        ItemStack maxRes = recipe.getCraftingResult(grid(head, maxTierTool.get(null, 90L, 200L)));
        assertEquals(90L, maxTierTool.getCharge(maxRes));
        ItemStack midRes = recipe.getCraftingResult(grid(head, lowTierTool.get(null, 250L, 1000L)));
        assertEquals(250L, lowTierTool.getCharge(midRes));
        assertEquals(1000L, lowTierTool.getMaxCharge(midRes));
    }

    @Test
    void getCraftingResultGuardsInvalidCountsTypesMissingToolsAndOobTiers() {
        ToolHeadReplaceRecipe.setToolHeadForTool(toolMap, OrePrefix.toolHeadDrill, lowTierTool);
        ItemStack tool = new ItemStack(lowTierTool);
        ItemStack head = new ItemStack(Items.STICK);
        assertTrue(recipe.getCraftingResult(grid(tool)).isEmpty());
        assertTrue(recipe.getCraftingResult(grid(head, head)).isEmpty());
        assertTrue(recipe.getCraftingResult(grid(new ItemStack(nonElectricTool), head)).isEmpty());
        assertTrue(recipe.getCraftingResult(grid(tool, new ItemStack(Items.APPLE))).isEmpty());
        assertTrue(recipe.getCraftingResult(grid(tool, new ItemStack(Items.COAL))).isEmpty());
        assertTrue(recipe.getCraftingResult(grid(new ItemStack(negTierTool), head)).isEmpty());
        assertTrue(recipe.getCraftingResult(grid(new ItemStack(oobTool), head)).isEmpty());
        assertTrue(recipe.getCraftingResult(grid(new ItemStack(maxTierTool), head)).isEmpty());
        assertTrue(recipe.getRecipeOutput().isEmpty());
        assertTrue(recipe.getRemainingItems(grid(tool, head)).stream().allMatch(ItemStack::isEmpty));
        assertTrue(recipe.isDynamic());
        assertFalse(recipe.canFit(1, 1));
        assertTrue(recipe.canFit(1, 2));
    }
}
