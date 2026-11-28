package com.chirag.prescriptionservice.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.ZoneId;

// "Today" for every rule in this service is today in India. Services ask this Clock for the date
// instead of calling LocalDate.now(), so a test can fix the date.
@Configuration
public class ClockConfig {

    public static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");

    @Bean
    public Clock clock() {
        return Clock.system(INDIA);
    }
}
