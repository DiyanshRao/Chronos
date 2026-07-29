package com.diyansh.chronos.api;

import com.diyansh.chronos.api.dto.CreateJobRequest;
import com.diyansh.chronos.api.dto.JobResponse;
import com.diyansh.chronos.domain.Job;
import com.diyansh.chronos.service.JobRegistryService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/jobs")
public class JobController {

    private final JobRegistryService jobRegistryService;

    public JobController(JobRegistryService jobRegistryService) {
        this.jobRegistryService = jobRegistryService;
    }

    @PostMapping
    public ResponseEntity<JobResponse> create(@Valid @RequestBody CreateJobRequest request) {
        Job job = request.isRecurring()
                ? jobRegistryService.registerRecurring(
                request.name(), request.jobType(), request.payload(),
                request.scheduledTime(), request.recurrence(),
                request.priority(), request.maxAttempts())
                : jobRegistryService.registerOneTime(
                request.name(), request.jobType(), request.payload(),
                request.scheduledTime(), request.priority(), request.maxAttempts());

        if (request.subscribers() != null && !request.subscribers().isEmpty()) {
            jobRegistryService.addSubscribers(job.getId(), request.subscribers());
        }

        return ResponseEntity.status(HttpStatus.CREATED).body(JobResponse.from(job));
    }

    @GetMapping("/{id}")
    public JobResponse getOne(@PathVariable Long id) {
        return jobRegistryService.getJob(id)
                .map(JobResponse::from)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Job not found: " + id));
    }

    @GetMapping
    public List<JobResponse> listAll() {
        return jobRegistryService.listJobs().stream()
                .map(JobResponse::from)
                .toList();
    }
}