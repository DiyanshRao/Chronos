package com.diyansh.chronos.dispatch;

import com.diyansh.chronos.config.ChronosProperties;
import com.diyansh.chronos.domain.Job;
import com.diyansh.chronos.domain.JobClaim;
import com.diyansh.chronos.store.JobClaimStore;
import com.diyansh.chronos.store.JobStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Component
public class DefaultJobDispatchQueue implements JobDispatchQueue {

    private static final Logger log = LoggerFactory.getLogger(DefaultJobDispatchQueue.class);

    private final JobStore jobStore;
    private final JobClaimStore claimStore;
    private final ChronosProperties properties;

    public DefaultJobDispatchQueue(JobStore jobStore, JobClaimStore claimStore, ChronosProperties properties) {
        this.jobStore = jobStore;
        this.claimStore = claimStore;
        this.properties = properties;
    }

    @Override
    public List<Job> claimNext(String workerId, Duration leaseDuration, int batchSize) {
        Instant now = Instant.now();

        int reclaimed = claimStore.deleteExpired(now);
        if (reclaimed > 0) {
            log.info("Reclaimed {} expired claim(s)", reclaimed);
        }

        List<Job> candidates = properties.isPartitioningEnabled()
                ? jobStore.findDueUnclaimedInPartition(now, properties.getWorkerCount(), properties.getWorkerIndex(), batchSize)
                : jobStore.findDueUnclaimed(now, batchSize);

        List<Job> claimed = new ArrayList<>();
        for (Job job : candidates) {
            JobClaim claim = new JobClaim(job.getId(), workerId, now, now.plus(leaseDuration));
            if (claimStore.tryInsert(claim)) {
                claimed.add(job);
            }
            // if tryInsert fails, another worker won this specific job - skip it,
            // keep trying the rest of the batch rather than aborting entirely
        }

        return claimed;
    }

    @Override
    public void release(Long jobId) {
        claimStore.release(jobId);
    }
}