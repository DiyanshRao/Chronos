package com.diyansh.chronos.store;

import com.diyansh.chronos.domain.JobSubscriber;

import java.util.List;

public interface JobSubscriberStore {
    JobSubscriber save(JobSubscriber subscriber);
    List<JobSubscriber> findByJobId(Long jobId);
}