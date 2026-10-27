# Headless Native Render Allocation Diagnostic

Branch: `codex/v5-s1-minimal-scene-20261024`.
HEAD: `8cf47656ee3d4860bdf0195c42f805ad8063b479`.
Unchanged product: `geolab-0.3.8-playtest.13.jar`, SHA-256
`8833450c3955ac63ded3b1deda19bac9804d6e3a02ab9e4e5f831d46064aac56`.

## Method

The separate client-hooks QA JAR registers its own client datagen event.
The launch explicitly selects both `geolab` and `geolab_client_hooks_qa`.
The Gradle task requires the new success marker in addition to the existing
client class/storage markers and current product hash. Product sources,
version, terrain identity and runtime behavior are unchanged.

The fixture constructs real pinned `SectionRenderDispatcher.RenderSection`
values inside native full-height and scientific window storage. It bypasses
the dispatcher's GPU-allocating constructor using the existing allocated-fields
fixture approach: only its reset path's lock and empty GPU-buffer map are set.
Native `RenderSection` constructors, coordinate resets and mesh-close calls
execute. No dispatcher workers, compile tasks, GPU allocations, `ViewArea`,
Minecraft singleton, game world or game window are constructed.

A CPU-only `SectionMesh` verifies that overlapping native sections retain their
mesh, an incoming horizontal slab closes/reuses the departing section, vertical
overlap preserves its mesh, a teleport closes the departing meshes once, and
final reset does not close those old meshes again. This is not a GPU-resource
release test, nor a test of the actual asynchronous mesh compilation lifecycle.

`com.sun.management.ThreadMXBean.getCurrentThreadAllocatedBytes()` samples the
current thread around construction and 32 successive one-section horizontal
moves. Initialization uses a small warmup. Counts include transient allocations,
not retained heap, native/direct/GPU memory, work by other threads or a heap
dominator tree. This is one diagnostic run, not a controlled timing benchmark.
The old radius-32 full-height allocation is deliberately not instantiated.

## Execution

From the inner worktree:

```powershell
$env:GRADLE_USER_HOME = (Resolve-Path '.gradle-local').Path
$env:JAVA_TOOL_OPTIONS = '-XX:ActiveProcessorCount=2 -Xmx2G -Djava.awt.headless=true'
.\gradlew.bat --no-daemon --no-configuration-cache --no-parallel --max-workers=2 '-Dorg.gradle.jvmargs=-Xmx1536m -XX:ActiveProcessorCount=2' -x downloadAssets runTallClientClassProbe
```

Observed task result: `BUILD SUCCESSFUL in 29s`, 11 actionable tasks,
5 executed and 6 up-to-date. The original 12-class and 3,853,879-assertion
render-window checks also pass with the unchanged product hash. The allocation
fixture records `assertions=20` and all four samples in `client-datagen.log`.
The log confirms `Not loading early display in headless mode`.

| Storage | Radius | Native sections created | Constructor thread bytes | 32 horizontal moves, thread bytes |
|---|---:|---:|---:|---:|
| Native full height | 8 | 147968 | 33906632 | 17826560 |
| Scientific window | 8 | 4913 | 884608 | 593408 |
| Scientific window | 16 | 35937 | 6468792 | 2231808 |
| Scientific window | 32 | 274625 | 49432632 | 8654336 |

Movement creates no additional `RenderSection` objects. Native coordinate resets
still allocate AABBs, so fixed section count does not mean allocation-free
movement. No production optimization of that behavior was made.

## Decision

Keep the bounded storage repair: this adds native CPU-object allocation and
basic mesh-reset evidence beyond the earlier inert values. Do not assign the
original approximately 8 GiB OOM to renderer metadata alone. Do not convert
these thread allocation bytes into retained-heap, FPS or sustained-flight
claims. Client chunk residency, live meshes and queues, server co-residency,
GPU memory and the original OOM retention cause remain unverified.

No windowed game, desktop control, original-world modification, player-setting
change, branch switch, commit, push or launcher installation occurred.
The finite fixture remains available; Part 1 acceptance stays 0/79 and 0/6.
