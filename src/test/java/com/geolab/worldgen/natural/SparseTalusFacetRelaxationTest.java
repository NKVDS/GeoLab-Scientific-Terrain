package com.geolab.worldgen.natural;

import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.Process;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import static com.geolab.worldgen.natural.SparseLandscapeEvolution.*;

/** Deterministic operator fixtures, not a claim that a native talus landform is complete. */
public final class SparseTalusFacetRelaxationTest {
    private static final double CRITICAL = .7, TOLERANCE = 1e-9;
    private static int checks;

    public static void main(String[] args) {
        edgeStableDoesNotMeanFacetStable();
        rotationAndUnequalSolidAreas();
        nearlyLevelPairDoesNotThrottleFundedCorrection();
        fundedDownhillWithoutFacetDescentIsUnresolved();
        bareRockAndFiniteSupply();
        roundedOutgoingExhaustion();
        suppliedSupportAndIdentity();
        boundedTrialRollback();
        System.out.println("SPARSE_TALUS_FACET_RELAXATION_TEST_OK checks=" + checks);
    }

    private static void edgeStableDoesNotMeanFacetStable() {
        Mesh mesh = triangle(0, false, 16, 10, 10, 100, 100, 100);
        double[] rock = rock(mesh), old = stock(mesh), next = old.clone();
        var legacy = new SparseTalusRelaxation(mesh, CRITICAL, TOLERANCE, 256, "closed test triangle");
        check(legacy.relax(mesh, rock, old, () -> {}).isEmpty(), "all three edge drops already satisfy 0.7");
        check(gradient(mesh, rock, old) > .84, "actual supplied PL gradient is still supercritical");
        var moves = model(mesh).relax(mesh, rock, next, () -> {});
        check(!moves.isEmpty(), "facet correction moves actual finite stock");
        check(gradient(mesh, rock, next) <= CRITICAL + 2e-9, "covered triangle reaches actual gradient threshold");
        check(close(next[1] - old[1], next[2] - old[2]), "symmetric source feeds both symmetric receivers");
        check(next[0] < old[0] && next[1] > old[1] && next[2] > old[2], "donor loss funds both downhill gains");
        replay(mesh, rock, stock(mesh), next, moves);
        double[] replayed = next.clone();
        check(model(mesh).relax(mesh, rock, replayed, () -> {}).isEmpty(), "settled face is idempotent");
        for (int i = 0; i < next.length; i++) check(next[i] == replayed[i], "stable inventory is unchanged");
    }

    private static void rotationAndUnequalSolidAreas() {
        Mesh original = triangle(0, false, 16, 10, 10, 100, 100, 100);
        Mesh rotated = triangle(.37, false, 16, 10, 10, 100, 100, 100);
        double[] a = stock(original), b = stock(rotated);
        model(original).relax(original, rock(original), a, () -> {});
        model(rotated).relax(rotated, rock(rotated), b, () -> {});
        for (int i = 0; i < a.length; i++) check(close(a[i], b[i]), "rotation preserves physical inventory response");
        Mesh unequal = triangle(.21, true, 16, 10, 10, 100, 100, 100);
        double[] initial = stock(unequal), next = initial.clone();
        var moves = model(unequal).relax(unequal, rock(unequal), next, () -> {});
        check(gradient(unequal, rock(unequal), next) <= CRITICAL + 2e-9,
                "unequal control areas and porosities reach the same physical slope bound");
        replay(unequal, rock(unequal), initial, next, moves);
    }

    private static void bareRockAndFiniteSupply() {
        Mesh bare = triangle(0, false, 0, 0, 0, 150, 100, 100);
        double[] noStock = stock(bare);
        check(model(bare).relax(bare, rock(bare), noStock, () -> {}).isEmpty(), "bare cliff cannot mint sediment");
        check(gradient(bare, rock(bare), noStock) > CRITICAL, "bare cliff is permitted to stay above repose");
        Mesh veneer = triangle(0, true, .01, 0, 0, 150, 100, 100);
        double[] initial = stock(veneer), next = initial.clone(), rock = rock(veneer);
        var moves = model(veneer).relax(veneer, rock, next, () -> {});
        check(next[0] == 0, "finite mobile veneer exhausts instead of mining substrate");
        replay(veneer, rock, initial, next, moves);
        for (int i = 0; i < rock.length; i++) check(rock[i] == veneer.nodes().get(i).bedrockYMetres(), "bedrock remains immutable");
        Mesh dust = triangle(0, false, 1e-12, 0, 0, 150, 100, 100);
        double[] dustStock = stock(dust), unchanged = dustStock.clone();
        check(model(dust).relax(dust, rock(dust), dustStock, () -> {}).isEmpty(), "sub-tolerance stock is retained");
        for (int i = 0; i < unchanged.length; i++) check(unchanged[i] == dustStock[i], "dust is not rounded away");
    }

    private static void fundedDownhillWithoutFacetDescentIsUnresolved() {
        Mesh mesh = triangle(0, true, 0, 0, 1, 110, 100, 100);
        double[] initial = stock(mesh), next = initial.clone(), rock = rock(mesh);
        var legacy = new SparseTalusRelaxation(mesh, CRITICAL, TOLERANCE, 256, "closed test triangle");
        check(legacy.relax(mesh, rock, next, () -> {}).isEmpty(),
                "partly covered fixture has no supercritical funded edge");
        check(gradient(mesh, rock, next) > 1.3, "independent P1 gradient detects the unresolved supported face");
        try {
            model(mesh).relax(mesh, rock, next, () -> {});
            throw new AssertionError("funded downhill inventory without a facet descent must not be called stable");
        } catch (ArithmeticException expected) {
            check(expected.getMessage().equals("Funded downhill talus facet has no admissible gradient descent"),
                    "lack of admissible facet descent is explicitly unresolved");
        }
        for (int i = 0; i < next.length; i++) check(next[i] == initial[i],
                "refused non-descending correction leaves the supplied inventory unchanged");
    }

    private static void nearlyLevelPairDoesNotThrottleFundedCorrection() {
        for (double angle : new double[]{0, .37}) {
            Mesh mesh = triangle(angle, true, 16, 10, 10, 100, 100 + 1e-10, 100);
            double[] initial = stock(mesh), next = initial.clone(), rock = rock(mesh);
            var legacy = new SparseTalusRelaxation(mesh, CRITICAL, TOLERANCE, 1, "closed test triangle");
            check(legacy.relax(mesh, rock, initial.clone(), () -> {}).isEmpty(),
                    "nearly level unequal-area fixture is already edge stable");
            check(gradient(mesh, rock, initial) > .84, "independent covered P1 gradient remains supercritical");
            var moves = model(mesh, 1).relax(mesh, rock, next, () -> {});
            check(gradient(mesh, rock, next) <= CRITICAL + 2e-9,
                    "feasible subset resolves the covered P1 gradient in the original single-sweep bound");
            check(next[0] < initial[0] && next[1] > initial[1] && next[2] > initial[2],
                    "equally effective coupled correction retains both funded receivers");
            replay(mesh, rock, initial, next, moves);
            check(model(mesh, 1).relax(mesh, rock, next, () -> {}).isEmpty(),
                    "subset-settled covered P1 face is independently stable on replay");
        }
    }

    private static void suppliedSupportAndIdentity() {
        Mesh mesh = triangle(0, false, 16, 10, 10, 100, 100, 100);
        var face = new SparseHistoryReconstruction.Triangle("face", "a", "b", "c");
        var empty = new SparseTalusRelaxation(mesh, List.of(), CRITICAL, TOLERANCE, 256, "closed test triangle");
        var legacy = new SparseTalusRelaxation(mesh, CRITICAL, TOLERANCE, 256, "closed test triangle");
        check(empty.fingerprint().equals(legacy.fingerprint()), "legacy edge-only identity remains unchanged");
        check(!empty.fingerprint().equals(model(mesh).fingerprint()), "explicit facet support changes constitutive identity");
        rejects(() -> new SparseTalusRelaxation(mesh, List.of(face, face), CRITICAL, TOLERANCE, 256, "closed"),
                "duplicate face cannot repeat transport");
        rejects(() -> new SparseTalusRelaxation(mesh,
                List.of(face, new SparseHistoryReconstruction.Triangle("other", "b", "c", "a")),
                CRITICAL, TOLERANCE, 256, "closed"), "duplicate geometric support rejected independently of ID");
        rejects(() -> new SparseTalusRelaxation(mesh,
                List.of(new SparseHistoryReconstruction.Triangle("reverse", "a", "c", "b")),
                CRITICAL, TOLERANCE, 256, "closed"), "clockwise support rejected");
        rejects(() -> new SparseTalusRelaxation(mesh,
                List.of(new SparseHistoryReconstruction.Triangle("foreign", "a", "b", "missing")),
                CRITICAL, TOLERANCE, 256, "closed"), "foreign support rejected");
        Mesh missingSide = new Mesh(mesh.context(), mesh.nodes(), mesh.edges().subList(0, 2), Set.of(),
                List.of(), "test areas", true, "closed");
        rejects(() -> model(missingSide), "facet cannot introduce a missing gravity path");
    }

    private static void roundedOutgoingExhaustion() {
        // This stock previously exposed a one-ULP overspend when a common
        // amplitude was multiplied back by unequal outgoing pair weights.
        // The funded trial now progresses to an unresolved partly covered
        // face. Only that diagnostic is acceptable, never an overspend error.
        double available = .48824572930591914, thickness = available / 32;
        Mesh mesh = triangle(0, true, thickness, 10, 10, 116 - thickness, 100, 100);
        double[] initial = stock(mesh), next = initial.clone(), rock = rock(mesh);
        String diagnostic = "Funded downhill talus facet has no admissible gradient descent";
        try {
            model(mesh).relax(mesh, rock, next, () -> {});
            throw new AssertionError("partly covered finite-supply trial must remain unresolved");
        } catch (ArithmeticException expected) {
            check(expected.getMessage().equals(diagnostic),
                    "rounded finite supply reaches the physical no-descent refusal, not an inventory failure");
        }
        // These are private trial arrays, not an accepted result or a ledger.
        check(next[0] == 0, "rounded shared outgoing amplitude exhausts exactly the funded donor");
        double before = 0, after = 0;
        for (int i = 0; i < next.length; i++) {
            check(Double.isFinite(next[i]) && next[i] >= 0, "unaccepted trial inventory remains finite and nonnegative");
            before += initial[i]; after += next[i];
        }
        check(close(before, after), "unaccepted finite-supply trial conserves the supplied solid total");
        double deposition = next[1] + next[2] - initial[1] - initial[2];
        check(deposition > 0 && close(deposition, initial[0] - next[0]),
                "positive trial deposition is funded by the finite donor loss");
        check(gradient(mesh, rock, next) < gradient(mesh, rock, initial),
                "independent P1 gradient confirms progress within the unaccepted trial");
        check(gradient(mesh, rock, next) > CRITICAL,
                "trial progress does not establish a resolved supported P1 face");

        var plan = new Plan(List.of(new Epoch("gravity", 1, 0, Set.of(Process.TALUS_RELAXATION))),
                new Limits(10, 10, 32, 1_000_000, 1, 1e-8, .2, 1e-10));
        var result = evolveWithTalus(mesh, plan, model(mesh));
        check(result.status() == Status.UNKNOWN && result.unknownReason() == UnknownReason.TIME_STEP_UNRESOLVED
                        && result.detail().equals(diagnostic),
                "published outcome preserves the exact physical no-descent refusal");
        check(result.nodes().equals(result.initialNodes()) && result.acceptedSteps() == 0
                        && result.transfers().isEmpty(),
                "unresolved finite-supply trial publishes neither progress nor a fabricated transfer ledger");
        var epoch = result.history().getFirst();
        check(!epoch.complete() && epoch.acceptedSteps() == 0 && epoch.executedYears() == 0
                        && epoch.before().equals(epoch.after()),
                "unresolved epoch records no accepted time or geometry change");
    }

    private static void boundedTrialRollback() {
        Mesh mesh = triangle(0, true, 16, 10, 10, 100, 100, 100);
        var plan = new Plan(List.of(new Epoch("gravity", 1, 0, Set.of(Process.TALUS_RELAXATION))),
                new Limits(10, 10, 10, 1, 1, 1e-8, .2, 1e-10));
        var result = evolveWithTalus(mesh, plan, model(mesh));
        check(result.status() == Status.UNKNOWN && result.unknownReason() == UnknownReason.WORK_EXHAUSTED,
                "facet evaluation obeys the existing work bound");
        check(result.nodes().equals(result.initialNodes()) && result.transfers().isEmpty(),
                "unaccepted trial publishes neither moved stock nor transfers");
    }

    private static SparseTalusRelaxation model(Mesh mesh) {
        return model(mesh, 256);
    }

    private static SparseTalusRelaxation model(Mesh mesh, int maximumSweeps) {
        return new SparseTalusRelaxation(mesh,
                List.of(new SparseHistoryReconstruction.Triangle("face", "a", "b", "c")),
                CRITICAL, TOLERANCE, maximumSweeps, "closed test triangle");
    }

    private static Mesh triangle(double angle, boolean unequal, double sa, double sb, double sc,
                                 double ra, double rb, double rc) {
        var parameters = new Parameters(0, 0, 0, 0);
        double co = Math.cos(angle), si = Math.sin(angle);
        var nodes = List.of(
                new Node("a", 0, 0, unequal ? 64 : 80, ra, sa, unequal ? .5 : .25, 0, 0, parameters),
                new Node("b", 10 * co, 10 * si, 100, rb, sb, unequal ? .25 : .4, 0, 0, parameters),
                new Node("c", -10 * si, 10 * co, unequal ? 80 : 75, rc, sc, unequal ? .4 : .2, 0, 0, parameters));
        var edges = new ArrayList<Edge>();
        for (int a = 0; a < 3; a++) for (int b = a + 1; b < 3; b++) {
            Node x = nodes.get(a), y = nodes.get(b);
            edges.add(new Edge(x.id() + y.id(), x.id(), y.id(),
                    Math.hypot(x.xMetres() - y.xMetres(), x.zMetres() - y.zMetres()), 1));
        }
        return new Mesh(new Context("parent", "host", "facet-test", "closed", TallWorldSpec.scientificBareRock()),
                nodes, edges, Set.of(), List.of(), "test areas", true, "closed");
    }

    private static void replay(Mesh mesh, double[] rock, double[] initial, double[] expected,
                               List<SparseTalusRelaxation.Move> moves) {
        double[] stock = initial.clone();
        for (var move : moves) {
            int d = move.donor(), r = move.receiver(); double v = move.solidCubicMetres();
            check(v > 0 && stock[d] >= v, "every move has a finite funded donor");
            check(surface(mesh, rock, stock, d) >= surface(mesh, rock, stock, r) - 1e-12,
                    "every recorded move starts downhill");
            stock[d] -= v; stock[r] += v;
            check(surface(mesh, rock, stock, d) >= surface(mesh, rock, stock, r) - 1e-12,
                    "every recorded move stops before reversing its edge");
        }
        double before = 0, after = 0;
        for (int i = 0; i < stock.length; i++) {
            before += initial[i]; after += stock[i];
            check(stock[i] >= 0 && close(stock[i], expected[i]), "ledger reconstructs nonnegative final inventory");
        }
        check(close(before, after), "all receiver gains are paid by finite donor loss");
    }

    private static double[] rock(Mesh mesh) { return mesh.nodes().stream().mapToDouble(Node::bedrockYMetres).toArray(); }
    private static double[] stock(Mesh mesh) { return mesh.nodes().stream().mapToDouble(Node::sedimentSolidCubicMetres).toArray(); }
    private static double surface(Mesh mesh, double[] rock, double[] stock, int i) {
        Node n = mesh.nodes().get(i); return rock[i] + stock[i] / (n.areaSquareMetres() * (1 - n.porosity()));
    }
    private static double gradient(Mesh mesh, double[] rock, double[] stock) {
        Node a = mesh.nodes().get(0), b = mesh.nodes().get(1), c = mesh.nodes().get(2);
        double bx = b.xMetres() - a.xMetres(), bz = b.zMetres() - a.zMetres();
        double cx = c.xMetres() - a.xMetres(), cz = c.zMetres() - a.zMetres();
        double db = surface(mesh, rock, stock, 1) - surface(mesh, rock, stock, 0);
        double dc = surface(mesh, rock, stock, 2) - surface(mesh, rock, stock, 0);
        double determinant = bx * cz - bz * cx;
        return Math.hypot((db * cz - dc * bz) / determinant, (dc * bx - db * cx) / determinant);
    }
    private static boolean close(double a, double b) { return Math.abs(a - b) <= 1e-10 * Math.max(1, Math.max(Math.abs(a), Math.abs(b))); }
    private static void check(boolean success, String message) { checks++; if (!success) throw new AssertionError(message); }
    private static void rejects(Runnable action, String message) {
        checks++;
        try { action.run(); } catch (IllegalArgumentException expected) { return; }
        throw new AssertionError(message);
    }
}
