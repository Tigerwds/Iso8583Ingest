package dev.rdac.iso8583.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/**
 * Supplies the application's notion of "now".
 *
 * <p>Code that needs the current time asks for a {@link Clock} instead of calling
 * {@code Instant.now()} directly. Production gets the UTC system clock; tests can supply
 * {@code Clock.fixed(...)} and assert on exact timestamps.
 */
@Configuration(proxyBeanMethods = false)
public class ClockConfig {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}
