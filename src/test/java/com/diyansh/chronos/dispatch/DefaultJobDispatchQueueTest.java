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
import static org.mockito.ArgumentMatchers.eq;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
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
    void claimNext_noDueJobs_returnsEmpty() {
        when(claimStore.deleteExpired(any())).thenReturn(0);
        when(jobStore.findDueUnclaimed(any(), eq(1))).thenReturn(List.of());

        Optional<Job> result = dispatchQueue.claimNext("worker-1", Duration.ofSeconds(60));

        assertThat(result).isEmpty();
        verify(claimStore, never()).tryInsert(any());
    }

    @Test
    void claimNext_dueJobAvailable_claimsSuccessfully() {
        Job job = Job.oneTime("test", "GENERIC_MOCK", "{}", Instant.now(), 0, 3);
        setJobId(job, 42L);

        when(claimStore.deleteExpired(any())).thenReturn(0);
        when(jobStore.findDueUnclaimed(any(), eq(1))).thenReturn(List.of(job));
        when(claimStore.tryInsert(any())).thenReturn(true);

        Optional<Job> result = dispatchQueue.claimNext("worker-1", Duration.ofSeconds(60));

        assertThat(result).contains(job);
        verify(claimStore).tryInsert(any());
    }

    @Test
    void claimNext_anotherWorkerWinsRace_returnsEmpty() {
        // Simulates: our SELECT saw the job as unclaimed, but another worker's
        // INSERT beat ours - tryInsert returns false (constraint violation caught upstream).
        Job job = Job.oneTime("test", "GENERIC_MOCK", "{}", Instant.now(), 0, 3);
        setJobId(job, 42L);

        when(claimStore.deleteExpired(any())).thenReturn(0);
        when(jobStore.findDueUnclaimed(any(), eq(1))).thenReturn(List.of(job));
        when(claimStore.tryInsert(any())).thenReturn(false);

        Optional<Job> result = dispatchQueue.claimNext("worker-1", Duration.ofSeconds(60));

        assertThat(result).isEmpty();
    }

    @Test
    void claimNext_deletesExpiredClaimsBeforeQueryingCandidates() {
        when(claimStore.deleteExpired(any())).thenReturn(2);
        when(jobStore.findDueUnclaimed(any(), eq(1))).thenReturn(List.of());

        dispatchQueue.claimNext("worker-1", Duration.ofSeconds(60));

        // Verifies ordering matters: expired-claim cleanup must happen before the
        // candidate query, otherwise a just-reclaimed job would be invisible for
        // one extra poll cycle.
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

        dispatchQueue.claimNext("worker-1", Duration.ofSeconds(60));

        verify(jobStore).findDueUnclaimedInPartition(any(), eq(4), eq(2), eq(1));
        verify(jobStore, never()).findDueUnclaimed(any(), anyInt());
    }

    @Test
    void release_delegatesToClaimStore() {
        dispatchQueue.release(42L);

        verify(claimStore).release(42L);
    }

    /** Job's id is normally set by JPA on persist; reflection needed here since tests build it standalone. */
    private void setJobId(Job job, Long id) {
        try {
            var field = Job.class.getDeclaredField("id");
            field.setAccessible(true);
            field.set(job, id);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}