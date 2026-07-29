package com.diyansh.chronos.web;

import com.diyansh.chronos.api.dto.JobResponse;
import com.diyansh.chronos.domain.Job;
import com.diyansh.chronos.service.JobRegistryService;
import com.diyansh.chronos.store.ExecutionLogStore;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.List;

@Controller
@RequestMapping("/ui/jobs")
public class JobViewController {

    private final JobRegistryService jobRegistryService;
    private final ExecutionLogStore executionLogStore;

    public JobViewController(JobRegistryService jobRegistryService, ExecutionLogStore executionLogStore) {
        this.jobRegistryService = jobRegistryService;
        this.executionLogStore = executionLogStore;
    }

    @GetMapping
    public String list(Model model) {
        List<JobResponse> jobs = jobRegistryService.listJobs().stream()
                .map(JobResponse::from)
                .toList();
        model.addAttribute("jobs", jobs);
        return "jobs";
    }

    @GetMapping("/new")
    public String newForm(Model model) {
        model.addAttribute("jobTypes", List.of("GENERIC_MOCK", "NEWSLETTER"));
        return "job-form";
    }

    @PostMapping
    public String create(@RequestParam String name,
                         @RequestParam String jobType,
                         @RequestParam String payload,
                         @RequestParam String scheduledTime, // yyyy-MM-ddTHH:mm from datetime-local input
                         @RequestParam(required = false) String recurrence,
                         @RequestParam(defaultValue = "0") int priority,
                         @RequestParam(defaultValue = "3") int maxAttempts,
                         @RequestParam(required = false) String subscribers) { // comma-separated

        Instant scheduled = LocalDateTime.parse(scheduledTime)
                .atZone(ZoneId.systemDefault())
                .toInstant();

        Job job = (recurrence != null && !recurrence.isBlank())
                ? jobRegistryService.registerRecurring(name, jobType, payload, scheduled, recurrence, priority, maxAttempts)
                : jobRegistryService.registerOneTime(name, jobType, payload, scheduled, priority, maxAttempts);

        if (subscribers != null && !subscribers.isBlank()) {
            List<String> recipients = Arrays.stream(subscribers.split(","))
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .toList();
            jobRegistryService.addSubscribers(job.getId(), recipients);
        }

        return "redirect:/ui/jobs";
    }

    @GetMapping("/{id}")
    public String detail(@PathVariable Long id, Model model) {
        Job job = jobRegistryService.getJob(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Job not found: " + id));
        model.addAttribute("job", job);
        model.addAttribute("history", executionLogStore.findByJobId(id));
        return "job-detail";
    }
}