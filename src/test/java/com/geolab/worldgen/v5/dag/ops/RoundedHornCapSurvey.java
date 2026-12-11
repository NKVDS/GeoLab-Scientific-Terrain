package com.geolab.worldgen.v5.dag.ops;

import com.geolab.worldgen.v5.dag.S2MacroPatchEngine;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;

/** Paired shape measurements; does not change the published cap classifier. */
final class RoundedHornCapSurvey {
    private static final int DIRECTIONS = 16;
    private static final int SEARCH = 24;
    private static final int OUTER = 16;
    private static final int CAP_RADIUS = 8;

    record Shape(double centreLoss, double diskRange, double innerGrade, double outerGrade,
                 int gentler, int rounded, int both, int quadrants) {
        boolean candidate() { return centreLoss >= 1 && both > DIRECTIONS / 2 && quadrants >= 3; }
    }

    record Site(int x, int z, double y) {}
    record Assessment(Site summit, boolean rounded, int flatLoss) {}

    // Slip is cumulative outgoing sliding-ice volume per cell area, not path length.
    record IceSupport(int nodes, int occupied, int thawed, double maxMargin, double maxSlip, double maxCut) {}

    static final class CapIceAudit implements CirqueWallHistory.IcePulseObserver {
        private final double[] acceptedSlip;

        CapIceAudit(int cells) { acceptedSlip = new double[cells]; }

        @Override public void observe(int pulse, double[] previousIce, CirqueIceTransport.Result ice) {
            accumulate(ice.temperateOutgoing());
        }

        private void accumulate(double[] outgoing) {
            if (outgoing.length != 4 * acceptedSlip.length) throw new IllegalArgumentException("ice audit extent");
            for (int i = 0; i < acceptedSlip.length; i++) for (int d = 0; d < 4; d++)
                acceptedSlip[i] += outgoing[4*i + d];
        }

        IceSupport support(SeededCirqueHistory.Window window, int x, int z) {
            var r = window.result();
            int m = CirqueWallHistory.SPACING, side = window.input().side();
            int x0 = Math.floorDiv(x - CAP_RADIUS, m), x1 = Math.ceilDiv(x + CAP_RADIUS, m);
            int z0 = Math.floorDiv(z - CAP_RADIUS, m), z1 = Math.ceilDiv(z + CAP_RADIUS, m);
            if (x0 < window.minNodeX() || x1 >= window.minNodeX() + side
                    || z0 < window.minNodeZ() || z1 >= window.minNodeZ() + side)
                throw new IllegalArgumentException("cap support outside ice process window");
            int nodes = 0, occupied = 0, thawed = 0;
            double margin = Double.NaN, slip = 0, cut = 0;
            for (int zi = z0; zi <= z1; zi++) for (int xi = x0; xi <= x1; xi++) {
                int i = (zi - window.minNodeZ()) * side + xi - window.minNodeX();
                nodes++;
                if (r.occupiedStages()[i] > 0) {
                    occupied++;
                    double value = r.maxBasalMarginC()[i];
                    if (Double.isNaN(margin) || value > margin) margin = value;
                }
                if (r.temperateStages()[i] > 0) thawed++;
                slip = Math.max(slip, acceptedSlip[i]);
                cut = Math.max(cut, r.bedCut()[i]);
            }
            return new IceSupport(nodes, occupied, thawed, margin, slip, cut);
        }
    }

    static Assessment report(S2MacroPatchEngine engine, int x, int z) {
        var old = engine.withoutCirqueOccupation();
        int firstX = x - SEARCH - OUTER, firstZ = z - SEARCH - OUTER, side = 2 * (SEARCH + OUTER) + 1;
        var before = new Grid(firstX, firstZ, side, old);
        var after = new Grid(firstX, firstZ, side, engine);
        var oldTop = peak(before, x, z);
        var newTop = peak(after, x, z);
        if (atEdge(oldTop, x, z) || atEdge(newTop, x, z)) {
            System.out.printf("ROUNDED_CAP_CENSORED seed=%d old=%s new=%s%n", engine.worldIdentity().seed(), oldTop, newTop);
            return null;
        }
        double displacement = Math.hypot(newTop.x - oldTop.x, newTop.z - oldTop.z);
        var positions = new LinkedHashSet<>(List.of(new Site(x, z, after.at(x, z)), newTop,
                new Site(oldTop.x, oldTop.z, after.at(oldTop.x, oldTop.z))));
        System.out.printf(Locale.ROOT, "ROUNDED_CAP_PEAKS seed=%d model=%s original=%d,%d old_top=%s new_top=%s "
                        + "maximum_loss_m=%.3f migration_m=%.3f%n", engine.worldIdentity().seed(), engine.worldIdentity().model(),
                x, z, oldTop, newTop, oldTop.y - newTop.y, displacement);
        boolean rounded = false;
        int flatAtSummit = 0;
        for (var p : positions) {
            var s = shape(before, after, p.x, p.z);
            var b = shape(before, before, p.x, p.z);
            int flat = CirqueCrownProfile.bluntedCapLoss(p.x, p.z, before::voxel, after::voxel, () -> {});
            System.out.printf(Locale.ROOT, "ROUNDED_CAP_SHAPE x=%d z=%d center_loss_m=%.3f range8_m=%.3f->%.3f "
                            + "inner_grade=%.3f->%.3f outer_grade=%.3f->%.3f gentler=%d rounded=%d joint=%d quadrants=%d flat_loss=%d%n",
                    p.x, p.z, s.centreLoss, b.diskRange, s.diskRange, b.innerGrade, s.innerGrade,
                    b.outerGrade, s.outerGrade, s.gentler, s.rounded, s.both, s.quadrants, flat);
            if (p.equals(newTop)) {
                rounded = s.candidate() && oldTop.y - newTop.y >= 1 && displacement <= 8;
                flatAtSummit = flat;
            }
        }
        return new Assessment(newTop, rounded, flatAtSummit);
    }

    private record IceRun(SeededCirqueHistory.Window window, CapIceAudit audit, int firstX, int lastX, int firstZ, int lastZ) {}

    private static IceRun replayIce(S2MacroPatchEngine engine, int x, int z, int halo, int precedingStages) {
        var id = engine.worldIdentity();
        var relief = engine.inheritedRelief();
        var lithology = engine.lithologyField();
        int m = CirqueWallHistory.SPACING;
        int x0 = Math.floorDiv(x - CAP_RADIUS, m), x1 = Math.ceilDiv(x + CAP_RADIUS, m);
        int z0 = Math.floorDiv(z - CAP_RADIUS, m), z1 = Math.ceilDiv(z + CAP_RADIUS, m);
        int nx = x0 - halo, nz = z0 - halo, side = 1 + 2 * halo + Math.max(x1 - x0, z1 - z0);
        var valleys = new AntecedentValleyOperator(relief, lithology, id);
        var in = SeededCirqueHistory.occupationStock(SeededCirqueHistory.sample(relief, id, lithology,
                nx, nz, side, () -> {}, valleys), id);
        var audit = new CapIceAudit(side * side);
        var r = SeededCirqueHistory.evolve(in, id, lithology, nx, nz, () -> {}, 6, precedingStages,
                CirqueIceTransport.STEP_YEARS, audit);
        return new IceRun(new SeededCirqueHistory.Window(nx, nz, in, r), audit, x0, x1, z0, z1);
    }

    static IceSupport reportIceSupport(S2MacroPatchEngine engine, int x, int z) {
        var id = engine.worldIdentity();
        var run = replayIce(engine,x,z,SeededCirqueHistory.historyHalo(id.model()),0);
        var w = run.window();
        var r = w.result();
        int m = CirqueWallHistory.SPACING, side = w.input().side();
        var summary = run.audit().support(w, x, z);
        System.out.printf("ROUNDED_CAP_ICE seed=%d center=%d,%d support_nodes=%d model=%s lat=%s season=%s moisture=%s%n",
                id.seed(), x, z, summary.nodes(), id.model(), id.spawnLatitudeDeg(), id.seasonCode(), id.moistureClass());
        for (int zi = run.firstZ(); zi <= run.lastZ(); zi++) for (int xi = run.firstX(); xi <= run.lastX(); xi++) {
            int i = (zi - w.minNodeZ()) * side + xi - w.minNodeX();
            System.out.printf(Locale.ROOT, "CAP_ICE_NODE x=%d z=%d peak_ice_m=%.6f occupied_stages=%d warm_stages=%d "
                            + "max_margin_c=%.6f accepted_sliding_out_m=%.9f basal_cut_m=%.9f wall_cut_m=%.6f%n",
                    xi * m, zi * m, r.peakIce()[i], r.occupiedStages()[i], r.temperateStages()[i],
                    r.maxBasalMarginC()[i], run.audit().acceptedSlip[i], r.bedCut()[i], r.wallCut()[i]);
        }
        return summary;
    }

    static void reportIceDuration(S2MacroPatchEngine engine, int x, int z) {
        var id = engine.worldIdentity();
        System.out.printf("CAP_ICE_DURATION seed=%d center=%d,%d model=%s lat=%s season=%s moisture=%s%n",
                id.seed(), x, z, id.model(), id.spawnLatitudeDeg(), id.seasonCode(), id.moistureClass());
        for (int extra : new int[]{0, 8, 24}) {
            IceSupport previous = null;
            // Extended histories do not fit the full causal halo. Compare nested
            // windows for sensitivity; agreement is not a partition proof.
            for (int halo : new int[]{120, 180}) {
                var run = replayIce(engine, x, z, halo, extra);
                var evidence = run.audit().support(run.window(),x,z);
                var w = run.window();
                double peakIce = 0;
                for(int zi=run.firstZ(); zi<=run.lastZ(); zi++) for(int xi=run.firstX(); xi<=run.lastX(); xi++)
                    peakIce = Math.max(peakIce,w.result().peakIce()[(zi-w.minNodeZ())*w.input().side()+xi-w.minNodeX()]);
                System.out.printf(Locale.ROOT,"CAP_ICE_DURATION_WINDOW years=%d halo_cells=%d ice_max_m=%.6f warm_nodes=%d/%d "
                                + "max_margin_c=%.6f sliding_out_m=%.9f bed_cut_m=%.9f same_previous_summary=%s%n",
                        (CirqueWallHistory.STAGES + extra) * RetreatGroundOperator.COLD_PULSE_YEARS, halo, peakIce,
                        evidence.thawed(),evidence.nodes(),evidence.maxMargin(),evidence.maxSlip(),evidence.maxCut(),
                        previous == null ? "n/a" : previous.equals(evidence));
                previous = evidence;
            }
        }
    }

    private static Site peak(Grid grid, int x, int z) {
        Site best = new Site(x, z, grid.at(x, z));
        int nearest = 0;
        for (int v = -SEARCH; v <= SEARCH; v++) for (int u = -SEARCH; u <= SEARCH; u++) {
            double h = grid.at(x + u, z + v);
            int distance = u*u + v*v;
            if (h > best.y || h == best.y && distance < nearest) {
                best = new Site(x + u, z + v, h);
                nearest = distance;
            }
        }
        return best;
    }

    private static boolean atEdge(Site p, int x, int z) {
        return Math.max(Math.abs(p.x - x), Math.abs(p.z - z)) == SEARCH;
    }

    @FunctionalInterface
    interface Surface { double at(double x, double z); }

    static Shape shape(Surface old, Surface now, int x, int z) {
        double before = old.at(x, z), after = now.at(x, z), min = after, max = after;
        for (int v = -CAP_RADIUS; v <= CAP_RADIUS; v++) for (int u = -CAP_RADIUS; u <= CAP_RADIUS; u++)
                if (u*u + v*v <= CAP_RADIUS * CAP_RADIUS) {
            double h = now.at(x + u, z + v);
            min = Math.min(min, h);
            max = Math.max(max, h);
        }
        var inner = new double[DIRECTIONS];
        var outer = new double[DIRECTIONS];
        int gentler = 0, rounded = 0, both = 0, sectors = 0;
        for (int d = 0; d < DIRECTIONS; d++) {
            double angle = (d + .5) * Math.TAU / DIRECTIONS;
            double dx = Math.cos(angle), dz = Math.sin(angle);
            double h4 = now.at(x + 4*dx, z + 4*dz), h8 = now.at(x + 8*dx, z + 8*dz), h16 = now.at(x + 16*dx, z + 16*dz);
            inner[d] = (after - h8) / 8;
            outer[d] = (h8 - h16) / 8;
            double oldDrop = before - old.at(x + 8*dx, z + 8*dz);
            // Diagnostic fences, not empirical claims: resolve at least 1 m of shape change,
            // and require successively steeper outward segments rather than a leveled disk.
            boolean softened = oldDrop - (after - h8) >= 1;
            boolean convex = after >= h4 && h4 >= h8 && h8 >= h16
                    && (h4 - h8) - (after - h4) >= .25
                    && outer[d] >= (h4 - h8) / 4 + .0625;
            if (softened) gentler++;
            if (convex) rounded++;
            if (softened && convex) {
                both++;
                sectors |= 1 << (d * 4 / DIRECTIONS);
            }
        }
        return new Shape(before - after, max - min, median(inner), median(outer), gentler, rounded, both, Integer.bitCount(sectors));
    }

    private static double median(double[] xs) {
        Arrays.sort(xs);
        return (xs[xs.length / 2 - 1] + xs[xs.length / 2]) / 2;
    }

    static void verify() {
        Surface cone = (x,z) -> 100 - Math.hypot(x,z);
        Surface rounded = (x,z) -> {
            double r = Math.hypot(x,z);
            return 96 - (r <= 8 ? .04*r*r : 2.56 + (r-8));
        };
        Surface uniformlyLower = (x,z) -> cone.at(x,z) - 4;
        var evidence = shape(cone, rounded, 0, 0);
        if (evidence.centreLoss != 4 || evidence.both != DIRECTIONS || evidence.quadrants != 4
                || evidence.diskRange <= 1 || shape(cone, uniformlyLower, 0, 0).gentler != 0
                || shape(rounded, rounded, 0, 0).gentler != 0)
            throw new AssertionError("Rounded-cap controls failed: " + evidence);
        System.out.println("ROUNDED_CAP_CONTROLS_OK curved_nonflat=true uniform_lowering=false inherited_rounding=false");
        verifyIceSupport();
    }

    private static void verifyIceSupport() {
        int side = 5, size = side * side, inside = 2 * side + 2, outside = 0;
        double[] zero = new double[size], margin = new double[size], cut = new double[size], outgoing = new double[4 * size];
        int[] occupied = new int[size], thawed = new int[size];
        var input = new CirqueWallHistory.Input(side, zero, zero, zero, zero, zero, zero);
        var history = new CirqueWallHistory.Result(zero, cut, zero, zero, zero, zero, zero, null, occupied, thawed, margin, null, null);
        var window = new SeededCirqueHistory.Window(-2, -2, input, history);
        var audit = new CapIceAudit(size);
        occupied[inside] = 1;
        margin[inside] = -1.5;
        if (!audit.support(window, 0, 0).equals(new IceSupport(9, 1, 0, -1.5, 0, 0)))
            throw new AssertionError("cold cap support miscount");
        thawed[inside] = 1;
        margin[inside] = 0;
        if (audit.support(window, 0, 0).maxSlip != 0) throw new AssertionError("thaw alone is not sliding");
        outgoing[4*inside + 1] = .25;
        audit.accumulate(outgoing);
        outgoing[4*inside + 1] = 0;
        outgoing[4*inside + 2] = .125;
        outgoing[4*outside] = 40;
        audit.accumulate(outgoing);
        cut[inside] = .015625;
        cut[outside] = 20;
        if (!audit.support(window, 0, 0).equals(new IceSupport(9, 1, 1, 0, .375, .015625)))
            throw new AssertionError("accepted sliding and bed cut must be local to peak-cap support");
        System.out.println("CAP_ICE_AUDIT_CONTROLS_OK cold=true thaw_without_slip=true local_flux=true");
    }

    private record Grid(int x, int z, int side, double[] field) implements Surface {
        Grid(int x, int z, int side, S2MacroPatchEngine engine) {
            this(x, z, side, new double[side * side]);
            for (int v = 0; v < side; v++) for (int u = 0; u < side; u++)
                field[v * side + u] = engine.continuousBedrock(x + u, z + v);
        }

        private double at(int u, int v) { return field[(v - z) * side + u - x]; }
        int voxel(int u, int v) { return (int) Math.round(at(u, v)); }

        @Override public double at(double u, double v) {
            int a = (int) Math.floor(u), b = (int) Math.floor(v);
            double fx = u - a, fz = v - b;
            if (fx == 0 && fz == 0) return at(a, b);
            return (1 - fz) * ((1 - fx) * at(a, b) + fx * at(a + 1, b))
                    + fz * ((1 - fx) * at(a, b + 1) + fx * at(a + 1, b + 1));
        }
    }

    private RoundedHornCapSurvey() {}
}
