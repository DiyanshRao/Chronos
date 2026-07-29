package com.diyansh.chronos.store.jpa;

import com.diyansh.chronos.domain.ExecutionLog;
import com.diyansh.chronos.repository.ExecutionLogRepository;
import com.diyansh.chronos.store.ExecutionLogStore;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public class JpaExecutionLogStore implements ExecutionLogStore {

    private final ExecutionLogRepository repository;

    public JpaExecutionLogStore(ExecutionLogRepository repository) {
        this.repository = repository;
    }

    @Override
    public ExecutionLog save(ExecutionLog log) {
        return repository.save(log);
    }

    @Override
    public List<ExecutionLog> findByJobId(Long jobId) {
        return repository.findByJobIdOrderByStartedAtDesc(jobId);
    }
}