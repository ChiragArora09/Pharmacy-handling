package com.chirag.refillschedulerservice.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

// Switches on @Scheduled jobs. Kept in its own class so a test that loads only the web layer starts no job.
@Configuration
@EnableScheduling
public class SchedulingConfig {
}
