package com.diyansh.chronos.dispatch;

import com.diyansh.chronos.domain.Job;

import java.time.Duration;
import java.util.List;

public interface JobDispatchQueue {

    /**
     * Attempts to claim up to `batchSize` due jobs for this worker in one poll tick.
     * Returns an empty list if nothing is due, or if every due job is already
     * claimed by another worker. May return fewer than `batchSize` jobs if fewer
     * are available or if some were lost to a race with another worker.
     */
    List<Job> claimNext(String workerId, Duration leaseDuration, int batchSize);

    /** Releases a claim once execution finishes, success or failure. */
    void release(Long jobId);
}