package com.geolab.worldgen.v5;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

/** Adds an auditable snow-layer chronology to the separate seasonal snow ledger. */
public final class S2SnowLayerHistory {
    private S2SnowLayerHistory() {}
    public static final String VERSION = "s2-snow-layer-history-v1";
    public static final long MAXIMUM_LAYER_OPERATIONS = 1_048_576;
    private static final String INITIAL_LAYER_ID = "initial-snow-stock";

    public enum Status { COMPLETE, REJECTED, WORK_BUDGET, CANCELLED }
    public enum Source { INITIAL_UNDATED_STOCK, EPOCH_SNOWFALL }

    public record Plan(S2SeasonalSnowIceHistory.Plan seasonalPlan, long maximumLayerOperations) {}

    /** Package-only attachment receipt; unsuccessful work never exposes a partial chronology. */
    record TraceResult(Result history, long layerOperations) {}

    /** Final cohort receipts retain layers that were completely melted as well as survivors. */
    public record Layer(String id, Source source, String sourceEpochId, String evidence,
            double initialSnowWater, double finalSnowWater, double cumulativeMeltWater,
            int ablationSeasonEndsSurvived) {}

    /** Per-interval surface ablation is allocated from newest snow layer to oldest. */
    public record LayerMelt(String layerId, String epochId, double snowWaterMelted) {}

    /** The compact event record plus the layer table is sufficient to replay the chronology. */
    public record EpochLayers(String epochId, boolean ablationSeasonEnd, double initialSnowWater,
            double snowfallWater, double meltedSnowWater, double finalSnowWater,
            String newLayerId, List<LayerMelt> surfaceMeltByLayer) {
        public EpochLayers {
            surfaceMeltByLayer = List.copyOf(surfaceMeltByLayer);
        }
    }

    public record Result(Status status, String seasonalFingerprint, List<EpochLayers> epochs,
            List<Layer> layers, String fingerprint) {
        public Result {
            epochs = List.copyOf(epochs);
            layers = List.copyOf(layers);
            if (status == null || (status == Status.COMPLETE
                    ? epochs.isEmpty() || seasonalFingerprint == null || seasonalFingerprint.isBlank()
                            || fingerprint == null || fingerprint.isBlank()
                    : !epochs.isEmpty() || !layers.isEmpty() || seasonalFingerprint != null || fingerprint != null))
                throw new IllegalArgumentException("Atomic result required");
        }
    }

    private static final class Cohort {
        final String id;
        final Source source;
        final String sourceEpochId;
        final String evidence;
        final double initial;
        double remaining;
        double melted;
        int survivedEnds;

        Cohort(String id, Source source, String sourceEpochId, String evidence, double initial) {
            this.id = id;
            this.source = source;
            this.sourceEpochId = sourceEpochId;
            this.evidence = evidence;
            this.initial = initial;
            this.remaining = initial;
        }

        Layer receipt() {
            return new Layer(id, source, sourceEpochId, evidence, initial, remaining, melted, survivedEnds);
        }
    }

    private static final class Counter {
        final long limit;
        long operations;
        Counter(long limit) { this.limit = limit; }
        boolean visit() {
            if (operations >= limit) return false;
            operations++;
            return true;
        }
    }

    public static Result evaluate(Plan plan, BooleanSupplier cancelled) {
        try {
            poll(cancelled);
            require(plan != null && plan.seasonalPlan() != null);
            require(plan.maximumLayerOperations() > 0
                    && plan.maximumLayerOperations() <= MAXIMUM_LAYER_OPERATIONS);
            var seasonal = S2SeasonalSnowIceHistory.evaluate(plan.seasonalPlan(), cancelled);
            poll(cancelled);
            if (seasonal.status() != S2SeasonalSnowIceHistory.Status.COMPLETE)
                return failure(Status.valueOf(seasonal.status().name()));
            return attachValidated(plan, seasonal, cancelled).history();
        } catch (CancellationException failure) {
            return failure(Status.CANCELLED);
        } catch (IllegalArgumentException | NullPointerException failure) {
            return failure(Status.REJECTED);
        }
    }

    /** Caller must supply the completed ledger for this exact, already validated seasonal plan. */
    static TraceResult attachValidated(Plan plan, S2SeasonalSnowIceHistory.Result seasonal,
            BooleanSupplier cancelled) {
        require(seasonal.status() == S2SeasonalSnowIceHistory.Status.COMPLETE);
        require(plan.maximumLayerOperations() >= 0
                && plan.maximumLayerOperations() <= MAXIMUM_LAYER_OPERATIONS);
        var site = plan.seasonalPlan().site();
        var cohorts = new ArrayList<Cohort>();
        var active = new ArrayList<Cohort>();
        if (site.initialSnowWaterCubicMetres() > 0) {
            var initial = new Cohort(INITIAL_LAYER_ID, Source.INITIAL_UNDATED_STOCK, null,
                    site.initialEvidence(), site.initialSnowWaterCubicMetres());
            cohorts.add(initial);
            active.add(initial);
        }
        double snowStock = site.initialSnowWaterCubicMetres();
        var epochs = new ArrayList<EpochLayers>();
        var counter = new Counter(plan.maximumLayerOperations());
        for (var step : seasonal.steps()) {
            poll(cancelled);
            require(balanced(snowStock - step.initialSnowWater(), step.initialSnowWater()));
            String newLayerId = null;
            if (step.snowfallWater() > 0) {
                if (!counter.visit()) return traceFailure(Status.WORK_BUDGET);
                newLayerId = "snowfall:" + step.epochId();
                var epoch = plan.seasonalPlan().epochs().get(epochs.size());
                var layer = new Cohort(newLayerId, Source.EPOCH_SNOWFALL, step.epochId(),
                        epoch.evidence(), step.snowfallWater());
                cohorts.add(layer);
                active.add(layer);
                snowStock = add(snowStock, step.snowfallWater());
            }

            double meltRemaining = step.meltedSnowWater();
            var meltReceipts = new ArrayList<LayerMelt>();
            while (meltRemaining > 0 && !active.isEmpty()) {
                poll(cancelled);
                if (!counter.visit()) return traceFailure(Status.WORK_BUDGET);
                var layer = active.get(active.size() - 1);
                double melted = Math.min(layer.remaining, meltRemaining);
                require(melted > 0);
                layer.remaining = melted == layer.remaining ? 0 : subtract(layer.remaining, melted);
                layer.melted = add(layer.melted, melted);
                snowStock = subtract(snowStock, melted);
                meltRemaining = melted == meltRemaining ? 0 : subtract(meltRemaining, melted);
                meltReceipts.add(new LayerMelt(layer.id, step.epochId(), melted));
                if (layer.remaining == 0) active.remove(active.size() - 1);
            }
            require(balanced(meltRemaining, step.meltedSnowWater()));
            double layeredSnow = 0;
            for (var layer : active) {
                poll(cancelled);
                if (!counter.visit()) return traceFailure(Status.WORK_BUDGET);
                layeredSnow = add(layeredSnow, layer.remaining);
            }
            require(balanced(snowStock - layeredSnow, step.finalSnowWater()));
            require(balanced(layeredSnow - step.finalSnowWater(), step.finalSnowWater()));
            snowStock = layeredSnow;

            if (step.ablationSeasonEnd()) {
                for (var layer : active) {
                    poll(cancelled);
                    if (!counter.visit()) return traceFailure(Status.WORK_BUDGET);
                    layer.survivedEnds = Math.addExact(layer.survivedEnds, 1);
                }
            }
            epochs.add(new EpochLayers(step.epochId(), step.ablationSeasonEnd(), step.initialSnowWater(),
                    step.snowfallWater(), step.meltedSnowWater(), step.finalSnowWater(), newLayerId,
                    meltReceipts));
        }

        var layers = new ArrayList<Layer>();
        double finalTotal = 0;
        for (var cohort : cohorts) {
            poll(cancelled);
            if (!counter.visit()) return traceFailure(Status.WORK_BUDGET);
            require(balanced(cohort.initial - cohort.melted - cohort.remaining, cohort.initial));
            finalTotal = add(finalTotal, cohort.remaining);
            layers.add(cohort.receipt());
        }
        double expectedFinal = seasonal.steps().get(seasonal.steps().size() - 1).finalSnowWater();
        require(balanced(finalTotal - expectedFinal, expectedFinal));
        poll(cancelled);
        String fingerprint = fingerprint(plan.maximumLayerOperations(), seasonal.fingerprint(), epochs, layers);
        poll(cancelled);
        return new TraceResult(new Result(Status.COMPLETE, seasonal.fingerprint(), epochs, layers, fingerprint),
                counter.operations);
    }

    private static String fingerprint(long budget, String seasonalFingerprint,
            List<EpochLayers> epochs, List<Layer> layers) {
        try {
            var bytes = new ByteArrayOutputStream();
            var out = new DataOutputStream(bytes);
            write(out, VERSION);
            write(out, budget);
            write(out, seasonalFingerprint);
            write(out, epochs.size());
            for (var epoch : epochs) {
                write(out, epoch.epochId());
                write(out, epoch.ablationSeasonEnd());
                write(out, epoch.initialSnowWater());
                write(out, epoch.snowfallWater());
                write(out, epoch.meltedSnowWater());
                write(out, epoch.finalSnowWater());
                write(out, epoch.newLayerId());
                write(out, epoch.surfaceMeltByLayer().size());
                for (var melt : epoch.surfaceMeltByLayer()) {
                    write(out, melt.layerId());
                    write(out, melt.epochId());
                    write(out, melt.snowWaterMelted());
                }
            }
            write(out, layers.size());
            for (var layer : layers) {
                write(out, layer.id());
                write(out, layer.source().name());
                write(out, layer.sourceEpochId());
                write(out, layer.evidence());
                write(out, layer.initialSnowWater());
                write(out, layer.finalSnowWater());
                write(out, layer.cumulativeMeltWater());
                write(out, layer.ablationSeasonEndsSurvived());
            }
            out.flush();
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes.toByteArray()));
        } catch (IOException | NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private static void write(DataOutputStream out, String value) throws IOException {
        if (value == null) { out.writeInt(-1); return; }
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        out.writeInt(bytes.length);
        out.write(bytes);
    }
    private static void write(DataOutputStream out, long value) throws IOException { out.writeLong(value); }
    private static void write(DataOutputStream out, int value) throws IOException { out.writeInt(value); }
    private static void write(DataOutputStream out, boolean value) throws IOException { out.writeBoolean(value); }
    private static void write(DataOutputStream out, double value) throws IOException { out.writeDouble(value); }

    private static double add(double a, double b) {
        double value = a + b;
        require(Double.isFinite(value) && value >= 0);
        return value;
    }
    private static double subtract(double a, double b) {
        double value = a - b;
        require(Double.isFinite(value) && value >= 0);
        return value;
    }
    private static boolean balanced(double residual, double scale) {
        return Double.isFinite(residual) && Double.isFinite(scale) && scale >= 0
                && (residual == 0 || (scale > 0 && Math.abs(residual) / scale <= 1e-10));
    }
    private static void require(boolean condition) {
        if (!condition) throw new IllegalArgumentException("Invalid snow layer history contract");
    }
    private static void poll(BooleanSupplier cancelled) {
        if (Thread.currentThread().isInterrupted() || (cancelled != null && cancelled.getAsBoolean()))
            throw new CancellationException();
    }
    private static Result failure(Status status) { return new Result(status, null, List.of(), List.of(), null); }
    private static TraceResult traceFailure(Status status) { return new TraceResult(failure(status), 0); }
}
