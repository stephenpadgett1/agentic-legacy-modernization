package com.example.fixedincome;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.util.List;

/**
 * Authoring aid (not a test). Replays the committed golden-master through the
 * modernized engine and prints every row whose accrued interest diverges, with
 * enough context to decide whether the divergence is a sanctioned bug-fix worth
 * adding to {@code approved-deltas.csv}. The characterization test is the thing
 * that enforces the allowlist; this just proposes its contents for review.
 */
public final class DeltaProposer {

    public static void main(String[] args) throws Exception {
        Path golden = args.length > 0
                ? Paths.get(args[0])
                : Paths.get("tests/src/test/resources/golden-master.csv");

        List<String> lines = Files.readAllLines(golden);
        AccrualEngine engine = new AccrualEngine();
        int diffs = 0;
        System.out.println("id,convention,start,end,legacyAccrued,modernAccrued,delta");
        for (int i = 1; i < lines.size(); i++) {       // skip header
            String[] f = lines.get(i).split(",");
            String id = f[0];
            String conv = f[1];
            double face = Double.parseDouble(f[3]);
            double rate = Double.parseDouble(f[4]);
            LocalDate start = LocalDate.parse(f[5]);
            LocalDate end = LocalDate.parse(f[6]);
            BigDecimal legacy = new BigDecimal(f[9]);

            AccrualResult r = engine.accrue(
                    BondTerms.of(face, rate),
                    AccrualPeriod.of(start, end),
                    DayCountConvention.fromCode(conv));
            BigDecimal modern = r.amount();

            if (modern.compareTo(legacy) != 0) {
                diffs++;
                System.out.println(String.join(",", id, conv, start.toString(), end.toString(),
                        legacy.toPlainString(), modern.toPlainString(),
                        modern.subtract(legacy).toPlainString()));
            }
        }
        System.out.println("# " + diffs + " divergent rows of " + (lines.size() - 1));
    }

    private DeltaProposer() {
    }
}
