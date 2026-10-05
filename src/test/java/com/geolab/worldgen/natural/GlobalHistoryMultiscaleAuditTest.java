package com.geolab.worldgen.natural;

import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryType;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/** Gate A prerequisite/coverage audit for the frozen synthetic fixture.
 * UNKNOWN blocks every numeric port, restriction and topology conclusion.
 * This test never supplies a rectangular boundary or runs coarse physics. */
public final class GlobalHistoryMultiscaleAuditTest {
    private static final int SPACING = 512;
    private static final GlobalNaturalHistory.Limits ALLOWANCE = new GlobalNaturalHistory.Limits(
            20_000, 500_000, 100_000, 8_000_000, 20_000, 60_000);
    private static final SparseLandscapeEvolution.Parameters PARAMETERS =
            new SparseLandscapeEvolution.Parameters(.03, 2e-7, .001, .001);
    private static final String SOURCE_DEFINITION = String.join("\n",
            "gate-a-synthetic-bowl-v1",
            "fine-spacing-metres=512; global integer cell coordinates; offset=(0,0)",
            "r=(double)x*x+(double)z*z",
            "bedrock-metres=r<64 ? 100+min(64,r)+.01*(x+z) : 164",
            "rainfall-metres-per-year=r<49 ? 1 : 0",
            "sediment-bulk-thickness-metres=r<=4 || (x==-3 && z==0) ? .15 : 0",
            "porosity=0; runoff-fraction=.5; initial-stored-water-cubic-metres=0",
            "diffusivity-square-metres-per-year=.03; stream-erodibility=2e-7",
            "transport-concentration=.001; minimum-channel-discharge-cubic-metres-per-second=.001",
            "source is defined globally; the plateau is fixture data, not a certified boundary",
            "synthetic fixture only; no calibrated natural-world, coarse or native acceptance");

    private static final class FixtureSource implements GlobalNaturalHistory.Source {
        final Set<GlobalNaturalHistory.NodeKey> demanded = new TreeSet<>();
        long reads;
        @Override public String fingerprint() { return NaturalDigests.digest("gate-a-source-v1", SOURCE_DEFINITION); }
        @Override public String hostFingerprint() { return NaturalDigests.digest("gate-a-host-v1", SOURCE_DEFINITION); }
        @Override public int spacingMetres() { return SPACING; }
        @Override public NaturalSparseParentPlan.NodeData node(GlobalNaturalHistory.NodeKey n) {
            reads++; demanded.add(n);
            double r = (double) n.x() * n.x() + (double) n.z() * n.z();
            double rock = r < 64 ? 100 + Math.min(64, r) + .01 * (n.x() + n.z()) : 164;
            double soil = r <= 4 || n.x() == -3 && n.z() == 0 ? .15 : 0;
            return new NaturalSparseParentPlan.NodeData(rock, soil, 0, r < 49 ? 1 : 0, .5, PARAMETERS);
        }
    }

    private static GlobalNaturalHistory.NodeKey key(long x, long z) { return new GlobalNaturalHistory.NodeKey(x, z); }
    private static List<GlobalNaturalHistory.NodeKey> box(long min, long max) {
        var result = new ArrayList<GlobalNaturalHistory.NodeKey>();
        for (long x = min; x <= max; x++) for (long z = min; z <= max; z++) result.add(key(x, z));
        return result;
    }
    private static Set<GlobalNaturalHistory.FaceKey> cutFaces(Set<GlobalNaturalHistory.NodeKey> cut) {
        var faces = new TreeSet<GlobalNaturalHistory.FaceKey>();
        for (var n : cut) for (var other : GlobalNaturalHistory.neighbours(n)) if (!cut.contains(other))
            faces.add(GlobalNaturalHistory.FaceKey.between(n, other));
        return faces;
    }
    private static void require(boolean condition, String detail) {
        if (!condition) throw new IllegalStateException(detail);
    }

    public static void main(String[] args) throws IOException {
        Path evidence = Path.of(args.length == 0 ? "build/qa-sol-multiscale-audit" : args[0]);
        Files.createDirectories(evidence);
        long started = System.nanoTime();
        var source = new FixtureSource();
        var recipe = GlobalNaturalHistory.Recipe.production(SPACING);
        var identity = new NaturalSparseParentPlan.Identity(1, "gate-a-synthetic-fine-fixture",
                "gate-a-v1-512m-50x200yr", source.hostFingerprint(), 1);
        var engine = new GlobalNaturalHistory(identity, source, recipe);
        var account = box(-4, 5); var accountSet = new TreeSet<>(account);
        var cut = new TreeSet<>(box(-2, 3)); var faces = cutFaces(cut);
        require(account.size() == 100 && cut.size() == 36 && faces.size() == 24, "Frozen account/cut changed");
        require(engine.steps().size() == 50 && engine.steps().get(49).elapsedYears() == 10_000,
                "Frozen clock changed");
        for (var step : engine.steps()) require(step.durationYears() == 200 && step.rainfallMultiplier() == 1
                && step.diffusion() && step.streamErosion(), "Frozen step changed");
        for (var face : faces) require(accountSet.contains(face.first()) && accountSet.contains(face.second()),
                "Cut face endpoint lacks requested fine account");
        String configuration = SOURCE_DEFINITION + "\nsolver-version=" + GlobalNaturalHistory.VERSION
                + "\nsource-fingerprint=" + source.fingerprint() + "\nhost-fingerprint=" + source.hostFingerprint()
                + "\nidentity=" + identity + "\nidentity-fingerprint=" + identity.fingerprint()
                + "\nrecipe=" + recipe + "\nrecipe-fingerprint=" + recipe.fingerprint()
                + "\nparent-fingerprint=" + engine.parentFingerprint() + "\nallowance=" + ALLOWANCE
                + "\nF=[-4,5]x[-4,5]; B=[-2,3]x[-2,3]; coarse=floorDiv(fine,2)"
                + "\nexpected-node-histories=5000; expected-cut-port-rows=6000"
                + "\nport phases=DIFFUSED/HILLSLOPE_SOLID, ROUTE0/Q0, ROUTE1/Q1, PASS/STREAM_SOLID, ROUTE2/Q2/WATER"
                + "\n";
        Files.writeString(evidence.resolve("source-identity.txt"), configuration, StandardCharsets.UTF_8);
        System.out.println("GATE_A_FIXTURE_BEGIN source=" + source.fingerprint() + " parent=" + engine.parentFingerprint()
                + " recipe=" + recipe.fingerprint() + " allowance=" + ALLOWANCE);
        System.out.println("GATE_A_REQUIRED_COVERAGE fineCells=100 steps=50 histories=5000 cutFaces=24 portRows=6000 fullRingInsideAccount=true");
        var result = engine.evaluate(account, ALLOWANCE);
        long elapsed = (System.nanoTime() - started) / 1_000_000;
        long heapPeak = ManagementFactory.getMemoryPoolMXBeans().stream().filter(pool -> pool.getType() == MemoryType.HEAP)
                .mapToLong(pool -> pool.getPeakUsage().getUsed()).sum();
        String fineManifest = "GATE_A_FINE_RESULT status=" + result.status() + " reason=" + result.reason()
                + " detail=" + result.detail() + " work=" + result.work() + " sourceReads=" + source.reads
                + " sourceNodes=" + source.demanded.size() + " cumulativeElapsedMillis=" + elapsed
                + " sumHeapPoolPeakBytes=" + heapPeak;
        System.out.println(fineManifest);
        Files.writeString(evidence.resolve("fine-result.txt"), fineManifest + "\n", StandardCharsets.UTF_8);
        var demands = new StringBuilder("x\tz\n");
        for (var n : source.demanded) demands.append(n.x()).append('\t').append(n.z()).append('\n');
        Files.writeString(evidence.resolve("source-demanded-nodes.tsv"), demands, StandardCharsets.UTF_8);
        if (result.status() != GlobalNaturalHistory.Status.COMPLETE) {
            require(result.initialNodes().isEmpty() && result.finalNodes().isEmpty() && result.history().isEmpty()
                    && result.transfers().isEmpty() && result.localStepReceipts().isEmpty(), "UNKNOWN leaked partial physical evidence");
            String blocked = "GATE_A_BLOCKED prerequisite=COMPLETE_FINE_HISTORY reason=" + result.reason()
                    + " observedHistories=0/5000 portRows=NOT_EXTRACTED/6000"
                    + " independentMaterializedCrossCheck=NOT_RUN conservation=NOT_RUN"
                    + " requestOrderInvariance=NOT_RUN negativeTranslationInvariance=NOT_RUN"
                    + " restriction=NOT_RUN unrepresentableEvents=UNKNOWN"
                    + " gateA_REJECT_or_NOT_FALSIFIED=NOT_EVALUATED"
                    + " productionAcceptance=false scienceAcceptance=false nativeAcceptance=false";
            Files.writeString(evidence.resolve("gate-a-result.txt"), blocked + "\n", StandardCharsets.UTF_8);
            Files.writeString(evidence.resolve("port-coverage.txt"),
                    "Structural coverage only: 24 canonical cut faces; both endpoints requested in F.\n"
                    + "Every one of the 6000 required phase/face/step rows is unavailable because the fine result is UNKNOWN.\n"
                    + "No unavailable row is assigned a numerical zero. No coarse record or route-loss percentage is calculated.\n"
                    + "Materialized reference, nonzero imports, numeric receipts and invariance cannot be validated.\n", StandardCharsets.UTF_8);
            System.out.println(blocked);
            System.exit(2);
        }
        // COMPLETE is necessary, but it cannot alone certify the port/reference
        // stages. This reduced blocked-fixture deliverable fails closed if a
        // future solver makes the fixture complete, rather than reporting an
        // unsupported NOT_FALSIFIED. A full gate-A oracle must then be added.
        String blocked = "GATE_A_BLOCKED prerequisite=INDEPENDENT_MATERIALIZED_REFERENCE_AND_PORT_AUDIT"
                + " fineHistory=COMPLETE gateA_REJECT_or_NOT_FALSIFIED=NOT_EVALUATED"
                + " productionAcceptance=false scienceAcceptance=false nativeAcceptance=false";
        Files.writeString(evidence.resolve("gate-a-result.txt"), blocked + "\n", StandardCharsets.UTF_8);
        System.out.println(blocked);
        System.exit(2);
    }
}
