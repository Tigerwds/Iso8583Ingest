package dev.rdac.iso8583.outbox;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Settings under {@code app.outbox.*}. Override in application.yaml or with environment
 * variables, e.g. {@code APP_OUTBOX_TOPIC=auth-messages-test}.
 *
 * @param topic Kafka topic the outbox events are published to
 */
@ConfigurationProperties("app.outbox")
public record OutboxProperties(@DefaultValue("auth-messages") String topic) {
}
