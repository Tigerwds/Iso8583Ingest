package dev.rdac.iso8583.outbox;

import org.apache.kafka.clients.producer.ProducerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.data.domain.Limit;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Publishes unsent outbox events to Kafka, oldest first, then marks them sent.
 *
 * <p>Runs on Spring's scheduler thread, separately from HTTP requests, so a slow or
 * unavailable Kafka never delays or fails an ingest. Events simply wait in the table.
 *
 * <p>Delivery is at-least-once: if the app dies after Kafka acknowledged an event but before
 * {@code sent_at} is committed, the event is sent again on the next run. Consumers deduplicate
 * using the {@code eventId} header.
 *
 * <p>Assumes one running instance; see {@link OutboxEventRepository} for what several would need.
 */
@Component
@ConditionalOnBooleanProperty(name = "app.outbox.relay.enabled", matchIfMissing = true)
public class OutboxRelay {

    static final String EVENT_ID_HEADER = "eventId";
    static final String EVENT_TYPE_HEADER = "eventType";

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

    private final OutboxEventRepository repository;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final TransactionTemplate transactionTemplate;
    private final OutboxProperties.Relay settings;
    private final Clock clock;

    public OutboxRelay(OutboxEventRepository repository, KafkaTemplate<String, String> kafkaTemplate,
                       TransactionTemplate transactionTemplate, OutboxProperties properties, Clock clock) {
        this.repository = repository;
        this.kafkaTemplate = kafkaTemplate;
        this.transactionTemplate = transactionTemplate;
        this.settings = properties.relay();
        this.clock = clock;
    }

    /**
     * One run: send up to {@code batchSize} unsent events.
     *
     * <p>fixedDelay (not fixedRate): the next run starts {@code pollInterval} after this one
     * ends, so runs never overlap.
     *
     * @return how many events were published (for tests and logging)
     */
    @Scheduled(fixedDelayString = "${app.outbox.relay.poll-interval:1s}")
    public int publishPending() {
        // Short read-only transaction. The batch is NOT kept in a transaction while we wait for
        // Kafka: that would hold a database connection for the whole batch.
        List<OutboxEvent> batch = transactionTemplate.execute(status ->
                repository.findBySentAtIsNullOrderByIdAsc(Limit.of(settings.batchSize())));
        if (batch == null || batch.isEmpty()) {
            return 0;
        }

        int published = 0;
        for (OutboxEvent event : batch) {
            try {
                send(event);
            } catch (Exception e) {
                // Stop the batch rather than skip ahead: later events for the same key must not
                // overtake this one. Everything unsent is retried on the next run.
                log.warn("Publishing outbox event {} failed; will retry on the next run", event.getId(), e);
                break;
            }
            markSent(event.getId());
            published++;
        }
        log.debug("Published {} of {} outbox events", published, batch.size());
        return published;
    }

    /** Sends one event and blocks until Kafka acknowledges it (or the timeout expires). */
    private void send(OutboxEvent event) throws InterruptedException, ExecutionException, TimeoutException {
        // Key = aggregate id: every event about one message goes to the same partition,
        // so consumers see them in order.
        ProducerRecord<String, String> record = new ProducerRecord<>(
                event.getTopic(), event.getAggregateId().toString(), event.getPayload());
        record.headers()
                .add(EVENT_ID_HEADER, event.getId().toString().getBytes(StandardCharsets.UTF_8))
                .add(EVENT_TYPE_HEADER, event.getEventType().getBytes(StandardCharsets.UTF_8));

        // get() turns the async send into "acknowledged by the broker". Marking sent before the
        // ack would lose the event if the send then failed.
        kafkaTemplate.send(record).get(settings.sendTimeout().toMillis(), TimeUnit.MILLISECONDS);
    }

    /** Sets sent_at in its own short transaction, right after the ack. */
    private void markSent(Long eventId) {
        transactionTemplate.executeWithoutResult(status ->
                repository.findById(eventId).ifPresent(e -> e.markSent(Instant.now(clock))));
    }
}
