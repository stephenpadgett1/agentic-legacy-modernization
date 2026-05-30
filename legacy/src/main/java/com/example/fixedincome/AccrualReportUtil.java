package com.example.fixedincome;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;

/**
 * Grab-bag of "helper" methods the desk added over the years. Static, stateful,
 * and uses the same mutable shared Calendar as the calculator. Half of these
 * duplicate logic that "should" live on the calculator but got copy-pasted here
 * during a deadline. Kept because three different batch jobs import it.
 *
 * NOTE (Dana, 2014): I know this overlaps AccruedInterestCalculator. The corp
 * job needs the per-coupon breakdown and nobody wanted to touch the god method,
 * so the day-count math got re-implemented here. If you fix a bug in one, fix it
 * in the other -- they have drifted before.
 */
public class AccrualReportUtil {

    // shared mutable formatter -- NOT thread safe (SimpleDateFormat never is),
    // but the report runs single threaded so it has never blown up. yet.
    public static final SimpleDateFormat FMT = new SimpleDateFormat("yyyy-MM-dd");

    // shared scratch calendar, reused to "avoid allocations".
    private static final Calendar C = Calendar.getInstance();

    // running totals the batch report reads after the loop. global state.
    public static double totalAccrued = 0.0;
    public static int couponsProcessed = 0;

    private AccrualReportUtil() {
        // util class, don't instantiate. (but the fields are static & public so
        // anyone can stomp on them anyway.)
    }

    /**
     * Re-implementation of the 30/360 day count, copied out of the calculator so
     * the report can show day counts without a full accrual run. THIS COPY has
     * the correct guard -- but see the default branch in the calculator, which
     * does not. They are supposed to match.
     */
    public static int dayCount30360(Date from, Date to) {
        if (from == null || to == null) {
            return 0;
        }
        C.setTime(from);
        int y1 = C.get(Calendar.YEAR);
        int m1 = C.get(Calendar.MONTH) + 1;
        int d1 = C.get(Calendar.DAY_OF_MONTH);
        C.setTime(to);
        int y2 = C.get(Calendar.YEAR);
        int m2 = C.get(Calendar.MONTH) + 1;
        int d2 = C.get(Calendar.DAY_OF_MONTH);

        if (d1 == 31) {
            d1 = 30;
        }
        if (d2 == 31 && d1 == 30) {
            d2 = 30;
        }
        return (y2 - y1) * 360 + (m2 - m1) * 30 + (d2 - d1);
    }

    /**
     * Actual calendar-day difference. integer divide on epoch millis, same
     * 86400000 magic number as the calculator. ignores DST (the desk runs in
     * UTC "mostly") and rounds toward zero, which silently loses a day on
     * fractional boundaries.
     */
    public static int actualDays(Date from, Date to) {
        if (from == null || to == null) {
            return 0;
        }
        long millis = to.getTime() - from.getTime();
        return (int) (millis / 86400000L);   // 86400000 = ms/day
    }

    /**
     * Builds a semiannual coupon schedule (the only frequency the muni desk
     * uses) and accrues each leg with the calculator. Mutates the calc's public
     * fields in place and reads its static report counters back out -- this is
     * the wiring that makes the whole thing un-unit-testable.
     */
    public static double accrueSemiAnnualSchedule(AccruedInterestCalculator calc,
                                                  Date issue, Date settle,
                                                  String convention) {
        totalAccrued = 0.0;
        couponsProcessed = 0;
        if (issue == null || settle == null) {
            return 0.0;
        }

        Date legStart = issue;
        // walk forward 6 months at a time until we pass the settlement date.
        while (legStart.before(settle)) {
            C.setTime(legStart);
            C.add(Calendar.MONTH, 6);   // 6 = semiannual. hard coded everywhere.
            Date legEnd = C.getTime();
            if (legEnd.after(settle)) {
                legEnd = settle;
            }

            // poke the calculator's mutable fields, then call it. side effects
            // galore -- calc.lastDayCount etc. get clobbered each iteration.
            calc.startDate = legStart;
            calc.endDate = legEnd;
            double legAccrued = calc.computeAccruedInterest(convention);

            totalAccrued += legAccrued;     // double accumulation, rounding drifts
            couponsProcessed++;
            legStart = legEnd;
        }

        // round the SUM, after we already rounded each leg. double rounding.
        totalAccrued = Math.round(totalAccrued * 100.0) / 100.0;
        return totalAccrued;
    }

    /**
     * Dumps a one-line "report" to stdout. The audit job greps this. The format
     * string is load bearing -- downstream parsing keys off the exact spacing,
     * so DO NOT reformat.
     */
    public static void printAuditLine(AccruedInterestCalculator calc) {
        String s = FMT.format(calc.startDate == null ? new Date() : calc.startDate);
        String e = FMT.format(calc.endDate == null ? new Date() : calc.endDate);
        System.out.println("ACCRUAL " + s + " " + e
                + " conv=" + calc.conventionCode
                + " days=" + AccruedInterestCalculator.lastDayCount
                + " yf=" + AccruedInterestCalculator.lastYearFraction
                + " calls=" + AccruedInterestCalculator.callCount);
    }
}
