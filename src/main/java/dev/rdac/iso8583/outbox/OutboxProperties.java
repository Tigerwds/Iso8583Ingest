package dev.rdac.iso8583.outbox;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

/**
 * Settings under {@code app.outbox.*}. Override in application.yaml or with environment
 * variables, e.g. {@code APP_OUTBOX_TOPIC=auth-messages-test}.
 *
 * @param topic        Kafka topic the outbox events are published to
 * @param partitions   partitions to create the topic with (only used if it doesn't exist yet)
 * @param relay        settings for the background publisher
 * @param cleanup      settings for deleting published events
 */
@ConfigurationProperties("app.outbox")
public record OutboxProperties(
        @DefaultValue("auth-messages") String topic,
        @DefaultValue("3") int partitions,
        @DefaultValue Relay relay,
        @DefaultValue Cleanup cleanup) {

    /**
     * @param enabled      false turns the relay off (events then stay unsent in the table)
     * @param pollInterval pause between the end of one run and the start of the next
     * @param batchSize    most events sent per run
     * @param sendTimeout  how long to wait for Kafka to acknowledge one event
     */
    public record Relay(
            @DefaultValue("true") boolean enabled,
            @DefaultValue("1s") Duration pollInterval,
            @DefaultValue("100") int batchSize,
            @DefaultValue("10s") Duration sendTimeout) {
    }

    /**
     * @param enabled   false turns cleanup off (sent events are then kept forever)
     * @param retention how long a sent event is kept before it is deleted
     * @param interval  pause between the end of one cleanup run and the start of the next
     */
    public record Cleanup(
            @DefaultValue("true") boolean enabled,
            @DefaultValue("7d") Duration retention,
            @DefaultValue("1h") Duration interval) {
    }
}
