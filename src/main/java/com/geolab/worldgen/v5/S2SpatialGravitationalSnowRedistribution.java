package com.geolab.worldgen.v5;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

/**
 * Surface-slope capacity redistribution on an uncalibrated alpine prototype.
 * This is an interval-scale accounting rule, not avalanche dynamics or warning.
 */
public final class S2SpatialGravitationalSnowRedistribution {
    private S2SpatialGravitationalSnowRedistribution() {}
    public static final String VERSION = "s2-spatial-gravitational-snow-redistribution-v1";
    private static final String PROVENANCE_VERSION = VERSION + "/transported-snow-provenance-v1";
    public static final long MAXIMUM_OPERATIONS = 1_048_576;
    public enum Status { COMPLETE, REJECTED, WORK_BUDGET, CANCELLED }

    public record Plan(S2SpatialSeasonalSnowIceHistory.Plan climatePlan,
            double minimumTriggerSlopeDegrees, double holdingWaterDepthAtTriggerMetres,
            double minimumHoldingWaterDepthMetres, double holdingDepthDecayPerDegree,
            long maximumOperations) {}
    public record CellGeometry(int gridX, int gridZ, double centreX, double centreZ,
            double bedElevationMetres, double steepestDownSlopeDegrees,
            double holdingWaterDepthMetres, double capacitySnowWaterCubicMetres) {}
    public record Result(Status status, List<CellGeometry> cells,
            List<S2SpatialSnowSourceHistory.Event> generatedEvents,
            List<S2SpatialSnowSourceHistory.EventReceipt> eventReceipts,
            S2SpatialSnowSourceHistory.Result snowSourceHistory,
            long operations, String fingerprint) {
        public Result {
            cells = List.copyOf(cells); generatedEvents = List.copyOf(generatedEvents);
            eventReceipts = List.copyOf(eventReceipts);
            require(status != null && (status == Status.COMPLETE
                    ? !cells.isEmpty() && snowSourceHistory != null
                        && generatedEvents.equals(snowSourceHistory.events().stream()
                                .map(S2SpatialSnowSourceHistory.EventReceipt::event).toList())
                        && eventReceipts.equals(snowSourceHistory.events())
                        && operations > 0 && operations <= MAXIMUM_OPERATIONS
                        && fingerprint != null && !fingerprint.isBlank()
                    : cells.isEmpty() && generatedEvents.isEmpty() && eventReceipts.isEmpty()
                        && snowSourceHistory == null && operations == 0 && fingerprint == null));
        }
    }
    public record ProvenanceResult(Status status, Result redistribution,
            S2TransportedSnowLayerHistory.Result provenance, String fingerprint) {
        public ProvenanceResult {
            require(status != null && (status == Status.COMPLETE
                    ? redistribution != null && redistribution.status() == Status.COMPLETE
                        && provenance != null
                        && provenance.status() == S2TransportedSnowLayerHistory.Status.COMPLETE
                        && provenance.sourceHistory().equals(redistribution.snowSourceHistory())
                        && fingerprint != null && !fingerprint.isBlank()
                    : redistribution == null && provenance == null && fingerprint == null));
        }
    }

    /** Continuous final-surface elevation sampler for analysis; coordinates and elevations are metres. */
    @FunctionalInterface public interface SurfaceSampler { double elevation(double x, double z); }
    @FunctionalInterface interface BedSampler { double elevation(double x, double z); }
    private record Key(int x, int z) {}
    private record Route(Key receiver, double weight) {}
    private record BedSample(int gridX, int gridZ, double elevationMetres) {}
    private record Geometry(Key key, double x, double z, double bed, double slope,
                            double holdingDepth, double capacity, List<Route> routes) {}
    private static final class WorkBudget extends RuntimeException {}
    private static final class Work {
        final long maximum; long used;
        Work(long maximum) { this.maximum = maximum; }
        void step() { if (used >= maximum) throw new WorkBudget(); used++; }
    }

    public static Result evaluate(Plan plan, BooleanSupplier cancelled) {
        if (plan == null || plan.climatePlan() == null) return failure(Status.REJECTED);
        var relief = new S2InheritedRelief(plan.climatePlan().seed());
        return evaluate(plan, relief::supportElevation, S2InheritedRelief.VERSION, cancelled);
    }

    /**
     * Evaluates redistribution against a caller-supplied continuous final surface.
     * The stable surface identity is included in the result fingerprint.
     */
    public static Result evaluateOnSurface(Plan plan, SurfaceSampler surface,
            String surfaceIdentity, BooleanSupplier cancelled) {
        BedSampler bed = surface == null ? null : surface::elevation;
        return evaluate(plan, bed, surfaceIdentity, cancelled);
    }

    public static ProvenanceResult evaluateWithProvenance(Plan plan,
            long maximumProvenanceOperations, BooleanSupplier cancelled) {
        try {
            poll(cancelled);
            require(cancelled != null);
            require(maximumProvenanceOperations >= 1
                    && maximumProvenanceOperations
                        <= S2TransportedSnowLayerHistory.MAXIMUM_PROVENANCE_OPERATIONS);
            Result redistribution = evaluate(plan, cancelled);
            poll(cancelled);
            if (redistribution.status() != Status.COMPLETE)
                return provenanceFailure(redistribution.status());
            var sourcePlan = new S2SpatialSnowSourceHistory.Plan(plan.climatePlan(),
                    redistribution.generatedEvents(), redistribution.snowSourceHistory().operations());
            var provenance = S2TransportedSnowLayerHistory.evaluate(
                    new S2TransportedSnowLayerHistory.Plan(sourcePlan, maximumProvenanceOperations), cancelled);
            poll(cancelled);
            if (provenance.status() != S2TransportedSnowLayerHistory.Status.COMPLETE)
                return provenanceFailure(Status.valueOf(provenance.status().name()));
            require(provenance.sourceHistory().equals(redistribution.snowSourceHistory()));
            String fingerprint = provenanceFingerprint(redistribution, provenance);
            poll(cancelled);
            return new ProvenanceResult(Status.COMPLETE, redistribution, provenance, fingerprint);
        } catch (CancellationException failure) { return provenanceFailure(Status.CANCELLED);
        } catch (IllegalArgumentException | NullPointerException failure) {
            return provenanceFailure(Status.REJECTED);
        }
    }

    /** Shared evaluator for inherited relief, explicit surfaces and package-local tests. */
    static Result evaluate(Plan plan, BedSampler bed, String bedIdentity, BooleanSupplier cancelled) {
        try {
            poll(cancelled);
            require(plan != null && plan.climatePlan() != null && bed != null && cancelled != null);
            text(bedIdentity);
            finite(plan.minimumTriggerSlopeDegrees());
            require(plan.minimumTriggerSlopeDegrees() >= 0 && plan.minimumTriggerSlopeDegrees() < 90);
            positive(plan.holdingWaterDepthAtTriggerMetres());
            positive(plan.minimumHoldingWaterDepthMetres());
            require(plan.holdingWaterDepthAtTriggerMetres() >= plan.minimumHoldingWaterDepthMetres());
            positive(plan.holdingDepthDecayPerDegree());
            require(plan.maximumOperations() >= 1 && plan.maximumOperations() <= MAXIMUM_OPERATIONS);

            var climate = S2SpatialSeasonalSnowIceHistory.evaluate(plan.climatePlan(), cancelled);
            poll(cancelled);
            if (climate.status() != S2SpatialSeasonalSnowIceHistory.Status.COMPLETE)
                return failure(Status.valueOf(climate.status().name()));
            var supports = new HashMap<Key, S2SpatialSeasonalSnowIceHistory.CellReport>();
            int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, minZ = Integer.MAX_VALUE, maxZ = Integer.MIN_VALUE;
            for (var cell : climate.cells()) {
                var key = new Key(cell.gridX(), cell.gridZ()); supports.put(key, cell);
                minX = Math.min(minX, key.x()); maxX = Math.max(maxX, key.x());
                minZ = Math.min(minZ, key.z()); maxZ = Math.max(maxZ, key.z());
            }
            long width = (long) maxX - minX + 1, height = (long) maxZ - minZ + 1;
            require(width >= 3 && height >= 3 && width * height == supports.size() && supports.size() <= 256);
            double size = plan.climatePlan().cellSizeMetres(), area = size * size; positive(size); positive(area);
            var work = new Work(plan.maximumOperations());
            var geometries = new ArrayList<Geometry>();
            var samples = new HashMap<Key, Double>();
            int[] offsets = {-1, 0, 1};
            for (var cell : climate.cells()) {
                poll(cancelled); work.step();
                Key key = new Key(cell.gridX(), cell.gridZ());
                double x = cell.centreX(), z = cell.centreZ();
                double centre = sample(samples, bed, key, size, work);
                var routes = new ArrayList<Route>(); double steepest = 0;
                for (int dz : offsets) for (int dx : offsets) if (dx != 0 || dz != 0) {
                    poll(cancelled);
                    Key neighbourKey = new Key(key.x() + dx, key.z() + dz);
                    double neighbour = sample(samples, bed, neighbourKey, size, work);
                    double drop = centre - neighbour;
                    if (drop > 0) {
                        double distance = size * StrictMath.hypot(dx, dz);
                        double gradient = drop / distance;
                        routes.add(new Route(neighbourKey, gradient));
                        steepest = Math.max(steepest, StrictMath.toDegrees(StrictMath.atan2(drop, distance)));
                    }
                }
                double holding = plan.holdingWaterDepthAtTriggerMetres();
                if (steepest > plan.minimumTriggerSlopeDegrees()) {
                    holding = plan.minimumHoldingWaterDepthMetres()
                            + (plan.holdingWaterDepthAtTriggerMetres() - plan.minimumHoldingWaterDepthMetres())
                            * StrictMath.exp(-plan.holdingDepthDecayPerDegree()
                                    * (steepest - plan.minimumTriggerSlopeDegrees()));
                }
                positive(holding); double capacity = holding * area; positive(capacity);
                routes.sort(Comparator.comparingInt((Route r) -> r.receiver().z())
                        .thenComparingInt(r -> r.receiver().x()));
                geometries.add(new Geometry(key, x, z, centre, steepest, holding, capacity, List.copyOf(routes)));
            }
            geometries.sort(Comparator.comparingDouble(Geometry::bed).reversed()
                    .thenComparingInt(g -> g.key().z()).thenComparingInt(g -> g.key().x()));

            var stock = new HashMap<Key, Double>(); var ice = new HashMap<Key, Double>();
            var expectedSnow = new HashMap<Key, List<Double>>();
            var expectedIce = new HashMap<Key, List<Double>>();
            var original = new HashMap<Key, S2SpatialSeasonalSnowIceHistory.Cell>();
            for (var cell : plan.climatePlan().cells()) {
                var key = new Key(cell.gridX(), cell.gridZ()); original.put(key, cell);
                stock.put(key, cell.initialSnowWaterCubicMetres()); ice.put(key, cell.initialIceCubicMetres());
                expectedSnow.put(key, new ArrayList<>()); expectedIce.put(key, new ArrayList<>());
            }
            var forcing = new HashMap<Key, S2SpatialSeasonalSnowIceHistory.CellReport>();
            for (var cell : climate.cells()) forcing.put(new Key(cell.gridX(), cell.gridZ()), cell);
            var events = new ArrayList<S2SpatialSnowSourceHistory.Event>();
            double ratio = plan.climatePlan().iceDensity() / plan.climatePlan().waterDensity(); positive(ratio);
            int sequence = 0;
            for (int epoch = 0; epoch < climate.totals().size(); epoch++) {
                poll(cancelled);
                String epochId = climate.totals().get(epoch).epochId();
                for (var geometry : geometries) {
                    poll(cancelled); work.step(); Key key = geometry.key();
                    stock.put(key, add(stock.get(key), forcing.get(key).history().steps().get(epoch).snowfallWater()));
                }
                for (var geometry : geometries) {
                    poll(cancelled); work.step(); Key donor = geometry.key();
                    if (geometry.slope() <= plan.minimumTriggerSlopeDegrees() || geometry.routes().isEmpty()) continue;
                    double excess = stock.get(donor) - geometry.capacity();
                    if (!(excess > 0)) continue;
                    double weight = geometry.routes().stream().mapToDouble(Route::weight).sum(); positive(weight);
                    double sent = 0;
                    for (int r = 0; r < geometry.routes().size(); r++) {
                        poll(cancelled); work.step(); Route route = geometry.routes().get(r);
                        double volume = r + 1 == geometry.routes().size() ? excess - sent : excess * route.weight() / weight;
                        positive(volume); sent = add(sent, volume);
                        var from = S2SpatialSnowSourceHistory.Endpoint.cell(donor.x(), donor.z());
                        boolean inside = supports.containsKey(route.receiver());
                        var to = inside ? S2SpatialSnowSourceHistory.Endpoint.cell(route.receiver().x(), route.receiver().z())
                                : S2SpatialSnowSourceHistory.Endpoint.boundary();
                        var kind = inside ? S2SpatialSnowSourceHistory.Kind.GRAVITATIONAL_RELOCATION
                                : S2SpatialSnowSourceHistory.Kind.BOUNDARY_OUTPUT;
                        events.add(new S2SpatialSnowSourceHistory.Event("gravity:" + epoch + ":" + sequence++, epochId,
                                S2SpatialSnowSourceHistory.Stage.AFTER_SNOWFALL_BEFORE_MELT, kind, from, to, volume,
                                "explicit uncalibrated bedrock-slope capacity scenario"));
                        stock.put(donor, stock.get(donor) - volume);
                        if (inside) stock.put(route.receiver(), add(stock.get(route.receiver()), volume));
                    }
                    atMost(stock.get(donor), geometry.capacity());
                }
                for (var geometry : geometries) {
                    poll(cancelled); work.step(); Key key = geometry.key();
                    double request = forcing.get(key).history().steps().get(epoch).requestedMeltWater();
                    double meltedSnow = Math.min(stock.get(key), request);
                    stock.put(key, stock.get(key) - meltedSnow);
                    double iceWater = ice.get(key) * ratio;
                    double meltedIceWater = Math.min(iceWater, request - meltedSnow);
                    ice.put(key, ice.get(key) - (meltedIceWater == iceWater ? ice.get(key) : meltedIceWater / ratio));
                    nonnegative(stock.get(key)); nonnegative(ice.get(key));
                    expectedSnow.get(key).add(stock.get(key)); expectedIce.get(key).add(ice.get(key));
                }
            }
            long sourceRequired = 2L * supports.size() * climate.totals().size() + events.size();
            require(sourceRequired >= 1 && sourceRequired <= S2SpatialSnowSourceHistory.MAXIMUM_OPERATIONS);
            if (sourceRequired > plan.maximumOperations() - work.used) throw new WorkBudget();
            var source = S2SpatialSnowSourceHistory.evaluate(
                    new S2SpatialSnowSourceHistory.Plan(plan.climatePlan(), events, sourceRequired), cancelled);
            poll(cancelled);
            if (source.status() != S2SpatialSnowSourceHistory.Status.COMPLETE) {
                return failure(Status.valueOf(source.status().name()));
            }
            require(source.operations() == sourceRequired);
            for (var report : source.cells()) {
                Key key = new Key(report.gridX(), report.gridZ());
                require(report.epochs().size() == expectedSnow.get(key).size());
                for (int epoch = 0; epoch < report.epochs().size(); epoch++) {
                    var actual = report.epochs().get(epoch);
                    close(actual.finalSnowWater(), expectedSnow.get(key).get(epoch));
                    close(actual.finalIce(), expectedIce.get(key).get(epoch));
                }
            }
            long operations = work.used + source.operations();
            require(operations <= plan.maximumOperations());
            var publicGeometry = geometries.stream().sorted(Comparator.comparingInt((Geometry g) -> g.key().z())
                    .thenComparingInt(g -> g.key().x())).map(g -> new CellGeometry(g.key().x(), g.key().z(),
                            g.x(), g.z(), g.bed(), g.slope(), g.holdingDepth(), g.capacity())).toList();
            var bedSamples = samples.entrySet().stream()
                    .sorted(Comparator.comparingInt((java.util.Map.Entry<Key, Double> e) -> e.getKey().z())
                            .thenComparingInt(e -> e.getKey().x()))
                    .map(e -> new BedSample(e.getKey().x(), e.getKey().z(), e.getValue())).toList();
            String fingerprint = fingerprint(plan, bedIdentity, bedSamples, publicGeometry, events, source, operations, cancelled);
            return new Result(Status.COMPLETE, publicGeometry, events, source.events(), source, operations, fingerprint);
        } catch (WorkBudget failure) { return failure(Status.WORK_BUDGET);
        } catch (CancellationException failure) { return failure(Status.CANCELLED);
        } catch (IllegalArgumentException | NullPointerException failure) { return failure(Status.REJECTED); }
    }

    private static String fingerprint(Plan p, String bedIdentity, List<BedSample> bedSamples, List<CellGeometry> cells,
            List<S2SpatialSnowSourceHistory.Event> events, S2SpatialSnowSourceHistory.Result source,
            long operations, BooleanSupplier cancelled) {
        try {
            var bytes = new ByteArrayOutputStream(); var out = new DataOutputStream(bytes);
            string(out, VERSION); string(out, bedIdentity); string(out, source.climateSpatialFingerprint());
            out.writeDouble(p.minimumTriggerSlopeDegrees()); out.writeDouble(p.holdingWaterDepthAtTriggerMetres());
            out.writeDouble(p.minimumHoldingWaterDepthMetres()); out.writeDouble(p.holdingDepthDecayPerDegree());
            out.writeLong(p.maximumOperations()); out.writeLong(operations); out.writeInt(bedSamples.size());
            for (var sample : bedSamples) { poll(cancelled); out.writeInt(sample.gridX()); out.writeInt(sample.gridZ());
                out.writeDouble(sample.elevationMetres()); }
            out.writeInt(cells.size());
            for (var c : cells) { poll(cancelled); out.writeInt(c.gridX()); out.writeInt(c.gridZ());
                out.writeDouble(c.centreX()); out.writeDouble(c.centreZ()); out.writeDouble(c.bedElevationMetres());
                out.writeDouble(c.steepestDownSlopeDegrees()); out.writeDouble(c.holdingWaterDepthMetres());
                out.writeDouble(c.capacitySnowWaterCubicMetres()); }
            out.writeInt(events.size());
            for (var e : events) { poll(cancelled); string(out, e.id()); string(out, e.epochId()); string(out, e.kind().name());
                out.writeInt(e.donor().gridX()); out.writeInt(e.donor().gridZ()); string(out, e.receiver().kind().name());
                out.writeInt(e.receiver().gridX()); out.writeInt(e.receiver().gridZ()); out.writeDouble(e.snowWaterCubicMetres());
                string(out, e.evidence()); }
            string(out, source.fingerprint()); out.flush();
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes.toByteArray()));
        } catch (IOException | NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }
    private static String provenanceFingerprint(Result redistribution,
            S2TransportedSnowLayerHistory.Result provenance) {
        try {
            var bytes = new ByteArrayOutputStream(); var out = new DataOutputStream(bytes);
            string(out, PROVENANCE_VERSION); string(out, redistribution.fingerprint());
            string(out, provenance.fingerprint()); out.flush();
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes.toByteArray()));
        } catch (IOException | NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }
    private static double sample(HashMap<Key, Double> samples, BedSampler sampler, Key key, double size, Work work) {
        Double cached = samples.get(key); if (cached != null) return cached;
        work.step(); double x = (key.x() + .5) * size, z = (key.z() + .5) * size;
        require(Double.isFinite(x) && Double.isFinite(z) && Math.abs(x) <= 30_001_024 && Math.abs(z) <= 30_001_024);
        double value = sampler.elevation(x, z); finite(value); samples.put(key, value); return value;
    }
    private static void string(DataOutputStream out, String value) throws IOException {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8); out.writeInt(bytes.length); out.write(bytes);
    }
    private static double add(double a, double b) { nonnegative(a); nonnegative(b); double value = a + b; nonnegative(value); return value; }
    private static void close(double a, double b) { finite(a); finite(b); double scale = Math.max(Math.abs(a), Math.abs(b));
        require(a == b || Math.abs(a - b) <= 8 * Math.ulp(scale) || (scale > 0 && Math.abs(a - b) / scale <= 1e-10)); }
    private static void atMost(double actual, double limit) {
        finite(actual); finite(limit); double scale = Math.max(Math.abs(actual), Math.abs(limit));
        require(actual <= limit || Math.abs(actual - limit) <= 8 * Math.ulp(scale)
                || (scale > 0 && Math.abs(actual - limit) / scale <= 2e-9));
    }
    private static void positive(double x) { require(Double.isFinite(x) && x > 0); }
    private static void nonnegative(double x) { require(Double.isFinite(x) && x >= 0); }
    private static void finite(double x) { require(Double.isFinite(x)); }
    private static void text(String x) { require(x != null && !x.isBlank()); }
    private static void require(boolean x) { if (!x) throw new IllegalArgumentException("Invalid gravitational snow redistribution contract"); }
    private static void poll(BooleanSupplier cancelled) {
        if (Thread.currentThread().isInterrupted() || (cancelled != null && cancelled.getAsBoolean())) throw new CancellationException();
    }
    private static Result failure(Status status) { return new Result(status, List.of(), List.of(), List.of(), null, 0, null); }
    private static ProvenanceResult provenanceFailure(Status status) {
        return new ProvenanceResult(status, null, null, null);
    }
}
