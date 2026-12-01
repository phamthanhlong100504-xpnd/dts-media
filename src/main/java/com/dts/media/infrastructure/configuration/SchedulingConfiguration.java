package com.dts.media.infrastructure.configuration;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Enables periodic upload session reconciliation without affecting isolated test slices. */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "media.upload.reconciler.enabled", havingValue = "true", matchIfMissing = true)
public class SchedulingConfiguration {
}
