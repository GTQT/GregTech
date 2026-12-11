package gregtech.integration.opencomputers;

final class ColorArgument {

    private ColorArgument() {}

    static String parse(String input) {
        if (input == null) throw new IllegalArgumentException("Must pass a color string.");
        String color = input.startsWith("0x") ? input.substring(2) : input;
        if (color.length() != 8) {
            throw new IllegalArgumentException("A color must contain exactly eight hexadecimal digits.");
        }
        for (int i = 0; i < color.length(); i++) {
            char digit = color.charAt(i);
            boolean decimal = digit >= '0' && digit <= '9';
            boolean upperHex = digit >= 'A' && digit <= 'F';
            boolean lowerHex = digit >= 'a' && digit <= 'f';
            if (!decimal && !upperHex && !lowerHex) {
                throw new IllegalArgumentException("Invalid hexadecimal color digit: " + digit);
            }
        }
        return color;
    }
}
