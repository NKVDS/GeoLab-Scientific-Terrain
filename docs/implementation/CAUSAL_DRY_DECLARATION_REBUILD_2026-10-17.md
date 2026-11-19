# Bounded dry scientific declaration archive and independent reconstruction

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

M0/M5 prerequisite increment. The admitted dry scientific inputs can now be
persisted and reconstructed rather than merely compared by saved fingerprints.
This is QA infrastructure, not a registered saved-world executor, world reopen
acceptance or migration completion.

## Input Format and Authority

`CausalDryDeclarationArchive` uses an explicit positional binary schema:

```text
magic GCDA / format 1 / QA purpose
  / exact model + executor + evidence + geology version + tall-world identity
seed / epoch / historical support / output domain
stripping chronology + rate + duration + finite receiver / required capabilities
parent permissions + opening + strike / paleo roof
ordered sourced layers + sedimentation/cement/compaction inputs + materials
ordered DIKE_X bodies + magma + accommodation + cooling inputs + materials
ordered prescribed vertical-shear folds
EOF
```

All material IDs, lithology names, source origins, porosity/density/conductivity/
resistance/joints/calibration, structural normals/foliation/aperture/evidence
and alteration survive. Layer/source chronology, true volumes/masses, thermal
parameters, historical inventory area and both physical domains survive.
Finite doubles preserve their IEEE bits, including signed zero. Enum names are
stored rather than ordinals; set order is canonical and duplicates refuse.

Admission is fixed before dependent allocations: 524,288 total bytes, 1,024
UTF-8 bytes per nonblank string, at most 64 layers/64 intrusions/32 folds.
The writer limits incremental buffer growth; the reader checks total size
before its owned copy and counts before list allocation. UTF-8 and UTF-16
encoding errors, nonfinite values, noncanonical booleans, empty country layers,
unknown versions/processes and trailing/truncated bytes refuse. No Java object
deserialization, reflection-driven class loading or fallback schema is used.

The dry format does not silently drop metamorphism, unconformities, volcanism,
faults or other intrusive shapes: writing these histories refuses. Required
capabilities remain intact even if the dry compiler cannot execute them.

`read` rebuilds actual geological records/frame/history and reruns their
constructors/audit. It returns only `Declaration`, never an approval/program.
The caller must explicitly run the original `CausalDryCompiler.compile`, which
still checks capabilities, chronology, support/backtrace, homogeneous stripping,
physical source area, tall envelope and finite source/receiver accounting.
For example, a structurally readable unfunded stripping declaration is still
rejected by compilation; WATER is not silently erased to gain dry approval.

There is no authentication or publication authority in these bytes. A valid
changed declaration can compile into a *different* valid program. Existing
chunk-origin metadata must then be matched against that independently compiled
program before native attachment mutation. Neither a saved hash nor successful
decoding is sufficient.

## Actual Disk and Native Integration

The existing isolated FML storage probe now writes one `dry-declaration.gcd`
per QA physical component/palette directory, closes/reopens the file, bounds
the read, reconstructs the inputs and explicitly compiles a new program.
It checks separately owned history, approval/finite removal ledger and all
2,304 source columns across nine chunks per palette.

Actual async `IOWorker` chunk write/flush/close/reopen, binary NBT and native
`SerializableChunkData.write/parse` remain independent. Restored ProtoChunks
now validate their origin attachment using the *reconstructed* program, not
the original live program. A separately reconstructed, valid changed-epoch
program refuses before attachment assignment. Both proxy and dedicated-rock
palettes exercise this negative control and then complete the positive load.

All 512 block sections, signed section addresses, saved heightmaps, threaded
light and Y=4096 torch edits retain their prior differential checks. Native
origin remains immutable provenance, not a mutable-block content checksum.
The Gradle harness requires two actual declaration-reconstruction markers,
one per palette, in addition to its existing native storage gates.

This is a standalone QA component archive plus manually restored ProtoChunks.
It does not implement `ServerLevel.copyOf/read`, world `SavedData`, atomic
world/component/chunk transactions, persistent anti-replay, world lifecycle
ownership or a production store. Crash recovery and global archive lookup are
not established by the sequential file/region roundtrip.

## Verification

- Initial compile failed because the new test used a nonexistent cancellation
  method. It was corrected to existing `PlanningCancellation.run/Cancelled`;
  no cancellation semantics or scientific gate changed.
- Corrected initial pure archive run: exit 0, 16s, 166,066 checks. Initial
  combined native/scientific regression: exit 0, 1m43s / 22 Gradle tasks.
- Hardened archive test: 203,083 checks. Six actual histories cover optional
  stripping/folds, absent intrusion, negative coordinates, minimum signed seed,
  Unicode evidence and signed-zero input. Each compares 4,096 exact columns,
  six 3D point depths per column, surface bits, complete interval materials,
  realized chunk columns, actual removal ledger and recompiled identities.
- Every truncated prefix refuses. 4,232 single-byte mutations produce 1,399
  readable altered declarations with exact re-encoding and 2,833 refusals.
  Readable mutation is not approval. Header/version/model/text/count/NaN/Inf/
  boolean/duplicate-capability/unsupported-process/oversize controls pass.
- Early/intermediate read/write cancellation and deterministic retry pass;
  returned inputs own no caller byte buffer. No partial approved program or
  native destination is exposed on these failed operations.
- Native storage: 46,183,664 checks, 18 chunks, 7,157,094 encoded chunk bytes.
  Each component declaration is 1,595 bytes in this native fixture. The pure
  variants range from 1,620 to 2,116 bytes. These are fixture sizes, not an
  asserted world-wide archive size or retained-heap measurement.
- Final current-source combined run: exit 0, 1m48s / 22 Gradle tasks. It also
  passes dry dense oracle (2,179,173), shared component (18,555), sourced rock
  evolution (4,127), changed-bed water (5,132), fixed-bed water (8,594), terminal
  transfer (120), final hydrology (168), architecture (85), work graph (70)
  and scoped cancellation, together with the existing real native harness.

Four raw logs, including the initial compile failure, are archived under
[`CSG-DECLARATION-20261017`](../feedback/evidence/CSG-DECLARATION-20261017/).
The final log is
[`causal-declaration-native-final-20261017.log`](../feedback/evidence/CSG-DECLARATION-20261017/causal-declaration-native-final-20261017.log).

All runs are offline with cached MC26.2/NeoForge26.2.0.76 artifacts and existing
QA harnesses; `createMinecraftArtifacts` and `downloadAssets` are excluded.
Expected deliberately corrupt attachment-load errors are negative controls.
Windows OSHI/WMI/performance-counter diagnostics are nonfatal environment
warnings; no registry repair or broader system modification was performed.

Source SHA256:

| Source | SHA256 |
| --- | --- |
| `CausalDryDeclarationArchive.java` | `ae5a1f5c07c61343853a28fb8711e94ce221ba3bf1fe5c27958fca0718f6caf1` |
| `CausalDryDeclarationArchiveTest.java` | `e66a7f3e2df2cfd15939eed86cdffd0ef8020af03f665916b64cdb6018b34ea7` |
| `CausalDryNativeStorageProbe.java` | `0ccbf173e578e749391260649019d532cdadcb3843a72feafae20cc4fbd31620` |

## Performance and Remaining Gates

Saving complete inputs is a correctness/lifecycle prerequisite, not automatic
planning acceleration. Recompiling on every chunk request would recreate work;
the production bridge still needs a bounded component store, single-flight
reconstruction, scientific identity matching and lifecycle cancellation.

No full-generation speedup, 200-250 complete visible fresh chunks/s, rendered
sustained flight, frame-tail, retained-heap or save-OOM acceptance is claimed.
Local assembly/kernel timings exclude scientific planning, FULL, network,
renderer and world lifecycle; they cannot be converted into that target.
The final harness still observes legacy cold-halo latency **8,765.532ms**.
The separate native warm-halo sample (16.8032ms) excludes that preparation:
their ratio is not a valid scientific-planning or full-generation speedup.

The independently read internal product SHA256 is
`551c980d2ad856fa3c63fc1dca21feb29cc748cd1e7078dadd021de80a0c5078`,
matching the final native launch marker. Both archive product classes are
present, with no QA/test companion payload. The internal JAR retains `.10`
metadata and must not be confused with or deployed over the immutable installed
playtest.10. No newly rendered client acceptance is claimed.

Shared/wet manifest persistence (including forcing, evolution, physical exterior
producers/receivers and stage activation), natural whole-history closure,
overlapping component merge, wet native quantization, FEATURES/FULL and actual
world save/reopen/player edits remain required. M0-M7 remain partial. No
installed JAR, player save, launcher/JVM option, heap/thread pool, remote ref,
commit or push changed in this increment.

Related: [migration register](CAUSAL_MIGRATION_LEDGER_2026-10-15.md),
[origin-only persistence](CAUSAL_DRY_NATIVE_IDENTITY_2026-10-16.md),
[shared physical manifest](SHARED_ROCK_PHYSICAL_MANIFEST_2026-10-17.md).
