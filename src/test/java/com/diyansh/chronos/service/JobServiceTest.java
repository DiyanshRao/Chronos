package com.diyansh.chronos.service;

import com.diyansh.chronos.domain.Job;
import com.diyansh.chronos.domain.JobStatus;
import com.diyansh.chronos.store.JobStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.junit.jupiter.api.extension.ExtendWith;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class JobServiceTest {

    @Mock
    private JobStore jobStore;

    @Mock
    private CronExpressionService cronExpressionService;

    private JobService jobService;

    @BeforeEach
    void setUp() {
        jobService = new JobService(jobStore, cronExpressionService);
    }

    @Test
    void onSuccess_oneTimeJob_marksSuccessAndDoesNotReschedule() {
        Job job = Job.oneTime("test", "GENERIC_MOCK", "{}", Instant.now(), 0, 3);

        jobService.onSuccess(job);

        assertThat(job.getStatus()).isEqualTo(JobStatus.SUCCESS);
        verify(jobStore).save(job);
    }

    @Test
    void onSuccess_recurringJob_reschedulesAndResetsAttempts() {
        Instant now = Instant.now();
        Instant next = now.plus(1, ChronoUnit.HOURS);
        Job job = Job.recurring("test", "GENERIC_MOCK", "{}", now, "0 * * * *", 0, 3);
        job.recordAttempt(2); // simulate having retried before finally succeeding

        when(cronExpressionService.nextFireTime(eq("0 * * * *"), any())).thenReturn(next);

        jobService.onSuccess(job);

        assertThat(job.getStatus()).isEqualTo(JobStatus.SCHEDULED);
        assertThat(job.getAttempts()).isZero();
        assertThat(job.getScheduledTime()).isEqualTo(next);
    }

    @Test
    void onFailure_belowMaxAttempts_retriesSameOccurrenceWithBackoff() {
        Instant scheduledOriginally = Instant.now();
        Job job = Job.oneTime("test", "GENERIC_MOCK", "{}", scheduledOriginally, 0, 3);

        jobService.onFailure(job, 1);

        assertThat(job.getStatus()).isEqualTo(JobStatus.SCHEDULED);
        assertThat(job.getAttempts()).isEqualTo(1);
        assertThat(job.getScheduledTime()).isAfter(scheduledOriginally);
    }

    @Test
    void onFailure_oneTimeJob_exhaustedAttempts_marksDead() {
        Job job = Job.oneTime("test", "GENERIC_MOCK", "{}", Instant.now(), 0, 3);

        jobService.onFailure(job, 3); // attemptNo == maxAttempts

        assertThat(job.getStatus()).isEqualTo(JobStatus.DEAD);
    }

    @Test
    void onFailure_recurringJob_exhaustedAttempts_advancesToNextOccurrenceInsteadOfDying() {
        Instant now = Instant.now();
        Instant next = now.plus(1, ChronoUnit.HOURS);
        Job job = Job.recurring("test", "GENERIC_MOCK", "{}", now, "0 * * * *", 0, 3);

        when(cronExpressionService.nextFireTime(eq("0 * * * *"), any())).thenReturn(next);

        jobService.onFailure(job, 3); // exhausted, but recurring

        assertThat(job.getStatus()).isEqualTo(JobStatus.SCHEDULED);
        assertThat(job.getAttempts()).isZero();
        assertThat(job.getScheduledTime()).isEqualTo(next);
    }

    @Test
    void onFailure_backoffIncreasesWithAttemptNumber() {
        Instant baseline = Instant.now();

        Job jobAttempt1 = Job.oneTime("a", "GENERIC_MOCK", "{}", baseline, 0, 5);
        jobService.onFailure(jobAttempt1, 1);
        long delay1 = jobAttempt1.getScheduledTime().getEpochSecond() - baseline.getEpochSecond();

        Job jobAttempt2 = Job.oneTime("b", "GENERIC_MOCK", "{}", baseline, 0, 5);
        jobService.onFailure(jobAttempt2, 2);
        long delay2 = jobAttempt2.getScheduledTime().getEpochSecond() - baseline.getEpochSecond();

        assertThat(delay2).isGreaterThan(delay1);
    }
}