package com.example.fixedincome;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Stateless, thread-safe orchestrator and the only public entry point. Replaces
 * the legacy god-method plus its shared static scratch state.
 *
 * <pre>{@code
 *   var engine = new AccrualEngine();
 *   var result = engine.accrue(
 *       BondTerms.of(1000.0, 0.05),
 *       AccrualPeriod.of(LocalDate.of(2024, 1, 31), LocalDate.of(2024, 7, 31)),
 *       DayCountConvention.THIRTY_360);
 *   result.amount();   // 25.00
 * }</pre>
 */
public final class AccrualEngine {

    /** Accrue interest for a single period under one convention. */
    public AccrualResult accrue(BondTerms terms, AccrualPeriod period, DayCountConvention convention) {
        DayCount dc = convention.dayCount();
        int days = dc.dayCount(period.start(), period.end());
        BigDecimal yearFraction = dc.yearFraction(period.start(), period.end());
        BigDecimal amount = MoneyMath.roundMoney(
                terms.faceValue().multiply(terms.couponRate()).multiply(yearFraction));
        return new AccrualResult(days, yearFraction, amount);
    }

    /**
     * Accrue across a coupon schedule from {@code issue} to {@code settle},
     * stepping by the given frequency. Each leg is rounded to cents, the legs are
     * summed, and the total is rounded again (the legacy double-rounding shape),
     * with no shared mutable state.
     *
     * <p>Leg boundaries are anchored to {@code issue} ({@code issue.plusMonths(step*n)}),
     * which is stable across end-of-month dates. The legacy walker re-anchored to
     * each previous (possibly month-end-clamped) leg end and so could drift; that
     * difference is why the schedule path is covered by its own unit tests rather
     * than the behavioral-equivalence golden master, which pins the money-critical
     * single-period accrual.
     */
    public BigDecimal accrueSchedule(BondTerms terms, LocalDate issue, LocalDate settle,
                                     DayCountConvention convention, CouponFrequency frequency) {
        if (settle.isBefore(issue) || settle.isEqual(issue)) {
            return MoneyMath.roundMoney(BigDecimal.ZERO);
        }
        BigDecimal total = BigDecimal.ZERO;
        LocalDate legStart = issue;
        int leg = 1;
        while (legStart.isBefore(settle)) {
            LocalDate legEnd = issue.plusMonths((long) frequency.monthStep() * leg);
            if (legEnd.isAfter(settle)) {
                legEnd = settle;
            }
            total = total.add(accrue(terms, AccrualPeriod.of(legStart, legEnd), convention).amount());
            legStart = legEnd;
            leg++;
        }
        return MoneyMath.roundMoney(total);
    }
}
