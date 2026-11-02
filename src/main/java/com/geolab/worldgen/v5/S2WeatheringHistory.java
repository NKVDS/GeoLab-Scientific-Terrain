package com.geolab.worldgen.v5;

import com.geolab.worldgen.natural.CoverLimitedWeathering;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

/** Local weathering history only, not complete alpine landscape history or gravity equilibration. */
public final class S2WeatheringHistory {
    public static final String VERSION = "s2-local-weathering-history-v3";
    public static final double RATE = .00005, DECAY = .5, POROSITY = .35;
    public static final double DURATION_YEARS = 1000;
    public record Epoch(double endYear, double removedRockMetres, double retainedSolidMetres,
                        double bedrockY, double coverMetres) {}
    public record Column(double initialY, double bedrockY, double coverMetres, List<Epoch> history) {
        public Column { history = List.copyOf(history); }
        public double surfaceY() { return bedrockY + coverMetres; }
        public int rockTop() { return (int) Math.round(bedrockY); }
        public int surfaceTop() { return (int) Math.round(surfaceY()); }
    }
    private S2WeatheringHistory() {}
    public static Column evolve(double initialY, double rate, double duration, int steps, BooleanSupplier cancelled) {
        if (!Double.isFinite(initialY) || initialY < -48 || initialY > 304
                || !Double.isFinite(rate) || rate < 0 || rate > .0001
                || !Double.isFinite(duration) || duration < 0 || duration > 2000 || steps < 1 || steps > 64
                || cancelled == null) throw new IllegalArgumentException("Unsupported S2 weathering request");
        var history = new ArrayList<Epoch>();
        double rock = initialY, solid = 0;
        for (int i=0;i<steps;i++) {
            if(cancelled.getAsBoolean()) throw new CancellationException("S2 weathering cancelled");
            double loss = CoverLimitedWeathering.bedrockLoss(rate, DECAY, solid/(1-POROSITY), POROSITY, duration/steps);
            rock -= loss; solid += loss;
            history.add(new Epoch(duration*(i+1)/steps,loss,solid,rock,solid/(1-POROSITY)));
        }
        if(cancelled.getAsBoolean()) throw new CancellationException("S2 weathering cancelled");
        return new Column(initialY,rock,solid/(1-POROSITY),history);
    }
    public static Column sample(S2InheritedRelief inherited, int x, int z) {
        return evolve(inherited.elevation(x,z), RATE, DURATION_YEARS, 4, () -> false);
    }
}
