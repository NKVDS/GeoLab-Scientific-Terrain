package com.geolab.worldgen.metre;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.IntBinaryOperator;

/**
 * Observes summits and merge saddles on the actual quantized final dry surface.
 * Descending connected components replace preset peak teeth/col coordinates.
 * Eight-neighbour raster connectivity is an explicit geometric proxy, not a
 * geological history or an in-game path/visibility certificate. An open support
 * never certifies global prominence: boundary-censored observations are marked.
 * Nothing here modifies terrain, assigns an exhibit role or grants approval.
 */
public final class MetreSummitTopology {
    public static final String VERSION = "metre-summit-topology-v1";
    public enum Extent { CLOSED_IN_SUPPORT, BOUNDARY_CENSORED }
    /** Y is the highest occupied solid block, not water head or first air. */
    public record Point(int x, int z, int solidTopY) {}
    /** Local parent only; neither endpoint is a summit plateau clipped by the sampling window. */
    public record RankedPair(Point secondary, Point saddle, Point higher) {}
    public record Summit(Point summit, Optional<Point> mergeSaddle, int observedReliefMetres,
                         Extent extent) {
        public Summit {
            if (summit == null || mergeSaddle == null || observedReliefMetres < 0 || extent == null)
                throw new IllegalArgumentException("Invalid actual summit observation");
        }
        /** Only this case supports a local key-col/prominence claim. */
        public boolean hasClosedSaddle() { return extent == Extent.CLOSED_IN_SUPPORT && mergeSaddle.isPresent(); }
    }
    public record Evidence(String version, String dryFingerprint, long sampledColumns,
                           int minimumReliefMetres, List<Summit> summits, String scope) {
        public Evidence { summits = List.copyOf(summits); }
    }

    private MetreSummitTopology() {}

    public static Evidence observe(StagedMetrePatch dry, int minimumReliefMetres, int maximumColumns) {
        if (dry == null) throw new IllegalArgumentException("Missing final dry surface");
        return observeFinalSurface(dry.bounds(), dry.witness().patchFingerprint(),
                (x, z) -> Math.toIntExact((long) Math.floor(dry.stagedHeight(x, z))),
                minimumReliefMetres, maximumColumns);
    }

    /** Also observes source-backed deposited tops; the caller must pass an approved frozen reader. */
    public static Evidence observeFinalSurface(StagedMetrePatch.Bounds b, String finalSurfaceFingerprint,
            IntBinaryOperator solidTop, int minimumReliefMetres, int maximumColumns) {
        return observeFinalSurface(b,finalSurfaceFingerprint,solidTop,minimumReliefMetres,maximumColumns,null);
    }

    public static Evidence observeFinalSurface(StagedMetrePatch.Bounds b, String finalSurfaceFingerprint,
            IntBinaryOperator solidTop, int minimumReliefMetres, int maximumColumns,
            java.util.function.Consumer<RankedPair> ranked) {
        if (b == null || finalSurfaceFingerprint == null || finalSurfaceFingerprint.isBlank()
                || solidTop == null || minimumReliefMetres < 1 || maximumColumns < 1)
            throw new IllegalArgumentException("Missing final surface or invalid observation budget");
        long count = (long) b.width() * b.depth();
        if (count > maximumColumns || count > Integer.MAX_VALUE)
            throw new IllegalStateException("Summit observation budget exhausted; no coarsening or fabricated targets");
        int n = (int) count;
        int[] height = new int[n], parent = new int[n], peak = new int[n];
        boolean[] touchesEdge = new boolean[n], peakOnEdge = new boolean[n];
        long[] order = new long[n];
        Arrays.fill(parent, -1);
        for (int i = 0; i < n; i++) {
            int x = b.minX() + i % b.width(), z = b.minZ() + i / b.width();
            height[i] = solidTop.applyAsInt(x, z);
            order[i] = ((long) height[i] << 32) | (i & 0xffffffffL);
        }
        Arrays.sort(order);
        List<Summit> result = new ArrayList<>();
        int cursor = n;
        while (cursor > 0) {
            int end = cursor, level = (int) (order[cursor - 1] >> 32);
            while (cursor > 0 && (int) (order[cursor - 1] >> 32) == level) cursor--;
            // Activate the entire equal-height plateau before any older-component
            // merge, so enumeration order cannot invent extra plateau summits.
            for (int k = cursor; k < end; k++) {
                int i = (int) order[k];
                parent[i] = i; peak[i] = i;
                touchesEdge[i] = edge(i, b.width(), b.depth());
                peakOnEdge[i] = touchesEdge[i];
            }
            for (int k = cursor; k < end; k++) {
                int i = (int) order[k], x = i % b.width(), z = i / b.width();
                for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
                    int nx = x + dx, nz = z + dz;
                    if ((dx == 0 && dz == 0) || nx < 0 || nz < 0 || nx >= b.width() || nz >= b.depth()) continue;
                    int j = nz * b.width() + nx;
                    if (parent[j] >= 0 && height[j] == level)
                        merge(parent, peak, touchesEdge, peakOnEdge, height, i, j, i, level,
                                minimumReliefMetres, b, result,ranked);
                }
            }
            for (int k = cursor; k < end; k++) {
                int i = (int) order[k], x = i % b.width(), z = i / b.width();
                for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
                    int nx = x + dx, nz = z + dz;
                    if ((dx == 0 && dz == 0) || nx < 0 || nz < 0 || nx >= b.width() || nz >= b.depth()) continue;
                    int j = nz * b.width() + nx;
                    if (parent[j] >= 0 && height[j] > level)
                        merge(parent, peak, touchesEdge, peakOnEdge, height, i, j, i, level,
                                minimumReliefMetres, b, result,ranked);
                }
            }
        }
        // The surviving highest component has no measured key saddle. Do not
        // substitute the patch minimum or the world floor for global prominence.
        int root = find(parent, 0), highest = peak[root];
        int min = (int) (order[0] >> 32);
        if (!peakOnEdge[root] && (long) height[highest] - min >= minimumReliefMetres)
            result.add(new Summit(point(highest, height[highest], b), Optional.empty(), 0, Extent.BOUNDARY_CENSORED));
        result.sort(Comparator.comparingInt((Summit s) -> s.summit().solidTopY()).reversed()
                .thenComparingInt(s -> s.summit().x()).thenComparingInt(s -> s.summit().z()));
        return new Evidence(VERSION, finalSurfaceFingerprint, n, minimumReliefMetres, result,
                "exact-quantized-final-dry-columns; eight-neighbour raster topology; no world route or global prominence proof");
    }

    private static void merge(int[] parent, int[] peak, boolean[] boundary, boolean[] peakBoundary,
            int[] heights, int a, int b, int saddle, int level, int minimum,
            StagedMetrePatch.Bounds support, List<Summit> result,java.util.function.Consumer<RankedPair> ranked) {
        a = find(parent, a); b = find(parent, b);
        if (a == b) return;
        int pa = peak[a], pb = peak[b];
        boolean aWins = heights[pa] > heights[pb] || (heights[pa] == heights[pb] && pa < pb);
        int winner = aWins ? a : b, loser = aWins ? b : a;
        int dead = peak[loser];
        long relief = (long) heights[dead] - level;
        if (relief >= minimum && !peakBoundary[loser]) {
            result.add(new Summit(point(dead, heights[dead], support), Optional.of(point(saddle, level, support)),
                    Math.toIntExact(relief), boundary[loser] ? Extent.BOUNDARY_CENSORED : Extent.CLOSED_IN_SUPPORT));
            int high=peak[winner];
            if(ranked!=null && !boundary[loser] && !peakBoundary[winner] && !boundary[winner]
                    && heights[high]>heights[dead])
                ranked.accept(new RankedPair(point(dead,heights[dead],support),point(saddle,level,support),
                        point(high,heights[high],support)));
        }
        parent[loser] = winner;
        boundary[winner] |= boundary[loser];
        // Equal-height new plateau unions carry the whole summit plateau extent.
        // A lower saddle touching the edge does not turn an interior summit into
        // an edge summit; its boundary censoring is tracked separately above.
        if (heights[peak[winner]] == heights[dead]) peakBoundary[winner] |= peakBoundary[loser];
    }
    private static int find(int[] parent, int i) {
        int root = i;
        while (parent[root] != root) root = parent[root];
        while (i != root) { int next = parent[i]; parent[i] = root; i = next; }
        return root;
    }
    private static Point point(int i, int y, StagedMetrePatch.Bounds b) {
        return new Point(b.minX() + i % b.width(), b.minZ() + i / b.width(), y);
    }
    private static boolean edge(int i, int width, int depth) {
        int x = i % width, z = i / width;
        return x == 0 || z == 0 || x == width - 1 || z == depth - 1;
    }
}
