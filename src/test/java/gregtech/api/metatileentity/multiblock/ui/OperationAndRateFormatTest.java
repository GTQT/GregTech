package gregtech.api.metatileentity.multiblock.ui;

import com.cleanroommc.modularui.api.drawable.IDrawable;
import com.cleanroommc.modularui.api.drawable.IRichTextBuilder;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.mockito.Mockito;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verifyNoInteractions;

class OperationAndRateFormatTest {

    @Test
    void operationNoOpAndBuildersInvokeExpectedRichTextSequence() {
        IRichTextBuilder<?> text = Mockito.mock(IRichTextBuilder.class);
        IDrawable drawable = Mockito.mock(IDrawable.class);

        Operation.NO_OP.accept(text);
        verifyNoInteractions(text);

        Operation.addLineSpace(drawable).newLine().accept(text);
        Operation.add(drawable).spaceLine(3).accept(text);

        InOrder order = Mockito.inOrder(text);
        order.verify(text).addLine(drawable);
        order.verify(text).spaceLine(1);
        order.verify(text).newLine();
        order.verify(text).add(drawable);
        order.verify(text).spaceLine(3);
    }

    @Test
    void calculatePerSecondGuardsNonPositiveLengthAndZeroAmount() {
        assertEquals(0.0F, MultiblockRateFormat.calculatePerSecond(0, 100L));
        assertEquals(0.0F, MultiblockRateFormat.calculatePerSecond(-20, 100L));
        assertEquals(0.0F, MultiblockRateFormat.calculatePerSecond(20, 0L));
        assertEquals(10.0F, MultiblockRateFormat.calculatePerSecond(40, 20L), 1.0E-5F);
        assertEquals(20.0F, MultiblockRateFormat.calculatePerSecond(20, 20L), 1.0E-5F);
    }

    @Test
    void formatRateValueAndUnitsStayLocaleIndependentUnderGermanLocale() {
        Locale previous = Locale.getDefault();
        try {
            Locale.setDefault(Locale.GERMANY);
            assertEquals("0", MultiblockRateFormat.formatRateValue(Float.NaN));
            assertEquals("0", MultiblockRateFormat.formatRateValue(Float.POSITIVE_INFINITY));
            assertEquals("0", MultiblockRateFormat.formatRateValue(Float.NEGATIVE_INFINITY));
            assertEquals("0", MultiblockRateFormat.formatRateValue(0.0F));
            assertEquals("10", MultiblockRateFormat.formatRateValue(10.0F));
            assertEquals("1.5", MultiblockRateFormat.formatRateValue(1.5F));
            assertEquals("1,234.25", MultiblockRateFormat.formatRateValue(1234.25F));
            assertEquals("1/s", MultiblockRateFormat.formatPerSecond(20, 1L));
            assertEquals("60/m", MultiblockRateFormat.formatPerMinute(20, 1L));
            assertEquals("3,600/h", MultiblockRateFormat.formatPerHour(20, 1L));
            assertEquals("86,400/d", MultiblockRateFormat.formatPerDay(20, 1L));
            assertEquals("0/s", MultiblockRateFormat.formatPerSecond(0, 5L));
        } finally {
            Locale.setDefault(previous);
        }
    }
}
