package dev.rdac.iso8583.outbox;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;

/**
 * Deletes outbox events that were published more than {@code app.outbox.cleanup.retention} ago.
 *
 * <p>Without it the table only grows: every ingested message adds a row, and the relay only
 * sets {@code sent_at}. Sent rows are kept for a while rather than deleted straight away, so
 * they can be checked or republished by hand when investigating a consumer problem.
 *
 * <p>Unsent rows are never deleted, however old: they still have to reach Kafka.
 *
 * <p>Runs on the same scheduler thread as the relay (one thread by default), so the two never
 * run at the same time. A run is one short delete, so it doesn't hold the relay up noticeably.
 */
@Component
@ConditionalOnBooleanProperty(name = "app.outbox.cleanup.enabled", matchIfMissing = true)
public class OutboxCleanup {

    private static final Logger log = LoggerFactory.getLogger(OutboxCleanup.class);

    private final OutboxEventRepository repository;
    private final TransactionTemplate transactionTemplate;
    private final OutboxProperties.Cleanup settings;
    private final Clock clock;

    public OutboxCleanup(OutboxEventRepository repository, TransactionTemplate transactionTemplate,
                         OutboxProperties properties, Clock clock) {
        this.repository = repository;
        this.transactionTemplate = transactionTemplate;
        this.settings = properties.cleanup();
        this.clock = clock;
    }

    /**
     * One run: delete events sent before now minus the retention period.
     *
     * @return how many events were deleted (for tests and logging)
     */
    @Scheduled(fixedDelayString = "${app.outbox.cleanup.interval:1h}")
    public int deleteExpired() {
        Instant cutoff = Instant.now(clock).minus(settings.retention());
        Integer deleted = transactionTemplate.execute(status -> repository.deleteSentBefore(cutoff));
        int count = deleted == null ? 0 : deleted;
        if (count > 0) {
            log.info("Deleted {} outbox events sent before {}", count, cutoff);
        }
        return count;
    }
}
