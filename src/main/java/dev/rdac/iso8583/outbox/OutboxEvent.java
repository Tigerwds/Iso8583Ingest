package dev.rdac.iso8583.outbox;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.Objects;

/**
 * One event waiting to be published to Kafka (transactional outbox).
 *
 * <p>Written in the same database transaction as the data it describes, so the two commit or
 * roll back together. The relay later sends it and calls {@link #markSent(Instant)}.
 * Everything except {@code sentAt} is fixed once created.
 *
 * <p>Schema: {@code V2__create_outbox_event.sql}. {@code ddl-auto: validate} checks this
 * mapping against it at startup.
 */
@Entity
@Table(name = "outbox_event")
public class OutboxEvent {

    // allocationSize must match the sequence's INCREMENT BY (50) in V2.
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "outbox_event_seq")
    @SequenceGenerator(name = "outbox_event_seq",
                       sequenceName = "outbox_event_seq",
                       allocationSize = 50)
    private Long id;

    @Column(name = "aggregate_type", nullable = false, length = 50)
    private String aggregateType;

    @Column(name = "aggregate_id", nullable = false)
    private Long aggregateId;

    @Column(name = "event_type", nullable = false, length = 100)
    private String eventType;

    @Column(nullable = false, length = 249)
    private String topic;

    // JSON text; the database's "is json" check rejects anything malformed.
    @Column(nullable = false, length = 4000)
    private String payload;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    // null until the relay has published the event.
    @Column(name = "sent_at")
    private Instant sentAt;

    /** For Hibernate only. */
    protected OutboxEvent() {
    }

    public OutboxEvent(String aggregateType, Long aggregateId, String eventType,
                       String topic, String payload, Instant createdAt) {
        this.aggregateType = Objects.requireNonNull(aggregateType, "aggregateType must not be null");
        this.aggregateId = Objects.requireNonNull(aggregateId, "aggregateId must not be null");
        this.eventType = Objects.requireNonNull(eventType, "eventType must not be null");
        this.topic = Objects.requireNonNull(topic, "topic must not be null");
        this.payload = Objects.requireNonNull(payload, "payload must not be null");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt must not be null");
    }

    /** Records that Kafka acknowledged the event. Called by the relay inside a transaction. */
    public void markSent(Instant when) {
        if (sentAt != null) {
            throw new IllegalStateException("Outbox event " + id + " was already sent at " + sentAt);
        }
        this.sentAt = Objects.requireNonNull(when, "when must not be null");
    }

    public boolean isSent() {
        return sentAt != null;
    }

    public Long getId() {
        return id;
    }

    public String getAggregateType() {
        return aggregateType;
    }

    public Long getAggregateId() {
        return aggregateId;
    }

    public String getEventType() {
        return eventType;
    }

    public String getTopic() {
        return topic;
    }

    public String getPayload() {
        return payload;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getSentAt() {
        return sentAt;
    }
}
