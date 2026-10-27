package com.geolab.worldgen.v5;

import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.natural.SparseGlacialHistory;
import com.geolab.worldgen.natural.SparseHistoryReconstruction;
import com.geolab.worldgen.natural.SparseLandscapeEvolution;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * A bounded development scenario for a retired paleo-glacier. It is not a
 * Minecraft world preset and deliberately does not reinterpret V5 S1 saves.
 * Its climate and erosion inputs are engineering fixtures, not field calibration.
 */
public final class V5S2PaleoGlacierScene {
    public static final String MODEL_VERSION = "v5-s2-paleo-glacier-continuation-v1";
    private V5S2PaleoGlacierScene() {}

    public static Scene generate(long seed) {
        var request = V5S1SceneRequest.defaultScene(seed);
        var mesh = mesh(request);
        var landscapePlan = landscapePlan();
        var landscape = SparseLandscapeEvolution.evolve(mesh, landscapePlan);
        landscape.requireComplete();
        var glacierPlan = glacierPlan(mesh, landscape);
        var glacier = SparseGlacialHistory.evolve(mesh, landscape, landscapePlan, glacierPlan);
        if (glacier.status() != SparseGlacialHistory.Status.COMPLETE)
            throw new IllegalStateException("V5 S2 glacier unresolved: " + glacier.unknownReason() + " / " + glacier.detail());
        var reconstruction = SparseHistoryReconstruction.freezeGlacial(mesh, landscapePlan, landscape, glacierPlan, glacier,
                V5S1SceneGenerator.triangles(request));
        var scene = new Scene(request, mesh, landscapePlan, landscape, glacierPlan, glacier, reconstruction);
        V5S2PaleoGlacierChecks.requireC1(scene);
        return scene;
    }

    static SparseLandscapeEvolution.Mesh mesh(V5S1SceneRequest request) {
        var source = V5S1SceneGenerator.initialMesh(request);
        String contract = MODEL_VERSION + "/surveyed-boundaries/" + request.seed();
        var nodes = new ArrayList<SparseLandscapeEvolution.Node>();
        for (var node : source.nodes()) {
            double x = node.xMetres() / ((request.width() - 1) * request.cellSizeMetres());
            double z = node.zMetres() / ((request.depth() - 1) * request.cellSizeMetres());
            // This low-relief inherited host keeps the declared shallow-ice support below 0.3.
            double bed = request.baseElevationMetres() + 28 * (1 - x) + 5 * (z - .5) * (z - .5);
            nodes.add(new SparseLandscapeEvolution.Node(node.id(), node.xMetres(), node.zMetres(), node.areaSquareMetres(),
                    bed, 0, node.porosity(), .25, .55,
                    new SparseLandscapeEvolution.Parameters(0, .025, .00001, 0)));
        }
        var ports = new ArrayList<SparseLandscapeEvolution.BoundaryPort>();
        for (var port : source.ports()) {
            ports.add(new SparseLandscapeEvolution.BoundaryPort(port.id(), contract, port.supportEvidence(),
                    port.inside(), port.outside(), port.mode(), port.externalSurfaceYMetres(),
                    port.inflowWaterCubicMetresPerSecond(), port.allowWaterExport(), port.allowSolidExport(),
                    port.sourceSolidCubicMetres(), port.sourceDeliveryCubicMetresPerYear(), port.exportTransportConcentration()));
        }
        return new SparseLandscapeEvolution.Mesh(new SparseLandscapeEvolution.Context(MODEL_VERSION, request.toString(),
                "warm-prefix-then-cold-retreat", contract, TallWorldSpec.scientificBareRock()), nodes, source.edges(),
                source.boundaryNodeIds(), ports, "V5 S2 inherited PL duals and all outer faces surveyed", true,
                "V5 S2 enumerates every outer ground face before the glacier survey", source.routingOnlyEdges());
    }

    static SparseLandscapeEvolution.Plan landscapePlan() {
        return new SparseLandscapeEvolution.Plan(List.of(new SparseLandscapeEvolution.Epoch("pre-glacier-inherited-state", 1, 1,
                Set.of(SparseLandscapeEvolution.Process.HILLSLOPE_DIFFUSION))),
                new SparseLandscapeEvolution.Limits(2113, 6500, 2000, 10_000_000, 1, 1e-7, .2, 1e-9));
    }

    static SparseGlacialHistory.Plan glacierPlan(SparseLandscapeEvolution.Mesh mesh,
                                                  SparseLandscapeEvolution.Result landscape) {
        var cells = new ArrayList<SparseGlacialHistory.Cell>();
        var parameters = new SparseGlacialHistory.Parameters(2.4e-24, 1e-17, .01);
        for (var node : mesh.nodes()) cells.add(new SparseGlacialHistory.Cell(node.id(), .5, .5, parameters,
                "V5 S2 fixture survey: finite inherited ice and erodible bed at " + node.id()));
        var boundaries = new ArrayList<SparseGlacialHistory.IceBoundary>();
        for (var port : mesh.ports()) boundaries.add(SparseGlacialHistory.IceBoundary.noFlux(port.id(), 16,
                "V5 S2 fixture survey: mapped ice divide or closed margin at " + port.id()));
        var physics = new SparseGlacialHistory.Physics(917, 1000, 9.81, .3, .1,
                "V5 S2 fixture: grounded isothermal shallow ice on a surveyed low-relief PL host",
                "V5 S2 fixture: glacier-detached debris settles locally during complete warm ablation");
        var cold = new SparseGlacialHistory.Climate(-7, 1014, -.004, .3, 0, 2, 0, .8,
                "V5 S2 fixture cold accumulation interval");
        var retreat = new SparseGlacialHistory.Climate(8, 1014, -.004, .1, 0, 2, 0, 1.2,
                "V5 S2 fixture warm retirement interval");
        return new SparseGlacialHistory.Plan(new SparseGlacialHistory.InitialConditions(landscape.fingerprint(),
                "V5 S2 fixture survey bound to the exact pre-glacier landscape execution", cells), physics, boundaries,
                List.of(new SparseGlacialHistory.Epoch("cold-accumulation", 2, cold),
                        new SparseGlacialHistory.Epoch("warm-retreat", 12, retreat)),
                new SparseLandscapeEvolution.Limits(2113, 6500, 20_000, 20_000_000, .25, 1e-7, .2, 1e-9));
    }

    public record Scene(V5S1SceneRequest request, SparseLandscapeEvolution.Mesh mesh,
                        SparseLandscapeEvolution.Plan landscapePlan, SparseLandscapeEvolution.Result landscape,
                        SparseGlacialHistory.Plan glacierPlan, SparseGlacialHistory.Result glacier,
                        SparseHistoryReconstruction.Frozen reconstruction) {
        public String fingerprint() { return com.geolab.worldgen.geology.GeologicalHistory.digest(MODEL_VERSION,
                landscape.fingerprint(), glacier.fingerprint(), reconstruction.fingerprint()); }
    }
}
