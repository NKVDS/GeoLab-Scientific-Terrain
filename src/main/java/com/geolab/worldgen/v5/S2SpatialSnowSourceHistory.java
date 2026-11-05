package com.geolab.worldgen.v5;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.lang.reflect.RecordComponent;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

/**
 * Explicit, uncalibrated snow-source accounting on seed-bound supports. The operator
 * split is an approximation: whole-interval snowfall, ordered transfers, snow-first
 * melt, closing stock. Transfers prescribe water-equivalent volumes, not wind,
 * avalanche triggers or paths. Rain and melt are liquid outflow accounts, not routed
 * runoff. No firn conversion, glacier inference, valley origin or terrain modification.
 */
public final class S2SpatialSnowSourceHistory {
    private S2SpatialSnowSourceHistory() {}
    public static final String VERSION = "s2-spatial-snow-source-history-v1";
    public static final long MAXIMUM_OPERATIONS = 1_048_576;
    public static final int MAXIMUM_EVENTS = 262144;
    public enum Status { COMPLETE, REJECTED, WORK_BUDGET, CANCELLED }
    public enum Kind { WIND_RELOCATION, AVALANCHE_RELOCATION, GRAVITATIONAL_RELOCATION,
                       BOUNDARY_INPUT, BOUNDARY_OUTPUT }
    public enum Stage { AFTER_SNOWFALL_BEFORE_MELT }
    public enum EndpointKind { CELL, DOMAIN_BOUNDARY }
    public record Endpoint(EndpointKind kind, int gridX, int gridZ) {
        public static Endpoint cell(int x, int z) { return new Endpoint(EndpointKind.CELL, x, z); }
        public static Endpoint boundary() { return new Endpoint(EndpointKind.DOMAIN_BOUNDARY, 0, 0); }
    }
    public record Event(String id, String epochId, Stage stage, Kind kind, Endpoint donor,
                        Endpoint receiver, double snowWaterCubicMetres, String evidence) {}
    /** Operations count two cell visits per epoch plus one per event; climate has its own bound. */
    public record Plan(S2SpatialSeasonalSnowIceHistory.Plan climatePlan, List<Event> events,
                       long maximumOperations) {
        public Plan {
            if (events != null) events = Collections.unmodifiableList(new ArrayList<>(events));
        }
    }
    public record CellEpoch(String epochId, double temperatureCelsius, double initialSnowWater,
            double initialIce, double precipitationWater, double directSnowfallWater, double rainWater,
            double requestedMeltWater, double internalInput, double internalOutput,
            double boundaryInput, double boundaryOutput, double meltedSnowWater, double meltedIce,
            double meltWater, double liquidOutflowWater, double finalSnowWater, double finalIce,
            double waterResidual) {}
    public record CellReport(int gridX, int gridZ, double centreX, double centreZ,
            double bedElevationMetres, double areaSquareMetres, List<CellEpoch> epochs) {
        public CellReport { epochs = List.copyOf(epochs); }
    }
    /** Boundary endpoints use zero stock placeholders; these are not domain-external inventories. */
    public record EventReceipt(Event event, double donorSnowBefore, double donorSnowAfter,
                               double receiverSnowBefore, double receiverSnowAfter) {}
    public record EpochTotal(String epochId, double initialSnowWater, double initialIce,
            double precipitationWater, double directSnowfallWater, double rainWater,
            double internalInput, double internalOutput, double boundaryInput, double boundaryOutput,
            double meltedSnowWater, double meltedIce, double meltWater, double liquidOutflowWater,
            double finalSnowWater, double finalIce, double waterResidual) {}
    public record Result(Status status, String climateSpatialFingerprint, List<CellReport> cells,
            List<EventReceipt> events, List<EpochTotal> totals, long operations, String fingerprint) {
        public Result {
            cells = List.copyOf(cells); events = List.copyOf(events); totals = List.copyOf(totals);
            require(status != null && (status == Status.COMPLETE
                    ? !cells.isEmpty() && !totals.isEmpty() && climateSpatialFingerprint != null
                        && !climateSpatialFingerprint.isBlank() && fingerprint != null && !fingerprint.isBlank()
                        && operations > 0 && operations <= MAXIMUM_OPERATIONS
                    : cells.isEmpty() && events.isEmpty() && totals.isEmpty()
                        && climateSpatialFingerprint == null && fingerprint == null && operations == 0));
        }
    }
    private static final class BudgetExceeded extends RuntimeException {}
    private static final class Counter {
        final long limit; long used;
        Counter(long limit) { this.limit = limit; }
        void visit() { if (used >= limit) throw new BudgetExceeded(); used++; }
    }

    public static Result evaluate(Plan plan, BooleanSupplier cancelled) {
        try {
            poll(cancelled);
            require(plan != null && cancelled != null && plan.climatePlan() != null && plan.events() != null);
            require(plan.maximumOperations() >= 1 && plan.maximumOperations() <= MAXIMUM_OPERATIONS);
            require(plan.events().size() <= MAXIMUM_EVENTS);
            var baseline = S2SpatialSeasonalSnowIceHistory.evaluate(plan.climatePlan(), cancelled);
            poll(cancelled);
            if (baseline.status() != S2SpatialSeasonalSnowIceHistory.Status.COMPLETE)
                return failure(Status.valueOf(baseline.status().name()));
            int count = baseline.cells().size(), epochs = baseline.totals().size();
            var indices = new HashMap<Endpoint, Integer>();
            var initial = new HashMap<Endpoint, S2SpatialSeasonalSnowIceHistory.Cell>();
            for (var cell : plan.climatePlan().cells())
                initial.put(Endpoint.cell(cell.gridX(), cell.gridZ()), cell);
            var epochIndices = new HashMap<String, Integer>();
            for (int e = 0; e < epochs; e++) epochIndices.put(baseline.totals().get(e).epochId(), e);
            double[] snow = new double[count], ice = new double[count];
            var histories = new ArrayList<List<CellEpoch>>();
            for (int c = 0; c < count; c++) {
                poll(cancelled);
                var cell = baseline.cells().get(c);
                var key = Endpoint.cell(cell.gridX(), cell.gridZ()); indices.put(key, c);
                snow[c] = initial.get(key).initialSnowWaterCubicMetres();
                ice[c] = initial.get(key).initialIceCubicMetres(); histories.add(new ArrayList<>());
            }
            var ids = new HashSet<String>();
            int previousEpoch = -1;
            for (var event : plan.events()) {
                poll(cancelled); require(event != null); text(event.id()); text(event.epochId()); text(event.evidence());
                require(ids.add(event.id()) && event.stage() == Stage.AFTER_SNOWFALL_BEFORE_MELT);
                require(event.kind() != null && epochIndices.containsKey(event.epochId()));
                int e = epochIndices.get(event.epochId()); require(e >= previousEpoch); previousEpoch = e;
                endpoint(event.donor(), indices); endpoint(event.receiver(), indices);
                require(!event.donor().equals(event.receiver())); positive(event.snowWaterCubicMetres());
                boolean from = event.donor().kind() == EndpointKind.CELL;
                boolean to = event.receiver().kind() == EndpointKind.CELL;
                require(switch (event.kind()) {
                    case WIND_RELOCATION, AVALANCHE_RELOCATION, GRAVITATIONAL_RELOCATION -> from && to;
                    case BOUNDARY_INPUT -> !from && to;
                    case BOUNDARY_OUTPUT -> from && !to;
                });
            }
            double ratio = plan.climatePlan().iceDensity() / plan.climatePlan().waterDensity(); positive(ratio);
            var counter = new Counter(plan.maximumOperations());
            var receipts = new ArrayList<EventReceipt>(); var totals = new ArrayList<EpochTotal>();
            int nextEvent = 0;
            for (int e = 0; e < epochs; e++) {
                poll(cancelled);
                String epochId = baseline.totals().get(e).epochId();
                double[] opening = snow.clone(), openingIce = ice.clone();
                double[] in = new double[count], out = new double[count];
                double[] boundaryIn = new double[count], boundaryOut = new double[count];
                for (int c = 0; c < count; c++) {
                    poll(cancelled); counter.visit();
                    snow[c] = add(snow[c], baseline.cells().get(c).history().steps().get(e).snowfallWater());
                }
                while (nextEvent < plan.events().size() && plan.events().get(nextEvent).epochId().equals(epochId)) {
                    poll(cancelled); counter.visit(); var event = plan.events().get(nextEvent++);
                    Integer donor = indices.get(event.donor()), receiver = indices.get(event.receiver());
                    double volume = event.snowWaterCubicMetres();
                    double beforeDonor = donor == null ? 0 : snow[donor];
                    double beforeReceiver = receiver == null ? 0 : snow[receiver];
                    if (donor != null) { require(beforeDonor >= volume); snow[donor] = beforeDonor - volume; }
                    if (receiver != null) snow[receiver] = add(beforeReceiver, volume);
                    if (donor != null && receiver != null) {
                        out[donor] = add(out[donor], volume); in[receiver] = add(in[receiver], volume);
                    } else if (donor == null) boundaryIn[receiver] = add(boundaryIn[receiver], volume);
                    else boundaryOut[donor] = add(boundaryOut[donor], volume);
                    receipts.add(new EventReceipt(event, beforeDonor, donor == null ? 0 : snow[donor],
                            beforeReceiver, receiver == null ? 0 : snow[receiver]));
                }
                double[] total = new double[16];
                for (int c = 0; c < count; c++) {
                    poll(cancelled); counter.visit();
                    var forcing = baseline.cells().get(c).history().steps().get(e);
                    double meltedSnow = Math.min(snow[c], forcing.requestedMeltWater());
                    double iceWater = multiply(ice[c], ratio);
                    double meltedIceWater = Math.min(iceWater, forcing.requestedMeltWater() - meltedSnow);
                    double meltedIce = meltedIceWater == iceWater ? ice[c] : meltedIceWater / ratio;
                    nonnegative(meltedIce); snow[c] -= meltedSnow; ice[c] -= meltedIce;
                    nonnegative(snow[c]); nonnegative(ice[c]);
                    double melt = add(meltedSnow, meltedIceWater), liquid = add(forcing.rainWater(), melt);
                    double before = add(add(opening[c], multiply(openingIce[c], ratio)),
                            add(forcing.precipitationWater(), add(in[c], boundaryIn[c])));
                    double after = add(add(snow[c], multiply(ice[c], ratio)), add(liquid, add(out[c], boundaryOut[c])));
                    double residual = balance(before, after);
                    balance(add(add(opening[c], forcing.snowfallWater()), add(in[c], boundaryIn[c])),
                            add(add(snow[c], meltedSnow), add(out[c], boundaryOut[c])));
                    balance(openingIce[c], add(ice[c], meltedIce));
                    histories.get(c).add(new CellEpoch(epochId, forcing.temperatureCelsius(), opening[c], openingIce[c],
                            forcing.precipitationWater(), forcing.snowfallWater(), forcing.rainWater(),
                            forcing.requestedMeltWater(), in[c], out[c], boundaryIn[c], boundaryOut[c],
                            meltedSnow, meltedIce, melt, liquid, snow[c], ice[c], residual));
                    double[] values = {opening[c], openingIce[c], forcing.precipitationWater(), forcing.snowfallWater(),
                            forcing.rainWater(), in[c], out[c], boundaryIn[c], boundaryOut[c], meltedSnow,
                            meltedIce, melt, liquid, snow[c], ice[c], 0};
                    for (int k = 0; k < values.length; k++) total[k] = add(total[k], values[k]);
                }
                balance(total[5], total[6]);
                balance(add(add(total[0], total[3]), total[7]), add(add(total[13], total[9]), total[8]));
                total[15] = balance(add(add(total[0], multiply(total[1], ratio)), add(total[2], total[7])),
                        add(add(total[13], multiply(total[14], ratio)), add(total[12], total[8])));
                totals.add(new EpochTotal(epochId, total[0], total[1], total[2], total[3], total[4], total[5],
                        total[6], total[7], total[8], total[9], total[10], total[11], total[12], total[13], total[14], total[15]));
            }
            require(nextEvent == plan.events().size());
            var reports = new ArrayList<CellReport>();
            for (int c = 0; c < count; c++) {
                poll(cancelled); var cell = baseline.cells().get(c);
                reports.add(new CellReport(cell.gridX(), cell.gridZ(), cell.centreX(), cell.centreZ(),
                        cell.bedElevationMetres(), cell.areaSquareMetres(), histories.get(c)));
            }
            poll(cancelled);
            String fingerprint = fingerprint(List.of(VERSION, baseline.fingerprint(), plan.maximumOperations(),
                    plan.events(), reports, receipts, totals, counter.used), cancelled);
            poll(cancelled);
            return new Result(Status.COMPLETE, baseline.fingerprint(), reports, receipts, totals, counter.used, fingerprint);
        } catch (BudgetExceeded failure) { return failure(Status.WORK_BUDGET);
        } catch (CancellationException failure) { return failure(Status.CANCELLED);
        } catch (IllegalArgumentException | NullPointerException failure) { return failure(Status.REJECTED); }
    }

    private static void endpoint(Endpoint endpoint, HashMap<Endpoint, Integer> indices) {
        require(endpoint != null && endpoint.kind() != null);
        require(endpoint.kind() == EndpointKind.CELL ? indices.containsKey(endpoint)
                : endpoint.gridX() == 0 && endpoint.gridZ() == 0);
    }
    private static String fingerprint(Object value, BooleanSupplier cancelled) {
        try {
            var bytes = new ByteArrayOutputStream(); var out = new DataOutputStream(bytes);
            write(out, value, cancelled); out.flush();
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes.toByteArray()));
        } catch (IOException | ReflectiveOperationException | NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
    private static void write(DataOutputStream out, Object value, BooleanSupplier cancelled)
            throws IOException, ReflectiveOperationException {
        poll(cancelled);
        if (value instanceof List<?> list) {
            out.writeInt(list.size()); for (var item : list) write(out, item, cancelled);
        } else if (value instanceof Record record) {
            for (RecordComponent component : record.getClass().getRecordComponents())
                write(out, component.getAccessor().invoke(record), cancelled);
        } else if (value instanceof Double number) out.writeDouble(number);
        else if (value instanceof Integer number) out.writeInt(number);
        else if (value instanceof Long number) out.writeLong(number);
        else if (value instanceof String || value instanceof Enum<?>) {
            byte[] bytes = (value instanceof Enum<?> kind ? kind.name() : (String) value).getBytes(StandardCharsets.UTF_8);
            out.writeInt(bytes.length); out.write(bytes);
        } else throw new IllegalArgumentException("Unsupported fingerprint field");
    }
    private static double balance(double before, double after) {
        nonnegative(before); nonnegative(after); double residual = before - after;
        double scale = Math.max(before, after);
        require(residual == 0 || Math.abs(residual) <= 8 * Math.ulp(scale)
                || (scale > 0 && Math.abs(residual) / scale <= 1e-10));
        return residual;
    }
    private static double add(double a, double b) { nonnegative(a); nonnegative(b); double x = a + b; nonnegative(x); return x; }
    private static double multiply(double a, double b) { nonnegative(a); nonnegative(b); double x = a * b; nonnegative(x); return x; }
    private static void positive(double x) { require(Double.isFinite(x) && x > 0); }
    private static void nonnegative(double x) { require(Double.isFinite(x) && x >= 0); }
    private static void text(String x) { require(x != null && !x.isBlank()); }
    private static void require(boolean x) { if (!x) throw new IllegalArgumentException("Invalid spatial snow source contract"); }
    private static void poll(BooleanSupplier cancelled) {
        if (Thread.currentThread().isInterrupted() || (cancelled != null && cancelled.getAsBoolean())) throw new CancellationException();
    }
    private static Result failure(Status status) { return new Result(status, null, List.of(), List.of(), List.of(), 0, null); }
}
