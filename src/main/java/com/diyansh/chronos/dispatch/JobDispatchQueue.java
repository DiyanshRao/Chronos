package com.diyansh.chronos.dispatch;

import com.diyansh.chronos.domain.Job;

import java.time.Duration;
import java.util.Optional;

public interface JobDispatchQueue {

    /**
     * Attempts to claim one due job for this worker. Returns empty if nothing
     * is due, or if every due job is already claimed by another worker.
     */
    Optional<Job> claimNext(String workerId, Duration leaseDuration);

    /** Releases a claim once execution finishes, success or failure. */
    void release(Long jobId);
}