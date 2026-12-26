package gregtech.common.terminal2.calculator;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CalculatorTest {

    @Test
    void evaluatesOperatorPrecedenceAndParentheses() {
        Calculator calculator = new Calculator();
        type(calculator, "2+3*4");
        calculator.press('=');
        assertEquals("14", calculator.getDisplay());
        assertFalse(calculator.isError());

        calculator.press('C');
        type(calculator, "(2+3)*4");
        calculator.press('=');
        assertEquals("20", calculator.getDisplay());
    }

    @Test
    void supportsUnaryMinusAndDecimals() {
        Calculator calculator = new Calculator();
        type(calculator, "-2*(3.5-1)");
        calculator.press('=');
        assertEquals("-5", calculator.getDisplay());
    }

    @Test
    void divisionByZeroReportsErrorUntilNextInput() {
        Calculator calculator = new Calculator();
        type(calculator, "8/0");
        calculator.press('=');
        assertTrue(calculator.isError());
        calculator.press('7');
        assertFalse(calculator.isError());
        assertEquals("7", calculator.getDisplay());
    }

    @Test
    void malformedExpressionReportsError() {
        Calculator calculator = new Calculator();
        type(calculator, "1+");
        calculator.press('=');
        assertTrue(calculator.isError());
    }

    @Test
    void resultCanBeContinuedWithOperatorAndDigitsStartFresh() {
        Calculator calculator = new Calculator();
        type(calculator, "1+2");
        calculator.press('=');
        calculator.press('*');
        calculator.press('3');
        calculator.press('=');
        assertEquals("9", calculator.getDisplay());

        calculator.press('5');
        assertEquals("5", calculator.getDisplay());
    }

    @Test
    void backspaceRemovesLastCharacterAndClearResets() {
        Calculator calculator = new Calculator();
        type(calculator, "123");
        calculator.press('<');
        assertEquals("12", calculator.getDisplay());
        calculator.press('C');
        assertEquals("0", calculator.getDisplay());
        assertFalse(calculator.isError());
    }

    private static void type(Calculator calculator, String keys) {
        for (int i = 0; i < keys.length(); i++) {
            calculator.press(keys.charAt(i));
        }
    }
}
