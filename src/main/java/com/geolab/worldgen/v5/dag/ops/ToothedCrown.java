package com.geolab.worldgen.v5.dag.ops;

import com.geolab.worldgen.metre.MetreSummitTopology.Point;
import java.util.Comparator;
import java.util.Optional;
import java.util.function.IntBinaryOperator;

/** RES-08: connected, elongated crown plus increased notch relief relative to its inherited rock. */
public final class ToothedCrown {
    public record Evidence(int teeth,int deepened) {
        public String describe() {
            return "· S02 齿状峰列："+teeth+" 个分立峰齿；其中 "+deepened+" 个齿间低口相对峰顶加深至少 1 m";
        }
    }

    public static boolean hasToothRow(LocalPeakCrown.Measurement crown) {
        return row(crown).isPresent();
    }

    private record Ridge(Point start, long dx, long dz, long spanSquared) {
        long along(int x, int z) { return dx * (x - start.x()) + dz * (z - start.z()); }
        boolean inside(int x, int z) {
            return 4 * Math.abs(dx * (z - start.z()) - dz * (x - start.x())) <= spanSquared;
        }
    }

    private static Optional<Ridge> row(LocalPeakCrown.Measurement crown) {
        var peaks=crown.summits();
        if(peaks.size()<3) return Optional.empty();
        Point a=null,b=null;
        long span2=0;
        for(int i=0;i<peaks.size()-1;i++) for(int j=i+1;j<peaks.size();j++) {
            var p=peaks.get(i).summit(); var q=peaks.get(j).summit();
            long dx=q.x()-p.x(),dz=q.z()-p.z(),s=dx*dx+dz*dz;
            if(s>span2) { a=p; b=q; span2=s; }
        }
        if(span2==0) return Optional.empty();
        var row = new Ridge(a, b.x() - a.x(), b.z() - a.z(), span2);
        for(var s:peaks) {
            var p=s.summit();
            if (!row.inside(p.x(), p.z())) return Optional.empty();
        }
        return Optional.of(row);
    }

    public static Optional<Evidence> measure(LocalPeakCrown.Measurement crown, IntBinaryOperator after,
                                               IntBinaryOperator inherited, Runnable checkpoint) {
        var axis = row(crown);
        if (axis.isEmpty()) return Optional.empty();
        Ridge ridge = axis.get();
        var ordered = crown.summits().stream().map(s -> s.summit())
                .sorted(Comparator.comparingLong(p -> ridge.along(p.x(), p.z()))).toList();
        Point root = crown.summits().getFirst().summit();
        int contour = root.solidTopY() - LocalPeakCrown.DROP;
        var search = new NotchSearch(root, ridge, checkpoint);
        int deepened = 0;
        for (int i = 1; i < ordered.size(); i++) {
            checkpoint.run();
            Point a = ordered.get(i - 1), b = ordered.get(i);
            int lower = Math.min(a.solidTopY(), b.solidTopY());
            int tooShallow = lower - LocalPeakCrown.MIN_SADDLE_RELIEF + 1;
            if (tooShallow <= contour || !search.connected(a, b, contour, after)
                    || search.connected(a, b, tooShallow, after)) return Optional.empty();
            int lo = contour, hi = tooShallow;
            while (hi - lo > 1) {
                int mid = (lo + hi) / 2;
                if (search.connected(a, b, mid, after)) lo = mid;
                else hi = mid;
            }
            int oldA = inherited.applyAsInt(a.x(), a.z()), oldB = inherited.applyAsInt(b.x(), b.z());
            if (oldA >= a.solidTopY() && oldB >= b.solidTopY()
                    && search.connected(a, b, Math.min(oldA, oldB) - (lower - lo) + 1, inherited)) deepened++;
        }
        return deepened >= 2 ? Optional.of(new Evidence(ordered.size(), deepened)) : Optional.empty();
    }

    private static final class NotchSearch {
        private static final int R = LocalPeakCrown.LIMIT, W = 2 * R + 1;
        private final int x0, z0;
        private final Ridge ridge;
        private final Runnable checkpoint;
        private final int[] queue = new int[W * W], marks = new int[W * W];
        private int generation;

        NotchSearch(Point root, Ridge ridge, Runnable checkpoint) {
            x0 = root.x() - R;
            z0 = root.z() - R;
            this.ridge = ridge;
            this.checkpoint = checkpoint;
        }

        boolean connected(Point a, Point b, int height, IntBinaryOperator surface) {
            int from = index(a), to = index(b);
            long left = ridge.along(a.x(), a.z()), right = ridge.along(b.x(), b.z());
            if (from < 0 || to < 0 || left == right) return false;
            queue[0] = from;
            marks[from] = ++generation;
            // Inter-peak strips share only their summit endpoints. A low junction
            // or a longer route via a third peak cannot count as both saddles.
            for (int i = 0, n = 1; i < n; i++) {
                if ((i & 255) == 0) checkpoint.run();
                int k = queue[i], x = k % W, z = k / W;
                for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
                    int nx = x + dx, nz = z + dz, j = nz * W + nx;
                    if (nx < 0 || nx >= W || nz < 0 || nz >= W || marks[j] == generation) continue;
                    marks[j] = generation;
                    if (j == to) return true; // Both endpoints have already been screened for height.
                    int wx = x0 + nx, wz = z0 + nz;
                    long p = ridge.along(wx, wz);
                    if (p > left && p < right && ridge.inside(wx, wz)
                            && surface.applyAsInt(wx, wz) >= height) queue[n++] = j;
                }
            }
            return false;
        }

        private int index(Point p) {
            int x = p.x() - x0, z = p.z() - z0;
            return x >= 0 && x < W && z >= 0 && z < W ? z * W + x : -1;
        }
    }
    private ToothedCrown() {}
}
