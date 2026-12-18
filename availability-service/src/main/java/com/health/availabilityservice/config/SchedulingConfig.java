package com.health.availabilityservice.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

// Turns on @Scheduled (the check that the index is complete).
@Configuration
@EnableScheduling
public class SchedulingConfig {
}
