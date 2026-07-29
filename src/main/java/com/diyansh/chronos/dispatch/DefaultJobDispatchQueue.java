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
import java.util.List;
import java.util.Optional;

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
    public Optional<Job> claimNext(String workerId, Duration leaseDuration) {
        Instant now = Instant.now();

        int reclaimed = claimStore.deleteExpired(now);
        if (reclaimed > 0) {
            log.info("Reclaimed {} expired claim(s)", reclaimed);
        }

        List<Job> candidates = properties.isPartitioningEnabled()
                ? jobStore.findDueUnclaimedInPartition(now, properties.getWorkerCount(), properties.getWorkerIndex(), 1)
                : jobStore.findDueUnclaimed(now, 1);

        if (candidates.isEmpty()) {
            return Optional.empty();
        }

        Job job = candidates.get(0);
        JobClaim claim = new JobClaim(job.getId(), workerId, now, now.plus(leaseDuration));

        if (!claimStore.tryInsert(claim)) {
            return Optional.empty();
        }

        return Optional.of(job);
    }

    @Override
    public void release(Long jobId) {
        claimStore.release(jobId);
    }
}