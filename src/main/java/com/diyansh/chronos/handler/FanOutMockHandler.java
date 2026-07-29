package com.diyansh.chronos.handler;

import com.diyansh.chronos.domain.JobSubscriber;
import com.diyansh.chronos.store.JobSubscriberStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Demonstrates a fan-out job: one scheduled job, many recipients. The scheduler
 * (dispatch/worker layers) never knows recipients exist - it just triggers this
 * handler once per due occurrence; the fan-out is entirely internal to the handler.
 * Registered under job_type = NEWSLETTER.
 */
@Component
public class FanOutMockHandler implements JobHandler {

    private static final Logger log = LoggerFactory.getLogger(FanOutMockHandler.class);

    private static final String TYPE = "NEWSLETTER";
    private static final double PER_RECIPIENT_FAILURE_RATE = 0.1;

    private final JobSubscriberStore subscriberStore;

    public FanOutMockHandler(JobSubscriberStore subscriberStore) {
        this.subscriberStore = subscriberStore;
    }

    @Override
    public String getType() {
        return TYPE;
    }

    @Override
    public void execute(Long jobId, String payloadJson) throws Exception {
        List<JobSubscriber> subscribers = subscriberStore.findByJobId(jobId);
        log.info("Job {} fanning out to {} subscriber(s)", jobId, subscribers.size());

        int failures = 0;
        for (JobSubscriber subscriber : subscribers) {
            Thread.sleep(ThreadLocalRandom.current().nextInt(50, 300));
            if (ThreadLocalRandom.current().nextDouble() < PER_RECIPIENT_FAILURE_RATE) {
                failures++;
                log.warn("Job {} simulated send failure to {}", jobId, subscriber.getRecipient());
            } else {
                log.info("Job {} simulated send success to {}", jobId, subscriber.getRecipient());
            }
        }

        // Whole-occurrence pass/fail policy: if more than half the sends failed,
        // treat the entire attempt as failed so it's eligible for retry/backoff.
        // Per-recipient independent retry (Option B from the earlier discussion)
        // would need its own delivery-tracking table - out of scope here.
        if (subscribers.isEmpty()) {
            log.warn("Job {} has no subscribers - nothing to send", jobId);
        } else if (failures > subscribers.size() / 2) {
            throw new RuntimeException("Job " + jobId + ": " + failures + "/" + subscribers.size() + " sends failed");
        }
    }
}