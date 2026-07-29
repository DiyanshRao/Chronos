package com.diyansh.chronos.store;


import com.diyansh.chronos.domain.JobClaim;

import java.time.Instant;

public interface JobClaimStore {

    /**
     * Attempts to atomically claim a job by inserting a JobClaim row.
     * Returns true if this call won the claim, false if another worker
     * already holds it. The atomicity mechanism is implementation-specific -
     * a relational store uses a primary-key/unique-constraint violation;
     * a document store would need an equivalent atomic op (e.g. an upsert
     * with a uniqueness guarantee) - callers must not assume which.
     */
    boolean tryInsert(JobClaim claim);

    /** Releases a claim once execution finishes, success or failure. */
    void release(Long jobId);

    /** Deletes claims whose lease has expired - i.e. a worker that crashed mid-execution. */
    int deleteExpired(Instant now);
}
