package dev.rdac.iso8583.outbox;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface OutboxEventRepository extends JpaRepository<OutboxEvent, Long> {

    /**
     * The oldest unpublished events, at most {@code limit} of them, for the relay.
     *
     * <p>Derived from the method name:
     * {@code select ... from outbox_event where sent_at is null order by id fetch first ? rows only},
     * which the {@code ix_outbox_event_unsent (sent_at, id)} index serves directly.
     *
     * <p>Ordering by id (from the sequence) publishes events in roughly the order they were
     * written. It is not a strict guarantee across concurrent transactions, which is why the
     * Kafka key, not this order, is what keeps related events in sequence.
     *
     * <p>No row locking: safe with one app instance. Several instances would need
     * {@code SELECT ... FOR UPDATE SKIP LOCKED} so they don't publish the same rows.
     */
    List<OutboxEvent> findBySentAtIsNullOrderByIdAsc(Limit limit);
}
