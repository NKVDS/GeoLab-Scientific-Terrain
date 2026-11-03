package com.geolab.worldgen.v5;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

/**
 * Local surface mass ledger over caller-declared, constant-temperature intervals.
 * Surface elevation is an explicit input, never inferred from ice volume or area.
 * Snow is instantaneous ice-equivalent mass; no transport, firn delay, refreezing,
 * sublimation, avalanche, geometry evolution or terrain inference is represented.
 * This interval-temperature melt calculation is not an annual-mean PDD claim.
 * Source and evidence strings declare identity, not authentication.
 */
public final class S2SurfaceIceHistory {
    private S2SurfaceIceHistory() {}
    public static final String VERSION = "s2-surface-ice-history-v1";
    public enum Status { COMPLETE, REJECTED, WORK_BUDGET, CANCELLED }

    public record Site(String sourceIdentity, String supportId, double areaSquareMetres,
                       double initialIceCubicMetres, String initialEvidence) {}
    public record Epoch(String id, double durationYears, double surfaceElevationMetres,
            double referenceTemperatureCelsius, double referenceElevationMetres,
            double lapseCelsiusPerMetre, double precipitationWaterMetresPerYear,
            double allSnowCelsius, double allRainCelsius, double meltThresholdCelsius,
            double meltWaterMetresPerKelvinYear, String evidence) {}
    public record Plan(Site site, double iceDensity, double waterDensity,
                       List<Epoch> epochs, long maximumEpochVisits) {
        public Plan {
            if (epochs != null) epochs = Collections.unmodifiableList(new ArrayList<>(epochs));
        }
    }
    /** All ice and water quantities are volumes in cubic metres. */
    public record Step(String epochId, double initialIce, double temperatureCelsius,
            double precipitationWater, double snowWater, double rainWater,
            double accumulatedIce, double requestedMeltIce, double meltedIce,
            double meltWater, double finalIce, double iceResidual, double waterResidual) {}
    public record Result(Status status, List<Step> steps, String fingerprint) {
        public Result {
            steps = List.copyOf(steps);
            if (status == null || (status != Status.COMPLETE && (!steps.isEmpty() || fingerprint != null)))
                throw new IllegalArgumentException("Atomic result required");
        }
    }

    public static Result evaluate(Plan plan, BooleanSupplier cancelled) {
        try {
            poll(cancelled);
            require(cancelled != null && plan != null && plan.site() != null && plan.epochs() != null);
            require(!plan.epochs().isEmpty() && plan.epochs().size() <= 1024 && plan.maximumEpochVisits() >= 1
                    && plan.maximumEpochVisits() <= 1024);
            var site = plan.site();
            text(site.sourceIdentity()); text(site.supportId()); text(site.initialEvidence());
            positive(site.areaSquareMetres()); nonnegative(site.initialIceCubicMetres());
            positive(plan.iceDensity()); positive(plan.waterDensity());
            require(plan.iceDensity() <= plan.waterDensity());
            double ratio = divide(plan.waterDensity(), plan.iceDensity());
            var ids = new HashSet<String>();
            var steps = new ArrayList<Step>();
            double initial = site.initialIceCubicMetres();
            long visits = 0;
            for (var epoch : plan.epochs()) {
                poll(cancelled);
                if (++visits > plan.maximumEpochVisits()) return failure(Status.WORK_BUDGET);
                require(epoch != null);
                text(epoch.id()); text(epoch.evidence()); require(ids.add(epoch.id()));
                positive(epoch.durationYears()); finite(epoch.surfaceElevationMetres());
                finite(epoch.referenceTemperatureCelsius()); finite(epoch.referenceElevationMetres());
                finite(epoch.lapseCelsiusPerMetre()); nonnegative(epoch.precipitationWaterMetresPerYear());
                finite(epoch.allSnowCelsius()); finite(epoch.allRainCelsius());
                finite(epoch.meltThresholdCelsius()); nonnegative(epoch.meltWaterMetresPerKelvinYear());
                require(epoch.allSnowCelsius() < epoch.allRainCelsius());
                double span = difference(epoch.allRainCelsius(), epoch.allSnowCelsius());
                positive(span);
                double elevationDifference = difference(epoch.surfaceElevationMetres(), epoch.referenceElevationMetres());
                double temperatureAdjustment = signedProduct(epoch.lapseCelsiusPerMetre(), elevationDifference);
                double temperature = sum(epoch.referenceTemperatureCelsius(), temperatureAdjustment);
                double snowFraction;
                if (temperature <= epoch.allSnowCelsius()) snowFraction = 1;
                else if (temperature >= epoch.allRainCelsius()) snowFraction = 0;
                else snowFraction = divide(difference(epoch.allRainCelsius(), temperature), span);
                require(snowFraction >= 0 && snowFraction <= 1);
                double precipitation = product(epoch.precipitationWaterMetresPerYear(),
                        epoch.durationYears(), site.areaSquareMetres());
                double snow = product(precipitation, snowFraction);
                double rain = difference(precipitation, snow); nonnegative(rain);
                double accumulation = product(snow, ratio);
                double available = sum(initial, accumulation); nonnegative(available);
                double meltExcess = difference(temperature, epoch.meltThresholdCelsius());
                double requested = product(epoch.meltWaterMetresPerKelvinYear(), Math.max(0, meltExcess),
                        epoch.durationYears(), site.areaSquareMetres(), ratio);
                double melted = Math.min(available, requested); nonnegative(melted);
                double remaining = difference(available, melted); nonnegative(remaining);
                double meltWater = divide(melted, ratio);
                double iceResidual = difference(difference(available, melted), remaining);
                double exchangeWater = signedDivide(difference(initial, remaining), ratio);
                double waterResidual = difference(difference(sum(exchangeWater, precipitation), rain), meltWater);
                double iceScale = maximum(initial, accumulation, available, melted, remaining);
                double waterScale = maximum(divide(initial, ratio), divide(remaining, ratio), precipitation,
                        rain, meltWater, Math.abs(exchangeWater));
                require(balanced(iceResidual, iceScale) && balanced(waterResidual, waterScale));
                steps.add(new Step(epoch.id(), initial, temperature, precipitation, snow, rain, accumulation,
                        requested, melted, meltWater, remaining, iceResidual, waterResidual));
                initial = remaining;
            }
            poll(cancelled);
            String fingerprint = fingerprint(plan, steps);
            poll(cancelled);
            return new Result(Status.COMPLETE, steps, fingerprint);
        } catch (CancellationException failure) { return failure(Status.CANCELLED);
        } catch (IllegalArgumentException | NullPointerException failure) { return failure(Status.REJECTED);
        }
    }

    private static String fingerprint(Plan plan, List<Step> steps) {
        try {
            var bytes = new ByteArrayOutputStream(); var out = new DataOutputStream(bytes);
            writeString(out, VERSION);
            var site = plan.site();
            writeString(out, site.sourceIdentity()); writeString(out, site.supportId());
            out.writeDouble(site.areaSquareMetres()); out.writeDouble(site.initialIceCubicMetres());
            writeString(out, site.initialEvidence());
            out.writeDouble(plan.iceDensity()); out.writeDouble(plan.waterDensity());
            out.writeLong(plan.maximumEpochVisits()); out.writeInt(plan.epochs().size());
            for (var epoch : plan.epochs()) {
                writeString(out, epoch.id()); out.writeDouble(epoch.durationYears());
                out.writeDouble(epoch.surfaceElevationMetres()); out.writeDouble(epoch.referenceTemperatureCelsius());
                out.writeDouble(epoch.referenceElevationMetres()); out.writeDouble(epoch.lapseCelsiusPerMetre());
                out.writeDouble(epoch.precipitationWaterMetresPerYear()); out.writeDouble(epoch.allSnowCelsius());
                out.writeDouble(epoch.allRainCelsius()); out.writeDouble(epoch.meltThresholdCelsius());
                out.writeDouble(epoch.meltWaterMetresPerKelvinYear()); writeString(out, epoch.evidence());
            }
            writeString(out, Status.COMPLETE.name()); out.writeInt(steps.size());
            for (var step : steps) {
                writeString(out, step.epochId()); out.writeDouble(step.initialIce());
                out.writeDouble(step.temperatureCelsius()); out.writeDouble(step.precipitationWater());
                out.writeDouble(step.snowWater()); out.writeDouble(step.rainWater());
                out.writeDouble(step.accumulatedIce()); out.writeDouble(step.requestedMeltIce());
                out.writeDouble(step.meltedIce()); out.writeDouble(step.meltWater());
                out.writeDouble(step.finalIce()); out.writeDouble(step.iceResidual()); out.writeDouble(step.waterResidual());
            }
            out.flush();
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes.toByteArray()));
        } catch (IOException | NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }

    private static void writeString(DataOutputStream out, String value) throws IOException {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8); out.writeInt(bytes.length); out.write(bytes);
    }
    private static double product(double... factors) {
        double result = 1;
        for (double factor : factors) {
            nonnegative(factor);
            double next = result * factor; nonnegative(next);
            require(result == 0 || factor == 0 || next > 0);
            result = next;
        }
        return result;
    }
    private static double signedProduct(double a, double b) {
        double value = a * b; finite(value); require(a == 0 || b == 0 || value != 0); return value;
    }
    private static double divide(double a, double b) {
        nonnegative(a); positive(b);
        double value = a / b; nonnegative(value); require(a == 0 || value > 0); return value;
    }
    private static double signedDivide(double a, double b) {
        finite(a); positive(b);
        double value = a / b; finite(value); require(a == 0 || value != 0); return value;
    }
    private static double sum(double a, double b) { double value = a + b; finite(value); return value; }
    private static double difference(double a, double b) { double value = a - b; finite(value); return value; }
    private static double maximum(double... values) {
        double result = 0;
        for (double value : values) { nonnegative(value); result = Math.max(result, value); }
        return result;
    }
    private static boolean balanced(double residual, double scale) {
        finite(residual); nonnegative(scale);
        return residual == 0 || (scale > 0 && (Math.abs(residual) / scale <= 1e-10
                || Math.abs(residual) <= 8 * Math.ulp(scale)));
    }
    private static void require(boolean condition) {
        if (!condition) throw new IllegalArgumentException("Invalid surface ice history contract");
    }
    private static void finite(double value) { require(Double.isFinite(value)); }
    private static void nonnegative(double value) { require(Double.isFinite(value) && value >= 0); }
    private static void positive(double value) { require(Double.isFinite(value) && value > 0); }
    private static void text(String value) { require(value != null && !value.isBlank()); }
    private static void poll(BooleanSupplier cancelled) {
        if (Thread.currentThread().isInterrupted() || (cancelled != null && cancelled.getAsBoolean()))
            throw new CancellationException();
    }
    private static Result failure(Status status) { return new Result(status, List.of(), null); }
}
