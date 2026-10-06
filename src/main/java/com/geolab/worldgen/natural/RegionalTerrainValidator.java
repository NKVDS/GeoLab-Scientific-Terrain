package com.geolab.worldgen.natural;

import com.geolab.worldgen.SeededV4SolidAssembler;
import com.geolab.worldgen.metre.*;
import java.util.*;

/** Regional admission on inherited conditions. Deep tectonic/magmatic history
 * is not a local obligation. Unknown local dependencies still withhold a proposal. */
public final class RegionalTerrainValidator {
    public static final String VERSION = "regional-local-parent-audit-v1";
    public enum Topic { COLD_ALPINE_BARE_ROCK, HOT_DESERT }
    public enum Verdict { ACCEPTED, REJECTED, UNKNOWN }
    public enum Frequency { COMMON, RARE, UNCLASSIFIED }
    /** Protected corridors are imposed by the parent, never proposed by a child.
     * The current topic permits subtractive local work up to this inherited limit. */
    public record Parent(Topic topic, MetreRegionalEnvironment environment, double maximumLocalCutMetres,
                         List<StagedMetrePatch.Bounds> protectedCorridors) {
        public Parent {
            Objects.requireNonNull(topic); Objects.requireNonNull(environment);
            if (!Double.isFinite(maximumLocalCutMetres) || maximumLocalCutMetres < 0)
                throw new IllegalArgumentException("Invalid inherited relief allowance");
            protectedCorridors = List.copyOf(protectedCorridors);
            protectedCorridors.forEach(environment::requireSupport);
        }
    }
    /** Native compilers supply exact typed outputs, not a stage-name permission.
     * Source stock is measured before deposit demand; wet evidence binds final bed. */
    public record Evidence(SeededV4MountainAssembler.Result mountain, SeededV4SolidAssembler.Result solid,
                           SeededV4WetAssembler.Result wet, List<MetreErosionInventory.Source> sources) {
        public Evidence { sources = List.copyOf(sources); }
        public static Evidence inherited() { return new Evidence(null, null, null, List.of()); }
    }
    public record Audit(Verdict verdict, List<String> localFailures, List<String> parentFailures,
                        List<String> unresolved, String damType, Frequency frequency) {
        public Audit {
            localFailures = List.copyOf(localFailures); parentFailures = List.copyOf(parentFailures);
            unresolved = List.copyOf(unresolved); Objects.requireNonNull(frequency);
        }
        public boolean accepted() { return verdict == Verdict.ACCEPTED; }
        public List<String> reasons() {
            var all = new ArrayList<String>(); all.addAll(localFailures); all.addAll(parentFailures);
            all.addAll(unresolved); return List.copyOf(all);
        }
    }
    /** The denominator consists of complete admitted plans, not blocks or area.
     * Unclassified plans are reported separately; a target miss never rejects science. */
    public record Composition(int common, int rare, int unclassified, Long targetDeviationNumerator) {
        public int plans() { return common + rare + unclassified; }
        public boolean fullyClassified() { return unclassified == 0; }
    }
    public static Composition composition(Collection<Audit> selected) {
        int common = 0, rare = 0, unknown = 0;
        for (var audit : selected) {
            if (!audit.accepted()) throw new IllegalArgumentException("Unadmitted plan in regional audit");
            switch (audit.frequency()) { case COMMON -> common++; case RARE -> rare++; case UNCLASSIFIED -> unknown++; }
        }
        return new Composition(common, rare, unknown, unknown == 0 ? 5L * rare - 2L * (common + rare) : null);
    }

    public Audit inspect(Parent parent, SpatialMetrePlanCompiler.Geometry g, Evidence evidence, int maximumColumns) {
        Objects.requireNonNull(parent); Objects.requireNonNull(g); Objects.requireNonNull(evidence);
        var local = new ArrayList<String>(); var inherited = new ArrayList<String>(); var missing = new ArrayList<String>();
        var common = parent.environment(); var dry = g.dry(); var materials = g.materials(); var b = dry.bounds();
        long count = (long) b.width() * b.depth();
        if (maximumColumns < 1 || count > maximumColumns)
            return new Audit(Verdict.UNKNOWN, List.of(), List.of(), List.of("LOCAL_SURVEY_BUDGET"), "NONE", Frequency.UNCLASSIFIED);
        if (parent.topic() != Topic.COLD_ALPINE_BARE_ROCK) inherited.add("PARENT_TOPIC_CONFLICT");
        if (g.lineage() == null || !g.lineage().environment().fingerprint().equals(common.fingerprint()))
            inherited.add("PARENT_ENVIRONMENT_CONFLICT");
        if (materials == null || !materials.binds(dry)) local.add("FINAL_MATERIAL_BINDING");
        if (!inherited.isEmpty() || !local.isEmpty()) return finish(local, inherited, missing, "NONE", Frequency.UNCLASSIFIED);
        try {
            common.requireSupport(b);
            // Current native substrate reader realizes stone only; all deposit proxies
            // come from the existing vanilla enum. Do not silently map other identities.
            if (materials.entries().stream().anyMatch(e -> !e.materialId().equals("minecraft:stone")))
                local.add("UNSUPPORTED_VANILLA_SUBSTRATE_PROXY");
            boolean changed = false;
            for (int dz = 0; dz < b.depth(); dz++) for (int dx = 0; dx < b.width(); dx++) {
                int x = b.minX() + dx, z = b.minZ() + dz;
                double host = common.height(x, z), surface = materials.finalSurfaceY(dry, x, z);
                // Declared topic proxy, not a universal geological threshold.
                if (common.sample(x,z).temperatureC() > 6) { inherited.add("PARENT_CLIMATE_CONFLICT"); break; }
                if (Double.compare(host, dry.stagedHostHeight(x, z)) != 0) { inherited.add("INHERITED_HOST_REPLACED"); break; }
                double cut = host - dry.stagedHeight(x, z);
                if (cut < 0 || cut > parent.maximumLocalCutMetres()) { inherited.add("PARENT_RELIEF_ALLOWANCE"); break; }
                common.requireNatural(surface);
                if (cut != 0) changed = true;
                boolean protectedColumn = dx == 0 || dz == 0 || dx == b.width() - 1 || dz == b.depth() - 1
                        || parent.protectedCorridors().stream().anyMatch(c -> contains(c, x, z));
                if (protectedColumn && Double.compare(surface, host) != 0) {
                    missing.add("LOCAL_CHANGE_REQUIRES_PARENT_BOUNDARY_OR_CORRIDOR_RECEIPT"); break;
                }
            }
            if (changed && !certifiedDry(g, evidence)) missing.add("LOCAL_DRY_PROCESS_RECEIPT");
            if (!materials.deposits().isEmpty() && !certifiedMaterials(g, evidence)) missing.add("LOCAL_TRANSPORT_PROCESS_RECEIPT");
            var supplies = evidence.sources().isEmpty() ? Map.<com.geolab.worldgen.exhibit.ExhibitSelection.Resource, Long>of()
                    : new MetreErosionInventory(evidence.sources()).supplies();
            for (var source : evidence.sources()) {
                var patch = source.patch();
                if (patch.lineage().isEmpty() || !patch.lineage().orElseThrow().environment().fingerprint().equals(common.fingerprint()))
                    inherited.add("FOREIGN_MATERIAL_SOURCE");
                var s = patch.bounds();
                if (s.minX() < b.minX() || s.minZ() < b.minZ()
                        || (long)s.minX()+s.width() > (long)b.minX()+b.width()
                        || (long)s.minZ()+s.depth() > (long)b.minZ()+b.depth()) missing.add("EXTERNAL_MATERIAL_SOURCE_RECEIPT");
                else for (int z = s.minZ(); z < (long)s.minZ()+s.depth(); z++)
                    for (int x = s.minX(); x < (long)s.minX()+s.width(); x++)
                        if (Double.compare(patch.stagedHeight(x,z), dry.stagedHeight(x,z)) != 0) {
                            local.add("SOURCE_REMOVAL_NOT_IN_FINAL_DRY"); break;
                        }
                if (patch.lineage().isPresent() && patch.lineage().orElseThrow().current().stage() == MetreGenerationEvents.Stage.DETACHMENT
                        && g.lineage().nodes().stream().noneMatch(node -> node.id().equals(patch.lineage().orElseThrow().focus())))
                    local.add("SOURCE_EVENT_NOT_IN_FINAL_HISTORY");
            }
            for (var debit : materials.demand().entrySet())
                if (debit.getValue() > supplies.getOrDefault(debit.getKey(), 0L)) local.add("UNFUNDED_LOCAL_DEPOSIT");
            String dam = "NONE";
            if (g.water() != null) {
                dam = inspectWater(common, g, evidence, local, missing);
            }
            // Host relief and the mere presence of water do not certify rarity.
            // Only an inherited host has a complete common classification in v1;
            // native features await the independent frequency catalogue.
            Frequency frequency = !changed && materials.deposits().isEmpty() && g.water() == null
                    ? Frequency.COMMON : Frequency.UNCLASSIFIED;
            return finish(local, inherited, missing, dam, frequency);
        } catch (IllegalArgumentException | IllegalStateException failure) {
            local.add("LOCAL_WITNESS_INVALID: " + failure.getMessage());
            return finish(local, inherited, missing, "UNKNOWN", Frequency.UNCLASSIFIED);
        }
    }

    static boolean certifiedDry(SpatialMetrePlanCompiler.Geometry g, Evidence e) {
        String fp = g.dry().witness().patchFingerprint();
        return e.mountain() != null && e.mountain().mountain().isPresent() && fp.equals(e.mountain().dry().witness().patchFingerprint())
                || solidReceipt(e.solid())
                    && fp.equals(e.solid().dry().witness().patchFingerprint())
                || e.wet() != null && e.wet().fluvialBatchDiagnostic().isPresent()
                    && fp.equals(e.wet().fluvialBatchDiagnostic().orElseThrow().floor().dry().witness().patchFingerprint());
    }
    static boolean certifiedMaterials(SpatialMetrePlanCompiler.Geometry g, Evidence e) {
        return solidReceipt(e.solid()) && g.materials().fingerprint().equals(e.solid().materials().fingerprint());
    }
    private static boolean solidReceipt(SeededV4SolidAssembler.Result solid) {
        if (solid == null) return false;
        String dry = solid.dry().witness().patchFingerprint(), materials = solid.materials().fingerprint();
        return switch (solid.selectedModule()) {
            case SUBSTRATE -> false;
            case DEBRIS -> solid.debris().isPresent()
                    && dry.equals(solid.debris().orElseThrow().dry().witness().patchFingerprint())
                    && materials.equals(solid.debris().orElseThrow().materials().fingerprint());
            case ANCIENT_ICE -> solid.ancientIce().isPresent()
                    && dry.equals(solid.ancientIce().orElseThrow().dry().witness().patchFingerprint())
                    && materials.equals(solid.ancientIce().orElseThrow().materials().fingerprint());
            case RELICT_TONGUE -> solid.relictTongue().isPresent()
                    && dry.equals(solid.relictTongue().orElseThrow().dry().witness().patchFingerprint())
                    && materials.equals(solid.relictTongue().orElseThrow().materials().fingerprint());
        };
    }
    private static String inspectWater(MetreRegionalEnvironment common, SpatialMetrePlanCompiler.Geometry g,
                                       Evidence e, List<String> local, List<String> missing) {
        var water = g.water(); water.requireMaterials(g.materials());
        if (e.wet() == null || e.wet().lakeWaterBudget().isEmpty()
                || e.wet().selectedFinalGeometry().water() == null
                || !water.witness().fingerprint().equals(e.wet().selectedFinalGeometry().water().witness().fingerprint())) {
            missing.add("LOCAL_BASIN_RECHARGE_RECEIPT"); return "UNKNOWN";
        }
        if (!g.materials().deposits().isEmpty()) {
            missing.add("DEPOSIT_DAM_TYPE_SOURCE_AND_PERMEABILITY_RECEIPT"); return "UNKNOWN";
        }
        if (water.parents().size() != 1) { missing.add("MULTI_BASIN_RECHARGE_OWNERSHIP"); return "UNKNOWN"; }
        var p = water.parent(); var budget = e.wet().lakeWaterBudget().orElseThrow();
        int contributing=inspectRecharge(common,g,e.wet(),budget,p,local,missing);
        // Existing declared bedrock proxy: inherited permeability modifies the
        // conductance; the receiving head is the parent's datum, not a lake target.
        double leak = 1e-10 * (.5 + common.sample(p.seedX(),p.seedZ()).permeability()) * contributing / 20;
        if (!closeRate(p.budget().leakConductance(), leak)
                || !close(p.budget().receivingHead(), common.reference().seaLevelY())) local.add("BEDROCK_DAM_SEEPAGE_RECEIPT");
        if (!close(water.solution().spillLevel(), budget.escapeLevelY())) local.add("FINAL_BASIN_ESCAPE_CONFLICT");
        if (water.surfaceFlow().isPresent() || water.witness().surfaceOutflow() > 0)
            missing.add("DOWNSTREAM_OVERFLOW_PARENT_RECEIPT");
        return "BEDROCK_RIM";
    }
    static int inspectRecharge(MetreRegionalEnvironment common, SpatialMetrePlanCompiler.Geometry g, SeededV4WetAssembler.Result wet, SeededV4WetAssembler.WaterBudgetEvidence budget, StagedMetreHydrology.Parent p, List<String> local, List<String> missing) {
        var b = g.dry().bounds(); int n = Math.multiplyExact(b.width(), b.depth());
        var receiver = new int[n]; var drains = new byte[n]; Arrays.fill(receiver, -1);
        int sink = (p.seedZ() - b.minZ()) * b.width() + p.seedX() - b.minX();
        if (!budget.sink().equals(new MetreDebrisGeometry.Point(p.seedX(), p.seedZ()))) local.add("BASIN_SINK_RECEIPT_CONFLICT");
        // Reconstruct the declared D8 recharge model from final columns; no rainfall
        // credit inferred from the requested lake size. Edge contributors mean
        // upstream closure is unknown and require parent context, not a wall.
        double[] heights = new double[n]; long[] ties = new long[n];
        for (int i = 0; i < n; i++) {
            int x = b.minX() + i % b.width(), z = b.minZ() + i / b.width();
            heights[i] = g.materials().finalSurfaceY(g.dry(), x, z); ties[i] = coordinateTie(common.seed(), x, z);
        }
        for (int i = 0; i < n; i++) for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
            int x = i % b.width() + dx, z = i / b.width() + dz;
            if (dx == 0 && dz == 0 || x < 0 || z < 0 || x >= b.width() || z >= b.depth()) continue;
            int j = z * b.width() + x;
            if (lower(heights, ties, j, i) && (receiver[i] < 0 || lower(heights, ties, j, receiver[i]))) receiver[i] = j;
        }
        drains[sink] = 1; var path = new ArrayList<Integer>(); int contributing = 0; double rain = 0, runoff = 0;
        for (int i = 0; i < n; i++) {
            path.clear(); int at = i;
            while (at >= 0 && drains[at] == 0) { path.add(at); at = receiver[at]; }
            byte result = at >= 0 ? drains[at] : (byte) 2;
            for (int cell : path) drains[cell] = result;
            if (drains[i] != 1) continue;
            int dx = i % b.width(), dz = i / b.width();
            if (dx == 0 || dz == 0 || dx == b.width() - 1 || dz == b.depth() - 1)
                missing.add("BASIN_UPSTREAM_CROSSES_OBSERVATION_SUPPORT");
            var climate = common.sample(b.minX() + dx, b.minZ() + dz);
            double precipitation = climate.precipitationMetresPerSecond() * budget.modeledSeconds();
            rain += precipitation; runoff += precipitation * .7 * (1 - .5 * climate.permeability()); contributing++;
        }
        if (!(budget.modeledSeconds() > 0) || contributing != budget.contributingCells()
                || !close(budget.contributingAreaSquareMetres(), contributing)
                || !close(rain, budget.precipitationVolumeCubicMetres()) || !close(runoff, budget.runoffVolumeCubicMetres())
                || !closeRate(p.budget().netRecharge(), runoff / budget.modeledSeconds())) local.add("INDEPENDENT_RECHARGE_BALANCE");
        if (!close(g.water().solution().spillLevel(), budget.escapeLevelY())) local.add("FINAL_BASIN_ESCAPE_CONFLICT");
        return contributing;
    }
    private static boolean contains(StagedMetrePatch.Bounds b, int x, int z) {
        return x >= b.minX() && z >= b.minZ() && (long) x < (long) b.minX() + b.width() && (long) z < (long) b.minZ() + b.depth();
    }
    private static boolean close(double a, double b) { return Double.isFinite(a) && Double.isFinite(b) && Math.abs(a - b) <= 1e-8 * Math.max(1, Math.max(Math.abs(a), Math.abs(b))); }
    private static boolean closeRate(double a, double b) { return Double.isFinite(a) && Double.isFinite(b) && Math.abs(a-b) <= 1e-8 * Math.max(1e-12,Math.max(Math.abs(a),Math.abs(b))); }
    private static boolean lower(double[] h, long[] t, int a, int b) { int c = Double.compare(h[a], h[b]); return c < 0 || c == 0 && Long.compareUnsigned(t[a], t[b]) < 0; }
    private static long coordinateTie(long seed, int x, int z) {
        long h = seed ^ ((long) x * 0x9E3779B97F4A7C15L) ^ ((long) z * 0xC2B2AE3D27D4EB4FL);
        h ^= h >>> 33; h *= 0xff51afd7ed558ccdL; h ^= h >>> 33; h *= 0xc4ceb9fe1a85ec53L; return h ^ h >>> 33;
    }
    private static Audit finish(List<String> local, List<String> parent, List<String> missing, String dam, Frequency frequency) {
        return new Audit(!local.isEmpty() || !parent.isEmpty() ? Verdict.REJECTED : !missing.isEmpty() ? Verdict.UNKNOWN : Verdict.ACCEPTED,
                local.stream().distinct().toList(), parent.stream().distinct().toList(), missing.stream().distinct().toList(), dam, frequency);
    }
}
