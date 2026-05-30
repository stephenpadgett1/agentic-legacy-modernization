package com.example.fixedincome.conventions;

import com.example.fixedincome.DayCount;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * ACT/360 (actual/360, money-market basis): actual calendar days over a fixed
 * 360 denominator. The denominator is always 360 — never 365 or 366 — so a full
 * calendar year yields a fraction slightly above 1.0.
 */
public final class ActualThreeSixty implements DayCount {

    private static final BigDecimal DENOMINATOR = BigDecimal.valueOf(360);

    @Override
    public int dayCount(LocalDate start, LocalDate end) {
        return (int) ChronoUnit.DAYS.between(start, end);
    }

    @Override
    public BigDecimal yearFraction(LocalDate start, LocalDate end) {
        return BigDecimal.valueOf(dayCount(start, end))
                .divide(DENOMINATOR, FRACTION_SCALE, FRACTION_ROUNDING);
    }
}
