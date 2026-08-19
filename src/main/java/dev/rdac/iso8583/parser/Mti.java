package dev.rdac.iso8583.parser;


public record Mti(int version, int clzz, int function, int originator ) {


    //Compact constructor
    public Mti {
        if (!valueIsSingleDigit(version))
            throw new IllegalArgumentException(String.format("MTI version must be 0-9. Got %d", version));
        if (!valueIsSingleDigit(clzz))
            throw new IllegalArgumentException(String.format("MTI clzz must be 0-9. Got %d", clzz));
        if (!valueIsSingleDigit(function))
            throw new IllegalArgumentException(String.format("MTI function must be 0-9. Got %d", function));
        if (!valueIsSingleDigit(originator))
            throw new IllegalArgumentException(String.format("MTI originator must be 0-9. Got %d", originator));

    }

    // Static factory
    public static Mti parse(String value) {
        // reject null
        if (value == null)
            throw new IllegalArgumentException("MTI must not be null");
        // reject anything not exactly 4 characters
        if (value.length() != 4)
            throw new IllegalArgumentException("Length must be 4");
        // reject non-digits
        if (!value.matches("\\d{4}"))
            throw new IllegalArgumentException("MTI must be 4 digits");
        // extract the four digits
        // delegate to the canonical constructor

        return new Mti(Character.getNumericValue(value.charAt(0)), Character.getNumericValue(value.charAt(1)), Character.getNumericValue(value.charAt(2)), Character.getNumericValue(value.charAt(3)));
    }

    private static boolean valueIsSingleDigit(int value) {
        return (value>-1 && value<10);
    }
}

