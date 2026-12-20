package dev.rdac.iso8583.outbox;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Outbox wiring: binds {@code app.outbox.*}, turns on {@code @Scheduled} for the relay, and
 * declares the topic.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(OutboxProperties.class)
@EnableScheduling
class OutboxConfig {

    /**
     * Boot's auto-configured KafkaAdmin creates every NewTopic bean at startup if it doesn't
     * exist (an existing topic is left as it is). Relying on the broker's auto-create instead
     * would give whatever defaults the broker has, and production brokers usually disable it.
     * One replica because the local and test brokers are single-node.
     */
    @Bean
    NewTopic outboxTopic(OutboxProperties properties) {
        return TopicBuilder.name(properties.topic())
                .partitions(properties.partitions())
                .replicas(1)
                .build();
    }
}
