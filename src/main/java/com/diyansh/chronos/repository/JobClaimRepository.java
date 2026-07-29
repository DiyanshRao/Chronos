package com.diyansh.chronos.repository;

import com.diyansh.chronos.domain.JobClaim;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

public interface JobClaimRepository extends JpaRepository<JobClaim, Long> {

    /**
     * Removes claims whose lease has expired - i.e. a worker that crashed or
     * hung mid-execution. Must run before the claim query on every poll tick,
     * so a dead worker's job never stays stuck for longer than one extra lease window.
     */
    @Modifying
    @Transactional
    @Query("DELETE FROM JobClaim c WHERE c.leaseExpiresAt < :now")
    int deleteExpired(@Param("now") Instant now);

    @Modifying
    @Transactional
    void deleteByJobId(Long jobId);
}