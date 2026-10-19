package com.geolab.worldgen.metre;

import com.geolab.worldgen.ScientificGenerationOptions;
import com.geolab.worldgen.v3.CirqueMorphology;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Seed-scoped proposal/context adapter for the native V4 mountain compilers.
 * Terrain is discovered from the supplied frozen host and common metre field;
 * generated ice history is a separate declared virtual recipe, never a real
 * survey or calibration.
 */
public final class SeededV4MountainAssembler {
    private static final int MAXIMUM_DISCOVERY_CELLS = 70_000;
    private static final long MAXIMUM_DISCOVERY_WORK = 10_000_000L;
    private static final long MAXIMUM_COMPILER_VISITS = 50_000_000L;
    private SeededV4MountainAssembler() {}

    public record FrozenIceHistory(long seed, String recipeId, String commonFingerprint,
                                   String iceFieldEvidence, int modelledAdvanceCount,
                                   double axisRadians, double relativeExtent,
                                   String fingerprint, boolean realWorldMeasurement) {
        public FrozenIceHistory {
            MetreGenerationEvents.text(recipeId);
            MetreGenerationEvents.text(commonFingerprint);
            MetreGenerationEvents.text(iceFieldEvidence);
            MetreGenerationEvents.text(fingerprint);
            if (modelledAdvanceCount < 1 || modelledAdvanceCount > 5
                    || !Double.isFinite(axisRadians) || !Double.isFinite(relativeExtent)
                    || relativeExtent <= 0 || relativeExtent > 1 || realWorldMeasurement)
                throw new IllegalArgumentException("Invalid virtual V4 ice-history recipe");
        }
    }

    public record Result(StagedMetrePatch dry, FrozenIceHistory iceHistory,
                         SpatialMetreMaterialLedger materials,
                         Optional<MetreCatchmentDiscovery.Discovered> discovery,
                         Optional<MetreCatchmentCompiler.MaskedCompiled> catchment,
                         Optional<MetreMountainDryCompiler.Result> mountain,
                         Optional<MetrePeakRidgeCompiler.Result> peakRidge,
                         List<String> rejectedProposals, List<String> unavailableEvidence,
                         String recipeLineage, String recipeFingerprint) {
        public Result {
            java.util.Objects.requireNonNull(dry);
            java.util.Objects.requireNonNull(iceHistory);
            java.util.Objects.requireNonNull(materials);
            if (!materials.binds(dry)) throw new IllegalArgumentException("Final surface materials must bind the returned dry patch");
            java.util.Objects.requireNonNull(discovery);
            java.util.Objects.requireNonNull(catchment);
            java.util.Objects.requireNonNull(mountain);
            java.util.Objects.requireNonNull(peakRidge);
            rejectedProposals = List.copyOf(rejectedProposals);
            unavailableEvidence = List.copyOf(unavailableEvidence);
            MetreGenerationEvents.text(recipeLineage);
            MetreGenerationEvents.text(recipeFingerprint);
        }
    }

    public static Result assemble(MetreRegionalEnvironment common, StagedMetrePatch hostDry,
                                  ScientificGenerationOptions options, long seed) {
        java.util.Objects.requireNonNull(common, "common environment");
        java.util.Objects.requireNonNull(hostDry, "frozen host dry patch");
        java.util.Objects.requireNonNull(options, "generation options");
        if (options.revision() != 4 || common.seed() != seed || hostDry.lineage().isEmpty()
                || !hostDry.lineage().orElseThrow().environment().fingerprint().equals(common.fingerprint())) {
            throw new IllegalArgumentException("Mountain assembly needs matching seeded V4 common and host witnesses");
        }
        var history = freezeIceHistory(common, seed, options);
        String lineage = "seeded-v4-mountain-recipe-v1|seed=" + Long.toUnsignedString(seed)
                + "|options=" + options.encode() + "|common=" + common.fingerprint()
                + "|host=" + hostDry.witness().patchFingerprint()
                + "|virtual-ice=" + history.recipeId() + ":" + history.fingerprint();
        String recipeFingerprint = MetreGenerationEvents.digest(lineage);
        var rejected = new ArrayList<String>();
        var unavailable = new ArrayList<String>();
        Optional<MetreCatchmentDiscovery.Discovered> discovery = Optional.empty();
        Optional<MetreCatchmentCompiler.MaskedCompiled> catchment = Optional.empty();
        Optional<MetreMountainDryCompiler.Result> mountain = Optional.empty();
        Optional<MetrePeakRidgeCompiler.Result> peakRidge = Optional.empty();
        StagedMetrePatch resultDry = hostDry;
        boolean mountainReady = false;

        if (!options.enabled(ScientificGenerationOptions.Module.MOUNTAIN)) {
            unavailable.add("MOUNTAIN: disabled by the saved generation options");
        } else {
            var selected = findMountain(common, hostDry, history, seed, rejected);
            if (selected.isPresent()) {
                var proposal = selected.orElseThrow();
                discovery = Optional.of(proposal.discovery());
                catchment = Optional.of(proposal.catchment());
                mountain = Optional.of(proposal.mountain());
                resultDry = proposal.mountain().dry();
                mountainReady = true;
                if (options.enabled(ScientificGenerationOptions.Module.PEAK_RIDGE)) {
                    try {
                        var peak = peakProposal(resultDry, common, history, proposal.cirques(), seed);
                        int compileColumns = Math.toIntExact(hostDry.witness().columns());
                        var peakRequest = new MetrePeakRidgeCompiler.Request(resultDry.witness().patchFingerprint(),
                                history.fingerprint(), peak.crowns(), peak.nodes(), peak.edges(),
                                MetrePeakRidgeObservation.Settings.teaching(compileColumns, MAXIMUM_COMPILER_VISITS),
                                compileColumns, MAXIMUM_COMPILER_VISITS, 64, 64,
                                MAXIMUM_COMPILER_VISITS, MAXIMUM_COMPILER_VISITS, 1024);
                        var compiledPeak = MetrePeakRidgeCompiler.compile(proposal.mountain(), peakRequest);
                        var completePeakDry = completeSlot(common, hostDry, compiledPeak.dry(), recipeFingerprint, seed);
                        peakRidge = Optional.of(compiledPeak.withCompleteSlot(completePeakDry));
                        resultDry = completePeakDry;
                    } catch (RuntimeException failure) {
                        com.geolab.worldgen.performance.PlanningCancellation.rethrowIfCancelled(failure);
                        rejected.add("seeded-v4-peak-ridge/" + Long.toUnsignedString(seed) + ": " + reason(failure));
                        unavailable.add("PEAK_RIDGE: observed nonempty crown/ridge proposal was rejected; complete mountain slot retained");
                    }
                } else {
                    unavailable.add("PEAK_RIDGE: disabled by the saved generation options");
                }
            } else {
                unavailable.add("MOUNTAIN: no bounded actual-field window completed discovery, channel, support and cirque checks; original host retained");
            }
        }

        if (options.enabled(ScientificGenerationOptions.Module.PEAK_RIDGE) && peakRidge.isEmpty()
                && !unavailable.stream().anyMatch(s -> s.startsWith("PEAK_RIDGE:"))) {
            unavailable.add(mountainReady
                    ? "PEAK_RIDGE: no complete peak/ridge context was produced"
                    : "PEAK_RIDGE: requires a successful complete native mountain dry context");
        }
        long columns = resultDry.witness().columns();
        var materials = SpatialMetreMaterialLedger.forPatch(resultDry, List.of(
                new SpatialMetreMaterialLedger.Entry("minecraft:stone", recipeFingerprint + "/surface-rock", columns, columns)));
        return new Result(resultDry, history, materials, discovery, catchment, mountain, peakRidge,
                rejected, unavailable, lineage, recipeFingerprint);
    }

    /** Opt-in natural skeleton. Support closure is checked globally before
     * this call; every region evaluates the same entire native process, rather
     * than copying a 48m observation rectangle into its host. */
    public static Result assembleContinuous(MetreRegionalEnvironment common,StagedMetrePatch hostDry,
            ScientificGenerationOptions options,long seed,
            List<com.geolab.worldgen.natural.ProcessSupport> processes,
            com.geolab.worldgen.natural.NaturalTerrainField field){
        if(common.seed()!=seed||field.seed()!=seed||hostDry.lineage().isEmpty()
                ||!hostDry.lineage().orElseThrow().environment().fingerprint().equals(common.fingerprint()))
            throw new IllegalArgumentException("Continuous mountain assembly needs its exact common host");
        processes=processes.stream().filter(p->p.intersects(hostDry.bounds())).sorted(java.util.Comparator.comparing(
                com.geolab.worldgen.natural.ProcessSupport::basinId)).toList();
        var history=freezeIceHistory(common,seed,options);
        String evidence=MetreGenerationEvents.digest("natural-closed-mountain-v1",field.fingerprint(),
                processes.stream().map(com.geolab.worldgen.natural.ProcessSupport::closureFingerprint).toList().toString());
        var unavailable=new ArrayList<String>();
        StagedMetrePatch dry=hostDry;
        Optional<MetreMountainDryCompiler.Result> mountain=Optional.empty();
        if(options.enabled(ScientificGenerationOptions.Module.MOUNTAIN)&&!processes.isEmpty()){
            var closed=processes;
            dry=common.stageContinuousProcess((x,z)->{
                double host=field.height(x,z),surface=host;
                for(var process:closed)surface=Math.min(surface,process.height(field,x,z));
                return new StagedMetrePatch.DryColumn(host,surface);
            },evidence,hostDry.bounds(),Math.toIntExact(hostDry.witness().columns()),MetreGenerationEvents.Stage.VALLEY);
            var network=processes.getFirst().network();
            mountain=Optional.of(new MetreMountainDryCompiler.Result(evidence,network,dry,
                    MetreCirquePlacement.compose(network,evidence,dry,List.of(),1,
                            Math.toIntExact(dry.witness().columns()),0)));
        }
        if(options.enabled(ScientificGenerationOptions.Module.PEAK_RIDGE))
            unavailable.add("PEAK_RIDGE: UNKNOWN; canonical closed native crown/cirque/ridge support is not yet implemented; no host summit relabelled");
        String lineage="natural-continuous-mountain-v1|field="+field.fingerprint()+"|closure="+evidence;
        long columns=dry.witness().columns();
        var materials=SpatialMetreMaterialLedger.forPatch(dry,List.of(new SpatialMetreMaterialLedger.Entry(
                "minecraft:stone",evidence+"/surface-rock",columns,columns)));
        return new Result(dry,history,materials,Optional.empty(),Optional.empty(),mountain,Optional.empty(),
                List.of(),unavailable,lineage,MetreGenerationEvents.digest(lineage));
    }

    private static FrozenIceHistory freezeIceHistory(MetreRegionalEnvironment common, long seed,
                                                       ScientificGenerationOptions options) {
        String recipe = "seeded-v4-virtual-ice-history-v1/" + options.encode();
        String iceField = common.ancientIceEvidence();
        double axis = unit(seed, common.fingerprint(), "ice-axis") * Math.PI * 2;
        double extent = .25 + unit(seed, common.fingerprint(), "ice-extent") * .75;
        int advances = 1 + (int) Math.floor(unit(seed, common.fingerprint(), "ice-advances") * 5);
        String fingerprint = MetreGenerationEvents.digest(recipe, Long.toString(seed), common.fingerprint(),
                iceField, Integer.toString(advances), Double.toHexString(axis), Double.toHexString(extent));
        return new FrozenIceHistory(seed, recipe, common.fingerprint(), iceField, advances, axis, extent,
                fingerprint, false);
    }

    private static double unit(long seed, String fingerprint, String salt) {
        long bits = Long.parseUnsignedLong(MetreGenerationEvents.digest(Long.toString(seed), fingerprint, salt)
                .substring(0, 16), 16);
        return (bits >>> 11) * 0x1.0p-53;
    }

    private static Optional<StagedMetrePatch.Bounds> selectSupport(MetreCatchmentDiscovery.Discovered found,
                                                                    StagedMetrePatch.Bounds domain, long seed) {
        if ((long) domain.width() * domain.depth() <= found.evidence().contributingCells()
                && domain.width() >= 128 && domain.depth() >= 128
                && containsRectangle(found, domain)) return Optional.of(domain);
        int offsetX = (int) Math.floor(unit(seed, found.evidence().fingerprint(), "support-x") * 32);
        int offsetZ = (int) Math.floor(unit(seed, found.evidence().fingerprint(), "support-z") * 32);
        for (int side : new int[]{256, 192, 160, 128, 112, 104, 100, 80, 64, 48, 32, 24}) {
            if (side > domain.width() || side > domain.depth()
                    || (long) side * side > found.evidence().contributingCells()) continue;
            int step = Math.max(8, side / 2);
            int tested = 0;
            int firstX = domain.minX() + offsetX % Math.min(32, domain.width() - side + 1);
            int firstZ = domain.minZ() + offsetZ % Math.min(32, domain.depth() - side + 1);
            for (int z = firstZ; z <= (long) domain.minZ() + domain.depth() - side && tested < 128; z += step) {
                for (int x = firstX; x <= (long) domain.minX() + domain.width() - side && tested < 128; x += step) {
                    tested++;
                    var candidate = new StagedMetrePatch.Bounds(x, z, side, side);
                    if (containsRectangle(found, candidate)) return Optional.of(candidate);
                }
            }
        }
        return Optional.empty();
    }

    private record MountainProposal(MetreCatchmentDiscovery.Discovered discovery,
                                    MetreCatchmentCompiler.MaskedCompiled catchment,
                                    MetreMountainDryCompiler.Result mountain,
                                    StagedMetrePatch.Bounds support,
                                    List<MetreCirquePlacement.Proposal> cirques) {}

    private static Optional<MountainProposal> findMountain(MetreRegionalEnvironment common,
            StagedMetrePatch host, FrozenIceHistory history, long seed, List<String> rejected) {
        var slot = host.bounds();
        int width = Math.min(202, slot.width() - 2);
        int depth = Math.min(330, slot.depth() - 2);
        var base = common.valleySettings();
        var valley = new MetreValleyNetwork.Settings(base.hostMinY(), base.hostMaxY(),
                base.floorWidthCoefficient(), base.wallSoftnessMetres(),
                70_000, 1_000_000);
        for (int attempt = 0; attempt < 4; attempt++) {
            int x = slot.minX() + 1;
            int z = slot.minZ() + 1 + (slot.depth() - depth - 2) * attempt / 3;
            String id = "seeded-v4-mountain/" + seed + "/" + x + "/" + z;
            try {
                var found = MetreCatchmentDiscovery.discoverRegionalTopographic(
                        new MetreCatchmentDiscovery.Search(x, z, width, depth),
                        (sx, sz) -> MetreCatchmentDiscovery.Sample.dry(common.height(sx, sz), 0),
                        new MetreCatchmentDiscovery.TopographicSettings(
                                MAXIMUM_DISCOVERY_CELLS, MAXIMUM_DISCOVERY_WORK, 2), 510);
                var support = selectSupport(found, new StagedMetrePatch.Bounds(x, z, width, depth), seed);
                if (support.isEmpty()) throw new IllegalArgumentException(
                        "No complete native mountain observation rectangle");
                var outlet = found.outlet();
                double drop = outlet.hostY() - outlet.downstreamHostY();
                var conditions = common.conditions(outlet.cell().x(), outlet.cell().z());
                double gradient = Math.min(.01, drop * .1 / Math.sqrt(2));
                double incision = Math.min(1, drop * .5 * (.5 + conditions.rockResistance())
                        / Math.max(.01, conditions.historicalIceWork()));
                var parent = new MetreCatchmentCompiler.MaskedParent(id, common.fingerprint(), found,
                        id + "/outlet", valley);
                var catchment = MetreCatchmentCompiler.compile(parent, common,
                        new MetreCatchmentCompiler.Settings(64, gradient, incision,
                                70_000, 70_000));
                int localColumns = support.orElseThrow().width() * support.orElseThrow().depth();
                var localValley = catchment.stage(support.orElseThrow(), localColumns);
                var completeValley = completeSlot(common, host, localValley,
                        MetreGenerationEvents.digest(id, history.fingerprint()), seed, MetreGenerationEvents.Stage.VALLEY);
                var cirques = cirqueProposal(catchment, common, history, slot, seed)
                        .map(List::of).orElseGet(List::of);
                int columns = Math.toIntExact(host.witness().columns());
                var mountain = new MetreMountainDryCompiler.Result(catchment.evidence().drainage().fingerprint(),
                        catchment.network(), completeValley,
                        MetreCirquePlacement.compose(catchment.network(), catchment.evidence().drainage().fingerprint(),
                                completeValley, cirques, 4, columns, MAXIMUM_COMPILER_VISITS));
                if (mountain.dry().witness().removedCubicMetres() <= 0)
                    throw new IllegalArgumentException("Mountain proposal has no native geometry change");
                return Optional.of(new MountainProposal(found, catchment, mountain, support.orElseThrow(), cirques));
            } catch (RuntimeException failure) {
                com.geolab.worldgen.performance.PlanningCancellation.rethrowIfCancelled(failure);
                rejected.add(id + ": " + reason(failure));
            }
        }
        return Optional.empty();
    }

    private record PeakRidgeProposals(List<MetrePeakCrown.Proposal> crowns,
                                      List<MetreResidualRidgeNetwork.Node> nodes,
                                      List<MetreResidualRidgeNetwork.Edge> edges) {}

    private record Summit(MetrePeakCrown.Point point, int topY, int measuredRingDrop) {}

    private static StagedMetrePatch.Bounds localSearchBounds(StagedMetrePatch.Bounds slot, long seed,
                                                              String commonFingerprint) {
        int width = Math.min(255, slot.width() - 2), depth = Math.min(255, slot.depth() - 2);
        if (width < 3 || depth < 3) throw new IllegalArgumentException("Slot is too small for complete local D8 discovery");
        int startX = slot.minX() + 1 + (int) (unit(seed, commonFingerprint, "drainage-window-x")
                * (slot.width() - width - 1));
        int startZ = slot.minZ() + 1 + (int) (unit(seed, commonFingerprint, "drainage-window-z")
                * (slot.depth() - depth - 1));
        return new StagedMetrePatch.Bounds(startX, startZ, width, depth);
    }

    private static Optional<MetreCirquePlacement.Proposal> cirqueProposal(
            MetreCatchmentCompiler.MaskedCompiled parent, MetreRegionalEnvironment common,
            FrozenIceHistory history, StagedMetrePatch.Bounds support, long seed) {
        var reaches = parent.network().reaches().values().stream()
                .sorted(java.util.Comparator.comparing(MetreValleyNetwork.Reach::id)).toList();
        for (var reach : reaches) {
            var up = parent.network().nodes().get(reach.upstream());
            var down = parent.network().nodes().get(reach.downstream());
            double ice = .5 * (up.historicalIceWork() + down.historicalIceWork());
            if (ice <= 0) continue;
            var frame = parent.network().frame(reach.id(), .5);
            double normalAxis = Math.atan2(frame.tangentX(), -frame.tangentZ());
            double preferred = Math.cos(history.axisRadians() - normalAxis) >= 0 ? 1 : -1;
            for (double side : new double[]{preferred, -preferred}) {
                double offset = side * Math.max(8, 14 * history.relativeExtent());
                double x = frame.position().x() - frame.tangentZ() * offset;
                double z = frame.position().z() + frame.tangentX() * offset;
                if (x < support.minX() + 8 || x >= (long) support.minX() + support.width() - 8
                        || z < support.minZ() + 8 || z >= (long) support.minZ() + support.depth() - 8) continue;
                if (common.sample(x, z).ancientIce() <= 0) continue;
                String id = "seeded-v4-cirque/" + Long.toUnsignedString(seed) + "/"
                        + history.fingerprint().substring(0, 12) + "/" + reach.id();
                return Optional.of(new MetreCirquePlacement.Proposal(id,
                        parent.evidence().drainage().fingerprint(), common.ancientIceEvidence(), reach.id(),
                        MetreCirquePlacement.Location.VALLEY_SIDE, .5, offset, 0,
                        Math.max(2, 6 * history.relativeExtent()), 0,
                        Math.max(4, 8 * history.relativeExtent()), 1, 2, CirqueMorphology.neutral()));
            }
        }
        return Optional.empty();
    }

    private static PeakRidgeProposals peakProposal(StagedMetrePatch dry, MetreRegionalEnvironment common,
                                                    FrozenIceHistory history,
                                                    List<MetreCirquePlacement.Proposal> cirques, long seed) {
        if (cirques.isEmpty()) throw new IllegalArgumentException("peak/ridge proposal requires a compiled cirque parent");
        var summit = findSummit(dry, seed).orElseThrow(() ->
                new IllegalArgumentException("peak proposal rejected: no closed 48m ring with at least 8m observed relief"));
        int x = summit.point().x(), z = summit.point().z();
        var sample = common.sample(x, z);
        String crownId = "seeded-v4-crown/" + Long.toUnsignedString(seed) + "/" + x + "/" + z;
        var cut = new MetrePeakCrown.Cut(crownId + "/rounding", MetrePeakCrown.Kind.ROUNDING,
                summit.point(), sample.jointStrike(), 7, 5, 1,
                java.util.OptionalDouble.empty(), history.fingerprint());
        var crown = new MetrePeakCrown.Proposal(crownId, dry.witness().patchFingerprint(), dry.bounds(),
                summit.point(), cirques.stream().map(MetreCirquePlacement.Proposal::id).toList(),
                summit.topY() - 2.0, List.of(cut));

        var endpoints = ridgeEndpoints(dry, summit.point());
        if (endpoints.isEmpty()) throw new IllegalArgumentException("ridge proposal rejected: no pair of distinct observed high nodes fits the complete support");
        var pair = endpoints.orElseThrow();
        var a = pair.getFirst();
        var b = pair.getLast();
        String aId = crownId + "/ridge-a", bId = crownId + "/ridge-b";
        int padding = 8;
        int minX = Math.min(a.x(), b.x()) - padding, minZ = Math.min(a.z(), b.z()) - padding;
        int maxX = Math.max(a.x(), b.x()) + padding, maxZ = Math.max(a.z(), b.z()) + padding;
        var corridor = new StagedMetrePatch.Bounds(minX, minZ, maxX - minX + 1, maxZ - minZ + 1);
        double minimumCrestY = Double.POSITIVE_INFINITY;
        for (int rz = corridor.minZ(); rz < corridor.minZ() + corridor.depth(); rz++)
            for (int rx = corridor.minX(); rx < corridor.minX() + corridor.width(); rx++)
                minimumCrestY = Math.min(minimumCrestY, dry.stagedHeight(rx, rz));
        var nodes = List.of(new MetreResidualRidgeNetwork.Node(aId, a, 0),
                new MetreResidualRidgeNetwork.Node(bId, b, 0));
        var stations = List.of(
                new MetreResidualRidgeNetwork.Station(0, .5, 7, .8, .8, 0),
                new MetreResidualRidgeNetwork.Station(.5, .5, 7, .8, .8, 1),
                new MetreResidualRidgeNetwork.Station(1, .5, 7, .8, .8, 0));
        var edge = new MetreResidualRidgeNetwork.Edge(crownId + "/observed-crest", aId, bId,
                corridor, minimumCrestY, stations, List.of(), history.fingerprint());
        return new PeakRidgeProposals(List.of(crown), nodes, List.of(edge));
    }

    private static Optional<Summit> findSummit(StagedMetrePatch dry, long seed) {
        var b = dry.bounds();
        int ring = 48, requiredDrop = 8;
        Summit best = null;
        long bestTie = 0;
        for (int z = b.minZ() + ring + 1; z < b.minZ() + b.depth() - ring - 1; z++) {
            for (int x = b.minX() + ring + 1; x < b.minX() + b.width() - ring - 1; x++) {
                double centre = dry.stagedHeight(x, z);
                int top = (int) Math.floor(centre);
                boolean localTop = true;
                for (int dz = -1; dz <= 1 && localTop; dz++) for (int dx = -1; dx <= 1; dx++) {
                    if ((dx != 0 || dz != 0) && dry.stagedHeight(x + dx, z + dz) > centre) { localTop = false; break; }
                }
                if (!localTop) continue;
                int ringMaximum = Integer.MIN_VALUE;
                for (int i = 0; i < 16; i++) {
                    double angle = i * Math.PI / 8;
                    int rx = (int) Math.round(x + ring * Math.cos(angle));
                    int rz = (int) Math.round(z + ring * Math.sin(angle));
                    ringMaximum = Math.max(ringMaximum, (int) Math.floor(dry.stagedHeight(rx, rz)));
                }
                int drop = top - ringMaximum;
                if (drop < requiredDrop) continue;
                long tie = stable(seed, x, z);
                if (best == null || top > best.topY() || top == best.topY() && drop > best.measuredRingDrop()
                        || top == best.topY() && drop == best.measuredRingDrop()
                        && Long.compareUnsigned(tie, bestTie) < 0) {
                    best = new Summit(new MetrePeakCrown.Point(x, z), top, drop);
                    bestTie = tie;
                }
            }
        }
        return Optional.ofNullable(best);
    }

    private static Optional<List<MetrePeakCrown.Point>> ridgeEndpoints(StagedMetrePatch dry,
                                                                        MetrePeakCrown.Point summit) {
        var b = dry.bounds();
        var candidates = new ArrayList<MetrePeakCrown.Point>();
        candidates.add(summit);
        for (int i = 0; i < 8; i++) {
            double angle = i * Math.PI / 4;
            int cx = (int) Math.round(summit.x() + 36 * Math.cos(angle));
            int cz = (int) Math.round(summit.z() + 36 * Math.sin(angle));
            if (cx < b.minX() + 9 || cx >= (long) b.minX() + b.width() - 9
                    || cz < b.minZ() + 9 || cz >= (long) b.minZ() + b.depth() - 9) continue;
            MetrePeakCrown.Point local = null;
            double high = Double.NEGATIVE_INFINITY;
            for (int dz = -4; dz <= 4; dz++) for (int dx = -4; dx <= 4; dx++) {
                int x = cx + dx, z = cz + dz;
                double y = dry.stagedHeight(x, z);
                if (y > high) { high = y; local = new MetrePeakCrown.Point(x, z); }
            }
            if (local != null) {
                var selected = local;
                if (candidates.stream().noneMatch(p -> Math.hypot((double) p.x() - selected.x(),
                        (double) p.z() - selected.z()) < 16)) candidates.add(selected);
            }
        }
        List<MetrePeakCrown.Point> best = null;
        double bestScore = Double.NEGATIVE_INFINITY;
        for (int i = 0; i < candidates.size(); i++) for (int j = i + 1; j < candidates.size(); j++) {
            var a = candidates.get(i); var c = candidates.get(j);
            if (Math.hypot((double) a.x() - c.x(), (double) a.z() - c.z()) < 24) continue;
            var corridor = new StagedMetrePatch.Bounds(Math.min(a.x(), c.x()) - 8,
                    Math.min(a.z(), c.z()) - 8, Math.abs(a.x() - c.x()) + 17,
                    Math.abs(a.z() - c.z()) + 17);
            if (!MetrePeakCrown.contains(b, corridor)) continue;
            double score = Math.min(dry.stagedHeight(a.x(), a.z()), dry.stagedHeight(c.x(), c.z()));
            if (score > bestScore) { bestScore = score; best = List.of(a, c); }
        }
        return Optional.ofNullable(best);
    }

    private static StagedMetrePatch completeSlot(MetreRegionalEnvironment common, StagedMetrePatch hostDry,
                                                   StagedMetrePatch localDry, String recipeFingerprint,
                                                   long seed) {
        return completeSlot(common, hostDry, localDry, recipeFingerprint, seed, MetreGenerationEvents.Stage.FINAL_DRY);
    }

    private static StagedMetrePatch completeSlot(MetreRegionalEnvironment common, StagedMetrePatch hostDry,
                                                   StagedMetrePatch localDry, String recipeFingerprint,
                                                   long seed, MetreGenerationEvents.Stage stage) {
        var slot = hostDry.bounds();
        if (!MetrePeakCrown.contains(slot, localDry.bounds())) throw new IllegalArgumentException("Compiled local support leaves its slot");
        var merged = StagedMetrePatch.sampleFinalDry((x, z) -> {
            double host = hostDry.stagedHostHeight(x, z);
            double prior = hostDry.stagedHeight(x, z);
            double local = MetrePeakCrown.contains(localDry.bounds(), x, z) ? localDry.stagedHeight(x, z) : prior;
            return new StagedMetrePatch.DryColumn(host, Math.min(prior, local));
        }, "seeded-v4-complete-slot/" + Long.toUnsignedString(seed) + "/" + recipeFingerprint
                + "/" + hostDry.witness().patchFingerprint() + "/" + localDry.witness().patchFingerprint(),
                slot, Math.toIntExact(hostDry.witness().columns()));
        var ancestry = MetreGenerationEvents.append(hostDry.lineage().orElseThrow(),
                stage, merged.witness().patchFingerprint(),
                localDry.lineage().orElseThrow());
        return common.adopt(merged, ancestry, stage,
                merged.witness().patchFingerprint(), false);
    }

    private static long stable(long seed, int x, int z) {
        String digest = MetreGenerationEvents.digest(Long.toString(seed), Integer.toString(x), Integer.toString(z));
        return Long.parseUnsignedLong(digest.substring(0, 16), 16);
    }

    private static boolean containsRectangle(MetreCatchmentDiscovery.Discovered found,
                                              StagedMetrePatch.Bounds b) {
        for (int z = 0; z < b.depth(); z++) for (int x = 0; x < b.width(); x++)
            if (!found.contains(b.minX() + x, b.minZ() + z)) return false;
        return true;
    }

    private static String reason(RuntimeException failure) {
        String message = failure.getMessage();
        return message == null || message.isBlank() ? failure.getClass().getSimpleName() : message;
    }
}
