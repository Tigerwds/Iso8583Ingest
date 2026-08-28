package dev.rdac.iso8583.parser;

public sealed interface FieldDefinition {
    int number();
    String name();

    // Interface can hold private static methods (Java 9+)
    private static void commonValidation(int number, String name) {
        // number in 2–128
        if (number < 2 || number > 128)
            throw new IllegalArgumentException("number %d, is not in range 2 - 128".formatted(number));

        if (name == null)
            throw new IllegalArgumentException("Field %d: Name must not be null".formatted(number));

        // name non-blank
        if (name.isBlank())
            throw new IllegalArgumentException("Name cannot be blank.");
    }

    /*
    Types nested in an interface are implicitly public static, so all three stay public. And because they're in the same file, permits can be omitted.
    Example: sealed interface FieldDefinition permits Fixed, LlVar, LllVar
     */
    record Fixed(int number, String name, int length) implements FieldDefinition
    {
        public Fixed {

            //Validate number and name
            commonValidation(number, name);

            // length > 0
            if (length < 1)
                throw new IllegalArgumentException("Length must be greater than 0.");
        }
    }
    record LlVar(int number, String name, int maxLength) implements FieldDefinition {
        public LlVar {

            //Validate number and name
            commonValidation(number, name);

            // LlVar maxLength 1–99
            if (maxLength < 1 || maxLength >99)
                throw new IllegalArgumentException("LlVar maxLength %d is not in range 1 - 99.".formatted(maxLength));

        }
    }
    record LllVar(int number, String name, int maxLength) implements FieldDefinition {
        public LllVar {

            //Validate number and name
            commonValidation(number, name);


            // LllVar maxLength 1–999
            if (maxLength < 1 || maxLength >999)
                throw new IllegalArgumentException("LllVar maxLength %d is not in range 1 - 999.".formatted(maxLength));
        }
    }
}
