package com.diyansh.chronos.store;

import com.diyansh.chronos.domain.Job;
import com.diyansh.chronos.domain.JobStatus;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface JobStore {

    Job save(Job job);

    Optional<Job> findById(Long id);

    List<Job> findAll();

    List<Job> findByStatus(JobStatus status);

    /** Due, unclaimed jobs, highest priority and earliest schedule first, capped at limit. */
    List<Job> findDueUnclaimed(Instant now, int limit);

    /** Same, restricted to this worker's partition (id % workerCount == workerIndex). */
    List<Job> findDueUnclaimedInPartition(Instant now, int workerCount, int workerIndex, int limit);
}