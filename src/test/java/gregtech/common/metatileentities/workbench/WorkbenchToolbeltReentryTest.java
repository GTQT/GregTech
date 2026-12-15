package gregtech.common.metatileentities.workbench;

import gregtech.api.items.toolitem.ItemGTToolbelt;
import gregtech.common.crafting.GTShapedOreRecipe;

import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.oredict.OreIngredient;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicBoolean;

import static gregtech.common.metatileentities.workbench.CraftingChainRoundAtomicityTest.matrixOf;
import static gregtech.common.metatileentities.workbench.WorkbenchToolbeltMultiSlotTest.belt;
import static gregtech.common.metatileentities.workbench.WorkbenchToolbeltMultiSlotTest.beltItem;
import static gregtech.common.metatileentities.workbench.WorkbenchToolbeltMultiSlotTest.hammerItem;
import static gregtech.common.metatileentities.workbench.WorkbenchToolbeltMultiSlotTest.logicWithRecipe;
import static gregtech.common.metatileentities.workbench.WorkbenchToolbeltMultiSlotTest.tool;
import static gregtech.common.metatileentities.workbench.WorkbenchToolbeltMultiSlotTest.toolIng;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkbenchToolbeltReentryTest {

    @BeforeAll
    static void setUpClass() {
        WorkbenchToolbeltMultiSlotTest.setUpClass();
    }

    @AfterAll
    static void tearDownClass() {
        WorkbenchToolbeltMultiSlotTest.tearDownClass();
    }

    @Test
    void publicFindSubstituteInsideCraftAcceptanceUsesInnermostTransaction() {
        OreIngredient hammerIng = toolIng(hammerItem, "gt64c_d_h1");
        ItemStackHandler inv = twoBeltCobbleInv();
        CraftingRecipeLogic logic = cobbleLogic(inv, "gt64c_d_accept", hammerIng);
        AtomicBoolean ran = new AtomicBoolean();

        ItemStack crafted = logic.consumeRecipeItemsWithAcceptance((storage, tx, result, rem) -> {
            ItemStack sub = logic.findSubstitute(0, tool(hammerItem, 0));
            assertFalse(sub.isEmpty(), "Expected eligible belt during CraftAcceptance");
            assertEquals(1, beltItem.getSelectedSlot(sub));
            assertTrue(ItemGTToolbelt.checkIngredientAgainstToolbelt(sub, hammerIng));
            assertEquals(0, beltItem.getSelectedSlot(sub), "Transient filter leaked in CraftAcceptance");
            ran.set(true);
            return true;
        }, null, null);

        assertTrue(ran.get(), "CraftAcceptance callback did not run");
        assertEquals(Item.getItemFromBlock(Blocks.COBBLESTONE), crafted.getItem());
        assertCraftState(inv);
    }

    @Test
    void publicFindSubstituteInsideBeforeOverflowDeliverySurvivesClosedOuterTx() {
        OreIngredient hammerIng = toolIng(hammerItem, "gt64c_d_h2");
        ItemStackHandler inv = twoBeltCobbleInv();
        CraftingRecipeLogic logic = cobbleLogic(inv, "gt64c_d_post", hammerIng);
        AtomicBoolean ran = new AtomicBoolean();

        ItemStack crafted = logic.consumeRecipeItemsWithAcceptance(null, out -> {
            ItemStack sub = logic.findSubstitute(0, tool(hammerItem, 0));
            assertFalse(sub.isEmpty(), "Expected eligible belt during beforeOverflowDelivery");
            assertEquals(1, beltItem.getSelectedSlot(sub));
            assertTrue(ItemGTToolbelt.checkIngredientAgainstToolbelt(sub, hammerIng));
            assertEquals(0, beltItem.getSelectedSlot(sub), "Transient filter leaked in beforeOverflowDelivery");
            ran.set(true);
        }, null);

        assertTrue(ran.get(), "beforeOverflowDelivery callback did not run");
        assertEquals(Item.getItemFromBlock(Blocks.COBBLESTONE), crafted.getItem());
        assertCraftState(inv);
    }

    @Test
    void publicFindSubstituteInCraftAcceptanceFindsBeltMovedToNewSlot() {
        OreIngredient hammerIng = toolIng(hammerItem, "gt64c_e_moved");
        ItemStackHandler inv = nonReturnableSlot0Inv();
        CraftingRecipeLogic logic = cobbleLogic(inv, "gt64c_e_moved_recipe", hammerIng);
        AtomicBoolean ran = new AtomicBoolean();

        ItemStack crafted = logic.consumeRecipeItemsWithAcceptance((storage, tx, result, rem) -> {
            assertTrue(storage.getStackInSlot(0).isEmpty(), "Source slot 0 should be empty inside stepTx");
            assertFalse(storage.getStackInSlot(2).isEmpty(), "Returned belt should be in slot 2 inside stepTx");
            assertMovedBeltSubstitute(logic, hammerIng, "before refreshStackMap");
            logic.refreshStackMap();
            assertMovedBeltSubstitute(logic, hammerIng, "after refreshStackMap");
            ran.set(true);
            return true;
        }, null, null);

        assertTrue(ran.get(), "C25 CraftAcceptance callback did not run");
        assertEquals(Item.getItemFromBlock(Blocks.COBBLESTONE), crafted.getItem());
        assertTrue(inv.getStackInSlot(0).isEmpty());
        assertEquals(1, inv.getStackInSlot(1).getCount());
        assertEquals(511, beltItem.getToolInSlot(inv.getStackInSlot(2), 0).getItemDamage());
        assertEquals(2, beltItem.getToolInSlot(inv.getStackInSlot(2), 1).getItemDamage());
    }

    private static ItemStackHandler nonReturnableSlot0Inv() {
        ItemStackHandler inv = new ItemStackHandler(3) {
            @Override
            public boolean isItemValid(int slot, @NotNull ItemStack stack) {
                return slot != 0;
            }
        };
        inv.setStackInSlot(0, belt(tool(hammerItem, 511), tool(hammerItem, 0)));
        inv.setStackInSlot(1, new ItemStack(Blocks.STONE, 2));
        return inv;
    }

    private static void assertMovedBeltSubstitute(CraftingRecipeLogic logic, OreIngredient hammerIng, String phase) {
        ItemStack sub = logic.findSubstitute(0, tool(hammerItem, 0));
        assertFalse(sub.isEmpty(), "Expected returned belt in slot 2 " + phase);
        assertEquals(1, beltItem.getSelectedSlot(sub));
        assertEquals(2, beltItem.getToolInSlot(sub, 1).getItemDamage());
        assertTrue(ItemGTToolbelt.checkIngredientAgainstToolbelt(sub, hammerIng));
        assertEquals(0, beltItem.getSelectedSlot(sub), "Transient filter leaked " + phase);
    }

    private static ItemStackHandler twoBeltCobbleInv() {
        ItemStackHandler inv = new ItemStackHandler(4);
        inv.setStackInSlot(0, belt(tool(hammerItem, 511), tool(hammerItem, 0)));
        inv.setStackInSlot(1, new ItemStack(Blocks.STONE, 2));
        inv.setStackInSlot(2, belt(tool(hammerItem, 511), tool(hammerItem, 0)));
        return inv;
    }

    private static CraftingRecipeLogic cobbleLogic(ItemStackHandler inv, String id, OreIngredient hammerIng) {
        IRecipe recipe = new GTShapedOreRecipe(false, new ResourceLocation("gregtech", id),
                new ItemStack(Blocks.COBBLESTONE), "H", "S", 'H', hammerIng, 'S', new ItemStack(Blocks.STONE));
        return logicWithRecipe(inv,
                matrixOf(tool(hammerItem, 0), ItemStack.EMPTY, ItemStack.EMPTY, new ItemStack(Blocks.STONE)), recipe);
    }

    private static void assertCraftState(ItemStackHandler inv) {
        assertEquals(1, inv.getStackInSlot(1).getCount());
        assertEquals(511, beltItem.getToolInSlot(inv.getStackInSlot(0), 0).getItemDamage());
        assertEquals(2, beltItem.getToolInSlot(inv.getStackInSlot(0), 1).getItemDamage());
        assertEquals(-1, beltItem.getSelectedSlot(inv.getStackInSlot(2)));
        assertEquals(511, beltItem.getToolInSlot(inv.getStackInSlot(2), 0).getItemDamage());
        assertEquals(0, beltItem.getToolInSlot(inv.getStackInSlot(2), 1).getItemDamage());
    }
}
