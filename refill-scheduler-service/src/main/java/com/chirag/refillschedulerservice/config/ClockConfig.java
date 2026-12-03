package com.chirag.refillschedulerservice.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.ZoneId;

// "Today" for the scan is today in India. A test can replace the Clock to fix the date.
@Configuration
public class ClockConfig {

    public static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");

    @Bean
    public Clock clock() {
        return Clock.system(INDIA);
    }
}
