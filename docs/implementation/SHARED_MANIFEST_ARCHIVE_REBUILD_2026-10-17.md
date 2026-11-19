# Shared rock/water manifest inputs and fresh-JVM scientific reconstruction

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

M0/M5 prerequisite increment, not completed migration or world-executor
registration. `CausalRockManifestArchive` persists the actual intrinsic shared
manifest inputs; executable physical exterior producers remain separate and
mandatory. No stored label, hash, wall or witness substitutes for their work.

## Schema and Execution Boundary

Format 1, magic `GCRM`, exact QA purpose, component model/executor/evidence and
parent/profile/rock-model/evolution/particle/reconstruction/final-water module
versions. Payload contains:

- Nested complete bounded dry geological declaration, not a saved approval.
- Physical/approval epoch, minimum sourced Y, rainfall/runoff/sediment packing,
  all four constitutive forcing parameters.
- Ordered evolution epochs: identity, duration, rain multiplier, exact selected
  process set; full deterministic solver work/step/CFL/balance limits.
- Parent spacing/node/work/expansion limits, profile segment allowance, particle
  component/work limits, optional final-water stage and its complete limits,
  and the shared combined allowance.

No request, observer rectangle, parent mesh, completed field, particle/water
result, preparation scratch or executable callback is serialized. The shared
scientific identity continues to exclude observation coordinates. The nested
dry geological declaration still has its real physical source/output support;
that is not a newly serialized observer window.

Total bytes are limited to 2,097,152 before reader copying and during writer
growth. Each string is strict UTF-8 <=1,024 bytes, nested geology <=524,288
bytes, epochs <=4,096, process set <=enum size. Counts are admitted before
list allocation; unknown versions/process names, nonfinite values, duplicate/
unordered process sets, malformed strings, noncanonical activation bytes and
trailing/truncated data refuse. Standard constructors still reject invalid
physical ranges, duplicate epochs and non-executable glacier/relict operators.
Large otherwise structurally valid inputs can exceed the explicit byte budget;
they refuse, rather than truncating history to fit.

```text
read(bytes) -> Inputs (no program, no exterior, no scientific approval)
Inputs.recompileGeology() -> original dry compiler -> Manifest
Manifest + actual support request + explicit live Exterior
  -> original shared prepare / real source history and positive incision
  -> source-particle audit -> optional actual final-water solve
  -> completed immutable Program
```

Recompilation independently checks the geological inventory and source-depth
relationship. Valid structural decoding cannot fund an insufficient receiver,
erase a required capability or approve exhausted work. Unknown live exterior
evidence still yields no completed program. Exterior identity remains in the
actual recipe; archive decoding does not supply a default producer.

The existing `Optional.empty()` final-water declaration remains **unavailable**,
not a synthetic zero-water result. Historical runoff/erosion/particle processes
remain necessary and execute unchanged. Ordered per-epoch process activation
survives exactly, including mixed declared diffusion/erosion epochs. This is
not persistence of the whole game's L1-L7/options activation graph.

## Evidence

`verifyCausalRockManifestArchive` passes **20,073 checks**:

- Three actual closed/reopened file cases: wet, unavailable-final-water and a
  two-epoch forcing/activation variant. Fixture sizes 2,564 / 2,528 / 2,624
  bytes. All reconstruct independently owned geological programs and actually
  rerun scientific preparation/finish; none restores a cached completed field.
- All intrinsic manifest fields, exact binary re-encoding, recipe, executed
  parent, completed program, particle evidence, solid/mass/history-water/final-
  water ledgers and actual work match. Positive sourced incision and positive
  finite lake water are required, not just identity parity.
- All 4,096 metre-centre terrain/water queries per case and a 256-column chunk
  match. Final-stage OFF retains exact historical physics and spends less work.
- Every truncated prefix refuses. 5,128 single-byte mutations give 1,687
  readable altered inputs with exact re-encoding and 3,441 refusals. Readable
  changes do not imply successful compilation or scientific approval.
- Outer/nested size bounds, corrupt epochs/process/activation/executor/head,
  insufficient work, unsupported source depth, unfunded nested geology,
  immutable ownership, actual early/middle/late cancellation and retry pass.
- All 4,096 admitted epochs roundtrip. A cumulative >2MiB payload with individually
  permitted strings refuses during bounded output growth.

The initial run failed only its test cancellation trigger: 15 requested checks
exceeded the short path's actual sites. The test now first observes each real
scope and cancels at entry, midpoint and its final internal site; product
`PlanningCancellation` and the physical compiler were not changed. The corrected
initial full scientific regression passes exit 0, 1m9s / 19 Gradle tasks.

`verifyCausalRockManifestArchiveCrossJvm` adds real process isolation: writer
JVM PID 7760 exits, then reader JVM PID 41448 restores the component file and
reruns actual geological compilation, evolution, particle audit and final water.
Seventeen checks compare science/recipe/parent/program/geometry identities,
actual ledgers, work and all 4,096 observed columns against an independent QA
reference. The reference is never passed into a compiler or used as approval.
Both processes explicitly construct the existing laboratory exterior; it is
not discovered from archive labels or claimed as a natural divide.
The cross-process reference uses the same scientific implementation on original
versus restored inputs; it is reconstruction parity, not a new independent
physical calibration. Existing dense geological/triangle/particle oracles remain
separate and pass in the combined run.

Final current-source combined run: **exit 0, 2m23s / 28 Gradle tasks**. In
addition to both new archive modes, it passes dry archive (203,083), dry dense
oracle (2,179,173), shared component (18,555), sourced evolution (4,127), changed-
bed water (5,132), fixed-bed water (8,594), terminal transfer (120), hydrology
(168), scalar (119,164), reconstruction metering (11,743,250), actual parent
(2,897), architecture (85), work graph (70) and cancellation. The native suite
also passes 46,183,664 dry storage checks plus its section/light/origin gates.

Three raw logs, including the initial failed cancellation fixture, plus the
actual cross-JVM manifest/reference bytes are archived in
[`CSG-MANIFEST-ARCHIVE-20261017`](../feedback/evidence/CSG-MANIFEST-ARCHIVE-20261017/).
The final log is
[`causal-manifest-archive-final-20261017.log`](../feedback/evidence/CSG-MANIFEST-ARCHIVE-20261017/causal-manifest-archive-final-20261017.log).

All commands use cached artifacts, `--offline`, and exclude
`createMinecraftArtifacts`/`downloadAssets`. No client assets are downloaded.
The isolated native FML suite remains a detached dry fixture, not wet native
publication or actual gameplay/world lifecycle acceptance.

Source SHA256:

| Source | SHA256 |
| --- | --- |
| `CausalRockManifestArchive.java` | `124f25ad940684ddca1c5e230d7fe8c9b6860c6619f7fb1c6b1f16683704c962` |
| `CausalRockManifestArchiveTest.java` | `6f77dfcbeeb57c65ceb217fadd7132f72504a34e6b0d8baf1d0df72d93b44bc1` |

## Remaining Scope and Performance

This is reconstruction of **intrinsic shared manifest inputs**, not a complete
saved physical component: boundary producer declarations/parameters, natural
whole-history/upstream/receiver/leakage proof, general overlapping-closure merge,
support/canonical component lookup and final cross-domain water/solid authority
remain required. Current laboratory history boundaries remain laboratory
assumptions, even though un-walled final terrain contains positive water.

Production world/component store, bounded single-flight reconstruction,
transaction/crash recovery, activation/executor dispatch, native wet/cover
quantization, FEATURES/FULL, actual world reopen/player edits, and renderer/
flight/frame-tail/retained-heap/OOM acceptance remain open. Existing legacy
saved routes were not remapped to this QA model. M0-M7 remain partial.

Reading an input file does not automatically accelerate scientific planning;
calling reconstruction per chunk would repeat work. No complete-generation
speedup or 200-250 complete visible fresh chunks/s is claimed. No installed
JAR, player save, launcher/JVM configuration, heap/thread pool, commit or push
changed in this increment.
The current legacy cold-halo diagnostic is **9,194.3473ms**. The separate
warm-halo native sample (16.0484ms) excludes preparation; their ratio is not a
valid speedup. These isolated observations are not a controlled regression
comparison against older runs and do not attribute changes to this archive.

Internal product SHA256 independently matches the native launch marker:
`1081226424232ea15c21fce0e33c097de15b7f6871da9ea20923cb493a551467`.
All three new archive product classes are present, with no QA/test companion
payload. This internal JAR still has `.10` metadata and is not the immutable
installed playtest.10; no deployment or newly rendered client test is implied.

Related: [migration register](CAUSAL_MIGRATION_LEDGER_2026-10-15.md),
[shared component semantics](SHARED_ROCK_PHYSICAL_MANIFEST_2026-10-17.md),
[dry input reconstruction](CAUSAL_DRY_DECLARATION_REBUILD_2026-10-17.md).
