package com.geolab.worldgen.natural;

import com.geolab.worldgen.ScientificGenerationOptions;
import com.geolab.worldgen.ScientificSpatialPublicationFactory;
import com.geolab.worldgen.SeededV4SolidAssembler;
import com.geolab.worldgen.exhibit.ExhibitSelection;
import com.geolab.worldgen.metre.*;

import java.util.*;

/**
 * Staged executor for the saved regional V1/V2 routes.
 *
 * The model identities deliberately remain old: this class changes ownership
 * and scheduling of the existing computation, not its scientific meaning.
 * V1 has no parent drainage contract; V2 solves parent transfers once and
 * projects them onto each accepted final bed.
 */
final class RegionalLegacyPlanSource {
    private static final String V1 = ScientificGenerationOptions.REGIONAL_ALPINE_MODEL;
    private static final String V2 = ScientificGenerationOptions.REGIONAL_ALPINE_WATER_MODEL;
    private final ScientificGenerationOptions options;
    private final boolean waterRoute;

    RegionalLegacyPlanSource(ScientificGenerationOptions options) {
        this.options = Objects.requireNonNull(options);
        if (!options.isRegionalAlpine() || options.isRegionalAlpineLake() || options.isRegionalAlpineMaterials())
            throw new IllegalArgumentException("Legacy staged source requires regional V1 or V2");
        waterRoute = options.isRegionalAlpineWater();
    }

    Pipeline pipeline(long seed, NaturalMetrePlanSource.RegionKey region) {
        return new Pipeline(seed, Objects.requireNonNull(region));
    }

    final class Pipeline {
        private final long seed;
        private final NaturalMetrePlanSource.RegionKey region;

        private Pipeline(long seed, NaturalMetrePlanSource.RegionKey region) {
            this.seed = seed;
            this.region = region;
        }

        ParentInputs prepareParent() {
            var bounds = NaturalMetrePlanSource.support(region);
            RegionalParentDrainage drainage = null;
            if (waterRoute && options.enabled(ScientificGenerationOptions.Module.FLUVIAL)) {
                try {
                    drainage = RegionalParentDrainage.discover(seed, bounds);
                } catch (IllegalArgumentException | IllegalStateException failure) {
                    throw new NaturalMetrePlanSource.PublicationFailure(
                            ExhibitSelection.Status.SEARCH_EXHAUSTED_UNKNOWN, List.of(failure.getMessage()));
                }
            }
            var field = waterRoute ? new RegionalAlpineEnvironment(seed, drainage) : new RegionalAlpineEnvironment(seed);
            String version = waterRoute ? V2 : V1;
            var common = field.freeze(seed, bounds, version + "/" + options.fingerprint() + "/" + region);
            var parent = new RegionalTerrainValidator.Parent(
                    RegionalTerrainValidator.Topic.COLD_ALPINE_BARE_ROCK, common, 512, List.of());
            String parentFingerprint = drainage == null ? field.fingerprint() : drainage.fingerprint();
            return new ParentInputs(seed, region, bounds, common, parent, drainage, field.fingerprint(), parentFingerprint);
        }

        SettledDomains settleDomains(ParentInputs inputs) {
            var states = new ArrayList<DomainState>();
            var slots = new ArrayList<SpatialMetrePlanCompiler.Slot>();
            var withheld = new ArrayList<String>();
            var physical = new ArrayList<MetreSurfaceFlowCompiler.Result>();
            if (waterRoute) {
                int attempted = 0;
                if (inputs.drainage() != null) for (var transfer : inputs.drainage().intersecting(inputs.bounds())) {
                    if (transfer.upstreamDischarge() <= 0) continue;
                    attempted++;
                    try {
                        var flow = inputs.drainage().compile(transfer);
                        if (!inputs.drainage().verifies(flow)) throw new IllegalStateException("Parent runoff/receiver binding");
                        if (wetKeys(flow).isEmpty() || flow.reaches().stream().anyMatch(r -> r.samples().subList(0, r.samples().size() - 1)
                                .stream().anyMatch(s -> flow.visibleColumn(s.point().x(), s.point().z()).isEmpty())))
                            throw new IllegalStateException("INCOMPLETE_VISIBLE_ROUTE: no positive occupancy at a surveyed station");
                        physical.add(flow);
                    } catch (IllegalArgumentException | IllegalStateException failure) {
                        withheld.add(transfer.id() + "/UNKNOWN: " + failure.getMessage());
                    }
                }
                withheld.add("native-parent-rivers: evaluated=" + attempted + " accepted=" + physical.size()
                        + "; unique physical transfers, not accounting crops");
            }
            for (var window : NaturalMetrePlanSource.observationWindows(inputs.region())) {
                String id = window.id();
                var support = window.bounds();
                int columns = Math.multiplyExact(support.width(), support.depth());
                slots.add(new SpatialMetrePlanCompiler.Slot(id, support));
                var host = inputs.common().hostPatch(support, columns);
                var materials = SpatialMetreMaterialLedger.forPatch(host, List.of(
                        new SpatialMetreMaterialLedger.Entry("minecraft:stone",
                                waterRoute ? inputs.parentFingerprint() : inputs.common().fingerprint(), columns, columns)));
                var inherited = new SpatialMetrePlanCompiler.Geometry(id, waterRoute ? "parent-alpine-host" : "inherited-host",
                        host, null, materials);
                var state = inspect(inputs.parent(), inputs.drainage(), inherited,
                        RegionalTerrainValidator.Evidence.inherited(), null, columns);
                if (!state.audit().audit().accepted()) throw new NaturalMetrePlanSource.PublicationFailure(
                        ExhibitSelection.Status.SEARCH_EXHAUSTED_UNKNOWN, state.audit().audit().reasons());
                if (waterRoute) settleWaterDomain(inputs, id, columns, state, withheld, physical, states);
                else settleV1Domain(inputs, id, columns, state, withheld, states);
            }
            return new SettledDomains(inputs, slots, states, physical, withheld);
        }

        private void settleV1Domain(ParentInputs inputs, String id, int columns, DomainState inherited,
                                    List<String> withheld, List<DomainState> states) {
            var state = inherited;
            try {
                {
                    var mountain = SeededV4MountainAssembler.assemble(inputs.common(), state.geometry().dry(), options, seed);
                    withheld.addAll(mountain.rejectedProposals()); withheld.addAll(mountain.unavailableEvidence());
                    var candidate = new SpatialMetrePlanCompiler.Geometry(id, "mountain", mountain.dry(), null, mountain.materials());
                    var next = inspect(inputs.parent(), inputs.drainage(), candidate,
                            new RegionalTerrainValidator.Evidence(mountain, null, null, List.of()), null, columns);
                    if (next.audit().audit().accepted()) state = next;
                    else withheld.add(id + "/mountain: " + next.audit().audit().reasons());
                }
                var solid = SeededV4SolidAssembler.assembleEligible(inputs.common(), state.geometry().dry(), options, seed,
                        solidChoice(V1, seed, id));
                withheld.addAll(solid.rejectedProposals()); withheld.addAll(solid.unavailableEvidence());
                var candidate = new SpatialMetrePlanCompiler.Geometry(id, "solid", solid.dry(), null, solid.materials(),
                        materialCandidate(id, solid));
                var next = inspect(inputs.parent(), inputs.drainage(), candidate,
                        new RegionalTerrainValidator.Evidence(state.evidence().mountain(), solid, null, solid.sources()), null, columns);
                if (next.audit().audit().accepted()) state = next;
                else withheld.add(id + "/solid: " + next.audit().audit().reasons());
                var wet = SeededV4WetAssembler.assemble(inputs.common(), state.geometry().dry(), options, seed, id, "regional",
                        state.geometry().materials(), state.evidence().sources(), trace(state));
                withheld.addAll(wet.withheldReasons());
                var sources = new ArrayList<>(state.evidence().sources()); sources.addAll(wet.additionalSources());
                candidate = wet.selectedFinalGeometry();
                next = inspect(inputs.parent(), inputs.drainage(), candidate,
                        new RegionalTerrainValidator.Evidence(state.evidence().mountain(), state.evidence().solid(), wet, sources), null, columns);
                if (next.audit().audit().accepted()) state = next;
                else withheld.add(id + "/wet: " + next.audit().audit().reasons());
            } catch (IllegalArgumentException | IllegalStateException failure) {
                withheld.add(id + "/proposal-withheld: " + failure.getMessage());
            }
            states.add(state);
        }

        private void settleWaterDomain(ParentInputs inputs, String id, int columns, DomainState inherited,
                                       List<String> withheld, List<MetreSurfaceFlowCompiler.Result> physical,
                                       List<DomainState> states) {
            var state = inherited;
            if (options.enabled(ScientificGenerationOptions.Module.MOUNTAIN)
                    || options.enabled(ScientificGenerationOptions.Module.PEAK_RIDGE)) {
                try {
                    var mountain = SeededV4MountainAssembler.assemble(inputs.common(), state.geometry().dry(), options, seed);
                    withheld.addAll(mountain.rejectedProposals()); withheld.addAll(mountain.unavailableEvidence());
                    var candidate = new SpatialMetrePlanCompiler.Geometry(id, "local-mountain", mountain.dry(), null, mountain.materials());
                    var next = inspect(inputs.parent(), inputs.drainage(), candidate,
                            new RegionalTerrainValidator.Evidence(mountain, null, null, List.of()), null, columns);
                    if (next.audit().audit().accepted()) state = next;
                    else withheld.add(id + "/mountain: " + next.audit().audit().reasons());
                } catch (IllegalArgumentException | IllegalStateException failure) {
                    withheld.add(id + "/mountain: " + failure.getMessage());
                }
            }
            if (options.enabled(ScientificGenerationOptions.Module.DEBRIS)
                        || options.enabled(ScientificGenerationOptions.Module.ANCIENT_ICE)
                        || options.enabled(ScientificGenerationOptions.Module.RELICT_TONGUE)) {
                try {
                    var solid = SeededV4SolidAssembler.assembleEligible(inputs.common(), state.geometry().dry(), options, seed,
                            solidChoice(V2, seed, id));
                    withheld.addAll(solid.unavailableEvidence()); withheld.addAll(solid.rejectedProposals());
                    var trace = solid.eventLineage().orElseThrow();
                    var candidate = new SpatialMetrePlanCompiler.Geometry(id, "local-solid", solid.dry(), null, solid.materials(),
                            MetreGenerationEvents.candidate(solid.dry(), solid.materials(), null, id + "/local-solid", trace));
                    var next = inspect(inputs.parent(), inputs.drainage(), candidate,
                            new RegionalTerrainValidator.Evidence(state.evidence().mountain(), solid, null, solid.sources()), null, columns);
                    if (next.audit().audit().accepted()) state = next;
                    else withheld.add(id + "/solid: " + next.audit().audit().reasons());
                } catch (IllegalArgumentException | IllegalStateException failure) {
                    withheld.add(id + "/solid: " + failure.getMessage());
                }
            }
            if (options.enabled(ScientificGenerationOptions.Module.LAKES)) {
                try {
                    var modules = EnumSet.of(ScientificGenerationOptions.Module.LAKES);
                    var lake = SeededV4WetAssembler.assemble(inputs.common(), state.geometry().dry(),
                            new ScientificGenerationOptions(4, modules), seed, id, "regional-lake",
                            state.geometry().materials(), state.evidence().sources(), trace(state));
                    withheld.addAll(lake.withheldReasons());
                    var candidate = lake.selectedFinalGeometry();
                    if (candidate.water() != null) {
                        var controls = RegionalLakeControls.observe(candidate.water(), state.evidence().solid(), state.evidence().sources());
                        if (controls.complete()) {
                            var p = candidate.water().parent();
                            var budget = RegionalLakeControls.budget(controls, p.budget().netRecharge(), p.budget().leakConductance(), p.budget().receivingHead());
                            var updated = new StagedMetreHydrology.Parent(p.id() + "/" + controls.fingerprint(), p.conditionsFingerprint(),
                                    p.dryFingerprint(), p.seedX(), p.seedZ(), p.outlets(), budget);
                            var water = StagedMetreHydrology.compile(candidate.dry(), candidate.materials(), updated, columns)
                                    .withMaterialTrace(materialTrace(state));
                            candidate = new SpatialMetrePlanCompiler.Geometry(id, "regional-lake-controls", candidate.dry(), water,
                                    candidate.materials(), MetreGenerationEvents.candidate(candidate.dry(), candidate.materials(), water,
                                            id + "/regional-lake-controls", materialTrace(state)));
                            lake = new SeededV4WetAssembler.Result(candidate, lake.additionalSources(), lake.lakeBatchDiagnostic(),
                                    lake.lakeWaterBudget(), Optional.empty(), Optional.empty(), lake.withheldReasons());
                        }
                        var next = inspect(inputs.parent(), inputs.drainage(), candidate,
                                new RegionalTerrainValidator.Evidence(state.evidence().mountain(), state.evidence().solid(), lake,
                                        state.evidence().sources()), controls, columns);
                        if (next.audit().audit().accepted()) state = next;
                        else withheld.add(id + "/lake: " + next.audit().audit().reasons());
                    }
                } catch (IllegalArgumentException | IllegalStateException failure) {
                    withheld.add(id + "/lake: " + failure.getMessage());
                }
            }
            state = projectWaterDomain(inputs, state, physical, withheld);
            states.add(state);
            withheld.add(id + "/checks=" + state.audit().executed());
        }

        ParentWater compileParentWater(SettledDomains settled) {
            return new ParentWater(settled, List.copyOf(settled.physical()));
        }

        FinalDomains composeFinalDomains(ParentWater parentWater) {
            var settled = parentWater.settled();
            var reasons = new ArrayList<>(settled.withheld());
            var states = settled.states();
            var selected = new ArrayList<SpatialMetrePlanCompiler.Geometry>();
            var sources = new ArrayList<MetreErosionInventory.Source>();
            var audits = new TreeMap<String, RegionalTerrainValidator.Audit>();
            var directory = new TreeMap<String, DomainState>();
            for (var state : states) {
                selected.add(state.geometry()); sources.addAll(state.evidence().sources());
                audits.put(state.geometry().slotId(), state.audit().audit()); directory.put(key(state.geometry()), state);
            }
            return new FinalDomains(settled, selected, sources, audits, directory, reasons);
        }

        private DomainState projectWaterDomain(ParentInputs inputs, DomainState state,
                List<MetreSurfaceFlowCompiler.Result> physical, List<String> reasons) {
            if (options.enabled(ScientificGenerationOptions.Module.FLUVIAL) && state.geometry().water() == null) {
                    var observed = new ArrayList<MetreSurfaceFlowCompiler.Result>();
                    for (var process : physical) try {
                        var crop = MetreSurfaceFlowCompiler.project(state.geometry().dry(), state.geometry().materials(), List.of(process));
                        if (!crop.reaches().isEmpty()) observed.add(process);
                    } catch (IllegalArgumentException | IllegalStateException failure) {
                        reasons.add(state.geometry().slotId() + "/river-final-bed: " + failure.getMessage());
                    }
                    if (observed.isEmpty()) return state;
                    try {
                        var flow = MetreSurfaceFlowCompiler.project(state.geometry().dry(), state.geometry().materials(), observed);
                        var water = StagedMetreHydrology.flowOnly(flow, true);
                        var g = new SpatialMetrePlanCompiler.Geometry(state.geometry().slotId(), "parent-runoff-river",
                                state.geometry().dry(), water, state.geometry().materials(),
                                MetreGenerationEvents.candidate(state.geometry().dry(), state.geometry().materials(), water,
                                        state.geometry().slotId() + "/parent-runoff-river", materialTrace(state)));
                        var next = inspect(inputs.parent(), inputs.drainage(), g, state.evidence(), null,
                                state.geometry().dry().bounds().width() * state.geometry().dry().bounds().depth());
                        if (next.audit().audit().accepted()) state = next;
                        else reasons.add(state.geometry().slotId() + "/river: " + next.audit().audit().reasons());
                    } catch (IllegalArgumentException | IllegalStateException failure) {
                        reasons.add(state.geometry().slotId() + "/river: " + failure.getMessage());
                    }
            }
            return state;
        }

        RegionalAlpinePlanSource.Diagnostics freezeRegional(FinalDomains domains) {
            var settled = domains.settled();
            var inputs = settled.inputs();
            String version = waterRoute ? V2 : V1;
            var classifier = new SpatialMetrePlanCompiler.FinalGeometryClassifier() {
                @Override public String version() { return waterRoute ? RegionalChecks.VERSION : RegionalTerrainValidator.VERSION; }
                @Override public SpatialMetrePlanCompiler.FinalClassification observe(SpatialMetrePlanCompiler.Geometry geometry, int budget) {
                    var state = domains.directory().get(key(geometry));
                    if (!waterRoute) {
                        if (state == null) return new SpatialMetrePlanCompiler.FinalClassification(
                                SpatialMetrePlanCompiler.FinalRole.UNKNOWN, "regional:unwitnessed", key(geometry), "Exact local receipts absent");
                        var audit = new RegionalTerrainValidator().inspect(inputs.parent(), geometry, state.evidence(), budget);
                        var role = !audit.accepted() ? SpatialMetrePlanCompiler.FinalRole.UNKNOWN
                                : audit.frequency() == RegionalTerrainValidator.Frequency.RARE ? SpatialMetrePlanCompiler.FinalRole.SPECIAL
                                : SpatialMetrePlanCompiler.FinalRole.ORDINARY;
                        return new SpatialMetrePlanCompiler.FinalClassification(role,
                                "regional:" + audit.frequency().name().toLowerCase(Locale.ROOT), key(geometry),
                                audit.accepted() ? "Local and inherited obligations satisfied; no global-history certification" : audit.reasons().toString());
                    }
                    var audit = state == null || (long) geometry.dry().bounds().width() * geometry.dry().bounds().depth() > budget
                            ? null : state.audit().audit();
                    var role = audit == null || !audit.accepted() ? SpatialMetrePlanCompiler.FinalRole.UNKNOWN : SpatialMetrePlanCompiler.FinalRole.ORDINARY;
                    return new SpatialMetrePlanCompiler.FinalClassification(role, "regional:unclassified", key(geometry),
                            audit == null ? "Exact receipts absent" : "Selected topic checks; no world or rarity certification");
                }
            };
            var spatial = new SpatialMetrePlanCompiler.Parent("regional/alpine" + (waterRoute ? "-water" : "") + "/" + inputs.region(),
                    inputs.bounds(), !waterRoute ? "inherited-host/" + inputs.fieldFingerprint()
                            : inputs.drainage() == null ? "inherited-substrate/no-river-parent/" + inputs.fieldFingerprint()
                            : inputs.drainage().graph().fingerprint(), waterRoute ? inputs.parentFingerprint()
                            : "independently-audited-local-recharge/" + RegionalTerrainValidator.VERSION,
                    settled.slots(), ExhibitSelection.Mode.PRODUCTION_NATURAL);
            var frozen = SpatialMetrePlanCompiler.freezeNaturalSoftTarget(inputs.common(), 100_000,
                    NaturalDigests.digest(version, options.fingerprint(), inputs.fieldFingerprint(),
                            waterRoute ? RegionalChecks.VERSION : RegionalTerrainValidator.VERSION),
                    new SpatialMetrePlanCompiler.Criteria(24, 32), List.of(spatial), domains.sources(), classifier, version);
            var prepared = new ScientificSpatialPublicationFactory.Prepared(frozen, domains.selected(),
                    new ApprovedMetreCatalogue.Settings(16, Math.multiplyExact(inputs.bounds().width(), inputs.bounds().depth()), 64));
            return new RegionalAlpinePlanSource.Diagnostics(prepared, domains.audits(),
                    RegionalTerrainValidator.composition(domains.audits().values()), domains.reasons().stream().distinct().toList());
        }
    }

    record ParentInputs(long seed, NaturalMetrePlanSource.RegionKey region, StagedMetrePatch.Bounds bounds,
                        MetreRegionalEnvironment common, RegionalTerrainValidator.Parent parent,
                        RegionalParentDrainage drainage, String fieldFingerprint, String parentFingerprint) {}
    record DomainState(SpatialMetrePlanCompiler.Geometry geometry, RegionalTerrainValidator.Evidence evidence,
                       RegionalChecks.Result audit) {}
    record SettledDomains(ParentInputs inputs, List<SpatialMetrePlanCompiler.Slot> slots, List<DomainState> states,
                          List<MetreSurfaceFlowCompiler.Result> physical, List<String> withheld) {
        SettledDomains { slots = List.copyOf(slots); states = List.copyOf(states); physical = List.copyOf(physical); withheld = List.copyOf(withheld); }
    }
    record ParentWater(SettledDomains settled, List<MetreSurfaceFlowCompiler.Result> physical) {
        ParentWater { physical = List.copyOf(physical); }
    }
    record FinalDomains(SettledDomains settled, List<SpatialMetrePlanCompiler.Geometry> selected,
                        List<MetreErosionInventory.Source> sources, Map<String, RegionalTerrainValidator.Audit> audits,
                        Map<String, DomainState> directory, List<String> reasons) {
        FinalDomains { selected = List.copyOf(selected); sources = List.copyOf(sources); audits = Map.copyOf(audits); directory = Map.copyOf(directory); reasons = List.copyOf(reasons); }
    }

    private DomainState inspect(RegionalTerrainValidator.Parent parent, RegionalParentDrainage drainage,
            SpatialMetrePlanCompiler.Geometry geometry, RegionalTerrainValidator.Evidence evidence,
            RegionalLakeControls.Receipt controls, int columns) {
        return new DomainState(geometry, evidence,
                waterRoute ? RegionalChecks.inspect(new RegionalChecks.Context(parent, geometry, evidence, drainage, controls, columns))
                        : new RegionalChecks.Result(new RegionalTerrainValidator().inspect(parent, geometry, evidence, columns), List.of()));
    }

    private SeededV4SolidAssembler.SolidModule solidChoice(String version, long seed, String slotId) {
        var choices = new ArrayList<SeededV4SolidAssembler.SolidModule>();
        if (options.enabled(ScientificGenerationOptions.Module.DEBRIS)) choices.add(SeededV4SolidAssembler.SolidModule.DEBRIS);
        if (options.enabled(ScientificGenerationOptions.Module.ANCIENT_ICE)) choices.add(SeededV4SolidAssembler.SolidModule.ANCIENT_ICE);
        if (options.enabled(ScientificGenerationOptions.Module.RELICT_TONGUE)) choices.add(SeededV4SolidAssembler.SolidModule.RELICT_TONGUE);
        if (choices.isEmpty()) return SeededV4SolidAssembler.SolidModule.SUBSTRATE;
        long draw = Long.parseUnsignedLong(NaturalDigests.digest(version, Long.toString(seed), slotId).substring(0, 16), 16);
        return choices.get((int) Long.remainderUnsigned(draw, choices.size()));
    }

    private static MetreGenerationEvents.Lineage trace(DomainState state) {
        return state.evidence().solid() == null ? state.geometry().dry().lineage().orElseThrow()
                : state.evidence().solid().eventLineage().orElseThrow();
    }

    private static MetreGenerationEvents.Lineage materialTrace(DomainState state) {
        var trace = trace(state);
        return trace.current().stage() == MetreGenerationEvents.Stage.MATERIAL_SETTLEMENT ? trace
                : MetreGenerationEvents.append(trace, MetreGenerationEvents.Stage.MATERIAL_SETTLEMENT, state.geometry().materials().fingerprint());
    }

    private static MetreGenerationEvents.Lineage materialCandidate(String id, SeededV4SolidAssembler.Result solid) {
        var common = solid.dry().lineage().orElseThrow().environment();
        return SeededV4WetAssembler.assemble(common, solid.dry(), new ScientificGenerationOptions(4, Set.of()),
                common.seed(), id, "solid", solid.materials(), solid.sources(), solid.eventLineage().orElseThrow())
                .selectedFinalGeometry().lineage();
    }

    private static Set<Long> wetKeys(MetreSurfaceFlowCompiler.Result flow) {
        var keys = new HashSet<Long>(); var bounds = flow.dry().bounds();
        for (int z = bounds.minZ(); z < (long) bounds.minZ() + bounds.depth(); z++)
            for (int x = bounds.minX(); x < (long) bounds.minX() + bounds.width(); x++)
                if (flow.visibleColumn(x, z).isPresent()) keys.add(((long) x << 32) ^ (z & 0xffffffffL));
        return keys;
    }

    private static String key(SpatialMetrePlanCompiler.Geometry geometry) {
        return NaturalDigests.digest(geometry.slotId(), geometry.alternativeId(), geometry.lineage().fingerprint(),
                NaturalLandformWitness.geometryFingerprint(geometry.dry(), geometry.water(), geometry.materials()));
    }
}
