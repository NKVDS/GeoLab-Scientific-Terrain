package com.geolab.worldgen.v5;

import java.nio.charset.StandardCharsets;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

/** Fixed planimetric support ledger; snow persists as water equivalent, never firn or ice. */
public final class S2SeasonalSnowIceHistory {
    private S2SeasonalSnowIceHistory() {}
    public static final String VERSION = "s2-seasonal-snow-ice-history-v1";
    public enum Status { COMPLETE, REJECTED, WORK_BUDGET, CANCELLED }
    public record Site(String sourceIdentity, String supportId, double areaSquareMetres,
            double initialSnowWaterCubicMetres, double initialIceCubicMetres, String initialEvidence) {}
    public record Epoch(String id, double durationYears, double surfaceElevationMetres,
            double referenceTemperatureCelsius, double referenceElevationMetres,
            double lapseCelsiusPerMetre, double precipitationWaterMetresPerYear,
            double allSnowCelsius, double allRainCelsius, double meltThresholdCelsius,
            double meltWaterMetresPerKelvinYear, boolean ablationSeasonEnd, String evidence) {}
    public record Plan(Site site, double iceDensity, double waterDensity,
            List<Epoch> epochs, long maximumEpochVisits) {
        public Plan {
            if (epochs != null) epochs = Collections.unmodifiableList(new ArrayList<>(epochs));
        }
    }
    /** Volumes are cubic metres; snow and liquid are water equivalent, ice is physical volume. */
    public record Step(String epochId, boolean ablationSeasonEnd, double temperatureCelsius,
            double initialSnowWater, double initialIce, double precipitationWater,
            double snowfallWater, double rainWater, double requestedMeltWater,
            double meltedSnowWater, double meltedIce, double meltWater,
            double finalSnowWater, double finalIce, double waterResidual) {}
    public record Result(Status status, List<Step> steps, String fingerprint) {
        public Result {
            steps = List.copyOf(steps);
            if (status == null || (status == Status.COMPLETE
                    ? steps.isEmpty() || fingerprint == null || fingerprint.isBlank()
                    : !steps.isEmpty() || fingerprint != null))
                throw new IllegalArgumentException("Atomic result required");
        }
    }

    public static Result evaluate(Plan plan, BooleanSupplier cancelled) {
        try {
            poll(cancelled);
            require(cancelled != null && plan != null && plan.site() != null && plan.epochs() != null);
            require(!plan.epochs().isEmpty() && plan.epochs().size() <= 1024
                    && plan.maximumEpochVisits() > 0 && plan.maximumEpochVisits() <= 1024);
            var site = plan.site();
            text(site.sourceIdentity()); text(site.supportId()); text(site.initialEvidence());
            positive(site.areaSquareMetres()); nonnegative(site.initialSnowWaterCubicMetres());
            nonnegative(site.initialIceCubicMetres()); positive(plan.iceDensity()); positive(plan.waterDensity());
            require(plan.iceDensity() <= plan.waterDensity());
            double ratio = divide(plan.iceDensity(), plan.waterDensity());
            double snow = site.initialSnowWaterCubicMetres(), ice = site.initialIceCubicMetres();
            var steps = new ArrayList<Step>(); var ids = new HashSet<String>();
            long visits = 0;
            for (var epoch : plan.epochs()) {
                poll(cancelled);
                if (++visits > plan.maximumEpochVisits()) return failure(Status.WORK_BUDGET);
                require(epoch != null); text(epoch.id()); text(epoch.evidence()); require(ids.add(epoch.id()));
                positive(epoch.durationYears()); finite(epoch.surfaceElevationMetres());
                finite(epoch.referenceTemperatureCelsius()); finite(epoch.referenceElevationMetres());
                finite(epoch.lapseCelsiusPerMetre()); nonnegative(epoch.precipitationWaterMetresPerYear());
                finite(epoch.allSnowCelsius()); finite(epoch.allRainCelsius()); finite(epoch.meltThresholdCelsius());
                nonnegative(epoch.meltWaterMetresPerKelvinYear());
                require(epoch.allSnowCelsius() < epoch.allRainCelsius());
                double temperature = add(epoch.referenceTemperatureCelsius(), signedProduct(epoch.lapseCelsiusPerMetre(),
                        subtract(epoch.surfaceElevationMetres(), epoch.referenceElevationMetres())));
                double fraction = temperature <= epoch.allSnowCelsius() ? 1 : temperature >= epoch.allRainCelsius() ? 0
                        : divide(subtract(epoch.allRainCelsius(), temperature), subtract(epoch.allRainCelsius(), epoch.allSnowCelsius()));
                double precipitation = product(epoch.precipitationWaterMetresPerYear(), epoch.durationYears(), site.areaSquareMetres());
                double snowfall = product(precipitation, fraction), rain = subtract(precipitation, snowfall);
                double availableSnow = add(snow, snowfall);
                double request = product(epoch.meltWaterMetresPerKelvinYear(),
                        Math.max(0, subtract(temperature, epoch.meltThresholdCelsius())), epoch.durationYears(), site.areaSquareMetres());
                double meltedSnow = Math.min(availableSnow, request);
                double iceWater = product(ice, ratio);
                double meltedIceWater = Math.min(iceWater, subtract(request, meltedSnow));
                double meltedIce = meltedIceWater == iceWater ? ice : divide(meltedIceWater, ratio);
                double finalSnow = subtract(availableSnow, meltedSnow), finalIce = subtract(ice, meltedIce);
                nonnegative(finalSnow); nonnegative(finalIce); nonnegative(rain);
                double melt = add(meltedSnow, meltedIceWater);
                double before = add(add(snow, iceWater), precipitation);
                double after = add(add(finalSnow, product(finalIce, ratio)), add(rain, melt));
                double residual = subtract(before, after), scale = Math.max(before, after);
                require(residual == 0 || Math.abs(residual) <= 8 * Math.ulp(scale)
                        || (scale > 0 && Math.abs(residual) / scale <= 1e-10));
                steps.add(new Step(epoch.id(), epoch.ablationSeasonEnd(), temperature, snow, ice, precipitation,
                        snowfall, rain, request, meltedSnow, meltedIce, melt, finalSnow, finalIce, residual));
                snow = finalSnow; ice = finalIce;
            }
            poll(cancelled);
            String fingerprint = fingerprint(plan, steps);
            poll(cancelled);
            return new Result(Status.COMPLETE, steps, fingerprint);
        } catch (CancellationException exception) { return failure(Status.CANCELLED);
        } catch (IllegalArgumentException | NullPointerException exception) { return failure(Status.REJECTED); }
    }

    private static String fingerprint(Plan plan, List<Step> steps) {
        try {
            var bytes = new ByteArrayOutputStream();
            var out = new DataOutputStream(bytes);
            write(out, VERSION); write(out, plan); write(out, Status.COMPLETE.name()); write(out, steps);
            out.flush();
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(bytes.toByteArray()));
        } catch (NoSuchAlgorithmException | IOException | ReflectiveOperationException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
    private static void write(DataOutputStream out, Object value) throws IOException, ReflectiveOperationException {
        if (value instanceof String string) {
            byte[] bytes = string.getBytes(StandardCharsets.UTF_8); out.writeInt(bytes.length); out.write(bytes);
        } else if (value instanceof Double number) out.writeDouble(number);
        else if (value instanceof Long number) out.writeLong(number);
        else if (value instanceof Boolean flag) out.writeBoolean(flag);
        else if (value instanceof List<?> list) {
            out.writeInt(list.size()); for (var item : list) write(out, item);
        } else {
            for (var component : value.getClass().getRecordComponents()) write(out, component.getAccessor().invoke(value));
        }
    }
    private static double product(double... values) {
        double result = 1;
        for (double value : values) { nonnegative(value); double next = result * value;
            nonnegative(next); require(result == 0 || value == 0 || next > 0); result = next; }
        return result;
    }
    private static double signedProduct(double a, double b) {
        double value = a * b; finite(value); require(a == 0 || b == 0 || value != 0); return value;
    }
    private static double divide(double a, double b) {
        nonnegative(a); positive(b); double value = a / b; nonnegative(value); require(a == 0 || value > 0); return value;
    }
    private static double add(double a, double b) { double value = a + b; finite(value); return value; }
    private static double subtract(double a, double b) { double value = a - b; finite(value); return value; }
    private static void finite(double value) { require(Double.isFinite(value)); }
    private static void positive(double value) { require(Double.isFinite(value) && value > 0); }
    private static void nonnegative(double value) { require(Double.isFinite(value) && value >= 0); }
    private static void text(String value) { require(value != null && !value.isBlank()); }
    private static void require(boolean value) { if (!value) throw new IllegalArgumentException("Invalid seasonal ledger contract"); }
    private static void poll(BooleanSupplier cancelled) {
        if (Thread.currentThread().isInterrupted() || (cancelled != null && cancelled.getAsBoolean())) throw new CancellationException();
    }
    private static Result failure(Status status) { return new Result(status, List.of(), null); }
}
