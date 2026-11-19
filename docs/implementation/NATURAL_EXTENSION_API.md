# Natural Extension API

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

Status: executable pure-Java contract and fixtures. This is not Minecraft client,
packaged-server, real DEM, or calibrated-process acceptance.

The current `NaturalMetrePlanSource` production bridge rejects selected custom
recipes and private parameters without a certified native geometry/material/
history consumer. The extension demos therefore establish contract/fixture
behavior, not an independently installable production landform. Current
delivery limits are listed in
[`OPEN_GATES_2026-10-05.md`](OPEN_GATES_2026-10-05.md).

The source contract is `docs/design/05-EXTENSION-VARIANTS-AND-PARAMETERS.md`.
Implementation is in `com.geolab.worldgen.extension`. It does not expand
`ScientificGenerationOptions.Module` and does not change existing options.

## Registry and Saved Identity

`ExtensionRegistry` registers namespaced `ModuleSpec<P>`, `FactDefinition<T>`,
`FactProvider<T>`, `ProcessOperator`, and `VariantSpec<P>`. Duplicate IDs or
incompatible definitions for the same fact key are rejected. A fact definition
binds Java type, unit, scale, named epoch/stage, validity revision, semantics,
and quality. The declared version must change whenever implementation semantics
change, including parameter resolvers and detectors.

`BuiltInModules.registry()` registers all eight V4 module specifications.
`BuiltInModules.id(Module.PEAK_RIDGE)` is `geolab:peak_ridge`; every legacy ID is
`geolab:` plus the lower-case enum name. `registerAdapter(registry, module,
executor)` supplies the actual native process executor. A registry specification
without its executor is deliberately not runnable and cannot obtain a valid
selected-definition signature.

`registry.definitionSignature(enabledIds, selectedVariants)` takes a set of
enabled module IDs and a map of base-module ID to variant ID. It includes only
the selected closure of module/schema/resolver/detector, variant, operator,
fact and provider versions. Unrelated registry additions do not change it.
Unknown IDs, missing executors, ambiguous provider authorities, and provider
cycles fail. Use this signature in the saved options/profile identity.

Register plugins before freezing options. `snapshot()` makes an independent
registry copy; the compiler always snapshots the supplied registry. Concurrent
startup registration is not supported; the production owner should freeze its
registry before concurrent compilation.

## Compilation and Execution

```java
var request = new ExtensionCompiler.Instance(
        new ExtensionTypes.Id("geolab:snow_margin_debris_rampart"),
        "parent/catchment-42/slope-2", "snow-margin-stage-1",
        completeFeatureSupport, postDepositionEpoch, null,
        Map.of("depositionSpread", 2.0), false);
var recipe = new ExtensionCompiler.Recipe(
        seed, 1, List.of(request), typedSourceSnapshots,
        Map.of(), supportedPhysicalConsumers,
        new ExtensionCompiler.Limits(1000000, 64, 32));
var compiled = ExtensionCompiler.compile(registry, recipe);
var execution = TerrainExtensionAdapter.execute(compiled,
        cell -> sampleActualAcceptedNativeColumn(cell.x(), cell.z()),
        actualRemainingSourceInventory, actualBasinSnapshots, 4096);
```

The sampler returns `PhysicalState.Column(bedrockY, sedimentThickness, voids)`.
It is read-only and must cover the entire compiled support including declared
operator/variant halos. Sampling budget exhaustion rejects; it never clips the
feature to a tile. Use canonical parent/feature and slot IDs, not candidate-array
indices. `compiled.supports()` exposes the needed complete supports.
Sampled pre-existing sediment is geometric baseline only: the state constructor
does not invent material identity or conductivity for it. This ABI has no typed
baseline-material initialization, so a process requiring native pre-existing
material properties must receive explicit native facts or await that adapter.

`SourceFact<T>` accepts a `FactDefinition<T>`, one explicit `FactValue<T>`, its
support, producer version, and optionally a canonical content identity. Its
convenience constructor supports primitive/string/enum values only; structured
values require an explicit content digest. Snapshots cannot overlap for the same
key. An explicit provider-authority map selects one registered provider when
multiple providers exist; no last-loaded overwrite or implicit reducer exists.

Compilation resolves recursive fact dependencies before private parameters or
physical execution. It rejects cycles, mismatched type/unit/scale/epoch,
future-stage dependencies, absent required facts, missing executors, unsupported
consumer capabilities, unplanned variant writes/halos, conflicting unordered
read/write operations, and finite work/event/fact-budget overflow. Fact queries
are lazy, deterministic and cached by recipe/source/producer versions plus the
full spatial query and fact epoch. `executeFact(definition, support)` can query
a compiled fact without executing terrain processes.

Private parameters are schema-bounded numeric requests resolved into the
module's own Java type. Only enabled eligible candidates resolve them.
Variant defaults precede explicit instance controls; neither can bypass hard
field or joint constraints. Facts are not overridable private controls.

`compiled.execute(physicalState)` executes a complete transactional schedule.
Undeclared physical/fact reads, out-of-support reads, undeclared writes,
unsupported output, insufficient inventory, or failed required detection reject
without publishing partial changes. Optional detection failures roll back the
candidate, its material debit, and its labels.

`execution.finalSnapshot()` is authoritative physical state, including public
geometry, materials, inventories, basin state, topology, invalidation scopes,
and affected parent ports. `execution.instances()` exposes resolved typed
parameters, explicit failure reasons and independent measured detections.
`execution.effects()` contains **only newly committed** effects. Re-executing
the same compiled recipe on the same state returns no effects to realize again.
The state is bound to that frozen recipe; a changed recipe is rejected. This is
not an old-world hot-add/migration API.

## Native Production Integration

1. Keep the actual native parent history and material ledgers authoritative.
   Built-in adapters must emit real accepted native deltas relative to their
   sampled before-state, with actual source inventory and source debits.
   Never fabricate inventory merely to attest an already-created deposit.
2. Extension-only requests can execute on the accepted native post-dry state;
   native built-in executors remain registered for profile identity and other
   requests, but should not be executed twice on pre-existing native geometry.
3. Consume final geometry and material state before final basin/hydrology and
   observed classification. `TerrainExtensionAdapter.finalSurface` reads the
   updated column or falls back to the original sampler outside planned support.
4. Material thickness and positive sediment geometry must agree at **each**
   column. `MaterialBody.volume()` is continuous **bulk** geometric volume;
   `solidVolume()` is `volume() * (1 - porosity)`, with the versioned basis
   `bulk-column-unit-area/solid-porosity-1`. Porosity must be below one. The full
   transfer constructor is `Transfer(sourceId, materialBodyId, inputSolidVolume,
   outputSolidVolume, storageSolidVolume)`. Every stored amount must link to an
   actual body; each body's summed storage must equal its **solid** volume.
   The four-argument constructor is only for transfers with zero storage.
   Source inventory is solid volume and cannot be exceeded. Legacy
   `inputVolume/outputVolume/storageVolume` accessors also mean solid volume.
   Event IDs prevent duplicate debit on replay. Native realization must freeze
   final integer material intervals once, derive their bulk occupation, and use
   the native ledger's `solidDebit(bulk, porosity)` reservation. Continuous
   physical mass and conservative integer reservation are distinct: declare
   rounding and sub-block disposition instead of disguising reservation
   rounding as physical exported mass. The pure API does not quantize blocks.
   Negative sediment deltas are rejected until explicit existing-body removal
   and linked transport/disposition are supported; bedrock erosion is separate.
5. Geometry invalidates basin and hydrology; material invalidates hydrology.
   `EffectBundle` has an optional eleventh `HydroCoverage` argument.
   Invalidating adapters use `HydroCoverage.affected(basinIds)`; a complete
   support solve uses `HydroCoverage.recomputed(basinIds)`, enumerating exactly
   the basin IDs published in `hydroChanges`. Only those named dependencies
   within fully recomputed support become fresh. Same-support basin B cannot
   clear basin A, and disjoint or narrower support cannot clear wider coverage.
   The ten-argument constructor means **unknown** affected dependencies; those
   invalidations remain conservatively stale even after ordinary hydro writes.
   A caller must provide honest complete-parent dependency evidence, not infer
   coverage from rectangle overlap alone. `dependencyInvalidations()` exposes
   IDs and supports; `invalidationScopes()` remains a support-only view.
   A basin with a known solved support cannot be recomputed or
   read through a narrower support. The production parent owns basin-boundary
   escalation; affected parent ports cannot be silently treated as local-only.
6. The pure state supports vertical spans, but ordinary consumers must omit
   `MULTI_SPAN_3D`. Both declared and undeclared multi-span output is then rejected.
   Capability advertisement must represent a real realization consumer.

The current scheduler handles acyclic staged operations. It has no coupled
convergence solver, chemistry, live ice dynamics, external fact fetching,
automatic reducers, cross-scale resampling, or save migration. Facts within one
query use a common declared spatial scale; cross-scale adapters must explicitly
produce correctly scoped facts before this API is called. Public physical fields
are interchange contracts, not an automatic guarantee of calibrated science.

## Determinism

Full compiled `signature()` includes enabled instances, versions, private
requests, source content, provider authority, support, epoch and budgets for
save/cache isolation. Definition and recipe signatures also bind the linked
solid/bulk and basin-coverage physical contract revision. It is **not** mixed
into random draws.

`ModuleRandom` keys each draw by world seed, core random-protocol revision,
canonical owner ID, module ID, module random revision, stable slot ID,
parameter key and candidate attempt. Adding an unrelated module preserves these
draws. Related new physical effects can still legitimately change downstream
state. Module algorithm/random changes require its local revision; shared
protocol changes explicitly permit world-wide changes.

## Executable Fixtures

`NaturalExtensionContractTest.main` runs E01-E12, plus bounded work, fact/process
cycles, replay realization, per-column conservation and scoped hydro regression
fixtures. `ExtensionDemos.register` supplies actual snowbed production,
snow-margin deposition using private width/continuity controls, ice-margin
deposition followed by basin/hydrology recomputation, and a detected asymmetric
peak variant. These are **idealized proxies with calibration-required evidence**,
not a claim that every named natural landform mechanism is scientifically solved.

Isolated verification performed with Java 25.0.2, without Gradle/shared-build use:

```powershell
javac -encoding UTF-8 -d build/extension-agent-classes `
  src/main/java/com/geolab/worldgen/ScientificGenerationOptions.java `
  src/main/java/com/geolab/worldgen/extension/*.java `
  src/test/java/com/geolab/worldgen/extension/*.java
java -cp build/extension-agent-classes `
  com.geolab.worldgen.extension.NaturalExtensionContractTest
```

Observed output: `NaturalExtensionContractTest E01-E12 assertions=101`.
This entry point is now wired as `verifyNaturalExtensionContract` in Gradle's
foundation group. Its fixture assertions do not establish the native
production adapter, saved profile, final classifier or Minecraft realization;
those require separate production evidence.
