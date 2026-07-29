package com.diyansh.chronos.domain;

import jakarta.persistence.*;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;

@Entity
@Table(name = "execution_log", indexes = {
        @Index(name = "idx_job", columnList = "job_id")
})
@Getter
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
@ToString
public class ExecutionLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @EqualsAndHashCode.Include
    private Long id;

    @Column(name = "job_id", nullable = false, updatable = false)
    private Long jobId;

    @Column(name = "attempt_no", nullable = false, updatable = false)
    private int attemptNo;

    @Column(name = "worker_id", nullable = false, updatable = false)
    private String workerId;

    @Column(name = "started_at", nullable = false, updatable = false)
    private Instant startedAt;

    private Instant finishedAt;

    private String outcome; // SUCCESS / FAILED - set on completion, null while in-flight

    @Column(columnDefinition = "CLOB")
    private String errorMessage;

    protected ExecutionLog() {}

    public ExecutionLog(Long jobId, int attemptNo, String workerId, Instant startedAt) {
        this.jobId = jobId;
        this.attemptNo = attemptNo;
        this.workerId = workerId;
        this.startedAt = startedAt;
    }

    public void complete(String outcome, String errorMessage) {
        this.outcome = outcome;
        this.errorMessage = errorMessage;
        this.finishedAt = Instant.now();
    }

    public ZonedDateTime getStartedAtLocal() {
        return startedAt.atZone(ZoneId.systemDefault());
    }

    public ZonedDateTime getFinishedAtLocal() {
        return finishedAt != null ? finishedAt.atZone(ZoneId.systemDefault()) : null;
    }
}