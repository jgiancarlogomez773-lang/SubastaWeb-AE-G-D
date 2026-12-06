package com.subastaweb.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Activa las tareas programadas. Se puede apagar con app.closing.scheduling-enabled=false. */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "app.closing.scheduling-enabled", havingValue = "true", matchIfMissing = true)
public class SchedulingConfig {
}
