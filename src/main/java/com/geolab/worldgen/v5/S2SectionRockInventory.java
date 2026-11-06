package com.geolab.worldgen.v5;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.TreeSet;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

/** Finite rock between a fixed piecewise-linear lower surface and the current bed.
 * Unit along-flow width; no lateral redistribution or rock replenishment. This is
 * geometric inventory, not lithology, geological provenance or a shared 3-D rock body.
 * The caller declares the initial removable thickness explicitly. */
public final class S2SectionRockInventory {
    public static final String VERSION = "s2-section-spatial-rock-inventory-v1";
    private final List<Double> floorX, floorY;
    private final S2IceSectionMesh.Profile profile;
    private final double initialCubicMetres, remainingCubicMetres;

    private S2SectionRockInventory(List<Double> floorX, List<Double> floorY,
                                  S2IceSectionMesh.Profile profile, double initial,
                                  double remaining) {
        this.floorX = List.copyOf(floorX); this.floorY = List.copyOf(floorY);
        this.profile = profile; initialCubicMetres = initial; remainingCubicMetres = remaining;
    }
    public record Allocation(List<Double> wetEdgeCubicMetres, double dryCubicMetres,
                             double totalCubicMetres) {
        public Allocation { wetEdgeCubicMetres = List.copyOf(wetEdgeCubicMetres); }
    }
    public static S2SectionRockInventory create(S2IceSectionMesh.Profile profile,
                                                List<Double> removableThicknessMetres,
                                                BooleanSupplier cancelled) {
        Objects.requireNonNull(cancelled); poll(cancelled); Objects.requireNonNull(profile);
        require(profile.lateralMetres().size() <= 255, "Too many inventory knots");
        Objects.requireNonNull(removableThicknessMetres);
        require(removableThicknessMetres.size() == profile.bedMetres().size(), "One thickness per bed knot required");
        S2IceSectionMesh.build(profile);
        var floor = new ArrayList<Double>();
        for (int i = 0; i < profile.bedMetres().size(); i++) {
            poll(cancelled);
            double thickness = removableThicknessMetres.get(i);
            require(Double.isFinite(thickness) && thickness >= 0, "Invalid removable thickness");
            double base = profile.bedMetres().get(i) - thickness;
            require(Double.isFinite(base) && (thickness == 0 || base < profile.bedMetres().get(i)),
                    "Unrepresentable rock lower surface");
            floor.add(base);
        }
        var provisional = new S2SectionRockInventory(profile.lateralMetres(), floor, profile, 0, 0);
        double volume = provisional.integrate(profile.lateralMetres().getFirst(), profile.lateralMetres().getLast(), cancelled);
        return new S2SectionRockInventory(provisional.floorX, floor, profile, volume, volume);
    }
    public S2IceSectionMesh.Profile profile() { return profile; }
    public List<Double> floorLateralMetres() { return floorX; }
    public List<Double> floorMetres() { return floorY; }
    public double initialCubicMetres() { return initialCubicMetres; }
    public double remainingCubicMetres() { return remainingCubicMetres; }

    /** Integrate geometric overlap, never transfer old edge numbers to new edges. */
    public Allocation allocate(BooleanSupplier cancelled) {
        Objects.requireNonNull(cancelled); poll(cancelled);
        var mesh = S2IceSectionMesh.build(profile);
        var wet = new ArrayList<Double>(); double sum = 0;
        for (var edge : mesh.bedEdges()) {
            poll(cancelled);
            double volume = integrate(mesh.vertices().get(edge.a()).yMetres(),
                    mesh.vertices().get(edge.b()).yMetres(), cancelled);
            wet.add(volume); sum += volume;
        }
        double left = mesh.vertices().get(mesh.bedEdges().getFirst().a()).yMetres();
        double right = mesh.vertices().get(mesh.bedEdges().getLast().b()).yMetres();
        double dry = integrate(floorX.getFirst(), left, cancelled) + integrate(right, floorX.getLast(), cancelled);
        double total = sum + dry;
        require(Double.isFinite(total) && Math.abs(total - remainingCubicMetres)
                <= 1e-12 * Math.max(total, remainingCubicMetres), "Incomplete geometric inventory partition");
        poll(cancelled);
        return new Allocation(wet, dry, total);
    }

    /** Atomic geometry transition. Local floor violations reject even when total stock suffices. */
    public S2SectionRockInventory remap(S2IceSectionMesh.Profile next, BooleanSupplier cancelled) {
        Objects.requireNonNull(cancelled); poll(cancelled); Objects.requireNonNull(next);
        require(next.lateralMetres().size() <= 255 && next.evidence().equals(profile.evidence())
                && next.lateralMetres().getFirst().equals(floorX.getFirst())
                && next.lateralMetres().getLast().equals(floorX.getLast()), "Changed rock support or source identity");
        S2IceSectionMesh.build(next);
        var knots = new TreeSet<Double>(floorX);
        knots.addAll(profile.lateralMetres()); knots.addAll(next.lateralMetres());
        // Linear differences attain extrema at this union of all breakpoints.
        for (double x : knots) {
            poll(cancelled);
            double old = at(profile.lateralMetres(), profile.bedMetres(), x);
            double updated = at(next.lateralMetres(), next.bedMetres(), x);
            double floor = at(floorX, floorY, x);
            require(updated <= old, "Rock replenishment or uplift is not part of erosion remapping");
            require(updated >= floor, "Erosion crosses local finite rock floor");
        }
        var provisional = new S2SectionRockInventory(floorX, floorY, next, initialCubicMetres, 0);
        double remaining = provisional.integrate(floorX.getFirst(), floorX.getLast(), cancelled);
        require(remaining <= remainingCubicMetres + 1e-12 * remainingCubicMetres, "Rock total increased");
        poll(cancelled);
        return new S2SectionRockInventory(floorX, floorY, next, initialCubicMetres, remaining);
    }
    private double integrate(double left, double right, BooleanSupplier cancelled) {
        require(Double.isFinite(left) && Double.isFinite(right) && left <= right
                && left >= floorX.getFirst() && right <= floorX.getLast(), "Outside rock support");
        if (left == right) return 0;
        var knots = new TreeSet<Double>(); knots.add(left); knots.add(right);
        for (double x : floorX) if (x > left && x < right) knots.add(x);
        for (double x : profile.lateralMetres()) if (x > left && x < right) knots.add(x);
        double sum = 0, previousX = left, previousDepth = depth(left);
        for (double x : knots.tailSet(left, false)) {
            poll(cancelled);
            double depth = depth(x);
            double piece = (x - previousX) * (previousDepth / 2 + depth / 2);
            require(Double.isFinite(piece) && piece >= 0 && (previousDepth + depth == 0 || piece > 0),
                    "Unrepresentable spatial rock volume");
            sum += piece; require(Double.isFinite(sum), "Rock volume overflow");
            previousX = x; previousDepth = depth;
        }
        return sum;
    }
    private double depth(double x) {
        double value = at(profile.lateralMetres(), profile.bedMetres(), x) - at(floorX, floorY, x);
        require(Double.isFinite(value) && value >= 0, "Negative remaining rock thickness");
        return value;
    }
    private static double at(List<Double> xs, List<Double> ys, double x) {
        int index = Collections.binarySearch(xs, x);
        if (index >= 0) return ys.get(index);
        int right = -index - 1;
        require(right > 0 && right < xs.size(), "Outside piecewise-linear support");
        double t = (x - xs.get(right - 1)) / (xs.get(right) - xs.get(right - 1));
        return ys.get(right - 1) * (1 - t) + ys.get(right) * t;
    }
    private static void require(boolean value, String message) {
        if (!value) throw new IllegalArgumentException(message);
    }
    private static void poll(BooleanSupplier cancelled) {
        if (cancelled.getAsBoolean() || Thread.currentThread().isInterrupted()) throw new CancellationException();
    }
}
