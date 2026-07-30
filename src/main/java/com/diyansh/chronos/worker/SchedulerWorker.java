package com.diyansh.chronos.worker;

import com.diyansh.chronos.config.ChronosProperties;
import com.diyansh.chronos.dispatch.JobDispatchQueue;
import com.diyansh.chronos.domain.ExecutionLog;
import com.diyansh.chronos.domain.Job;
import com.diyansh.chronos.handler.JobHandler;
import com.diyansh.chronos.handler.JobHandlerRegistry;
import com.diyansh.chronos.service.JobService;
import com.diyansh.chronos.store.ExecutionLogStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Component
public class SchedulerWorker {

    private static final Logger log = LoggerFactory.getLogger(SchedulerWorker.class);

    private final JobDispatchQueue dispatchQueue;
    private final JobHandlerRegistry handlerRegistry;
    private final JobService jobService;
    private final ExecutionLogStore executionLogStore;
    private final ChronosProperties properties;
    private final String workerId = UUID.randomUUID().toString();

    public SchedulerWorker(JobDispatchQueue dispatchQueue,
                           JobHandlerRegistry handlerRegistry,
                           JobService jobService,
                           ExecutionLogStore executionLogStore,
                           ChronosProperties properties) {
        this.dispatchQueue = dispatchQueue;
        this.handlerRegistry = handlerRegistry;
        this.jobService = jobService;
        this.executionLogStore = executionLogStore;
        this.properties = properties;
    }

    @Scheduled(fixedDelayString = "${chronos.poll-interval-ms:2000}")
    public void tick() {
        Duration lease = Duration.ofSeconds(properties.getLeaseDurationSeconds());
        List<Job> claimed = dispatchQueue.claimNext(workerId, lease, properties.getBatchClaimSize());
        claimed.forEach(this::executeJob);
    }

    @Transactional
    void executeJob(Job job) {
        int attemptNo = job.getAttempts() + 1;
        ExecutionLog logEntry = new ExecutionLog(job.getId(), attemptNo, workerId, Instant.now());
        executionLogStore.save(logEntry);

        boolean succeeded;
        String errorMessage = null;
        try {
            JobHandler handler = handlerRegistry.get(job.getJobType());
            handler.execute(job.getId(), job.getPayload());
            succeeded = true;
        } catch (Exception e) {
            succeeded = false;
            errorMessage = e.getMessage();
            log.warn("Job {} attempt {} failed: {}", job.getId(), attemptNo, errorMessage);
        }

        logEntry.complete(succeeded ? "SUCCESS" : "FAILED", errorMessage);
        executionLogStore.save(logEntry);

        try {
            if (succeeded) {
                jobService.onSuccess(job);
            } else {
                jobService.onFailure(job, attemptNo);
            }
        } catch (ObjectOptimisticLockingFailureException e) {
            // The job row changed underneath us since we claimed it - almost certainly a
            // cancel that landed mid-execution. Don't let this attempt's outcome overwrite
            // that; the execution_log entry above still records what actually happened.
            log.warn("Job {} was modified concurrently (e.g. cancelled) during this attempt; discarding this outcome", job.getId());
        } finally {
            dispatchQueue.release(job.getId());
        }
    }
}