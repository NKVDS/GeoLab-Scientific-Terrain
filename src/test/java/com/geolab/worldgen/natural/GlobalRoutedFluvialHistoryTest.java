package com.geolab.worldgen.natural;

import com.geolab.worldgen.natural.GlobalNaturalHistory.NodeKey;
import com.geolab.worldgen.natural.GlobalNaturalHistory.Source;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Independent finite-grid reference verifies the candidate split integrator.
 * The zero-rain, zero-stock outer plateau is fixture data, not a production wall. */
public final class GlobalRoutedFluvialHistoryTest {
    private static int checks;
    private static final double AREA = 64;
    private static final double SECONDS_PER_YEAR = SparseLandscapeEvolution.SECONDS_PER_YEAR;
    private static final SparseLandscapeEvolution.Parameters PARAMETERS =
            new SparseLandscapeEvolution.Parameters(.02, .08, .003, 0);
    private static final GlobalNaturalHistory.Limits FIXTURE_LIMITS =
            new GlobalNaturalHistory.Limits(20_000, 500_000, 100_000, 8_000_000, 20_000, 60_000);

    public static void main(String[] args) {
        if (args.length == 0 || !args[0].equals("production")) fixture();
        if (args.length == 0 || !args[0].equals("fixtures")) production();
        System.out.println("GLOBAL_ROUTED_FLUVIAL_HISTORY_TEST_OK checks=" + checks);
    }

    private static NodeKey key(long x, long z) { return new NodeKey(x, z); }
    private static List<NodeKey> box(int minX, int minZ, int maxX, int maxZ) {
        var result = new ArrayList<NodeKey>();
        for (int x = minX; x <= maxX; x++) for (int z = minZ; z <= maxZ; z++) result.add(key(x, z));
        return result;
    }
    private static Source bowl() {
        return new Source() {
            @Override public String fingerprint() { return "v2-reference-bowl-1"; }
            @Override public String hostFingerprint() { return "v2-reference-host-1"; }
            @Override public NaturalSparseParentPlan.NodeData node(NodeKey n) {
                double r = (double) n.x() * n.x() + (double) n.z() * n.z();
                double rock = 100 + Math.min(64, r) + (r < 64 ? .01 * (n.x() + n.z()) : 0);
                return new NaturalSparseParentPlan.NodeData(rock, r <= 4 ? .15 : 0, .2,
                        r < 49 ? 1 : 0, .5, PARAMETERS);
            }
        };
    }
    private static GlobalRoutedFluvialHistory.Recipe recipe() {
        return new GlobalRoutedFluvialHistory.Recipe("v2-reference-fixed-clock", 8,
                List.of(new GlobalRoutedFluvialHistory.Epoch("wet", 3, 1, true, true)),
                1, .02, .08, .2, .2, 100, .2, 1e-9);
    }
    private static GlobalRoutedFluvialHistory engine(Source source, GlobalRoutedFluvialHistory.Recipe recipe) {
        return new GlobalRoutedFluvialHistory(new NaturalSparseParentPlan.Identity(1, "v2-reference", "v2-recipe",
                source.hostFingerprint(), 1), source, recipe);
    }
    private static void fixture() {
        var source = bowl(); var model = engine(source, recipe());
        var left = box(-2, -2, 0, 2); var right = box(0, -2, 2, 2);
        var combined = box(-2, -2, 2, 2);
        var a = model.evaluate(left, FIXTURE_LIMITS); var b = model.evaluate(right, FIXTURE_LIMITS);
        var c = model.evaluate(combined, FIXTURE_LIMITS);
        complete(a); complete(b); complete(c);
        for (NodeKey n : left) equal(a.finalNodes().get(n), c.finalNodes().get(n), "left account changed result");
        for (NodeKey n : right) equal(b.finalNodes().get(n), c.finalNodes().get(n), "right account changed result");
        var reverse = new ArrayList<>(combined); Collections.reverse(reverse);
        equal(c.fingerprint(), model.evaluate(reverse, FIXTURE_LIMITS).fingerprint(), "request order changed identity");
        check(c.history().size() == 3 * combined.size(), "fixed clock not executed");
        check(c.solidBalance().detachedBedrockCubicMetres() > 0, "no bedrock detachment");
        check(c.solidBalance().depositedCubicMetres() > 0, "no funded deposition");
        check(c.transfers().stream().anyMatch(t -> t.kind() == GlobalRoutedFluvialHistory.TransferKind.STREAM_SOLID), "no stream transport");
        check(c.transfers().stream().anyMatch(t -> t.kind() == GlobalRoutedFluvialHistory.TransferKind.HILLSLOPE_SOLID), "no diffusion");
        for (var h : c.history()) {
            check(h.fluvialDischarge() >= 0 && h.finalWaterDischarge() >= 0, "negative discharge");
            check(h.step().durationYears() == 1, "candidate changed clock");
        }
        for (var step : c.balances()) {
            near(step.solid().residualCubicMetres(), 0, 1e-7, "step solid balance");
            near(step.water().residualCubicMetres(), 0, 1e-7, "step water balance");
        }
        reference(source, recipe(), c);
        var limited = model.evaluate(combined, new GlobalNaturalHistory.Limits(2, 100, 20, 100, 100, 60_000));
        check(limited.status() == GlobalRoutedFluvialHistory.Status.UNKNOWN
                && limited.reason() == GlobalRoutedFluvialHistory.UnknownReason.WORK_EXHAUSTED, "budget not enforced");
        check(limited.finalNodes().isEmpty() && limited.history().isEmpty() && limited.transfers().isEmpty(),
                "UNKNOWN leaked partial physical data");
        System.out.println("GLOBAL_ROUTED_V2_FIXTURE_OK checks=" + checks + " work=" + c.work());
    }

    private static void reference(Source source, GlobalRoutedFluvialHistory.Recipe recipe,
                                  GlobalRoutedFluvialHistory.Result actual) {
        var nodes = box(-24, -24, 24, 24);
        var input = new TreeMap<NodeKey, NaturalSparseParentPlan.NodeData>();
        var rock = new TreeMap<NodeKey, Double>(); var sediment = new TreeMap<NodeKey, Double>();
        for (NodeKey n : nodes) {
            var d = source.node(n); input.put(n, d); rock.put(n, d.bedrockYMetres());
            sediment.put(n, d.sedimentBulkThicknessMetres() * AREA * (1 - d.porosity()));
        }
        for (var step : recipe.steps()) {
            var demands = new TreeMap<NodeKey, Double>(); var changes = new TreeMap<NodeKey, Double>();
            for (NodeKey n : nodes) { demands.put(n, 0.0); changes.put(n, 0.0); }
            var faces = new TreeMap<GlobalNaturalHistory.FaceKey, Double>();
            for (NodeKey n : nodes) for (NodeKey a : GlobalNaturalHistory.neighbours(n))
                if (input.containsKey(a) && n.compareTo(a) < 0) {
                    double drop = height(n, rock, sediment, input) - height(a, rock, sediment, input);
                    NodeKey donor = drop >= 0 ? n : a;
                    double k1 = input.get(n).parameters().diffusivitySquareMetresPerYear();
                    double k2 = input.get(a).parameters().diffusivitySquareMetresPerYear();
                    double k = k1 == 0 || k2 == 0 ? 0 : 2 * Math.min(k1, k2) / (1 + Math.min(k1, k2) / Math.max(k1, k2));
                    double raw = k * drop * step.durationYears() * (1 - input.get(donor).porosity());
                    faces.put(GlobalNaturalHistory.FaceKey.between(n, a), raw);
                    demands.put(donor, demands.get(donor) + Math.abs(raw));
                }
            for (var face : faces.entrySet()) {
                NodeKey donor = face.getValue() >= 0 ? face.getKey().first() : face.getKey().second();
                NodeKey receiver = face.getValue() >= 0 ? face.getKey().second() : face.getKey().first();
                double moved = Math.abs(face.getValue()) * (demands.get(donor) > 0
                        ? Math.min(1, sediment.get(donor) / demands.get(donor)) : 1);
                changes.put(donor, changes.get(donor) - moved);
                changes.put(receiver, changes.get(receiver) + moved);
            }
            for (NodeKey n : nodes) sediment.put(n, sediment.get(n) + changes.get(n));
            var routes = routes(nodes, rock, sediment, input);
            var order = sorted(nodes, rock, sediment, input);
            var routeSlope = new TreeMap<NodeKey, Double>();
            for (NodeKey n : nodes) {
                NodeKey next = routes.get(n);
                routeSlope.put(n, next == null ? 0 :
                        (height(n, rock, sediment, input) - height(next, rock, sediment, input)) / 8);
            }
            var q = new TreeMap<NodeKey, Double>();
            for (NodeKey n : nodes) q.put(n, input.get(n).rainfallMetresPerYear() * step.rainfallMultiplier()
                    * AREA * input.get(n).runoffFraction() / SECONDS_PER_YEAR);
            for (NodeKey n : order) if (routes.get(n) != null) q.put(routes.get(n), q.get(routes.get(n)) + q.get(n));
            var mobile = new TreeMap<NodeKey, Double>();
            for (NodeKey n : nodes) {
                NodeKey next = routes.get(n); var data = input.get(n);
                double slope = routeSlope.get(n);
                double depth = step.streamErosion() && q.get(n) > data.parameters().minimumChannelDischargeCubicMetresPerSecond()
                        ? data.parameters().streamErodibility() * Math.sqrt(q.get(n)) * slope * step.durationYears() : 0;
                double soilDepth = Math.min(depth, sediment.get(n) / (AREA * (1 - data.porosity())));
                double soil = sediment.get(n) - Math.min(sediment.get(n), soilDepth * AREA * (1 - data.porosity()));
                double newRock = rock.get(n) - (depth - soilDepth);
                mobile.put(n, (rock.get(n) - newRock) * AREA + sediment.get(n) - soil);
                rock.put(n, newRock); sediment.put(n, soil);
            }
            for (NodeKey n : order) {
                NodeKey next = routes.get(n); var data = input.get(n);
                double slope = routeSlope.get(n);
                double capacity = next == null ? 0 : data.parameters().transportConcentration()
                        * q.get(n) * slope * step.durationYears() * SECONDS_PER_YEAR;
                double moved = Math.min(mobile.get(n), capacity);
                if (next != null) mobile.put(next, mobile.get(next) + moved);
                sediment.put(n, sediment.get(n) + mobile.get(n) - moved);
            }
        }
        for (var entry : actual.finalNodes().entrySet()) {
            near(entry.getValue().bedrockYMetres(), rock.get(entry.getKey()), 1e-10, "independent bedrock");
            near(entry.getValue().sedimentSolidCubicMetres(), sediment.get(entry.getKey()), 1e-8, "independent stock");
        }
    }

    private static double height(NodeKey n, Map<NodeKey, Double> rock, Map<NodeKey, Double> sediment,
                                 Map<NodeKey, NaturalSparseParentPlan.NodeData> input) {
        return rock.get(n) + sediment.get(n) / (AREA * (1 - input.get(n).porosity()));
    }
    private static List<NodeKey> sorted(List<NodeKey> nodes, Map<NodeKey, Double> rock,
                                        Map<NodeKey, Double> sediment, Map<NodeKey, NaturalSparseParentPlan.NodeData> input) {
        var sorted = new ArrayList<>(nodes);
        sorted.sort((a, b) -> {
            int c = Double.compare(height(b, rock, sediment, input), height(a, rock, sediment, input));
            return c == 0 ? a.compareTo(b) : c;
        });
        return sorted;
    }
    private static Map<NodeKey, NodeKey> routes(List<NodeKey> nodes, Map<NodeKey, Double> rock,
                                                  Map<NodeKey, Double> sediment, Map<NodeKey, NaturalSparseParentPlan.NodeData> input) {
        var result = new TreeMap<NodeKey, NodeKey>();
        for (NodeKey n : nodes) {
            NodeKey receiver = null; double best = 0;
            for (NodeKey a : GlobalNaturalHistory.neighbours(n)) if (input.containsKey(a)) {
                double drop = height(n, rock, sediment, input) - height(a, rock, sediment, input);
                if (drop > best || drop > 0 && drop == best && (receiver == null || a.compareTo(receiver) < 0)) {
                    receiver = a; best = drop;
                }
            }
            result.put(n, receiver);
        }
        return result;
    }
    private static void production() {
        long seed = 440088799599254137L; int spacing = 512;
        var field = new NaturalTerrainField(seed);
        var source = GlobalNaturalHistory.naturalSource(field, spacing,
                new SparseLandscapeEvolution.Parameters(.03, 2e-7, .001, .001), .5);
        var identity = new NaturalSparseParentPlan.Identity(seed, "production-global", "fixed-production-proposal",
                field.fingerprint(), 1);
        var model = new GlobalRoutedFluvialHistory(identity, source, GlobalRoutedFluvialHistory.Recipe.production(spacing));
        check(model.steps().size() == 50 && model.steps().get(49).elapsedYears() == 10_000,
                "production clock changed");
        var value = model.evaluate(List.of(key(-3, -2), key(-2, -2), key(-3, -1), key(-2, -1)),
                GlobalNaturalHistory.Limits.production());
        System.out.println("GLOBAL_ROUTED_V2_PRODUCTION status=" + value.status() + " reason=" + value.reason()
                + " detail=" + value.detail() + " work=" + value.work());
        complete(value);
        check(value.solidBalance().detachedBedrockCubicMetres() > 0,
                "Real seed has no executed erosion");
        check(value.transfers().stream().anyMatch(t -> t.kind() == GlobalRoutedFluvialHistory.TransferKind.STREAM_SOLID
                && t.cubicMetres() > 0), "Real seed has no executed transport");
    }
    private static void complete(GlobalRoutedFluvialHistory.Result r) {
        check(r.status() == GlobalRoutedFluvialHistory.Status.COMPLETE, "incomplete: " + r.reason() + ": " + r.detail());
    }
    private static void near(double a, double b, double tolerance, String detail) {
        check(Math.abs(a - b) <= tolerance, detail + ": " + a + " != " + b);
    }
    private static void equal(Object a, Object b, String detail) { check(java.util.Objects.equals(a, b), detail); }
    private static void check(boolean condition, String detail) { checks++; if (!condition) throw new AssertionError(detail); }
}
