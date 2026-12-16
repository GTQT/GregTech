package gregtech.gametest;

import gregtech.api.items.toolitem.ItemGTToolbelt;
import gregtech.api.unification.material.Materials;
import gregtech.common.items.ToolItems;

import net.minecraft.item.ItemStack;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.oredict.OreIngredient;

public final class ToolbeltCraftingAndMaintenanceGameTests {

    private static final int HAMMER_MAX_DAMAGE = 511;

    private ToolbeltCraftingAndMaintenanceGameTests() {}

    @GTGameTest(batch = "world.toolbelt")
    public static void normalCraftingAndMaintenanceKeepOriginalSelectionBehavior(GTGameTestHelper test) {
        var maintBelt = belt(test, 511, 0);
        test.assertTrue(ToolItems.TOOLBELT.damageAgainstMaintenanceProblem(maintBelt, "hammer", null),
                "Maintenance should match slot 0 hammer");
        test.assertTrue(ToolItems.TOOLBELT.getToolInSlot(maintBelt, 0).isEmpty(),
                "Maintenance should damage slot 0 hammer");
        assertHammerSlot(test, maintBelt, 1, 0);

        var craftBelt = belt(test, 511, 0);
        var ore = new OreIngredient("craftingToolHardHammer");
        test.assertTrue(ItemGTToolbelt.checkIngredientAgainstToolbelt(craftBelt, ore),
                "Normal OreIngredient should match toolbelt");
        test.assertEquals(0, ToolItems.TOOLBELT.getSelectedSlot(craftBelt),
                "Normal crafting should keep slot 0 selection");
        test.assertTrue(ItemGTToolbelt.checkToolAgainstToolbelt(craftBelt, hammer(test, 511)),
                "Direct tool lookup should match slot 0 hammer");
        test.succeedWhen(() -> true);
    }

    private static ItemStack hammer(GTGameTestHelper test, int damage) {
        var stack = ToolItems.HARD_HAMMER.get(Materials.Steel);
        test.assertEquals(HAMMER_MAX_DAMAGE, stack.getMaxDamage(), "Steel hard hammer maxDamage");
        test.assertTrue(!stack.isItemEnchanted(), "Expected unenchanted hammer");
        stack.setItemDamage(damage);
        return stack;
    }

    private static ItemStack belt(GTGameTestHelper test, int firstDamage, int secondDamage) {
        var belt = ToolItems.TOOLBELT.get(Materials.Steel);
        var tools = belt.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null);
        test.assertTrue(tools != null, "Missing toolbelt inventory");
        test.assertTrue(tools.insertItem(0, hammer(test, firstDamage), false).isEmpty(), "Belt slot 0");
        test.assertTrue(tools.insertItem(1, hammer(test, secondDamage), false).isEmpty(), "Belt slot 1");
        return belt;
    }

    private static void assertHammerSlot(GTGameTestHelper test, ItemStack belt, int slot, int expectedDamage) {
        var tool = ToolItems.TOOLBELT.getToolInSlot(belt, slot);
        test.assertTrue(!tool.isEmpty(), "Expected hammer in belt slot " + slot);
        test.assertEquals(ToolItems.HARD_HAMMER.get(), tool.getItem(), "Wrong item in belt slot " + slot);
        test.assertEquals(expectedDamage, tool.getItemDamage(), "Wrong hammer damage in belt slot " + slot);
    }
}
