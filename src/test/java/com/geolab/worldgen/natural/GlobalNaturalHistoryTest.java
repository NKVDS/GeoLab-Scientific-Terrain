package com.geolab.worldgen.natural;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.Executors;

public final class GlobalNaturalHistoryTest {
    private static int checks;
    private static final GlobalNaturalHistory.Limits ALLOWANCE = new GlobalNaturalHistory.Limits(20_000, 500_000, 100_000, 8_000_000, 20_000, 60_000);
    private static final SparseLandscapeEvolution.Parameters PARAMETERS = new SparseLandscapeEvolution.Parameters(.02, .08, .003, 0);

    public static void main(String[] args) {
        if (args.length == 0 || !args[0].equals("production")) fixtures();
        if (args.length == 0 || !args[0].equals("fixtures")) production();
        System.out.println("GLOBAL_NATURAL_HISTORY_TEST_OK checks=" + checks);
    }

    private static GlobalNaturalHistory.NodeKey key(long x, long z) { return new GlobalNaturalHistory.NodeKey(x, z); }
    private static GlobalNaturalHistory.Recipe recipe(double dt, double years) {
        return new GlobalNaturalHistory.Recipe("fixture-fixed-clock", 8,
                List.of(new GlobalNaturalHistory.Epoch("fixture", years, 1, true, true)), dt, .02, .08, .2, .2, 100, .2, 1e-9);
    }
    private static GlobalNaturalHistory.Source bowl(long seed, long changedX, double extraRain) {
        return new GlobalNaturalHistory.Source() {
            @Override public String fingerprint() { return "bowl/" + seed + "/" + changedX + "/" + extraRain; }
            @Override public String hostFingerprint() { return "bowl-host/" + seed; }
            @Override public NaturalSparseParentPlan.NodeData node(GlobalNaturalHistory.NodeKey n) {
                double radius = (double) n.x() * n.x() + (double) n.z() * n.z();
                double rock = 100 + Math.min(64, radius) + (radius < 64 ? .01 * (n.x() + seed % 3 * n.z()) : 0);
                double soil = radius <= 4 ? .15 : 0;
                double rain = radius < 49 ? 1 : 0;
                if (n.x() == changedX && n.z() == 0) rain += extraRain;
                return new NaturalSparseParentPlan.NodeData(rock, soil, .2, rain, .5, PARAMETERS);
            }
        };
    }
    private static GlobalNaturalHistory engine(GlobalNaturalHistory.Source source, GlobalNaturalHistory.Recipe recipe) {
        var identity = new NaturalSparseParentPlan.Identity(1, "test-global", "test-recipe", source.hostFingerprint(), 1);
        return new GlobalNaturalHistory(identity, source, recipe);
    }
    private static List<GlobalNaturalHistory.NodeKey> box(int minX, int minZ, int maxX, int maxZ) {
        var result = new ArrayList<GlobalNaturalHistory.NodeKey>();
        for (int x = minX; x <= maxX; x++) for (int z = minZ; z <= maxZ; z++) result.add(key(x, z));
        return result;
    }
    private static void fixtures() {
        var source = bowl(1, 999, 0); var model = engine(source, recipe(1, 3));
        var left = box(-2, -2, 0, 2); var right = box(0, -2, 2, 2); var combined = box(-2, -2, 2, 2);
        var a = model.evaluate(left, ALLOWANCE); var b = model.evaluate(right, ALLOWANCE); var c = model.evaluate(combined, ALLOWANCE);
        complete(a); complete(b); complete(c);
        for (var n : left) equal(a.finalNodes().get(n), c.finalNodes().get(n), "Combined request changes left node");
        for (var n : right) equal(b.finalNodes().get(n), c.finalNodes().get(n), "Combined request changes right node");
        var reverse = new ArrayList<>(combined); Collections.reverse(reverse);
        equal(c.fingerprint(), model.evaluate(reverse, ALLOWANCE).fingerprint(), "Observation order changes physical identity");
        equal(c.fingerprint(), model.evaluate(combined, new GlobalNaturalHistory.Limits(30_000, 600_000, 120_000, 9_000_000, 30_000, 60_000)).fingerprint(), "Sufficient budget changes physics");
        var receipt = new TreeMap<String, GlobalNaturalHistory.FaceTransfer>();
        for (var transfer : c.transfers()) check(receipt.put(transfer.id(), transfer) == null, "Duplicate executed receipt");
        for (var transfer : a.transfers()) if (receipt.containsKey(transfer.id())) equal(transfer, receipt.get(transfer.id()), "Same face changes with observation");
        var localReceipt = new TreeMap<String, GlobalNaturalHistory.LocalStepReceipt>();
        for (var local : c.localStepReceipts()) check(localReceipt.put(local.id(), local) == null, "Duplicate local stock receipt");
        for (var local : a.localStepReceipts()) equal(local, localReceipt.get(local.id()), "Same local stock changes with observation");
        for (var local : b.localStepReceipts()) equal(local, localReceipt.get(local.id()), "Same right local stock changes with observation");
        check(c.localStepReceipts().size() == c.history().size() * GlobalNaturalHistory.LocalProcess.values().length, "Executed zero local amounts omitted");
        close(c.localStepReceipts().stream().filter(r -> r.kind() == GlobalNaturalHistory.LocalProcess.BEDROCK_DETACHMENT)
                .mapToDouble(GlobalNaturalHistory.LocalStepReceipt::cubicMetres).sum(), c.solidBalance().detachedBedrockCubicMetres(), 1e-7, "Local bedrock receipts not ledger-bound");
        close(c.localStepReceipts().stream().filter(r -> r.kind() == GlobalNaturalHistory.LocalProcess.RAINFALL_INPUT)
                .mapToDouble(GlobalNaturalHistory.LocalStepReceipt::cubicMetres).sum(), c.waterBalance().rainfallCubicMetres(), 1e-7, "Local rain receipts not ledger-bound");
        boolean forged = false;
        var local = c.localStepReceipts().get(0);
        try { new GlobalNaturalHistory.LocalStepReceipt("forged", local.parentFingerprint(), local.recipeFingerprint(), local.epochId(),
                local.step(), local.node(), local.kind(), local.cubicMetres()); }
        catch (IllegalArgumentException expected) { forged = true; }
        check(forged, "Local receipt identity not validated");
        equal(c.localStepReceipts().get(0), c.history().get(0).localStepReceipt(c.parentFingerprint(), c.recipeFingerprint(), local.kind()),
                "Lazy local receipt differs from direct access");
        boolean immutable = false;
        try { c.localStepReceipts().clear(); } catch (UnsupportedOperationException expected) { immutable = true; }
        check(immutable, "Consumer changed local receipt view");
        check(a.solidBalance().importedCubicMetres() + a.solidBalance().exportedCubicMetres() > 0, "No actual boundary solid account");
        check(a.waterBalance().importedCubicMetres() + a.waterBalance().exportedCubicMetres() > 0, "No actual boundary water account");
        check(c.solidBalance().detachedBedrockCubicMetres() > 0, "No erosion");
        check(c.solidBalance().depositedCubicMetres() > 0, "No funded deposition");
        check(c.transfers().stream().anyMatch(t -> t.kind() == GlobalNaturalHistory.TransferKind.HILLSLOPE_SOLID && t.cubicMetres() > 0), "No actual diffusion");
        check(c.transfers().stream().anyMatch(t -> t.kind() == GlobalNaturalHistory.TransferKind.HILLSLOPE_SOLID && t.signedCubicMetres() < 0), "No signed reverse diffusion receipt");
        check(c.transfers().stream().anyMatch(t -> t.kind() == GlobalNaturalHistory.TransferKind.STREAM_SOLID && t.cubicMetres() > 0), "No actual transport");
        for (var balance : c.balances()) { close(balance.solid().residualCubicMetres(), 0, 1e-7, "Epoch solid conservation"); close(balance.water().residualCubicMetres(), 0, 1e-7, "Epoch water conservation"); }
        close(c.solidBalance().residualCubicMetres(), 0, 1e-7, "Whole solid conservation");
        close(c.waterBalance().residualCubicMetres(), 0, 1e-7, "Whole water conservation");
        var limited = model.evaluate(combined, new GlobalNaturalHistory.Limits(2, 100, 20, 100, 100, 60_000));
        check(limited.status() == GlobalNaturalHistory.Status.UNKNOWN && limited.reason() == GlobalNaturalHistory.UnknownReason.WORK_EXHAUSTED, "Fixed node budget not enforced");
        check(limited.initialNodes().isEmpty() && limited.finalNodes().isEmpty() && limited.history().isEmpty() && limited.transfers().isEmpty(), "UNKNOWN leaks partial physical output");
        check(limited.localStepReceipts().isEmpty(), "UNKNOWN leaks local stock receipts");
        var outside = engine(bowl(1, 999, 10), recipe(1, 3)).evaluate(combined, ALLOWANCE); complete(outside);
        for (var n : combined) geometryEqual(c.finalNodes().get(n), outside.finalNodes().get(n), "Outside closure perturbation changes result");
        var upstream = engine(bowl(1, 4, 10), recipe(1, 3)).evaluate(combined, ALLOWANCE); complete(upstream);
        check(upstream.waterBalance().finalStoredCubicMetres() > c.waterBalance().finalStoredCubicMetres(), "Actual upstream rainfall has no accounted effect");
        for (long seed : new long[] {2, 3}) { var value = engine(bowl(seed, 999, 0), recipe(1, 3)).evaluate(combined, ALLOWANCE); complete(value); }
        close(key(-1, -1).xMetres(8), -4, 0, "Negative cell centre");
        for (var n : c.finalNodes().values()) close(n.areaSquareMetres(), 64, 0, "Observer truncated global area");
        reference(source, recipe(1, 3), c);
        applicability(source);
        clockBounds();
        emptyStockOverflow();
        reverseRouteDemand();
        flatSinkAndTinyUpstream();
        remoteMaterialSupply();
        changingReceiver();
        iterativeRiver();
        concurrentRequests(model, combined, reverse, c);
        System.out.println("GLOBAL_HISTORY_FIXTURE_OK checks=" + checks + " fingerprint=" + c.fingerprint() + " work=" + c.work());
    }

    /** Independently materialized fixed-clock reference. Its outer plateau is
     * zero-rain/zero-soil and all outgoing demand there is zero; the comparison
     * interior is farther than the finite diffusion radius from that rim. */
    private static void reference(GlobalNaturalHistory.Source source, GlobalNaturalHistory.Recipe recipe, GlobalNaturalHistory.Result actual) {
        var nodes = box(-24, -24, 24, 24); var input = new TreeMap<GlobalNaturalHistory.NodeKey, NaturalSparseParentPlan.NodeData>();
        var rock = new TreeMap<GlobalNaturalHistory.NodeKey, Double>(); var sediment = new TreeMap<GlobalNaturalHistory.NodeKey, Double>();
        var water = new TreeMap<GlobalNaturalHistory.NodeKey, Double>(); var expectedTransfers = new TreeMap<String, Double>();
        var actualSteps = new TreeMap<String, GlobalNaturalHistory.NodeStep>();
        for (var history : actual.history()) actualSteps.put(history.step().index() + "/" + history.key().id(), history);
        double area = 64;
        for (var n : nodes) {
            var d = source.node(n); input.put(n, d); rock.put(n, d.bedrockYMetres());
            sediment.put(n, d.sedimentBulkThicknessMetres() * area * (1 - d.porosity())); water.put(n, source.initialStoredWaterCubicMetres(n));
        }
        for (var step : recipe.steps()) {
            var changes = new TreeMap<GlobalNaturalHistory.NodeKey, Double>(); var demands = new TreeMap<GlobalNaturalHistory.NodeKey, Double>();
            for (var n : nodes) { changes.put(n, 0.0); demands.put(n, 0.0); }
            var faces = new TreeMap<GlobalNaturalHistory.FaceKey, Double>();
            for (var n : nodes) for (var other : GlobalNaturalHistory.neighbours(n)) if (input.containsKey(other) && n.compareTo(other) < 0) {
                double drop = height(n, rock, sediment, input, area) - height(other, rock, sediment, input, area);
                var donor = drop >= 0 ? n : other;
                double volume = .02 * drop * step.durationYears() * (1 - input.get(donor).porosity());
                faces.put(GlobalNaturalHistory.FaceKey.between(n, other), volume); demands.put(donor, demands.get(donor) + Math.abs(volume));
            }
            for (var f : faces.entrySet()) {
                var donor = f.getValue() >= 0 ? f.getKey().first() : f.getKey().second(); var receiver = f.getValue() >= 0 ? f.getKey().second() : f.getKey().first();
                double volume = Math.abs(f.getValue()) * (demands.get(donor) > 0 ? Math.min(1, sediment.get(donor) / demands.get(donor)) : 1);
                changes.put(donor, changes.get(donor) - volume); changes.put(receiver, changes.get(receiver) + volume);
                expectedTransfer(expectedTransfers, actual, step, GlobalNaturalHistory.TransferKind.HILLSLOPE_SOLID,
                        f.getKey(), Math.copySign(volume, f.getValue()));
            }
            for (var n : nodes) sediment.put(n, sediment.get(n) + changes.get(n));
            var r0 = routes(nodes, rock, sediment, input, area); var q0 = discharge(nodes, r0, rock, sediment, input, area);
            var preCutHeight = new TreeMap<GlobalNaturalHistory.NodeKey, Double>();
            for (var n : nodes) preCutHeight.put(n, height(n, rock, sediment, input, area));
            var mobile = new TreeMap<GlobalNaturalHistory.NodeKey, Double>();
            var detached = new TreeMap<GlobalNaturalHistory.NodeKey, Double>(); var entrained = new TreeMap<GlobalNaturalHistory.NodeKey, Double>();
            var deposited = new TreeMap<GlobalNaturalHistory.NodeKey, Double>();
            for (var n : nodes) {
                double slope = r0.get(n) == null ? 0 : (preCutHeight.get(n) - preCutHeight.get(r0.get(n))) / 8;
                double depth = .08 * Math.sqrt(q0.get(n)) * slope * step.durationYears(); double soilDepth = Math.min(depth, sediment.get(n) / (area * .8));
                double soil = sediment.get(n) - Math.min(sediment.get(n), soilDepth * area * .8); double oldRock = rock.get(n), newRock = oldRock - (depth - soilDepth);
                detached.put(n, (oldRock - newRock) * area); entrained.put(n, sediment.get(n) - soil);
                mobile.put(n, detached.get(n) + entrained.get(n)); sediment.put(n, soil); rock.put(n, newRock);
            }
            var r1 = routes(nodes, rock, sediment, input, area); var q1 = discharge(nodes, r1, rock, sediment, input, area); var order = sorted(nodes, rock, sediment, input, area);
            for (var n : order) {
                var next = r1.get(n); double slope = next == null ? 0 : (height(n, rock, sediment, input, area) - height(next, rock, sediment, input, area)) / 8;
                double moved = Math.min(mobile.get(n), .003 * q1.get(n) * slope * step.durationYears() * SparseLandscapeEvolution.SECONDS_PER_YEAR);
                if (next != null) mobile.put(next, mobile.get(next) + moved);
                deposited.put(n, mobile.get(n) - moved); sediment.put(n, sediment.get(n) + deposited.get(n));
                if (next != null) {
                    var face = GlobalNaturalHistory.FaceKey.between(n, next);
                    expectedTransfer(expectedTransfers, actual, step, GlobalNaturalHistory.TransferKind.STREAM_SOLID, face,
                            n.equals(face.first()) ? moved : -moved);
                }
            }
            var r2 = routes(nodes, rock, sediment, input, area); var q2 = discharge(nodes, r2, rock, sediment, input, area);
            for (var n : nodes) {
                if (r2.get(n) == null) water.put(n, water.get(n) + q2.get(n) * step.durationYears() * SparseLandscapeEvolution.SECONDS_PER_YEAR);
                else {
                    var face = GlobalNaturalHistory.FaceKey.between(n, r2.get(n));
                    double volume = q2.get(n) * step.durationYears() * SparseLandscapeEvolution.SECONDS_PER_YEAR;
                    expectedTransfer(expectedTransfers, actual, step, GlobalNaturalHistory.TransferKind.ROUTED_WATER, face,
                            n.equals(face.first()) ? volume : -volume);
                }
                if (!actual.accountDomain().contains(n)) continue;
                var history = actualSteps.get(step.index() + "/" + n.id());
                equal(history.receiverBeforeCut(), r0.get(n), "Independent reference route before cut");
                equal(history.receiverAfterCut(), r1.get(n), "Independent reference route after cut");
                equal(history.receiverFinal(), r2.get(n), "Independent reference final route");
                close(history.dischargeBeforeCut(), q0.get(n), 1e-18, "Independent reference Q0");
                close(history.dischargeAfterCut(), q1.get(n), 1e-18, "Independent reference Q1");
                close(history.dischargeFinal(), q2.get(n), 1e-18, "Independent reference Q2");
                close(history.after().bedrockYMetres(), rock.get(n), 1e-10, "Independent reference step bedrock");
                close(history.after().sedimentSolidCubicMetres(), sediment.get(n), 1e-8, "Independent reference step stock");
                close(history.after().storedWaterCubicMetres(), water.get(n), 1e-8, "Independent reference step sink water");
                for (var kind : GlobalNaturalHistory.LocalProcess.values()) {
                    double rain = input.get(n).rainfallMetresPerYear() * step.rainfallMultiplier() * area * step.durationYears();
                    double expected = switch (kind) {
                        case BEDROCK_DETACHMENT -> detached.get(n);
                        case SEDIMENT_ENTRAINMENT -> entrained.get(n);
                        case SOLID_DEPOSITION -> deposited.get(n);
                        case RAINFALL_INPUT -> rain;
                        case NON_RUNOFF_LOSS -> rain * (1 - input.get(n).runoffFraction());
                    };
                    close(history.localStepReceipt(actual.parentFingerprint(), actual.recipeFingerprint(), kind).cubicMetres(), expected,
                            1e-8, "Independent normalized local receipt " + kind);
                }
            }
        }
        for (var entry : actual.finalNodes().entrySet()) {
            close(entry.getValue().bedrockYMetres(), rock.get(entry.getKey()), 1e-10, "Independent reference bedrock");
            close(entry.getValue().sedimentSolidCubicMetres(), sediment.get(entry.getKey()), 1e-8, "Independent reference stock");
        }
        var normalized = new TreeMap<String, Double>();
        for (var transfer : actual.transfers()) normalized.put(transferKey(transfer.step(), transfer.kind(), transfer.face()), transfer.signedCubicMetres());
        equal(normalized.keySet(), expectedTransfers.keySet(), "Independent normalized face receipt identities");
        for (var transfer : expectedTransfers.entrySet()) close(normalized.get(transfer.getKey()), transfer.getValue(), 1e-8,
                "Independent normalized signed face receipt " + transfer.getKey());
    }
    private static String transferKey(int step, GlobalNaturalHistory.TransferKind kind, GlobalNaturalHistory.FaceKey face) {
        return step + "/" + kind + "/" + face.id();
    }
    private static void expectedTransfer(Map<String, Double> target, GlobalNaturalHistory.Result actual, GlobalNaturalHistory.Step step,
                                         GlobalNaturalHistory.TransferKind kind, GlobalNaturalHistory.FaceKey face, double signed) {
        if (signed != 0 && (actual.accountDomain().contains(face.first()) || actual.accountDomain().contains(face.second())))
            check(target.put(transferKey(step.index(), kind, face), signed) == null, "Independent reference duplicates a face receipt");
    }
    private static double height(GlobalNaturalHistory.NodeKey n, Map<GlobalNaturalHistory.NodeKey, Double> rock, Map<GlobalNaturalHistory.NodeKey, Double> sediment,
                                 Map<GlobalNaturalHistory.NodeKey, NaturalSparseParentPlan.NodeData> input, double area) {
        return rock.get(n) + sediment.get(n) / (area * (1 - input.get(n).porosity()));
    }
    private static List<GlobalNaturalHistory.NodeKey> sorted(List<GlobalNaturalHistory.NodeKey> nodes, Map<GlobalNaturalHistory.NodeKey, Double> rock,
                                                            Map<GlobalNaturalHistory.NodeKey, Double> sediment, Map<GlobalNaturalHistory.NodeKey, NaturalSparseParentPlan.NodeData> input, double area) {
        var order = new ArrayList<>(nodes); order.sort((a, b) -> { int c = Double.compare(height(b, rock, sediment, input, area), height(a, rock, sediment, input, area)); return c == 0 ? a.compareTo(b) : c; }); return order;
    }
    private static Map<GlobalNaturalHistory.NodeKey, GlobalNaturalHistory.NodeKey> routes(List<GlobalNaturalHistory.NodeKey> nodes, Map<GlobalNaturalHistory.NodeKey, Double> rock,
                                                                                         Map<GlobalNaturalHistory.NodeKey, Double> sediment, Map<GlobalNaturalHistory.NodeKey, NaturalSparseParentPlan.NodeData> input, double area) {
        var routes = new TreeMap<GlobalNaturalHistory.NodeKey, GlobalNaturalHistory.NodeKey>();
        for (var n : nodes) { double best = 0; GlobalNaturalHistory.NodeKey receiver = null;
            for (var a : GlobalNaturalHistory.neighbours(n)) if (input.containsKey(a)) { double d = height(n, rock, sediment, input, area) - height(a, rock, sediment, input, area); if (d > best) { best = d; receiver = a; } }
            routes.put(n, receiver);
        }
        return routes;
    }
    private static Map<GlobalNaturalHistory.NodeKey, Double> discharge(List<GlobalNaturalHistory.NodeKey> nodes, Map<GlobalNaturalHistory.NodeKey, GlobalNaturalHistory.NodeKey> routes,
                                                                     Map<GlobalNaturalHistory.NodeKey, Double> rock, Map<GlobalNaturalHistory.NodeKey, Double> sediment, Map<GlobalNaturalHistory.NodeKey, NaturalSparseParentPlan.NodeData> input, double area) {
        var q = new TreeMap<GlobalNaturalHistory.NodeKey, Double>();
        for (var n : nodes) q.put(n, input.get(n).rainfallMetresPerYear() * .5 * area / SparseLandscapeEvolution.SECONDS_PER_YEAR);
        for (var n : sorted(nodes, rock, sediment, input, area)) if (routes.get(n) != null) q.put(routes.get(n), q.get(routes.get(n)) + q.get(n));
        return q;
    }
    private static void applicability(GlobalNaturalHistory.Source source) {
        var low = new GlobalNaturalHistory.Recipe("low-qcap", 8, List.of(new GlobalNaturalHistory.Epoch("q", 1, 1, true, true)), 1, .02, .08, .2, .2, 1e-10, .2, 1e-9);
        var result = engine(source, low).evaluate(List.of(key(0, 0)), ALLOWANCE);
        check(result.status() == GlobalNaturalHistory.Status.UNKNOWN && result.reason() == GlobalNaturalHistory.UnknownReason.APPLICABILITY_EXCEEDED, "Qcap clipped or ignored");
        check(result.finalNodes().isEmpty(), "Inapplicable Q leaked geometry");
        boolean invalidClock = false;
        try { recipe(1000, 1000); } catch (IllegalArgumentException expected) { invalidClock = true; }
        check(invalidClock, "Recipe accepted unstable fixed clock");
    }

    private static void clockBounds() {
        boolean rejected = false;
        try {
            new GlobalNaturalHistory.Recipe("aggregate-clock", 8, List.of(
                    new GlobalNaturalHistory.Epoch("first", 600_001, 0, false, false),
                    new GlobalNaturalHistory.Epoch("second", 400_000, 0, false, false)),
                    1, 0, 0, 0, 0, 1, .2, 1e-9);
        } catch (IllegalArgumentException expected) { rejected = true; }
        check(rejected, "Aggregate epoch clock bypassed fixed step allowance");
        rejected = false;
        try {
            new GlobalNaturalHistory.Recipe("overflow-clock", 8, List.of(
                    new GlobalNaturalHistory.Epoch("first", 1e308, 0, false, false),
                    new GlobalNaturalHistory.Epoch("second", 1e308, 0, false, false)),
                    1e308, 0, 0, 0, 0, 1, .2, 1e-9);
        } catch (IllegalArgumentException expected) { rejected = true; }
        check(rejected, "Aggregate epoch duration overflowed fixed clock");
    }

    private static void emptyStockOverflow() {
        var parameters = new SparseLandscapeEvolution.Parameters(1e305, 0, 0, 0);
        var source = new GlobalNaturalHistory.Source() {
            @Override public String fingerprint() { return "empty-stock-raw-overflow"; }
            @Override public String hostFingerprint() { return "empty-stock-raw-overflow-host"; }
            @Override public NaturalSparseParentPlan.NodeData node(GlobalNaturalHistory.NodeKey n) {
                return new NaturalSparseParentPlan.NodeData(n.x() == 0 && n.z() == 0 ? 3000 : 1000, 0, 0, 0, 0, parameters);
            }
        };
        var recipe = new GlobalNaturalHistory.Recipe("empty-stock-overflow", 512,
                List.of(new GlobalNaturalHistory.Epoch("overflow", 1e-302, 0, true, false)),
                1e-302, 1e305, 0, 0, 0, 1, .2, 1e-9);
        var result = engine(source, recipe).evaluate(List.of(key(0, 0)), ALLOWANCE);
        check(result.status() == GlobalNaturalHistory.Status.UNKNOWN
                && result.reason() == GlobalNaturalHistory.UnknownReason.NONFINITE_OR_UNBALANCED,
                "Empty donor stock hid nonfinite raw diffusion");
        check(result.initialNodes().isEmpty() && result.finalNodes().isEmpty()
                && result.history().isEmpty() && result.transfers().isEmpty(), "Overflow leaked partial physical output");
    }

    /** Isolate physical Q demand from the separately required account-face
     * receipt routes. An eager lower-neighbour ROUTE would read distance two. */
    private static void reverseRouteDemand() {
        var demanded = new HashSet<GlobalNaturalHistory.NodeKey>();
        var source = new GlobalNaturalHistory.Source() {
            @Override public String fingerprint() { return "lower-route-stencil-must-not-be-demanded"; }
            @Override public String hostFingerprint() { return "reverse-route-demand-host"; }
            @Override public NaturalSparseParentPlan.NodeData node(GlobalNaturalHistory.NodeKey n) {
                demanded.add(n);
                if (Math.abs(n.x()) + Math.abs(n.z()) > 1) throw new AssertionError("Dead lower-neighbour route stencil demanded: " + n);
                return new NaturalSparseParentPlan.NodeData(n.equals(key(0, 0)) ? 100 : 99, 0, 0, 1, .5,
                        new SparseLandscapeEvolution.Parameters(0, 0, 0, 0));
            }
        };
        var recipe = new GlobalNaturalHistory.Recipe("reverse-route-demand", 8,
                List.of(new GlobalNaturalHistory.Epoch("route", 1, 1, false, false)), 1, 0, 0, 0, 0, 100, .2, 1e-9);
        double q = (Double) evaluateStage(engine(source, recipe), "Q0", 0, key(0, 0));
        close(q, 32 / SparseLandscapeEvolution.SECONDS_PER_YEAR, 0, "Lower neighbours falsely supply discharge");
        var expected = new HashSet<>(GlobalNaturalHistory.neighbours(key(0, 0))); expected.add(key(0, 0));
        equal(demanded, expected, "Initial reverse route demand is not the exact five-node geometry stencil");
    }

    private static Object evaluateStage(GlobalNaturalHistory model, String operation, int step, GlobalNaturalHistory.NodeKey node) {
        try {
            Class<?> opClass = Class.forName(GlobalNaturalHistory.class.getName() + "$Op");
            var opField = opClass.getField(operation); opField.setAccessible(true); Object op = opField.get(null);
            Class<?> keyClass = Class.forName(GlobalNaturalHistory.class.getName() + "$Key");
            var keyConstructor = keyClass.getDeclaredConstructor(int.class, opClass, GlobalNaturalHistory.NodeKey.class);
            keyConstructor.setAccessible(true); Object stage = keyConstructor.newInstance(step, op, node);
            Class<?> evaluationClass = Class.forName(GlobalNaturalHistory.class.getName() + "$Evaluation");
            var constructor = evaluationClass.getDeclaredConstructor(GlobalNaturalHistory.class, GlobalNaturalHistory.Limits.class);
            constructor.setAccessible(true); Object evaluation = constructor.newInstance(model, ALLOWANCE);
            var evaluate = evaluationClass.getDeclaredMethod("evaluate", keyClass); evaluate.setAccessible(true);
            return evaluate.invoke(evaluation, stage);
        } catch (java.lang.reflect.InvocationTargetException failed) {
            if (failed.getCause() instanceof AssertionError assertion) throw assertion;
            throw new AssertionError("Physical stage probe failed", failed.getCause());
        } catch (ReflectiveOperationException failed) {
            throw new AssertionError("Physical stage probe unavailable", failed);
        }
    }

    private static void flatSinkAndTinyUpstream() {
        var parameters = new SparseLandscapeEvolution.Parameters(0, 0, 0, 0);
        var flat = new GlobalNaturalHistory.Source() {
            @Override public String fingerprint() { return "flat-local-sink"; }
            @Override public String hostFingerprint() { return "nonpositive-drop-host"; }
            @Override public NaturalSparseParentPlan.NodeData node(GlobalNaturalHistory.NodeKey n) {
                return new NaturalSparseParentPlan.NodeData(100, 0, 0, 1, .5, parameters);
            }
        };
        var recipe = new GlobalNaturalHistory.Recipe("nonpositive-drop", 8,
                List.of(new GlobalNaturalHistory.Epoch("route", 1, 1, false, false)), 1, 0, 0, 0, 0, 100, .2, 1e-9);
        var sink = engine(flat, recipe).evaluate(List.of(key(0, 0)), ALLOWANCE); complete(sink);
        close(sink.finalNodes().get(key(0, 0)).storedWaterCubicMetres(), 32 / SparseLandscapeEvolution.SECONDS_PER_YEAR
                * SparseLandscapeEvolution.SECONDS_PER_YEAR, 0, "Equal-height exclusions lost local sink water");
        check(sink.transfers().isEmpty(), "Flat neighbours created routed transfers");
        double tinyRain = 1e-13;
        var tiny = new GlobalNaturalHistory.Source() {
            @Override public String fingerprint() { return "one-ulp-positive-upstream"; }
            @Override public String hostFingerprint() { return flat.hostFingerprint(); }
            @Override public NaturalSparseParentPlan.NodeData node(GlobalNaturalHistory.NodeKey n) {
                double height = n.equals(key(0, 0)) || Math.abs(n.x()) + Math.abs(n.z()) == 1 ? 100 : 101;
                if (n.equals(key(-1, 0))) height = 100 + Math.ulp(100.0);
                return new NaturalSparseParentPlan.NodeData(height, 0, 0, n.equals(key(-1, 0)) ? tinyRain : 0, .5, parameters);
            }
        };
        var value = engine(tiny, recipe).evaluate(List.of(key(0, 0)), ALLOWANCE); complete(value);
        var history = value.history().get(0);
        double expectedQ = tinyRain * 64 * .5 / SparseLandscapeEvolution.SECONDS_PER_YEAR;
        check(history.dischargeBeforeCut() > 0 && history.dischargeAfterCut() > 0 && history.dischargeFinal() > 0,
                "True positive upstream was epsilon-rounded to zero");
        close(history.dischargeBeforeCut(), expectedQ, 0, "One-ulp positive upstream Q0 lost");
        close(history.dischargeAfterCut(), expectedQ, 0, "One-ulp positive upstream Q1 lost");
        close(history.dischargeFinal(), expectedQ, 0, "One-ulp positive upstream Q2 lost");
        close(value.finalNodes().get(key(0, 0)).storedWaterCubicMetres(), expectedQ * SparseLandscapeEvolution.SECONDS_PER_YEAR, 0,
                "True positive upstream sink storage lost");
    }

    private static GlobalNaturalHistory.Source materialRiver(boolean headErosion, java.util.Set<GlobalNaturalHistory.NodeKey> demanded) {
        return new GlobalNaturalHistory.Source() {
            @Override public String fingerprint() { return "remote-material-river/" + headErosion; }
            @Override public String hostFingerprint() { return "remote-material-river-host"; }
            @Override public NaturalSparseParentPlan.NodeData node(GlobalNaturalHistory.NodeKey n) {
                demanded.add(n); boolean channel = n.z() == 0 && n.x() >= -8 && n.x() <= 0;
                double height = channel ? 100 - 2 * n.x() : 150;
                double erosion = n.equals(key(0, 0)) || !headErosion && n.equals(key(-8, 0)) ? 0 : .08;
                return new NaturalSparseParentPlan.NodeData(height, 0, 0, n.equals(key(-8, 0)) ? 1 : 0, .5,
                        new SparseLandscapeEvolution.Parameters(0, erosion, .003, 0));
            }
        };
    }

    private static void remoteMaterialSupply() {
        var recipe = new GlobalNaturalHistory.Recipe("remote-material-river", 8,
                List.of(new GlobalNaturalHistory.Epoch("supply", 2, 1, false, true)), 1, 0, .08, 0, 0, 100, .2, 1e-9);
        var demanded = new HashSet<GlobalNaturalHistory.NodeKey>();
        var value = engine(materialRiver(true, demanded), recipe).evaluate(List.of(key(0, 0)), ALLOWANCE); complete(value);
        check(demanded.contains(key(-8, 0)), "Remote true material source was not demanded");
        for (var history : value.history()) {
            close(history.detachedBedrockCubicMetres(), 0, 0, "Sink fabricated local detachment");
            close(history.entrainedSedimentCubicMetres(), 0, 0, "Sink fabricated local entrainment");
            check(history.depositedSolidCubicMetres() > 0, "Zero local mobile stock hid actual later upstream material");
        }
        close(value.solidBalance().importedCubicMetres(), value.solidBalance().depositedCubicMetres(), 1e-12,
                "Remote actual supply was not fully funded by face receipts");
        close(value.finalNodes().get(key(0, 0)).storedWaterCubicMetres(), 64, 1e-12, "Remote true upstream rainfall lost");
        var perturbed = engine(materialRiver(false, new HashSet<>()), recipe).evaluate(List.of(key(0, 0)), ALLOWANCE); complete(perturbed);
        check(value.solidBalance().depositedCubicMetres() > perturbed.solidBalance().depositedCubicMetres(),
                "Remote material perturbation has no downstream physical effect");
    }

    private static void changingReceiver() {
        var parameters = new SparseLandscapeEvolution.Parameters(0, .08, .003, 0);
        var source = new GlobalNaturalHistory.Source() {
            @Override public String fingerprint() { return "deposition-receiver-change"; }
            @Override public String hostFingerprint() { return "deposition-receiver-change-host"; }
            @Override public NaturalSparseParentPlan.NodeData node(GlobalNaturalHistory.NodeKey n) {
                double rock = n.equals(key(0, 0)) ? 102 : n.equals(key(1, 0)) ? 101 : n.equals(key(-1, 0)) ? 101 + 1e-8 : 110;
                return new NaturalSparseParentPlan.NodeData(rock, 0, 0, Math.abs(n.x()) + Math.abs(n.z()) < 6 ? 1 : 0, .5, parameters);
            }
        };
        var recipe = new GlobalNaturalHistory.Recipe("receiver-change", 8,
                List.of(new GlobalNaturalHistory.Epoch("change", 2, 1, false, true)),
                1, 0, .08, 0, 0, 100, .2, 1e-9);
        var result = engine(source, recipe).evaluate(List.of(key(0, 0), key(1, 0), key(-1, 0)), ALLOWANCE);
        complete(result);
        var first = result.history().stream().filter(n -> n.key().equals(key(0, 0)) && n.step().index() == 0).findFirst().orElseThrow();
        equal(first.receiverBeforeCut(), key(1, 0), "Initial receiver not the actual lower east sink");
        equal(first.receiverFinal(), key(-1, 0), "Funded deposition did not change contemporary receiver");
        var second = result.history().stream().filter(n -> n.key().equals(key(0, 0)) && n.step().index() == 1).findFirst().orElseThrow();
        equal(second.receiverBeforeCut(), first.receiverFinal(), "Next epoch froze initial receiver");
    }

    private static void iterativeRiver() {
        int length = 1200;
        var parameters = new SparseLandscapeEvolution.Parameters(0, 0, 0, 0);
        var source = new GlobalNaturalHistory.Source() {
            @Override public String fingerprint() { return "long-river/" + length; }
            @Override public String hostFingerprint() { return "long-river-host"; }
            @Override public NaturalSparseParentPlan.NodeData node(GlobalNaturalHistory.NodeKey n) {
                boolean channel = n.z() == 0 && n.x() >= 0 && n.x() <= length;
                return new NaturalSparseParentPlan.NodeData(channel ? 1000 - .1 * n.x() : 2000, 0, 0, channel ? 1 : 0, .5, parameters);
            }
        };
        var recipe = new GlobalNaturalHistory.Recipe("iterative-river", 8,
                List.of(new GlobalNaturalHistory.Epoch("route", 1, 1, false, false)),
                1, 0, 0, 0, 0, 100, .2, 1e-9);
        var result = engine(source, recipe).evaluate(List.of(key(length, 0)), ALLOWANCE);
        complete(result);
        check(result.work().maximumStackDepth() > 1000, "Long upstream river did not exercise iterative dependency stack");
        close(result.finalNodes().get(key(length, 0)).storedWaterCubicMetres(), (length + 1) * 32, 1e-7,
                "Long contemporary river lost upstream rainfall");
        close(result.solidBalance().residualCubicMetres(), 0, 1e-7, "Long river solid balance");
        close(result.waterBalance().residualCubicMetres(), 0, 1e-7, "Long river water balance");
    }

    private static void concurrentRequests(GlobalNaturalHistory model, List<GlobalNaturalHistory.NodeKey> first,
                                           List<GlobalNaturalHistory.NodeKey> second, GlobalNaturalHistory.Result expected) {
        var workers = Executors.newFixedThreadPool(2);
        try {
            var a = workers.submit(() -> model.evaluate(first, ALLOWANCE));
            var b = workers.submit(() -> model.evaluate(second, ALLOWANCE));
            equal(a.get().fingerprint(), expected.fingerprint(), "Concurrent request changed first physical history");
            equal(b.get().fingerprint(), expected.fingerprint(), "Concurrent request changed second physical history");
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt(); throw new AssertionError("Concurrent request interrupted", interrupted);
        } catch (java.util.concurrent.ExecutionException failed) {
            throw new AssertionError("Concurrent request failed", failed);
        } finally { workers.shutdownNow(); }
    }

    private static void production() {
        long seed = 440088799599254137L; int spacing = 512;
        var field = new NaturalTerrainField(seed);
        var source = GlobalNaturalHistory.naturalSource(field, spacing, new SparseLandscapeEvolution.Parameters(.03, 2e-7, .001, .001), .5);
        var identity = new NaturalSparseParentPlan.Identity(seed, "production-global", "fixed-production-proposal", field.fingerprint(), 1);
        var engine = new GlobalNaturalHistory(identity, source, GlobalNaturalHistory.Recipe.production(spacing));
        check(engine.steps().size() == 50 && engine.steps().get(49).elapsedYears() == 10_000, "Production history shortened or clock changed");
        var value = engine.evaluate(List.of(key(-3, -2), key(-2, -2), key(-3, -1), key(-2, -1)), GlobalNaturalHistory.Limits.production());
        System.out.println("GLOBAL_HISTORY_PRODUCTION status=" + value.status() + " reason=" + value.reason() + " detail=" + value.detail() + " work=" + value.work());
        complete(value);
        check(value.solidBalance().detachedBedrockCubicMetres() > 0, "Real seed has no executed erosion");
        check(value.transfers().stream().anyMatch(t -> t.kind() == GlobalNaturalHistory.TransferKind.STREAM_SOLID && t.cubicMetres() > 0), "Real seed has no executed transport");
    }
    private static void complete(GlobalNaturalHistory.Result result) { check(result.status() == GlobalNaturalHistory.Status.COMPLETE, "History incomplete: " + result.reason() + ": " + result.detail()); }
    private static void geometryEqual(GlobalNaturalHistory.NodeState a, GlobalNaturalHistory.NodeState b, String detail) { equal(Double.doubleToLongBits(a.bedrockYMetres()), Double.doubleToLongBits(b.bedrockYMetres()), detail); equal(Double.doubleToLongBits(a.sedimentSolidCubicMetres()), Double.doubleToLongBits(b.sedimentSolidCubicMetres()), detail); }
    private static void equal(Object a, Object b, String detail) { check(java.util.Objects.equals(a, b), detail + ": " + a + " != " + b); }
    private static void close(double a, double b, double tolerance, String detail) { check(Math.abs(a - b) <= tolerance, detail + ": " + a + " != " + b); }
    private static void check(boolean value, String detail) { checks++; if (!value) throw new AssertionError(detail); }
}
