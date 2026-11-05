package com.geolab.worldgen.v5;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

/** Simultaneous finite-stock reconciliation of explicit unit-width section diagnostics.
 * Cell assignments are caller declarations, NOT verified geometric intersections or
 * headwall physics. Does not infer glaciers, classify horns, move faces or change a world. */
public final class S2SharedRockLedger {
    public static final String VERSION = "s2-shared-rock-ledger-v1";
    public static final int MAX_CELLS = 4096, MAX_SECTIONS = 8, MAX_ASSIGNMENTS = 4096;
    private static final Comparator<Cell> CELL_ORDER = Comparator.comparingInt(Cell::gridZ)
            .thenComparingInt(Cell::gridX);
    private S2SharedRockLedger() {}

    /** Global 4 m horizontal control-column address; inventory is explicit solid m3. */
    public record Cell(int gridX, int gridZ) {}
    public record Stock(Cell cell, double solidCubicMetres) {}
    /** Fractions partition one already stock-limited section edge's detached volume. */
    public record Assignment(int bedEdgeIndex, Cell cell, double fraction) {}
    public record Section(String id, S2GlacialSectionScenario.Result scenario,
                          S2IceErosionLedger.Inputs erosion, List<Assignment> assignments) {
        public Section { assignments = List.copyOf(assignments); }
    }
    public record Epoch(String sourceIdentity, String epochId, double durationYears,
                        String mappingEvidence, List<Stock> stocks, List<Section> sections) {
        public Epoch { stocks = List.copyOf(stocks); sections = List.copyOf(sections); }
    }
    public record Allocation(String sectionId, String sectionLedgerFingerprint, int bedEdgeIndex,
                             Cell cell, double fraction, double provisionalDetachedCubicMetres,
                             double detachedCubicMetres, double depositedCubicMetres,
                             double exportedCubicMetres) {}
    public record CellBalance(Cell cell, S2IceErosionLedger.SolidBalance solid) {}
    public record Result(List<Allocation> allocations, List<CellBalance> cells,
                         S2IceErosionLedger.SolidBalance solid, String fingerprint) {
        public Result { allocations = List.copyOf(allocations); cells = List.copyOf(cells); }
    }
    private record Demand(String id, String ledger, Assignment assignment, double volume,
                          double depositionFraction) {}

    /** Pure evaluation: exceptions/cancellation publish nothing; caller owns the next epoch. */
    public static Result evaluate(Epoch epoch, BooleanSupplier cancelled) {
        Objects.requireNonNull(epoch); Objects.requireNonNull(cancelled); poll(cancelled);
        text(epoch.sourceIdentity()); text(epoch.epochId()); text(epoch.mappingEvidence());
        nonnegative(epoch.durationYears());
        require(!epoch.stocks().isEmpty() && epoch.stocks().size() <= MAX_CELLS
                && !epoch.sections().isEmpty() && epoch.sections().size() <= MAX_SECTIONS);
        Map<Cell, Double> stocks = new TreeMap<>(CELL_ORDER);
        for (Stock stock : epoch.stocks()) {
            poll(cancelled); Objects.requireNonNull(stock); cell(stock.cell());
            nonnegative(stock.solidCubicMetres());
            require(stocks.put(stock.cell(), stock.solidCubicMetres()) == null);
        }
        var sections = new ArrayList<>(epoch.sections());
        var ids = new HashSet<String>();
        int assignmentCount = 0;
        for (Section section : sections) {
            poll(cancelled); Objects.requireNonNull(section); text(section.id());
            require(ids.add(section.id()));
            assignmentCount = Math.addExact(assignmentCount, section.assignments().size());
            require(assignmentCount <= MAX_ASSIGNMENTS);
        }
        sections.sort(Comparator.comparing(Section::id));
        Map<Cell, List<Demand>> demands = new TreeMap<>(CELL_ORDER);
        for (Cell cell : stocks.keySet()) demands.put(cell, new ArrayList<>());
        MessageDigest digest = digest();
        for (String value : List.of(VERSION, epoch.sourceIdentity(), epoch.epochId(),
                Double.toHexString(epoch.durationYears()), epoch.mappingEvidence())) hash(digest, value);
        for (Section section : sections) {
            poll(cancelled);
            var scenario = Objects.requireNonNull(section.scenario());
            var erosion = Objects.requireNonNull(section.erosion());
            require(scenario.status() == S2GlacialSectionScenario.Status.COMPLETE
                    && erosion.durationYears() == epoch.durationYears()
                    && scenario.profile().evidence().equals(scenario.sourceEvidence()));
            require(scenario.flowPlan().vertices().size() <= 256
                    && scenario.flowPlan().triangles().size() <= 512
                    && scenario.flowPlan().bedEdges().size() <= 255);
            var mesh = S2IceSectionMesh.build(scenario.profile());
            var recomputed = S2IceErosionLedger.evaluate(new S2IceErosionLedger.LedgerInput(
                    mesh, scenario.flowPlan(), scenario.flow(), erosion, scenario.flowEvidence()), cancelled);
            require(recomputed.equals(scenario.ledger()));
            hash(digest, section.id()); hash(digest, scenario.sourceEvidence());
            hash(digest, recomputed.fingerprint());
            var assignments = new ArrayList<>(section.assignments());
            for (Assignment assignment : assignments) {
                poll(cancelled); Objects.requireNonNull(assignment); cell(assignment.cell());
                require(assignment.bedEdgeIndex() >= 0 && assignment.bedEdgeIndex() < recomputed.edges().size()
                        && stocks.containsKey(assignment.cell()));
                require(Double.isFinite(assignment.fraction()) && assignment.fraction() > 0
                        && assignment.fraction() <= 1);
            }
            assignments.sort(Comparator.comparingInt(Assignment::bedEdgeIndex)
                    .thenComparing(Assignment::cell, CELL_ORDER));
            double[] fractions = new double[recomputed.edges().size()];
            Assignment previous = null;
            for (Assignment assignment : assignments) {
                poll(cancelled);
                require(previous == null || previous.bedEdgeIndex() != assignment.bedEdgeIndex()
                        || !previous.cell().equals(assignment.cell()));
                previous = assignment;
                fractions[assignment.bedEdgeIndex()] += assignment.fraction();
            }
            for (double fraction : fractions) require(Math.abs(fraction - 1) <= 1e-12);
            for (Assignment assignment : assignments) {
                poll(cancelled);
                // Normalize only roundoff in a complete partition, never a missing footprint.
                double fraction = assignment.fraction() / fractions[assignment.bedEdgeIndex()];
                double sourceVolume = recomputed.edges().get(assignment.bedEdgeIndex()).detachedCubicMetres();
                double volume = sourceVolume * fraction;
                nonnegative(volume);
                require(sourceVolume == 0 || volume > 0);
                demands.get(assignment.cell()).add(new Demand(section.id(), recomputed.fingerprint(),
                        new Assignment(assignment.bedEdgeIndex(), assignment.cell(), fraction),
                        volume, erosion.depositionFraction()));
            }
        }

        var allocations = new ArrayList<Allocation>();
        var balances = new ArrayList<CellBalance>();
        double totalInitial = 0, totalDetached = 0, totalDeposited = 0, totalExported = 0, totalRemaining = 0;
        for (Map.Entry<Cell, Double> entry : stocks.entrySet()) {
            poll(cancelled);
            double demandSum = 0;
            for (Demand demand : demands.get(entry.getKey())) { poll(cancelled); demandSum += demand.volume(); nonnegative(demandSum); }
            double initial = entry.getValue();
            double available = initial, detached = 0, deposited = 0, exported = 0;
            for (Demand demand : demands.get(entry.getKey())) {
                poll(cancelled);
                // Canonical ordering confines the final-bit cap to the same entry on every run.
                double proportional = demand.volume();
                if (demandSum > initial) {
                    // Divide the larger numerator first: stock/total alone may underflow
                    // even when the final stock-limited allocation is representable.
                    proportional = demand.volume() >= initial
                            ? initial * (demand.volume() / demandSum)
                            : demand.volume() * (initial / demandSum);
                }
                double take = Math.min(available, proportional);
                require(initial == 0 || demand.volume() == 0 || take > 0);
                double deposit = take * demand.depositionFraction();
                double export = take - deposit;
                available -= take; detached += take; deposited += deposit; exported += export;
                var allocation = new Allocation(demand.id(), demand.ledger(), demand.assignment().bedEdgeIndex(),
                        entry.getKey(), demand.assignment().fraction(), demand.volume(), take, deposit, export);
                allocations.add(allocation); hash(digest, allocation.toString());
            }
            var balance = new S2IceErosionLedger.SolidBalance(initial, detached, deposited, exported, available);
            close(balance); balances.add(new CellBalance(entry.getKey(), balance));
            hash(digest, entry.getKey().toString()); hash(digest, balance.toString());
            totalInitial += initial; totalDetached += detached; totalDeposited += deposited;
            totalExported += exported; totalRemaining += available;
        }
        var solid = new S2IceErosionLedger.SolidBalance(totalInitial, totalDetached, totalDeposited,
                totalExported, totalRemaining);
        close(solid); hash(digest, solid.toString()); poll(cancelled);
        return new Result(allocations, balances, solid, HexFormat.of().formatHex(digest.digest()));
    }

    private static void close(S2IceErosionLedger.SolidBalance balance) {
        for (double value : new double[] { balance.initialCubicMetres(), balance.detachedCubicMetres(),
                balance.depositedCubicMetres(), balance.exportedCubicMetres(), balance.remainingCubicMetres() }) nonnegative(value);
        double tolerance = Math.max(1e-10 * balance.initialCubicMetres(),
                16 * Math.ulp(balance.initialCubicMetres()));
        require(Math.abs(balance.initialCubicMetres() - balance.detachedCubicMetres() - balance.remainingCubicMetres()) <= tolerance
                && Math.abs(balance.detachedCubicMetres() - balance.depositedCubicMetres() - balance.exportedCubicMetres()) <= tolerance);
    }
    private static void cell(Cell cell) {
        Objects.requireNonNull(cell);
        require(Math.abs((long) cell.gridX()) <= 7_500_000 && Math.abs((long) cell.gridZ()) <= 7_500_000);
    }
    private static void text(String text) { require(text != null && !text.isBlank() && text.length() <= 4096); }
    private static void nonnegative(double value) { require(Double.isFinite(value) && value >= 0); }
    private static void require(boolean valid) { if (!valid) throw new IllegalArgumentException("Invalid shared rock inventory or section mapping"); }
    private static void poll(BooleanSupplier cancelled) {
        if (Thread.currentThread().isInterrupted() || cancelled.getAsBoolean()) throw new CancellationException();
    }
    private static MessageDigest digest() {
        try { return MessageDigest.getInstance("SHA-256"); }
        catch (NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }
    private static void hash(MessageDigest digest, String value) {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        digest.update(java.nio.ByteBuffer.allocate(4).putInt(bytes.length).array()); digest.update(bytes);
    }
}
