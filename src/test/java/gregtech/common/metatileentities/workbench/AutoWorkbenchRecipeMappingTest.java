package gregtech.common.metatileentities.workbench;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.util.NonNullList;
import net.minecraftforge.common.crafting.IShapedRecipe;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.oredict.OreDictionary;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.function.UnaryOperator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AutoWorkbenchRecipeMappingTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void modeZeroRecipeLookupAndMappingCoverShapedMirroredDynamicAndShapelessBranches() {
        ItemStackHandler emptyTemplate = new ItemStackHandler(9);
        assertNull(AutoWorkbenchLogic.findMatchingModeZeroRecipe(emptyTemplate, inv -> null));
        assertEquals(9, AutoWorkbenchLogic.mapModeZeroIngredients(null, emptyTemplate).length);

        IRecipe dynamicRecipe = Mockito.mock(IRecipe.class);
        Mockito.when(dynamicRecipe.getIngredients()).thenReturn(NonNullList.create());
        assertNull(AutoWorkbenchLogic.mapModeZeroIngredients(dynamicRecipe, emptyTemplate)[0]);

        ItemStackHandler nonWildcard = new ItemStackHandler(9);
        nonWildcard.setStackInSlot(0, new ItemStack(Items.STICK));
        assertNull(AutoWorkbenchLogic.findMatchingModeZeroRecipe(nonWildcard, inv -> null));

        ItemStackHandler template = new ItemStackHandler(9);
        template.setStackInSlot(4, new ItemStack(Items.IRON_INGOT));
        template.setStackInSlot(5, new ItemStack(Items.IRON_SWORD, 1, OreDictionary.WILDCARD_VALUE));

        IShapedRecipe shaped = Mockito.mock(IShapedRecipe.class);
        Mockito.when(shaped.getRecipeWidth()).thenReturn(2);
        Mockito.when(shaped.getRecipeHeight()).thenReturn(1);
        NonNullList<Ingredient> shapedIngs = NonNullList.from(Ingredient.EMPTY,
                Ingredient.fromStacks(new ItemStack(Items.IRON_SWORD, 1, 0)),
                Ingredient.fromItem(Items.IRON_INGOT));
        Mockito.when(shaped.getIngredients()).thenReturn(shapedIngs);

        assertSame(shaped, AutoWorkbenchLogic.findMatchingModeZeroRecipe(template,
                inv -> inv.getStackInSlot(5).getItemDamage() == 0 ? shaped : null));
        Ingredient[] mirrored = AutoWorkbenchLogic.mapModeZeroIngredients(shaped, template);
        assertNotNull(mirrored[4]);
        assertNotNull(mirrored[5]);

        IShapedRecipe narrowUnmatched = Mockito.mock(IShapedRecipe.class);
        Mockito.when(narrowUnmatched.getRecipeWidth()).thenReturn(1);
        Mockito.when(narrowUnmatched.getRecipeHeight()).thenReturn(2);
        Mockito.when(narrowUnmatched.getIngredients()).thenReturn(NonNullList.from(Ingredient.EMPTY,
                Ingredient.fromItem(Items.DIAMOND), Ingredient.EMPTY));
        assertNull(AutoWorkbenchLogic.mapModeZeroIngredients(narrowUnmatched, template)[4]);

        ItemStackHandler twoSticks = new ItemStackHandler(9);
        twoSticks.setStackInSlot(0, new ItemStack(Items.STICK));
        twoSticks.setStackInSlot(2, new ItemStack(Items.STICK));
        IRecipe shapeless = Mockito.mock(IRecipe.class);
        Mockito.when(shapeless.getIngredients()).thenReturn(NonNullList.from(Ingredient.EMPTY,
                Ingredient.EMPTY, Ingredient.fromItem(Items.STICK), Ingredient.fromItem(Items.STICK)));
        Ingredient[] mappedShapeless = AutoWorkbenchLogic.mapModeZeroIngredients(shapeless, twoSticks);
        assertNotNull(mappedShapeless[0]);
        assertNotNull(mappedShapeless[2]);

        ItemStackHandler bottomRight = new ItemStackHandler(9);
        bottomRight.setStackInSlot(4, new ItemStack(Items.COAL));
        bottomRight.setStackInSlot(5, new ItemStack(Items.STICK));
        bottomRight.setStackInSlot(7, new ItemStack(Items.APPLE));
        bottomRight.setStackInSlot(8, new ItemStack(Items.EMERALD));
        IShapedRecipe twoByTwo = Mockito.mock(IShapedRecipe.class);
        Mockito.when(twoByTwo.getRecipeWidth()).thenReturn(2);
        Mockito.when(twoByTwo.getRecipeHeight()).thenReturn(2);
        Ingredient iCoal = Ingredient.fromItem(Items.COAL);
        Ingredient iStick = Ingredient.fromItem(Items.STICK);
        Ingredient iApple = Ingredient.fromItem(Items.APPLE);
        Ingredient iEmerald = Ingredient.fromItem(Items.EMERALD);
        Mockito.when(twoByTwo.getIngredients()).thenReturn(
                NonNullList.from(Ingredient.EMPTY, iCoal, iStick, iApple, iEmerald));
        Ingredient[] offsetMapped = AutoWorkbenchLogic.mapModeZeroIngredients(twoByTwo, bottomRight);
        assertNull(offsetMapped[0]);
        assertSame(iCoal, offsetMapped[4]);
        assertSame(iStick, offsetMapped[5]);
        assertSame(iApple, offsetMapped[7]);
        assertSame(iEmerald, offsetMapped[8]);
    }

    @Test
    void craftExecutionGuardsRejectOccupiedResultEmptyGridMismatchAndEmptyOutput() {
        ItemStackHandler bench = new ItemStackHandler(AutoWorkbenchLogic.BENCH_SLOT_COUNT);
        ItemStack[] goldGrid = { new ItemStack(Items.GOLD_INGOT), null, null, null, null, null, null, null, null };
        assertTrue(AutoWorkbenchLogic.tryExecuteCraft(bench, 5, new ItemStack[9], null, null, null,
                new ItemStack(Items.IRON_INGOT), UnaryOperator.identity()).isEmpty());
        assertTrue(AutoWorkbenchLogic.tryExecuteCraft(bench, 5, goldGrid, null, null, null,
                new ItemStack(Items.IRON_INGOT), UnaryOperator.identity()).isEmpty());

        bench.setStackInSlot(0, new ItemStack(Items.GOLD_INGOT));
        IRecipe rejecting = Mockito.mock(IRecipe.class);
        Mockito.when(rejecting.matches(Mockito.any(), Mockito.any())).thenReturn(false);
        assertTrue(AutoWorkbenchLogic.tryExecuteCraft(bench, 1, goldGrid, null, rejecting, null,
                ItemStack.EMPTY, UnaryOperator.identity()).isEmpty());
        Mockito.when(rejecting.matches(Mockito.any(), Mockito.any())).thenReturn(true);
        Mockito.when(rejecting.getCraftingResult(Mockito.any())).thenReturn(ItemStack.EMPTY);
        assertTrue(AutoWorkbenchLogic.tryExecuteCraft(bench, 1, goldGrid, null, rejecting, null,
                ItemStack.EMPTY, UnaryOperator.identity()).isEmpty());

        assertTrue(AutoWorkbenchLogic.tryExecuteCraft(bench, 5, goldGrid, null, null, null,
                ItemStack.EMPTY, UnaryOperator.identity()).isEmpty());
        assertEquals(Items.IRON_INGOT, AutoWorkbenchLogic.tryExecuteCraft(bench, 5, goldGrid, null, null, null,
                new ItemStack(Items.IRON_INGOT), UnaryOperator.identity()).getItem());
        assertTrue(AutoWorkbenchLogic.tryExecuteCraft(bench, 5, goldGrid, null, null, null,
                new ItemStack(Items.IRON_INGOT), UnaryOperator.identity()).isEmpty());
        AutoWorkbenchLogic.shrinkSlot(bench, 0, 1);

        bench.setStackInSlot(18, ItemStack.EMPTY);
        bench.setStackInSlot(0, new ItemStack(Items.WATER_BUCKET, 3));
        bench.setStackInSlot(9, new ItemStack(Items.BUCKET, 16));
        bench.setStackInSlot(10, new ItemStack(Items.BUCKET, 15));
        ItemStack[] bucketGrid = { new ItemStack(Items.WATER_BUCKET), null, null, null, null, null, null, null, null };
        IRecipe bucketRet = Mockito.mock(IRecipe.class);
        Mockito.when(bucketRet.matches(Mockito.any(), Mockito.any())).thenReturn(true);
        Mockito.when(bucketRet.getCraftingResult(Mockito.any())).thenAnswer(a -> new ItemStack(Items.CLAY_BALL));
        Mockito.when(bucketRet.getRemainingItems(Mockito.any()))
                .thenReturn(NonNullList.from(ItemStack.EMPTY, new ItemStack(Items.BUCKET, 1)))
                .thenReturn(NonNullList.from(ItemStack.EMPTY, new ItemStack(Items.BUCKET, 2)));
        assertEquals(Items.CLAY_BALL, AutoWorkbenchLogic.tryExecuteCraft(
                bench, 0, bucketGrid, null, bucketRet, null, ItemStack.EMPTY, UnaryOperator.identity()).getItem());
        assertEquals(16, bench.getStackInSlot(10).getCount());
        bench.setStackInSlot(18, ItemStack.EMPTY);
        bench.setStackInSlot(10, new ItemStack(Items.BUCKET, 15));
        assertEquals(Items.CLAY_BALL, AutoWorkbenchLogic.tryExecuteCraft(
                bench, 0, bucketGrid, null, bucketRet, null, ItemStack.EMPTY, UnaryOperator.identity()).getItem());
        assertEquals(16, bench.getStackInSlot(10).getCount());
        assertEquals(1, bench.getStackInSlot(11).getCount());
    }

    @Test
    void resolveModeZeroOutputAndVanillaTemplateWorkaroundHandleWildcardAndDirectBranches() {
        ItemStackHandler tmpl = new ItemStackHandler(9);
        assertTrue(AutoWorkbenchLogic.resolveModeZeroOutput(null, tmpl, null).isEmpty());
        IRecipe zeroOnly = Mockito.mock(IRecipe.class);
        assertTrue(AutoWorkbenchLogic.resolveModeZeroOutput(zeroOnly, tmpl, null).isEmpty());

        Item vanillaTool = new Item().setMaxDamage(20);
        vanillaTool.setContainerItem(vanillaTool);
        tmpl.setStackInSlot(0, new ItemStack(vanillaTool, 1, 4));
        tmpl.setStackInSlot(1, new ItemStack(Items.WATER_BUCKET));
        tmpl.setStackInSlot(2, new ItemStack(Items.IRON_SWORD, 1, 2));
        assertTrue(AutoWorkbenchLogic.applyTemplateDamageWorkaround(tmpl));
        assertFalse(AutoWorkbenchLogic.applyTemplateDamageWorkaround(tmpl));
        assertEquals(OreDictionary.WILDCARD_VALUE, tmpl.getStackInSlot(0).getItemDamage());
        assertEquals(0, tmpl.getStackInSlot(1).getItemDamage());
        assertEquals(2, tmpl.getStackInSlot(2).getItemDamage());

        Mockito.when(zeroOnly.matches(Mockito.any(), Mockito.any()))
                .thenAnswer(a -> ((InventoryCrafting) a.getArgument(0)).getStackInSlot(0).getItemDamage() == 0);
        Mockito.when(zeroOnly.getCraftingResult(Mockito.any()))
                .thenAnswer(a -> ((InventoryCrafting) a.getArgument(0)).getStackInSlot(0).getItemDamage() == 0 ?
                        new ItemStack(Items.DIAMOND) : ItemStack.EMPTY);
        assertEquals(Items.DIAMOND, AutoWorkbenchLogic.resolveModeZeroOutput(zeroOnly, tmpl, null).getItem());

        IRecipe matchesButEmptyOnWildcard = Mockito.mock(IRecipe.class);
        Mockito.when(matchesButEmptyOnWildcard.matches(Mockito.any(), Mockito.any())).thenReturn(true);
        Mockito.when(matchesButEmptyOnWildcard.getCraftingResult(Mockito.any()))
                .thenAnswer(a -> ((InventoryCrafting) a.getArgument(0)).getStackInSlot(0).getItemDamage() == 0 ?
                        new ItemStack(Items.EMERALD) : ItemStack.EMPTY);
        assertEquals(Items.EMERALD,
                AutoWorkbenchLogic.resolveModeZeroOutput(matchesButEmptyOnWildcard, tmpl, null).getItem());

        IRecipe directAccept = Mockito.mock(IRecipe.class);
        Mockito.when(directAccept.matches(Mockito.any(), Mockito.any())).thenReturn(true);
        Mockito.when(directAccept.getCraftingResult(Mockito.any())).thenReturn(new ItemStack(Items.GOLD_INGOT));
        assertEquals(Items.GOLD_INGOT, AutoWorkbenchLogic.resolveModeZeroOutput(directAccept, tmpl, null).getItem());

        IRecipe neverMatches = Mockito.mock(IRecipe.class);
        assertTrue(AutoWorkbenchLogic.resolveModeZeroOutput(neverMatches, tmpl, null).isEmpty());
        ItemStackHandler noWildcard = new ItemStackHandler(9);
        noWildcard.setStackInSlot(0, new ItemStack(Items.STICK));
        assertTrue(AutoWorkbenchLogic.resolveModeZeroOutput(neverMatches, noWildcard, null).isEmpty());
        Mockito.verify(neverMatches, Mockito.never()).getCraftingResult(Mockito.any());
    }
}
