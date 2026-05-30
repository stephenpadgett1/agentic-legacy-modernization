package com.example.fixedincome.conventions;

import com.example.fixedincome.DayCount;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.Year;
import java.time.temporal.ChronoUnit;

/**
 * ACT/ACT (ISDA): the period is split at each calendar-year boundary, and each
 * fragment is divided by <b>its own</b> year's length (366 in a leap year, else
 * 365). The fragments' fractions are then summed.
 *
 * <p>This is the correct implementation. The legacy code divided the whole span
 * by a single denominator chosen from the <i>start</i> year only, which is wrong
 * for any period that straddles a year boundary where one side is a leap year.
 * Fixing that is the one sanctioned behavior change in this modernization; every
 * affected golden-master row is listed in {@code approved-deltas.csv} with a
 * justification (see {@code MODEL_TRUST_REPORT.md} and {@code AUDIT_TRAIL.md}).
 *
 * <p>Leap-year detection uses {@link Year#length()}, i.e. the full Gregorian
 * rule (divisible by 4, except centuries not divisible by 400) — unlike the
 * legacy {@code year % 4 == 0} shortcut.
 */
public final class ActualActualIsda implements DayCount {

    @Override
    public int dayCount(LocalDate start, LocalDate end) {
        return (int) ChronoUnit.DAYS.between(start, end);
    }

    @Override
    public BigDecimal yearFraction(LocalDate start, LocalDate end) {
        BigDecimal sum = BigDecimal.ZERO;
        LocalDate cursor = start;
        while (cursor.isBefore(end)) {
            LocalDate nextYearStart = LocalDate.of(cursor.getYear() + 1, 1, 1);
            LocalDate segmentEnd = end.isBefore(nextYearStart) ? end : nextYearStart;

            long daysInSegment = ChronoUnit.DAYS.between(cursor, segmentEnd);
            int yearLength = Year.of(cursor.getYear()).length();   // 365 or 366

            sum = sum.add(
                    BigDecimal.valueOf(daysInSegment)
                            .divide(BigDecimal.valueOf(yearLength), FRACTION_SCALE, FRACTION_ROUNDING));

            cursor = segmentEnd;
        }
        return sum;
    }
}
