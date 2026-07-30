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
 *
 * Per-recipient delivery outcome is recorded on JobSubscriber itself so it's
 * queryable after the fact (which recipients succeeded/failed), not just logged
 * to console. Known trade-off: retry is still whole-job, so a retry re-sends to
 * every recipient including already-successful ones, overwriting their recorded
 * status. Per-recipient independent retry would need its own delivery-tracking
 * table separate from job_subscribers; out of scope here.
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
            boolean failed = ThreadLocalRandom.current().nextDouble() < PER_RECIPIENT_FAILURE_RATE;

            subscriber.recordDelivery(failed ? "FAILED" : "SUCCESS");
            subscriberStore.save(subscriber);

            if (failed) {
                failures++;
                log.warn("Job {} simulated send failure to {}", jobId, subscriber.getRecipient());
            } else {
                log.info("Job {} simulated send success to {}", jobId, subscriber.getRecipient());
            }
        }

        if (subscribers.isEmpty()) {
            log.warn("Job {} has no subscribers - nothing to send", jobId);
        } else if (failures > subscribers.size() / 2) {
            throw new RuntimeException("Job " + jobId + ": " + failures + "/" + subscribers.size() + " sends failed");
        }
    }
}