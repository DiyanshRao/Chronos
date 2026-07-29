package com.diyansh.chronos.store.jpa;

import com.diyansh.chronos.domain.JobSubscriber;
import com.diyansh.chronos.repository.JobSubscriberRepository;
import com.diyansh.chronos.store.JobSubscriberStore;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public class JpaJobSubscriberStore implements JobSubscriberStore {

    private final JobSubscriberRepository repository;

    public JpaJobSubscriberStore(JobSubscriberRepository repository) {
        this.repository = repository;
    }

    @Override
    public JobSubscriber save(JobSubscriber subscriber) {
        return repository.save(subscriber);
    }

    @Override
    public List<JobSubscriber> findByJobId(Long jobId) {
        return repository.findByJobId(jobId);
    }
}