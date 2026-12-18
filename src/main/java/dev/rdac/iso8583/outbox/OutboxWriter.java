package dev.rdac.iso8583.outbox;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.time.Instant;

/**
 * Appends events to the outbox table. The only way application code records an event.
 *
 * <p>{@code Propagation.MANDATORY}: this method never starts a transaction of its own and
 * throws {@code IllegalTransactionStateException} if called without one. An outbox row written
 * in its own transaction would no longer commit or roll back with the data it describes, which
 * is the whole point of the pattern, so that mistake fails immediately instead of silently.
 */
@Component
public class OutboxWriter {

    private final OutboxEventRepository repository;
    private final JsonMapper jsonMapper;
    private final OutboxProperties properties;
    private final Clock clock;

    public OutboxWriter(OutboxEventRepository repository, JsonMapper jsonMapper,
                        OutboxProperties properties, Clock clock) {
        this.repository = repository;
        this.jsonMapper = jsonMapper;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * Serializes {@code payload} to JSON and saves it as an unsent outbox event.
     *
     * @param aggregateType what the event is about, e.g. "AuthMessage"
     * @param aggregateId   its id; becomes the Kafka key, so its events stay in order
     * @param eventType     e.g. "AuthMessageReceived"
     * @param payload       any Jackson-serializable object (a record works well)
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public OutboxEvent append(String aggregateType, long aggregateId, String eventType, Object payload) {
        // Jackson 3 exceptions are unchecked, so a serialization failure rolls back the
        // caller's transaction: no message is stored without its event.
        String json = jsonMapper.writeValueAsString(payload);
        OutboxEvent event = new OutboxEvent(aggregateType, aggregateId, eventType,
                properties.topic(), json, Instant.now(clock));
        return repository.save(event);
    }
}
