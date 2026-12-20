package dev.rdac.iso8583.outbox;

import dev.rdac.iso8583.TestcontainersConfiguration;
import dev.rdac.iso8583.ingest.MessageIngestService;
import jakarta.persistence.EntityManager;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.fail;

/**
 * The outbox against real infrastructure: Oracle and Kafka from Testcontainers.
 *
 * <p>{@code app.outbox.relay.enabled=false} removes the scheduled relay bean, so nothing
 * publishes in the background. The test builds its own {@link OutboxRelay} from the real beans
 * and calls {@link OutboxRelay#publishPending()} itself, deciding exactly when publishing
 * happens.
 *
 * <p>The same goes for {@link OutboxCleanup}: {@code app.outbox.cleanup.enabled=false} removes
 * the scheduled bean and the test runs its own with a known clock.
 *
 * <p>The reused Oracle may hold unsent events from earlier runs, so the relay is drained and the
 * test then looks for its own record by key. The Kafka container is not reused, so the topic
 * only holds what this run published.
 */
@SpringBootTest(properties = {"app.outbox.relay.enabled=false", "app.outbox.cleanup.enabled=false"})
@Import(TestcontainersConfiguration.class)
class OutboxIntegrationTest {

    private static final String SAMPLE =
            "0220702000000200000016411111111111111100000000000001000000012300";

    @Autowired MessageIngestService ingestService;
    @Autowired OutboxWriter outboxWriter;
    @Autowired OutboxEventRepository repository;
    @Autowired KafkaTemplate<String, String> kafkaTemplate;
    @Autowired ConsumerFactory<String, String> consumerFactory;
    @Autowired TransactionTemplate transactionTemplate;
    @Autowired OutboxProperties properties;
    @Autowired Clock clock;
    @Autowired EntityManager entityManager;

    OutboxRelay relay;

    @BeforeEach
    void createRelay() {
        relay = new OutboxRelay(repository, kafkaTemplate, transactionTemplate, properties, clock);
    }

    @Test
    void appendOutsideTransactionIsRejected() {
        long before = repository.count();

        // Propagation.MANDATORY: an outbox row written outside the caller's transaction would
        // not commit or roll back with its data, so the writer refuses.
        assertThatThrownBy(() -> outboxWriter.append("Test", 1L, "TestEvent", Map.of("a", 1)))
                .isInstanceOf(IllegalTransactionStateException.class);

        assertThat(repository.count()).isEqualTo(before);
    }

    @Test
    void relayPublishesEventToKafkaAndMarksItSent() {
        ingestService.ingest(SAMPLE);
        OutboxEvent event = newestEvent();
        assertThat(event.isSent()).isFalse();

        drainOutbox();

        // Marked sent in the database...
        assertThat(repository.findById(event.getId()).orElseThrow().getSentAt()).isNotNull();

        // ...and on the topic, keyed by the message id, with the dedup and type headers.
        ConsumerRecord<String, String> record = consumeRecordWithKey(event.getAggregateId().toString());
        assertThat(record.value()).isEqualTo(event.getPayload());
        assertThat(header(record, OutboxRelay.EVENT_ID_HEADER)).isEqualTo(event.getId().toString());
        assertThat(header(record, OutboxRelay.EVENT_TYPE_HEADER)).isEqualTo("AuthMessageReceived");

        // Nothing left: a second run publishes nothing, so the event isn't sent twice.
        assertThat(relay.publishPending()).isZero();
    }

    @Test
    void cleanupDeletesOnlyEventsSentBeforeTheRetentionPeriod() {
        // Retention is 7 days by default. Times are relative to now so that rows left by
        // earlier runs (sent at real times) don't confuse the result.
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        OutboxEvent sentLongAgo = saveEvent(now.minus(Duration.ofDays(9)), now.minus(Duration.ofDays(8)));
        OutboxEvent sentRecently = saveEvent(now.minus(Duration.ofDays(2)), now.minus(Duration.ofDays(1)));
        OutboxEvent neverSent = saveEvent(now.minus(Duration.ofDays(30)), null);
        try {
            OutboxCleanup cleanup = new OutboxCleanup(repository, transactionTemplate, properties,
                    Clock.fixed(now, ZoneOffset.UTC));

            // At least ours; rows from earlier runs older than 7 days may go too.
            assertThat(cleanup.deleteExpired()).isPositive();

            assertThat(repository.existsById(sentLongAgo.getId())).isFalse();   // past retention
            assertThat(repository.existsById(sentRecently.getId())).isTrue();   // within retention
            assertThat(repository.existsById(neverSent.getId())).isTrue();      // unsent: never deleted
        } finally {
            // Don't leave test rows in the reused database (the unsent one would get published).
            repository.deleteAllById(List.of(sentRecently.getId(), neverSent.getId()));
        }
    }

    /** Saves an event created at {@code createdAt}, marked sent at {@code sentAt} unless null. */
    private OutboxEvent saveEvent(Instant createdAt, Instant sentAt) {
        OutboxEvent event = new OutboxEvent("CleanupTest", 1L, "CleanupTestEvent",
                properties.topic(), "{}", createdAt);
        if (sentAt != null) {
            event.markSent(sentAt);
        }
        return repository.save(event);
    }

    private OutboxEvent newestEvent() {
        return transactionTemplate.execute(status -> entityManager
                .createQuery("select e from OutboxEvent e where e.id = (select max(x.id) from OutboxEvent x)",
                        OutboxEvent.class)
                .getSingleResult());
    }

    /** Runs the relay until a run publishes nothing (there may be a backlog from earlier runs). */
    private void drainOutbox() {
        for (int run = 0; run < 1_000; run++) {
            if (relay.publishPending() == 0) {
                return;
            }
        }
        fail("Outbox did not drain");
    }

    private ConsumerRecord<String, String> consumeRecordWithKey(String key) {
        Properties overrides = new Properties();
        // A fresh group has no saved position; "earliest" reads the topic from the start.
        overrides.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        try (Consumer<String, String> consumer = consumerFactory.createConsumer(
                "outbox-test-" + UUID.randomUUID(), null, null, overrides)) {
            consumer.subscribe(List.of(properties.topic()));
            Instant deadline = Instant.now().plusSeconds(30);
            while (Instant.now().isBefore(deadline)) {
                for (ConsumerRecord<String, String> record : consumer.poll(Duration.ofMillis(500))) {
                    if (key.equals(record.key())) {
                        return record;
                    }
                }
            }
        }
        return fail("No record with key " + key + " on topic " + properties.topic());
    }

    private static String header(ConsumerRecord<String, String> record, String name) {
        Header header = record.headers().lastHeader(name);
        assertThat(header).as("header %s", name).isNotNull();
        return new String(header.value(), StandardCharsets.UTF_8);
    }
}
