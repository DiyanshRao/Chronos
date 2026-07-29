package com.diyansh.chronos.api.dto;

import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;
import java.util.List;

public record CreateJobRequest(

        @NotBlank String name,

        @NotBlank String jobType,

        @NotBlank String payload, // raw JSON string, handler-specific

        @NotNull @Future Instant scheduledTime,

        String recurrence, // cron expression, null = one-time

        @Min(0) int priority,

        @Min(1) int maxAttempts,

        List<String> subscribers
) {
    public boolean isRecurring() {
        return recurrence != null && !recurrence.isBlank();
    }
}