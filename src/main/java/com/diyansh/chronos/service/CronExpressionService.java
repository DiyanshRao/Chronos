package com.diyansh.chronos.service;

import com.cronutils.model.Cron;
import com.cronutils.model.CronType;
import com.cronutils.model.definition.CronDefinitionBuilder;
import com.cronutils.model.time.ExecutionTime;
import com.cronutils.parser.CronParser;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.Optional;

@Component
public class CronExpressionService {

    private final CronParser parser =
            new CronParser(CronDefinitionBuilder.instanceDefinitionFor(CronType.UNIX));

    public Instant nextFireTime(String cronExpression, Instant from) {
        Cron cron = parser.parse(cronExpression);
        ExecutionTime executionTime = ExecutionTime.forCron(cron);

        ZonedDateTime fromZoned = ZonedDateTime.ofInstant(from, ZoneOffset.UTC);
        Optional<ZonedDateTime> next = executionTime.nextExecution(fromZoned);

        return next.map(ZonedDateTime::toInstant)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Cron expression has no future execution: " + cronExpression));
    }

    public void validate(String cronExpression) {
        parser.parse(cronExpression);
    }
}