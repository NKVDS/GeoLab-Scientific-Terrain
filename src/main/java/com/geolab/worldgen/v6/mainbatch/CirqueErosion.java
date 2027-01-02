package com.geolab.worldgen.v6.mainbatch;

import static com.geolab.worldgen.v6.core.V6DeterministicHash.clamp;
import static com.geolab.worldgen.v6.core.V6DeterministicHash.smoothRamp;

import com.geolab.worldgen.v6.spi.FoundationFieldBus;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * A second scale of glacial excavation, inside the inherited amphitheatre. A pressure maximum
 * follows the ice-flow axis down a bedrock shoulder. Cutting relaxes towards the outlet and
 * the flanks. Nothing in this calculation raises rock or picks a lake level.
 */
public final class CirqueErosion {
    static final double MIN_DISTANCE_M = 180;
    static final double MAX_DISTANCE_M = 320;
    static final double MAX_RADIUS_M = 82;
    /** Bound including rounding of an opening's centre to the block grid. */
    public static final int MAX_REACH_M = (int) (MAX_DISTANCE_M + MAX_RADIUS_M) + 1;

    private CirqueErosion() {}

    /** The support lies entirely in the parent summit's Voronoi cell, with a one-metre dry halo. */
    public record Site(int x, int z, double axisX, double axisZ, double lengthM, double widthM,
                       double floorM, double depthM, double cutLimitM, double bend, double skew) {
        public double along(int wx, int wz) {
            return (wx - x) * axisX + (wz - z) * axisZ;
        }

        public double across(int wx, int wz) {
            return (wz - z) * axisX - (wx - x) * axisZ;
        }

        public boolean contains(int wx, int wz) {
            double dx = wx - x, dz = wz - z;
            return dx * dx + dz * dz < lengthM * lengthM;
        }

        /** Metres of rock removed relative to the inherited flank, before sediment or water. */
        public double cutM(int wx, int wz, double rockM) {
            return cutM(wx, wz, rockM, false);
        }

        double cutM(int wx, int wz, double rockM, boolean compound) {
            return cutM(wx,wz,rockM,compound,false);
        }

        double cutM(int wx, int wz, double rockM, boolean compound,boolean structural) {
            double u = along(wx, wz) / lengthM;
            double v = across(wx, wz) / widthM;
            double radius2 = u * u + v * v;
            if (radius2 >= 1.0) return 0.0;
            // Joint obliquity deflects the thalweg. One side of the basin is more sheltered.
            double lateral = (v - bend * u * u) * (1.0 + skew * v);
            double longitudinal = u * (1.0 + 0.24 * u);
            double trough = 4.6 * longitudinal * longitudinal + 5.5 * lateral * lateral;
            if (compound) {
                // Oblique joint sets steer the trough. A resistant rib separates the two scoured hollows.
                double strike = bend / 0.29;
                double flex = lateral - 0.18 * strike * Math.sin(6 * u);
                double rib = smoothRamp(0.06, 0.19, Math.abs(skew)) * smoothRamp(0.13, 0.28, Math.abs(bend));
                double along = longitudinal + skew * v;
                double main = 4.9 * along * along + 6.8 * flex * flex;
                double flank = Math.copySign(0.28, skew);
                double arm = 7.0 * (u + 0.25) * (u + 0.25) + 14 * (v - flank) * (v - flank)
                        + 0.14 + 0.8 * (1 - Math.abs(strike));
                double spur = smoothRamp(0.05, 0.36, Math.abs(flex)) * (1 - smoothRamp(0, 0.20, Math.abs(u + 0.04)));
                trough = Math.min(main, arm) + 0.65 * rib * spur;
                if (structural) {
                    double transverse=smoothRamp(0.12,0.27,Math.abs(bend));
                    double partition=transverse*smoothRamp(0.06,0.16,Math.abs(skew));
                    double fork=0.36*Math.signum(skew);
                    // Coalescing headwalls leave a median rock rib. In an axial basin
                    // the resistant shoulder instead separates an upper rock step.
                    double side=5.4*(u+0.18)*(u+0.18)+8.2*(v-fork)*(v-fork)+0.08;
                    double step=9.7*(u+0.36)*(u+0.36)+6*lateral*lateral+0.22;
                    double keel=(1-smoothRamp(0.01,0.16,Math.abs(v-0.5*fork)))
                            *(1-smoothRamp(0.02,0.33,Math.abs(u+0.18)));
                    trough-=partition*Math.max(0,trough-side);
                    trough+=0.52*partition*keel;
                    trough-=(1-transverse)*smoothRamp(0.07,0.18,Math.abs(skew))*Math.max(0,trough-step);
                    trough+=0.22*(1-transverse)*(1-smoothRamp(0.015,0.10,Math.abs(u+0.21)));
                }
            }
            double targetM = floorM + depthM * trough;
            double excess = rockM - targetM;
            if (excess <= 0) return 0.0;

            // C1 at first contact and at the abrasion limit. A limit on work does not impose
            // a horizontal elevation plane: exhausted ice leaves the inherited bed gradients.
            double demanded = excess < 2.0 ? 0.25 * excess * excess : excess - 1.0;
            return limitedCut(demanded, cutLimitM) * (1.0 - smoothRamp(0.17, 1.0, radius2));
        }
    }

    static double limitedCut(double demand, double limit) {
        if (limit <= 0.0) return 0.0;
        double start = 0.70 * limit;
        if (demand <= start) return demand;
        double left = limit - start;
        return start + left * (demand - start) / (demand - start + left);
    }

    /** A lone opening fades at the edge of its compact support instead of dividing away the fade. */
    static double supportWeight(double sum) {
        return sum + 0.30 * (1.0 - smoothRamp(0.0, 0.60, sum));
    }

    /** One sample of the pre-incision surface and the distance advantage over the next summit. */
    record Flank(TectonicSkeletonExtractor.SkeletonSample skeleton, double bedM, double summitMarginM) {}

    interface Inherited {
        Flank at(int x, int z);
        double height(int x, int z);
    }

    private record Candidate(Site site, double score) {}

    static List<Site> choose(FoundationFieldBus bus, Inherited inherited, double summitX, double summitZ,
                             double[] openings, double snowErosion) {
        var candidates = new ArrayList<Candidate>();
        for (double azimuth : openings) {
            Candidate best = null;
            // Sample shoulders on the actual local opening, not in a world-aligned search grid.
            for (int sector = -1; sector <= 1; sector++) {
                double direction = azimuth + 0.14 * sector;
                double dx = Math.cos(direction), dz = Math.sin(direction);
                for (double radius = MIN_DISTANCE_M; radius <= MAX_DISTANCE_M; radius += 28.0) {
                    int x = (int) Math.round(summitX + radius * dx);
                    int z = (int) Math.round(summitZ + radius * dz);
                    var sample = inherited.at(x, z);
                var frame = com.geolab.worldgen.v6.prebatch.RegionalLandscape.from(bus);
                if (frame != null && frame.ranges() != null) {
                    var reach = frame.ranges().at(x,z);
                    if (reach != null && reach.weight()>0.60) continue;
                }
                if (frame!=null && frame.relief()!=null) {
                    var reach=frame.relief().at(x,z);
                    if (reach!=null && (reach.edge()<MAX_RADIUS_M || reach.weight()>0.60)) continue;
                }
                    var s = sample.skeleton();
                    if (s.primarySummitX() != summitX || s.primarySummitZ() != summitZ
                            || s.cirqueBowlAffinity() < 0.51 || s.ridgeCrestAffinity() > 0.48
                            || sample.summitMarginM() < 96.0 || sample.bedM() < s.valleyFloorBaseM() + 48.0) continue;
                    // An inherited hollow may now lie above or below the modern snowline.
                    if (s.region() != null ? snowErosion < 0.10
                            : sample.bedM() >= bus.localElaElevationM(x, z) - 45.0) continue;
                    var candidate = shoulder(bus, inherited, x, z, dx, dz, sample, snowErosion);
                    if (candidate != null && (best == null || candidate.score() > best.score())) best = candidate;
                }
            }
            if (best != null) candidates.add(best);
        }
        candidates.sort(Comparator.comparingDouble(Candidate::score).reversed());
        var sites = new ArrayList<Site>();
        for (var candidate : candidates) {
            var site = candidate.site();
            boolean isolated = true;
            for (var other : sites) {
                if (Math.hypot(site.x - other.x, site.z - other.z) < site.lengthM + other.lengthM + 2.0) {
                    isolated = false;
                    break;
                }
            }
            if (isolated) sites.add(site);
        }
        return List.copyOf(sites);
    }

    private static Candidate shoulder(FoundationFieldBus bus, Inherited bed, int x, int z,
                                      double radialX, double radialZ, Flank flank, double snowErosion) {
        var s = flank.skeleton();
        double gradX = (bed.height(x - 8, z) - bed.height(x + 8, z)) / 16.0;
        double gradZ = (bed.height(x, z - 8) - bed.height(x, z + 8)) / 16.0;
        double gradient = Math.hypot(gradX, gradZ);
        if (gradient > 1.90 || gradX * radialX + gradZ * radialZ < -0.15) return null;

        // Deflect the outlet towards the downslope stress gradient, retaining its parent aspect.
        double vx = gradX + 0.48 * radialX;
        double vz = gradZ + 0.48 * radialZ;
        double speed = Math.hypot(vx, vz);
        double dx = vx / speed, dz = vz / speed;
        double strength = bus.lithologyAt(x, (int) Math.round(flank.bedM()), z).ucsMpa();
        double weak = 1.0 - smoothRamp(76.0, 220.0, strength);
        double work = smoothRamp(20.0, 140.0, s.cirqueOverdeepeningM());
        double length = Math.min(0.5 * flank.summitMarginM() - 2.0,
                Math.min(MAX_RADIUS_M, 48.0 + 20.0 * work + 14.0 * snowErosion));
        double width = length * clamp(0.91 - 0.14 * s.cirqueElongation() + 0.09 * weak, 0.52, 0.88);
        double cutLimitM = 26.0 + 38.0 * work + 12.0 * weak + 6.0 * snowErosion;
        int lipX = (int) Math.round(x + 0.42 * length * dx);
        int lipZ = (int) Math.round(z + 0.42 * length * dz);
        double lip = bed.height(lipX, lipZ);
        double drop = flank.bedM() - lip;
        if (drop < 1.0 || drop > cutLimitM * 0.75) return null;
        double head = bed.height((int) Math.round(x - 0.45 * length * dx),
                (int) Math.round(z - 0.45 * length * dz));
        if (head < flank.bedM() - 2.0) return null;

        double joint = bus.stressAt(x, z).jointStrikeRad() - Math.atan2(dz, dx);
        double depth = 4.5 + 6.5 * work + 3.0 * weak + 1.5 * snowErosion;
        var site = new Site(x, z, dx, dz, length, width, lip - depth, depth, cutLimitM,
                0.29 * Math.sin(2.0 * joint), 0.19 * Math.cos(joint));
        double score = s.cirqueBowlAffinity() + 0.50 * work + 0.20 * weak
                + 0.35 * smoothRamp(3.0, 40.0, head - flank.bedM()) - 0.55 * gradient;
        return new Candidate(site, score);
    }
}
