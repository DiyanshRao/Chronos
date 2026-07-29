package com.diyansh.chronos.handler;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Component
public class JobHandlerRegistry {

    private final Map<String, JobHandler> handlersByType;

    /**
     * Spring auto-injects every JobHandler bean found in the context.
     * Adding a new job_type is: write a new class implementing JobHandler,
     * annotate it @Component - nothing here or in the worker/dispatch layers changes.
     */
    public JobHandlerRegistry(List<JobHandler> handlers) {
        this.handlersByType = handlers.stream()
                .collect(Collectors.toMap(JobHandler::getType, h -> h));
    }

    public JobHandler get(String jobType) {
        JobHandler handler = handlersByType.get(jobType);
        if (handler == null) {
            throw new IllegalStateException("No JobHandler registered for job_type: " + jobType);
        }
        return handler;
    }
}