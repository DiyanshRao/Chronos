package com.diyansh.chronos.store.jpa;

import com.diyansh.chronos.domain.JobClaim;
import com.diyansh.chronos.repository.JobClaimRepository;
import com.diyansh.chronos.store.JobClaimStore;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Repository;

import java.time.Instant;

@Repository
public class JpaJobClaimStore implements JobClaimStore {

    private final JobClaimRepository repository;

    public JpaJobClaimStore(JobClaimRepository repository) {
        this.repository = repository;
    }

    @Override
    public boolean tryInsert(JobClaim claim) {
        try {
            // saveAndFlush (not save) forces the INSERT to hit the DB immediately,
            // so the primary-key violation surfaces here - not silently deferred
            // to a later flush where the caller could no longer attribute it
            // to this specific claim attempt.
            repository.saveAndFlush(claim);
            return true;
        } catch (DataIntegrityViolationException e) {
            return false; // another worker already holds this job_id
        }
    }

    @Override
    public void release(Long jobId) {
        repository.deleteByJobId(jobId);
    }

    @Override
    public int deleteExpired(Instant now) {
        return repository.deleteExpired(now);
    }
}