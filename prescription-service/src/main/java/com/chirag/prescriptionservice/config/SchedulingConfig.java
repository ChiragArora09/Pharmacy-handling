package com.chirag.prescriptionservice.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

// Switches on @Scheduled jobs. Kept in its own class so a test that loads only the web layer
// does not start any job.
@Configuration
@EnableScheduling
public class SchedulingConfig {
}
