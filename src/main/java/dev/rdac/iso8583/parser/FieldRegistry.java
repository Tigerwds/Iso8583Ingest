package dev.rdac.iso8583.parser;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public final class FieldRegistry {
    private FieldRegistry(){}

    // Definition list of each Data Element we expect
    private static final List<FieldDefinition> DEFINITIONS = List.of(
            new FieldDefinition.LlVar(2, "Primary account number (PAN)", 19),
            new FieldDefinition.Fixed(3, "Processing code", 6),
            new FieldDefinition.Fixed(4, "Amount, transaction", 12),
            new FieldDefinition.Fixed(7, "Transmission date & time", 10),
            new FieldDefinition.Fixed(11, "System trace audit number (STAN)", 6),
            new FieldDefinition.Fixed(12, "Local transaction time (hhmmss)", 6),
            new FieldDefinition.Fixed(13, "Local transaction date (MMDD)", 4),
            new FieldDefinition.LlVar(32, "Acquiring institution identification code", 11),
            new FieldDefinition.Fixed(37, "Retrieval reference number", 12),
            new FieldDefinition.Fixed(39, "Response code", 2),
            new FieldDefinition.Fixed(41, "Card acceptor terminal identification", 8),
            new FieldDefinition.Fixed(42, "Card acceptor identification code", 15),
            new FieldDefinition.Fixed(49, "Currency code, transaction", 3),
            new FieldDefinition.LllVar(55, "ICC data — EMV having multiple tags", 999)
    );

    // Map
    private static final Map<Integer, FieldDefinition> DEFINITION_BY_NUMBER = DEFINITIONS.stream().collect(Collectors.toUnmodifiableMap(FieldDefinition::number, def->def));

    // Method to return one definition based on the DE number
    public static FieldDefinition definitionFor(int number) {
        FieldDefinition res = DEFINITION_BY_NUMBER.get(number);
        if (res == null)
            throw new IllegalArgumentException("Data Element %d does not exist.".formatted(number));

        return res;
    }

    // Method to return the entire list of definitions.
    public static List<FieldDefinition> definitions() {
        return DEFINITIONS;
    }
}
