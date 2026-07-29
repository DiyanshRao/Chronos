package com.diyansh.chronos.store;

import com.diyansh.chronos.domain.ExecutionLog;

import java.util.List;

public interface ExecutionLogStore {

    ExecutionLog save(ExecutionLog log);

    List<ExecutionLog> findByJobId(Long jobId);
}