package com.geolab.worldgen.natural;

import com.geolab.worldgen.geology.GeologicalMaterial;
import com.geolab.worldgen.height.TallWorldSpec;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** QA for the new porous-rock constitutive path. Existing dense solver tests
 * remain independent; this test proves no legacy checkpoint can erase it. */
public final class SparseRockProvenanceTest {
    private static long checks;
    public static void main(String[] args) {
        var rock = new GeologicalMaterial("layer/unit", GeologicalMaterial.Lithology.MUDSTONE, "deposited",
                new GeologicalMaterial.Properties(2650, .25, 1e-10, .7, .2, "qa-rock"),
                new GeologicalMaterial.Structure(0, 1, 0, false, .0002, "qa"), "unmodified");
        var nodes = List.of(new SparseLandscapeEvolution.Node("a", 0, 0, 100, 0, 0, .25, 1, 1, new SparseLandscapeEvolution.Parameters(0, 1, 0, 0)),
                new SparseLandscapeEvolution.Node("b", 10, 0, 100, -10, 0, .25, 1, 1, new SparseLandscapeEvolution.Parameters(0, 1, 0, 0)));
        var edges = List.of(new SparseLandscapeEvolution.Edge("ab", "a", "b", 10, 10));
        var ports = List.of(
                SparseLandscapeEvolution.BoundaryPort.noFlux("left", "rock", nodes.get(0).endpoint(), new SparseLandscapeEvolution.Endpoint("outside-left", -10, 0)),
                SparseLandscapeEvolution.BoundaryPort.noFlux("right", "rock", nodes.get(1).endpoint(), new SparseLandscapeEvolution.Endpoint("outside-right", 20, 0)));
        var mesh = new SparseLandscapeEvolution.Mesh(new SparseLandscapeEvolution.Context("rock-parent", "host", "rock-history", "rock", TallWorldSpec.scientificBareRock()),
                nodes, edges, Set.of("a", "b"), ports, "areas", true, "closed");
        var profile = new SparseRockModel.Profile("a", List.of(new SparseRockModel.Segment(-100, 0, rock)));
        var profileB = new SparseRockModel.Profile("b", List.of(new SparseRockModel.Segment(-100, -10, rock)));
        var model = new SparseRockModel(mesh, "geology-history", List.of(profile, profileB), 8);
        var plan = new SparseLandscapeEvolution.Plan(List.of(new SparseLandscapeEvolution.Epoch("rain", 1, 1, Set.of(SparseLandscapeEvolution.Process.STREAM_EROSION))),
                new SparseLandscapeEvolution.Limits(10, 10, 1000, 100000, 1, 1e-8, .2, 1e-8));
        var result = SparseLandscapeEvolution.evolveGeological(mesh, plan, model);
        check(result.status() == SparseLandscapeEvolution.Status.COMPLETE, "porous geological path completes: " + result.detail());
        check(result.geologicalRockModel().get().fingerprint().equals(model.fingerprint()), "result binds rock model identity");
        check(!result.geologicalWithdrawals().isEmpty(), "actual bedrock withdrawal produces source particles");
        double cut = result.solidBalance().detachedBedrockCubicMetres();
        check(cut > 0, "positive channel cut has positive solid stock");
        check(result.geologicalWithdrawals().stream().mapToDouble(SparseRockModel.Withdrawal::massKg).sum() > cut * 2000,
                "density/porosity mass differs from bulk geometric cut");
        var provenance = SparseRockProvenance.verify(result, plan, new SparseRockProvenance.Limits(32, 100000));
        var evidence = provenance.requireComplete();
        check(Math.abs(evidence.ledger().solidResidualM3()) < 1e-6, "particle solid ledger closes");
        check(Math.abs(evidence.ledger().massResidualKg()) < 1e-3, "particle mass ledger closes");
        check(evidence.ledger().detachedMassKg() > evidence.ledger().detachedSolidM3() * 2000, "mass closure uses grain density");
        try { result.checkpoint(); throw new AssertionError("legacy checkpoint must refuse geological provenance"); }
        catch (IllegalArgumentException expected) { checks++; }
        var noModel = SparseLandscapeEvolution.evolve(mesh, plan);
        check(noModel.status() == SparseLandscapeEvolution.Status.COMPLETE, "legacy dense route remains independently available");
        check(noModel.geologicalRockModel().isEmpty(), "legacy route does not silently acquire new material identity");
        System.out.println("SPARSE_ROCK_PROVENANCE_OK checks=" + checks + " detached_solid=" + evidence.ledger().detachedSolidM3()
                + " detached_mass_kg=" + evidence.ledger().detachedMassKg() + " model=" + SparseRockModel.VERSION
                + " production=false native=false gameplay=false");
    }
    private static void check(boolean value, String message) { checks++; if (!value) throw new AssertionError(message); }
}
