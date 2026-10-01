package com.geolab.worldgen.metre;

import java.util.List;

/** Explicit native cross-section proposal on a frozen reach. Factors consume
 * its actual area, historical ice work and rock slopes; metre shoulders are
 * continuous monotone cuts, not added platforms. These are teaching geometry
 * proxies, not an ice-dynamics solution or final landform classification. */
public record MetreValleySection(String processId, String parentEvidence, List<Station> stations) {
    public record Shoulder(double riseAboveFloorMetres, double verticalSpanMetres, double retainedSlope) {
        public Shoulder {
            if (!Double.isFinite(riseAboveFloorMetres) || riseAboveFloorMetres < 0
                    || !Double.isFinite(verticalSpanMetres) || verticalSpanMetres < 0
                    || !Double.isFinite(retainedSlope) || retainedSlope < 0 || retainedSlope > 1)
                throw new IllegalArgumentException("Invalid native valley shoulder");
        }
        public static Shoulder none() { return new Shoulder(0, 0, 1); }
        public double cutRise(double wallRise) {
            if (!Double.isFinite(wallRise) || wallRise < 0)
                throw new IllegalArgumentException("Invalid wall height");
            return wallRise - (1 - retainedSlope)
                    * Math.max(0, Math.min(verticalSpanMetres, wallRise - riseAboveFloorMetres));
        }
    }
    public record Station(double fraction, double floorWidthFactor, double leftWallFactor,
                          double rightWallFactor, Shoulder leftShoulder, Shoulder rightShoulder) {
        public Station {
            if (!Double.isFinite(fraction) || fraction < 0 || fraction > 1)
                throw new IllegalArgumentException("Outside native reach");
            for (double factor : new double[]{floorWidthFactor, leftWallFactor, rightWallFactor})
                if (!Double.isFinite(factor) || factor < .25 || factor > 4)
                    throw new IllegalArgumentException("Cross-section factor outside declared proxy range");
            java.util.Objects.requireNonNull(leftShoulder); java.util.Objects.requireNonNull(rightShoulder);
        }
        public static Station neutral(double fraction) {
            return new Station(fraction, 1, 1, 1, Shoulder.none(), Shoulder.none());
        }
    }
    public MetreValleySection {
        if (processId == null || processId.isBlank() || parentEvidence == null || parentEvidence.isBlank())
            throw new IllegalArgumentException("Missing native section provenance");
        stations = List.copyOf(stations);
        if (stations.size() < 2 || stations.size() > 64
                || !stations.get(0).equals(Station.neutral(0))
                || !stations.get(stations.size() - 1).equals(Station.neutral(1)))
            throw new IllegalArgumentException("Cross-sections must preserve both complete shared port sections");
        for (int i = 1; i < stations.size(); i++)
            if (stations.get(i).fraction() <= stations.get(i - 1).fraction())
                throw new IllegalArgumentException("Unordered section stations");
    }
    public Station at(double fraction) {
        if (!Double.isFinite(fraction) || fraction < 0 || fraction > 1)
            throw new IllegalArgumentException("Outside native reach");
        for (int i = 1; i < stations.size(); i++) {
            Station a = stations.get(i - 1), b = stations.get(i);
            if (fraction <= b.fraction()) {
                double t = (fraction - a.fraction()) / (b.fraction() - a.fraction());
                t = t * t * (3 - 2 * t);
                return new Station(fraction, mix(a.floorWidthFactor(), b.floorWidthFactor(), t),
                        mix(a.leftWallFactor(), b.leftWallFactor(), t), mix(a.rightWallFactor(), b.rightWallFactor(), t),
                        mix(a.leftShoulder(), b.leftShoulder(), t), mix(a.rightShoulder(), b.rightShoulder(), t));
            }
        }
        return stations.get(stations.size() - 1);
    }
    public double maximumFloorFactor() { return stations.stream().mapToDouble(Station::floorWidthFactor).max().orElseThrow(); }
    public double minimumWallFactor() {
        return stations.stream().mapToDouble(s -> Math.min(s.leftWallFactor(), s.rightWallFactor())).min().orElseThrow();
    }
    public double maximumShoulderLowering() {
        return stations.stream().mapToDouble(s -> Math.max(s.leftShoulder().verticalSpanMetres(),
                s.rightShoulder().verticalSpanMetres())).max().orElseThrow();
    }
    private static Shoulder mix(Shoulder a, Shoulder b, double t) {
        return new Shoulder(mix(a.riseAboveFloorMetres(), b.riseAboveFloorMetres(), t),
                mix(a.verticalSpanMetres(), b.verticalSpanMetres(), t), mix(a.retainedSlope(), b.retainedSlope(), t));
    }
    private static double mix(double a, double b, double t) { return a + (b - a) * t; }
}
