package dev.rdac.iso8583.parser;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;

public record Iso8583Message(Mti mti, Map<Integer, String> fields) {
    public Iso8583Message {
        Objects.requireNonNull(mti, "MTI must not be null");
        Objects.requireNonNull(fields, "fields must not be null");
        fields = Map.copyOf(fields);  // Defensive copy of fields map
    }

    public Optional<String> field(int number) {
        return Optional.ofNullable(fields.get(number));
    }
}
