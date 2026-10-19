package com.geolab.worldgen.causal;

import static com.geolab.worldgen.geology.GeologicalHistory.*;
import static com.geolab.worldgen.geology.GeologicalMaterial.*;

import com.geolab.worldgen.contract.PlanningLayer;
import com.geolab.worldgen.geology.GeologicalFrame;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

/** Independent dense point oracle versus interval realization; no MC world or rendering claim. */
public final class CausalDryProgramTest {
    private static long assertions;
    public static void main(String[] args) {
        var declaration = fixture(73, true, true);
        var program = CausalDryCompiler.compile(declaration);
        identitiesAndClosure(program);
        rejectionMatrix(declaration);
        denseOracle(program, -1, 0);
        denseOracle(program, 0, -1);
        boundariesAndOrder(program);
        geometryMatrix(declaration);
        topologyBoundary(declaration);
        cancellation(declaration, program);
        benchmark(declaration);
        System.out.println("CAUSAL_DRY_PROGRAM_OK assertions=" + assertions
                + " model=" + CausalDryCompiler.MODEL + " qa_only=true live_world=false wet=false");
    }

    private static void identitiesAndClosure(CausalDryProgram program) {
        var declaration = program.declaration();
        check(program.approval().materializable(), "existing D4/D5 contract freezes validated program");
        check(program.fingerprint().equals(CausalDryCompiler.compile(declaration).fingerprint()), "repeat compilation identity");
        var otherSeed = new CausalDryCompiler.Declaration(74, declaration.epoch(), declaration.history(),
                declaration.historicalSupport(), declaration.outputDomain(), declaration.stripping(), declaration.requiredCapabilities());
        check(!program.fingerprint().equals(CausalDryCompiler.compile(otherSeed).fingerprint()), "seed identity even with same fixture body");
        var otherEpoch = new CausalDryCompiler.Declaration(declaration.seed(), "another-epoch", declaration.history(),
                declaration.historicalSupport(), declaration.outputDomain(), declaration.stripping(), declaration.requiredCapabilities());
        check(!program.fingerprint().equals(CausalDryCompiler.compile(otherEpoch).fingerprint()), "epoch identity");
        var r = program.removal();
        double independentlyIntegratedMass = 0;
        var top = declaration.history().layers().getLast();
        // Integrate horizontal roof slices, without using the compiler's bulk/solid arithmetic.
        for (int i = 0; i < 400; i++) independentlyIntegratedMass += declaration.outputDomain().areaSquareMetres()
                * top.material().properties().grainDensityKgM3() * (1 - top.material().properties().porosity());
        close(r.massKg(), independentlyIntegratedMass, "analytic removal equals independent slice integral");
        close(r.massKg() + r.unusedReceiverCapacityKg(), declaration.stripping().receiverCapacityKg(), "receiver closes once per program");
        check(r.massKg() > 0 && r.sourceUnit().equals(top.id()), "real sourced solid removed");
        double mass = r.massKg();
        program.realize(0, 0); program.realize(1, 0);
        check(program.removal().massKg() == mass, "requesting chunks never credits a second receiver inventory");
        check(program.approval().recipe().modules().keySet().equals(Set.of("geology", "deformation", "denudation")), "dry process selection");
        check(program.approval().candidate().orElseThrow().archetype().requiredLayers()
                .equals(Set.of(PlanningLayer.L5, PlanningLayer.L4, PlanningLayer.L1)), "no seven-layer serial requirement");
        var noStripping = CausalDryCompiler.compile(fixture(73, false, true));
        check(noStripping.removal().massKg() == 0 && !noStripping.approval().recipe().modules().containsKey("denudation"), "zero stripping inactive");
        check(!noStripping.approval().candidate().orElseThrow().archetype().requiredLayers().contains(PlanningLayer.L4), "unused physical layer not required");
        var noFold = CausalDryCompiler.compile(fixture(73, true, false));
        check(!noFold.approval().recipe().modules().containsKey("deformation"), "no deformation dependency when absent");
        check(noFold.surfaceY(2, 3) == 1600, "changing causal history changes actual surface");
        check(program.surfaceY(128, 3) != noFold.surfaceY(128, 3), "fold is not decorative metadata");
        rejects(UnsupportedOperationException.class, () -> program.approval().recipe().modules().clear(), "frozen module ownership");
    }

    private static void rejectionMatrix(CausalDryCompiler.Declaration d) {
        var s = d.stripping();
        var empty = new CausalDryCompiler.Stripping(s.id(), s.order(), s.rateMetresPerYear(), s.years(), s.receiverId(), 1);
        rejects(IllegalArgumentException.class, () -> CausalDryCompiler.compile(with(d, d.history(), d.outputDomain(), empty,
                d.requiredCapabilities())), "no unfunded removal");
        var early = new CausalDryCompiler.Stripping(s.id(), 2, s.rateMetresPerYear(), s.years(), s.receiverId(), s.receiverCapacityKg());
        rejects(IllegalArgumentException.class, () -> CausalDryCompiler.compile(with(d, d.history(), d.outputDomain(), early,
                d.requiredCapabilities())), "chronology cannot be reordered");
        var deep = new CausalDryCompiler.Stripping(s.id(), s.order(), .1, 20_000, s.receiverId(), 1e30);
        rejects(IllegalArgumentException.class, () -> CausalDryCompiler.compile(with(d, d.history(), d.outputDomain(), deep,
                d.requiredCapabilities())), "no unsupported multilithology removal ledger");
        var noHalo = d.historicalSupport();
        rejects(IllegalArgumentException.class, () -> CausalDryCompiler.compile(with(d, d.history(), noHalo, s,
                d.requiredCapabilities())), "backtraced country cannot exceed source boundary");
        for (var unsupported : List.of(CausalDryCompiler.Capability.WATER, CausalDryCompiler.Capability.GLACIER,
                CausalDryCompiler.Capability.SEDIMENT_TRANSPORT)) {
            var required = EnumSet.copyOf(d.requiredCapabilities()); required.add(unsupported);
            rejects(IllegalArgumentException.class, () -> CausalDryCompiler.compile(with(d, d.history(), d.outputDomain(), s,
                    required)), "unsupported capability never certified: " + unsupported);
        }
        var h = d.history();
        var fault = new com.geolab.worldgen.geology.GeologicalHistory(h.parent(), h.layers(), h.intrusions(), h.paleoSurfaceY(),
                new GeologicalFrame(List.of(new GeologicalFrame.Fault("fault", 40, 0, 20, 3, .001))), List.of(), List.of());
        rejects(IllegalArgumentException.class, () -> CausalDryCompiler.compile(with(d, fault, d.outputDomain(), s,
                d.requiredCapabilities())), "unsupported deformation remains unapproved");
        var cutsBody = new CausalDryCompiler.Stripping(s.id(), s.order(), .1, 5000, s.receiverId(), 1e30);
        rejects(IllegalArgumentException.class, () -> CausalDryCompiler.compile(with(d, h, d.outputDomain(), cutsBody,
                d.requiredCapabilities())), "cannot silently strip intrusive roof");
        var overflow = new CausalDryCompiler.Stripping(s.id(), s.order(), .1, 4000, s.receiverId(), 1e30);
        var high = new com.geolab.worldgen.geology.GeologicalHistory(h.parent(), h.layers(), h.intrusions(), h.paleoSurfaceY(),
                new GeologicalFrame(List.of(new GeologicalFrame.Fold("high", 40, 3000, 16000, 0))), List.of(), List.of());
        rejects(IllegalArgumentException.class, () -> CausalDryCompiler.compile(with(d, high, d.outputDomain(), overflow,
                d.requiredCapabilities())), "analytic bounds reject envelope violations without sampling");
    }

    private static void denseOracle(CausalDryProgram program, int cx, int cz) {
        var artifact = program.realize(cx, cz);
        check(artifact.programFingerprint().equals(program.fingerprint()), "artifact bound to exact program");
        var history = program.declaration().history();
        long comparisons = 0;
        for (int lz = 0; lz < 16; lz++) for (int lx = 0; lx < 16; lx++) {
            int x = cx * 16 + lx, z = cz * 16 + lz;
            // Independent analytical expression, not surfaceY/presentY/interval cuts.
            double height = history.paleoSurfaceY() - program.declaration().stripping().rateMetresPerYear()
                    * program.declaration().stripping().years();
            for (var change : history.frame().changes()) {
                var fold = (GeologicalFrame.Fold) change;
                height += fold.amplitudeMetres() * Math.sin(2 * Math.PI * ((x + .5) * Math.cos(fold.strikeRadians())
                        + (z + .5) * Math.sin(fold.strikeRadians())) / fold.wavelengthMetres());
            }
            check(Double.doubleToLongBits(height) == Double.doubleToLongBits(program.surfaceY(x + .5, z + .5)), "analytic roof parity");
            check(height >= program.minimumSurface() && height <= program.maximumSurface(), "full-domain bounds enclose realized surface");
            var spans = artifact.rocks().get(lz * 16 + lx);
            int spanIndex = 0;
            for (int y = TallWorldSpec.MIN_Y; y + .5 < height; y++) {
                while (spans.get(spanIndex).maxY() < y) spanIndex++;
                var reference = history.sample(x + .5, y + .5, z + .5);
                check(reference.equals(spans.get(spanIndex).material()), "dense geological point oracle includes origin/properties/orientation");
                comparisons++;
            }
            int top = (int) Math.ceil(height - .5) - 1;
            check(spans.getLast().maxY() == top, "strict voxel-centre quantization");
            check(artifact.occupancy().intervals(lx, lz).getFirst().maxY() == top, "occupancy and rock columns agree");
            check(program.material(x + .5, top + .5, z + .5).isPresent(), "solid point below cut");
            check(program.material(x + .5, height, z + .5).isEmpty(), "cut itself belongs to air");
        }
        rejects(IllegalStateException.class, () -> artifact.occupancy().withWriteLease(() -> { throw new AssertionError(); }), "QA cannot mutate world");
        rejects(UnsupportedOperationException.class, () -> artifact.rocks().clear(), "outer columns immutable");
        rejects(UnsupportedOperationException.class, () -> artifact.rocks().getFirst().clear(), "rock intervals immutable");
        System.out.println("CAUSAL_DRY_DENSE_ORACLE chunk=" + cx + "," + cz + " voxel_comparisons=" + comparisons);
    }

    private static void boundariesAndOrder(CausalDryProgram program) {
        var left = program.realize(-1, 0);
        var right = program.realize(0, 0);
        var again = program.realize(-1, 0);
        check(left.rocks().equals(again.rocks()), "A B A request order invariant");
        check(left.programFingerprint().equals(right.programFingerprint()), "shared canonical parent");
        var d = program.declaration();
        var sub = with(d, d.history(), new CausalDryCompiler.Domain(-16, 16, -16, 16), d.stripping(), d.requiredCapabilities());
        var subProgram = CausalDryCompiler.compile(sub);
        check(subProgram.realize(-1, 0).rocks().equals(left.rocks()), "different output slicing cannot change inherited terrain");
        check(subProgram.realize(0, 0).rocks().equals(right.rocks()), "positive side no patch-local seam");
        check(!subProgram.fingerprint().equals(program.fingerprint()), "support and removal allocation are identities");
        rejects(IllegalArgumentException.class, () -> subProgram.realize(1, 0), "unapproved adjacent chunk is not silently filled");
        rejects(ArithmeticException.class, () -> program.realize(Integer.MAX_VALUE, 0), "chunk multiplication overflow");
        rejects(IllegalArgumentException.class, () -> program.material(Double.NaN, 0, 0), "nonfinite point");
        rejects(IllegalArgumentException.class, () -> program.surfaceY(d.outputDomain().maxX(), 0), "half-open physical support");
        var centre = program.column(0, 0);
        check(centre.stream().anyMatch(span -> span.material().lithology() == Lithology.GRANITIC_INTRUSIVE), "intrusion reaches realized 3D field");
        check(program.column(100, 0).stream().noneMatch(span -> span.material().lithology() == Lithology.GRANITIC_INTRUSIVE), "finite body does not fill entire mountain");
    }

    private static void cancellation(CausalDryCompiler.Declaration d, CausalDryProgram program) {
        rejects(PlanningCancellation.Cancelled.class, () -> PlanningCancellation.run(() -> true,
                () -> CausalDryCompiler.compile(d)), "cancel before compile");
        var checkpoints = new AtomicInteger();
        rejects(PlanningCancellation.Cancelled.class, () -> PlanningCancellation.run(() -> checkpoints.incrementAndGet() > 50,
                () -> program.realize(0, 0)), "cancel partway through chunk with no partial artifact");
        check(program.realize(0, 0).rocks().size() == 256, "cancelled scratch does not poison retry");
        check(CausalDryCompiler.compile(d).fingerprint().equals(program.fingerprint()), "no cancelled cached program");
    }

    private static void geometryMatrix(CausalDryCompiler.Declaration declaration) {
        var random = new java.util.Random(0x50314f5241434c45L);
        var base = declaration.history();
        for (int run = 0; run < 12; run++) {
            var changes = new ArrayList<GeologicalFrame.Change>();
            for (int event = 0; event < 1 + run % 4; event++) changes.add(new GeologicalFrame.Fold(
                    "matrix/" + run + "/" + event, 30 + event, 20 + random.nextDouble() * 90,
                    1024 + random.nextDouble() * 2048, random.nextDouble() * Math.PI * 2));
            var history = new com.geolab.worldgen.geology.GeologicalHistory(base.parent(), base.layers(), base.intrusions(),
                    base.paleoSurfaceY(), new GeologicalFrame(changes), List.of(), List.of());
            var program = CausalDryCompiler.compile(with(declaration, history, declaration.outputDomain(),
                    declaration.stripping(), declaration.requiredCapabilities()));
            for (int x : new int[]{-7, -6, -1, 0, 5, 6, 7}) {
                int z = run % 2 == 0 ? -511 : 0;
                var ray = program.column(x, z);
                int next = TallWorldSpec.MIN_Y;
                for (var span : ray) {
                    check(span.minY() == next, "matrix gap-free intervals"); next = span.maxY() + 1;
                    for (int y = span.minY(); y <= span.maxY(); y++) check(span.material().equals(
                            history.sample(x + .5, y + .5, z + .5)), "matrix point/ray parity near intrusion and end effects");
                }
                check(next == program.solidTopY(x, z) + 1, "matrix causal roof termination");
            }
        }
    }

    private static void topologyBoundary(CausalDryCompiler.Declaration declaration) {
        var h = declaration.history();
        var frame = new GeologicalFrame(List.of(new GeologicalFrame.Fold("basin-x", 40, 240, 1024, 0),
                new GeologicalFrame.Fold("basin-z", 42, 80, 1024, Math.PI / 2)));
        var history = new com.geolab.worldgen.geology.GeologicalHistory(h.parent(), h.layers(), h.intrusions(),
                h.paleoSurfaceY(), frame, List.of(), List.of());
        var program = CausalDryCompiler.compile(with(declaration, history, declaration.outputDomain(),
                declaration.stripping(), declaration.requiredCapabilities()));
        var narrow = new com.geolab.worldgen.metre.StagedMetrePatch.Bounds(-288, -288, 65, 65);
        var belowThreshold = com.geolab.worldgen.metre.MetreCatchmentTopology.survey(narrow, declaration.seed(),
                (x,z) -> program.surfaceY(x + .5, z + .5), 4225);
        check(!belowThreshold.hasPotentialSink(1.5), "half-cell subthreshold relief cannot become a positive candidate");
        // 65 centres span only 31.5m from the sampled minimum to the nearer edge:
        // the relief is 1.49m, below the unchanged 1.5m necessary condition.
        var b = new com.geolab.worldgen.metre.StagedMetrePatch.Bounds(-289, -289, 67, 67);
        var reads = new AtomicInteger();
        var topology = com.geolab.worldgen.metre.MetreCatchmentTopology.survey(b, declaration.seed(),
                (x,z) -> { reads.incrementAndGet(); return program.surfaceY(x + .5, z + .5); }, 4489).compileRoutingOrder();
        check(reads.get() == 4489, "topology observes only its complete requested support");
        check(topology.hasPotentialSink(1.5), "causal fold surface supplies a real depression, not a basin label");
        var required = topology.forcingSupport(1.5, 3, false);
        check(required.candidateSinks() > 0 && required.requiredCells() > 0, "geometric candidate has complete in-window upstream partition");
        var guarded = topology.forcingSupport(1.5, 3, true);
        check(guarded.candidateSinks() == 0, "cut observation edge cannot masquerade as proven divide");
        for (int forcing = 0; forcing < 3; forcing++) {
            final double rainfall = forcing * .001;
            var accumulated = topology.accumulate((x,z) -> rainfall, (x,z) -> rainfall * .4, required);
            double total = 0;
            for (int i = 0; i < topology.cells(); i++) if (topology.receiver(i) < 0) total += accumulated.runoff(i);
            close(total, required.requiredCells() * rainfall * .4, "complete upstream supply counted exactly once");
        }
        check(reads.get() == 4489, "multiple climate scenarios never resample immutable causal bed");
        double[] bed = new double[topology.cells()];
        int seed = 0;
        for (int i = 0; i < bed.length; i++) {
            bed[i] = topology.bed(i);
            if (bed[i] < bed[seed]) seed = i;
        }
        var grid = new com.geolab.worldgen.v3.StaticBasinSolver.Grid(67, 67, b.minX(), b.minZ(), 1, bed);
        var unresolved = com.geolab.worldgen.v3.StaticBasinSolver.solve(grid, seed, new java.util.BitSet(),
                new com.geolab.worldgen.v3.StaticBasinSolver.WaterBudget(1, 0, bed[seed]));
        check(unresolved.state() == com.geolab.worldgen.v3.StaticBasinSolver.State.UNRESOLVED_BOUNDARY,
                "topology plus positive rain cannot invent a parent receiving boundary");
        close(unresolved.spillLevel(), topology.escape(seed), "independent D4 solver agrees on causal-bed escape");
    }

    private static void benchmark(CausalDryCompiler.Declaration d) {
        long start = System.nanoTime();
        var program = CausalDryCompiler.compile(d);
        long compilation = System.nanoTime() - start;
        for (int i = 0; i < 16; i++) program.realize(i - 8, 1);
        long[] samples = new long[32];
        long total = 0, intervals = 0;
        for (int i = 0; i < samples.length; i++) {
            start = System.nanoTime();
            var chunk = program.realize(i - 16, 2);
            samples[i] = System.nanoTime() - start; total += samples[i];
            for (var ray : chunk.rocks()) intervals += ray.size();
        }
        java.util.Arrays.sort(samples);
        System.out.println("CAUSAL_DRY_COST compile_ms=" + compilation / 1e6 + " requested_chunks=32"
                + " realized_columns=8192 regional_column_arrays=0 total_ms=" + total / 1e6
                + " p50_chunk_ms=" + samples[16] / 1e6 + " p95_chunk_ms=" + samples[30] / 1e6
                + " intervals=" + intervals + " full_mc_chunks_per_second=UNMEASURED relative_speedup=UNMEASURED");
    }

    static CausalDryCompiler.Declaration fixture(long seed, boolean stripping, boolean folds) {
        var support = new CausalDryCompiler.Domain(-1088, 1088, -576, 576);
        var output = new CausalDryCompiler.Domain(-1024, 1024, -512, 512);
        var layers = List.of(layer("country/" + seed + "/lower", -6000, 800, Lithology.SANDSTONE, 0, support.areaSquareMetres()),
                layer("country/" + seed + "/roof", 800, 2000, Lithology.MUDSTONE, 2, support.areaSquareMetres()));
        String id = "dike/" + seed;
        var box = new Box(-6, 6, -3000, 1600, -512, 512);
        var rock = new com.geolab.worldgen.geology.GeologicalMaterial(id, Lithology.GRANITIC_INTRUSIVE, id + "/emplaced-and-cooled",
                new Properties(2650, 0, 1e-10, .85, .18, "qa-granite"), new Structure(1, 0, 0, false, .0001, "qa-dike-normal"), "cooled");
        var dike = new Intrusion(id, box, new MagmaSupply(id + "/source", box.volume() * 2700, 2400, .71),
                new Accommodation(-6, 6, box.volume() / 2, box.volume() / 2, "prescribed-tensile-opening"),
                new Cooling(950, 150, 1e-6, 3.15576e13, 450, "finite-slab-teaching"), 10, 11, rock);
        var frame = folds ? new GeologicalFrame(List.of(new GeologicalFrame.Fold("fold-x", 40, 240, 1024, 0),
                new GeologicalFrame.Fold("fold-z", 42, 80, 2048, Math.PI / 2))) : GeologicalFrame.unchanged();
        var history = new com.geolab.worldgen.geology.GeologicalHistory(new Parent("qa-parent/" + seed,
                Set.of(Background.SEDIMENTARY, Background.INTRUSIVE), false, 32, 0), layers, List.of(dike), 2000,
                frame, List.of(), List.of());
        return new CausalDryCompiler.Declaration(seed, "post-stripping", history, support, output,
                new CausalDryCompiler.Stripping("prescribed-denudation", 50, stripping ? .1 : 0, 4000,
                        "finite-external-inventory/" + seed, 1e15), Set.of(CausalDryCompiler.Capability.ROCK, CausalDryCompiler.Capability.TERRAIN));
    }

    private static Layer layer(String id, double base, double top, Lithology type, int order, double area) {
        double porosity = .04, solids = (top - base) * area * (1 - porosity), cement = solids * .01, source = solids - cement;
        var sedimentation = new Sedimentation(id + "/supply", id + "/cement", source, cement, .38, porosity,
                source / (1 - .38), solids / (1 - porosity), 2650, "declared-qa-basin", order, order + 1);
        var material = new com.geolab.worldgen.geology.GeologicalMaterial(id, type, id + "/deposition-and-lithification",
                new Properties(2650, porosity, 1e-10, .7, .2, "qa-country"), new Structure(0, 1, 0, false, .0002, "qa-bedding"), "unmodified");
        return new Layer(id, base, top, material, sedimentation, area);
    }
    private static CausalDryCompiler.Declaration with(CausalDryCompiler.Declaration d,
            com.geolab.worldgen.geology.GeologicalHistory h, CausalDryCompiler.Domain domain,
            CausalDryCompiler.Stripping strip, Set<CausalDryCompiler.Capability> required) {
        return new CausalDryCompiler.Declaration(d.seed(), d.epoch(), h, d.historicalSupport(), domain, strip, required);
    }
    private static void close(double a, double b, String message) {
        check(Math.abs(a - b) <= 1e-12 * Math.max(1, Math.max(Math.abs(a), Math.abs(b))), message);
    }
    private static void check(boolean yes, String message) {
        assertions++; if (!yes) throw new AssertionError(message);
    }
    private static void rejects(Class<? extends Throwable> type, Runnable work, String message) {
        assertions++;
        try { work.run(); } catch (Throwable failure) {
            if (type.isInstance(failure)) return;
            throw new AssertionError(message + ": wrong failure", failure);
        }
        throw new AssertionError(message + ": accepted");
    }
}
