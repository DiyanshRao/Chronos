package com.diyansh.chronos.handler;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Simulated executor per the assignment brief: takes variable time to complete
 * and fails occasionally. Registered under job_type = GENERIC_MOCK. Real handlers
 * (email, report generation, etc.) would implement JobHandler the same way -
 * this is a real, shipped implementation of the extension point, not a test double.
 */
@Component
public class MockJobHandler implements JobHandler {

    private static final Logger log = LoggerFactory.getLogger(MockJobHandler.class);

    private static final String TYPE = "GENERIC_MOCK";
    private static final double FAILURE_RATE = 0.2; // 20% of attempts fail
    private static final int MIN_DELAY_MS = 200;
    private static final int MAX_DELAY_MS = 2000;

    @Override
    public String getType() {
        return TYPE;
    }

    @Override
    public void execute(Long jobId, String payloadJson) throws Exception {
        int delayMs = ThreadLocalRandom.current().nextInt(MIN_DELAY_MS, MAX_DELAY_MS + 1);
        log.info("Job {} executing, simulated delay {}ms", jobId, delayMs);
        Thread.sleep(delayMs);

        if (ThreadLocalRandom.current().nextDouble() < FAILURE_RATE) {
            throw new RuntimeException("Simulated failure for job " + jobId);
        }

        log.info("Job {} completed successfully", jobId);
    }
}