package com.geolab.worldgen.extension;

import com.geolab.worldgen.ScientificGenerationOptions;
import com.geolab.worldgen.extension.ExtensionCompiler.*;
import com.geolab.worldgen.extension.ExtensionTypes.*;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Main-based pure Java E01-E12 fixtures; not Minecraft or scientific calibration acceptance. */
public final class NaturalExtensionContractTest {
    private static int assertions;
    private static final Support SUPPORT = new Support(-3, -2, 3, 2, Scale.FEATURE);
    private static final Set<Capability> CONSUMERS = Set.of(Capability.GEOMETRY, Capability.MATERIAL,
            Capability.TRANSPORT, Capability.HYDROLOGY, Capability.TOPOLOGY);
    private static final Limits LIMITS = new Limits(10_000_000, 64, 32);
    public static void main(String[] args) {
        E01ExistingCapabilityModule(); E02PrivateParameters(); E03SnowbedDependency(); E04ExplicitAbsence();
        E05ParameterConsumption(); E06PublicConsequences(); E07MeasuredVariant(); E08BoundaryAndSharedBudget();
        E09TypedConflict(); E10IndependentRandomAndIdentity(); E11NaturalCounterexamples(); E12CapabilityBoundary();
        finiteBudgetAndTransaction(); compileGraphAndReadGuards(); providerAuthorityAndUncertainty();
        realizationReplayCellMaterialAndScopedHydrology(); solidLedgerAndBasinIdentity();
        finalRequiredTargetRollback(); finalOptionalTargetKeepsConsumedEffects(); finalIntactTargetAndReplay();
        finalVariantDetectionAndFailurePolicy();
        System.out.println("NaturalExtensionContractTest E01-E12 assertions=" + assertions);
    }
    private static Instance instance(Id module, String slot, Id variant, Map<String,Double> parameters, boolean required) {
        return new Instance(module, "parent/feature-1", slot, SUPPORT, ExtensionDemos.AFTER_DEPOSITION,
                variant, parameters, required);
    }
    private static Recipe recipe(List<Instance> instances, List<SourceFact<?>> facts) {
        return new Recipe(9812345L, 1, instances, facts, Map.of(), CONSUMERS, LIMITS);
    }
    private static List<SourceFact<?>> sources(double cold, double debris, boolean ice, double water) {
        return List.of(new SourceFact<>(ExtensionDemos.COLD_FRACTION, new FactValue.Present<>(cold), SUPPORT, "climate/1"),
                new SourceFact<>(ExtensionDemos.AVAILABLE_SOURCE, new FactValue.Present<>(debris), SUPPORT, "parent-stock/1"),
                new SourceFact<>(ExtensionDemos.ICE_MARGIN, new FactValue.Present<>(ice), SUPPORT, "ice-history/1"),
                new SourceFact<>(ExtensionDemos.WATER_SUPPLY, new FactValue.Present<>(water), SUPPORT, "supply/1"));
    }
    private static PhysicalState flat(double debris) {
        Map<Cell,PhysicalState.Column> columns = new HashMap<>();
        for (int x = SUPPORT.minX(); x <= SUPPORT.maxX(); x++) for (int z = SUPPORT.minZ(); z <= SUPPORT.maxZ(); z++)
            columns.put(new Cell(x, z), new PhysicalState.Column(10, 0, List.of()));
        return new PhysicalState(columns, Map.of(ExtensionDemos.SOURCE, debris),
                Map.of(ExtensionDemos.BASIN, new EffectBundle.BasinHydro(10, 0, 10, 0, false)));
    }
    private static Execution run(Id id, Map<String,Double> parameters) {
        return ExtensionCompiler.compile(ExtensionDemos.registry(), recipe(List.of(instance(id, "slot", null, parameters, true)),
                sources(1, 100, true, 100))).execute(flat(100));
    }
    private static void E01ExistingCapabilityModule() {
        Execution result = run(ExtensionDemos.RAMPART, Map.of());
        check(result.instances().getFirst().generated(), "E01 namespaced extension registered/generated without enum expansion");
        check(result.effects().getFirst().neededCapabilities().stream().allMatch(CONSUMERS::contains), "E01 only existing capabilities");
        check(!Set.of(ScientificGenerationOptions.Module.values()).contains(ExtensionDemos.RAMPART), "E01 ID is not an enum member");
        ExtensionRegistry builtins = BuiltInModules.registry();
        check(builtins.modules().size() == 8, "all eight existing V4 modules registered");
        for (var legacy : ScientificGenerationOptions.Module.values()) {
            check(builtins.modules().containsKey(BuiltInModules.id(legacy)), "legacy mapping is stable namespace identity");
            BuiltInModules.registerAdapter(builtins, legacy, context -> new EffectBundle(
                    List.of(new EffectBundle.ColumnDelta(new Cell(0, 0), 1, 0, List.of())), List.of(), List.of(),
                    Map.of(), Map.of(), Set.of(), context.support(), context.epoch(), context.provenance(),
                    Set.of(StateKey.BASIN, StateKey.HYDROLOGY)));
        }
        var selected = Set.of(BuiltInModules.id(ScientificGenerationOptions.Module.PEAK_RIDGE));
        check(builtins.definitionSignature(selected, Map.of()).length() == 64, "executable legacy adapter closure binds profile");
        Execution nativeAdapter = ExtensionCompiler.compile(builtins, recipe(List.of(instance(selected.iterator().next(), "native", null, Map.of(), true)), List.of()))
                .execute(flat(0));
        check(nativeAdapter.finalSnapshot().column(new Cell(0, 0)).bedrockY() == 11, "actual native executor result is applied");
    }
    private static void E02PrivateParameters() {
        Execution rampart = run(ExtensionDemos.RAMPART, Map.of("depositionSpread", 2.0));
        check(rampart.instances().getFirst().parameters().value() instanceof ExtensionDemos.RampartParams, "E02 typed per-module parameters");
        check(ExtensionDemos.registry().modules().get(ExtensionDemos.PEAK).privateParameters().fields().size() == 2,
                "E02 unrelated module has no zero-filled rampart fields");
        rejects(() -> run(ExtensionDemos.PEAK, Map.of("depositionSpread", 2.0)), "E02 controls cannot leak across modules");
        rejects(() -> run(ExtensionDemos.RAMPART, Map.of("snowbed_persistence_fraction", 1.0)), "facts are not parameter overrides");
    }
    private static void E03SnowbedDependency() {
        Compiled compiled = ExtensionCompiler.compile(ExtensionDemos.registry(), recipe(
                List.of(instance(ExtensionDemos.RAMPART, "snow", null, Map.of(), true)), sources(0.75, 100, true, 100)));
        check(compiled.cachedFacts() == 0, "E03 facts stay lazy until queried");
        FactValue<Double> snow = compiled.executeFact(ExtensionDemos.SNOWBED, SUPPORT);
        check(snow instanceof FactValue.Present<Double> present && Math.abs(present.value() - 0.6) < 1e-12,
                "E03 upstream producer executes from actual source fact");
        Execution result = compiled.execute(flat(100));
        check(result.factEvaluations() == 0 && compiled.cachedFacts() == 1, "E03 same support/time/version cached, not random resampling");
        rejects(() -> compiled.executeFact(ExtensionDemos.SNOWBED, new Support(-4, -2, 3, 2, Scale.FEATURE)),
                "unplanned support cannot query cached neighbors");
    }
    private static void E04ExplicitAbsence() {
        var optional = instance(ExtensionDemos.RAMPART, "absent", null, Map.of(), false);
        List<SourceFact<?>> noClimate = sources(1, 100, true, 100).stream()
                .filter(source -> !source.definition().key().equals(ExtensionDemos.COLD_FRACTION.key())).toList();
        Execution missing = ExtensionCompiler.compile(ExtensionDemos.registry(), recipe(List.of(optional), noClimate)).execute(flat(100));
        Execution absent = ExtensionCompiler.compile(ExtensionDemos.registry(), recipe(List.of(optional), sources(0, 100, true, 100))).execute(flat(100));
        check(missing.instances().getFirst().reason().contains("MissingProvider"), "E04 unimplemented input distinguished");
        check(absent.instances().getFirst().reason().contains("NotApplicable"), "E04 real no-snow distinguished");
        rejects(() -> ExtensionCompiler.compile(ExtensionDemos.registry(), recipe(
                List.of(instance(ExtensionDemos.RAMPART, "required", null, Map.of(), true)), noClimate)), "required missing provider fails compile");
        rejects(() -> ExtensionCompiler.compile(ExtensionDemos.registry(), recipe(
                List.of(instance(ExtensionDemos.RAMPART, "required", null, Map.of(), true)), sources(0, 100, true, 100))).execute(flat(100)),
                "required real absence fails explicitly");
    }
    private static void E05ParameterConsumption() {
        Execution narrow = run(ExtensionDemos.RAMPART, Map.of("depositionSpread", 0.25));
        Execution wide = run(ExtensionDemos.RAMPART, Map.of("depositionSpread", 8.0));
        double narrowCenter = narrow.finalSnapshot().column(new Cell(0, 0)).sedimentThickness();
        double wideCenter = wide.finalSnapshot().column(new Cell(0, 0)).sedimentThickness();
        check(narrowCenter > wideCenter * 3, "E05 distribution width consumed by actual deposition geometry");
        check(close(deposited(narrow), deposited(wide)), "E05 spread redistributes, never creates material");
        rejects(() -> run(ExtensionDemos.RAMPART, Map.of("depositionSpread", 999.0)), "hard private bounds cannot be bypassed");
    }
    private static void E06PublicConsequences() {
        Execution low = run(ExtensionDemos.MORAINE, Map.of("depositionEfficiency", 0.25, "conductivity", 0.01));
        Execution high = run(ExtensionDemos.MORAINE, Map.of("depositionEfficiency", 0.75, "conductivity", 0.8));
        var a = low.finalSnapshot().basins().get(ExtensionDemos.BASIN);
        var b = high.finalSnapshot().basins().get(ExtensionDemos.BASIN);
        check(b.outletY() > a.outletY() && b.capacity() > a.capacity(), "E06 moraine modifies basin outlet/capacity");
        check(b.conductance() > a.conductance(), "E06 hydro solver consumes public material conductivity");
        check(low.effects().getFirst().invalidations().containsAll(Set.of(StateKey.BASIN, StateKey.HYDROLOGY)), "E06 upstream change invalidates dependents");
        check(!high.finalSnapshot().invalidations().contains(StateKey.HYDROLOGY), "E06 downstream state recomputed before publication");
        check(high.finalSnapshot().affectedParentPorts().contains(ExtensionDemos.BASIN + "/parent-outlet"), "parent boundary consequences exposed");
    }
    private static void E07MeasuredVariant() {
        Instance asymmetric = instance(ExtensionDemos.PEAK, "peak", ExtensionDemos.ASYMMETRIC_PEAK, Map.of(), true);
        Execution result = ExtensionCompiler.compile(ExtensionDemos.registry(), recipe(List.of(asymmetric), List.of())).execute(flat(0));
        check(result.instances().getFirst().variantDetection().measurements().get("halfVolumeAsymmetry") > 0.2,
                "E07 conditioned parameters yield measured asymmetric geometry");
        rejects(() -> ExtensionCompiler.compile(ExtensionDemos.registry(), recipe(List.of(
                instance(ExtensionDemos.PEAK, "fake", ExtensionDemos.ASYMMETRIC_PEAK, Map.of("eccentricity", 0.0), true)), List.of())).execute(flat(0)),
                "E07 labels cannot override hard asymmetric requirement");
        ModuleSpec.Observation symmetric = new ModuleSpec.Observation(flat(0).snapshot(), SUPPORT, ExtensionDemos.AFTER_DEPOSITION,
                run(ExtensionDemos.PEAK, Map.of()).effects());
        check(!ExtensionDemos.registry().variants().get(ExtensionDemos.ASYMMETRIC_PEAK).detector().detect(symmetric).matches(),
                "E07 symmetric output does not receive asymmetric label");
    }
    private static void E08BoundaryAndSharedBudget() {
        Compiled compiled = ExtensionCompiler.compile(ExtensionDemos.registry(), recipe(
                List.of(instance(ExtensionDemos.MORAINE, "cross-boundary", null, Map.of(), true)), sources(1, 100, true, 100)));
        PhysicalState world = flat(100); Execution first = compiled.execute(world); double remaining = world.snapshot().inventory().get(ExtensionDemos.SOURCE);
        Execution repeated = compiled.execute(world);
        check(repeated.effects().isEmpty(), "E08 replay emits no already-realized effects to a downstream consumer");
        check(close(remaining, world.snapshot().inventory().get(ExtensionDemos.SOURCE)), "E08 canonical event deduplicates generation/source debit");
        check(first.finalSnapshot().columns().equals(repeated.finalSnapshot().columns()), "E08 chunk visit replay does not duplicate deposit");
        check(first.finalSnapshot().column(new Cell(3, -2)).sedimentThickness() > 0
                && first.finalSnapshot().column(new Cell(3, 2)).sedimentThickness() > 0, "E08 complete cross-boundary deposit support");
        Map<Cell,PhysicalState.Column> outside = new HashMap<>(flat(100).snapshot().columns());
        outside.put(new Cell(20, 20), new PhysicalState.Column(999, 0, List.of()));
        Execution neighbor = compiled.execute(new PhysicalState(outside, Map.of(ExtensionDemos.SOURCE, 100.0), flat(100).snapshot().basins()));
        check(first.effects().equals(neighbor.effects()), "E08 unrelated loaded neighbor state cannot alter complete-support result");
        PhysicalState exhausted = flat(10); var before = exhausted.snapshot();
        rejects(() -> exhausted.apply(first.effects().getFirst()), "E08 same material cannot be borrowed from missing source");
        check(exhausted.snapshot().equals(before), "E08 rejected shared source debit leaves entire state unchanged");
    }
    private static void E09TypedConflict() {
        ExtensionRegistry registry = ExtensionDemos.registry();
        FactDefinition<Double> wrongUnit = new FactDefinition<>(ExtensionDemos.SNOWBED.key(), 1, Double.class,
                Unit.MODEL_METRE, "Not ratio", Scale.FEATURE, ExtensionDemos.HISTORICAL, "same-range/1", value -> true, Quality.PROXY);
        rejects(() -> registry.registerFact(wrongUnit), "E09 ratio cannot masquerade as length");
        FactDefinition<Double> wrongTime = new FactDefinition<>(ExtensionDemos.SNOWBED.key(), 1, Double.class,
                Unit.RATIO, "Not historical", Scale.FEATURE, ExtensionDemos.AFTER_DEPOSITION, "ratio/1", value -> true, Quality.PROXY);
        rejects(() -> registry.registerFact(wrongTime), "E09 epoch mismatch rejected");
        rejects(() -> new SourceFact<>(ExtensionDemos.SNOWBED, new FactValue.Present<>(1.1), SUPPORT, "bad/1"), "out-of-range fact rejected, not clamped");
        rejects(() -> recipe(List.of(), List.of(sources(1, 100, true, 100).getFirst(), sources(1, 100, true, 100).getFirst())),
                "duplicate input producer without reducer rejected");
        rejects(() -> registry.registerProvider(registry.providers().get(ExtensionDemos.SNOWBED_PROVIDER)), "duplicate provider ID rejected");
    }
    private static void E10IndependentRandomAndIdentity() {
        ExtensionRegistry registry = ExtensionDemos.registry();
        Recipe original = recipe(List.of(instance(ExtensionDemos.RAMPART, "random", null, Map.of(), true)), sources(1, 100, true, 100));
        Compiled old = ExtensionCompiler.compile(registry, original); String oldSignature = old.signature();
        ModuleRandom stream = new ModuleRandom(original.worldSeed(), original.coreRandomProtocolRevision(), "parent/feature-1", ExtensionDemos.RAMPART, 1, "random");
        long draw = stream.bits("depositionSpread", 0);
        String profile = registry.definitionSignature(Set.of(ExtensionDemos.RAMPART), Map.of());
        registerEmpty(registry, new Id("other:unrelated"), new Id("other:noop"));
        check(profile.equals(registry.definitionSignature(Set.of(ExtensionDemos.RAMPART), Map.of())), "E10 unrelated registry entry cannot change profile closure");
        Instance outside = new Instance(new Id("other:unrelated"), "parent/unrelated", "slot", SUPPORT,
                ExtensionDemos.AFTER_DEPOSITION, null, Map.of(), false);
        Compiled added = ExtensionCompiler.compile(registry, recipe(List.of(original.instances().getFirst(), outside), original.sourceFacts()));
        check(!added.signature().equals(oldSignature), "E10 full recipe/cache identity includes added enabled module");
        check(draw == stream.bits("depositionSpread", 0), "E10 independent keyed stream excludes full recipe signature");
        Execution oldRun = old.execute(flat(100)); Execution addedRun = added.execute(flat(100));
        check(oldRun.effects().equals(addedRun.effects().stream()
                .filter(effect -> effect.provenance().moduleId().equals(ExtensionDemos.RAMPART)).toList()),
                "E10 insertion does not alter independent module effects");
        check(oldRun.effects().equals(ExtensionCompiler.compile(registry, original).execute(flat(100)).effects()), "E10 old frozen recipe output is reproducible");
        check(new ModuleRandom(original.worldSeed(), 1, "parent/feature-1", ExtensionDemos.RAMPART, 2, "random")
                .bits("depositionSpread", 0) != draw, "module random revision isolates intentional local changes");
        check(new ModuleRandom(original.worldSeed(), 2, "parent/feature-1", ExtensionDemos.RAMPART, 1, "random")
                .bits("depositionSpread", 0) != draw, "core protocol revision explicitly permits global change");
        Compiled newClimate = ExtensionCompiler.compile(registry, recipe(original.instances(), sources(0.5, 100, true, 100)));
        check(!newClimate.signature().equals(oldSignature), "source content/version participate in fact cache isolation");
        check(!close(deposited(newClimate.execute(flat(100))), deposited(oldRun)), "changed upstream facts cannot hit stale old cache");
        rejects(() -> registry.definitionSignature(Set.of(new Id("other:unknown")), Map.of()), "unknown IDs do not get a profile signature");
        Id randomId = new Id("test:random_peak"), randomOp = new Id("test:random_peak_op");
        ParameterSchema<RandomParameters> randomSchema = new ParameterSchema<>(1, RandomParameters.class,
                Map.of("height", new ParameterSchema.Field(Unit.MODEL_METRE, 1, 20, 10, true, "feature_instance")),
                "keyed-height/1", input -> new RandomParameters(input.value("height") * (0.9 + input.random().unit("height", 0) * 0.2)),
                parameters -> parameters.height >= 1 && parameters.height <= 20);
        registry.registerModule(new ModuleSpec<>(randomId, "1", 1, "fixture", Set.of(), Set.of(), randomSchema,
                List.of(), List.of(randomOp), Set.of(Capability.GEOMETRY), AbsencePolicy.REQUIRED, "geometry-height/1",
                observation -> new ModuleSpec.Detection(!observation.effects().isEmpty(), Set.of("peak"), Map.of(), "height measured"), List.of()));
        registry.registerOperator(new ProcessOperator(randomOp, "1", 1, List.of(), Set.of(),
                Set.of(StateKey.GEOMETRY, StateKey.BASIN, StateKey.HYDROLOGY), Set.of(), 0, new WorkBudget(4096, 4096),
                Set.of(Capability.GEOMETRY), context -> new EffectBundle(List.of(new EffectBundle.ColumnDelta(new Cell(0, 0),
                        context.parameters(RandomParameters.class).height, 0, List.of())), List.of(), List.of(), Map.of(), Map.of(), Set.of(),
                        context.support(), context.epoch(), context.provenance(), Set.of(StateKey.BASIN, StateKey.HYDROLOGY))));
        Instance randomInstance = instance(randomId, "random-consumer", null, Map.of(), true);
        Execution alone = ExtensionCompiler.compile(registry, recipe(List.of(randomInstance), List.of())).execute(flat(0));
        Execution inserted = ExtensionCompiler.compile(registry, recipe(List.of(outside, randomInstance), List.of())).execute(flat(0));
        check(alone.instances().getFirst().parameters().value().equals(inserted.instances().stream()
                .filter(result -> result.moduleId().equals(randomId)).findFirst().orElseThrow().parameters().value()),
                "E10 actual private resolver consumes unchanged independent random draw after unrelated insertion");
        check(alone.effects().getFirst().equals(inserted.effects().stream().filter(effect -> effect.provenance().moduleId().equals(randomId))
                .findFirst().orElseThrow()), "E10 independently sampled private value changes actual geometry reproducibly");
    }
    private static void E11NaturalCounterexamples() {
        for (List<SourceFact<?>> facts : List.of(sources(0, 100, true, 100), sources(1, 0, true, 100))) {
            Execution result = ExtensionCompiler.compile(ExtensionDemos.registry(), recipe(
                    List.of(instance(ExtensionDemos.RAMPART, "counterexample", null, Map.of(), false)), facts)).execute(flat(0));
            check(!result.instances().getFirst().generated() && result.effects().isEmpty(), "E11 no snow/source creates no fake rampart");
        }
        Execution noIce = ExtensionCompiler.compile(ExtensionDemos.registry(), recipe(
                List.of(instance(ExtensionDemos.MORAINE, "no-ice", null, Map.of(), false)), sources(1, 100, false, 100))).execute(flat(100));
        check(!noIce.instances().getFirst().generated() && noIce.effects().isEmpty(), "E11 no ancient ice cannot be rebranded as moraine");
        Execution noWater = ExtensionCompiler.compile(ExtensionDemos.registry(), recipe(
                List.of(instance(ExtensionDemos.MORAINE, "dry", null, Map.of(), true)), sources(1, 100, true, 0))).execute(flat(100));
        check(!noWater.finalSnapshot().basins().get(ExtensionDemos.BASIN).hasWater(), "E11 moraine does not force a lake without water");
    }
    private static void E12CapabilityBoundary() {
        ExtensionRegistry registry = BuiltInModules.registry();
        rejects(() -> ExtensionCompiler.compile(registry, recipe(List.of(instance(BuiltInModules.id(ScientificGenerationOptions.Module.PEAK_RIDGE),
                "missing", null, Map.of(), true)), List.of())), "E12 named recipe without executable adapter rejected");
        Id id = new Id("test:voids"), op = new Id("test:void_operator");
        registerCustom(registry, id, op, Set.of(Capability.GEOMETRY, Capability.MULTI_SPAN_3D), Set.of(),
                Set.of(StateKey.GEOMETRY, StateKey.BASIN, StateKey.HYDROLOGY), 0, context -> voidEffect(context));
        rejects(() -> ExtensionCompiler.compile(registry, recipe(List.of(instance(id, "void", null, Map.of(), true)), List.of())),
                "E12 multi-span needs a registered standard consumer at compile time");
        ExtensionRegistry malicious = new ExtensionRegistry();
        registerCustom(malicious, id, op, Set.of(Capability.GEOMETRY), Set.of(),
                Set.of(StateKey.GEOMETRY, StateKey.BASIN, StateKey.HYDROLOGY), 0, NaturalExtensionContractTest::voidEffect);
        PhysicalState state = flat(0); var before = state.snapshot();
        rejects(() -> ExtensionCompiler.compile(malicious, recipe(List.of(instance(id, "hidden", null, Map.of(), true)), List.of())).execute(state),
                "undeclared multi-span output is rejected at execution too");
        check(state.snapshot().equals(before), "unsupported output cannot partially publish");
    }
    private static EffectBundle voidEffect(ProcessOperator.Context context) {
        return new EffectBundle(List.of(new EffectBundle.ColumnDelta(new Cell(0, 0), 0, 0,
                List.of(new EffectBundle.Span(2, 3), new EffectBundle.Span(5, 6)))), List.of(), List.of(),
                Map.of(), Map.of(), Set.of(), context.support(), context.epoch(), context.provenance(), Set.of(StateKey.BASIN, StateKey.HYDROLOGY));
    }
    private static void finiteBudgetAndTransaction() {
        ExtensionRegistry registry = ExtensionDemos.registry(); Instance rampart = instance(ExtensionDemos.RAMPART, "budget", null, Map.of(), true);
        Recipe tooSmall = new Recipe(1, 1, List.of(rampart), sources(1, 100, true, 100), Map.of(), CONSUMERS, new Limits(1, 1, 0));
        rejects(() -> ExtensionCompiler.compile(registry, tooSmall), "compiled provider/process closure fits finite total budget");
        Id id = new Id("test:overwork"), op = new Id("test:overwork_op");
        registerCustom(registry, id, op, Set.of(), Set.of(), Set.of(), 0, context -> {
            context.consumeWork(Long.MAX_VALUE); return EffectBundle.empty(context.support(), context.epoch(), context.provenance());
        });
        PhysicalState state = flat(100); var before = state.snapshot();
        rejects(() -> ExtensionCompiler.compile(registry, recipe(List.of(instance(id, "work", null, Map.of(), true)), List.of())).execute(state),
                "operator actual work cannot exceed its bound");
        check(before.equals(state.snapshot()), "failed entire execution remains transactional");
        Id falseId = new Id("test:false_target"), falseOp = new Id("test:false_op");
        ModuleSpec<BuiltInModules.NoParameters> falseModule = customModule(falseId, falseOp, Set.of(Capability.GEOMETRY),
                observation -> new ModuleSpec.Detection(false, Set.of(), Map.of(), "independent predicate not met"));
        registry.registerModule(falseModule);
        registry.registerOperator(new ProcessOperator(falseOp, "1", 1, List.of(), Set.of(),
                Set.of(StateKey.GEOMETRY, StateKey.BASIN, StateKey.HYDROLOGY), Set.of(), 0, new WorkBudget(4096, 4096),
                Set.of(Capability.GEOMETRY), context -> new EffectBundle(List.of(new EffectBundle.ColumnDelta(new Cell(0, 0), 1, 0, List.of())),
                        List.of(), List.of(), Map.of(), Map.of(), Set.of(), context.support(), context.epoch(), context.provenance(),
                        Set.of(StateKey.BASIN, StateKey.HYDROLOGY))));
        Execution failed = ExtensionCompiler.compile(registry, recipe(List.of(instance(falseId, "false", null, Map.of(), false)), List.of())).execute(state);
        check(!failed.instances().getFirst().generated() && failed.effects().isEmpty() && state.snapshot().equals(before),
                "false optional detector rolls back physical changes and cannot keep a label");
    }
    private static final Id FINAL_TARGET = new Id("test:final_target");
    private static final Id FINAL_VARIANT = new Id("test:final_tall_variant");
    private static Compiled finalDetectionFixture(double erosion, boolean required, Id variant, AbsencePolicy variantPolicy) {
        ExtensionRegistry registry = new ExtensionRegistry();
        Id uplift = new Id("test:final_uplift"), downstream = new Id("test:final_downstream"),
                erode = new Id("test:final_erosion");
        Cell center = new Cell(0, 0), marker = new Cell(1, 0);
        Set<StateKey> writes = Set.of(StateKey.GEOMETRY, StateKey.BASIN, StateKey.HYDROLOGY);
        registry.registerModule(customModule(FINAL_TARGET, uplift, Set.of(Capability.GEOMETRY), observation -> {
            check(observation.support().equals(SUPPORT.expand(1))
                    && observation.epoch().equals(ExtensionDemos.AFTER_DEPOSITION),
                    "final detection preserves the instance's complete planned support and epoch");
            check(observation.effects().size() == 1
                    && observation.effects().getFirst().provenance().moduleId().equals(FINAL_TARGET)
                    && close(observation.effects().getFirst().geometryDelta().getFirst().bedrockDelta(), 2),
                    "final detection receives only this instance's committed effects, including replay");
            double height = observation.state().column(center).bedrockY();
            return new ModuleSpec.Detection(height >= 11, height >= 11 ? Set.of("raised-target") : Set.of(),
                    Map.of("height", height, "downstreamHeight", observation.state().column(marker).bedrockY()),
                    height >= 11 ? "target relief measured" : "target relief eroded");
        }));
        registry.registerOperator(new ProcessOperator(uplift, "1", 1, List.of(), Set.of(), writes, Set.of(), 1,
                new WorkBudget(4096, 4096), Set.of(Capability.GEOMETRY), context ->
                        new EffectBundle(List.of(new EffectBundle.ColumnDelta(center, 2, 0, List.of())),
                                List.of(), List.of(), Map.of(), Map.of(), Set.of(), context.support(), context.epoch(),
                                context.provenance(), Set.of(StateKey.BASIN, StateKey.HYDROLOGY))));
        registry.registerModule(customModule(downstream, erode, Set.of(Capability.GEOMETRY), observation ->
                new ModuleSpec.Detection(close(observation.state().column(marker).bedrockY(), 12), Set.of(), Map.of(),
                        "downstream geometry consumed uplift")));
        registry.registerOperator(new ProcessOperator(erode, "1", 2, List.of(), Set.of(StateKey.GEOMETRY), writes,
                Set.of(), 0, new WorkBudget(4096, 4096), Set.of(Capability.GEOMETRY), context -> {
            double consumedRelief = context.column(center).bedrockY() - 10;
            return new EffectBundle(List.of(new EffectBundle.ColumnDelta(center, -erosion, 0, List.of()),
                    new EffectBundle.ColumnDelta(marker, consumedRelief, 0, List.of())), List.of(), List.of(),
                    Map.of(), Map.of(), Set.of(), context.support(), context.epoch(), context.provenance(),
                    Set.of(StateKey.BASIN, StateKey.HYDROLOGY));
        }));
        registry.registerVariant(new VariantSpec<BuiltInModules.NoParameters>(FINAL_VARIANT, FINAL_TARGET, 1,
                List.of(), (facts, support) -> true, Map.of(), (parameters, facts) -> true, List.of(), Set.of(), Set.of(),
                0, Set.of(), 1, variantPolicy, "final-height/1", observation -> {
            double height = observation.state().column(center).bedrockY();
            return new ModuleSpec.Detection(height >= 12, height >= 12 ? Set.of("tall-target") : Set.of(),
                    Map.of("variantHeight", height), height >= 12 ? "tall relief measured" : "tall relief eroded");
        }, List.of()));
        return ExtensionCompiler.compile(registry, recipe(List.of(
                instance(FINAL_TARGET, "uplift", variant, Map.of(), required),
                instance(downstream, "erosion", null, Map.of(), true)), List.of()));
    }
    private static InstanceResult finalTarget(Execution execution) {
        return execution.instances().stream().filter(result -> result.moduleId().equals(FINAL_TARGET)).findFirst().orElseThrow();
    }
    private static void finalRequiredTargetRollback() {
        PhysicalState state = flat(0); var before = state.snapshot();
        rejects(() -> finalDetectionFixture(2, true, null, AbsencePolicy.SKIP_WITH_REASON).execute(state),
                "later erosion invalidates an earlier required target at final publication");
        check(state.snapshot().equals(before), "final required failure rolls back the entire shared-state transaction");
    }
    private static void finalOptionalTargetKeepsConsumedEffects() {
        PhysicalState state = flat(0);
        Execution execution = finalDetectionFixture(2, false, null, AbsencePolicy.SKIP_WITH_REASON).execute(state);
        InstanceResult target = finalTarget(execution);
        check(!target.generated() && !target.detection().matches()
                && target.reason().contains("Final measured target failed") && target.reason().contains("retained"),
                "eroded optional target reports final absence, never an earlier success label");
        check(execution.effects().size() == 2 && execution.finalSnapshot().appliedEvents().size() == 2
                && close(state.snapshot().column(new Cell(0, 0)).bedrockY(), 10)
                && close(state.snapshot().column(new Cell(1, 0)).bedrockY(), 12),
                "optional final absence retains committed uplift consumed by downstream geometry");
        check(execution.instances().stream().filter(result -> !result.moduleId().equals(FINAL_TARGET)).allMatch(InstanceResult::generated),
                "later dependent output remains independently valid");
    }
    private static void finalIntactTargetAndReplay() {
        Compiled compiled = finalDetectionFixture(0, true, FINAL_VARIANT, AbsencePolicy.SKIP_WITH_REASON);
        PhysicalState state = flat(0); Execution first = compiled.execute(state); var beforeReplay = state.snapshot();
        InstanceResult target = finalTarget(first);
        check(target.generated() && target.detection().matches() && target.variantDetection().matches()
                && close(target.detection().measurements().get("downstreamHeight"), 12),
                "intact target and variant use the final shared snapshot, not the immediate candidate");
        Execution replay = compiled.execute(state);
        check(replay.effects().isEmpty() && finalTarget(replay).generated() && state.snapshot().equals(beforeReplay),
                "final recheck receives replayed committed effects without republishing or duplicating them");
    }
    private static void finalVariantDetectionAndFailurePolicy() {
        PhysicalState required = flat(0); var before = required.snapshot();
        rejects(() -> finalDetectionFixture(1, false, FINAL_VARIANT, AbsencePolicy.REQUIRED).execute(required),
                "required variant final failure rejects even when the base target still matches");
        check(required.snapshot().equals(before), "required final variant failure preserves the original state");
        Execution optional = finalDetectionFixture(1, false, FINAL_VARIANT, AbsencePolicy.SKIP_WITH_REASON).execute(flat(0));
        InstanceResult target = finalTarget(optional);
        check(!target.generated() && target.detection().matches() && !target.variantDetection().matches()
                && close(target.variantDetection().measurements().get("variantHeight"), 11),
                "optional variant cannot retain a success label after later erosion breaks only its predicate");
        check(optional.effects().size() == 2, "optional final variant failure retains physically consumed effects");
    }
    private static void compileGraphAndReadGuards() {
        ExtensionRegistry registry = new ExtensionRegistry();
        Id id = new Id("test:undeclared"), op = new Id("test:undeclared_op");
        registerCustom(registry, id, op, Set.of(), Set.of(), Set.of(), 0, context -> {
            context.column(new Cell(0, 0)); return EffectBundle.empty(context.support(), context.epoch(), context.provenance());
        });
        rejects(() -> ExtensionCompiler.compile(registry, recipe(List.of(instance(id, "read", null, Map.of(), true)), List.of())).execute(flat(0)),
                "physical read declarations are executable guards");
        FactDefinition<Double> first = numeric(new Id("test:first")), second = numeric(new Id("test:second"));
        registry.registerProvider(new FactProvider<>(new Id("test:first_provider"), "1", first,
                List.of(new FactDefinition.Requirement<>(second)), 0, 1, new WorkBudget(4096, 4096), List.of(), context -> new FactValue.Present<>(1.0)));
        registry.registerProvider(new FactProvider<>(new Id("test:second_provider"), "1", second,
                List.of(new FactDefinition.Requirement<>(first)), 0, 1, new WorkBudget(4096, 4096), List.of(), context -> new FactValue.Present<>(1.0)));
        Id cycleId = new Id("test:cycle"), cycleOp = new Id("test:cycle_op");
        registry.registerModule(new ModuleSpec<>(cycleId, "1", 1, "test", Set.of(), Set.of(), noParams(),
                List.of(new FactDefinition.Requirement<>(first)), List.of(cycleOp), Set.of(), AbsencePolicy.REQUIRED,
                "test/1", observation -> new ModuleSpec.Detection(true, Set.of(), Map.of(), "test"), List.of()));
        registry.registerOperator(new ProcessOperator(cycleOp, "1", 0, List.of(), Set.of(), Set.of(), Set.of(), 0,
                new WorkBudget(4096, 4096), Set.of(), context -> EffectBundle.empty(context.support(), context.epoch(), context.provenance())));
        rejects(() -> ExtensionCompiler.compile(registry, recipe(List.of(instance(cycleId, "cycle", null, Map.of(), true)), List.of())),
                "recursive halo growth cannot hide a provider dependency cycle");
        Id stages = new Id("test:stages"), a = new Id("test:a"), b = new Id("test:b");
        ExtensionRegistry processCycle = new ExtensionRegistry();
        processCycle.registerModule(new ModuleSpec<>(stages, "1", 1, "test", Set.of(), Set.of(), noParams(), List.of(),
                List.of(a, b), Set.of(), AbsencePolicy.REQUIRED, "test/1",
                observation -> new ModuleSpec.Detection(true, Set.of(), Map.of(), "test"), List.of()));
        for (Id current : List.of(a, b)) processCycle.registerOperator(new ProcessOperator(current, "1", 0, List.of(),
                Set.of(), Set.of(), Set.of(current.equals(a) ? b : a), 0, new WorkBudget(4096, 4096), Set.of(),
                context -> EffectBundle.empty(context.support(), context.epoch(), context.provenance())));
        rejects(() -> ExtensionCompiler.compile(processCycle, recipe(List.of(instance(stages, "process-cycle", null, Map.of(), true)), List.of())),
                "process dependency cycles rejected before work");
    }
    private static void providerAuthorityAndUncertainty() {
        ExtensionRegistry registry = ExtensionDemos.registry();
        registry.registerProvider(new FactProvider<>(new Id("test:snow_alternative"), "2", ExtensionDemos.SNOWBED,
                List.of(new FactDefinition.Requirement<>(ExtensionDemos.COLD_FRACTION)), 0, 0,
                new WorkBudget(4096, 4096), List.of(), context -> new FactValue.Present<>(context.present(ExtensionDemos.COLD_FRACTION) * 0.5)));
        Recipe ambiguous = recipe(List.of(instance(ExtensionDemos.RAMPART, "authority", null, Map.of(), true)), sources(1, 100, true, 100));
        rejects(() -> ExtensionCompiler.compile(registry, ambiguous), "multiple fact producers require explicit recipe authority");
        Recipe selected = new Recipe(ambiguous.worldSeed(), 1, ambiguous.instances(), ambiguous.sourceFacts(),
                Map.of(ExtensionDemos.SNOWBED.key(), new Id("test:snow_alternative")), CONSUMERS, LIMITS);
        Execution chosen = ExtensionCompiler.compile(registry, selected).execute(flat(100));
        check(close(storedSolid(chosen), 25) && close(deposited(chosen), 25 / 0.85),
                "selected authority controls solid input; porosity changes only bulk geometric volume");
        rejects(() -> new SourceFact<>(ExtensionDemos.SNOWBED, new FactValue.Uncertain<>(0.9, 0.1, "prior"), SUPPORT, "bounds/1"),
                "uncertain interval is range/type checked");
        rejects(() -> new SourceFact<>(ExtensionDemos.SNOWBED, new FactValue.Invalid<>(0.0, "model error"), SUPPORT, "invalid/1"),
                "invalid values cannot masquerade as valid absence");
        List<SourceFact<?>> uncertain = new ArrayList<>(sources(1, 100, true, 100));
        uncertain.add(new SourceFact<>(ExtensionDemos.SNOWBED, new FactValue.Uncertain<>(0.2, 0.6, "declared prior"), SUPPORT, "prior/1"));
        Execution disallowed = ExtensionCompiler.compile(ExtensionDemos.registry(), recipe(List.of(
                instance(ExtensionDemos.RAMPART, "uncertain", null, Map.of(), false)), uncertain)).execute(flat(100));
        check(disallowed.instances().getFirst().reason().contains("Uncertain"), "uncertainty only admitted by explicit requirement policy");
    }
    private static void realizationReplayCellMaterialAndScopedHydrology() {
        Compiled compiled = ExtensionCompiler.compile(ExtensionDemos.registry(), recipe(
                List.of(instance(ExtensionDemos.MORAINE, "realization", null, Map.of(), true)), sources(1, 100, true, 100)));
        PhysicalState state = flat(100); Execution first = compiled.execute(state); var after = state.snapshot();
        Compiled changed = ExtensionCompiler.compile(ExtensionDemos.registry(), recipe(
                List.of(instance(ExtensionDemos.MORAINE, "realization", null, Map.of("depositionEfficiency", 0.9), true)),
                sources(1, 100, true, 100)));
        rejects(() -> changed.execute(state), "realization cannot replay different private controls into a frozen existing state");
        check(state.snapshot().equals(after), "changed-recipe realization rejected without any writes");
        EffectBundle original = first.effects().getFirst();
        rejects(() -> flat(100).apply(new EffectBundle(original.geometryDelta(),
                List.of(new EffectBundle.MaterialBody(original.materialBodies().getFirst().bodyId(), new Id("geolab:glacial_till"), SUPPORT,
                        Map.of(new Cell(-3, 0), original.materialBodies().getFirst().volume()), 0.2, 0.02, "fixture")),
                original.transportLedger(), original.hydroChanges(), original.localDrainage(), original.affectedParentPorts(),
                original.supportBounds(), original.epoch(), original.provenance(), original.invalidations())),
                "equal aggregate volume cannot hide per-cell geometry/material mismatch");
        PhysicalState scoped = flat(0);
        EffectBundle.Provenance source = new EffectBundle.Provenance("test/invalidation", new Id("test:scope"), "1",
                new Id("test:scope_op"), "1", "parent/feature-1", List.of());
        scoped.apply(new EffectBundle(List.of(new EffectBundle.ColumnDelta(new Cell(0, 0), 1, 0, List.of())), List.of(), List.of(),
                Map.of(), Map.of(), Set.of(), SUPPORT, ExtensionDemos.AFTER_DEPOSITION, source, Set.of(StateKey.BASIN, StateKey.HYDROLOGY)));
        Support unrelated = new Support(100, 100, 104, 104, Scale.FEATURE);
        scoped.apply(hydroEffect(unrelated, "other/basin", "test/unrelated-hydro"));
        check(scoped.snapshot().invalidated(StateKey.HYDROLOGY, SUPPORT), "unrelated basin solve cannot clear affected basin invalidation");
        Support narrow = new Support(-1, -1, 1, 1, Scale.FEATURE);
        scoped.apply(hydroEffect(narrow, "narrow/basin", "test/narrow-hydro"));
        check(scoped.snapshot().invalidated(StateKey.BASIN, SUPPORT), "partial support solve cannot clear complete-support invalidation");
        scoped.apply(hydroEffect(SUPPORT, "whole/basin", "test/whole-hydro"));
        check(scoped.snapshot().invalidated(StateKey.HYDROLOGY, SUPPORT), "unknown affected basin coverage stays conservatively stale");
        rejects(() -> scoped.apply(hydroEffect(narrow, "whole/basin", "test/narrow-existing-basin")),
                "existing basin support cannot be silently narrowed during recompute");
        Execution sampled = TerrainExtensionAdapter.execute(compiled, cell -> new PhysicalState.Column(10, 0, List.of()),
                Map.of(ExtensionDemos.SOURCE, 100.0), flat(100).snapshot().basins(), SUPPORT.cells());
        check(sampled.effects().equals(first.effects()), "read-only terrain adapter publishes actual same complete-support model effects");
        rejects(() -> TerrainExtensionAdapter.execute(compiled, cell -> new PhysicalState.Column(10, 0, List.of()),
                Map.of(ExtensionDemos.SOURCE, 100.0), Map.of(), SUPPORT.cells() - 1), "sampler cannot silently clip support to fit budget");
    }
    private static EffectBundle hydroEffect(Support support, String basin, String event) {
        return new EffectBundle(List.of(), List.of(), List.of(), Map.of(basin, new EffectBundle.BasinHydro(10, 1, 11, 0.1, true)),
                Map.of(), Set.of(), support, ExtensionDemos.AFTER_DEPOSITION,
                new EffectBundle.Provenance(event, new Id("test:scope"), "1", new Id("test:scope_op"), "1", "parent/feature-1", List.of()), Set.of(),
                EffectBundle.HydroCoverage.recomputed(Set.of(basin)));
    }
    private static void solidLedgerAndBasinIdentity() {
        rejects(() -> new EffectBundle.Transfer(ExtensionDemos.SOURCE, 6, 0, 6),
                "deposit storage without material body identity rejected");
        Cell cell = new Cell(0, 0);
        EffectBundle.MaterialBody body = new EffectBundle.MaterialBody("test/porous-body", new Id("geolab:till"), SUPPORT,
                Map.of(cell, 10.0), 0.4, 0.2, "fixture-solid-porosity/1");
        check(close(body.volume(), 10) && close(body.solidVolume(), 6), "bulk volume and conserved solid volume are distinct");
        EffectBundle.Provenance provenance = new EffectBundle.Provenance("test/porous-deposit", new Id("test:ledger"), "1",
                new Id("test:ledger_op"), "1", "parent/feature-1", List.of());
        List<EffectBundle.ColumnDelta> geometry = List.of(new EffectBundle.ColumnDelta(cell, 0, 10, List.of()));
        EffectBundle valid = new EffectBundle(geometry, List.of(body),
                List.of(new EffectBundle.Transfer(ExtensionDemos.SOURCE, body.bodyId(), 6, 0, 6)), Map.of(), Map.of(), Set.of(),
                SUPPORT, ExtensionDemos.AFTER_DEPOSITION, provenance, Set.of(StateKey.BASIN, StateKey.HYDROLOGY),
                EffectBundle.HydroCoverage.affected(Set.of("basin/A", "basin/B")));
        PhysicalState state = flat(10); state.apply(valid);
        check(close(state.snapshot().inventory().get(ExtensionDemos.SOURCE), 4)
                && close(state.snapshot().column(cell).sedimentThickness(), 10),
                "linked solid debit realizes correct porous bulk thickness");
        var depositedState = state.snapshot();
        rejects(() -> state.apply(new EffectBundle(List.of(new EffectBundle.ColumnDelta(cell, 0, -1, List.of())),
                List.of(), List.of(), Map.of(), Map.of(), Set.of(), SUPPORT, ExtensionDemos.AFTER_DEPOSITION,
                new EffectBundle.Provenance("test/unaccounted-removal", new Id("test:ledger"), "1",
                        new Id("test:ledger_op"), "1", "parent/feature-1", List.of()), valid.invalidations())),
                "sediment-only removal cannot orphan stored material or conductivity");
        check(state.snapshot().equals(depositedState), "unaccounted sediment removal leaves all state unchanged");
        PhysicalState rejected = flat(10); var before = rejected.snapshot();
        rejects(() -> rejected.apply(new EffectBundle(geometry, List.of(body),
                List.of(new EffectBundle.Transfer(ExtensionDemos.SOURCE, body.bodyId(), 10, 0, 10)), Map.of(), Map.of(), Set.of(),
                SUPPORT, ExtensionDemos.AFTER_DEPOSITION, provenance, valid.invalidations())),
                "bulk geometry cannot be charged as stored solid volume");
        check(rejected.snapshot().equals(before), "invalid solid/bulk accounting is transactional");
        rejects(() -> rejected.apply(new EffectBundle(geometry, List.of(body),
                List.of(new EffectBundle.Transfer(ExtensionDemos.SOURCE, "other/body", 6, 0, 6)), Map.of(), Map.of(), Set.of(),
                SUPPORT, ExtensionDemos.AFTER_DEPOSITION, provenance, valid.invalidations())),
                "equal source/storage totals cannot link to absent body");
        EffectBundle.MaterialBody other = new EffectBundle.MaterialBody("test/other-body", new Id("geolab:till"), SUPPORT,
                Map.of(new Cell(1, 0), 10.0), 0.2, 0.2, "fixture-solid-porosity/1");
        rejects(() -> flat(20).apply(new EffectBundle(List.of(geometry.getFirst(),
                new EffectBundle.ColumnDelta(new Cell(1, 0), 0, 10, List.of())), List.of(body, other),
                List.of(new EffectBundle.Transfer(ExtensionDemos.SOURCE, body.bodyId(), 8, 0, 8),
                        new EffectBundle.Transfer(ExtensionDemos.SOURCE, other.bodyId(), 6, 0, 6)),
                Map.of(), Map.of(), Set.of(), SUPPORT, ExtensionDemos.AFTER_DEPOSITION, provenance, valid.invalidations())),
                "correct aggregate solid totals cannot hide swapped body budgets");
        state.apply(hydroEffect(SUPPORT, "basin/B", "test/recompute-B"));
        check(state.snapshot().invalidated(StateKey.HYDROLOGY, "basin/A", SUPPORT)
                && !state.snapshot().invalidated(StateKey.HYDROLOGY, "basin/B", SUPPORT),
                "same-support B recomputation leaves A stale and refreshes only B");
        state.apply(hydroEffect(SUPPORT, "basin/A", "test/recompute-A"));
        check(!state.snapshot().invalidated(StateKey.HYDROLOGY, SUPPORT), "all named affected basins must be recomputed before full freshness");
    }
    private static FactDefinition<Double> numeric(Id id) {
        return new FactDefinition<>(id, 1, Double.class, Unit.RATIO, "fixture", Scale.FEATURE,
                ExtensionDemos.HISTORICAL, "ratio/1", value -> value >= 0 && value <= 1, Quality.PROXY);
    }
    private record RandomParameters(double height) {}
    private static ParameterSchema<BuiltInModules.NoParameters> noParams() {
        return new ParameterSchema<>(1, BuiltInModules.NoParameters.class, Map.of(), "none/1", input -> new BuiltInModules.NoParameters(), value -> true);
    }
    private static ModuleSpec<BuiltInModules.NoParameters> customModule(Id id, Id op, Set<Capability> capabilities, ModuleSpec.Detector detector) {
        return new ModuleSpec<>(id, "1", 1, "fixture", Set.of(), Set.of(), noParams(), List.of(), List.of(op), capabilities,
                AbsencePolicy.SKIP_WITH_REASON, "fixture/1", detector, List.of());
    }
    private static void registerEmpty(ExtensionRegistry registry, Id id, Id op) {
        registerCustom(registry, id, op, Set.of(), Set.of(), Set.of(), 0,
                context -> EffectBundle.empty(context.support(), context.epoch(), context.provenance()));
    }
    private static void registerCustom(ExtensionRegistry registry, Id id, Id op, Set<Capability> capabilities,
            Set<StateKey> reads, Set<StateKey> writes, int stage, ProcessOperator.Executor executor) {
        registry.registerModule(customModule(id, op, capabilities,
                observation -> new ModuleSpec.Detection(true, Set.of(), Map.of(), "fixture executed")));
        registry.registerOperator(new ProcessOperator(op, "1", stage, List.of(), reads, writes, Set.of(), 0,
                new WorkBudget(4096, 4096), capabilities, executor));
    }
    private static double deposited(Execution execution) {
        return execution.effects().stream().flatMap(effect -> effect.materialBodies().stream()).mapToDouble(EffectBundle.MaterialBody::volume).sum();
    }
    private static double storedSolid(Execution execution) {
        return execution.effects().stream().flatMap(effect -> effect.transportLedger().stream())
                .mapToDouble(EffectBundle.Transfer::storageSolidVolume).sum();
    }
    private static boolean close(double left, double right) { return Math.abs(left - right) < 1e-8; }
    private static void check(boolean condition, String reason) {
        assertions++; if (!condition) throw new AssertionError(reason);
    }
    private static void rejects(Runnable action, String reason) {
        try { action.run(); } catch (IllegalArgumentException | ArithmeticException expected) { assertions++; return; }
        throw new AssertionError("Expected rejection: " + reason);
    }
}
