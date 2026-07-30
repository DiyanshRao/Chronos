package com.diyansh.chronos.dispatch;

import com.diyansh.chronos.config.ChronosProperties;
import com.diyansh.chronos.domain.Job;
import com.diyansh.chronos.store.JobClaimStore;
import com.diyansh.chronos.store.JobStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DefaultJobDispatchQueueTest {

    @Mock
    private JobStore jobStore;

    @Mock
    private JobClaimStore claimStore;

    private ChronosProperties properties;
    private DefaultJobDispatchQueue dispatchQueue;

    @BeforeEach
    void setUp() {
        properties = new ChronosProperties();
        properties.setPartitioningEnabled(false);
        dispatchQueue = new DefaultJobDispatchQueue(jobStore, claimStore, properties);
    }

    @Test
    void claimNext_noDueJobs_returnsEmptyList() {
        when(claimStore.deleteExpired(any())).thenReturn(0);
        when(jobStore.findDueUnclaimed(any(), eq(1))).thenReturn(List.of());

        List<Job> result = dispatchQueue.claimNext("worker-1", Duration.ofSeconds(60), 1);

        assertThat(result).isEmpty();
        verify(claimStore, never()).tryInsert(any());
    }

    @Test
    void claimNext_singleDueJob_claimsSuccessfully() {
        Job job = jobWithId(42L);

        when(claimStore.deleteExpired(any())).thenReturn(0);
        when(jobStore.findDueUnclaimed(any(), eq(1))).thenReturn(List.of(job));
        when(claimStore.tryInsert(any())).thenReturn(true);

        List<Job> result = dispatchQueue.claimNext("worker-1", Duration.ofSeconds(60), 1);

        assertThat(result).containsExactly(job);
    }

    @Test
    void claimNext_anotherWorkerWinsRace_returnsEmptyList() {
        Job job = jobWithId(42L);

        when(claimStore.deleteExpired(any())).thenReturn(0);
        when(jobStore.findDueUnclaimed(any(), eq(1))).thenReturn(List.of(job));
        when(claimStore.tryInsert(any())).thenReturn(false);

        List<Job> result = dispatchQueue.claimNext("worker-1", Duration.ofSeconds(60), 1);

        assertThat(result).isEmpty();
    }

    @Test
    void claimNext_batchOfThree_allClaimsSucceed_returnsAllThree() {
        Job jobA = jobWithId(1L);
        Job jobB = jobWithId(2L);
        Job jobC = jobWithId(3L);

        when(claimStore.deleteExpired(any())).thenReturn(0);
        when(jobStore.findDueUnclaimed(any(), eq(3))).thenReturn(List.of(jobA, jobB, jobC));
        when(claimStore.tryInsert(any())).thenReturn(true);

        List<Job> result = dispatchQueue.claimNext("worker-1", Duration.ofSeconds(60), 3);

        assertThat(result).containsExactly(jobA, jobB, jobC);
        verify(claimStore, times(3)).tryInsert(any());
    }

    @Test
    void claimNext_batchOfThree_middleClaimLostToRace_returnsOnlyWonJobs() {
        // Simulates another worker winning job B's claim in the gap between our
        // SELECT and INSERT - the batch should still return A and C, not abort entirely.
        Job jobA = jobWithId(1L);
        Job jobB = jobWithId(2L);
        Job jobC = jobWithId(3L);

        when(claimStore.deleteExpired(any())).thenReturn(0);
        when(jobStore.findDueUnclaimed(any(), eq(3))).thenReturn(List.of(jobA, jobB, jobC));
        when(claimStore.tryInsert(argThat(claim -> claim != null && claim.getJobId().equals(1L)))).thenReturn(true);
        when(claimStore.tryInsert(argThat(claim -> claim != null && claim.getJobId().equals(2L)))).thenReturn(false);
        when(claimStore.tryInsert(argThat(claim -> claim != null && claim.getJobId().equals(3L)))).thenReturn(true);

        List<Job> result = dispatchQueue.claimNext("worker-1", Duration.ofSeconds(60), 3);

        assertThat(result).containsExactly(jobA, jobC);
        verify(claimStore, times(3)).tryInsert(any());
    }

    @Test
    void claimNext_deletesExpiredClaimsBeforeQueryingCandidates() {
        when(claimStore.deleteExpired(any())).thenReturn(2);
        when(jobStore.findDueUnclaimed(any(), eq(1))).thenReturn(List.of());

        dispatchQueue.claimNext("worker-1", Duration.ofSeconds(60), 1);

        var inOrder = inOrder(claimStore, jobStore);
        inOrder.verify(claimStore).deleteExpired(any());
        inOrder.verify(jobStore).findDueUnclaimed(any(), eq(1));
    }

    @Test
    void claimNext_partitioningEnabled_usesPartitionedQuery() {
        properties.setPartitioningEnabled(true);
        properties.setWorkerCount(4);
        properties.setWorkerIndex(2);
        dispatchQueue = new DefaultJobDispatchQueue(jobStore, claimStore, properties);

        when(claimStore.deleteExpired(any())).thenReturn(0);
        when(jobStore.findDueUnclaimedInPartition(any(), eq(4), eq(2), eq(1))).thenReturn(List.of());

        dispatchQueue.claimNext("worker-1", Duration.ofSeconds(60), 1);

        verify(jobStore).findDueUnclaimedInPartition(any(), eq(4), eq(2), eq(1));
        verify(jobStore, never()).findDueUnclaimed(any(), anyInt());
    }

    @Test
    void release_delegatesToClaimStore() {
        dispatchQueue.release(42L);

        verify(claimStore).release(42L);
    }

    private Job jobWithId(Long id) {
        Job job = Job.oneTime("test", "GENERIC_MOCK", "{}", Instant.now(), 0, 3);
        try {
            var field = Job.class.getDeclaredField("id");
            field.setAccessible(true);
            field.set(job, id);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        return job;
    }
}