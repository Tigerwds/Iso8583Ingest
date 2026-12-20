package dev.rdac.iso8583.outbox;

import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Limit;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Relay behaviour that is hard to provoke against a real broker: a send that fails.
 * Plain unit test: mocks for the repository and Kafka, no Spring context, no Docker.
 */
class OutboxRelayTest {

    private static final Instant NOW = Instant.parse("2026-12-20T09:00:00Z");

    private OutboxEventRepository repository;
    private KafkaTemplate<String, String> kafkaTemplate;
    private OutboxRelay relay;

    private OutboxEvent first;
    private OutboxEvent second;
    private OutboxEvent third;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        repository = mock(OutboxEventRepository.class);
        kafkaTemplate = mock(KafkaTemplate.class);

        // A real TransactionTemplate over a mock transaction manager: the callbacks run,
        // and there is no database behind them.
        TransactionTemplate transactionTemplate = new TransactionTemplate(mock(PlatformTransactionManager.class));
        OutboxProperties properties = new OutboxProperties("auth-messages", 3,
                new OutboxProperties.Relay(true, Duration.ofSeconds(1), 100, Duration.ofSeconds(1)),
                new OutboxProperties.Cleanup(false, Duration.ofDays(7), Duration.ofHours(1)));

        relay = new OutboxRelay(repository, kafkaTemplate, transactionTemplate, properties,
                Clock.fixed(NOW, ZoneOffset.UTC));

        first = event(1L);
        second = event(2L);
        third = event(3L);
        when(repository.findBySentAtIsNullOrderByIdAsc(any(Limit.class))).thenReturn(List.of(first, second, third));
        when(repository.findById(1L)).thenReturn(Optional.of(first));
        when(repository.findById(2L)).thenReturn(Optional.of(second));
        when(repository.findById(3L)).thenReturn(Optional.of(third));
    }

    @Test
    void publishesAllAndMarksThemSent() {
        when(kafkaTemplate.send(any(ProducerRecord.class))).thenReturn(acked());

        assertThat(relay.publishPending()).isEqualTo(3);

        assertThat(first.getSentAt()).isEqualTo(NOW);
        assertThat(second.getSentAt()).isEqualTo(NOW);
        assertThat(third.getSentAt()).isEqualTo(NOW);
    }

    @Test
    void stopsAtTheFirstFailedSendSoLaterEventsDontOvertakeIt() {
        when(kafkaTemplate.send(any(ProducerRecord.class)))
                .thenReturn(acked())          // event 1
                .thenReturn(failed());        // event 2: broker error

        assertThat(relay.publishPending()).isEqualTo(1);

        assertThat(first.isSent()).isTrue();
        assertThat(second.isSent()).isFalse();   // retried on the next run
        assertThat(third.isSent()).isFalse();
        verify(kafkaTemplate, times(2)).send(any(ProducerRecord.class));   // event 3 never sent
    }

    @Test
    void sendsNothingWhenTheOutboxIsEmpty() {
        when(repository.findBySentAtIsNullOrderByIdAsc(any(Limit.class))).thenReturn(List.of());

        assertThat(relay.publishPending()).isZero();

        verify(kafkaTemplate, times(0)).send(any(ProducerRecord.class));
    }

    private static OutboxEvent event(long id) {
        OutboxEvent event = new OutboxEvent("AuthMessage", 100L + id, "AuthMessageReceived",
                "auth-messages", "{\"messageId\":" + (100 + id) + "}", NOW);
        // The id is normally assigned by Hibernate from the sequence.
        ReflectionTestUtils.setField(event, "id", id);
        return event;
    }

    private static CompletableFuture<SendResult<String, String>> acked() {
        return CompletableFuture.completedFuture(null);
    }

    private static CompletableFuture<SendResult<String, String>> failed() {
        return CompletableFuture.failedFuture(new IllegalStateException("broker unavailable"));
    }
}
