package com.ebookstore.config;

import java.time.Clock;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(AppProperties.class)
public class AppConfig {

    /** Injectable clock so time-based rules (48 hour cancellation, delivery dates) are testable. */
    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
