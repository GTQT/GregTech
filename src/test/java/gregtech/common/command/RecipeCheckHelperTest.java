package gregtech.common.command;

import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.item.ItemStack;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.Style;
import net.minecraft.util.text.event.ClickEvent;
import net.minecraft.util.text.event.HoverEvent;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;

class RecipeCheckHelperTest {

    @Test
    void deduplicateCollisionsFiltersSelfNullAndSymmetricRecordedPairsWithoutMutatingInput() {
        Set<String> input = Collections.unmodifiableSet(new HashSet<>(Arrays.asList("A", "B", "C", "D", null)));
        Map<String, Set<String>> recorded = new HashMap<>();
        recorded.put("B", Collections.singleton("A"));
        recorded.put("D", Collections.singleton("Z"));

        Set<String> deduped = RecipeCheckHelper.deduplicateCollisions("A", input, recorded);
        assertEquals(new HashSet<>(Arrays.asList("C", "D")), deduped);
        assertTrue(RecipeCheckHelper.deduplicateCollisions("A", Collections.singleton("A"), recorded).isEmpty());
    }

    @Test
    void countsTotalConflictsAndEmptyInputRecipesAcrossMaps() {
        Map<String, Map<String, Set<String>>> mismatched = new HashMap<>();
        Map<String, Set<String>> map1 = new HashMap<>();
        map1.put("r1", new HashSet<>(Arrays.asList("r2", "r3")));
        map1.put("r4", Collections.singleton("r5"));
        mismatched.put("macerator", map1);
        assertEquals(3, RecipeCheckHelper.countTotalConflicts(mismatched));
        assertEquals(0, RecipeCheckHelper.countTotalConflicts(Collections.emptyMap()));

        Map<String, Set<String>> empty = new HashMap<>();
        empty.put("m1", new HashSet<>(Arrays.asList("a", "b")));
        empty.put("m2", Collections.singleton("c"));
        assertEquals(3, RecipeCheckHelper.countEmptyInputRecipes(empty));
        assertEquals(0, RecipeCheckHelper.countEmptyInputRecipes(Collections.emptyMap()));
    }

    @Test
    void formattingHelpersFormatHeadersChancedMetaTilesAndFallbackStacks() {
        assertEquals("EU/t: 30, Duration: 200\n", RecipeCheckHelper.formatRecipeHeader(30L, 200, false));
        assertEquals("EU/t: 120, Duration: 40, hidden\n", RecipeCheckHelper.formatRecipeHeader(120L, 40, true));
        assertEquals("    dustIron * 1 (Chance: 5000, Boost: 250)\n",
                RecipeCheckHelper.formatChancedEntry("dustIron * 1", 5000, 250));
        assertEquals("(MetaTileEntity) ebf * 2", RecipeCheckHelper.formatMetaTileEntity("gregtech", "ebf", 2));
        assertEquals("(MetaTileEntity) gtqtcore:mill * 1",
                RecipeCheckHelper.formatMetaTileEntity("gtqtcore", "mill", 1));
        assertEquals("minecraft:iron_ingot * 4 (Meta 0)",
                RecipeCheckHelper.formatRawStack("minecraft:iron_ingot", "item.iron", 4, 0));
        assertEquals("item.custom * 2 (Meta 3)",
                RecipeCheckHelper.formatRawStack(null, "item.custom", 2, 3));
        assertEquals("unknown * 1 (Meta 0)", RecipeCheckHelper.formatRawStack(null, null, 1, 0));
    }

    @Test
    void commandRecipeCheckMetadataAndNullPrettyPrintersAreSafe() {
        ICommandSender sender = mock(ICommandSender.class);
        CommandRecipeCheck cmd = new CommandRecipeCheck();
        assertEquals("recipecheck", cmd.getName());
        assertEquals("gregtech.command.util.recipecheck.usage", cmd.getUsage(sender));
        assertEquals("null (Is something else going wrong?)\n", CommandRecipeCheck.prettyPrintRecipe(null));
        assertEquals("null", CommandRecipeCheck.prettyPrintRecipeInput(null));
        assertEquals("EMPTY", CommandRecipeCheck.prettyPrintItemStack(null));
        assertEquals("EMPTY", CommandRecipeCheck.prettyPrintItemStack(ItemStack.EMPTY));
    }

    @Test
    void commandHandCopyStyleBuildsRunCommandAndHoverText() {
        Style uncopied = CommandHand.getCopyStyle("<ore:ingotIron>", false);
        assertNotNull(uncopied.getClickEvent());
        assertEquals(ClickEvent.Action.RUN_COMMAND, uncopied.getClickEvent().getAction());
        assertEquals("/gt copy <ore:ingotIron>", uncopied.getClickEvent().getValue());
        assertNotNull(uncopied.getHoverEvent());
        assertEquals(HoverEvent.Action.SHOW_TEXT, uncopied.getHoverEvent().getAction());
        assertTrue(uncopied.getHoverEvent().getValue().toString().contains("gregtech.command.copy.click_to_copy"));

        Style copied = CommandHand.getCopyStyle("<metaitem:plateIron>", true);
        assertEquals("/gt copy <metaitem:plateIron>", copied.getClickEvent().getValue());
        assertTrue(copied.getHoverEvent().getValue().toString().contains("gregtech.command.copy.copied_and_click"));
    }

    @Test
    void commonCommandsValidateSenderTypeAndArgumentBounds() {
        String[] sent = new String[1];
        ICommandSender sender = mock(ICommandSender.class);
        doAnswer(inv -> {
            sent[0] = inv.<ITextComponent>getArgument(0).getUnformattedText();
            return null;
        }).when(sender).sendMessage(any());

        CommandHand hand = new CommandHand();
        assertEquals("hand", hand.getName());
        assertEquals("gregtech.command.hand.usage", hand.getUsage(sender));
        assertThrows(CommandException.class, () -> hand.execute(null, sender, new String[0]));
        assertThrows(CommandException.class, () -> HandStacks.getHeldItem(sender));

        CommandShaders shaders = new CommandShaders();
        assertEquals("reloadshaders", shaders.getName());
        assertEquals("Reload GTCEu Shaders", shaders.getUsage(sender));
        shaders.execute(null, sender, new String[0]);
        assertEquals("Command cannot be run on the server", sent[0]);

        CommandStructureTrace trace = new CommandStructureTrace();
        assertEquals("structure_trace", trace.getName());
        assertEquals("/gt structure_trace <x> <y> <z>", trace.getUsage(sender));
        assertEquals(2, trace.getRequiredPermissionLevel());
        assertThrows(CommandException.class, () -> trace.execute(null, sender, new String[] { "1", "2" }));
    }
}
