package com.geolab.worldgen.v5;

import com.geolab.worldgen.natural.SparseLandscapeEvolution;
import com.geolab.worldgen.natural.SparseHistoryReconstruction;
import java.util.List;
import java.util.Objects;

/** Frozen modern terrain backed by the actually executed, bounded history. */
public record V5S1Scene(V5S1SceneRequest request, List<Column> columns,
                         SparseLandscapeEvolution.Result history, SparseHistoryReconstruction.Frozen reconstruction,
                         V5S1SnowSnapshot.Result snow) {
    public V5S1Scene(V5S1SceneRequest request, List<Column> columns, SparseLandscapeEvolution.Result history) {
        this(request, columns, history, SparseHistoryReconstruction.freeze(V5S1SceneGenerator.initialMesh(request),
                V5S1SceneGenerator.plan(request), history, V5S1SceneGenerator.triangles(request)));
    }
    public V5S1Scene(V5S1SceneRequest request, List<Column> columns, SparseLandscapeEvolution.Result history,
                     SparseHistoryReconstruction.Frozen reconstruction) {
        this(request, columns, history, reconstruction, V5S1SnowSnapshot.compile(request, history.fingerprint(),
                reconstruction.finalField(), V5S1SnowSnapshot.Forcing.development(request), V5S1SnowSnapshot.Limits.development()));
    }
    public V5S1Scene {
        Objects.requireNonNull(request);
        columns = List.copyOf(columns);
        Objects.requireNonNull(history);
        Objects.requireNonNull(reconstruction);
        Objects.requireNonNull(snow);
    }
    public Column column(int x, int z) { return columns.get(z * request.width() + x); }
    public Column centreColumn(int x, int z) {
        return columns.get(request.width() * request.depth() + z * (request.width() - 1) + x);
    }
    public String fingerprint() {
        return com.geolab.worldgen.geology.GeologicalHistory.digest(V5S1SceneGenerator.MODEL_VERSION,
                history.fingerprint(), snow.fingerprint());
    }
    public double detachedBedrockCubicMetres() { return history.solidBalance().detachedBedrockCubicMetres(); }
    public double depositedSedimentCubicMetres() { return history.solidBalance().finalSedimentCubicMetres(); }
    public double exportedSedimentCubicMetres() { return history.solidBalance().exportedCubicMetres(); }
    public record Column(int x, int z, double initialElevationMetres, double bedrockElevationMetres,
                          double sedimentThicknessMetres) {
        public double surfaceElevationMetres() { return bedrockElevationMetres + sedimentThicknessMetres; }
    }
    public enum Material { BARE_ROCK, SEDIMENT }
}
