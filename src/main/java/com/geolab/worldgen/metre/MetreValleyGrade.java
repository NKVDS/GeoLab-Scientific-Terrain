package com.geolab.worldgen.metre;

import java.util.List;

/** Native-metre longitudinal erosion proposal on an existing directed reach.
 * Knots are dimensionless; the network supplies the actual length, bed heights,
 * catchment, widths and common confluence ports. No old teaching-window route,
 * water head, coordinate scaling, default template or material credit is used.
 * A proposed kind is not a certificate that the final valley still exposes it. */
public record MetreValleyGrade(String processId, String parentEvidence, Kind kind, List<Knot> knots) {
    public enum Kind { HANGING_TRIBUTARY, ROCK_BAR_STEPS }
    public record Knot(double fraction, double descent) {
        public Knot {
            if (!Double.isFinite(fraction) || !Double.isFinite(descent)
                    || fraction < 0 || fraction > 1 || descent < 0 || descent > 1)
                throw new IllegalArgumentException("Invalid normalized native valley grade");
        }
    }
    public MetreValleyGrade {
        if (processId == null || processId.isBlank() || parentEvidence == null || parentEvidence.isBlank() || kind == null)
            throw new IllegalArgumentException("Missing native longitudinal erosion provenance");
        knots = List.copyOf(knots);
        if (knots.size() < 4 || knots.size() > 64 || !knots.get(0).equals(new Knot(0, 0))
                || !knots.get(knots.size() - 1).equals(new Knot(1, 1)))
            throw new IllegalArgumentException("Native grade must preserve both shared bed ports");
        for (int i = 1; i < knots.size(); i++)
            if (knots.get(i).fraction() <= knots.get(i - 1).fraction()
                    || knots.get(i).descent() < knots.get(i - 1).descent())
                throw new IllegalArgumentException("Native valley grade must descend monotonically");
    }

    public double descentAt(double fraction) {
        if (!Double.isFinite(fraction) || fraction < 0 || fraction > 1)
            throw new IllegalArgumentException("Outside native longitudinal reach");
        for (int i = 1; i < knots.size(); i++) {
            Knot a = knots.get(i - 1), b = knots.get(i);
            if (fraction <= b.fraction()) {
                double t = (fraction - a.fraction()) / (b.fraction() - a.fraction());
                return a.descent() + (b.descent() - a.descent()) * t * t * (3 - 2 * t);
            }
        }
        return 1;
    }
}
