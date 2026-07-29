package com.diyansh.chronos.repository;

import com.diyansh.chronos.domain.ExecutionLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ExecutionLogRepository extends JpaRepository<ExecutionLog, Long> {
    List<ExecutionLog> findByJobIdOrderByStartedAtDesc(Long jobId);
}