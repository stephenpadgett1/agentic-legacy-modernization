package com.example.fixedincome;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Locale;

/**
 * Regenerates the golden-master snapshot from the <b>legacy</b> calculator. This
 * is the behavioral contract the modernization must not silently break.
 *
 * <p>Run via {@code ./gradlew generateGoldenMaster}. The output path is passed
 * as {@code args[0]}; it defaults to the committed resource location. The
 * committed CSV is the contract — regenerate it intentionally, never as a side
 * effect of a refactor.
 */
public final class GoldenMasterGenerator {

    private static final Path DEFAULT_OUT =
            Paths.get("tests/src/test/resources/golden-master.csv");

    public static void main(String[] args) throws Exception {
        // MUST run before the legacy calculator's static Calendar is initialized,
        // so it captures UTC and the field-reading 30/360 path is reproducible.
        java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("UTC"));

        Path out = args.length > 0 ? Paths.get(args[0]) : DEFAULT_OUT;

        StringBuilder sb = new StringBuilder();
        sb.append("id,convention,conventionCode,faceValue,couponRate,start,end,dayCount,yearFraction,accrued\n");

        AccruedInterestCalculator calc = new AccruedInterestCalculator();
        int n = 0;
        for (GridSupport.Row row : GridSupport.rows()) {
            calc.faceValue = row.face();
            calc.couponRate = row.rate();
            calc.conventionCode = row.conventionCode();
            calc.startDate = GridSupport.toLegacyDate(row.start());
            calc.endDate = GridSupport.toLegacyDate(row.end());

            double accrued = calc.computeAccruedInterest(row.conventionName());
            int days = AccruedInterestCalculator.lastDayCount;
            double yearFraction = AccruedInterestCalculator.lastYearFraction;

            sb.append(row.id()).append(',')
                    .append(row.conventionName()).append(',')
                    .append(row.conventionCode()).append(',')
                    .append(trim(row.face())).append(',')
                    .append(trim(row.rate())).append(',')
                    .append(row.start()).append(',')
                    .append(row.end()).append(',')
                    .append(days).append(',')
                    .append(yearFraction).append(',')
                    .append(money(accrued)).append('\n');
            n++;
        }

        if (out.getParent() != null) {
            Files.createDirectories(out.getParent());
        }
        Files.writeString(out, sb.toString());
        System.out.println("wrote " + n + " rows to " + out.toAbsolutePath());
    }

    /** Money to a fixed 2dp string, matching the legacy cents rounding. */
    static String money(double v) {
        return BigDecimal.valueOf(v).setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    /** Drop a trailing ".0" so faces/rates read cleanly in the CSV. */
    static String trim(double v) {
        String s = String.format(Locale.ROOT, "%s", v);
        return s.endsWith(".0") ? s.substring(0, s.length() - 2) : s;
    }

    private GoldenMasterGenerator() {
    }
}
