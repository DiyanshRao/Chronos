package com.diyansh.chronos.domain;
import jakarta.persistence.*;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;

import java.time.Instant;
import java.util.Objects;

@Entity
@Table(name = "jobs", indexes = {
        @Index(name = "idx_due", columnList = "status, scheduled_time, priority")
})
@Getter
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
@ToString
public class Job {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @EqualsAndHashCode.Include
    private Long id;

    @NotBlank
    @Column(nullable = false)
    private String name;

    @NotBlank
    @Column(name = "job_type", nullable = false, updatable = false)
    private String jobType;

    @NotBlank
    @Column(nullable = false, columnDefinition = "CLOB")
    private String payload;

    @Column(name = "scheduled_time", nullable = false)
    private Instant scheduledTime;

    @Column(updatable = false)
    private String recurrence; // cron expression, null = one-time, immutable after creation

    @Min(0)
    @Column(nullable = false)
    private int priority;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private JobStatus status = JobStatus.SCHEDULED;

    @Min(0)
    @Column(nullable = false)
    private int attempts = 0;

    @Min(1)
    @Column(name = "max_attempts", nullable = false, updatable = false)
    private int maxAttempts;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    private long version;

    protected Job() {
        // JPA only
    }

    private Job(String name, String jobType, String payload, Instant scheduledTime,
                String recurrence, int priority, int maxAttempts) {
        this.name = Objects.requireNonNull(name, "name required");
        this.jobType = Objects.requireNonNull(jobType, "jobType required");
        this.payload = Objects.requireNonNull(payload, "payload required");
        this.scheduledTime = Objects.requireNonNull(scheduledTime, "scheduledTime required");
        this.recurrence = recurrence;
        this.priority = priority;
        this.maxAttempts = maxAttempts;
        this.createdAt = Instant.now();
        this.updatedAt = Instant.now();
    }

    public static Job oneTime(String name, String jobType, String payload,
                              Instant scheduledTime, int priority, int maxAttempts) {
        return new Job(name, jobType, payload, scheduledTime, null, priority, maxAttempts);
    }

    public static Job recurring(String name, String jobType, String payload,
                                Instant firstRun, String cronExpression, int priority, int maxAttempts) {
        Objects.requireNonNull(cronExpression, "cronExpression required for a recurring job");
        return new Job(name, jobType, payload, firstRun, cronExpression, priority, maxAttempts);
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public void reschedule(Instant nextRun) {
        this.scheduledTime = Objects.requireNonNull(nextRun);
    }

    public void markStatus(JobStatus status) {
        this.status = Objects.requireNonNull(status);
    }

    public void recordAttempt(int attempts) {
        this.attempts = attempts;
    }

    public boolean isRecurring() {
        return recurrence != null && !recurrence.isBlank();
    }

    public java.time.ZonedDateTime getScheduledTimeLocal() {
        return scheduledTime.atZone(java.time.ZoneId.systemDefault());
    }
}