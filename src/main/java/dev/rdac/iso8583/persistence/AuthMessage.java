package dev.rdac.iso8583.persistence;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Persisted form of a parsed ISO 8583 message.
 *
 * <p>A mutable class rather than a record because JPA requires a no-arg constructor and
 * non-final fields that Hibernate populates reflectively. The domain type is
 * {@link dev.rdac.iso8583.parser.Iso8583Message}; a mapper converts between the two.
 */
@Entity
@Table(name = "auth_message")
public class AuthMessage {

    // allocationSize must match the database sequence's INCREMENT BY, or IDs collide.
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "auth_message_seq")
    @SequenceGenerator(name = "auth_message_seq",
                       sequenceName = "auth_message_seq",
                       allocationSize = 50)
    private Long id;

    // Stored in wire form ("0220"); the domain Mti record is rebuilt by the mapper.
    @Column(nullable = false, length = 4)
    private String mti;

    @Column(name = "received_at", nullable = false)
    private Instant receivedAt;

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "auth_message_field",
                     joinColumns = @JoinColumn(name = "message_id"))
    @MapKeyColumn(name = "field_number")
    @Column(name = "field_value", length = 999)
    private Map<Integer, String> fields = new HashMap<>();

    /** For Hibernate only. Protected rather than private so lazy proxies can subclass. */
    protected AuthMessage() {
    }

    public AuthMessage(String mti, Instant receivedAt, Map<Integer, String> fields) {
        this.mti = Objects.requireNonNull(mti, "mti must not be null");
        this.receivedAt = Objects.requireNonNull(receivedAt, "receivedAt must not be null");
        this.fields = new HashMap<>(Objects.requireNonNull(fields, "fields must not be null"));
    }

    public Long getId() {
        return id;
    }

    public String getMti() {
        return mti;
    }

    public Instant getReceivedAt() {
        return receivedAt;
    }

    public Map<Integer, String> getFields() {
        return Map.copyOf(fields);
    }
}
