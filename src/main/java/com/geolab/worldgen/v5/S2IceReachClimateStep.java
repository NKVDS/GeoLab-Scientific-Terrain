package com.geolab.worldgen.v5;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

/** One explicitly ordered climate-source then ice-transport step on a constant-section reach.
 * Each caller-declared planimetric precipitation support is distinct from the ice cross section.
 * Climate is evaluated at the pre-step ice surface (or bare bed if dry); transport then acts
 * on the full post-climate inventory for the same duration. This first-order split is not a
 * simultaneous climate/dynamics solution and is not calibrated alpine glacier evolution. */
public final class S2IceReachClimateStep {
    public static final String VERSION = "s2-ice-reach-climate-step-v1";
    public static final double SECONDS_PER_YEAR = 365.25 * 86400;
    private static final double RELATIVE_TOLERANCE = 1e-10;
    private S2IceReachClimateStep() {}

    public enum Status { COMPLETE, REJECTED, UNSUPPORTED_RANGE, WORK_BUDGET,
                         SWEEP_BUDGET, FRACTIONAL_TRANSFER_LIMIT, CANCELLED }

    /** Surface height is derived from pre-step storage; all climate quantities remain explicit. */
    public record Climate(String cellId, String supportId, String supportEvidence,
            double precipitationAreaSquareMetres, String initialIceEvidence,
            String epochId, double durationYears, double referenceTemperatureCelsius,
            double referenceElevationMetres, double lapseCelsiusPerMetre,
            double precipitationWaterMetresPerYear, double allSnowCelsius, double allRainCelsius,
            double meltThresholdCelsius, double meltWaterMetresPerKelvinYear, String climateEvidence) {}

    public record Plan(S2IceReachTransport.Plan transport, List<Climate> climates,
                       double waterDensity, long maximumClimateCellVisits) {
        public Plan { if (climates != null) climates = List.copyOf(climates); }
    }
    public record ReachReport(String cellId, String supportId, String supportEvidence,
            double precipitationAreaSquareMetres,
            double preStepSurfaceMetres, S2SurfaceIceHistory.Result climateHistory,
            double postClimateIceCubicMetres, S2IceReachTransport.CellState finalState) {}
    public record Result(Status status, List<ReachReport> reaches,
            S2IceReachTransport.Result transport, double initialIce, double climateAccumulation,
            double climateMelt, double postClimateIce, double finalIce,
            double precipitationWater, double rainWater, double meltWater, String fingerprint) {
        public Result {
            reaches = List.copyOf(reaches);
            if (status == null || (status == Status.COMPLETE
                    ? transport == null || transport.status() != S2IceReachTransport.Status.COMPLETE
                        || reaches.isEmpty() || fingerprint == null
                    : transport != null || !reaches.isEmpty() || initialIce != 0 || climateAccumulation != 0
                        || climateMelt != 0 || postClimateIce != 0 || finalIce != 0
                        || precipitationWater != 0 || rainWater != 0 || meltWater != 0 || fingerprint != null))
                throw new IllegalArgumentException("Atomic coupled result required");
        }
    }
    private static final class Halt extends RuntimeException {
        final Status status;
        Halt(Status status) { this.status = status; }
    }

    public static Result advance(Plan plan, BooleanSupplier cancelled) {
        try {
            require(cancelled != null); poll(cancelled); validate(plan);
            var transportPlan = plan.transport();
            var byId = new HashMap<String, Climate>();
            for (var climate : plan.climates()) {
                poll(cancelled);
                require(climate != null && text(climate.cellId()) && byId.put(climate.cellId(), climate) == null);
            }
            require(byId.size() == transportPlan.cells().size());
            double years = plan.climates().get(0).durationYears();
            double seconds = years * SECONDS_PER_YEAR;
            finite(seconds); positive(seconds);
            require(seconds == transportPlan.durationSeconds());

            var relief = new ArrayList<Double>();
            for (int i = 0; i < transportPlan.bedMetres().size(); i++) {
                poll(cancelled); relief.add(transportPlan.bedMetres().get(i));
            }
            double bed = relief.get(transportPlan.axisIndex());
            var climateSteps = new ArrayList<S2SurfaceIceHistory.Result>();
            var postClimateStocks = new ArrayList<S2IceReachTransport.Cell>();
            double initialTotal = 0, accumulationTotal = 0, meltTotal = 0;
            double precipitationTotal = 0, rainTotal = 0, meltWaterTotal = 0;
            for (int i = 0; i < transportPlan.cells().size(); i++) {
                poll(cancelled);
                var reach = transportPlan.cells().get(i);
                var climate = byId.get(reach.id());
                require(climate != null);
                var before = storage(transportPlan, i, reach.iceCubicMetres(), cancelled);
                double surface = before == null ? bed : before.surfaceMetres();
                var epoch = new S2SurfaceIceHistory.Epoch(climate.epochId(), climate.durationYears(),
                        surface, climate.referenceTemperatureCelsius(), climate.referenceElevationMetres(),
                        climate.lapseCelsiusPerMetre(), climate.precipitationWaterMetresPerYear(),
                        climate.allSnowCelsius(), climate.allRainCelsius(), climate.meltThresholdCelsius(),
                        climate.meltWaterMetresPerKelvinYear(), climate.climateEvidence());
                var site = new S2SurfaceIceHistory.Site(transportPlan.sourceIdentity(),
                        climate.supportId() + "/cell=" + reach.id(), climate.precipitationAreaSquareMetres(),
                        reach.iceCubicMetres(), climate.initialIceEvidence() + "; support=" + climate.supportEvidence());
                var history = S2SurfaceIceHistory.evaluate(new S2SurfaceIceHistory.Plan(site,
                        transportPlan.iceDensity(), plan.waterDensity(), List.of(epoch), 1), cancelled);
                if (history.status() != S2SurfaceIceHistory.Status.COMPLETE)
                    throw new Halt(switch (history.status()) {
                        case CANCELLED -> Status.CANCELLED;
                        case WORK_BUDGET -> Status.WORK_BUDGET;
                        case REJECTED -> Status.REJECTED;
                        case COMPLETE -> throw new AssertionError();
                    });
                var step = history.steps().get(0);
                double finalStock = step.finalIce();
                storage(transportPlan, i, finalStock, cancelled);
                postClimateStocks.add(new S2IceReachTransport.Cell(reach.id(), reach.lengthMetres(), finalStock));
                climateSteps.add(history);
                initialTotal = sum(initialTotal, step.initialIce());
                accumulationTotal = sum(accumulationTotal, step.accumulatedIce());
                meltTotal = sum(meltTotal, step.meltedIce());
                precipitationTotal = sum(precipitationTotal, step.precipitationWater());
                rainTotal = sum(rainTotal, step.rainWater());
                meltWaterTotal = sum(meltWaterTotal, step.meltWater());
            }
            require(close(initialTotal + accumulationTotal - meltTotal, postClimateStocks.stream()
                    .mapToDouble(S2IceReachTransport.Cell::iceCubicMetres).sum()));
            var coupledTransport = new S2IceReachTransport.Plan(transportPlan.sourceIdentity(),
                    transportPlan.supportId(), transportPlan.lateralMetres(), transportPlan.bedMetres(),
                    transportPlan.axisIndex(), postClimateStocks, transportPlan.durationSeconds(),
                    transportPlan.iceDensity(), transportPlan.gravity(), transportPlan.glenA(),
                    transportPlan.beta(), transportPlan.lockSideWalls(), transportPlan.verticalLayers(),
                    transportPlan.maximumSweeps(), transportPlan.maximumElementVisits(),
                    transportPlan.forceTolerance(), transportPlan.closedBoundaryEvidence());
            var moved = S2IceReachTransport.advance(coupledTransport, cancelled);
            if (moved.status() != S2IceReachTransport.Status.COMPLETE)
                throw new Halt(Status.valueOf(moved.status().name()));
            require(close(moved.initialTotal(), initialTotal + accumulationTotal - meltTotal));
            require(close(moved.finalTotal(), moved.initialTotal()));
            require(close(precipitationTotal, rainTotal + climateSteps.stream()
                    .mapToDouble(r -> r.steps().get(0).snowWater()).sum()));
            require(close(meltWaterTotal * plan.waterDensity(), meltTotal * transportPlan.iceDensity()));

            var byState = new HashMap<String, S2IceReachTransport.CellState>();
            for (var state : moved.cells()) { poll(cancelled); byState.put(state.id(), state); }
            var reports = new ArrayList<ReachReport>();
            for (int i = 0; i < transportPlan.cells().size(); i++) {
                poll(cancelled);
                var cell = transportPlan.cells().get(i); var climate = byId.get(cell.id());
                var step = climateSteps.get(i).steps().get(0);
                var before = storage(transportPlan, i, cell.iceCubicMetres(), cancelled);
                reports.add(new ReachReport(cell.id(), climate.supportId(), climate.supportEvidence(),
                        climate.precipitationAreaSquareMetres(),
                        before == null ? bed : before.surfaceMetres(), climateSteps.get(i), step.finalIce(),
                        byState.get(cell.id())));
            }
            String fingerprint = fingerprint(plan, reports, moved, cancelled);
            poll(cancelled);
            return new Result(Status.COMPLETE, reports, moved, initialTotal, accumulationTotal, meltTotal,
                    moved.initialTotal(), moved.finalTotal(), precipitationTotal, rainTotal, meltWaterTotal, fingerprint);
        } catch (Halt halt) { return failure(halt.status); }
        catch (CancellationException cancelledFailure) { return failure(Status.CANCELLED); }
        catch (IllegalArgumentException | NullPointerException invalid) { return failure(Status.REJECTED); }
    }

    private static void validate(Plan p) {
        require(p != null && p.transport() != null && p.climates() != null
                && p.climates().size() == p.transport().cells().size()
                && p.maximumClimateCellVisits() >= 1 && p.maximumClimateCellVisits() <= 32);
        if (p.climates().size() > p.maximumClimateCellVisits()) throw new Halt(Status.WORK_BUDGET);
        var t = p.transport();
        require(text(t.sourceIdentity()) && text(t.supportId()) && text(t.closedBoundaryEvidence())
                && t.cells().size() >= 2 && t.cells().size() <= 32
                && t.bedMetres().size() >= 3 && t.bedMetres().size() <= 255
                && t.lateralMetres().size() == t.bedMetres().size()
                && t.axisIndex() > 0 && t.axisIndex() < t.bedMetres().size() - 1);
        for (int i = 0; i < t.bedMetres().size(); i++) {
            finite(t.bedMetres().get(i)); finite(t.lateralMetres().get(i));
            if (i > 0) positive(t.lateralMetres().get(i) - t.lateralMetres().get(i - 1));
        }
        finite(t.bedMetres().get(t.axisIndex()));
        positive(t.iceDensity()); positive(t.durationSeconds()); positive(t.gravity()); positive(t.glenA());
        require(t.lockSideWalls() || t.beta() > 0);
        positive(p.waterDensity()); require(p.waterDensity() >= p.transport().iceDensity());
        double duration = Double.NaN;
        var supportIds = new HashSet<String>();
        for (var c : p.climates()) {
            require(c != null && text(c.cellId()) && text(c.supportId()) && text(c.supportEvidence())
                    && text(c.initialIceEvidence()) && text(c.epochId()) && text(c.climateEvidence()));
            positive(c.precipitationAreaSquareMetres()); positive(c.durationYears());
            finite(c.referenceTemperatureCelsius()); finite(c.referenceElevationMetres());
            finite(c.lapseCelsiusPerMetre()); nonnegative(c.precipitationWaterMetresPerYear());
            finite(c.allSnowCelsius()); finite(c.allRainCelsius()); finite(c.meltThresholdCelsius());
            nonnegative(c.meltWaterMetresPerKelvinYear()); require(c.allSnowCelsius() < c.allRainCelsius());
            require(supportIds.add(c.supportId()));
            if (Double.isNaN(duration)) duration = c.durationYears();
            else require(c.durationYears() == duration && c.epochId().equals(p.climates().get(0).epochId()));
        }
        require(Double.isFinite(duration));
    }

    private static S2IceSectionStorage.Geometry storage(S2IceReachTransport.Plan p, int i,
                                                        double volume, BooleanSupplier cancelled) {
        var cell = p.cells().get(i);
        var result = S2IceSectionStorage.solve(new S2IceSectionStorage.Input(p.sourceIdentity(),
                p.supportId() + "/cell=" + i + "/id=" + cell.id(), p.lateralMetres(), p.bedMetres(),
                p.axisIndex(), cell.lengthMetres(), volume, p.closedBoundaryEvidence()), 128, cancelled);
        return switch (result.status()) {
            case COMPLETE -> result.geometry();
            case EMPTY -> null;
            case CANCELLED -> throw new Halt(Status.CANCELLED);
            case REJECTED -> throw new Halt(Status.REJECTED);
            case UNSUPPORTED_RANGE, ITERATION_BUDGET -> throw new Halt(Status.UNSUPPORTED_RANGE);
        };
    }

    private static String fingerprint(Plan plan, List<ReachReport> reports,
                                      S2IceReachTransport.Result transport, BooleanSupplier cancelled) {
        var hash = digest(); string(hash, VERSION); string(hash, transport.fingerprint());
        number(hash, plan.waterDensity());
        for (var report : reports) {
            poll(cancelled); string(hash, report.cellId()); string(hash, report.supportId());
            string(hash, report.supportEvidence());
            number(hash, report.precipitationAreaSquareMetres()); number(hash, report.preStepSurfaceMetres());
            string(hash, report.climateHistory().fingerprint()); number(hash, report.postClimateIceCubicMetres());
        }
        poll(cancelled);
        return HexFormat.of().formatHex(hash.digest());
    }
    private static void string(MessageDigest hash, String value) {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        hash.update(ByteBuffer.allocate(4).putInt(bytes.length).array()); hash.update(bytes);
    }
    private static void number(MessageDigest hash, double value) {
        hash.update(ByteBuffer.allocate(8).putDouble(value).array());
    }
    private static MessageDigest digest() {
        try { return MessageDigest.getInstance("SHA-256"); }
        catch (NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }
    private static Result failure(Status status) {
        return new Result(status, List.of(), null, 0, 0, 0, 0, 0, 0, 0, 0, null);
    }
    private static double sum(double a, double b) { double result = a + b; nonnegative(result); return result; }
    private static boolean close(double a, double b) {
        if (!Double.isFinite(a) || !Double.isFinite(b)) return false;
        double scale = Math.max(Math.abs(a), Math.abs(b));
        return scale == 0 || Math.abs(a / scale - b / scale) <= RELATIVE_TOLERANCE;
    }
    private static boolean text(String s) { return s != null && !s.isBlank(); }
    private static void require(boolean valid) { if (!valid) throw new IllegalArgumentException("Invalid climate transport step"); }
    private static void finite(double x) { require(Double.isFinite(x)); }
    private static void nonnegative(double x) { require(Double.isFinite(x) && x >= 0); }
    private static void positive(double x) { require(Double.isFinite(x) && x > 0); }
    private static void poll(BooleanSupplier cancelled) {
        if (Thread.currentThread().isInterrupted() || cancelled.getAsBoolean()) throw new CancellationException();
    }
}
