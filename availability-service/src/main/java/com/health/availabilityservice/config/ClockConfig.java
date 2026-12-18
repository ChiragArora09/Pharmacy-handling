package com.health.availabilityservice.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

// "Now" for every rule in this service. A test can fix it. Opening hours are worked out per pharmacy time zone,
// so this clock only has to tell the real moment.
@Configuration
public class ClockConfig {

    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
