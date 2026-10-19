package com.geolab.worldgen.geology;

import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Bounded immutable executable rock identity/orientation, not the full history,
 * a surface proxy, a spatial mass integral or a new geological process. */
public final class GeologicalMaterialQueryProgram implements GeologicalContinuousProfile.Source {
    public static final String VERSION = "compiled-shear-dike-material-query-v1";
    public record Outcome(Optional<GeologicalMaterialQueryProgram> program, long workConsumed) {
        public GeologicalMaterialQueryProgram requireComplete() {
            return program.orElseThrow(() -> new IllegalStateException("Material program ownership allowance exhausted"));
        }
    }
    private final List<GeologicalHistory.Layer> layers;
    private final List<GeologicalHistory.Intrusion> intrusions;
    private final GeologicalFrame frame;
    private final String historyFingerprint, fingerprint;

    private GeologicalMaterialQueryProgram(GeologicalHistory history) {
        layers = List.copyOf(history.layers()); intrusions = List.copyOf(history.intrusions());
        frame = history.frame(); historyFingerprint = history.fingerprint();
        fingerprint = GeologicalHistory.digest(VERSION, historyFingerprint);
    }
    public static Outcome compile(GeologicalHistory history, long maximumWork) {
        Objects.requireNonNull(history); PlanningCancellation.checkpoint();
        if (maximumWork < 1) throw new IllegalArgumentException("Positive material-program ownership allowance required");
        GeologicalContinuousProfile.requireSupported(history);
        long work = 1L + history.layers().size() + history.intrusions().size() + history.frame().changes().size();
        // All list sizes are admitted before ownership. No original declaration,
        // history, audit, field, solver, closure callback or scratch is retained.
        if (work > maximumWork) return new Outcome(Optional.empty(), 1);
        var program = new GeologicalMaterialQueryProgram(history);
        PlanningCancellation.checkpoint(); return new Outcome(Optional.of(program), work);
    }
    public String fingerprint() { return fingerprint; }
    @Override public String historyFingerprint() { return historyFingerprint; }
    @Override public List<GeologicalHistory.Layer> layers() { return layers; }
    @Override public List<GeologicalHistory.Intrusion> intrusions() { return intrusions; }
    @Override public GeologicalFrame frame() { return frame; }
    public boolean publicationAuthorized() { return false; }

    /** Full identity reader. Scalar-only property projections are not suitable
     * for contact unit identity, material texture or directional structures. */
    @Override public GeologicalMaterial sample(double x, double y, double z) {
        return sample(x, y, z, null);
    }
    /** Prepared cube queries must not re-enter the global thermal cache and
     * accidentally run cold heat searches during bounded local observation. */
    GeologicalMaterial sample(double x, double y, double z, List<Double> preparedReaches) {
        PlanningCancellation.checkpoint();
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)
                || Math.abs(x) > 30_000_000 || Math.abs(z) > 30_000_000 || Math.abs(y) > 1_000_000)
            throw new IllegalArgumentException("Material query exceeds admitted finite coordinates");
        var present = new GeologicalHistory.Point(x, y, z);
        var country = frame.atEpoch(present, 0);
        GeologicalMaterial material = null; int originOrder = 0;
        var contacts = new ArrayList<GeologicalHistory.Intrusion>();
        for (int i = intrusions.size() - 1; i >= 0; i--) {
            PlanningCancellation.checkpoint(); var intrusion = intrusions.get(i);
            if (intrusion.contains(country)) { material = intrusion.rock(); originOrder = intrusion.coolingOrder(); break; }
            boolean heated;
            if (preparedReaches == null) heated = intrusion.heatedCountry(country);
            else {
                double reach = preparedReaches.get(i), h = intrusion.halfWidth(); var b = intrusion.body();
                double edge = Math.min(Math.min(country.y() - b.minY(), b.maxY() - country.y()),
                        Math.min(country.z() - b.minZ(), b.maxZ() - country.z()));
                heated = reach != 0 && edge >= 4 * h && Math.abs(country.x() - intrusion.centreX()) - h < reach;
            }
            if (heated) contacts.add(intrusion);
            country = intrusion.priorCountryPoint(country);
        }
        if (material == null) {
            for (int i = layers.size() - 1; i >= 0; i--) {
                var layer = layers.get(i);
                if (country.y() >= layer.baseY() && country.y() < layer.topY()) { material = layer.material(); break; }
            }
            if (material == null) throw new IllegalArgumentException("Outside inherited historical sequence; no rock fallback");
            for (var layer : layers) if (layer.material().origin().equals(material.origin())) originOrder = layer.result().lithificationOrder();
        }
        for (int i = contacts.size() - 1; i >= 0; i--) {
            PlanningCancellation.checkpoint(); var intrusion = contacts.get(i);
            var changed = switch (material.lithology()) {
                case MUDSTONE -> GeologicalMaterial.Lithology.HORNFELS_PROXY;
                case SANDSTONE -> GeologicalMaterial.Lithology.QUARTZITE_PROXY;
                case CARBONATE_ROCK -> GeologicalMaterial.Lithology.MARBLE_PROXY;
                default -> null;
            };
            if (changed != null) material = new GeologicalMaterial(material.unitId() + "/contact/" + intrusion.id(), changed, material.origin(),
                    new GeologicalMaterial.Properties(material.properties().grainDensityKgM3(), material.properties().porosity(),
                            2e-10, .82, .2, "isochoric-contact-teaching-v3"), material.structure(),
                    "finite-heat-contact/" + intrusion.id() + "/host=" + material.unitId());
        }
        var structure = frame.presentNormal(material.structure(), frame.atEpoch(present, originOrder), originOrder);
        if (!structure.equals(material.structure())) material = new GeologicalMaterial(material.unitId(), material.lithology(), material.origin(),
                material.properties(), structure, material.alteration());
        PlanningCancellation.checkpoint(); return material;
    }
    public GeologicalContinuousProfile.Profile profile(double x, double z, double lowY, double highY, int maximumIntervals,
                                                       java.util.function.LongConsumer work) {
        return GeologicalContinuousProfile.compile(this, x, z, lowY, highY, maximumIntervals, work);
    }
}
