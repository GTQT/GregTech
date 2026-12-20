package gregtech.api.util;

import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.util.text.event.HoverEvent;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

class SmallDigitsDateAndTextComponentTest {

    @Test
    void smallDigitsConvertsAsciiDigitsToSubscriptAndSuperscript() {
        assertEquals("\u2080\u2081\u2082\u2083\u2084\u2085\u2086\u2087\u2088\u2089",
                SmallDigits.toSmallDownNumbers("0123456789"));
        assertEquals("\u2070\u00B9\u00B2\u00B3\u2074\u2075\u2076\u2077\u2078\u2079",
                SmallDigits.toSmallUpNumbers("0123456789"));
        assertEquals("H\u2082O", SmallDigits.toSmallDownNumbers("H2O"));
        assertEquals("x\u00B2+y\u00B3", SmallDigits.toSmallUpNumbers("x2+y3"));
    }

    @Test
    void smallDigitsSkipsFormatCodesDashPrefixAndNonAsciiDigits() {
        assertEquals("\u00a72H\u2082O", SmallDigits.toSmallDownNumbers("\u00a72H2O"));
        assertEquals("C-12H\u2084", SmallDigits.toSmallDownNumbers("C-12H4"));
        assertEquals("\u0660\uFF10", SmallDigits.toSmallDownNumbers("\u0660\uFF10"));
        assertEquals("\u0660\uFF10", SmallDigits.toSmallUpNumbers("\u0660\uFF10"));
    }

    @Test
    void dateHelperFormatsHoursMinutesAndSeconds() {
        assertEquals("0\u5c0f\u65f6 0\u5206\u949f 0\u79d2", GTQTDateHelper.getTimeFromTicks(19L));
        assertEquals("1\u5c0f\u65f6 2\u5206\u949f 3\u79d2", GTQTDateHelper.getTimeFromSecond(3723));
        assertEquals("1\u5c0f\u65f6 2\u5206\u949f 3\u79d2", GTQTDateHelper.getTimeFromTicks(3723L * 20L + 5L));
    }

    @Test
    void textComponentUtilCreatesColoredComponentsAndHoverEvents() {
        TextComponentString plain = TextComponentUtil.stringWithColor(TextFormatting.GOLD, "hi");
        assertEquals("hi", plain.getText());
        assertEquals(TextFormatting.GOLD, plain.getStyle().getColor());
        TextComponentTranslation tr = TextComponentUtil.translationWithColor(TextFormatting.AQUA, "k.v", 7);
        assertEquals("k.v", tr.getKey());
        assertEquals(TextFormatting.AQUA, tr.getStyle().getColor());
        assertSame(plain, TextComponentUtil.setColor(plain, TextFormatting.RED));
        assertEquals(TextFormatting.RED, plain.getStyle().getColor());
        assertSame(plain, TextComponentUtil.setHover(plain));
        assertNull(plain.getStyle().getHoverEvent());
        assertSame(plain, TextComponentUtil.setHover(plain, (ITextComponent[]) null));
        assertEquals("single", TextComponentUtil.setHover(plain, new TextComponentString("single"))
                .getStyle().getHoverEvent().getValue().getUnformattedText());
        ITextComponent hover = TextComponentUtil.setHover(plain,
                new TextComponentString("line1"), new TextComponentString("line2"));
        HoverEvent event = hover.getStyle().getHoverEvent();
        assertEquals(HoverEvent.Action.SHOW_TEXT, event.getAction());
        assertEquals("line1\nline2", event.getValue().getUnformattedText());
    }
}
