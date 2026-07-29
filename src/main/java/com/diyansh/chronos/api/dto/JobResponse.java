package com.diyansh.chronos.api.dto;

import com.diyansh.chronos.domain.Job;
import com.diyansh.chronos.domain.JobStatus;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;

public record JobResponse(
        Long id,
        String name,
        String jobType,
        Instant scheduledTime,
        String recurrence,
        int priority,
        JobStatus status,
        int attempts,
        int maxAttempts
) {
    public static JobResponse from(Job job) {
        return new JobResponse(
                job.getId(),
                job.getName(),
                job.getJobType(),
                job.getScheduledTime(),
                job.getRecurrence(),
                job.getPriority(),
                job.getStatus(),
                job.getAttempts(),
                job.getMaxAttempts()
        );
    }
    public ZonedDateTime scheduledTimeLocal() {
        return scheduledTime.atZone(ZoneId.systemDefault());
    }
}