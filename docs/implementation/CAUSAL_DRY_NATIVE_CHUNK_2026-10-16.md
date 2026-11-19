# Causal Dry Native Chunk / Light Evidence

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

Scope: CSG-RFC-20261015, detached P1 dry QA executor. This is not a live-world
executor or migration acceptance. Ledger: [acceptance register](CAUSAL_MIGRATION_LEDGER_2026-10-15.md).

## Ownership And Execution

`CausalDryNativeChunk` consumes the compiler-private immutable
`CausalDryProgram.RealizedChunk`. Program fingerprint, absolute chunk address,
palette and executor identity bind the result; `publicationAuthorized()==false`.
Its mutable `ProtoChunk` is fresh and caller-owned. It starts at EMPTY with
light-correct false, Y=-2048..6143, 512 native sections. No production callers.

The interval sweep resolves each source material once, classifies native
sections as singleton or mixed, and uses one native section lock for each mixed
write. Counts are maintained by native `setBlockState(..., false)`. Upper air
sections are fresh native empty storage. WG surface/floor maps derive from the
approved roof; native `initializeLightSources()` then scans actual storage.
Cancellation cannot publish partially assembled storage; scratch is local and
released after assembly. Fingerprints identify the source/executor, not later
mutations of the native chunk.

## Verification Boundaries

| Probe | Evidence | Exclusions |
| --- | --- | --- |
| Native sections | 729,500 checks; 24 source sections/two palettes; dense geological point oracle, interval identity/orientation, occupancy, binary palette NBT, cancellation | No world publication |
| Full-height assembly | 12,604,012 checks; six chunks; all 12,582,912 voxel states, independent analytical roof, endpoint/source ownership, native recount, WG map codec and sky-source heights | No ChunkHolder/FULL/save/render |
| Synchronous native light | 3,155,008 checks; 18 tall causal and 18 translated ordinary controls; SKY/BLOCK at every central 16x16x384 voxel in five phases | No native task scheduler |
| Threaded native light | 166 additional assertions; 1,966,080 differential light values, two palettes, same 18+18 chunks/five phases | Fixed ticket rank; no real ChunkMap/ChunkHolder admission |

Five phases: initial light, opaque block above the roof, removal, torch placement,
removal. Ordinary controls preserve actual block states and translate Y by
-1536. Unedited phases also use an analytical opaque-rock light oracle.

The threaded fixture uses actual `ThreadedLevelLightEngine`,
`ChunkTaskDispatcher`, `ConsecutiveExecutor`, worker threads, PRE/POST tasks,
`initializeLight`/`lightChunk` futures and `waitForPendingTasks` barriers. QA
chunks are explicitly advanced to INITIALIZE_LIGHT and attached to their native
engine to exercise `ProtoChunk.setBlockState` callbacks. Completion is checked
after native POST, with no remaining light work. It never advances LIGHT/FULL.
QA-only `ThreadedLightQueueFixtureMixin` supplies rank zero solely for a null
ChunkMap under scoped/restored `geolab.causalThreadedLightProbe`; propagation,
tasks, futures and edit physics are not replaced. This does not prove real
ticket priorities, holder dependencies or server shutdown/save ordering.

The first synchronous-probe compile failed on an ambiguous overload and an
obsolete `ChunkPos.toLong()` call. The corrected fixture uses explicit
`LightChunkGetter`, `ChunkPos.pack(x,z)` and section occupancy transitions.
The failed log is retained; it is not a product runtime failure.

## Controlled Assembly Cost

Six precompiled source chunks per batch, both palettes; four warmup pairs,
eight measured pairs, alternating reference/direct order. Reference is the
executable per-section plan/compiler/realizer path, not the installed gameplay
build. Both paths construct fresh native chunks, heightmaps and sky sources.

```text
epoch: causal-dry-native-light-fixed-20261016.log
reference_ms=[88.9149,93.7372,87.8286,90.2243,89.3037,92.245,88.5918,87.0999]
direct_ms=[55.3479,61.6783,55.1765,55.5102,56.1936,56.5548,57.7485,55.2045]
reference_thread_bytes=[101152736,101152736,101152736,101152736,101152736,101152736,101152736,101152736]
direct_thread_bytes=[3814816,3814816,3814816,3814816,3814816,3814816,3815568,3814816]
median_ms:89.1093->55.8519; elapsed_reduction=37.3220%
median_thread_bytes:101152736->3814816; reduction=96.2287%

epoch: causal-dry-native-threaded-light-20261016.log
reference_ms=[86.6308,89.6994,90.6403,89.1973,89.4063,85.8776,92.8342,86.2031]
direct_ms=[54.4425,54.8349,55.6551,55.8971,54.4813,54.6367,59.241,54.9107]
reference_thread_bytes=[101067616,101067616,101067616,101067616,101067616,101067616,101067616,101067616]
direct_thread_bytes=[3814816,3814816,3814816,3814816,3814816,3814816,3815568,3814816]
median_ms:89.3018->54.8728; elapsed_reduction=38.5535%
median_thread_bytes:101067616->3814816; reduction=96.2255%
```

Do not pool source epochs. The preceding sweep log predates source-height
initialization/current state reuse (91.7201->60.2086ms; 101067616->15221024
bytes) and is retained as historical evidence only. Allocation is measured
thread allocation, not retained heap. These costs exclude upstream scientific
compilation, light propagation, biome/features/FULL, save and client display.
No whole-generator chunks/s or OOM/frame-tail improvement follows from them.

## Runs And Artifact

- Native memory/binary storage run: exit 0, BUILD SUCCESSFUL in 2m7s.
- Native asynchronous Anvil IO run: exit 0, BUILD SUCCESSFUL in 1m22s;
  46,179,026 checks, 18 chunks/two palettes, 7,142,667 uncompressed binary
  NBT bytes. All 512 block sections, heightmap bits, light halo addresses,
  frozen snapshot isolation and reloaded native threaded-light values pass.
  Actual `IOWorker.store/loadAsync/synchronize(true)` writes are flushed,
  closed and reopened in isolated QA directories. A Y=4096 torch edit survives
  a second overwrite/flush/close/reopen while all eight neighboring slots stay
  unchanged. An unwritten region slot remains absent.
- The probe explicitly constructs a `SerializableChunkData` record and
  reconstructs a detached `ProtoChunk` from parsed disk tags. It does not call
  `SerializableChunkData.copyOf(ServerLevel, ...)` or native world `read`,
  persist scientific executor/provenance identity, promote FULL, or reopen a
  player world. Region-file roundtrip is proven; world save/reopen is not.
- Corrected synchronous combined run: exit 0, BUILD SUCCESSFUL in 1m53s.
- Threaded combined run: exit 0, BUILD SUCCESSFUL in 1m11s.
- Both include packaged native materials/light regressions. The preceding
  synchronous combined run also includes dry/wet/architecture/work-graph and
  packaged client RETURN/FIFO/storage/position checks.
- Independent product SHA256 matches both native launch markers:
  `d2be0a46da1276e290f51cf868dfcab8a5f821be9008a572340bfc4b4899086b`.
  ZIP readback finds no `com/geolab/qa/`, test classes or isolated QA mixin
  configurations. Metadata remains `.10`; this working artifact is not the
  installed immutable `.10`. Nothing was installed or published.
- Raw logs: [evidence directory](../feedback/evidence/CSG-DRY-NATIVE-20261016/).

Open gates: natural model/boundaries, porous erosion and transported provenance,
native wet integration, biome/FULL and real ticket publication, persisted
scientific identities, player edits/save/reopen, actual client render/flight.
M5 remains partial; the 200-250 complete visible fresh chunks/s target remains
unproven/unmet. Cold legacy scientific planning remains about 9-10 seconds.
