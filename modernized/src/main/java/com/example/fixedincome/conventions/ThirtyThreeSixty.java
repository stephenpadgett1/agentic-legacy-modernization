package com.example.fixedincome.conventions;

import com.example.fixedincome.DayCount;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 30/360 US (bond basis, 30U/360).
 *
 * <p>The day-adjustment rule is ordered and conditional, and the order matters:
 * <ol>
 *   <li>if D1 == 31, set D1 = 30;</li>
 *   <li>if D2 == 31 <b>and</b> D1 == 30 (after step 1), set D2 = 30.</li>
 * </ol>
 * The {@code && D1 == 30} guard on step 2 is what distinguishes 30/360 US from
 * 30E/360 (European), which clamps D2 unconditionally. Dropping that guard is a
 * one-character change that silently switches conventions — see
 * {@code MODEL_TRUST_REPORT.md}.
 */
public final class ThirtyThreeSixty implements DayCount {

    private static final BigDecimal DENOMINATOR = BigDecimal.valueOf(360);

    @Override
    public int dayCount(LocalDate start, LocalDate end) {
        int d1 = start.getDayOfMonth();
        int d2 = end.getDayOfMonth();

        if (d1 == 31) {
            d1 = 30;
        }
        if (d2 == 31 && d1 == 30) {   // the guard 30E/360 does not have
            d2 = 30;
        }

        return 360 * (end.getYear() - start.getYear())
                + 30 * (end.getMonthValue() - start.getMonthValue())
                + (d2 - d1);
    }

    @Override
    public BigDecimal yearFraction(LocalDate start, LocalDate end) {
        return BigDecimal.valueOf(dayCount(start, end))
                .divide(DENOMINATOR, FRACTION_SCALE, FRACTION_ROUNDING);
    }
}
