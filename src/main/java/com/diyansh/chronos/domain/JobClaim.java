package com.diyansh.chronos.domain;

import jakarta.persistence.*;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;

import java.time.Instant;

/**
 * Exists only while a job is being processed. The primary key is job_id itself
 * (not a surrogate id) - that's what makes claiming atomic: two workers inserting
 * the same job_id can never both succeed.
 */
@Entity
@Table(name = "job_claims", indexes = {
        @Index(name = "idx_lease", columnList = "lease_expires_at")
})
@Getter
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
@ToString
public class JobClaim {

    @Id
    @Column(name = "job_id")
    @EqualsAndHashCode.Include
    private Long jobId;

    @Column(name = "worker_id", nullable = false, updatable = false)
    private String workerId;

    @Column(name = "claimed_at", nullable = false, updatable = false)
    private Instant claimedAt;

    @Column(name = "lease_expires_at", nullable = false, updatable = false)
    private Instant leaseExpiresAt;

    protected JobClaim() {}

    public JobClaim(Long jobId, String workerId, Instant claimedAt, Instant leaseExpiresAt) {
        this.jobId = jobId;
        this.workerId = workerId;
        this.claimedAt = claimedAt;
        this.leaseExpiresAt = leaseExpiresAt;
    }
}