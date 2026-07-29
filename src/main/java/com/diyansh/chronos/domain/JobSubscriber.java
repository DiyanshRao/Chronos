package com.diyansh.chronos.domain;

import jakarta.persistence.*;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;

@Entity
@Table(name = "job_subscribers", indexes = {
        @Index(name = "idx_job_subscribers_job_id", columnList = "job_id")
})
@Getter
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
@ToString
public class JobSubscriber {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @EqualsAndHashCode.Include
    private Long id;

    @Column(name = "job_id", nullable = false, updatable = false)
    private Long jobId;

    /** Email or user id - interpreted by whichever JobHandler owns this job's job_type. */
    @Column(nullable = false, updatable = false)
    private String recipient;

    protected JobSubscriber() {}

    public JobSubscriber(Long jobId, String recipient) {
        this.jobId = jobId;
        this.recipient = recipient;
    }
}