package dev.rdac.iso8583.ingest;

import dev.rdac.iso8583.outbox.OutboxWriter;
import dev.rdac.iso8583.parser.Iso8583Message;
import dev.rdac.iso8583.parser.Iso8583Parser;
import dev.rdac.iso8583.persistence.AuthMessage;
import dev.rdac.iso8583.persistence.AuthMessageMapper;
import dev.rdac.iso8583.persistence.AuthMessageRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;

/**
 * Use case: take a raw ISO 8583 message, parse it, record it, and queue an event about it.
 *
 * <p>The controller deals with HTTP; this class owns the business steps and the
 * transaction boundary.
 */
@Service
public class MessageIngestService {

    private final AuthMessageRepository repository;
    private final OutboxWriter outboxWriter;
    private final Clock clock;

    // Single constructor, so Spring injects it without @Autowired.
    public MessageIngestService(AuthMessageRepository repository, OutboxWriter outboxWriter, Clock clock) {
        this.repository = repository;
        this.outboxWriter = outboxWriter;
        this.clock = clock;
    }

    /**
     * Parses and stores the message, and records an {@link AuthMessageReceived} event in the
     * outbox.
     *
     * <p>Parsing happens first, so malformed input throws {@code Iso8583ParseException}
     * before anything touches the database. The {@code auth_message} row, its
     * {@code auth_message_field} rows and the {@code outbox_event} row are saved in one
     * transaction: all or nothing. Nothing is sent to Kafka here; the relay does that after
     * the commit.
     *
     * @return what was stored: the database id and the fields with the PAN already masked.
     *         The full card number never leaves this method, so callers can't echo it back.
     */
    @Transactional
    public AuthMessageReceived ingest(String raw) {
        Iso8583Message parsed = Iso8583Parser.parse(raw);
        AuthMessage saved = repository.save(AuthMessageMapper.toEntity(parsed, Instant.now(clock)));
        AuthMessageReceived stored = AuthMessageReceived.from(saved);
        outboxWriter.append(AuthMessageReceived.AGGREGATE_TYPE, saved.getId(),
                AuthMessageReceived.EVENT_TYPE, stored);
        return stored;
    }
}
