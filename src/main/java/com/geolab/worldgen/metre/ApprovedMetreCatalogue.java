package com.geolab.worldgen.metre;

import com.geolab.worldgen.exhibit.ApprovedPlanProvider;
import com.geolab.worldgen.exhibit.ExhibitSelection;
import com.geolab.worldgen.exhibit.WorldRecipe;
import com.geolab.worldgen.v3.NearestLandformSearch;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;

/**
 * Native revision-4 observation directory. Targets come from the exact approved
 * final solid columns, including deposits once realized by the column source.
 * A generic summit is not relabelled as a horn, and a merge saddle is not claimed
 * to be a walkable pass. Missing support never means absence of a landform.
 * No region/event anchor, occupancy template or block-position packed key.
 */
public final class ApprovedMetreCatalogue {
    public static final Set<String> SUPPORTED_LABELS = Set.of("geolab:summit", "geolab:col", "geolab:standing_water",
            "geolab:enclosed_water", "geolab:bedrock_pool", "geolab:deposited_body", "geolab:deposit_clay",
            "geolab:deposit_cobblestone", "geolab:deposit_andesite", "geolab:deposit_coarse_dirt");
    public static final Set<String> PEAK_RIDGE_LABELS = Set.of("geolab:horn", "geolab:horn_asymmetric", "geolab:horn_symmetric",
            "geolab:residual_polyhedral_peak", "geolab:tall_narrow_peak", "geolab:low_stocky_peak", "geolab:double_peak",
            "geolab:toothed_peak", "geolab:blocky_peak", "geolab:blunt_peak", "geolab:residual_peak", "geolab:truncated_peak",
            "geolab:breached_peak", "geolab:ridge", "geolab:two_sided_ridge", "geolab:one_sided_ridge", "geolab:narrow_ridge",
            "geolab:wide_ridge", "geolab:wide_col", "geolab:narrow_pass", "geolab:saddle_chain", "geolab:ridge_breach",
            "geolab:toothed_ridge", "geolab:broken_ridge", "geolab:blocky_ridge", "geolab:blunted_ridge", "geolab:branching_ridge");
    public record Settings(int minimumReliefMetres, int maximumObservedColumns, int searchCellSize) {
        public Settings {
            if (minimumReliefMetres < 1 || maximumObservedColumns < 1 || searchCellSize < 16 || searchCellSize > 4096)
                throw new IllegalArgumentException("Invalid explicit native observation settings");
        }
    }
    public record Observation(NearestLandformSearch.Target target, MetreSummitTopology.Extent extent,
                              String finalGeometryFingerprint, String scientificScope) {}
    private final WorldRecipe world;
    private final ExhibitSelection.Contract contract;
    private final ApprovedPlanProvider provider;
    private final String approval;
    private final Settings settings;
    private final List<StagedMetrePatch.Bounds> supports;
    private final List<StagedMetrePatch.Bounds> peakRidgeSupports;
    private final List<Observation> observations;
    private MetreGenerationEvents.Lineage events;
    private final Map<NearestLandformSearch.Cell, List<NearestLandformSearch.Target>> index;

    private ApprovedMetreCatalogue(WorldRecipe world, ExhibitSelection.Contract contract,
            ApprovedPlanProvider provider, String approval, Settings settings,
            List<StagedMetrePatch.Bounds> supports, List<Observation> observations,
            Map<NearestLandformSearch.Cell, List<NearestLandformSearch.Target>> index,
            List<StagedMetrePatch.Bounds> peakRidgeSupports) {
        this.world = world; this.contract = contract; this.provider = provider; this.approval = approval;
        this.settings = settings; this.supports = List.copyOf(supports);
        this.peakRidgeSupports = List.copyOf(peakRidgeSupports);
        this.observations = List.copyOf(observations); this.index = Map.copyOf(index);
    }

    public static ApprovedMetreCatalogue bind(WorldRecipe world, ExhibitSelection.Contract contract,
            ApprovedPlanProvider provider, List<NativeMetreColumnSource.Binding> bindings, Settings settings) {
        return bind(world, contract, provider, bindings, settings, List.of());
    }
    /** Opt-in native process contexts; generic callers still cannot claim horn absence.
     * Every context must match a selected dry patch; reobserve funded final tops.
     * These targets remain a declared-object directory, not an exhaustive world survey. */
    public static ApprovedMetreCatalogue bind(WorldRecipe world, ExhibitSelection.Contract contract,
            ApprovedPlanProvider provider, List<NativeMetreColumnSource.Binding> bindings, Settings settings,
            List<MetrePeakRidgeCompiler.Result> peakRidges) {
        if (settings == null) throw new IllegalArgumentException("Missing explicit native observation settings");
        // This checks the entire selected identity set and all geometry witnesses,
        // rather than trusting a caller-supplied approved flag or saved marker.
        NativeMetreColumnSource source = NativeMetreColumnSource.bind(world, contract, provider, bindings);
        String approval = source.approvalFingerprint();
        long total = 0;
        List<StagedMetrePatch.Bounds> supports = new ArrayList<>();
        for (var binding : bindings) {
            var b = binding.dry().bounds(); supports.add(b);
            total = Math.addExact(total, (long) b.width() * b.depth());
        }
        if (total > settings.maximumObservedColumns())
            throw new IllegalStateException("Native directory observation budget exhausted; no template targets");
        var search = new NearestLandformSearch(settings.searchCellSize());
        List<Observation> observations = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        List<StagedMetrePatch.Bounds> peakRidgeSupports = new ArrayList<>();
        for (var binding : bindings.stream().sorted(Comparator.comparing(NativeMetreColumnSource.Binding::planId)).toList()) {
            String finalFingerprint = digest(approval, binding.planId(), binding.dry().witness().patchFingerprint(),
                    binding.materials() == null ? "" : binding.materials().fingerprint(),
                    binding.hydrology() == null ? "" : binding.hydrology().witness().fingerprint());
            var topology = MetreSummitTopology.observeFinalSurface(binding.dry().bounds(), finalFingerprint,
                    (x, z) -> source.column(x, z).solidTopY(), settings.minimumReliefMetres(), settings.maximumObservedColumns());
            for (var summit : topology.summits()) {
                var p = summit.summit();
                if (source.column(p.x(), p.z()).waterFirstAirY().isEmpty())
                    add(observations, ids, approval, settings, p, "summit", summit.extent(), finalFingerprint,
                            "local summit on quantized final surface; not a horn or verified climb");
                if (summit.hasClosedSaddle()) {
                    var col = summit.mergeSaddle().orElseThrow();
                    if (source.column(col.x(), col.z()).waterFirstAirY().isEmpty())
                        add(observations, ids, approval, settings, col, "col", summit.extent(), finalFingerprint,
                                "eight-neighbour merge saddle closed within support; walkability unverified");
                }
            }
        }
        for (var body : MetreSurfaceBodyObservation.observe(source, supports, settings.maximumObservedColumns())) {
            var p = body.anchor(); String hash = digest(approval, settings.toString(), body.fingerprint());
            var target = new NearestLandformSearch.Target("geolab:observed/" + hash, body.labels(), p.x() + .5,
                    p.solidTopY(), p.z() + .5, Long.parseUnsignedLong(hash.substring(0, 16), 16));
            if (ids.add(target.id())) observations.add(new Observation(target, body.extent(), body.fingerprint(), body.scope()));
        }
        Set<String> contexts = new HashSet<>();
        for (var context : peakRidges) {
            String dry = context.dry().witness().patchFingerprint();
            var binding = bindings.stream().filter(b -> b.dry().witness().patchFingerprint().equals(dry)
                    && b.dry().bounds().equals(context.dry().bounds())).findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("Peak/ridge context is not a selected native dry geometry"));
            if (!contexts.add(dry)) throw new IllegalArgumentException("Duplicate native peak/ridge context");
            peakRidgeSupports.add(binding.dry().bounds());
            String finalFingerprint = digest(approval, binding.planId(), dry,
                    binding.materials() == null ? "" : binding.materials().fingerprint());
            var evidence = context.observeFinal(finalFingerprint, (x,z) -> source.column(x,z).solidTopY());
            for (var peak : evidence.peaks()) addNative(observations, ids, source, approval, settings, peak.anchor().x(), peak.anchor().z(),
                    peak.labels(), peak.extent(), evidence.finalSurfaceFingerprint(), "declared native crown; final-column geometric proxies; no global prominence or climb proof");
            for (var ridge : evidence.ridges()) {
                var anchor = ridge.sections().stream().filter(s -> s.bothSidesResolved()).findFirst();
                if (anchor.isPresent()) addNative(observations, ids, source, approval, settings, anchor.get().centre().x(), anchor.get().centre().z(),
                        ridge.labels(), MetreSummitTopology.Extent.CLOSED_IN_SUPPORT, evidence.finalSurfaceFingerprint(), "declared native residual crest; traversal unverified");
                for (var saddle : ridge.saddles()) addNative(observations, ids, source, approval, settings, saddle.point().x(), saddle.point().z(),
                        Set.of(saddle.breach()?"geolab:ridge_breach":saddle.wide()?"geolab:wide_col":"geolab:narrow_pass"),
                        MetreSummitTopology.Extent.CLOSED_IN_SUPPORT, evidence.finalSurfaceFingerprint(), "actual crest low section; pass walkability unverified");
            }
            for (var branch : evidence.branches()) addNative(observations, ids, source, approval, settings, branch.point().x(), branch.point().z(),
                    Set.of("geolab:branching_ridge"), MetreSummitTopology.Extent.CLOSED_IN_SUPPORT, evidence.finalSurfaceFingerprint(), "three surviving distinct actual crest arms");
        }
        observations.sort(Comparator.comparing(o -> o.target().id()));
        Map<NearestLandformSearch.Cell, List<NearestLandformSearch.Target>> mutable = new HashMap<>();
        for (var observation : observations) {
            var t = observation.target();
            mutable.computeIfAbsent(search.index(t.x(), t.z()), ignored -> new ArrayList<>()).add(t);
        }
        Map<NearestLandformSearch.Cell, List<NearestLandformSearch.Target>> index = new HashMap<>();
        mutable.forEach((cell, targets) -> index.put(cell, List.copyOf(targets)));
        var catalogue = new ApprovedMetreCatalogue(world, contract, provider, approval, settings, supports, observations, index, peakRidgeSupports);
        var tracked=bindings.stream().filter(b->b.dry().lineage().isPresent()).toList();
        if(!tracked.isEmpty()) {
            if(tracked.size()!=bindings.size())throw new IllegalArgumentException("Directory mixes tracked V4 and isolated prototype geometry");
            // Observations depend on final geometry/material/water, not on later candidate/selection phases.
            var dryTrees=tracked.stream().map(b->b.dry().lineage().orElseThrow()).toList();
            var parents=new ArrayList<MetreGenerationEvents.Lineage>();parents.addAll(dryTrees);
            for(var b:tracked){parents.add(MetreGenerationEvents.append(b.dry().lineage().orElseThrow(),MetreGenerationEvents.Stage.MATERIAL_SETTLEMENT,b.materials().fingerprint()));
                if(b.hydrology()!=null)b.hydrology().lineage().ifPresent(parents::add);}
            catalogue.events=MetreGenerationEvents.append(parents.get(0),MetreGenerationEvents.Stage.OBSERVATION,
                    digest(approval,settings.toString(),observations.stream().map(o->o.target().id()+"/"+new java.util.TreeSet<>(o.target().labels())+"/"+o.finalGeometryFingerprint()+"/"+o.extent()).sorted().toList().toString()),parents.subList(1,parents.size()).toArray(MetreGenerationEvents.Lineage[]::new));
        }
        catalogue.requireLive();
        return catalogue;
    }

    private static void add(List<Observation> observations, Set<String> ids, String approval, Settings settings,
            MetreSummitTopology.Point p, String kind, MetreSummitTopology.Extent extent, String fingerprint, String scope) {
        String hash = digest(approval, settings.toString(), kind, p.toString());
        String id = "geolab:observed/" + hash;
        if (!ids.add(id)) return; // same actual saddle seen from several summits counts once
        var target = new NearestLandformSearch.Target(id, Set.of("geolab:" + kind), p.x() + .5,
                p.solidTopY(), p.z() + .5, Long.parseUnsignedLong(hash.substring(0, 16), 16));
        observations.add(new Observation(target, extent, fingerprint, scope));
    }
    private static void addNative(List<Observation> observations, Set<String> ids, NativeMetreColumnSource source,
            String approval, Settings settings, int x, int z, Set<String> labels, MetreSummitTopology.Extent extent,
            String fingerprint, String scope) {
        if (labels.isEmpty()) return;
        var column = source.column(x,z);
        if (column.waterFirstAirY().isPresent() || !column.deposits().isEmpty()) return; // no exposed bedrock target
        String hash = digest(approval, settings.toString(), fingerprint, x+"/"+z, labels.stream().sorted().toList().toString());
        var target = new NearestLandformSearch.Target("geolab:observed/"+hash, labels, x+.5, column.solidTopY(), z+.5,
                Long.parseUnsignedLong(hash.substring(0,16),16));
        if (ids.add(target.id())) observations.add(new Observation(target,extent,fingerprint,scope));
    }

    public List<Observation> observations() { requireLive(); return observations; }
    public java.util.Optional<MetreGenerationEvents.Lineage> eventTree(){requireLive();return java.util.Optional.ofNullable(events);}
    public String approvalFingerprint() { return approval; }
    /** Validate live provenance without starting a scan or inventing uncovered targets. */
    public void requireApproval(String expected) {
        requireLive();
        if (!approval.equals(expected)) throw new IllegalStateException("Native directory belongs to another approval");
    }
    public List<NearestLandformSearch.Target> targets(NearestLandformSearch.Cell cell) {
        requireLive(); return index.getOrDefault(cell, List.of());
    }
    public NearestLandformSearch.Result search(NearestLandformSearch.Query query, BooleanSupplier cancelled) {
        requireLive();
        if (query == null) throw new IllegalArgumentException("Missing native directory query");
        requireSearchLabel(query.label());
        if (cancelled == null) throw new IllegalArgumentException("Missing cancellation signal");
        // A conservative square-cover proof prevents a partial survey claiming
        // "nearest"/"not found" across any unapproved terrain. It may reject a
        // circle that fits but whose bounding square does not; it never lies.
        requireCovered(query);
        return new NearestLandformSearch(settings.searchCellSize()).search(query, this::targets, cancelled);
    }
    public void requireSearchLabel(String label) {
        requireLive();
        if (!SUPPORTED_LABELS.contains(label) && (peakRidgeSupports.isEmpty() || !PEAK_RIDGE_LABELS.contains(label)))
            throw new IllegalArgumentException("原生目录尚未实现此类观测判定，不能报告不存在：" + label);
    }

    /** Largest integer radius fully surveyed here; zero means even a one-block query is uncovered. */
    public int defaultRadius(double x, double z, int maximumRadius) {
        return defaultRadius(x,z,maximumRadius,"geolab:summit");
    }
    public int defaultRadius(double x, double z, int maximumRadius, String label) {
        requireLive();
        requireSearchLabel(label);
        // Validate coordinates and limits using the same public query contract.
        new NearestLandformSearch.Query(x, z, maximumRadius, label, 1);
        int low = 0, high = maximumRadius;
        while (low < high) {
            int middle = low + (high - low + 1) / 2;
            if (covered(new NearestLandformSearch.Query(x, z, middle, label, 1))) low = middle;
            else high = middle - 1;
        }
        return low;
    }
    private void requireCovered(NearestLandformSearch.Query q) {
        if (!covered(q))
            throw new IllegalStateException("Search crosses unapproved/unsurveyed support; no nearest or absence claim");
    }
    private boolean covered(NearestLandformSearch.Query q) {
        if (q == null) throw new IllegalArgumentException("Missing native directory query");
        double left = q.x() - q.radius(), right = q.x() + q.radius();
        double bottom = q.z() - q.radius(), top = q.z() + q.radius();
        // Native binding already proves disjoint rectangular supports. Their
        // exact clipped area therefore proves square coverage in one pass.
        // Decimal arithmetic prevents a tiny uncovered gap rounding to full
        // area; no epsilon or boundary-wall extrapolation is admitted.
        java.math.BigDecimal area = java.math.BigDecimal.ZERO;
        for (var b : PEAK_RIDGE_LABELS.contains(q.label()) ? peakRidgeSupports : supports) {
            double x0 = Math.max(left, b.minX()), x1 = Math.min(right, (long) b.minX() + b.width());
            double z0 = Math.max(bottom, b.minZ()), z1 = Math.min(top, (long) b.minZ() + b.depth());
            if (x0 < x1 && z0 < z1) area = area.add(span(x0, x1).multiply(span(z0, z1)));
        }
        return area.compareTo(span(left, right).multiply(span(bottom, top))) == 0;
    }
    private static java.math.BigDecimal span(double start, double end) {
        return java.math.BigDecimal.valueOf(end).subtract(java.math.BigDecimal.valueOf(start));
    }
    private void requireLive() {
        provider.withApprovalRead(() -> {
            var read = provider.consume(world, contract);
            if (read.status() != ApprovedPlanProvider.ReadStatus.APPROVED
                    || !approval.equals(read.plan().orElseThrow().approvalFingerprint()))
                throw new IllegalStateException("Native observation catalogue requires the same live approval");
            return null;
        });
    }
    private static String digest(String... values) {
        try {
            var md = MessageDigest.getInstance("SHA-256");
            for (String value : values) {
                byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
                md.update(java.nio.ByteBuffer.allocate(4).putInt(bytes.length).array()); md.update(bytes);
            }
            return HexFormat.of().formatHex(md.digest());
        } catch (NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }
}
