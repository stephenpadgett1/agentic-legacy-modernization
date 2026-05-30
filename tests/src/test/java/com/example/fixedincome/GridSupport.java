package com.example.fixedincome;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.TimeZone;

/**
 * The deterministic input grid shared by the golden-master generator and the
 * characterization suite, plus the date plumbing that keeps the legacy code
 * reproducible.
 *
 * <p><b>Why UTC.</b> The legacy calculator counts actual days as
 * {@code (end.getTime() - start.getTime()) / 86400000L} and reads calendar
 * fields off a default-timezone {@link Calendar}. In a zone with daylight saving
 * a midnight-to-midnight span can be 23 or 25 hours, and the integer division
 * silently drops a day. Pinning the JVM default zone to UTC (the legacy batch
 * "runs in UTC mostly", per its own comment) and building every {@link Date} at
 * UTC midnight makes the day counts exact and the snapshot reproducible on any
 * machine.
 */
public final class GridSupport {

    static {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
    }

    private GridSupport() {
    }

    /** One input case: a bond, a period, and the convention to price it under. */
    public record Row(String id, int conventionCode, String conventionName,
                       double face, double rate, LocalDate start, LocalDate end) {
    }

    public static final String[] CONVENTION_NAMES = {"30/360", "ACT/360", "ACT/365", "ACT/ACT"};
    public static final double[] FACES = {1000.0, 100000.0};
    public static final double[] RATES = {0.05, 0.0625};

    /**
     * Curated (start, end) pairs as {y,m,d,y,m,d}. They deliberately exercise the
     * day-31 / end-of-February 30/360 traps, leap-day spans, year-boundary
     * straddles (where the legacy ACT/ACT bug bites), multi-year spans, full
     * standard periods, short stubs, and a zero-length period.
     */
    static final int[][] PAIRS = {
            {2024, 1, 31, 2024, 7, 31},   // 30/360: both ends 31st, guard fires
            {2024, 2, 28, 2024, 8, 31},   // 30/360 US-vs-Euro trap (D1<30, D2=31 kept)
            {2024, 8, 31, 2025, 2, 28},   // 31st start -> EOM, crosses year-end
            {2024, 2, 29, 2024, 8, 31},   // leap-day start, D1=29 so D2=31 kept
            {2024, 5, 31, 2024, 6, 30},   // one-month bond-basis stub = 30 days
            {2024, 1, 15, 2024, 7, 15},   // ACT half-year spanning Feb 29
            {2024, 2, 15, 2024, 3, 15},   // leap-Feb window
            {2023, 12, 15, 2024, 1, 15},  // Dec->Jan boundary (no leap day inside)
            {2024, 12, 31, 2025, 1, 31},  // day-31 across year-end
            {2023, 2, 28, 2024, 2, 28},   // full year, 365 days (leap day excluded)
            {2023, 1, 1, 2023, 7, 1},     // ACT/365 non-leap half-year
            {2023, 12, 1, 2024, 1, 1},    // ends exactly on Jan 1 (all days in 2023)
            {2024, 1, 1, 2025, 1, 1},     // full leap year (366), ACT/ACT = 1.0
            {2024, 2, 1, 2024, 3, 1},     // leap Feb = 29 days
            {2023, 6, 15, 2023, 12, 15},  // mid-year semiannual
            {2023, 12, 15, 2024, 2, 15},  // ACT/ACT straddle non-leap -> leap
            {2024, 12, 15, 2025, 2, 15},  // ACT/ACT straddle leap -> non-leap
            {2023, 1, 15, 2023, 7, 15},   // single non-leap year
            {2024, 3, 15, 2024, 9, 15},   // single leap year, second half
            {2024, 8, 15, 2025, 2, 15},   // leap-stub straddle
            {2023, 11, 1, 2025, 2, 1},    // multi-year span (interior full leap year)
            {2022, 6, 30, 2022, 12, 31},  // semiannual, EOM ends
            {2021, 2, 28, 2021, 8, 31},   // non-leap Feb -> 31st (30/360 = 183)
            {2020, 2, 29, 2020, 8, 31},   // leap Feb 29 -> 31st
            {2023, 3, 31, 2023, 9, 30},   // 31st -> 30th semiannual
            {2023, 7, 15, 2024, 1, 15},   // straddle non-leap -> leap
            {2024, 6, 15, 2024, 12, 15},  // within leap year, second half
            {2025, 1, 31, 2025, 7, 31},   // non-leap, both ends 31st
            {2023, 10, 1, 2024, 4, 1},    // straddle non-leap -> leap
            {2024, 10, 1, 2025, 4, 1},    // straddle leap -> non-leap
            {2022, 12, 31, 2023, 6, 30},  // year-boundary start on 31st
            {2023, 5, 15, 2023, 5, 15},   // zero-length period (zero accrual)
    };

    /** The full grid: every (pair x convention x face x rate), with stable ids. */
    public static List<Row> rows() {
        List<Row> rows = new ArrayList<>();
        int idx = 0;
        for (int[] p : PAIRS) {
            LocalDate start = LocalDate.of(p[0], p[1], p[2]);
            LocalDate end = LocalDate.of(p[3], p[4], p[5]);
            for (int c = 0; c < CONVENTION_NAMES.length; c++) {
                for (double face : FACES) {
                    for (double rate : RATES) {
                        rows.add(new Row(String.format("R%04d", idx++), c, CONVENTION_NAMES[c],
                                face, rate, start, end));
                    }
                }
            }
        }
        return rows;
    }

    /** Build a legacy {@link Date} at UTC midnight for the given calendar date. */
    public static Date toLegacyDate(LocalDate d) {
        Calendar cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        cal.clear();
        cal.set(d.getYear(), d.getMonthValue() - 1, d.getDayOfMonth(), 0, 0, 0);
        return cal.getTime();
    }
}
