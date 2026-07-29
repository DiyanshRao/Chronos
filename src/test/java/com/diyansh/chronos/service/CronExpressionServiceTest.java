package com.diyansh.chronos.service;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CronExpressionServiceTest {

    private final CronExpressionService service = new CronExpressionService();

    @Test
    void nextFireTime_hourlyExpression_returnsNextTopOfHour() {
        // 2026-01-01 10:30:00 UTC -> next "0 * * * *" fire should be 11:00:00
        Instant from = ZonedDateTime.of(2026, 1, 1, 10, 30, 0, 0, ZoneOffset.UTC).toInstant();

        Instant next = service.nextFireTime("0 * * * *", from);

        ZonedDateTime nextZoned = next.atZone(ZoneOffset.UTC);
        assertThat(nextZoned.getHour()).isEqualTo(11);
        assertThat(nextZoned.getMinute()).isZero();
    }

    @Test
    void nextFireTime_dailyExpression_returnsNextDayAtSpecifiedHour() {
        // "0 9 * * *" = 9am daily. From 2026-01-01 10:00 UTC, next fire is 2026-01-02 09:00 UTC.
        Instant from = ZonedDateTime.of(2026, 1, 1, 10, 0, 0, 0, ZoneOffset.UTC).toInstant();

        Instant next = service.nextFireTime("0 9 * * *", from);

        ZonedDateTime nextZoned = next.atZone(ZoneOffset.UTC);
        assertThat(nextZoned.toLocalDate()).isEqualTo(ZonedDateTime.of(2026, 1, 2, 0, 0, 0, 0, ZoneOffset.UTC).toLocalDate());
        assertThat(nextZoned.getHour()).isEqualTo(9);
    }

    @Test
    void nextFireTime_weeklyExpression_returnsNextMonday() {
        // "0 9 * * 1" = 9am every Monday. From a Thursday, next fire should be the following Monday.
        Instant thursday = ZonedDateTime.of(2026, 1, 1, 10, 0, 0, 0, ZoneOffset.UTC).toInstant(); // 2026-01-01 is a Thursday

        Instant next = service.nextFireTime("0 9 * * 1", thursday);

        ZonedDateTime nextZoned = next.atZone(ZoneOffset.UTC);
        assertThat(nextZoned.getDayOfWeek().getValue()).isEqualTo(1); // Monday
        assertThat(nextZoned.getHour()).isEqualTo(9);
    }

    @Test
    void validate_validExpression_doesNotThrow() {
        service.validate("0 9 * * 1");
        // no exception = pass
    }

    @Test
    void validate_malformedExpression_throws() {
        assertThatThrownBy(() -> service.validate("not a cron expression"))
                .isInstanceOf(Exception.class);
    }

    @Test
    void validate_wrongFieldCount_throws() {
        assertThatThrownBy(() -> service.validate("* * *")) // only 3 fields, needs 5
                .isInstanceOf(Exception.class);
    }
}