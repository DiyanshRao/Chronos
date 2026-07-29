package com.diyansh.chronos.service;

import com.diyansh.chronos.domain.Job;
import com.diyansh.chronos.domain.JobSubscriber;
import com.diyansh.chronos.store.JobStore;
import com.diyansh.chronos.store.JobSubscriberStore;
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

    public JobRegistryService(JobStore jobStore,
                              JobSubscriberStore subscriberStore,
                              CronExpressionService cronExpressionService) {
        this.jobStore = jobStore;
        this.subscriberStore = subscriberStore;
        this.cronExpressionService = cronExpressionService;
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
}