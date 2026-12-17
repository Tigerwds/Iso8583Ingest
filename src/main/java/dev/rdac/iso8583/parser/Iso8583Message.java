package dev.rdac.iso8583.parser;

import java.util.*;

public record Iso8583Message(Mti mti, SortedMap<Integer, String> fields) {
    public Iso8583Message {
        Objects.requireNonNull(mti, "MTI must not be null");
        Objects.requireNonNull(fields, "fields must not be null");
        fields = Collections.unmodifiableSortedMap(new TreeMap<>(fields));  // Defensive copy of fields map
    }

    public Optional<String> field(int number) {
        return Optional.ofNullable(fields.get(number));
    }
}
