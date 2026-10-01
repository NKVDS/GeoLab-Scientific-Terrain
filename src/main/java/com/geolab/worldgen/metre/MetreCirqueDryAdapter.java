package com.geolab.worldgen.metre;

import com.geolab.worldgen.v3.CirqueMorphology;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Comparator;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;

/**
 * First narrow V3-process migration slice: reuse the existing dimensionless
 * cirque shape on an explicitly supplied native-metre host and parent geometry.
 * No V3 atlas, teaching-window coordinate, height stretching, quota or permit
 * is consulted. This stages dry geometry only, not scientific certification,
 * complete catchment evidence, a material allowance or world-write approval.
 */
public final class MetreCirqueDryAdapter implements StagedMetrePatch.FinalDrySource {
    public static final String VERSION = "native-metre-cirque-dry-adapter-v1";

    /** All locations/lengths are supplied in model metres; slope and shape are dimensionless. */
    public record Cut(String id, double xMetres, double zMetres, double floorYMetres,
                      double radiusMetres, double axisRadians, double ellipticity, double slope,
                      CirqueMorphology.Shape shape) {
        public Cut {
            text(id); Objects.requireNonNull(shape, "cirque shape");
            for (double value : new double[]{xMetres, zMetres, floorYMetres, radiusMetres,
                    axisRadians, ellipticity, slope})
                if (!Double.isFinite(value)) throw new IllegalArgumentException("Nonfinite native cirque geometry");
            if (radiusMetres <= 0 || ellipticity <= 0 || slope <= 0)
                throw new IllegalArgumentException("Invalid native cirque dimensions");
        }

        public double height(double x, double z) {
            double dx = x - xMetres, dz = z - zMetres;
            double u = (Math.cos(axisRadians) * dx + Math.sin(axisRadians) * dz) / radiusMetres;
            double v = (-Math.sin(axisRadians) * dx + Math.cos(axisRadians) * dz) / radiusMetres;
            // The existing process geometry is intentionally reused, not reimplemented.
            return floorYMetres + shape.height(u, v, radiusMetres, ellipticity, slope);
        }
    }

    private final StagedMetrePatch.FinalDrySource host;
    private final StagedMetrePatch.Bounds support;
    private final List<Cut> cuts;
    private final String fingerprint;
    private final StagedMetrePatch trackedParent;

    public MetreCirqueDryAdapter(MetreValleyNetwork.Host host, String hostIdentity,
            String nativeParentEvidence, StagedMetrePatch.Bounds support, List<Cut> cuts) {
        this(asDrySource(host), hostIdentity, nativeParentEvidence, support, cuts);
    }

    /** Compose on an already frozen valley; retain the original host for material accounting. */
    public static MetreCirqueDryAdapter onFrozenSubstrate(StagedMetrePatch substrate,
            String nativeParentEvidence, List<Cut> cuts) {
        Objects.requireNonNull(substrate, "frozen native substrate");
        return new MetreCirqueDryAdapter((StagedMetrePatch.FinalDrySource) (x, z) ->
                new StagedMetrePatch.DryColumn(substrate.stagedHostHeight(x, z), substrate.stagedHeight(x, z)),
                substrate.witness().patchFingerprint(), nativeParentEvidence, substrate.bounds(), cuts, substrate);
    }

    private static StagedMetrePatch.FinalDrySource asDrySource(MetreValleyNetwork.Host host) {
        Objects.requireNonNull(host, "native dry host");
        return (x, z) -> { double y = host.height(x, z); return new StagedMetrePatch.DryColumn(y, y); };
    }

    private MetreCirqueDryAdapter(StagedMetrePatch.FinalDrySource host, String hostIdentity,
            String nativeParentEvidence, StagedMetrePatch.Bounds support, List<Cut> cuts) {
        this(host,hostIdentity,nativeParentEvidence,support,cuts,null);
    }
    private MetreCirqueDryAdapter(StagedMetrePatch.FinalDrySource host,String hostIdentity,String nativeParentEvidence,
            StagedMetrePatch.Bounds support,List<Cut> cuts,StagedMetrePatch trackedParent) {
        this.trackedParent=trackedParent;
        this.host = Objects.requireNonNull(host, "native dry host");
        text(hostIdentity); text(nativeParentEvidence);
        this.support = Objects.requireNonNull(support, "native support");
        if (cuts == null || cuts.isEmpty()) throw new IllegalArgumentException("Missing native cirque cuts");
        this.cuts = List.copyOf(cuts).stream().sorted(Comparator.comparing(Cut::id)).toList();
        var ids = new HashSet<String>();
        for (Cut cut : this.cuts) {
            if (!ids.add(cut.id())) throw new IllegalArgumentException("Duplicate native cirque identity");
            if (cut.xMetres() < support.minX() || cut.xMetres() >= (long) support.minX() + support.width()
                    || cut.zMetres() < support.minZ() || cut.zMetres() >= (long) support.minZ() + support.depth())
                throw new IllegalArgumentException("Native cirque anchor is outside declared support");
        }
        fingerprint = digest(VERSION, hostIdentity, nativeParentEvidence, support.toString(), this.cuts.toString());
    }

    public String fingerprint() { return fingerprint; }
    public StagedMetrePatch.Bounds support() { return support; }

    @Override public StagedMetrePatch.DryColumn column(int x, int z) {
        if (x < support.minX() || x >= (long) support.minX() + support.width()
                || z < support.minZ() || z >= (long) support.minZ() + support.depth())
            throw new IllegalArgumentException("Outside native cirque support; no legacy fallback");
        var inherited = host.column(x, z);
        double hostY = inherited.hostY(), surfaceY = inherited.surfaceY();
        for (Cut cut : cuts) surfaceY = Math.min(surfaceY, cut.height(x, z));
        return new StagedMetrePatch.DryColumn(hostY, surfaceY);
    }

    public StagedMetrePatch stage(int maximumColumns) {
        if(trackedParent!=null&&trackedParent.lineage().isPresent())for(var cut:cuts)
            if(trackedParent.lineage().orElseThrow().environment().sample(cut.xMetres(),cut.zMetres()).ancientIce()<=0)
                throw new IllegalArgumentException("Shared regional parent has no ancient ice at the cirque");
        var dry=StagedMetrePatch.sampleFinalDry(this, fingerprint, support, maximumColumns);
        return trackedParent==null?dry:MetreGenerationEvents.derive(trackedParent,dry,MetreGenerationEvents.Stage.CIRQUES,dry.witness().patchFingerprint());
    }

    private static void text(String value) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException("Missing native geometry/evidence identity");
    }
    private static String digest(String... values) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            for (String value : values) {
                byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
                digest.update(ByteBuffer.allocate(4).putInt(bytes.length).array()); digest.update(bytes);
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (java.security.NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }
}
