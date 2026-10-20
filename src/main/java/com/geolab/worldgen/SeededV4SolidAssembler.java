package com.geolab.worldgen;

import com.geolab.worldgen.metre.MetreDebrisBatchCompiler;
import com.geolab.worldgen.metre.MetreDebrisDetachment;
import com.geolab.worldgen.metre.MetreDebrisGeometry;
import com.geolab.worldgen.metre.MetreErosionInventory;
import com.geolab.worldgen.metre.MetreGenerationEvents;
import com.geolab.worldgen.metre.MetreAncientIceHistory;
import com.geolab.worldgen.metre.MetreInheritedDepositCompiler;
import com.geolab.worldgen.metre.MetreDepositProfiles;
import com.geolab.worldgen.metre.MetreRelictTongueCompiler;
import com.geolab.worldgen.metre.MetreRegionalEnvironment;
import com.geolab.worldgen.metre.SpatialMetreMaterialLedger;
import com.geolab.worldgen.metre.StagedMetrePatch;
import java.util.List;
import java.util.Optional;
import static com.geolab.worldgen.metre.MetreDebrisGeometry.*;

/** Seed-stable proposal layer for the native solid-process compilers. */
public final class SeededV4SolidAssembler {
    private static final int SCAN_STEP = 16;
    private static final int SOURCE_HALF_LENGTH = 4;
    private static final int SOURCE_HALF_WIDTH = 3;
    private static final int RECEIVER_DISTANCE = 16;
    private static final int RELICT_SCAN_STEP = 8;
    private static final int MAX_RELICT_PROPOSALS = 4;

    private SeededV4SolidAssembler() {}

    public enum SolidModule { DEBRIS, ANCIENT_ICE, RELICT_TONGUE, SUBSTRATE }
    public record ModuleDiagnostic(SolidModule module, int acceptedCandidates, List<String> rejections) {
        public ModuleDiagnostic { rejections = List.copyOf(rejections); }
    }

    public record Result(StagedMetrePatch dry, SpatialMetreMaterialLedger materials,
                         List<MetreErosionInventory.Source> sources,
                         Optional<MetreDebrisBatchCompiler.Result> debris,
                         Optional<MetreInheritedDepositCompiler.Result> ancientIce,
                         Optional<MetreRelictTongueCompiler.Result> relictTongue,
                         SolidModule selectedModule, List<ModuleDiagnostic> compiledDiagnostics,
                         Optional<MetreGenerationEvents.Lineage> eventLineage,
                         List<String> rejectedProposals, List<String> unavailableEvidence) {
        public Result {
            java.util.Objects.requireNonNull(dry);
            java.util.Objects.requireNonNull(materials);
            sources = List.copyOf(sources);
            java.util.Objects.requireNonNull(debris);
            java.util.Objects.requireNonNull(ancientIce);
            java.util.Objects.requireNonNull(relictTongue);
            java.util.Objects.requireNonNull(selectedModule);
            compiledDiagnostics = List.copyOf(compiledDiagnostics);
            java.util.Objects.requireNonNull(eventLineage);
            rejectedProposals = List.copyOf(rejectedProposals);
            unavailableEvidence = List.copyOf(unavailableEvidence);
            if (!materials.binds(dry)) throw new IllegalArgumentException("Final material ledger must bind the returned dry patch");
        }
    }

    /** Builds and compiles only proposals supported by the supplied frozen geometry and fields. */
    public static Result assemble(MetreRegionalEnvironment common, StagedMetrePatch dry,
                                  ScientificGenerationOptions options, long seed) {
        return assembleSelected(common,dry,options,seed,assignedModule(seed,dry.bounds(),options));
    }

    /** New-model entry: selection is supplied by measured eligibility, never
     * the legacy global-slot cycle. The native proposal/compiler checks still apply. */
    public static Result assembleEligible(MetreRegionalEnvironment common,StagedMetrePatch dry,
            ScientificGenerationOptions options,long seed,SolidModule eligible){
        java.util.Objects.requireNonNull(eligible);
        var module=switch(eligible){case DEBRIS->ScientificGenerationOptions.Module.DEBRIS;
            case ANCIENT_ICE->ScientificGenerationOptions.Module.ANCIENT_ICE;
            case RELICT_TONGUE->ScientificGenerationOptions.Module.RELICT_TONGUE;case SUBSTRATE->null;};
        if(module!=null&&!options.enabled(module))throw new IllegalArgumentException("Eligible solid module is disabled");
        return assembleSelected(common,dry,options,seed,eligible);
    }

    private static Result assembleSelected(MetreRegionalEnvironment common, StagedMetrePatch dry,
                                  ScientificGenerationOptions options, long seed,SolidModule assigned) {
        return assembleSelected(common,dry,options,seed,assigned,false);
    }
    /** V3 physical-domain ice proposal. Bank scars do not cut the inherited
     * parent channel; dimensions still come from joint/rock/ice fields. */
    public static Result assembleRegionalIce(MetreRegionalEnvironment common,StagedMetrePatch dry,
            ScientificGenerationOptions options,long seed) {
        if(!options.enabled(ScientificGenerationOptions.Module.ANCIENT_ICE))throw new IllegalArgumentException("Ancient ice disabled");
        return assembleSelected(common,dry,options,seed,SolidModule.ANCIENT_ICE,true);
    }
    private static Result assembleSelected(MetreRegionalEnvironment common,StagedMetrePatch dry,
            ScientificGenerationOptions options,long seed,SolidModule assigned,boolean bankIce) {
        java.util.Objects.requireNonNull(common);
        java.util.Objects.requireNonNull(dry);
        java.util.Objects.requireNonNull(options);
        if (options.revision() != 4 || common.seed() != seed
                || dry.lineage().isEmpty()
                || !dry.lineage().orElseThrow().environment().fingerprint().equals(common.fingerprint())) {
            throw new IllegalArgumentException("Solid assembly requires matching seeded V4 common and dry evidence");
        }

        var bounds = dry.bounds();
        common.requireSupport(bounds);
        long columns = Math.multiplyExact((long) bounds.width(), bounds.depth());
        var substrate = List.of(new SpatialMetreMaterialLedger.Entry("minecraft:stone",
                common.fingerprint() + "/observed-substrate", columns, columns));
        var baseline = SpatialMetreMaterialLedger.forPatch(dry, substrate);
        var unavailable = new java.util.ArrayList<String>();
        if (!options.enabled(ScientificGenerationOptions.Module.ANCIENT_ICE)) unavailable.add("ANCIENT_ICE disabled by generation options");
        if (!options.enabled(ScientificGenerationOptions.Module.RELICT_TONGUE)) unavailable.add("RELICT_TONGUE disabled by generation options");
        var debrisProposal = assigned == SolidModule.DEBRIS
                ? findDebrisProposal(common, dry, seed) : Optional.<DebrisProposal>empty();
        var relictProposals = assigned == SolidModule.RELICT_TONGUE
                ? findRelictProposals(common, dry, seed) : List.<DebrisProposal>of();
        Optional<MetreDebrisBatchCompiler.Result> debrisResult = Optional.empty();
        var rejected = new java.util.ArrayList<String>();
        if (assigned == SolidModule.DEBRIS && debrisProposal.isPresent()) {
            var candidate = debrisProposal.orElseThrow();
            try {
                var source = candidate.source();
                var body = new MetreDebrisBatchCompiler.Body(candidate.bodyId(), dry.witness().patchFingerprint(),
                        MetreDebrisGeometry.Shape.CONE, candidate.thickness(), .25,
                        SpatialMetreMaterialLedger.DepositMaterial.COBBLESTONE,
                        List.of(new MetreDebrisBatchCompiler.Feed(source.id(), candidate.receiver())),
                        Optional.empty(), 0, candidate.maximumArrivalGradient());
                var export = findDebrisPort(common, dry, source.id(), source.scar().centre());
                var request = new MetreDebrisBatchCompiler.Request(List.of(source), List.of(body),
                        export.stream().toList(), substrate,
                        Math.toIntExact(columns), 1, 1, area(candidate.source().scar().bounds()), columns,
                        Math.max(bounds.width(), bounds.depth()), Math.max(1L, Math.multiplyExact(columns, 8)));
                var compiled = MetreDebrisBatchCompiler.compile(dry, request);
                if (compiled.balances().values().stream().anyMatch(balance -> balance.unplacedSolid() != 0)) {
                    rejected.add("debris: compiler left measured stock unplaced without an observed downhill export");
                } else {
                    debrisResult = Optional.of(compiled);
                }
            } catch (IllegalArgumentException | IllegalStateException failure) {
                rejected.add("debris: " + candidate.id() + ": " + failure.getMessage());
            }
        } else if (assigned == SolidModule.DEBRIS) {
            rejected.add("debris: NO_REASONABLE_MEASURED_PROPOSAL");
        }
        Optional<MetreInheritedDepositCompiler.Result> iceResult = Optional.empty();
        if (assigned == SolidModule.ANCIENT_ICE) {
            try {
                iceResult = Optional.of(compileAncientIce(common, dry, seed,bankIce));
                rejected.addAll(iceResult.orElseThrow().withheldBodies().stream().map(reason->"ancient-ice body: "+reason).toList());
            } catch (IllegalArgumentException | IllegalStateException rejectedIce) {
                rejected.add("ancient-ice: " + rejectedIce.getMessage());
            }
        }
        Optional<MetreRelictTongueCompiler.Result> relictResult = Optional.empty();
        if (assigned == SolidModule.RELICT_TONGUE) {
            if (relictProposals.isEmpty()) {
                rejected.add("relict-tongue: NO_MEASURED_CONFINED_NONRISING_FEEDER");
            } else {
                for (var candidate : relictProposals) {
                    try {
                        var compiled = validateAcceptedRelict(compileRelict(common, dry, seed, candidate));
                        relictResult = Optional.of(compiled);
                        break;
                    } catch (IllegalArgumentException | IllegalStateException relictFailure) {
                        rejected.add("relict-tongue: " + candidate.id() + ": " + relictFailure.getMessage());
                    }
                }
            }
        }
        SolidModule selected = debrisResult.isPresent() ? SolidModule.DEBRIS
                : iceResult.isPresent() ? SolidModule.ANCIENT_ICE
                : relictResult.isPresent() ? SolidModule.RELICT_TONGUE : SolidModule.SUBSTRATE;
        var diagnostics = diagnostics(options, assigned, debrisResult, iceResult, relictResult, rejected);
        return switch (selected) {
            case ANCIENT_ICE -> {
                var compiled = iceResult.orElseThrow();
                yield new Result(compiled.dry(), compiled.materials(), compiled.history().inventory().sources(),
                        Optional.empty(), iceResult, Optional.empty(), selected, diagnostics,
                        Optional.of(compiled.materialTrace()), rejected, unavailable);
            }
            case RELICT_TONGUE -> {
                var compiled = relictResult.orElseThrow();
                yield new Result(compiled.dry(), compiled.materials(), compiled.source().inventory().sources(),
                        Optional.empty(), Optional.empty(), relictResult, selected, diagnostics,
                        Optional.of(compiled.materialTrace()), rejected, unavailable);
            }
            case DEBRIS -> {
                var compiled = debrisResult.orElseThrow();
                yield new Result(compiled.dry(), compiled.materials(), compiled.detachment().inventory().sources(),
                        debrisResult, Optional.empty(), Optional.empty(), selected, diagnostics,
                        compiled.eventTree(), rejected, unavailable);
            }
            case SUBSTRATE -> new Result(dry, baseline, List.of(), Optional.empty(), Optional.empty(), Optional.empty(),
                    selected, diagnostics, dry.lineage(), rejected, unavailable);
        };
    }

    private static SolidModule assignedModule(long seed, StagedMetrePatch.Bounds bounds,
                                              ScientificGenerationOptions options) {
        var region = SeededV4RegionAddressing.regionAt(bounds.minX(), bounds.minZ());
        var regionBounds = SeededV4RegionAddressing.support(region);
        int localSlot = Math.min(9, Math.toIntExact(((long) bounds.minX() - regionBounds.minX() + 1) * 10
                - 1) / regionBounds.width());
        long globalSlot = (((long) region.z() * 1_000_003L + region.x()) * 10) + localSlot;
        var eligible = new java.util.ArrayList<SolidModule>();
        if (options.enabled(ScientificGenerationOptions.Module.DEBRIS)) eligible.add(SolidModule.DEBRIS);
        if (options.enabled(ScientificGenerationOptions.Module.ANCIENT_ICE)) eligible.add(SolidModule.ANCIENT_ICE);
        if (options.enabled(ScientificGenerationOptions.Module.RELICT_TONGUE)) eligible.add(SolidModule.RELICT_TONGUE);
        eligible.add(SolidModule.SUBSTRATE);
        int selected = (int) Math.floorMod(Math.floorMod(globalSlot, eligible.size())
                + Math.floorMod(seed, eligible.size()), eligible.size());
        return eligible.get(selected);
    }

    private static List<ModuleDiagnostic> diagnostics(ScientificGenerationOptions options,
            SolidModule assigned,
            Optional<MetreDebrisBatchCompiler.Result> debris,
            Optional<MetreInheritedDepositCompiler.Result> ice,
            Optional<MetreRelictTongueCompiler.Result> relict, List<String> rejected) {
        var out = new java.util.ArrayList<ModuleDiagnostic>();
        out.add(diagnostic(SolidModule.DEBRIS, options.enabled(ScientificGenerationOptions.Module.DEBRIS),
                assigned == SolidModule.DEBRIS && debris.isPresent(), assigned, rejected, "debris:"));
        out.add(diagnostic(SolidModule.ANCIENT_ICE, options.enabled(ScientificGenerationOptions.Module.ANCIENT_ICE),
                assigned == SolidModule.ANCIENT_ICE && ice.isPresent(), assigned, rejected, "ancient-ice:"));
        var relictDiagnostic = diagnostic(SolidModule.RELICT_TONGUE,
                options.enabled(ScientificGenerationOptions.Module.RELICT_TONGUE),
                assigned == SolidModule.RELICT_TONGUE && relict.isPresent(), assigned, rejected, "relict-tongue:");
        if (assigned == SolidModule.RELICT_TONGUE && relict.isEmpty()) {
            var reasons = new java.util.ArrayList<>(relictDiagnostic.rejections());
            if (reasons.isEmpty()) reasons.add("NO_ACCEPTED_CONFINED_NONRISING_FEEDER");
            relictDiagnostic = new ModuleDiagnostic(SolidModule.RELICT_TONGUE, 0, reasons);
        }
        out.add(relictDiagnostic);
        out.add(new ModuleDiagnostic(SolidModule.SUBSTRATE,
                assigned == SolidModule.SUBSTRATE ? 1 : 0,
                assigned == SolidModule.SUBSTRATE ? List.of() : List.of("not assigned to this global slot")));
        return List.copyOf(out);
    }

    private static ModuleDiagnostic diagnostic(SolidModule module, boolean enabled, boolean delivered,
                                                SolidModule assigned,
                                                List<String> rejected, String prefix) {
        if (!enabled) return new ModuleDiagnostic(module, 0, List.of("disabled by generation options"));
        if (assigned != module) return new ModuleDiagnostic(module, 0, List.of("not assigned to this global slot"));
        if (delivered) return new ModuleDiagnostic(module, 1, List.of());
        var reasons = rejected.stream().filter(r -> r.startsWith(prefix)).map(r -> r.substring(prefix.length()).trim()).toList();
        return new ModuleDiagnostic(module, 0, reasons.isEmpty() ? List.of("NO_ACCEPTED_CANDIDATE") : reasons);
    }

    private record DebrisProposal(String id, String bodyId, MetreDebrisDetachment.Proposal source,
                                  Footprint receiver, double thickness, double maximumArrivalGradient) {}

    private static Optional<DebrisProposal> findDebrisProposal(MetreRegionalEnvironment common,
                                                               StagedMetrePatch dry, long seed) {
        var b = dry.bounds();
        int margin = SOURCE_HALF_LENGTH + RECEIVER_DISTANCE + SOURCE_HALF_WIDTH + 2;
        int minX = b.minX() + margin, maxX = b.minX() + b.width() - margin;
        int minZ = b.minZ() + margin, maxZ = b.minZ() + b.depth() - margin;
        DebrisProposal best = null;
        double bestScore = Double.NEGATIVE_INFINITY;
        for (int z = minZ; z <= maxZ; z += SCAN_STEP) for (int x = minX; x <= maxX; x += SCAN_STEP) {
            var sourceCentre = new Point(x, z);
            double sourceY = dry.stagedHeight(x, z);
            int dx = 0, dz = 0;
            double receiverY = sourceY;
            for (int[] direction : new int[][]{{-1, 0}, {0, -1}, {0, 1}, {1, 0}}) {
                int tx = x + direction[0] * RECEIVER_DISTANCE;
                int tz = z + direction[1] * RECEIVER_DISTANCE;
                double y = dry.stagedHeight(tx, tz);
                if (y < receiverY) { receiverY = y; dx = direction[0]; dz = direction[1]; }
            }
            double fall = sourceY - receiverY;
            if (fall < 2.0) continue;
            double sourceRelief = sourceY - Math.min(
                    dry.stagedHeight(x - SOURCE_HALF_LENGTH, z), dry.stagedHeight(x + SOURCE_HALF_LENGTH, z));
            if (sourceRelief < 1.0) continue;
            double axis = Math.atan2(dz, dx);
            var scar = new Footprint(sourceCentre, axis, SOURCE_HALF_LENGTH, SOURCE_HALF_WIDTH, Shape.SOURCE_SCAR);
            var receiver = new Footprint(new Point(x + dx * RECEIVER_DISTANCE, z + dz * RECEIVER_DISTANCE),
                    axis, 4, 2.5, Shape.CONE);
            if (!contains(b, scar.bounds()) || !contains(b, receiver.bounds())
                    || overlaps(scar.bounds(), receiver.bounds())) continue;
            double thickness = Math.min(1.5, Math.max(.5, fall * .08));
            double score = fall + Math.min(sourceRelief, 8) * .25 + stable(seed, x, z) * .01;
            if (score <= bestScore) continue;
            String id = "seeded-debris/" + common.fingerprint().substring(0, 12) + "/" + x + "/" + z;
            String measurement = "frozen dry relief=" + Double.toString(sourceRelief)
                    + "m; downhill fall=" + Double.toString(fall) + "m over " + RECEIVER_DISTANCE + "m";
            var source = new MetreDebrisDetachment.Proposal(id, dry.witness().patchFingerprint(),
                    measurement, scar, Math.min(2.0, Math.max(1.0, sourceRelief * .25)), Optional.empty());
            best = new DebrisProposal(id, id + "/cone", source, receiver, thickness,
                    Math.max(1.0, fall / RECEIVER_DISTANCE * 2));
            bestScore = score;
        }
        return Optional.ofNullable(best);
    }

    private static double stable(long seed, int x, int z) {
        long h = seed ^ ((long) x * 0x9E3779B97F4A7C15L) ^ ((long) z * 0xC2B2AE3D27D4EB4FL);
        h ^= h >>> 33; h *= 0xff51afd7ed558ccdl; h ^= h >>> 33;
        return (h & 0xffffL) / 65535.0;
    }

    private record IceAxis(int dx, int dz, int startX, int startZ, int endX, int endZ,
                           double fall, List<MetreDepositProfiles.Section> oldProfile,
                           List<MetreDepositProfiles.Section> youngProfile) {}

    private static MetreInheritedDepositCompiler.Result compileAncientIce(MetreRegionalEnvironment common,
                                                                          StagedMetrePatch dry, long seed,boolean bankIce) {
        var b = dry.bounds();
        int columns = Math.toIntExact(area(b));
        var axis = findIceAxis(common, dry, seed).orElseThrow(() -> new IllegalStateException("NO_MEASURED_DOWNHILL_ICE_AXIS"));
        double iceSurface = Math.max(dry.witness().maxSurface(),
                common.height(axis.endX() + axis.dx(), axis.endZ() + axis.dz())) + 8;
        common.requireNatural(iceSurface);
        long oldYears = 12000 + Math.floorMod(seed ^ axis.startX() * 31L ^ axis.startZ(), 5000);
        long retreatYears = 7000 + Math.floorMod(seed ^ axis.endX() * 17L ^ axis.endZ(), 3000);
        if (retreatYears >= oldYears) retreatYears = oldYears - 1;
        String historyEvidence = "seeded virtual palaeo-model; downhill dry axis measured from frozen surface; ice envelope "
                + common.fingerprint().substring(0, 16) + "; seed=" + seed;
        var epochs = List.of(
                new MetreAncientIceHistory.Epoch("v4-old-" + axis.startX() + "-" + axis.startZ(), oldYears,
                        axis.oldProfile().stream().map(s -> new MetreDepositProfiles.Section(s.centre(), s.halfWidth(), iceSurface)).toList(),
                        historyEvidence + "; older extent"),
                new MetreAncientIceHistory.Epoch("v4-retreat-" + axis.endX() + "-" + axis.endZ(), retreatYears,
                        axis.youngProfile().stream().map(s -> new MetreDepositProfiles.Section(s.centre(), s.halfWidth() * .72, iceSurface)).toList(),
                        historyEvidence + "; later retreat with narrowed and shortened envelope"));

        int axisLength = Math.abs(axis.endX() - axis.startX()) + Math.abs(axis.endZ() - axis.startZ());
        int sourceOffset = Math.max(4, Math.min(48, axisLength / 3));
        if(bankIce)sourceOffset=Math.max(4,axisLength/2);
        int sx = axis.startX() + axis.dx() * sourceOffset, sz = axis.startZ() + axis.dz() * sourceOffset;
        if(bankIce){sx-=axis.dz()*9;sz+=axis.dx()*9;}
        double joint = common.sampleBeforeExposureAtHeight(sx,dry.stagedHeight(sx,sz),sz).jointDensity();
        double resistance = common.sampleBeforeExposureAtHeight(sx,dry.stagedHeight(sx,sz),sz).rockResistance();
        double cutDepth = Math.min(6.0, (2.0 + Math.min(2.0, axis.fall() * .04) + 1.8 * joint)
                * (1.15 - .3 * resistance));
        double iceAxis = Math.atan2(axis.dz(), axis.dx());
        var scar = new Footprint(new Point(sx, sz), iceAxis, 3, 2, Shape.SOURCE_SCAR);
        var removals = new java.util.ArrayList<MetreAncientIceHistory.Removal>();
        var sb = scar.bounds();
        for (int z = sb.minZ(); z < sb.minZ() + sb.depth(); z++) for (int x = sb.minX(); x < sb.minX() + sb.width(); x++) {
            double weight = scar.weight(x, z);
            if (weight <= 0) continue;
            double before = dry.stagedHeight(x, z);
            double after = before - com.geolab.worldgen.geology.GeologicalErosion.proposedBeforeExposure(common,x,z,before,cutDepth*weight);
            if (Math.floor(before) > Math.floor(after)) removals.add(new MetreAncientIceHistory.Removal(new Point(x, z), before, after));
        }
        if (removals.isEmpty()) throw new IllegalStateException("NO_BLOCK_RESOLVED_GLACIAL_SOURCE");
        String epochId = epochs.get(0).id();
        var source = new MetreAncientIceHistory.SourceProposal("v4-glacial-source-" + sx + "-" + sz, epochId,
                removals, SpatialMetreMaterialLedger.DepositMaterial.ANDESITE,
                historyEvidence + "; independently measured joint-controlled removal=" + Double.toString(cutDepth) + "m");
        var frozen = MetreAncientIceHistory.freeze(dry, epochs, List.of(source), columns, 2, 1,
                Math.addExact(Math.multiplyExact((long) columns, axis.oldProfile().size() + axis.youngProfile().size() + 2L), 100_000));

        int ex = axis.endX() - axis.dx() * 4, ez = axis.endZ() - axis.dz() * 4;
        int px = -axis.dz(), pz = axis.dx();
        var profile = List.of(
                new MetreDepositProfiles.Section(new Point(ex - px * 3, ez - pz * 3), 2, 1.25),
                new MetreDepositProfiles.Section(new Point(ex + px * 3, ez + pz * 3), 2, 1.25));
        var body = new MetreInheritedDepositCompiler.Body("v4-old-terminal-moraine", source.id(), epochId,
                MetreInheritedDepositCompiler.Kind.TERMINAL_MORAINE, profile, .2,
                new MetreInheritedDepositCompiler.Fabric(.25, .5, .25), 5,
                historyEvidence + "; seed-addressed simulated terminal deposit at measured old ice margin");
        var portInside = new Point(axis.endX(), axis.endZ());
        var portOutside = new Point(portInside.x() + axis.dx(), portInside.z() + axis.dz());
        var port = new MetreInheritedDepositCompiler.ExportPort(source.id(), epochId, portInside, portOutside,
                iceSurface, common.height(portOutside.x(), portOutside.z()),
                historyEvidence + "; observed frozen common-field boundary and occupied model ice");
        return MetreInheritedDepositCompiler.compile(frozen, List.of(body), List.of(port), columns, 1,
                Math.addExact(b.width(), b.depth()), Math.multiplyExact((long) columns, 512));
    }

    private static MetreRelictTongueCompiler.Result compileRelict(MetreRegionalEnvironment common,
                                                                  StagedMetrePatch dry, long seed,
                                                                  DebrisProposal candidate) {
        var b = dry.bounds();
        int columns = Math.toIntExact(area(b));
        var detached = MetreDebrisDetachment.freeze(dry, List.of(candidate.source()), 1, columns,
                area(candidate.source().scar().bounds()));
        var centre = candidate.receiver().centre();
        int dx = (int)Math.round(Math.cos(candidate.receiver().axisRadians()));
        int dz = (int)Math.round(Math.sin(candidate.receiver().axisRadians()));
        if (dx == 0 && dz == 0) throw new IllegalStateException("NO_MEASURED_RELICT_AXIS");
        int px = -dz, pz = dx;
        var profile = new java.util.ArrayList<MetreDepositProfiles.Section>();
        double minWallRelief = Double.POSITIVE_INFINITY;
        double lastY = Double.POSITIVE_INFINITY;
        double maxThickness = 0;
        for (int i = 0; i < 5; i++) {
            int x = centre.x() + dx * i * 3, z = centre.z() + dz * i * 3;
            if (!contains(b, new Point(x, z))) throw new IllegalStateException("RELICT_PROFILE_OUTSIDE_SUPPORT");
            double bed = dry.stagedHeight(x, z);
            if (bed > lastY + 1e-9) throw new IllegalStateException("NO_NONRISING_RELICT_AXIS_IN_DRY_MEASUREMENTS");
            lastY = bed;
            double thickness = .7 + stable(seed ^ 0x51ed2705L, x, z) * .8;
            maxThickness = Math.max(maxThickness, thickness);
            profile.add(new MetreDepositProfiles.Section(new Point(x, z), 2, thickness));
            for (int side : new int[]{-1, 1}) {
                int wx = x + px * side * 2, wz = z + pz * side * 2;
                if (!contains(b, new Point(wx, wz))) throw new IllegalStateException("RELICT_CONFINEMENT_OUTSIDE_SUPPORT");
                minWallRelief = Math.min(minWallRelief, dry.stagedHeight(wx, wz) - bed);
            }
        }
        double confinement = minWallRelief - maxThickness;
        if (confinement <= 0) throw new IllegalStateException("NO_MEASURED_RELICT_CONFINEMENT");

        var climate = common.sample(centre.x(), centre.z());
        double cooling = 1 + stable(seed ^ 0x9E3779B97F4A7C15L, centre.x(), centre.z()) * 8;
        double formerTemperature = climate.temperatureC() - cooling;
        int frozenYears = 2 + (int) Math.floor(stable(seed, centre.x(), centre.z()) * 2999);
        double displacement = Math.max(.5, dry.stagedHeight(profile.get(0).centre().x(), profile.get(0).centre().z())
                - dry.stagedHeight(profile.get(4).centre().x(), profile.get(4).centre().z())
                + climate.jointDensity() * 2);
        double groundIce = Math.min(.35, Math.max(.05, .1 + climate.snowSupply() * .25
                + stable(seed ^ 0xC2B2AE3D27D4EB4FL, centre.x(), centre.z()) * .05));
        var history = new MetreRelictTongueCompiler.CreepHistory("seeded-former-permafrost-" + centre.x() + "-" + centre.z(),
                formerTemperature, frozenYears, displacement, groundIce, true,
                "virtual history: common present temperature=" + climate.temperatureC() + "C; seed-addressed palaeo-cooling="
                        + cooling + "C; inactive ice-free state is an explicit recipe assumption");
        var body = new MetreRelictTongueCompiler.Body("seeded-relict-tongue-" + centre.x() + "-" + centre.z(),
                candidate.source().id(), profile, .4, confinement, history);
        var port = findRelictPort(common, detached.dry(), candidate.source().id());
        return MetreRelictTongueCompiler.compile(detached, List.of(body), port.stream().toList(), columns, 1,
                Math.addExact(b.width(), b.depth()), Math.multiplyExact((long) columns, 512));
    }

    private static List<DebrisProposal> findRelictProposals(MetreRegionalEnvironment common,
                                                              StagedMetrePatch dry, long seed) {
        var b = dry.bounds();
        int margin = RECEIVER_DISTANCE + SOURCE_HALF_LENGTH + SOURCE_HALF_WIDTH + 4;
        int minX = Math.toIntExact(Math.floorDiv((long)b.minX() + margin + RELICT_SCAN_STEP - 1,
                RELICT_SCAN_STEP) * RELICT_SCAN_STEP), maxX = b.minX() + b.width() - margin;
        int minZ = Math.toIntExact(Math.floorDiv((long)b.minZ() + margin + RELICT_SCAN_STEP - 1,
                RELICT_SCAN_STEP) * RELICT_SCAN_STEP), maxZ = b.minZ() + b.depth() - margin;
        var proposals = new java.util.ArrayList<DebrisProposal>();
        int[][] directions = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int z = minZ; z <= maxZ; z += RELICT_SCAN_STEP) {
            for (int x = minX; x <= maxX; x += RELICT_SCAN_STEP) {
                for (int[] direction : directions) for (int feederSide : new int[]{-1, 1}) {
                    int dx = direction[0], dz = direction[1];
                    int receiverX = x + dx * RECEIVER_DISTANCE, receiverZ = z + dz * RECEIVER_DISTANCE;
                    var feeder = new Point(x - dz * feederSide * 8, z + dx * feederSide * 8);
                    double cooling = 1 + stable(seed ^ 0x9E3779B97F4A7C15L, receiverX, receiverZ) * 8;
                    if (common.sample(receiverX, receiverZ).temperatureC() - cooling >= 0) continue;
                    double sourceY = dry.stagedHeight(feeder.x(), feeder.z());
                    double firstBed = dry.stagedHeight(receiverX, receiverZ);
                    if (sourceY - firstBed < 1.0) continue;
                    double lastBed = firstBed;
                    double minimumWallRelief = Double.POSITIVE_INFINITY;
                    boolean validAxis = true;
                    for (int section = 0; section < 5; section++) {
                        int px = receiverX + dx * section * 3, pz = receiverZ + dz * section * 3;
                        if (!contains(b, new Point(px, pz))) { validAxis = false; break; }
                        double bed = dry.stagedHeight(px, pz);
                        if (bed > lastBed + 1e-9) { validAxis = false; break; }
                        lastBed = bed;
                        int sideX = -dz * 2, sideZ = dx * 2;
                        for (int side : new int[]{-1, 1}) {
                            int wx = px + sideX * side, wz = pz + sideZ * side;
                            if (!contains(b, new Point(wx, wz))) { validAxis = false; break; }
                            minimumWallRelief = Math.min(minimumWallRelief, dry.stagedHeight(wx, wz) - bed);
                        }
                        if (!validAxis) break;
                    }
                    double maximumThickness = 1.5;
                    if (!validAxis || minimumWallRelief <= maximumThickness) continue;
                    double fall = sourceY - lastBed;
                    if (fall < 2.0) continue;

                    double axis = Math.atan2(dz, dx);
                    var scar = new Footprint(feeder, Math.atan2(receiverZ - feeder.z(), receiverX - feeder.x()), SOURCE_HALF_LENGTH,
                            SOURCE_HALF_WIDTH, Shape.SOURCE_SCAR);
                    var receiver = new Footprint(new Point(receiverX, receiverZ), axis, 4, 2.5,
                            Shape.CONFINED_TONGUE);
                    if (!contains(b, scar.bounds()) || !contains(b, receiver.bounds())) continue;
                    String id = "seeded-relict-feeder/" + common.fingerprint().substring(0, 12) + "/" + feeder.x() + "/" + feeder.z();
                    double joint = common.sample(x, z).jointDensity();
                    double measuredCut = Math.min(2.0, Math.max(0.75, fall * 0.2 + joint * 0.5));
                    var source = new MetreDebrisDetachment.Proposal(id, dry.witness().patchFingerprint(),
                            "measured upstream-to-trough fall=" + Double.toString(fall)
                                    + "m; source cut proxy=" + Double.toString(measuredCut) + "m",
                            scar, measuredCut, Optional.empty());
                    double confinement = minimumWallRelief - maximumThickness;
                    double score = confinement + fall * .05 + stable(seed, x, z) * .001;
                    proposals.add(new DebrisProposal(id, id + "/confined-tongue", source, receiver,
                            maximumThickness, Math.max(1.0, fall / (RECEIVER_DISTANCE + 12) * 2)));
                }
            }
        }
        proposals.sort(java.util.Comparator.<DebrisProposal>comparingDouble(candidate ->
                relictProposalScore(dry, candidate, seed)).reversed().thenComparing(DebrisProposal::id));
        return List.copyOf(proposals.subList(0, Math.min(MAX_RELICT_PROPOSALS, proposals.size())));
    }

    private static double relictProposalScore(StagedMetrePatch dry, DebrisProposal candidate, long seed) {
        var source = candidate.source().scar().centre();
        var receiver = candidate.receiver().centre();
        double fall = dry.stagedHeight(source.x(), source.z()) - dry.stagedHeight(receiver.x(), receiver.z());
        return fall + stable(seed ^ 0x51ed2705L, source.x(), source.z()) * .01;
    }

    private static MetreRelictTongueCompiler.Result validateAcceptedRelict(
            MetreRelictTongueCompiler.Result result) {
        if (result.bodies().isEmpty() || result.observations().size() != result.bodies().size()
                || result.materials().deposits().stream().noneMatch(deposit -> deposit.id().endsWith("/relict-debris"))
                || result.balances().values().stream().noneMatch(balance -> balance.bodySolid() > 0)
                || !result.materialTrace().contains(MetreGenerationEvents.Stage.PERMAFROST_CREEP_HISTORY)
                || !result.materialTrace().contains(MetreGenerationEvents.Stage.MATERIAL_SETTLEMENT)
                || !result.materialTrace().current().artifactFingerprint().equals(result.materials().fingerprint())) {
            throw new IllegalStateException("Relict compiler returned no fully witnessed accepted tongue");
        }
        return result;
    }

    private static Optional<MetreRelictTongueCompiler.Port> findRelictPort(MetreRegionalEnvironment common,
                                                                           StagedMetrePatch dry, String sourceId) {
        var b = dry.bounds();
        MetreRelictTongueCompiler.Port best = null;
        double bestY = Double.POSITIVE_INFINITY;
        for (int i = 0; i < Math.max(b.width(), b.depth()); i += SCAN_STEP) {
            for (int side : new int[]{-1, 1}) {
                var xPort = side < 0 ? new Point(b.minX(), b.minZ() + Math.min(i, b.depth() - 1))
                        : new Point(b.minX() + b.width() - 1, b.minZ() + Math.min(i, b.depth() - 1));
                var xOut = new Point(xPort.x() + side, xPort.z());
                var zPort = side < 0 ? new Point(b.minX() + Math.min(i, b.width() - 1), b.minZ())
                        : new Point(b.minX() + Math.min(i, b.width() - 1), b.minZ() + b.depth() - 1);
                var zOut = new Point(zPort.x(), zPort.z() + side);
                for (Point[] pair : new Point[][]{{xPort, xOut}, {zPort, zOut}}) {
                    var grid = common.grid();
                    if (pair[1].x() < grid.minX() || pair[1].x() > grid.maxX()
                            || pair[1].z() < grid.minZ() || pair[1].z() > grid.maxZ()) continue;
                    double outside = common.height(pair[1].x(), pair[1].z());
                    if (outside <= dry.stagedHeight(pair[0].x(), pair[0].z()) && outside < bestY) {
                        bestY = outside;
                        best = new MetreRelictTongueCompiler.Port(sourceId, pair[0], pair[1], outside,
                                "observed common-field boundary and present dry receiving elevation");
                    }
                }
            }
        }
        return Optional.ofNullable(best);
    }

    private static Optional<MetreDebrisBatchCompiler.ExportIntent> findDebrisPort(MetreRegionalEnvironment common,
                                                                                 StagedMetrePatch dry, String sourceId,
                                                                                 Point sourceCentre) {
        var b = dry.bounds();
        MetreDebrisBatchCompiler.BoundaryPort best = null;
        double bestScore = Double.POSITIVE_INFINITY;
        for (int i = 0; i < Math.max(b.width(), b.depth()); i += SCAN_STEP) {
            for (int side : new int[]{-1, 1}) {
                var xInside = side < 0 ? new Point(b.minX(), b.minZ() + Math.min(i, b.depth() - 1))
                        : new Point(b.minX() + b.width() - 1, b.minZ() + Math.min(i, b.depth() - 1));
                var xOutside = new Point(xInside.x() + side, xInside.z());
                var zInside = side < 0 ? new Point(b.minX() + Math.min(i, b.width() - 1), b.minZ())
                        : new Point(b.minX() + Math.min(i, b.width() - 1), b.minZ() + b.depth() - 1);
                var zOutside = new Point(zInside.x(), zInside.z() + side);
                for (Point[] pair : new Point[][]{{xInside, xOutside}, {zInside, zOutside}}) {
                    var grid = common.grid();
                    if (pair[1].x() < grid.minX() || pair[1].x() > grid.maxX()
                            || pair[1].z() < grid.minZ() || pair[1].z() > grid.maxZ()) continue;
                    double outsideY = common.height(pair[1].x(), pair[1].z());
                    if (dry.stagedHeight(pair[0].x(), pair[0].z()) < outsideY) continue;
                    double distance = Math.hypot((double) pair[0].x() - sourceCentre.x(), (double) pair[0].z() - sourceCentre.z());
                    double score = distance + Math.max(0, outsideY - dry.stagedHeight(pair[0].x(), pair[0].z())) * 4;
                    if (score >= bestScore) continue;
                    bestScore = score;
                    best = new MetreDebrisBatchCompiler.BoundaryPort(common.fingerprint().substring(0, 16),
                            dry.witness().patchFingerprint(), pair[0], pair[1], outsideY,
                            "observed common-field external neighbour and non-uphill dry boundary");
                }
            }
        }
        return best == null ? Optional.empty()
                : Optional.of(new MetreDebrisBatchCompiler.ExportIntent(sourceId, best));
    }

    private static Optional<IceAxis> findIceAxis(MetreRegionalEnvironment common, StagedMetrePatch dry, long seed) {
        var b = dry.bounds();
        IceAxis best = null;
        double bestScore = 0;
        int[][] directions = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int[] d : directions) {
            int length = d[0] != 0 ? b.width() : b.depth();
            int cross = d[0] != 0 ? b.depth() : b.width();
            for (int c = 16; c < cross - 16; c += Math.max(16, cross / 48)) {
                int sx = d[0] > 0 ? b.minX() + 8 : d[0] < 0 ? b.minX() + length - 9 : b.minX() + c;
                int sz = d[1] > 0 ? b.minZ() + 8 : d[1] < 0 ? b.minZ() + length - 9 : b.minZ() + c;
                int ex = d[0] > 0 ? b.minX() + length - 1 : d[0] < 0 ? b.minX() : b.minX() + c;
                int ez = d[1] > 0 ? b.minZ() + length - 1 : d[1] < 0 ? b.minZ() : b.minZ() + c;
                int outsideX = ex + d[0], outsideZ = ez + d[1];
                var grid = common.grid();
                if (outsideX < grid.minX() || outsideX > grid.maxX() || outsideZ < grid.minZ() || outsideZ > grid.maxZ()) continue;
                double fall = dry.stagedHeight(sx, sz) - dry.stagedHeight(ex, ez);
                if (fall < 6) continue;
                int segments = Math.max(2, (length - 17) / 64);
                var old = new java.util.ArrayList<MetreDepositProfiles.Section>();
                for (int i = 0; i <= segments; i++) {
                    double t = i / (double) segments;
                    int x = (int) Math.round(sx + (ex - sx) * t), z = (int) Math.round(sz + (ez - sz) * t);
                    old.add(new MetreDepositProfiles.Section(new Point(x, z), 12, 1));
                }
                int youngEndIndex = Math.min(segments - 1, Math.max(1, (int) Math.floor(segments * .72)));
                var young = new java.util.ArrayList<>(old.subList(0, youngEndIndex + 1));
                double score = fall + stable(seed, sx, sz) * .001;
                if (score > bestScore) {
                    bestScore = score;
                    best = new IceAxis(d[0], d[1], sx, sz, ex, ez, fall, old, young);
                }
            }
        }
        return Optional.ofNullable(best);
    }

    private static long area(StagedMetrePatch.Bounds bounds) {
        return Math.multiplyExact((long) bounds.width(), bounds.depth());
    }

    private static boolean contains(StagedMetrePatch.Bounds outer, StagedMetrePatch.Bounds inner) {
        return inner.minX() >= outer.minX() && inner.minZ() >= outer.minZ()
                && (long) inner.minX() + inner.width() <= (long) outer.minX() + outer.width()
                && (long) inner.minZ() + inner.depth() <= (long) outer.minZ() + outer.depth();
    }

    private static boolean overlaps(StagedMetrePatch.Bounds a, StagedMetrePatch.Bounds b) {
        return a.minX() < (long) b.minX() + b.width() && b.minX() < (long) a.minX() + a.width()
                && a.minZ() < (long) b.minZ() + b.depth() && b.minZ() < (long) a.minZ() + a.depth();
    }

    private static boolean contains(StagedMetrePatch.Bounds bounds, Point point) {
        return point.x() >= bounds.minX() && point.z() >= bounds.minZ()
                && point.x() < (long) bounds.minX() + bounds.width()
                && point.z() < (long) bounds.minZ() + bounds.depth();
    }
}
