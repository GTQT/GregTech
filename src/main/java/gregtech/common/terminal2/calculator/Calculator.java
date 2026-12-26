package gregtech.common.terminal2.calculator;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Pure arithmetic state for the terminal calculator app. No Minecraft or UI dependencies.
 */
public final class Calculator {

    private final StringBuilder expression = new StringBuilder();
    private boolean evaluated;
    private boolean error;

    public String getDisplay() {
        return expression.length() == 0 ? "0" : expression.toString();
    }

    public boolean isError() {
        return error;
    }

    /**
     * Handles one key press. Digits and operators are appended, {@code '='} evaluates, {@code 'C'} clears and
     * {@code '<'} removes the last character.
     */
    public void press(char key) {
        if (error && key != 'C') {
            clear();
        }
        if (key == 'C') {
            clear();
        } else if (key == '<') {
            backspace();
        } else if (key == '=') {
            evaluate();
        } else if (key == '+' || key == '-' || key == '*' || key == '/') {
            appendOperator(key);
        } else if (key == '(' || key == ')' || key == '.' || (key >= '0' && key <= '9')) {
            appendCharacter(key);
        }
    }

    private void appendOperator(char operator) {
        if (evaluated) {
            expression.append(operator);
            evaluated = false;
            return;
        }
        if (expression.length() == 0) {
            if (operator == '-') {
                expression.append(operator);
            }
            return;
        }
        char last = expression.charAt(expression.length() - 1);
        if (last == '(') {
            if (operator == '-') {
                expression.append(operator);
            }
            return;
        }
        if (last == '+' || last == '-' || last == '*' || last == '/') {
            expression.setCharAt(expression.length() - 1, operator);
            return;
        }
        expression.append(operator);
    }

    private void appendCharacter(char key) {
        if (evaluated) {
            expression.setLength(0);
            evaluated = false;
        }
        expression.append(key);
    }

    private void backspace() {
        if (evaluated) {
            clear();
            return;
        }
        if (expression.length() > 0) {
            expression.setLength(expression.length() - 1);
        }
    }

    private void clear() {
        expression.setLength(0);
        evaluated = false;
        error = false;
    }

    private void evaluate() {
        if (expression.length() == 0) {
            return;
        }
        try {
            double value = evaluateExpression(expression.toString());
            if (Double.isNaN(value) || Double.isInfinite(value)) {
                throw new ArithmeticException("Result is not a finite number");
            }
            expression.setLength(0);
            expression.append(format(value));
            evaluated = true;
        } catch (IllegalArgumentException | ArithmeticException e) {
            error = true;
            evaluated = false;
        }
    }

    static double evaluateExpression(String text) {
        Parser parser = new Parser(text);
        double value = parser.parseExpression();
        parser.skipWhitespace();
        if (!parser.atEnd()) {
            throw new IllegalArgumentException("Unexpected trailing input at position " + parser.pos);
        }
        return value;
    }

    private static String format(double value) {
        return BigDecimal.valueOf(value)
                .setScale(10, RoundingMode.HALF_UP)
                .stripTrailingZeros()
                .toPlainString();
    }

    private static final class Parser {

        private final String text;
        private int pos;

        private Parser(String text) {
            this.text = text;
        }

        private double parseExpression() {
            double value = parseTerm();
            while (true) {
                skipWhitespace();
                char operator = peek();
                if (operator == '+') {
                    pos++;
                    value += parseTerm();
                } else if (operator == '-') {
                    pos++;
                    value -= parseTerm();
                } else {
                    return value;
                }
            }
        }

        private double parseTerm() {
            double value = parseFactor();
            while (true) {
                skipWhitespace();
                char operator = peek();
                if (operator == '*') {
                    pos++;
                    value *= parseFactor();
                } else if (operator == '/') {
                    pos++;
                    double divisor = parseFactor();
                    if (divisor == 0.0D) {
                        throw new ArithmeticException("Division by zero");
                    }
                    value /= divisor;
                } else {
                    return value;
                }
            }
        }

        private double parseFactor() {
            skipWhitespace();
            char key = peek();
            if (key == '+') {
                pos++;
                return parseFactor();
            }
            if (key == '-') {
                pos++;
                return -parseFactor();
            }
            if (key == '(') {
                pos++;
                double value = parseExpression();
                skipWhitespace();
                if (peek() != ')') {
                    throw new IllegalArgumentException("Missing closing parenthesis at position " + pos);
                }
                pos++;
                return value;
            }
            return parseNumber();
        }

        private double parseNumber() {
            skipWhitespace();
            int start = pos;
            boolean hasDigit = false;
            while (pos < text.length() && Character.isDigit(text.charAt(pos))) {
                pos++;
                hasDigit = true;
            }
            if (pos < text.length() && text.charAt(pos) == '.') {
                pos++;
                while (pos < text.length() && Character.isDigit(text.charAt(pos))) {
                    pos++;
                    hasDigit = true;
                }
            }
            if (!hasDigit) {
                throw new IllegalArgumentException("Expected a number at position " + start);
            }
            return Double.parseDouble(text.substring(start, pos));
        }

        private char peek() {
            return pos < text.length() ? text.charAt(pos) : '\0';
        }

        private boolean atEnd() {
            return pos >= text.length();
        }

        private void skipWhitespace() {
            while (pos < text.length() && Character.isWhitespace(text.charAt(pos))) {
                pos++;
            }
        }
    }
}
