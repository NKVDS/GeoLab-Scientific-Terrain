package com.geolab.worldgen.extension;

import com.geolab.worldgen.extension.ExtensionTypes.*;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Executable bounded teaching proxies, not calibrated glaciological equations. */
public final class ExtensionDemos {
    private ExtensionDemos() {}
    public static final Epoch HISTORICAL = new Epoch("late-cold-stage", 0);
    public static final Epoch AFTER_DEPOSITION = new Epoch("post-deposition", 2);
    public static final Id RAMPART = new Id("geolab:snow_margin_debris_rampart");
    public static final Id MORAINE = new Id("geolab:extension_moraine");
    public static final Id PEAK = new Id("geolab:extension_peak");
    public static final Id ASYMMETRIC_PEAK = new Id("geolab:asymmetric_peak");
    public static final Id SNOWBED_PROVIDER = new Id("geolab:snowbed_persistence_proxy");
    public static final String SOURCE = "parent/debris-stock";
    public static final String BASIN = "parent/basin";
    public static final FactDefinition<Double> COLD_FRACTION = ratio("cold_stage_fraction", "Historical cold-stage occupancy");
    public static final FactDefinition<Double> SNOWBED = ratio("snowbed_persistence_fraction",
            "Fraction of the named historical stage occupied by persistent snowbed");
    public static final FactDefinition<Double> AVAILABLE_SOURCE = new FactDefinition<>(new Id("geolab:debris_source_budget"),
            1, Double.class, Unit.CUBIC_MODEL_METRE, "Declared parent solid debris inventory before extension events",
            Scale.FEATURE, HISTORICAL, "nonnegative/1", value -> Double.isFinite(value) && value >= 0, Quality.PROXY);
    public static final FactDefinition<Boolean> ICE_MARGIN = new FactDefinition<>(new Id("geolab:historical_ice_margin"),
            1, Boolean.class, Unit.NONE, "Historical ice margin recorded for the named source/stage",
            Scale.FEATURE, HISTORICAL, "boolean/1", value -> true, Quality.PROXY);
    public static final FactDefinition<Double> WATER_SUPPLY = new FactDefinition<>(new Id("geolab:water_supply"),
            1, Double.class, Unit.CUBIC_MODEL_METRE, "Available post-deposition water in the closed parent support",
            Scale.FEATURE, AFTER_DEPOSITION, "nonnegative/1", value -> Double.isFinite(value) && value >= 0, Quality.PROXY);
    private static FactDefinition<Double> ratio(String name, String semantics) {
        return new FactDefinition<>(new Id("geolab:" + name), 1, Double.class, Unit.RATIO, semantics,
                Scale.FEATURE, HISTORICAL, "ratio/1", value -> Double.isFinite(value) && value >= 0 && value <= 1, Quality.PROXY);
    }
    private static final WorkBudget BUDGET = new WorkBudget(4096, 32768);
    private static final Set<Capability> DEPOSIT_CAPABILITIES = Set.of(Capability.GEOMETRY, Capability.MATERIAL,
            Capability.TRANSPORT, Capability.HYDROLOGY, Capability.TOPOLOGY);
    private static final Set<StateKey> DEPOSIT_WRITES = Set.of(StateKey.GEOMETRY, StateKey.MATERIAL,
            StateKey.INVENTORY, StateKey.BASIN, StateKey.HYDROLOGY, StateKey.TOPOLOGY);
    public record RampartParams(double depositionSpread, double sourceFraction, double continuity) {}
    public record MoraineParams(double depositionEfficiency, double conductivity, double porosity) {}
    public record PeakParams(double amplitude, double eccentricity) {}

    public static ExtensionRegistry registry() {
        return register(new ExtensionRegistry());
    }
    public static ExtensionRegistry register(ExtensionRegistry registry) {
        registry.registerProvider(new FactProvider<>(SNOWBED_PROVIDER, "1", SNOWBED,
                List.of(new FactDefinition.Requirement<>(COLD_FRACTION)), 0, 0, BUDGET,
                List.of("PROCESS_CALIBRATION_REQUIRED"), context -> {
                    context.consumeWork(context.support().cells());
                    double cold = context.present(COLD_FRACTION);
                    if (cold <= 0) return new FactValue.NotApplicable<>("Historical snowbed absent, not an unimplemented provider");
                    return new FactValue.Present<>(cold * 0.8);
                }));
        Id rampartOperator = new Id("geolab:snow_margin_deposition");
        Id moraineOperator = new Id("geolab:ice_margin_deposition");
        Id hydroOperator = new Id("geolab:recompute_basin_hydrology");
        Id peakOperator = new Id("geolab:conditioned_peak_geometry");
        registry.registerOperator(new ProcessOperator(rampartOperator, "1", 1,
                List.of(new FactDefinition.Requirement<>(SNOWBED), new FactDefinition.Requirement<>(AVAILABLE_SOURCE)),
                Set.of(StateKey.GEOMETRY, StateKey.INVENTORY), DEPOSIT_WRITES, Set.of(), 0, BUDGET,
                DEPOSIT_CAPABILITIES, context -> {
                    RampartParams parameters = context.parameters(RampartParams.class);
                    double available = Math.min(context.present(AVAILABLE_SOURCE), context.sourceVolume(SOURCE));
                    double volume = available * parameters.sourceFraction * context.present(SNOWBED);
                    if (volume <= 0) return EffectBundle.empty(context.support(), context.epoch(), context.provenance());
                    Map<Cell,Double> weights = new HashMap<>();
                    Support support = context.support(); double centerX = ((double) support.minX() + support.maxX()) / 2;
                    for (long x = support.minX(); x <= support.maxX(); x++) for (long z = support.minZ(); z <= support.maxZ(); z++) {
                        context.consumeWork(1);
                        Cell cell = new Cell((int) x, (int) z);
                        if (parameters.continuity < 1 && Math.floorMod((int) z, 4) >= parameters.continuity * 4) continue;
                        double d = ((int) x - centerX) / parameters.depositionSpread;
                        weights.put(cell, Math.exp(-0.5 * d * d));
                    }
                    return deposit(context, weights, volume, new Id("geolab:rock_debris"), 0.15, 0.4,
                            "Declared permeability proxy, not a calibrated sediment model");
                }));
        registry.registerOperator(new ProcessOperator(moraineOperator, "1", 1,
                List.of(new FactDefinition.Requirement<>(ICE_MARGIN), new FactDefinition.Requirement<>(AVAILABLE_SOURCE)),
                Set.of(StateKey.GEOMETRY, StateKey.INVENTORY), DEPOSIT_WRITES, Set.of(), 0, BUDGET,
                DEPOSIT_CAPABILITIES, context -> {
                    MoraineParams parameters = context.parameters(MoraineParams.class);
                    if (!context.present(ICE_MARGIN)) return EffectBundle.empty(context.support(), context.epoch(), context.provenance());
                    double volume = Math.min(context.present(AVAILABLE_SOURCE), context.sourceVolume(SOURCE)) * parameters.depositionEfficiency;
                    if (volume <= 0) return EffectBundle.empty(context.support(), context.epoch(), context.provenance());
                    Map<Cell,Double> weights = new HashMap<>();
                    Support support = context.support();
                    int outletX = support.maxX();
                    for (long z = support.minZ(); z <= support.maxZ(); z++) {
                        context.consumeWork(1); weights.put(new Cell(outletX, (int) z), 1.0);
                    }
                    return deposit(context, weights, volume, new Id("geolab:glacial_till"), parameters.porosity,
                            parameters.conductivity, "Idealized till porosity/conductivity supplied explicitly by module schema");
                }));
        registry.registerOperator(new ProcessOperator(hydroOperator, "1", 2,
                List.of(new FactDefinition.Requirement<>(WATER_SUPPLY)), Set.of(StateKey.GEOMETRY, StateKey.MATERIAL),
                Set.of(StateKey.BASIN, StateKey.HYDROLOGY, StateKey.TOPOLOGY), Set.of(), 0, BUDGET,
                Set.of(Capability.HYDROLOGY, Capability.TOPOLOGY), context -> {
                    Support support = context.support(); double outlet = Double.POSITIVE_INFINITY;
                    double conductance = 0;
                    for (long z = support.minZ(); z <= support.maxZ(); z++) {
                        Cell cell = new Cell(support.maxX(), (int) z); context.consumeWork(1);
                        outlet = Math.min(outlet, context.column(cell).surface()); conductance += context.conductivity(cell);
                    }
                    double capacity = 0;
                    for (long x = support.minX(); x < support.maxX(); x++) for (long z = support.minZ(); z <= support.maxZ(); z++) {
                        context.consumeWork(1); capacity += Math.max(0, outlet - context.column(new Cell((int) x, (int) z)).surface());
                    }
                    double retained = context.present(WATER_SUPPLY) / (1 + conductance);
                    boolean hasWater = capacity > 0 && retained > 0;
                    double floor = context.column(new Cell(support.minX(), support.minZ())).surface();
                    double waterLevel = hasWater ? Math.min(outlet, floor + retained / Math.max(1, support.cells())) : floor;
                    Map<Cell,String> drainage = Map.of(new Cell(support.maxX(), support.minZ()), BASIN + "/outlet");
                    return new EffectBundle(List.of(), List.of(), List.of(),
                            Map.of(BASIN, new EffectBundle.BasinHydro(waterLevel, capacity, outlet, conductance, hasWater)),
                            drainage, Set.of(BASIN + "/parent-outlet"), support, context.epoch(), context.provenance(), Set.of(),
                            EffectBundle.HydroCoverage.recomputed(Set.of(BASIN)));
                }));
        registry.registerOperator(new ProcessOperator(peakOperator, "1", 1, List.of(), Set.of(StateKey.GEOMETRY),
                Set.of(StateKey.GEOMETRY, StateKey.BASIN, StateKey.HYDROLOGY), Set.of(), 0, BUDGET,
                Set.of(Capability.GEOMETRY), context -> {
                    PeakParams parameters = context.parameters(PeakParams.class);
                    Support support = context.support(); List<EffectBundle.ColumnDelta> geometry = new ArrayList<>();
                    double center = ((double) support.minX() + support.maxX()) / 2;
                    double radius = Math.max(1, ((double) support.maxX() - support.minX()) / 2);
                    double zCenter = ((double) support.minZ() + support.maxZ()) / 2;
                    double zRadius = Math.max(1, ((double) support.maxZ() - support.minZ()) / 2);
                    for (long x = support.minX(); x <= support.maxX(); x++) for (long z = support.minZ(); z <= support.maxZ(); z++) {
                        context.consumeWork(1); Cell cell = new Cell((int) x, (int) z); context.column(cell);
                        double dx = ((int) x - center) / radius, dz = ((int) z - zCenter) / zRadius;
                        double envelope = Math.max(0, 1 - Math.abs(dx)) * Math.max(0, 1 - Math.abs(dz));
                        double change = parameters.amplitude * envelope * (1 + parameters.eccentricity * dx);
                        if (change > 0) geometry.add(new EffectBundle.ColumnDelta(cell, change, 0, List.of()));
                    }
                    return new EffectBundle(geometry, List.of(), List.of(), Map.of(), Map.of(), Set.of(), support,
                            context.epoch(), context.provenance(), Set.of(StateKey.BASIN, StateKey.HYDROLOGY));
                }));
        ParameterSchema<RampartParams> rampartSchema = new ParameterSchema<>(1, RampartParams.class,
                Map.of("depositionSpread", field(Unit.MODEL_METRE, 0.25, 8, 1),
                        "sourceFraction", field(Unit.RATIO, 0, 1, 0.5), "continuity", field(Unit.RATIO, 0.25, 1, 1)),
                "conditioned-snow-margin/1", input -> new RampartParams(input.value("depositionSpread"),
                        input.value("sourceFraction"), input.value("continuity")), p -> p.depositionSpread > 0
                        && p.sourceFraction >= 0 && p.sourceFraction <= 1 && p.continuity >= 0.25 && p.continuity <= 1);
        ParameterSchema<MoraineParams> moraineSchema = new ParameterSchema<>(1, MoraineParams.class,
                Map.of("depositionEfficiency", field(Unit.RATIO, 0, 1, 0.5),
                        "conductivity", field(Unit.MODEL_METRE_PER_STAGE, 0.001, 1, 0.02),
                        "porosity", field(Unit.RATIO, 0.05, 0.8, 0.2)), "ice-margin-proxy/1",
                input -> new MoraineParams(input.value("depositionEfficiency"), input.value("conductivity"), input.value("porosity")),
                p -> p.depositionEfficiency >= 0 && p.depositionEfficiency <= 1 && p.conductivity > 0 && p.porosity > 0 && p.porosity < 1);
        ParameterSchema<PeakParams> peakSchema = new ParameterSchema<>(1, PeakParams.class,
                Map.of("amplitude", field(Unit.MODEL_METRE, 1, 100, 12), "eccentricity", field(Unit.RATIO, -0.9, 0.9, 0)),
                "peak-envelope/1", input -> new PeakParams(input.value("amplitude"), input.value("eccentricity")),
                p -> p.amplitude > 0 && Math.abs(p.eccentricity) <= 0.9);
        registry.registerModule(new ModuleSpec<>(RAMPART, "1", 1, "snow-margin-debris-deposition",
                Set.of("rock_debris"), Set.of("ridge_like_shape"), rampartSchema,
                List.of(new FactDefinition.Requirement<>(SNOWBED), new FactDefinition.Requirement<>(AVAILABLE_SOURCE)),
                List.of(rampartOperator), DEPOSIT_CAPABILITIES, AbsencePolicy.SKIP_WITH_REASON, "deposited-body/1",
                ExtensionDemos::detectDeposit, List.of("PROCESS_CALIBRATION_REQUIRED")));
        registry.registerModule(new ModuleSpec<>(MORAINE, "1", 1, "historical-ice-margin-deposition",
                Set.of("glacial_till"), Set.of("ridge_like_shape"), moraineSchema,
                List.of(new FactDefinition.Requirement<>(ICE_MARGIN), new FactDefinition.Requirement<>(AVAILABLE_SOURCE)),
                List.of(moraineOperator, hydroOperator), DEPOSIT_CAPABILITIES, AbsencePolicy.SKIP_WITH_REASON,
                "deposited-body/1", ExtensionDemos::detectDeposit, List.of("PROCESS_CALIBRATION_REQUIRED")));
        registry.registerModule(new ModuleSpec<>(PEAK, "1", 1, "conditioned-residual-peak-proxy", Set.of(), Set.of("peak"),
                peakSchema, List.of(), List.of(peakOperator), Set.of(Capability.GEOMETRY), AbsencePolicy.SKIP_WITH_REASON,
                "peak-relief/1", observation -> detectPeak(observation, false), List.of("PROCESS_CALIBRATION_REQUIRED")));
        registry.registerVariant(new VariantSpec<PeakParams>(ASYMMETRIC_PEAK, PEAK, 1, List.of(), (facts, support) -> true,
                Map.of("eccentricity", 0.8), (parameters, facts) -> parameters.eccentricity() >= 0.6,
                List.of(), Set.of(), Set.of(), 0, Set.of(), 1, AbsencePolicy.REQUIRED,
                "measured-half-volume-asymmetry/1", observation -> detectPeak(observation, true),
                List.of("PROCESS_CALIBRATION_REQUIRED")));
        return registry;
    }
    private static ParameterSchema.Field field(Unit unit, double minimum, double maximum, double defaultValue) {
        return new ParameterSchema.Field(unit, minimum, maximum, defaultValue, false, "feature_instance");
    }
    private static EffectBundle deposit(ProcessOperator.Context context, Map<Cell,Double> weights, double solidVolume,
            Id material, double porosity, double conductivity, String basis) {
        double sum = weights.values().stream().mapToDouble(Double::doubleValue).sum();
        if (sum == 0) throw new IllegalArgumentException("Deposit support has no valid weights");
        Map<Cell,Double> thickness = new HashMap<>(); List<EffectBundle.ColumnDelta> geometry = new ArrayList<>();
        double bulkVolume = solidVolume / (1 - porosity);
        weights.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry -> {
            context.column(entry.getKey()); double value = bulkVolume * entry.getValue() / sum;
            thickness.put(entry.getKey(), value); geometry.add(new EffectBundle.ColumnDelta(entry.getKey(), 0, value, List.of()));
        });
        EffectBundle.MaterialBody body = new EffectBundle.MaterialBody(context.provenance().eventId() + "/body", material,
                context.support(), thickness, porosity, conductivity, basis);
        return new EffectBundle(geometry, List.of(body),
                List.of(new EffectBundle.Transfer(SOURCE, body.bodyId(), solidVolume, 0, solidVolume)),
                Map.of(), Map.of(), Set.of(BASIN + "/parent-outlet"), context.support(), context.epoch(), context.provenance(),
                Set.of(StateKey.BASIN, StateKey.HYDROLOGY), EffectBundle.HydroCoverage.affected(Set.of(BASIN)));
    }
    private static ModuleSpec.Detection detectDeposit(ModuleSpec.Observation observation) {
        List<EffectBundle.MaterialBody> bodies = observation.effects().stream().flatMap(effect -> effect.materialBodies().stream()).toList();
        double volume = bodies.stream().mapToDouble(EffectBundle.MaterialBody::volume).sum();
        boolean realized = volume > 0 && bodies.stream().allMatch(body -> body.thickness().entrySet().stream()
                .allMatch(entry -> observation.state().column(entry.getKey()).sedimentThickness() + 1e-8 >= entry.getValue()));
        return new ModuleSpec.Detection(realized, realized ? Set.of("measured_deposit") : Set.of(),
                Map.of("depositedVolume", volume), realized ? "Material, surface and ledger deposit observed" : "No source-derived deposit observed");
    }
    private static ModuleSpec.Detection detectPeak(ModuleSpec.Observation observation, boolean requireAsymmetry) {
        Support support = observation.support(); double center = ((double) support.minX() + support.maxX()) / 2;
        double left = 0, right = 0, relief = 0;
        for (EffectBundle effect : observation.effects()) for (EffectBundle.ColumnDelta delta : effect.geometryDelta()) {
            double changed = Math.max(0, delta.bedrockDelta());
            if (delta.cell().x() < center) left += changed;
            if (delta.cell().x() > center) right += changed;
            relief = Math.max(relief, changed);
        }
        double asymmetry = left + right == 0 ? 0 : Math.abs(right - left) / (left + right);
        boolean matches = relief >= 1 && (!requireAsymmetry || asymmetry >= 0.2);
        return new ModuleSpec.Detection(matches, matches ? Set.of(requireAsymmetry ? "asymmetric_peak" : "peak") : Set.of(),
                Map.of("relief", relief, "halfVolumeAsymmetry", asymmetry), "Measured geometry, not requested label");
    }
}
