package com.diyansh.chronos.repository;

import com.diyansh.chronos.domain.Job;
import com.diyansh.chronos.domain.JobStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface JobRepository extends JpaRepository<Job, Long> {

    @Query("""
            SELECT j FROM Job j
            WHERE j.status = :status
              AND j.scheduledTime <= :now
              AND j.id NOT IN (SELECT c.jobId FROM JobClaim c)
            ORDER BY j.priority DESC, j.scheduledTime ASC
            """)
    List<Job> findDueUnclaimed(@Param("status") JobStatus status,
                               @Param("now") Instant now,
                               Pageable pageable);

    @Query("""
            SELECT j FROM Job j
            WHERE j.status = :status
              AND j.scheduledTime <= :now
              AND j.id NOT IN (SELECT c.jobId FROM JobClaim c)
              AND MOD(j.id, :workerCount) = :workerIndex
            ORDER BY j.priority DESC, j.scheduledTime ASC
            """)
    List<Job> findDueUnclaimedInPartition(@Param("status") JobStatus status,
                                          @Param("now") Instant now,
                                          @Param("workerCount") int workerCount,
                                          @Param("workerIndex") int workerIndex,
                                          Pageable pageable);

    List<Job> findByStatus(JobStatus status);
}