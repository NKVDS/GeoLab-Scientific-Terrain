package com.geolab.worldgen.causal;

import com.geolab.worldgen.contract.*;
import com.geolab.worldgen.geology.GeologicalChecks;
import com.geolab.worldgen.geology.GeologicalFrame;
import com.geolab.worldgen.geology.GeologicalHistory;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

/**
 * QA-only P1 executor, deliberately not registered in any saved production route.
 * The model is prescribed, volume-preserving vertical shear followed by uniform
 * vertical stripping to an explicitly finite external inventory. It predicts
 * neither tectonic stress nor erosion rate, drainage or sediment transport.
 * Unsupported histories fail before freezing rather than acquiring a fallback.
 */
public final class CausalDryCompiler {
    public static final String MODEL = "causal-dry-shear-stripping-v1";
    public static final String EXECUTOR = "causal-dry-query-compiler-v1";
    public static final String EVIDENCE = "causal-dry-analytic-closure-v1";
    private CausalDryCompiler() { }

    public enum Capability { ROCK, TERRAIN, WATER, SEDIMENT_TRANSPORT, GLACIER }

    /** Half-open absolute-coordinate rectangle, unrelated to chunk visitation order. */
    public record Domain(int minX, int maxX, int minZ, int maxZ) {
        public Domain {
            if (minX >= maxX || minZ >= maxZ || minX < -30_000_000 || maxX > 30_000_000
                    || minZ < -30_000_000 || maxZ > 30_000_000)
                throw new IllegalArgumentException("Invalid finite physical support");
        }
        public double areaSquareMetres() { return ((long) maxX - minX) * (double) ((long) maxZ - minZ); }
        public boolean contains(double x, double z) {
            return Double.isFinite(x) && Double.isFinite(z) && x >= minX && x < maxX && z >= minZ && z < maxZ;
        }
        boolean contains(Domain other) {
            return other.minX >= minX && other.maxX <= maxX
                    && other.minZ >= minZ && other.maxZ <= maxZ;
        }
    }

    /** Prescribed lowering, NOT a claimed stream-power/hydraulic solution. */
    public record Stripping(String id, int order, double rateMetresPerYear, double years,
                            String receiverId, double receiverCapacityKg) {
        public Stripping {
            text(id); text(receiverId);
            finite(rateMetresPerYear, years, receiverCapacityKg, rateMetresPerYear * years);
            if (order < 0 || rateMetresPerYear < 0 || years <= 0 || receiverCapacityKg < 0)
                throw new IllegalArgumentException("Invalid stripping boundary model");
        }
        public double thicknessMetres() { return rateMetresPerYear * years; }
    }

    public record Declaration(long seed, String epoch, GeologicalHistory history,
                              Domain historicalSupport, Domain outputDomain, Stripping stripping,
                              Set<Capability> requiredCapabilities) {
        public Declaration {
            text(epoch); Objects.requireNonNull(history); Objects.requireNonNull(historicalSupport);
            Objects.requireNonNull(outputDomain); Objects.requireNonNull(stripping);
            requiredCapabilities = Set.copyOf(requiredCapabilities);
        }
    }

    /** Receiver allocation belongs to this entire domain, never once per requested chunk. */
    public record Removal(String sourceUnit, double bulkM3, double solidM3, double massKg,
                          String receiverId, double unusedReceiverCapacityKg) { }

    public static CausalDryProgram compile(Declaration declaration) {
        Objects.requireNonNull(declaration);
        PlanningCancellation.checkpoint();
        var history = declaration.history();
        var domain = declaration.outputDomain();
        var strip = declaration.stripping();
        var world = TallWorldSpec.scientificBareRock();
        if (history.layers().size() > 64 || history.intrusions().size() > 64 || history.frame().changes().size() > 32)
            throw new IllegalArgumentException("P1 history exceeds bounded analytic admission");
        if (!declaration.requiredCapabilities().equals(Set.of(Capability.ROCK, Capability.TERRAIN)))
            throw new IllegalArgumentException("P1 implements dry rock/terrain only; no wet/global fallback");
        if (!GeologicalChecks.inspect(history).accepted())
            throw new IllegalArgumentException("History failed independent structural checks");
        if (!history.metamorphism().isEmpty() || !history.unconformities().isEmpty()
                || history.volcanism().isPresent())
            throw new IllegalArgumentException("P1 has no closure proof for this geological process");
        var roof = history.layers().getLast();
        if (history.paleoSurfaceY() != roof.topY())
            throw new IllegalArgumentException("Paleo surface must be the actual sourced roof");
        double cutY = history.paleoSurfaceY() - strip.thicknessMetres();
        double minimumSurface = cutY, maximumSurface = cutY, minimumBacktrace = world.minY();
        int lastOrder = history.layers().getLast().result().lithificationOrder();
        for (var change : history.frame().changes()) {
            PlanningCancellation.checkpoint();
            if (!(change instanceof GeologicalFrame.Fold fold))
                throw new IllegalArgumentException("P1 only proves height-independent vertical shear");
            // Math.sin is bounded by [-1,1]; round each interval operation outward.
            minimumSurface = Math.nextDown(minimumSurface - fold.amplitudeMetres());
            maximumSurface = Math.nextUp(maximumSurface + fold.amplitudeMetres());
            lastOrder = Math.max(lastOrder, fold.order());
        }
        for (var change : history.frame().changes().reversed()) {
            var fold = (GeologicalFrame.Fold) change;
            minimumBacktrace = Math.nextDown(minimumBacktrace - fold.amplitudeMetres());
        }
        finite(minimumSurface, maximumSurface, minimumBacktrace, cutY);
        if (cutY < roof.baseY())
            throw new IllegalArgumentException("P1 analytic removal must stay in the homogeneous roof unit");
        for (var intrusion : history.intrusions()) {
            PlanningCancellation.checkpoint();
            var body = intrusion.body();
            if (intrusion.kind() != GeologicalHistory.IntrusionKind.DIKE_X || body.maxY() > cutY)
                throw new IllegalArgumentException("P1 cannot close roof-cutting or vertically accommodating intrusions");
            var support = declaration.historicalSupport();
            if (body.minX() < support.minX() || body.maxX() > support.maxX()
                    || body.minZ() < support.minZ() || body.maxZ() > support.maxZ())
                throw new IllegalArgumentException("Intrusion exceeds declared historical support");
            lastOrder = Math.max(lastOrder, intrusion.coolingOrder());
        }
        if (strip.order() <= lastOrder)
            throw new IllegalArgumentException("Stripping must follow formation and deformation");
        double sourceMinX = domain.minX(), sourceMaxX = domain.maxX();
        for (var intrusion : history.intrusions().reversed()) {
            var accommodation = intrusion.accommodation();
            sourceMinX = Math.nextDown(sourceMinX - Math.max(0,
                    Math.max(accommodation.leftDisplacementX(), accommodation.rightDisplacementX())));
            sourceMaxX = Math.nextUp(sourceMaxX - Math.min(0,
                    Math.min(accommodation.leftDisplacementX(), accommodation.rightDisplacementX())));
        }
        double halo = Math.max(domain.minX() - sourceMinX, sourceMaxX - domain.maxX());
        if (!declaration.historicalSupport().contains(domain)
                || sourceMinX < declaration.historicalSupport().minX() || sourceMaxX > declaration.historicalSupport().maxX())
            throw new IllegalArgumentException("Country-rock backtracing exceeds sourced support");
        for (var layer : history.layers()) {
            if (layer.historicalAreaM2() != declaration.historicalSupport().areaSquareMetres())
                throw new IllegalArgumentException("Layer inventory area differs from physical source support");
        }
        if (minimumSurface < world.naturalMinY() || maximumSurface > world.naturalMaxY()
                || minimumBacktrace < history.layers().getFirst().baseY())
            throw new IllegalArgumentException("Analytic full-domain envelope is unsupported");
        var properties = roof.material().properties();
        if (properties.grainDensityKgM3() != roof.result().grainDensityKgM3())
            throw new IllegalArgumentException("Roof density disagrees with sourced mass");
        double bulk = domain.areaSquareMetres() * strip.thicknessMetres();
        double solid = bulk * (1 - properties.porosity());
        double mass = solid * properties.grainDensityKgM3();
        finite(bulk, solid, mass);
        if (mass > strip.receiverCapacityKg())
            throw new IllegalArgumentException("Finite denudation receiver is overdrawn");
        var removal = new Removal(roof.id(), bulk, solid, mass, strip.receiverId(), strip.receiverCapacityKg() - mass);
        var modules = new TreeMap<String, String>();
        modules.put("geology", GeologicalHistory.VERSION);
        if (!history.frame().changes().isEmpty()) modules.put("deformation", "prescribed-volume-preserving-shear-v1");
        if (strip.thicknessMetres() > 0) modules.put("denudation", "prescribed-uniform-vertical-stripping-v1");
        var recipe = ResolvedRecipe.resolve(WorldScope.REGIONAL_ALPINE, declaration.seed(), MODEL,
                "qa-only/" + EXECUTOR, modules, Map.of("history", history.fingerprint(),
                        "historical-support", declaration.historicalSupport().toString(),
                        "output-domain", domain.toString(), "epoch", declaration.epoch(),
                        "stripping", strip.toString(), "world", world.fingerprint(), "evidence", EVIDENCE));
        var layers = strip.thicknessMetres() > 0
                ? Set.of(PlanningLayer.L5, PlanningLayer.L4, PlanningLayer.L1)
                : Set.of(PlanningLayer.L5, PlanningLayer.L1);
        var facts = new ArrayList<WorldFacts.Fact>();
        facts.add(fact("history", PlanningLayer.L5, declaration, history.fingerprint(), "sha256"));
        facts.add(fact("surface-bounds", PlanningLayer.L1, declaration,
                minimumSurface + ":" + maximumSurface, "m"));
        if (strip.thicknessMetres() > 0)
            facts.add(fact("removed-solid", PlanningLayer.L4, declaration, removal.toString(), "kg,m3"));
        var boundary = new BoundaryContract("historical-continuation", EVIDENCE, PlanningLayer.L5,
                domain.toString(), declaration.epoch(), EVIDENCE, BoundaryContract.Status.SATISFIED,
                Map.of("historical-support", declaration.historicalSupport().toString(),
                        "maximum-country-backtrace-m", Double.toString(halo), "history", history.fingerprint()));
        var boundaries = new ArrayList<BoundaryContract>(List.of(boundary));
        if (strip.thicknessMetres() > 0) boundaries.add(new BoundaryContract("prescribed-external-removal", EVIDENCE,
                PlanningLayer.L4, domain.toString(), declaration.epoch(), EVIDENCE, BoundaryContract.Status.SATISFIED,
                Map.of("receiver", strip.receiverId(), "mass-kg", Double.toString(mass),
                        "capacity-kg", Double.toString(strip.receiverCapacityKg()),
                        "scope", "external-inventory-only/no-transport-or-hydraulic-claim")));
        var archetype = new TerrainArchetype("qa-causal-dry-shear", MODEL, "prescribed-dry-kinematics",
                layers, Set.of(), Set.of("qa-only", "no-hydrology", "not-complete-orogenesis"));
        var candidate = Candidate.of("causal-dry/" + domain, archetype, recipe.fingerprint(),
                DetectorPhase.D4_EXACT, new WorldFacts(facts), boundaries);
        var frozen = FrozenTerrainPlan.freeze(recipe, candidate,
                GateResult.forCandidate(candidate, GateResult.Outcome.PASS, List.of()));
        PlanningCancellation.checkpoint();
        return new CausalDryProgram(declaration, frozen, removal, minimumSurface, maximumSurface);
    }

    private static WorldFacts.Fact fact(String key, PlanningLayer layer, Declaration declaration,
                                         String value, String unit) {
        return new WorldFacts.Fact(key, EVIDENCE, layer, declaration.outputDomain().toString(),
                declaration.epoch(), EVIDENCE, unit, WorldFacts.Status.PRESENT, Optional.of(value));
    }
    private static void finite(double... values) {
        for (double value : values) if (!Double.isFinite(value)) throw new IllegalArgumentException("Nonfinite causal input");
    }
    private static void text(String value) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException("Missing causal identity");
    }
}
