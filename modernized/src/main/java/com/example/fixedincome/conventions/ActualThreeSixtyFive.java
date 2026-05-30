package com.example.fixedincome.conventions;

import com.example.fixedincome.DayCount;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * ACT/365 Fixed (actual/365): actual calendar days over a denominator that is
 * <b>always</b> the constant 365, even in leap years. A leap day simply adds one
 * to the numerator; it never changes the denominator to 366. "Leap-correcting"
 * the denominator to 366 is a classic refactor bug — see {@code MODEL_TRUST_REPORT.md}.
 */
public final class ActualThreeSixtyFive implements DayCount {

    private static final BigDecimal DENOMINATOR = BigDecimal.valueOf(365);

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
