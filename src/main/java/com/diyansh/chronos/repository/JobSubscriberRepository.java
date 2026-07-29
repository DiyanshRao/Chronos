package com.diyansh.chronos.repository;

import com.diyansh.chronos.domain.JobSubscriber;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface JobSubscriberRepository extends JpaRepository<JobSubscriber, Long> {
    List<JobSubscriber> findByJobId(Long jobId);
}