package com.geolab.worldgen.causal;

import com.geolab.worldgen.natural.*;
import com.geolab.worldgen.natural.NaturalSparseParentPlan.NodeKey;
import com.geolab.worldgen.natural.NaturalSparseParentPlan.NodeKind;
import java.util.*;

/** Original geological contact/porosity controls for the natural history
 * constitutive adapter. No synthetic density is inferred from visual blocks. */
public final class CausalPrimalGeologicalSourceTest {
    private static int checks;
    static CausalWorldManifest flatFixture() {
        var original = CausalWorldManifestTest.fixture();
        var old = original.inputs();
        var geology = CausalDryProgramTest.fixture(73, false, false);
        var inputs = new CausalRockManifestArchive.Inputs(geology, old.epoch(), old.approvalEpoch(),
                old.minimumSourcedY(), old.forcing(), old.evolution(), old.parentLimits(), old.maximumSegments(),
                old.particleLimits(), old.finalWater(), old.maximumCombinedWork(), old.stratigraphyLimits(),
                old.spatialStratigraphyLimits(), old.stockTrace(), old.surfaceRouting(), old.conservativeWater(),
                old.jointSupport(), old.capabilitySelection(), old.hydraulicFeedback(), old.intactRock());
        var manifest = CausalWorldManifest.create(inputs, original.clock(), original.dependencies(),
                original.representation(), original.sourceTraceLimits(), original.spatialPolicy());
        return manifest;
    }
    public static void main(String[] args) {
        var manifest = flatFixture();
        var source = CausalPrimalGeologicalSource.compile(manifest);
        var node = new NodeKey(0, 0, NodeKind.CORNER);
        double area = GlobalPrimalNaturalHistory.fullControlArea(node, source.spacingMetres());
        long[] work = {0};
        var data = source.node(node, amount -> work[0] += amount);
        close(data.bedrockYMetres(), 2000, "The declared geological roof drives initial bed");
        check(data.sedimentBulkThicknessMetres() == 0, "Initial sediment needs its own declared source");
        var packets = source.rockWithdrawal(node, 1610, 1590, area, amount -> work[0] += amount).sources();
        check(packets.size() == 2 && !packets.getFirst().materialIdentity().equals(packets.getLast().materialIdentity()),
                "The actual dike roof must divide the removed prism into two physical materials");
        double totalSolid = 0, totalMass = 0, totalBulk = 0;
        for (var packet : packets) {
            totalBulk += packet.bulkCubicMetres(); totalSolid += packet.solidCubicMetres(); totalMass += packet.massKg().orElseThrow();
            close(packet.bulkCubicMetres(), 10 * area, "Independent exact10m geological intervals");
            var observed = source.material(packet.materialIdentity(), 0,
                    packet == packets.getFirst() ? 1595 : 1605, 0);
            if (observed.properties().porosity() == 0) close(packet.solidCubicMetres(), 10 * area, "Dense intrusion source");
            else close(packet.solidCubicMetres(), 10 * area * .96, "Country rock's real pore space is not transported solid");
            close(packet.massKg().orElseThrow(), packet.solidCubicMetres() * 2650, "Declared source density");
        }
        close(totalBulk, 20 * area, "Geometric prism closes");
        close(totalSolid, 19.6 * area, "Independent porous+dense solid oracle");
        close(totalMass, 19.6 * area * 2650, "Independent porous+dense mass oracle");
        check(totalSolid < totalBulk && work[0] > packets.size(), "Physical source pores and actual preparation work retained");
        check(packets.equals(source.rockWithdrawal(node, 1610, 1590, area, ignored -> { }).sources()), "Repeated demand is observational, not a second stock grant");
        rejects(() -> source.rockWithdrawal(node, 2001, 1999, area, ignored -> { }));
        rejects(() -> source.rockWithdrawal(node, manifest.inputs().minimumSourcedY() + 1, manifest.inputs().minimumSourcedY() - 1, area, ignored -> { }));
        rejects(() -> source.node(new NodeKey(Long.MAX_VALUE, 0, NodeKind.CORNER)));
        rejects(() -> source.material("foreign-material", 0, 1605, 0));
        boolean failed = false;
        try { source.rockWithdrawal(node, 1610, 1590, area, n -> { throw new NaturalSparseParentPlan.SourceAllowanceExhausted("test-work"); }); }
        catch (NaturalSparseParentPlan.SourceAllowanceExhausted expected) { failed = true; }
        check(failed && packets.equals(source.rockWithdrawal(node, 1610, 1590, area, ignored -> { }).sources()), "Source allowance failure poisons no later query");
        var reloaded = CausalPrimalGeologicalSource.compile(CausalWorldManifest.read(manifest.write()));
        check(reloaded.fingerprint().equals(source.fingerprint()) && packets.equals(reloaded.rockWithdrawal(node, 1610, 1590, area, ignored -> { }).sources()),
                "Actual geological source reconstructs from the saved world identity");
        System.out.println("CAUSAL_PRIMAL_GEOLOGICAL_SOURCE_OK checks=" + checks
                + " actual_contact=true porous_mass=true saved_source=true world_publication=false");
    }
    private static void rejects(Runnable body) {
        try { body.run(); throw new AssertionError("Expected source refusal"); }
        catch (IllegalArgumentException expected) { checks++; }
    }
    private static void close(double actual, double expected, String message) {
        if (Math.abs(actual - expected) > 1e-12 * Math.max(1, Math.abs(expected))) throw new AssertionError(message);
        checks++;
    }
    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); checks++; }
}
