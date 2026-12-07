package gregtech.common.metatileentities.workbench;

import gregtech.api.items.toolitem.IGTTool;
import gregtech.api.items.toolitem.IGTToolDefinition;
import gregtech.api.items.toolitem.ToolHelper;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.NonNullList;
import net.minecraft.util.SoundEvent;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.oredict.OreDictionary;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Collections;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AutoWorkbenchCraftAndReturnTest {

    @BeforeAll
    static void bootstrap() { Bootstrap.register(); }

    @Test
    void modeZeroNormalizesGTToolTemplateReusesDamagedToolAndResolvesWildcardOutput() {
        IGTToolDefinition stats = Mockito.mock(IGTToolDefinition.class);
        Mockito.when(stats.getToolDamagePerCraft(Mockito.any(ItemStack.class))).thenReturn(2);
        Item hammer = createGTToolItem(stats, 10);
        ItemStackHandler template = new ItemStackHandler(9);
        template.setStackInSlot(0, createGTToolStack(hammer, "iron", 10, 3));
        template.setStackInSlot(1, new ItemStack(Items.IRON_INGOT));
        template.setStackInSlot(2, new ItemStack(hammer, 1, OreDictionary.WILDCARD_VALUE));
        assertTrue(AutoWorkbenchLogic.applyTemplateDamageWorkaround(template));
        assertFalse(AutoWorkbenchLogic.applyTemplateDamageWorkaround(template));
        assertEquals(0, template.getStackInSlot(0).getItemDamage());
        assertEquals(0, template.getStackInSlot(0).getMetadata());
        template.setStackInSlot(2, ItemStack.EMPTY);
        assertTrue(AutoWorkbenchLogic.isValidForModeZeroGrid(createGTToolStack(hammer, "iron", 10, 6), template, new Ingredient[9]));
        assertFalse(AutoWorkbenchLogic.isValidForModeZeroGrid(createGTToolStack(hammer, "bronze", 10, 6), template, new Ingredient[9]));
        checkEdgeGTToolEqualityAndWildcardOutput(hammer);
        ItemStack worn = createGTToolStack(hammer, "iron", 10, 6);
        worn.getOrCreateSubCompound(ToolHelper.TOOL_TAG_KEY).setInteger(ToolHelper.LAST_CRAFTING_USE_KEY, 77);
        worn.getTagCompound().setLong(ToolHelper.CHARGE_KEY, 50L);
        assertTrue(AutoWorkbenchLogic.areStacksEqual(template.getStackInSlot(0), worn));
        ItemStack[] grid = { template.getStackInSlot(0), template.getStackInSlot(1), ItemStack.EMPTY,
                null, null, null, null, null, null };
        IRecipe recipe = stubGridRecipe(new ItemStack(Items.GOLD_INGOT), inv -> {
            ItemStack used = inv.getStackInSlot(0).copy();
            used.setItemDamage(used.getItemDamage() + 2);
            return NonNullList.from(ItemStack.EMPTY, used);
        }, hammer, Items.IRON_INGOT);
        ItemStackHandler bench = new ItemStackHandler(AutoWorkbenchLogic.BENCH_SLOT_COUNT);
        bench.setStackInSlot(0, worn);
        bench.setStackInSlot(1, new ItemStack(Items.IRON_INGOT, 3));
        for (int s = 10; s < 18; s++) bench.setStackInSlot(s, new ItemStack(Items.FLINT, 64));
        assertEquals(Items.GOLD_INGOT, AutoWorkbenchLogic.tryExecuteCraft(bench, 0, grid, null, recipe, null, ItemStack.EMPTY, UnaryOperator.identity()).getItem());
        assertEquals(8, bench.getStackInSlot(9).getItemDamage());
        bench.setStackInSlot(18, ItemStack.EMPTY);
        assertEquals(Items.GOLD_INGOT, AutoWorkbenchLogic.tryExecuteCraft(bench, 0, grid, null, recipe, null, ItemStack.EMPTY, UnaryOperator.identity()).getItem());
        assertEquals(10, bench.getStackInSlot(9).getItemDamage());
        bench.setStackInSlot(18, ItemStack.EMPTY);
        assertTrue(AutoWorkbenchLogic.tryExecuteCraft(bench, 0, grid, null, recipe, null, ItemStack.EMPTY, UnaryOperator.identity()).isEmpty());
    }

    @Test
    void fullReturnSlotsPreventIngredientVoidingAcrossSingleMultiAndDustModes() {
        ItemStack[] twoBucketsGrid = { new ItemStack(Items.WATER_BUCKET), new ItemStack(Items.LAVA_BUCKET),
                null, null, null, null, null, null, null };
        IRecipe twoContainersRecipe = stubGridRecipe(new ItemStack(Items.EMERALD), inv -> NonNullList.from(
                ItemStack.EMPTY, new ItemStack(Items.IRON_SWORD, 1, 1),
                new ItemStack(Items.IRON_SWORD, 1, 1500), new ItemStack(Items.WOODEN_SWORD, 1, 1)),
                Items.WATER_BUCKET, Items.LAVA_BUCKET);

        ItemStackHandler bench = new ItemStackHandler(AutoWorkbenchLogic.BENCH_SLOT_COUNT);
        bench.setStackInSlot(0, new ItemStack(Items.WATER_BUCKET));
        bench.setStackInSlot(1, new ItemStack(Items.LAVA_BUCKET));
        for (int s = 9; s < 17; s++) bench.setStackInSlot(s, new ItemStack(Items.QUARTZ, 64));
        assertTrue(AutoWorkbenchLogic.tryExecuteCraft(bench, 6, twoBucketsGrid, null,
                twoContainersRecipe, null, ItemStack.EMPTY, UnaryOperator.identity()).isEmpty());
        assertEquals(1, bench.getStackInSlot(0).getCount());
        bench.setStackInSlot(16, ItemStack.EMPTY);
        assertEquals(Items.EMERALD, AutoWorkbenchLogic.tryExecuteCraft(bench, 7, twoBucketsGrid, null,
                twoContainersRecipe, null, ItemStack.EMPTY, UnaryOperator.identity()).getItem());
    }

    @Test
    void modeEightRepairMatchesExactDamagedGTToolsAndRespectsEmptyRemainingItems() {
        IGTToolDefinition stats = Mockito.mock(IGTToolDefinition.class);
        Mockito.when(stats.getToolDamagePerCraft(Mockito.any(ItemStack.class))).thenReturn(4);
        Item tool = createGTToolItem(stats, 100);
        ItemStackHandler bench = new ItemStackHandler(AutoWorkbenchLogic.BENCH_SLOT_COUNT);
        bench.setStackInSlot(0, createGTToolStack(tool, "iron", 100, 99));
        bench.setStackInSlot(1, createGTToolStack(tool, "iron", 100, 99));
        bench.setStackInSlot(2, createGTToolStack(tool, "iron", 100, 0));
        ItemStack[] repairGrid = { bench.getStackInSlot(0), bench.getStackInSlot(1),
                null, null, null, null, null, null, null };
        IRecipe repairRecipe = stubGridRecipe(createGTToolStack(tool, "iron", 100, 90),
                inv -> NonNullList.withSize(9, ItemStack.EMPTY), tool, tool);

        assertEquals(90, AutoWorkbenchLogic.tryExecuteCraft(
                bench, 8, repairGrid, null, repairRecipe, null, ItemStack.EMPTY, UnaryOperator.identity()).getItemDamage());
        assertTrue(bench.getStackInSlot(0).isEmpty() && bench.getStackInSlot(1).isEmpty());
        assertEquals(0, bench.getStackInSlot(2).getItemDamage());
        for (int s = 3; s < 18; s++) assertTrue(bench.getStackInSlot(s).isEmpty());
    }

    private static void checkEdgeGTToolEqualityAndWildcardOutput(Item hammer) {
        ItemStack lazyZero = new ItemStack(hammer);
        assertEquals(0, lazyZero.getItemDamage());
        ItemStack emptyTag = new ItemStack(hammer);
        emptyTag.setTagCompound(new NBTTagCompound());
        ItemStack otherTag = new ItemStack(hammer);
        otherTag.getOrCreateSubCompound("other").setBoolean("k", true);
        assertTrue(AutoWorkbenchLogic.areStacksEqual(new ItemStack(hammer), lazyZero));
        assertTrue(AutoWorkbenchLogic.areStacksEqual(emptyTag, lazyZero));
        assertFalse(AutoWorkbenchLogic.areStacksEqual(otherTag, lazyZero));
        int w = OreDictionary.WILDCARD_VALUE;
        assertFalse(AutoWorkbenchLogic.areStacksEqual(new ItemStack(hammer, 1, 1), new ItemStack(hammer, 1, 2)));
        assertTrue(AutoWorkbenchLogic.areStacksEqual(new ItemStack(hammer, 1, w), new ItemStack(hammer, 1, 2)));
        assertTrue(AutoWorkbenchLogic.areStacksEqual(new ItemStack(hammer, 1, 2), new ItemStack(hammer, 1, w)));

        ItemStackHandler wcTmpl = new ItemStackHandler(9);
        wcTmpl.setStackInSlot(0, new ItemStack(Items.IRON_SWORD, 1, w));
        IRecipe zeroOnly = Mockito.mock(IRecipe.class);
        Mockito.when(zeroOnly.matches(Mockito.any(), Mockito.any()))
                .thenAnswer(a -> ((InventoryCrafting) a.getArgument(0)).getStackInSlot(0).getItemDamage() == 0);
        Mockito.when(zeroOnly.getCraftingResult(Mockito.any()))
                .thenAnswer(a -> ((InventoryCrafting) a.getArgument(0)).getStackInSlot(0).getItemDamage() == 0 ?
                        new ItemStack(Items.DIAMOND) : ItemStack.EMPTY);
        assertEquals(Items.DIAMOND, AutoWorkbenchLogic.resolveModeZeroOutput(zeroOnly, wcTmpl, null).getItem());
    }

    private static IRecipe stubGridRecipe(ItemStack out, Function<InventoryCrafting, NonNullList<ItemStack>> remFn, Item... req) {
        IRecipe r = Mockito.mock(IRecipe.class);
        Mockito.when(r.matches(Mockito.any(), Mockito.any())).thenAnswer(a -> {
            for (int i = 0; i < req.length; i++) if (((InventoryCrafting) a.getArgument(0)).getStackInSlot(i).getItem() != req[i]) return false;
            return true;
        });
        Mockito.when(r.getCraftingResult(Mockito.any())).thenAnswer(a -> out.copy());
        Mockito.when(r.getRemainingItems(Mockito.any())).thenAnswer(a -> remFn.apply(a.getArgument(0)));
        return r;
    }

    private static ItemStack createGTToolStack(Item tool, String material, int maxDamage, int durability) {
        ItemStack stack = new ItemStack(tool);
        NBTTagCompound tag = stack.getOrCreateSubCompound(ToolHelper.TOOL_TAG_KEY);
        tag.setString(ToolHelper.MATERIAL_KEY, material);
        tag.setInteger(ToolHelper.MAX_DURABILITY_KEY, maxDamage);
        tag.setInteger(ToolHelper.DURABILITY_KEY, durability);
        return stack;
    }

    private static Item createGTToolItem(IGTToolDefinition stats, int maxDamage) {
        class StubTool extends Item implements IGTTool {
            StubTool() { setMaxDamage(maxDamage); setMaxStackSize(1); }
            @Override public int getDamage(@NotNull ItemStack s) {
                if (s.getMetadata() == OreDictionary.WILDCARD_VALUE) return OreDictionary.WILDCARD_VALUE;
                NBTTagCompound t = s.getOrCreateSubCompound(ToolHelper.TOOL_TAG_KEY);
                if (!t.hasKey(ToolHelper.DURABILITY_KEY, Constants.NBT.TAG_INT)) t.setInteger(ToolHelper.DURABILITY_KEY, 0);
                return t.getInteger(ToolHelper.DURABILITY_KEY);
            }
            @Override public void setDamage(@NotNull ItemStack s, int d) {
                s.getOrCreateSubCompound(ToolHelper.TOOL_TAG_KEY).setInteger(ToolHelper.DURABILITY_KEY, d);
            }
            @Override public int getMaxDamage(@NotNull ItemStack s) {
                int m = s.getOrCreateSubCompound(ToolHelper.TOOL_TAG_KEY).getInteger(ToolHelper.MAX_DURABILITY_KEY);
                return m > 0 ? m : maxDamage;
            }
            @Override public boolean hasContainerItem(ItemStack s) { return true; }
            @Override public String getDomain() { return "gregtech"; }
            @Override public String getToolId() { return "stub_tool"; }
            @Override public boolean isElectric() { return false; }
            @Override public int getElectricTier() { return -1; }
            @Override public IGTToolDefinition getToolStats() { return stats; }
            @Override public SoundEvent getSound() { return null; }
            @Override public boolean playSoundOnBlockDestroy() { return false; }
            @Override public String getOreDictName() { return null; }
            @NotNull @Override public List<String> getSecondaryOreDicts() { return Collections.emptyList(); }
            @Override public Supplier<ItemStack> getMarkerItem() { return null; }
        }
        return new StubTool();
    }
}
