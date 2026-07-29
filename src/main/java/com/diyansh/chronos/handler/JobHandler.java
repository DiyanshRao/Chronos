package com.diyansh.chronos.handler;

public interface JobHandler {

    /** The job_type this handler is responsible for, e.g. "GENERIC_MOCK", "NEWSLETTER". */
    String getType();

    /**
     * Executes the job. Implementations read whatever they need out of the
     * raw payload JSON themselves - the scheduler never inspects payload content.
     * Throwing any exception marks this attempt as failed; the caller (worker)
     * handles retry/backoff/recurrence, not the handler.
     */
    void execute(Long jobId, String payloadJson) throws Exception;
}