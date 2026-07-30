package com.diyansh.chronos.store.jpa;

import com.diyansh.chronos.domain.Job;
import com.diyansh.chronos.domain.JobStatus;
import com.diyansh.chronos.repository.JobRepository;
import com.diyansh.chronos.store.JobStore;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public class JpaJobStore implements JobStore {

    private final JobRepository repository;

    public JpaJobStore(JobRepository repository) {
        this.repository = repository;
    }

    @Override
    public Job save(Job job) {
        // saveAndFlush so an optimistic-lock conflict (e.g. a concurrent cancel) throws here,
        // at the call site, rather than being deferred to a later flush/commit the caller
        // can no longer attribute to this specific write - same reasoning as
        // JpaJobClaimStore.tryInsert.
        return repository.saveAndFlush(job);
    }

    @Override
    public Optional<Job> findById(Long id) {
        return repository.findById(id);
    }

    @Override
    public List<Job> findAll() {
        return repository.findAll();
    }

    @Override
    public List<Job> findByStatus(JobStatus status) {
        return repository.findByStatus(status);
    }

    @Override
    public List<Job> findDueUnclaimed(Instant now, int limit) {
        return repository.findDueUnclaimed(JobStatus.SCHEDULED, now, PageRequest.of(0, limit));
    }

    @Override
    public List<Job> findDueUnclaimedInPartition(Instant now, int workerCount, int workerIndex, int limit) {
        return repository.findDueUnclaimedInPartition(JobStatus.SCHEDULED, now, workerCount, workerIndex, PageRequest.of(0, limit));
    }
}