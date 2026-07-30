package com.diyansh.chronos.service;

import com.diyansh.chronos.api.dto.JobResponse;
import com.diyansh.chronos.domain.ExecutionLog;
import com.diyansh.chronos.domain.Job;
import com.diyansh.chronos.domain.JobStatus;
import com.diyansh.chronos.domain.JobSubscriber;
import com.diyansh.chronos.store.ExecutionLogStore;
import com.diyansh.chronos.store.JobStore;
import com.diyansh.chronos.store.JobSubscriberStore;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Register / get / list - used by both JobController (REST) and JobViewController
 * (Thymeleaf), so business logic lives in exactly one place.
 */
@Service
public class JobRegistryService {

    private final JobStore jobStore;
    private final JobSubscriberStore subscriberStore;
    private final CronExpressionService cronExpressionService;
    private final ExecutionLogStore executionLogStore;

    public JobRegistryService(JobStore jobStore,
                              JobSubscriberStore subscriberStore,
                              CronExpressionService cronExpressionService, ExecutionLogStore executionLogStore) {
        this.jobStore = jobStore;
        this.subscriberStore = subscriberStore;
        this.cronExpressionService = cronExpressionService;
        this.executionLogStore = executionLogStore;
    }

    public Job registerOneTime(String name, String jobType, String payload,
                               Instant scheduledTime, int priority, int maxAttempts) {
        Job job = Job.oneTime(name, jobType, payload, scheduledTime, priority, maxAttempts);
        return jobStore.save(job);
    }

    public Job registerRecurring(String name, String jobType, String payload,
                                 Instant firstRun, String cronExpression,
                                 int priority, int maxAttempts) {
        cronExpressionService.validate(cronExpression); // fail fast on a bad expression
        Job job = Job.recurring(name, jobType, payload, firstRun, cronExpression, priority, maxAttempts);
        return jobStore.save(job);
    }

    public void addSubscribers(Long jobId, List<String> recipients) {
        recipients.forEach(recipient -> subscriberStore.save(new JobSubscriber(jobId, recipient)));
    }

    public Optional<Job> getJob(Long id) {
        return jobStore.findById(id);
    }

    public List<Job> listJobs() {
        return jobStore.findAll();
    }

    public Optional<JobResponse> getJobResponse(Long id) {
        return jobStore.findById(id)
                .map(job -> JobResponse.from(job, latestRunFor(job.getId())));
    }

    public List<JobResponse> listJobResponses() {
        return jobStore.findAll().stream()
                .map(job -> JobResponse.from(job, latestRunFor(job.getId())))
                .toList();
    }

    private ExecutionLog latestRunFor(Long jobId) {
        List<ExecutionLog> history = executionLogStore.findByJobId(jobId);
        return history.isEmpty() ? null : history.get(0); // already ordered by startedAt DESC
    }

    public enum CancelOutcome { CANCELLED, NOT_FOUND, NOT_CANCELLABLE }

    public CancelOutcome cancel(Long id) {
        Optional<Job> maybeJob = jobStore.findById(id);
        if (maybeJob.isEmpty()) {
            return CancelOutcome.NOT_FOUND;
        }

        Job job = maybeJob.get();
        if (job.getStatus() != JobStatus.SCHEDULED) {
            return CancelOutcome.NOT_CANCELLABLE;
        }

        job.markStatus(JobStatus.CANCELLED);
        try {
            jobStore.save(job);
            return CancelOutcome.CANCELLED;
        } catch (ObjectOptimisticLockingFailureException e) {
            // Lost the race to a worker that just finished this exact job - by the time
            // our write would have landed, the job is no longer SCHEDULED.
            return CancelOutcome.NOT_CANCELLABLE;
        }
    }
}