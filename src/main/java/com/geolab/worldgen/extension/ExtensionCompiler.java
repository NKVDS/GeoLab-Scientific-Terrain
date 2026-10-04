package com.geolab.worldgen.extension;

import com.geolab.worldgen.extension.ExtensionTypes.*;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;

/** Compile first, then execute a bounded deterministic transaction on complete model support. */
public final class ExtensionCompiler {
    private ExtensionCompiler() {}

    public record Instance(Id moduleId, String ownerId, String slotId, Support support, Epoch epoch,
            Id variantId, Map<String,Double> privateOverrides, boolean required) {
        public Instance {
            Objects.requireNonNull(moduleId); ExtensionTypes.text(ownerId, "instance owner");
            ExtensionTypes.text(slotId, "instance slot"); Objects.requireNonNull(support); Objects.requireNonNull(epoch);
            privateOverrides = Map.copyOf(privateOverrides);
        }
        public String stableId() {
            return ExtensionTypes.token(ownerId) + ExtensionTypes.token(slotId) + ExtensionTypes.token(moduleId);
        }
    }
    /** Content identity must be a canonical digest for non-primitive caller-owned value types. */
    public record SourceFact<T>(FactDefinition<T> definition, FactValue<T> value, Support support,
            String producerVersion, String contentIdentity) {
        public SourceFact {
            Objects.requireNonNull(definition); definition.validate(value); Objects.requireNonNull(support);
            ExtensionTypes.text(producerVersion, "source version"); ExtensionTypes.text(contentIdentity, "source content identity");
            if (support.scale() != definition.spatialScale()) throw new IllegalArgumentException("Source fact scale mismatch");
        }
        public SourceFact(FactDefinition<T> definition, FactValue<T> value, Support support, String producerVersion) {
            this(definition, value, support, producerVersion, primitiveIdentity(value));
        }
        String signature() { return definition.signature() + "/" + support + "/" + producerVersion + "/" + contentIdentity; }
        private static String primitiveIdentity(FactValue<?> value) {
            if (value instanceof FactValue.Present<?> present) primitive(present.value());
            if (value instanceof FactValue.Uncertain<?> uncertain) { primitive(uncertain.lower()); primitive(uncertain.upper()); }
            return ExtensionTypes.hash(value.toString());
        }
        private static void primitive(Object value) {
            if (!(value instanceof String || value instanceof Number || value instanceof Boolean || value instanceof Enum<?>))
                throw new IllegalArgumentException("Structured source facts require an explicit canonical content identity");
        }
    }
    public record Limits(long maxWorkUnits, int maxEvents, int maxFactEvaluations) {
        public Limits {
            if (maxWorkUnits < 1 || maxEvents < 1 || maxFactEvaluations < 0)
                throw new IllegalArgumentException("Invalid finite recipe limits");
        }
    }
    public record Recipe(long worldSeed, int coreRandomProtocolRevision, List<Instance> instances,
            List<SourceFact<?>> sourceFacts, Map<Id,Id> authorities, Set<Capability> consumers, Limits limits) {
        public Recipe {
            if (coreRandomProtocolRevision < 1) throw new IllegalArgumentException("Invalid core random protocol");
            instances = List.copyOf(instances); sourceFacts = List.copyOf(sourceFacts);
            authorities = Map.copyOf(authorities); consumers = Set.copyOf(consumers); Objects.requireNonNull(limits);
            Set<String> ids = new HashSet<>();
            for (Instance instance : instances) if (!ids.add(instance.stableId()))
                throw new IllegalArgumentException("Duplicate stable instance/owner slot");
            for (int a = 0; a < sourceFacts.size(); a++) for (int b = a + 1; b < sourceFacts.size(); b++) {
                SourceFact<?> one = sourceFacts.get(a), two = sourceFacts.get(b);
                if (one.definition.key().equals(two.definition.key()) && overlaps(one.support, two.support))
                    throw new IllegalArgumentException("Overlapping source authorities require an explicit reducer");
            }
        }
    }
    public record InstanceResult(String stableId, Id moduleId, Id requestedVariant, boolean generated,
            String reason, ParameterSchema.Resolved<?> parameters, ModuleSpec.Detection detection,
            ModuleSpec.Detection variantDetection) {}
    public record Execution(String recipeSignature, PhysicalState.Snapshot finalSnapshot,
            List<EffectBundle> effects, List<InstanceResult> instances, long workUnits, int factEvaluations) {
        public Execution { effects = List.copyOf(effects); instances = List.copyOf(instances); }
    }
    private record Query(Id key, Support support) {}
    private record Planned(Instance instance, ModuleSpec<?> module, VariantSpec<?> variant,
            List<ProcessOperator> operators, List<FactDefinition.Requirement<?>> requirements,
            Support support, boolean required, String disabledReason) {}
    private record CommittedPlan(Planned plan, int resultIndex, List<EffectBundle> effects) {
        private CommittedPlan { effects = List.copyOf(effects); }
    }

    public static Compiled compile(ExtensionRegistry mutableRegistry, Recipe recipe) {
        ExtensionRegistry registry = mutableRegistry.snapshot();
        recipe.sourceFacts.forEach(source -> registry.registerFact(source.definition));
        Map<Query,FactProvider<?>> producers = new LinkedHashMap<>();
        Map<Query,SourceFact<?>> sources = new LinkedHashMap<>();
        Map<Query,String> missing = new LinkedHashMap<>();
        List<Planned> plans = new ArrayList<>();
        for (Instance instance : recipe.instances.stream().sorted(Comparator.comparing(Instance::stableId)).toList()) {
            ModuleSpec<?> module = registry.modules().get(instance.moduleId);
            if (module == null) throw new IllegalArgumentException("Unknown module " + instance.moduleId);
            VariantSpec<?> variant = instance.variantId == null ? null : registry.variants().get(instance.variantId);
            if (instance.variantId != null && (variant == null || !variant.baseModuleId().equals(module.id())))
                throw new IllegalArgumentException("Unknown/incompatible variant " + instance.variantId);
            boolean required = instance.required || module.absencePolicy() == AbsencePolicy.REQUIRED
                    || variant != null && variant.failurePolicy() == AbsencePolicy.REQUIRED;
            Set<Capability> capabilities = new HashSet<>(module.capabilities());
            if (variant != null) capabilities.addAll(variant.capabilities());
            if (!recipe.consumers.containsAll(capabilities))
                throw new IllegalArgumentException("Missing standard-output consumer for " + module.id());
            List<Id> operatorIds = new ArrayList<>(module.recipe());
            int halo = variant == null ? 0 : variant.supportHalo();
            if (variant != null) {
                if (!operatorIds.containsAll(variant.recipeRestrictions()))
                    throw new IllegalArgumentException("Variant restricts absent process");
                operatorIds.removeAll(variant.recipeRestrictions());
                for (Id added : variant.recipeAdditions()) {
                    if (operatorIds.contains(added)) throw new IllegalArgumentException("Repeated variant process");
                    operatorIds.add(added);
                }
            }
            if (operatorIds.isEmpty()) throw new IllegalArgumentException("Variant leaves no executable recipe");
            List<ProcessOperator> operators = new ArrayList<>();
            List<FactDefinition.Requirement<?>> requirements = new ArrayList<>(module.requires());
            if (variant != null) requirements.addAll(variant.requiredFacts());
            for (Id id : operatorIds) {
                ProcessOperator operator = registry.operators().get(id);
                if (operator == null) throw new IllegalArgumentException("Missing process executor " + id);
                if (!capabilities.containsAll(operator.capabilities()))
                    throw new IllegalArgumentException("Operator capability undeclared by module/variant " + id);
                if (variant != null && variant.recipeAdditions().contains(id)
                        && (!variant.declaredWrites().containsAll(operator.writes()) || operator.halo() > variant.supportHalo()))
                    throw new IllegalArgumentException("Variant process exceeds planned writes/support");
                operators.add(operator); requirements.addAll(operator.requires()); halo = Math.max(halo, operator.halo());
            }
            Support support = instance.support.expand(halo);
            for (ProcessOperator operator : operators) {
                operator.budget().validate(support);
                for (FactDefinition.Requirement<?> requirement : operator.requires())
                    if (requirement.definition().epoch().stage() > operator.evaluationStage())
                        throw new IllegalArgumentException("Process reads a future fact");
            }
            Map<String,Set<String>> edges = new TreeMap<>();
            for (ProcessOperator operator : operators) edges.put(operator.id().value(), new HashSet<>());
            for (ProcessOperator operator : operators) for (Id prior : operator.after()) {
                if (!edges.containsKey(prior.value())) throw new IllegalArgumentException("Unplanned process dependency " + prior);
                ProcessOperator previous = registry.operators().get(prior);
                if (previous.evaluationStage() > operator.evaluationStage())
                    throw new IllegalArgumentException("Backward process chronology");
                edges.get(operator.id().value()).add(prior.value());
            }
            for (int a = 0; a < operators.size(); a++) for (int b = a + 1; b < operators.size(); b++)
                orderConflict(operators.get(a), operators.get(b), edges);
            List<String> order = topological(edges);
            Map<Id,ProcessOperator> byId = new HashMap<>(); operators.forEach(op -> byId.put(op.id(), op));
            operators = order.stream().map(id -> byId.get(new Id(id))).toList();
            List<String> absent = new ArrayList<>();
            for (FactDefinition.Requirement<?> requirement : requirements) {
                resolve(registry, recipe, requirement.definition(), support, producers, sources, missing, new HashSet<>());
                String reason = missing.get(new Query(requirement.definition().key(), support));
                if (reason != null) absent.add(reason);
            }
            for (ProcessOperator operator : operators) for (FactDefinition.Requirement<?> requirement : operator.requires()) {
                FactProvider<?> producer = producers.get(new Query(requirement.definition().key(), support));
                if (producer != null && producer.evaluationStage() > operator.evaluationStage())
                    throw new IllegalArgumentException("Process precedes its fact producer");
            }
            String disabled = absent.isEmpty() ? null : String.join("; ", absent.stream().distinct().toList());
            if (disabled != null && required) throw new IllegalArgumentException(disabled);
            plans.add(new Planned(instance, module, variant, operators, List.copyOf(requirements), support, required, disabled));
        }
        // Whole candidate transactions may not interleave: cross-candidate causal cycles are rejected.
        Map<String,Set<String>> planEdges = new TreeMap<>();
        plans.forEach(plan -> planEdges.put(plan.instance.stableId(), new HashSet<>()));
        for (int a = 0; a < plans.size(); a++) for (int b = a + 1; b < plans.size(); b++) {
            Planned one = plans.get(a), two = plans.get(b);
            if (one.disabledReason != null || two.disabledReason != null) continue;
            for (ProcessOperator left : one.operators) for (ProcessOperator right : two.operators) {
                boolean sharedInventory = left.writes().contains(StateKey.INVENTORY) || right.writes().contains(StateKey.INVENTORY);
                if (!conflicts(left, right) || !sharedInventory && !overlaps(one.support, two.support)) continue;
                if (left.evaluationStage() == right.evaluationStage())
                    throw new IllegalArgumentException("Unordered cross-module state conflict: " + left.id() + " / " + right.id());
                Planned earlier = left.evaluationStage() < right.evaluationStage() ? one : two;
                Planned later = earlier == one ? two : one;
                planEdges.get(later.instance.stableId()).add(earlier.instance.stableId());
            }
        }
        Map<String,Planned> byStable = new HashMap<>(); plans.forEach(plan -> byStable.put(plan.instance.stableId(), plan));
        plans = topological(planEdges).stream().map(byStable::get).toList();
        long work = 0; int events = 0;
        for (Planned plan : plans) if (plan.disabledReason == null) for (ProcessOperator operator : plan.operators) {
            work = Math.addExact(work, operator.budget().maxWorkUnits()); events++;
        }
        for (FactProvider<?> producer : producers.values()) work = Math.addExact(work, producer.budget().maxWorkUnits());
        if (work > recipe.limits.maxWorkUnits || events > recipe.limits.maxEvents
                || producers.size() > recipe.limits.maxFactEvaluations)
            throw new IllegalArgumentException("Compiled plan exceeds finite recipe work budget");
        StringBuilder identity = new StringBuilder("extension-contract/2/" + EffectBundle.PHYSICAL_CONTRACT_VERSION + "/");
        identity.append(recipe.worldSeed).append('/').append(recipe.coreRandomProtocolRevision).append('/').append(recipe.limits)
                .append('/').append(recipe.consumers.stream().sorted().toList());
        for (Planned plan : plans) {
            identity.append(ExtensionTypes.token(plan.instance.stableId())).append(ExtensionTypes.token(plan.instance.support))
                    .append(ExtensionTypes.token(plan.instance.epoch)).append(new TreeMap<>(plan.instance.privateOverrides))
                    .append('/').append(plan.instance.required).append('/').append(plan.module.signature());
            if (plan.variant != null) identity.append('/').append(plan.variant.signature());
            plan.operators.forEach(operator -> identity.append('/').append(operator.signature()));
        }
        producers.entrySet().stream().sorted(Comparator.comparing(entry -> entry.getKey().toString()))
                .forEach(entry -> identity.append('/').append(entry.getKey()).append('/').append(entry.getValue().signature()));
        recipe.sourceFacts.stream().map(SourceFact::signature).sorted().forEach(value -> identity.append('/').append(value));
        identity.append('/').append(new TreeMap<>(recipe.authorities));
        return new Compiled(recipe, plans, producers, sources, missing, ExtensionTypes.hash(identity.toString()));
    }

    private static void resolve(ExtensionRegistry registry, Recipe recipe, FactDefinition<?> definition, Support support,
            Map<Query,FactProvider<?>> producers, Map<Query,SourceFact<?>> sources, Map<Query,String> missing, Set<Id> path) {
        if (definition.spatialScale() != support.scale()) throw new IllegalArgumentException("Fact/support scale mismatch: " + definition.key());
        FactDefinition<?> registered = registry.facts().get(definition.key());
        if (registered == null || !registered.signature().equals(definition.signature()))
            throw new IllegalArgumentException("Incompatible fact contract: " + definition.key());
        Query query = new Query(definition.key(), support);
        if (sources.containsKey(query) || producers.containsKey(query) || missing.containsKey(query)) return;
        if (!path.add(definition.key())) throw new IllegalArgumentException("Fact dependency cycle: " + definition.key());
        SourceFact<?> source = recipe.sourceFacts.stream().filter(input -> input.definition.key().equals(definition.key())
                && input.support.contains(support)).findFirst().orElse(null);
        List<FactProvider<?>> choices = registry.providersFor(definition.key());
        Id authority = recipe.authorities.get(definition.key());
        if (source != null) {
            if (authority != null) throw new IllegalArgumentException("Both snapshot and computed authority for " + definition.key());
            sources.put(query, source); path.remove(definition.key()); return;
        }
        FactProvider<?> provider;
        if (authority != null) provider = choices.stream().filter(choice -> choice.id().equals(authority)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Selected fact authority is not registered"));
        else if (choices.size() > 1) throw new IllegalArgumentException("Multiple fact producers require explicit authority/reducer: " + definition.key());
        else provider = choices.isEmpty() ? null : choices.get(0);
        if (provider == null) { missing.put(query, "MissingProvider(" + definition.key() + ")"); path.remove(definition.key()); return; }
        Support complete = support.expand(provider.halo()); provider.budget().validate(complete);
        for (FactDefinition.Requirement<?> dependency : provider.requires()) {
            if (dependency.definition().epoch().stage() > provider.evaluationStage())
                throw new IllegalArgumentException("Provider reads a future fact");
            resolve(registry, recipe, dependency.definition(), complete, producers, sources, missing, path);
            FactProvider<?> upstream = producers.get(new Query(dependency.definition().key(), complete));
            if (upstream != null && upstream.evaluationStage() > provider.evaluationStage())
                throw new IllegalArgumentException("Provider precedes its upstream producer");
            String failure = missing.get(new Query(dependency.definition().key(), complete));
            if (failure != null) missing.put(query, failure + " required by " + provider.id());
        }
        if (!missing.containsKey(query)) producers.put(query, provider);
        path.remove(definition.key());
    }
    private static boolean overlaps(Support left, Support right) {
        return left.minX() <= right.maxX() && right.minX() <= left.maxX()
                && left.minZ() <= right.maxZ() && right.minZ() <= left.maxZ();
    }
    private static boolean conflicts(ProcessOperator left, ProcessOperator right) {
        return intersects(left.writes(), right.reads()) || intersects(left.writes(), right.writes())
                || intersects(right.writes(), left.reads());
    }
    private static boolean intersects(Set<?> left, Set<?> right) { return left.stream().anyMatch(right::contains); }
    private static void orderConflict(ProcessOperator left, ProcessOperator right, Map<String,Set<String>> edges) {
        if (!conflicts(left, right)) return;
        if (left.evaluationStage() != right.evaluationStage()) {
            ProcessOperator earlier = left.evaluationStage() < right.evaluationStage() ? left : right;
            ProcessOperator later = earlier == left ? right : left;
            edges.get(later.id().value()).add(earlier.id().value());
        } else if (!reachable(edges, left.id().value(), right.id().value(), new HashSet<>())
                && !reachable(edges, right.id().value(), left.id().value(), new HashSet<>()))
            throw new IllegalArgumentException("Unordered process read/write conflict");
    }
    private static boolean reachable(Map<String,Set<String>> edges, String from, String to, Set<String> visited) {
        if (from.equals(to)) return true;
        if (!visited.add(from)) return false;
        for (String prior : edges.getOrDefault(from, Set.of())) if (reachable(edges, prior, to, visited)) return true;
        return false;
    }
    private static List<String> topological(Map<String,Set<String>> edges) {
        Map<String,Set<String>> remaining = new TreeMap<>(); edges.forEach((id, deps) -> remaining.put(id, new HashSet<>(deps)));
        List<String> result = new ArrayList<>();
        while (!remaining.isEmpty()) {
            String next = remaining.entrySet().stream().filter(entry -> entry.getValue().isEmpty()).map(Map.Entry::getKey)
                    .findFirst().orElseThrow(() -> new IllegalArgumentException("Cyclic compiled dependencies"));
            result.add(next); remaining.remove(next); remaining.values().forEach(deps -> deps.remove(next));
        }
        return List.copyOf(result);
    }

    public static final class Compiled {
        private final Recipe recipe;
        private final List<Planned> plans;
        private final Map<Query,FactProvider<?>> producers;
        private final Map<Query,SourceFact<?>> sources;
        private final Map<Query,String> missing;
        private final String signature;
        private final Map<String,FactValue<?>> cache = new ConcurrentHashMap<>();
        private Compiled(Recipe recipe, List<Planned> plans, Map<Query,FactProvider<?>> producers,
                Map<Query,SourceFact<?>> sources, Map<Query,String> missing, String signature) {
            this.recipe = recipe; this.plans = List.copyOf(plans); this.producers = Map.copyOf(producers);
            this.sources = Map.copyOf(sources); this.missing = Map.copyOf(missing); this.signature = signature;
        }
        public String signature() { return signature; }
        public Recipe recipe() { return recipe; }
        public List<String> executionOrder() {
            return plans.stream().flatMap(plan -> plan.operators.stream()
                    .map(operator -> plan.instance.stableId() + "/" + operator.id())).toList();
        }
        public int cachedFacts() { return cache.size(); }
        public List<Support> supports() {
            return plans.stream().filter(plan -> plan.disabledReason == null).map(Planned::support).distinct().toList();
        }
        public <T> FactValue<T> executeFact(FactDefinition<T> definition, Support support) {
            return new RuntimeFacts(new Meter(recipe.limits)).get(definition, support);
        }
        public Execution execute(PhysicalState target) {
            synchronized (target) {
                PhysicalState world = target.copy(); world.bindRecipe(signature); Meter meter = new Meter(recipe.limits);
                RuntimeFacts facts = new RuntimeFacts(meter);
                List<EffectBundle> effects = new ArrayList<>(); List<InstanceResult> results = new ArrayList<>();
                List<CommittedPlan> committed = new ArrayList<>();
                for (Planned plan : plans) executePlan(plan, world, facts, meter, effects, results, committed);
                revalidateFinal(world.snapshot(), committed, results);
                target.replaceWith(world);
                return new Execution(signature, target.snapshot(), effects, results, meter.work, meter.evaluations);
            }
        }
        @SuppressWarnings("unchecked")
        private <P> void executePlan(Planned plan, PhysicalState world, RuntimeFacts facts, Meter meter,
                List<EffectBundle> effects, List<InstanceResult> results, List<CommittedPlan> committed) {
            String absence = plan.disabledReason;
            FactDefinition.Reader reader = facts.reader(plan.requirements, plan.support);
            if (absence == null) absence = facts.absence(plan.requirements, plan.support);
            VariantSpec<P> variant = (VariantSpec<P>) plan.variant;
            if (absence == null && variant != null && !variant.eligibility().test(reader, plan.support))
                absence = "Variant NotApplicable: " + variant.id();
            if (absence != null) {
                if (plan.required) throw new IllegalArgumentException(absence);
                results.add(result(plan, false, absence, null, null, null)); return;
            }
            ModuleSpec<P> module = (ModuleSpec<P>) plan.module;
            ModuleRandom random = new ModuleRandom(recipe.worldSeed, recipe.coreRandomProtocolRevision,
                    plan.instance.ownerId, module.id(), module.moduleRandomRevision(), plan.instance.slotId);
            Map<String,Double> overrides = new HashMap<>();
            if (variant != null) overrides.putAll(variant.conditionedDefaults()); overrides.putAll(plan.instance.privateOverrides);
            ParameterSchema.Resolved<P> parameters = module.privateParameters().resolve(overrides, reader, random);
            if (variant != null && !variant.parameterConstraints().test(parameters.value(), reader))
                throw new IllegalArgumentException("Requested variant violates hard parameter constraints: " + variant.id());
            PhysicalState candidate = world.copy(); List<EffectBundle> local = new ArrayList<>();
            List<EffectBundle> newlyApplied = new ArrayList<>();
            String eventContext = ExtensionTypes.hash(ExtensionTypes.token(recipe.worldSeed)
                    + ExtensionTypes.token(recipe.coreRandomProtocolRevision) + ExtensionTypes.token(plan.instance.epoch)
                    + ExtensionTypes.token(plan.support) + ExtensionTypes.token(plan.instance.variantId)
                    + ExtensionTypes.token(module.privateParameters().signature()) + new TreeMap<>(parameters.inputs()));
            for (ProcessOperator operator : plan.operators) {
                String eventId = plan.instance.stableId() + "/" + operator.id() + "/" + module.moduleVersion()
                        + "/" + operator.implementationVersion() + "/" + eventContext;
                if (candidate.hasEvent(eventId)) { local.add(candidate.committedEffect(eventId)); continue; }
                EffectBundle.Provenance provenance = new EffectBundle.Provenance(eventId, module.id(), module.moduleVersion(),
                        operator.id(), operator.implementationVersion(), plan.instance.ownerId, module.evidenceRefs());
                ProcessContext context = new ProcessContext(plan, operator, parameters.value(), random, provenance,
                        facts.reader(operator.requires(), plan.support), candidate.snapshot(), meter);
                EffectBundle effect = operator.executor().execute(context);
                if (effect == null || !effect.provenance().equals(provenance) || !plan.support.contains(effect.supportBounds())
                        || !effect.epoch().equals(plan.instance.epoch))
                    throw new IllegalArgumentException("Process changed provenance/epoch/complete support");
                effect.validateCapabilities(operator.capabilities(), recipe.consumers);
                if (!operator.writes().containsAll(effect.writtenState()))
                    throw new IllegalArgumentException("Undeclared process physical writes");
                candidate.apply(effect); local.add(effect); newlyApplied.add(effect); meter.event();
            }
            ModuleSpec.Observation observation = new ModuleSpec.Observation(candidate.snapshot(), plan.support, plan.instance.epoch, local);
            ModuleSpec.Detection detection = module.detector().detect(observation);
            ModuleSpec.Detection variantDetection = variant == null ? null : variant.detector().detect(observation);
            boolean matched = detection.matches() && (variantDetection == null || variantDetection.matches());
            if (!matched && plan.required) throw new IllegalArgumentException("Measured target failed: "
                    + detection.reason() + (variantDetection == null ? "" : "; " + variantDetection.reason()));
            if (matched) {
                world.replaceWith(candidate); effects.addAll(newlyApplied);
                committed.add(new CommittedPlan(plan, results.size(), local));
            }
            results.add(result(plan, matched, matched ? "Generated and independently detected" : "Measured target failed",
                    parameters, detection, variantDetection));
        }
        private void revalidateFinal(PhysicalState.Snapshot snapshot, List<CommittedPlan> committed,
                List<InstanceResult> results) {
            // One final check per committed instance; never undo effects already consumed by later processes.
            for (CommittedPlan realized : committed) {
                Planned plan = realized.plan;
                ModuleSpec.Observation observation = new ModuleSpec.Observation(snapshot, plan.support,
                        plan.instance.epoch, realized.effects);
                ModuleSpec.Detection detection = plan.module.detector().detect(observation);
                ModuleSpec.Detection variantDetection = plan.variant == null ? null : plan.variant.detector().detect(observation);
                boolean matched = detection.matches() && (variantDetection == null || variantDetection.matches());
                String failure = "Final measured target failed: " + detection.reason()
                        + (variantDetection == null ? "" : "; " + variantDetection.reason());
                if (!matched && plan.required)
                    throw new IllegalArgumentException(plan.instance.stableId() + ": " + failure);
                InstanceResult previous = results.get(realized.resultIndex);
                results.set(realized.resultIndex, result(plan, matched,
                        matched ? "Generated and independently detected in final state"
                                : failure + "; committed physical effects retained for downstream consistency",
                        previous.parameters, detection, variantDetection));
            }
        }
        private InstanceResult result(Planned plan, boolean generated, String reason, ParameterSchema.Resolved<?> parameters,
                ModuleSpec.Detection detection, ModuleSpec.Detection variant) {
            return new InstanceResult(plan.instance.stableId(), plan.module.id(), plan.instance.variantId, generated,
                    reason, parameters, detection, variant);
        }
        private final class RuntimeFacts {
            private final Meter meter;
            private final Map<Query,FactValue<?>> evaluated = new HashMap<>();
            RuntimeFacts(Meter meter) { this.meter = meter; }
            @SuppressWarnings("unchecked") <T> FactValue<T> get(FactDefinition<T> definition, Support support) {
                Query query = new Query(definition.key(), support);
                SourceFact<?> source = sources.get(query);
                if (source != null) {
                    if (!source.definition.signature().equals(definition.signature()))
                        throw new IllegalArgumentException("Incompatible typed source query");
                    return (FactValue<T>) source.value;
                }
                if (missing.containsKey(query)) return new FactValue.MissingProvider<>(definition.key());
                FactProvider<?> provider = producers.get(query);
                if (provider == null) throw new IllegalArgumentException("Fact query was not compiled for support: " + query);
                if (!provider.provides().signature().equals(definition.signature()))
                    throw new IllegalArgumentException("Incompatible typed provider query");
                FactValue<?> done = evaluated.get(query); if (done != null) return (FactValue<T>) done;
                String cacheKey = signature + "/" + provider.signature() + "/" + query;
                done = cache.get(cacheKey); if (done != null) { evaluated.put(query, done); return (FactValue<T>) done; }
                Support complete = support.expand(provider.halo());
                String absent = absence(provider.requires(), complete);
                FactValue<?> value;
                if (absent != null) value = new FactValue.NotApplicable<>("Upstream " + absent);
                else {
                    meter.fact(); Counter counter = new Counter(provider.budget(), meter);
                    FactDefinition.Reader inputs = reader(provider.requires(), complete);
                    value = provider.evaluator().evaluate(new FactProvider.Context() {
                        @Override public Support support() { return complete; }
                        @Override public void consumeWork(long units) { counter.consume(units); }
                        @Override public <V> FactValue<V> fact(FactDefinition<V> fact) { return inputs.fact(fact); }
                    });
                }
                definition.validate(value); evaluated.put(query, value); cache.putIfAbsent(cacheKey, value);
                return (FactValue<T>) value;
            }
            FactDefinition.Reader reader(List<FactDefinition.Requirement<?>> requirements, Support support) {
                return new FactDefinition.Reader() {
                    @Override public <T> FactValue<T> fact(FactDefinition<T> definition) {
                        boolean declared = requirements.stream().anyMatch(requirement ->
                                requirement.definition().signature().equals(definition.signature()));
                        if (!declared) throw new IllegalArgumentException("Undeclared fact read " + definition.key());
                        return get(definition, support);
                    }
                };
            }
            String absence(List<FactDefinition.Requirement<?>> requirements, Support support) {
                for (FactDefinition.Requirement<?> requirement : requirements) {
                    FactValue<?> value = get(requirement.definition(), support);
                    if (value instanceof FactValue.NotApplicable<?> absent)
                        return "NotApplicable(" + requirement.definition().key() + "): " + absent.reason();
                    if (value instanceof FactValue.MissingProvider<?> missing)
                        return "MissingProvider(" + missing.key() + ")";
                    if (value instanceof FactValue.Uncertain<?> && !requirement.allowUncertain())
                        return "Uncertain fact not admitted: " + requirement.definition().key();
                }
                return null;
            }
        }
        private static final class ProcessContext implements ProcessOperator.Context {
            private final Planned plan; private final ProcessOperator operator; private final Object parameters;
            private final ModuleRandom random; private final EffectBundle.Provenance provenance;
            private final FactDefinition.Reader facts; private final PhysicalState.Snapshot state; private final Counter counter;
            ProcessContext(Planned plan, ProcessOperator operator, Object parameters, ModuleRandom random,
                    EffectBundle.Provenance provenance, FactDefinition.Reader facts, PhysicalState.Snapshot state, Meter meter) {
                this.plan = plan; this.operator = operator; this.parameters = parameters; this.random = random;
                this.provenance = provenance; this.facts = facts; this.state = state; counter = new Counter(operator.budget(), meter);
            }
            @Override public Support support() { return plan.support; }
            @Override public Epoch epoch() { return plan.instance.epoch; }
            @Override public Object parameters() { return parameters; }
            @Override public ModuleRandom random() { return random; }
            @Override public EffectBundle.Provenance provenance() { return provenance; }
            @Override public <T> FactValue<T> fact(FactDefinition<T> definition) { return facts.fact(definition); }
            private void read(StateKey key) {
                if (!operator.reads().contains(key)) throw new IllegalArgumentException("Undeclared physical read " + key);
            }
            private void cell(Cell cell) { if (!plan.support.contains(cell)) throw new IllegalArgumentException("Read outside planned support"); }
            @Override public PhysicalState.Column column(Cell cell) { read(StateKey.GEOMETRY); cell(cell); return state.column(cell); }
            @Override public double sourceVolume(String sourceId) { read(StateKey.INVENTORY); return state.inventory().getOrDefault(sourceId, 0.0); }
            @Override public double conductivity(Cell cell) { read(StateKey.MATERIAL); cell(cell); return state.conductivity(cell); }
            @Override public EffectBundle.BasinHydro basin(String basinId) {
                read(StateKey.BASIN); read(StateKey.HYDROLOGY);
                if (state.invalidated(StateKey.BASIN, basinId, plan.support) || state.invalidated(StateKey.HYDROLOGY, basinId, plan.support))
                    throw new IllegalArgumentException("Stale basin/hydrology cannot be read after invalidation");
                Support basinSupport = state.basinSupports().get(basinId);
                if (basinSupport != null && !plan.support.contains(basinSupport))
                    throw new IllegalArgumentException("Basin read requires complete basin support");
                return state.basins().get(basinId);
            }
            @Override public void consumeWork(long units) { counter.consume(units); }
        }
    }
    private static final class Meter {
        private final Limits limits; private long work; private int events; private int evaluations;
        Meter(Limits limits) { this.limits = limits; }
        void consume(long units) {
            if (units < 1 || (work = Math.addExact(work, units)) > limits.maxWorkUnits)
                throw new IllegalArgumentException("Runtime work budget exceeded");
        }
        void event() { if (++events > limits.maxEvents) throw new IllegalArgumentException("Runtime event budget exceeded"); }
        void fact() { if (++evaluations > limits.maxFactEvaluations) throw new IllegalArgumentException("Runtime fact budget exceeded"); }
    }
    private static final class Counter {
        private final WorkBudget budget; private final Meter meter; private long work;
        Counter(WorkBudget budget, Meter meter) { this.budget = budget; this.meter = meter; consume(1); }
        void consume(long units) {
            if (units < 1 || (work = Math.addExact(work, units)) > budget.maxWorkUnits())
                throw new IllegalArgumentException("Producer/operator work budget exceeded");
            meter.consume(units);
        }
    }
}
