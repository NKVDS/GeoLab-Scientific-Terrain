# Client Light Queue Capacity Telemetry (2026-10-07)

> [!NOTE]
> **历史审查归档（2026-11-13 标注）**：本文为 V4/CSG 时期的记录，仅供回溯参考。现行权威入口见 **[V5 总纲](../v5/README.md)**。

## Scope

Source-only follow-up to the existing scientific-world 2 ms / 128-action FIFO drain.
No frozen `.8` artifact, version, Gradle output, game process, deployment, or watchdog
heartbeat was changed. These observations do not establish a frame-rate pass or fix.

## Product Metrics

The existing five-second frame-report cadence now emits:

- `GEOLAB_CLIENT_LIGHT_DRAIN`: successful native enqueue `inputs`, attempted,
  completed, failures, time/cap stops, current observed queue depth, depth peak,
  current and maximum continuous observed nonempty duration.
- `GEOLAB_CLIENT_LIGHT_TIME`: separate native-action and nonempty-drain wall-clock
  totals, sample count, retained/overwritten counts, p50/p95/p99, whole-window max,
  and strict `>2`, `>50`, `>100` ms counts. Throwing actions/drains are included.

Input count comes from a scientific-identity-and-bounds-gated RETURN injection into
the real `ClientLevel.queueLightUpdate(Runnable)` method. It counts only completed
native enqueues, leaves the original Runnable in the original deque, and does not
allocate a wrapper. Native failed/null enqueues retain their native failure behavior.
Poll ordering, at-least-one-action progress, time equality admission boundary,
action cap, throwable identity, and retained FIFO tail are unchanged.

Each event performs O(1) primitive updates. Two fixed 4096-long rings retain timing
samples; snapshots copy and sort at report cadence only. Their percentile scope is
the latest retained samples, while totals, thresholds, and maximum cover the whole
report window. Storage does not grow with backlog, input count, or world lifetime.
There is no shadow map, task reference retention, task-queue traversal, or background
live-queue access. Native deque depth is O(1): `javap` on the actual patched 26.2 jar
confirmed `Queues.newArrayDeque()` initialization and `Deque.add` in enqueue.

World transitions call `reset()` to discard counters, rings, queue observations and
nonempty baseline. Ordinary worlds do not enter the enqueue or budget hooks.
Window snapshots preserve an ongoing nonempty baseline, so a continuously nonempty
queue across reports has a continuous duration rather than resetting to five seconds.

## Age Is Not Oldest-Task Age

No exact oldest-action residence age is reported. Native Runnable entries contain
no enqueue timestamp; obtaining exact residence times would require per-entry
storage/allocation or replacing the queue/actions. Instead,
`backlog_nonempty_ms` / `backlog_nonempty_max_ms` measure continuous observed queue
nonemptiness. The log explicitly marks `oldest_action_age_sampled=false` and gives
`no_per_action_timestamps` as the reason. Nonempty intervals end when the final
entry is polled, even if its execution is long. Reentrant appends after an empty
poll begin a new interval. These are enqueue/poll observation timestamps, not exact
times of native mutations; a queue that stays nonempty may turn over all its tasks.

## Capacity Interpretation

Compare five-second `inputs / window_seconds` with `completed / window_seconds`,
queue peak/current depth and consecutive nonempty duration. A single window cannot
establish convergence. Check multiple comparable active, unpaused windows after
loading stabilizes. Growing depth alongside inputs exceeding completions indicates
insufficient drain throughput; heavy action tails explain cooperative overshoot,
but the subsequent native light-engine work is not budgeted by this drain.

Controlled fake-clock simulation at a scheduled 60 drains/s and 110 arrivals/s:

- Constant action costs below 2 ms can drain an empty-start queue in this workload.
- At 2 ms/action or above, only one action/frame runs when backlog remains; after
  120 seconds the retained backlog is 6000, or 7000 with 1000 initial entries.
- At 200 arrivals/s and 1.1 ms/action, two actions/frame leave 9600 after 120 seconds.
- A 20 ms native action alone exceeds a 60 FPS frame interval, despite no action
  loss. The drain cannot preempt a started action.

This simulation excludes instrumentation/runtime overhead, real lighting, render
and server costs; it is not a live performance acceptance test.

## Verification

Independent JDK 25 compilation into `build/light-queue-capacity-standalone` passed.
`ScientificClientLightQueueDrainTest` passed 1155 checks across policy, telemetry
and capacity, including negative/zero monotonic timestamps, report-window continuity,
strict threshold equality, empty queue, reentrant/self-appends, exceptions/errors,
throwing durations, whole-window maxima and latest-4096-ring overwrite behavior,
and 13 controlled-arrival capacity simulations (final process exit 0).

Real dependency type-check passed (exit 0) into the separate
`build/light-queue-capacity-typed` directory using the existing light-drain javac
argument file with an overridden output path and the updated frame telemetry source.
No Gradle task was run or existing compiled-product output overwritten.

`ScientificClientLightDrainRuntimeProbe` now includes real transformed enqueue
identity/bounds gates, exact successful-input and peak-depth checks, no-wrapper
identity checks, failed-null-enqueue behavior, and transformed execution metrics.
Those transformed runtime assertions are added but NOT run in this child task:
the required isolated client datagen/game launch is reserved for parent validation.
Compilation and `javap` checks are not proof of injection application or live FPS.
