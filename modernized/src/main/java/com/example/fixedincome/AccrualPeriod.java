package com.example.fixedincome;

import java.time.LocalDate;
import java.util.Objects;

/**
 * Immutable accrual interval: {@code start} inclusive, {@code end} exclusive.
 * Replaces the legacy public mutable {@code Date startDate} / {@code Date endDate}
 * fields and the {@code java.util.Date}/{@code Calendar} 0-based-month footgun.
 */
public record AccrualPeriod(LocalDate start, LocalDate end) {

    public AccrualPeriod {
        Objects.requireNonNull(start, "start");
        Objects.requireNonNull(end, "end");
        if (end.isBefore(start)) {
            throw new IllegalArgumentException("end (" + end + ") is before start (" + start + ")");
        }
    }

    public static AccrualPeriod of(LocalDate start, LocalDate end) {
        return new AccrualPeriod(start, end);
    }
}
