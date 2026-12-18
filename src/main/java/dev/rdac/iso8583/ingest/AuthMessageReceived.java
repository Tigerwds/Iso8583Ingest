package dev.rdac.iso8583.ingest;

import dev.rdac.iso8583.persistence.AuthMessage;

import java.time.Instant;
import java.util.Collections;
import java.util.SortedMap;
import java.util.TreeMap;

/**
 * Event published when a message has been stored. This record IS the event contract:
 * its JSON form is what consumers of the Kafka topic receive.
 *
 * <p>Built from the saved entity, not the parsed message, so it carries the database id and the
 * already-masked PAN. Card data on a topic is copied and retained, so it is in PCI scope too.
 *
 * <p>Changing or removing a field breaks consumers; adding one is safe if they ignore
 * unknown fields.
 */
public record AuthMessageReceived(long messageId, String mti, Instant receivedAt,
                                  SortedMap<Integer, String> fields) {

    public static final String AGGREGATE_TYPE = "AuthMessage";
    public static final String EVENT_TYPE = "AuthMessageReceived";

    public AuthMessageReceived {
        fields = Collections.unmodifiableSortedMap(new TreeMap<>(fields));
    }

    static AuthMessageReceived from(AuthMessage saved) {
        // TreeMap: getFields() has no defined order, the JSON should list fields 2, 3, 4, ...
        return new AuthMessageReceived(saved.getId(), saved.getMti(), saved.getReceivedAt(),
                new TreeMap<>(saved.getFields()));
    }
}
