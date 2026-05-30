package com.example.fixedincome;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The safety net. Proves the modernized engine is <b>behaviorally equivalent</b>
 * to the frozen legacy snapshot across the whole input grid — except at the
 * rows in {@code approved-deltas.csv}, each of which is an individually-reviewed,
 * sanctioned bug-fix and must match its corrected value exactly.
 *
 * <p>This is the contract every refactor step had to keep green. A refactor that
 * changes a number on any non-approved row fails here; a "helpful" model fix that
 * changes a number without a corresponding approved-delta entry fails here too.
 */
class GoldenMasterCharacterizationTest {

    record GoldenRow(String id, String convention, double face, double rate,
                     LocalDate start, LocalDate end, BigDecimal legacyAccrued) {
    }

    private static final List<GoldenRow> GOLDEN = new ArrayList<>();
    private static final Map<String, BigDecimal> APPROVED = new HashMap<>();
    private static final AccrualEngine ENGINE = new AccrualEngine();

    @BeforeAll
    static void setUp() throws Exception {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
        loadGolden();
        loadApproved();
    }

    static Stream<GoldenRow> goldenRows() {
        return GOLDEN.stream();
    }

    @ParameterizedTest(name = "{0} {1} {4}->{5}")
    @MethodSource("goldenRows")
    void modernizedMatchesContract(GoldenRow row) {
        BigDecimal modern = ENGINE.accrue(
                BondTerms.of(row.face(), row.rate()),
                AccrualPeriod.of(row.start(), row.end()),
                DayCountConvention.fromCode(row.convention())).amount();

        if (APPROVED.containsKey(row.id())) {
            // Sanctioned divergence: must equal the reviewed corrected value, and
            // must genuinely differ from legacy (a no-op delta would be suspicious).
            assertEquals(0, modern.compareTo(APPROVED.get(row.id())),
                    () -> "approved-delta row " + row.id() + " expected " + APPROVED.get(row.id())
                            + " but modernized produced " + modern);
            assertNotEquals(0, modern.compareTo(row.legacyAccrued()),
                    () -> "row " + row.id() + " is in approved-deltas but does not actually differ from legacy");
        } else {
            // Behavior-preserving: modernized must reproduce legacy to the cent.
            assertEquals(0, modern.compareTo(row.legacyAccrued()),
                    () -> "row " + row.id() + " (" + row.convention() + " " + row.start() + "->" + row.end()
                            + ") drifted from legacy: legacy=" + row.legacyAccrued() + " modern=" + modern
                            + " — if this change is intended, add it to approved-deltas.csv with a justification");
        }
    }

    @Test
    void everyApprovedDeltaIsExercisedAndIsActOverAct() {
        // No stale allowlist entries: each approved id exists in the grid and, when
        // recomputed, actually diverges from legacy. Also: ACT/ACT is the only
        // convention sanctioned to change in this modernization.
        Map<String, GoldenRow> byId = new HashMap<>();
        for (GoldenRow r : GOLDEN) {
            byId.put(r.id(), r);
        }
        for (String id : APPROVED.keySet()) {
            GoldenRow r = byId.get(id);
            assertTrue(r != null, "approved-delta id " + id + " is not in the golden-master grid (stale entry)");
            assertEquals("ACT/ACT", r.convention(),
                    "only ACT/ACT is sanctioned to change; " + id + " is " + r.convention());
        }
    }

    @Test
    void reportsEquivalenceSummary() {
        int total = GOLDEN.size();
        int sanctioned = APPROVED.size();
        int preserved = total - sanctioned;
        System.out.printf(
                "%n[characterization] %d inputs · %d behaviorally equivalent · %d sanctioned ACT/ACT bug-fix deltas%n",
                total, preserved, sanctioned);
        assertEquals(512, total, "input grid size changed; update the README results line");
        assertEquals(44, sanctioned, "approved-delta count changed; re-review the allowlist");
    }

    // ---- CSV loading -------------------------------------------------------

    private static void loadGolden() throws Exception {
        try (BufferedReader r = open("/golden-master.csv")) {
            String line = r.readLine(); // header
            while ((line = r.readLine()) != null) {
                if (line.isBlank() || line.startsWith("#")) {
                    continue;
                }
                String[] f = line.split(",");
                GOLDEN.add(new GoldenRow(f[0], f[1], Double.parseDouble(f[3]), Double.parseDouble(f[4]),
                        LocalDate.parse(f[5]), LocalDate.parse(f[6]), new BigDecimal(f[9])));
            }
        }
    }

    private static void loadApproved() throws Exception {
        try (BufferedReader r = open("/approved-deltas.csv")) {
            String line;
            while ((line = r.readLine()) != null) {
                if (line.isBlank() || line.startsWith("#") || line.startsWith("id,")) {
                    continue;
                }
                String[] f = line.split(",", 7);   // keep the quoted reason (which contains commas) intact
                APPROVED.put(f[0], new BigDecimal(f[5]));
            }
        }
    }

    private static BufferedReader open(String resource) {
        InputStream in = GoldenMasterCharacterizationTest.class.getResourceAsStream(resource);
        if (in == null) {
            throw new IllegalStateException("missing test resource " + resource + " (run ./gradlew generateGoldenMaster)");
        }
        return new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
    }
}
