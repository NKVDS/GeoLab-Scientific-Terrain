package com.geolab.worldgen.v5;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

/**
 * Conservative diagnostic reconstruction of an entirely retreated conditional glacier.
 * Each process cell owns disjoint one-square-metre columns. Only its computed mean
 * rock debit and bulk deposit thickness are prolonged; the inherited relief is
 * queried at the same integer coordinates as the existing S2 column sampler.
 * This is a zero-order finite-volume reconstruction, NOT resolved subcell erosion.
 * It deliberately exposes jumps of the process correction at cell faces and has
 * no exterior fallback. It cannot authorize attaching a rectangular experiment to
 * the world, infer drainage, or certify a continuous modern ground surface.
 */
public final class S2GlacialGroundReconstruction {
    public static final String VERSION = "s2-glacial-ground-fv-projection-v1";
    public static final int MAX_COLUMNS = 262_144;
    private S2GlacialGroundReconstruction() {}

    public enum Status { COMPLETE, REJECTED, WORK_BUDGET, CANCELLED }
    /** Liquid is an unlocated cell-owned stock; it is NOT water depth at this column. */
    public record Column(int x, int z, int gridX, int gridZ, double inheritedY,
                         double rockFloorY, double bedrockY, double coverMetres,
                         double porosity, double remainingRockCubicMetres) {
        public double surfaceY() { return bedrockY + coverMetres; }
        public int inheritedTop() { return Math.toIntExact(Math.round(inheritedY)); }
        public int rockTop() { return Math.toIntExact(Math.round(bedrockY)); }
        public int surfaceTop() { return Math.toIntExact(Math.round(surfaceY())); }
    }
    public record CellBudget(int gridX, int gridZ, double cutCubicMetres,
                             double depositedSolidCubicMetres, double remainingRockCubicMetres,
                             double unresolvedLiquidCubicMetres, double porosity,
                             double continuousCutResidual, double continuousDepositResidual,
                             long voxelRockRemoved, long voxelCoverBlocks,
                             double voxelRockErrorCubicMetres, double voxelDepositSolidErrorCubicMetres) {}
    /** The jump is between process corrections; inherited relief remains unchanged. */
    public record Face(int gridX, int gridZ, S2InheritedGlacierEvolution.Side side,
                       boolean exterior, double groundCorrectionMetres,
                       double adjacentGroundCorrectionMetres, double correctionJumpMetres) {}
    public record Summary(int columns, int changedGroundColumns, double cutCubicMetres,
                          double depositedSolidCubicMetres, double exportedSolidCubicMetres,
                          double unresolvedLiquidCubicMetres, double solidResidualCubicMetres,
                          double maximumInternalCorrectionJumpMetres,
                          double maximumExteriorCorrectionMetres) {}
    public record Result(Status status, String detail, int visitedColumns, Reconstructed reconstructed) {
        public Result {
            Objects.requireNonNull(status); Objects.requireNonNull(detail);
            if ((status == Status.COMPLETE) != (reconstructed != null))
                throw new IllegalArgumentException("Only complete reconstructions expose columns");
        }
    }
    public static final class Reconstructed {
        private final S2InheritedGlacierEvolution.Domain domain;
        private final String sourceFingerprint;
        private final List<Column> columns;
        private final List<CellBudget> cells;
        private final List<Face> faces;
        private final Summary summary;
        private Reconstructed(S2InheritedGlacierEvolution.Domain domain, String sourceFingerprint,
                              List<Column> columns, List<CellBudget> cells, List<Face> faces, Summary summary) {
            this.domain = domain; this.sourceFingerprint = sourceFingerprint;
            this.columns = List.copyOf(columns); this.cells = List.copyOf(cells);
            this.faces = List.copyOf(faces); this.summary = summary;
        }
        public S2InheritedGlacierEvolution.Domain domain() { return domain; }
        public String sourceFingerprint() { return sourceFingerprint; }
        public String identity() { return VERSION + "/" + sourceFingerprint; }
        public List<Column> columns() { return columns; }
        public List<CellBudget> cells() { return cells; }
        public List<Face> faces() { return faces; }
        public Summary summary() { return summary; }
        /** Explicitly false: unresolved liquid, face jumps and subcell morphology remain. */
        public boolean worldPublicationApproved() { return false; }
        public Column column(int x, int z) {
            int size = domain.cellSizeMetres();
            long dx = (long) x - (long) domain.minGridX() * size;
            long dz = (long) z - (long) domain.minGridZ() * size;
            int width = domain.width() * size, depth = domain.depth() * size;
            require(dx >= 0 && dz >= 0 && dx < width && dz < depth, "Outside reconstructed support");
            return columns.get(Math.toIntExact(dz * width + dx));
        }
    }

    public static Result reconstruct(S2InheritedGlacierEvolution.Completed completed,
                                     int maximumColumns, BooleanSupplier cancelled) {
        int visited = 0;
        try {
            Objects.requireNonNull(completed); Objects.requireNonNull(cancelled); poll(cancelled);
            require(maximumColumns > 0 && maximumColumns <= MAX_COLUMNS, "Invalid reconstruction work limit");
            var d = completed.domain(); var history = completed.history(); history.requireComplete();
            int size = d.cellSizeMetres(), width = d.width() * size, depth = d.depth() * size;
            long required = (long) width * depth;
            if (required > maximumColumns)
                return new Result(Status.WORK_BUDGET, "Entire one-metre support exceeds budget", 0, null);
            require(history.iceBalance().finalIceCubicMetres() == 0
                    && history.solidBalance().debrisStorageCubicMetres() == 0,
                    "Retreat is incomplete; ground reconstruction cannot discard ice or entrained debris");
            double area = (double) size * size;
            int count = d.width() * d.depth();
            double[] cut = new double[count], cover = new double[count], floor = new double[count];
            double[] remaining = new double[count], porosity = new double[count], water = new double[count];
            double[] cutSum = new double[count], depositSum = new double[count];
            long[] voxelCut = new long[count], voxelCover = new long[count];
            var relief = new S2InheritedRelief(d.seed());
            for (var initial : history.initialNodes()) {
                poll(cancelled);
                int gx = (int) Math.floor(initial.xMetres() / size), gz = (int) Math.floor(initial.zMetres() / size);
                int i = (gz - d.minGridZ()) * d.width() + gx - d.minGridX();
                var end = completed.cell(gx, gz);
                require(initial.areaSquareMetres() == area && end.areaSquareMetres() == area,
                        "Cell support changed");
                require(initial.bedrockYMetres() == relief.elevation(initial.xMetres(), initial.zMetres()),
                        "Inherited source mismatch");
                require(initial.sedimentSolidCubicMetres() == 0 && initial.inheritedMobileSolidCubicMetres() == 0,
                        "Initial cover requires a separate source-preserving reconstruction");
                require(end.iceThicknessMetres() == 0 && end.debrisSolidCubicMetres() == 0,
                        "Residual ice or debris cannot be discarded");
                cut[i] = initial.bedrockYMetres() - end.bedrockYMetres();
                cover[i] = end.sedimentBulkThicknessMetres();
                floor[i] = initial.remainingErodibleRockCubicMetres() / area;
                remaining[i] = end.remainingErodibleRockCubicMetres() / area;
                porosity[i] = end.porosity(); water[i] = history.liquidWaterCubicMetres(initial.id());
                require(Double.isFinite(cut[i]) && cut[i] >= 0 && cut[i] <= floor[i]
                        && Double.isFinite(cover[i]) && cover[i] >= 0 && remaining[i] >= 0
                        && Double.isFinite(water[i]) && water[i] >= 0,
                        "Invalid ground inventory");
                close(floor[i] - cut[i], remaining[i], "Finite rock floor/stock mismatch");
            }
            var columns = new ArrayList<Column>((int) required);
            int changed = 0;
            for (int z = 0; z < depth; z++) for (int x = 0; x < width; x++) {
                poll(cancelled);
                int wx = d.minGridX() * size + x, wz = d.minGridZ() * size + z;
                int i = z / size * d.width() + x / size;
                double initial = relief.elevation(wx, wz);
                var c = new Column(wx, wz, Math.floorDiv(wx, size), Math.floorDiv(wz, size),
                        initial, initial - floor[i], initial - cut[i], cover[i], porosity[i], remaining[i]);
                require(c.bedrockY() >= c.rockFloorY() && c.surfaceTop() >= c.rockTop(), "Invalid column geometry");
                columns.add(c); visited++;
                cutSum[i] += c.inheritedY() - c.bedrockY();
                depositSum[i] += c.coverMetres() * (1 - c.porosity());
                voxelCut[i] += c.inheritedTop() - c.rockTop();
                voxelCover[i] += c.surfaceTop() - c.rockTop();
                if (c.surfaceTop() != c.inheritedTop()) changed++;
            }
            var budgets = new ArrayList<CellBudget>(count); var faces = new ArrayList<Face>();
            double totalCut = 0, totalDeposit = 0, totalWater = 0, maxJump = 0, maxExterior = 0;
            for (int z = 0; z < d.depth(); z++) for (int x = 0; x < d.width(); x++) {
                poll(cancelled);
                int i = z * d.width() + x, gx = d.minGridX() + x, gz = d.minGridZ() + z;
                double debit = cut[i] * area, deposit = cover[i] * area * (1 - porosity[i]);
                close(cutSum[i], debit, "Column rock debit failed cell conservation");
                close(depositSum[i], deposit, "Column deposit failed cell conservation");
                double rockError = voxelCut[i] - debit;
                double depositError = voxelCover[i] * (1 - porosity[i]) - deposit;
                require(Math.abs(rockError) <= area + 1e-8 && Math.abs(depositError) <= area * (1 - porosity[i]) + 1e-8,
                        "Voxel projection exceeds rounding bound");
                budgets.add(new CellBudget(gx, gz, debit, deposit, remaining[i] * area, water[i], porosity[i],
                        cutSum[i] - debit, depositSum[i] - deposit, voxelCut[i], voxelCover[i], rockError, depositError));
                totalCut += debit; totalDeposit += deposit; totalWater += water[i];
                for (var side : S2InheritedGlacierEvolution.Side.values()) {
                    int nx = x + side.dx, nz = z + side.dz;
                    boolean exterior = nx < 0 || nz < 0 || nx >= d.width() || nz >= d.depth();
                    if (!exterior && (side.dx < 0 || side.dz < 0)) continue;
                    double correction = cover[i] - cut[i];
                    double adjacent = exterior ? Double.NaN : cover[nz * d.width() + nx] - cut[nz * d.width() + nx];
                    double jump = exterior ? Double.NaN : adjacent - correction;
                    faces.add(new Face(gx, gz, side, exterior, correction, adjacent, jump));
                    if (exterior) maxExterior = Math.max(maxExterior, Math.abs(correction));
                    else maxJump = Math.max(maxJump, Math.abs(jump));
                }
            }
            var solid = history.solidBalance();
            close(totalCut, solid.detachedRockCubicMetres(), "Rock debit differs from history");
            close(totalDeposit, solid.depositedCubicMetres(), "Deposit differs from history");
            close(totalCut, totalDeposit + solid.exportedCubicMetres(), "Open solid ledger mismatch");
            close(totalWater, history.liquidWaterBalance().finalStoredCubicMetres(), "Liquid stock ownership lost");
            poll(cancelled);
            var summary = new Summary(visited, changed, totalCut, totalDeposit, solid.exportedCubicMetres(),
                    totalWater, totalCut - totalDeposit - solid.exportedCubicMetres(), maxJump, maxExterior);
            return new Result(Status.COMPLETE, "Conservative finite-volume diagnostic; no continuous surface or world approval", visited,
                    new Reconstructed(d, completed.fingerprint(), columns, budgets, faces, summary));
        } catch (CancellationException stopped) {
            return new Result(Status.CANCELLED, "Cancelled; no partial reconstruction published", visited, null);
        } catch (IllegalArgumentException | NullPointerException invalid) {
            return new Result(Status.REJECTED, String.valueOf(invalid.getMessage()), visited, null);
        }
    }
    private static void poll(BooleanSupplier cancelled) {
        if (cancelled.getAsBoolean()) throw new CancellationException();
    }
    private static void close(double a, double b, String detail) {
        require(Double.isFinite(a) && Double.isFinite(b)
                && Math.abs(a - b) <= 1e-8 + 1e-10 * Math.max(Math.abs(a), Math.abs(b)), detail);
    }
    private static void require(boolean valid, String detail) { if (!valid) throw new IllegalArgumentException(detail); }
}
