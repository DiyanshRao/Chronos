package com.diyansh.chronos.service;

import com.diyansh.chronos.domain.Job;
import com.diyansh.chronos.domain.JobStatus;
import com.diyansh.chronos.store.JobStore;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;

/**
 * Owns the state transitions after an execution attempt finishes.
 * The worker calls onSuccess/onFailure; nothing else mutates a job's
 * status/attempts/scheduledTime after creation.
 */
@Service
public class JobService {

    private final JobStore jobStore;
    private final CronExpressionService cronExpressionService;

    public JobService(JobStore jobStore, CronExpressionService cronExpressionService) {
        this.jobStore = jobStore;
        this.cronExpressionService = cronExpressionService;
    }

    public void onSuccess(Job job) {
        if (job.isRecurring()) {
            Instant next = cronExpressionService.nextFireTime(job.getRecurrence(), Instant.now());
            job.reschedule(next);
            job.recordAttempt(0);
            job.markStatus(JobStatus.SCHEDULED);
        } else {
            job.markStatus(JobStatus.SUCCESS);
        }
        jobStore.save(job);
    }

    public void onFailure(Job job, int attemptNo) {
        job.recordAttempt(attemptNo);

        if (attemptNo < job.getMaxAttempts()) {
            // Retry the same occurrence after backoff.
            job.reschedule(Instant.now().plus(backoff(attemptNo)));
            job.markStatus(JobStatus.SCHEDULED);
        } else if (job.isRecurring()) {
            // Give up on this occurrence, but a recurring job must not die permanently -
            // advance to the next scheduled occurrence instead.
            Instant next = cronExpressionService.nextFireTime(job.getRecurrence(), Instant.now());
            job.reschedule(next);
            job.recordAttempt(0);
            job.markStatus(JobStatus.SCHEDULED);
        } else {
            job.markStatus(JobStatus.DEAD);
        }
        jobStore.save(job);
    }

    private Duration backoff(int attemptNo) {
        return switch (attemptNo) {
            case 1 -> Duration.ofSeconds(30);
            case 2 -> Duration.ofMinutes(2);
            default -> Duration.ofMinutes(5);
        };
    }
}