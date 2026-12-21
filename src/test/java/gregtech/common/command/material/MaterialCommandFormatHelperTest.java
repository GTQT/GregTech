package gregtech.common.command.material;

import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.util.text.TextFormatting;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

class MaterialCommandFormatHelperTest {

    @Test
    void formatHexRgbMasksAlphaAndPadsSixUppercaseHexDigits() {
        assertEquals("000000", MaterialCommandFormatHelper.formatHexRgb(0));
        assertEquals("0000FF", MaterialCommandFormatHelper.formatHexRgb(0xFF));
        assertEquals("12ABEF", MaterialCommandFormatHelper.formatHexRgb(0xFF12ABEF));
        assertEquals("FFFFFF", MaterialCommandFormatHelper.formatHexRgb(-1));
    }

    @Test
    void resolveIconSetAndFormulaPresenceHandleNullAndEmpty() {
        assertEquals("NONE", MaterialCommandFormatHelper.resolveIconSetName(null));
        assertEquals("METALLIC", MaterialCommandFormatHelper.resolveIconSetName("METALLIC"));
        assertFalse(MaterialCommandFormatHelper.hasFormula(null));
        assertFalse(MaterialCommandFormatHelper.hasFormula(""));
        assertTrue(MaterialCommandFormatHelper.hasFormula("Fe2O3"));
    }

    @Test
    void formatAndJoinComponentsHandleSingleMultipleAndEmptyLists() {
        assertEquals(TextFormatting.GOLD + "Iron", MaterialCommandFormatHelper.formatComponent(1L, "Iron"));
        assertEquals(TextFormatting.GOLD + "Iron", MaterialCommandFormatHelper.formatComponent(0L, "Iron"));
        assertEquals(TextFormatting.GREEN + "3x " + TextFormatting.GOLD + "Oxygen",
                MaterialCommandFormatHelper.formatComponent(3L, "Oxygen"));
        assertEquals("", MaterialCommandFormatHelper.joinComponents(Collections.emptyList()));
        assertEquals("A, B", MaterialCommandFormatHelper.joinComponents(Arrays.asList("A", "B")));
    }

    @Test
    void materialCommandsExposeMetadataSubcommandsAndRejectNonPlayers() {
        ICommandSender sender = mock(ICommandSender.class);
        CommandMaterial parent = new CommandMaterial();
        assertEquals("material", parent.getName());
        assertEquals("gregtech.command.material.usage", parent.getUsage(sender));
        assertEquals(0, parent.getRequiredPermissionLevel());
        assertNotNull(parent.getSubCommand("info"));
        assertNotNull(parent.getSubCommand("component"));

        CommandMaterialInfo info = new CommandMaterialInfo();
        assertEquals("info", info.getName());
        assertEquals("gregtech.command.material.info.usage", info.getUsage(sender));
        assertEquals(0, info.getRequiredPermissionLevel());
        assertThrows(CommandException.class, () -> info.execute(null, sender, new String[0]));

        CommandMaterialComponent comp = new CommandMaterialComponent();
        assertEquals("component", comp.getName());
        assertEquals("gregtech.command.material.component.usage", comp.getUsage(sender));
        assertEquals(0, comp.getRequiredPermissionLevel());
        assertThrows(CommandException.class, () -> comp.execute(null, sender, new String[0]));
    }
}
