package dev.rdac.iso8583.ingest;

import dev.rdac.iso8583.TestcontainersConfiguration;
import dev.rdac.iso8583.outbox.OutboxEvent;
import dev.rdac.iso8583.outbox.OutboxEventRepository;
import dev.rdac.iso8583.parser.Iso8583ParseException;
import dev.rdac.iso8583.persistence.AuthMessage;
import dev.rdac.iso8583.persistence.AuthMessageRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Full stack below the controller: parser → mapper → repository → Flyway-created tables in a
 * real Oracle (Testcontainers).
 *
 * <p>Deliberately NOT {@code @Transactional}: a test-managed transaction would wrap the
 * service's transaction and roll everything back, so the commit itself would never be tested.
 * Rows are read back in a separate transaction instead.
 *
 * <p>With Testcontainers reuse on, rows from earlier runs stay in the database, so each test
 * only looks at what it created (the highest id, or the change in row count).
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class MessageIngestServiceIntegrationTest {

    // MTI 0220 with fields 2 (PAN 4111111111111111), 3, 4, 11 and 39.
    private static final String SAMPLE =
            "0220702000000200000016411111111111111100000000000001000000012300";

    private static final Instant FIXED_NOW = Instant.parse("2026-12-17T10:15:30.123456Z");

    // Replaces the ClockConfig bean for this test class, so received_at is predictable.
    @TestBean
    Clock clock;

    static Clock clock() {
        return Clock.fixed(FIXED_NOW, ZoneOffset.UTC);
    }

    @Autowired
    MessageIngestService ingestService;

    @Autowired
    AuthMessageRepository repository;

    @Autowired
    OutboxEventRepository outboxRepository;

    @Autowired
    EntityManager entityManager;

    @Autowired
    TransactionTemplate transactionTemplate;

    @Test
    void storesMessageWithMaskedPan() {
        long before = repository.count();

        AuthMessageReceived returned = ingestService.ingest(SAMPLE);

        assertThat(repository.count()).isEqualTo(before + 1);

        // What the caller gets back is the stored view: masked, and with the new row's id.
        assertThat(returned.fields()).containsEntry(2, "411111******1111");
        assertThat(returned.fields().values()).doesNotContain("4111111111111111");

        // Read in a new transaction: fields is LAZY, so touching it outside one would throw
        // LazyInitializationException. getFields() copies, which forces the load here.
        StoredMessage stored = transactionTemplate.execute(status -> {
            Long newestId = entityManager
                    .createQuery("select max(m.id) from AuthMessage m", Long.class)
                    .getSingleResult();
            assertThat(returned.messageId()).isEqualTo(newestId);
            AuthMessage message = repository.findById(newestId).orElseThrow();
            return new StoredMessage(message.getMti(), message.getReceivedAt(), message.getFields());
        });

        assertThat(stored.mti()).isEqualTo("0220");
        assertThat(stored.receivedAt()).isEqualTo(FIXED_NOW);
        assertThat(stored.fields())
                .hasSize(5)
                .containsEntry(2, "411111******1111")
                .containsEntry(3, "000000")
                .containsEntry(39, "00")
                .containsKeys(4, 11);
        assertThat(stored.fields().values()).doesNotContain("4111111111111111");
    }

    @Test
    void recordsOutboxEventForTheStoredMessage() {
        ingestService.ingest(SAMPLE);

        // The event whose aggregate_id is the message just stored. Not checking sent_at: the
        // scheduled relay runs in this context too and may already have published it.
        OutboxEvent event = transactionTemplate.execute(status -> {
            Long messageId = entityManager
                    .createQuery("select max(m.id) from AuthMessage m", Long.class)
                    .getSingleResult();
            return entityManager
                    .createQuery("select e from OutboxEvent e where e.aggregateId = :id", OutboxEvent.class)
                    .setParameter("id", messageId)
                    .getSingleResult();   // exactly one event per message, or this throws
        });

        assertThat(event.getAggregateType()).isEqualTo("AuthMessage");
        assertThat(event.getEventType()).isEqualTo("AuthMessageReceived");
        assertThat(event.getTopic()).isEqualTo("auth-messages");
        assertThat(event.getCreatedAt()).isEqualTo(FIXED_NOW);
        // The whole payload: field order is fixed (record components, then a TreeMap), so an
        // exact comparison also pins down the event contract consumers rely on.
        assertThat(event.getPayload()).isEqualTo(
                "{\"messageId\":" + event.getAggregateId()
                        + ",\"mti\":\"0220\",\"receivedAt\":\"2026-12-17T10:15:30.123456Z\""
                        + ",\"fields\":{\"2\":\"411111******1111\",\"3\":\"000000\",\"4\":\"000000010000\""
                        + ",\"11\":\"000123\",\"39\":\"00\"}}");
        assertThat(event.getPayload()).doesNotContain("4111111111111111");
    }

    @Test
    void malformedMessageStoresNothing() {
        long messagesBefore = repository.count();
        long eventsBefore = outboxRepository.count();

        assertThatThrownBy(() -> ingestService.ingest("garbage"))
                .isInstanceOf(Iso8583ParseException.class);

        assertThat(repository.count()).isEqualTo(messagesBefore);
        assertThat(outboxRepository.count()).isEqualTo(eventsBefore);
    }

    private record StoredMessage(String mti, Instant receivedAt, Map<Integer, String> fields) { }
}
