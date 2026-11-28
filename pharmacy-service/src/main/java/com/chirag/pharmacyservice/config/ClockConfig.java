package com.chirag.pharmacyservice.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.ZoneId;

// "Now" and "today" for every rule in this service are India time. Services ask this Clock,
// so the tests can fix the time.
@Configuration
public class ClockConfig {

    public static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");

    @Bean
    public Clock clock() {
        return Clock.system(INDIA);
    }
}
