package dev.rdac.iso8583.ingest;

import dev.rdac.iso8583.parser.Iso8583Message;
import dev.rdac.iso8583.parser.Iso8583Parser;
import dev.rdac.iso8583.persistence.AuthMessageMapper;
import dev.rdac.iso8583.persistence.AuthMessageRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;

/**
 * Use case: take a raw ISO 8583 message, parse it, and record it.
 *
 * <p>The controller deals with HTTP; this class owns the business steps and the
 * transaction boundary. Publishing to Kafka will be added here later.
 */
@Service
public class MessageIngestService {

    private final AuthMessageRepository repository;
    private final Clock clock;

    // Single constructor, so Spring injects it without @Autowired.
    public MessageIngestService(AuthMessageRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    /**
     * Parses and stores the message.
     *
     * <p>Parsing happens first, so malformed input throws {@code Iso8583ParseException}
     * before anything touches the database. The {@code auth_message} row and its
     * {@code auth_message_field} rows are saved in one transaction: all or nothing.
     *
     * @return the parsed message (unmasked; masking applies only to what is stored)
     */
    @Transactional
    public Iso8583Message ingest(String raw) {
        Iso8583Message parsed = Iso8583Parser.parse(raw);
        repository.save(AuthMessageMapper.toEntity(parsed, Instant.now(clock)));
        return parsed;
    }
}
