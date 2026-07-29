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
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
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
        log.info("Poll tick fired");
        Duration lease = Duration.ofSeconds(properties.getLeaseDurationSeconds());
        Optional<Job> claimed = dispatchQueue.claimNext(workerId, lease);
        log.info("Claim result: {}", claimed.map(job -> "claimed job " + job.getId()).orElse("nothing claimed"));
        claimed.ifPresent(this::executeJob);
    }

    @Transactional
    void executeJob(Job job) {
        int attemptNo = job.getAttempts() + 1;
        ExecutionLog logEntry = new ExecutionLog(job.getId(), attemptNo, workerId, Instant.now());
        executionLogStore.save(logEntry);

        try {
            JobHandler handler = handlerRegistry.get(job.getJobType());
            handler.execute(job.getId(), job.getPayload());

            logEntry.complete("SUCCESS", null);
            executionLogStore.save(logEntry);
            jobService.onSuccess(job);

        } catch (Exception e) {
            log.warn("Job {} attempt {} failed: {}", job.getId(), attemptNo, e.getMessage());
            logEntry.complete("FAILED", e.getMessage());
            executionLogStore.save(logEntry);
            jobService.onFailure(job, attemptNo);

        } finally {
            dispatchQueue.release(job.getId());
        }
    }
}