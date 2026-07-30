package com.diyansh.chronos.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "chronos")
@Getter
@Setter
public class ChronosProperties {

    private long pollIntervalMs = 2000;
    private long leaseDurationSeconds = 60;
    private boolean partitioningEnabled = false;
    private int workerCount = 1;
    private int workerIndex = 0;
    private int batchClaimSize = 1;

}