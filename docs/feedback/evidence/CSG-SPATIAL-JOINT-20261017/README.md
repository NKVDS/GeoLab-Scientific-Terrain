# Spatial Joint Source Evidence

2026-10-17. [Contracts and remaining migration](../../../implementation/SPATIAL_JOINT_SOURCE_QUERIES_2026-10-17.md).
Existing offline Java25/MC26.2/NeoForge26.2.0.76 artifacts only. No client asset
downloads, game launch, JAR rebuild/deployment or player-save/launcher changes.

## Source Epochs

| Log | Terminal outcome | Meaning |
| --- | --- | --- |
| `spatial-joint-sources-first-20261017.log` | failed /23s/5 tasks | test compared independently constructed rock objects by reference, not their facts |
| `spatial-joint-sources-value-oracle-20261017.log` | exit0/21s/7 tasks | corrected actual rock identity/property/mass comparison;5,394 join checks and old joint/spatial regression |
| `spatial-joint-sources-expanded-20261017.log` | exit0/28s/9 tasks |5,405 joins,4,204 FORMAT4,5 actual joined cross-JVM checks; full residual containment and later-negative refusal |
| `spatial-joint-mixed-density-20261017.log` | failed /13s/5 tasks | three-epoch mixed-density source cannot complete upstream absolute height projection; retained blocker |
| `spatial-joint-mixed-density-finite-20261017.log` | failed /14s/5 tasks | independent one-epoch fixture reaches legitimate rational-bit refusal; test incorrectly accepted only raw-phase refusals |
| `spatial-joint-mixed-density-policy-20261017.log` | exit0/15s/5 tasks |5,479 checks; four successful mixed-density cells, explicit finite-policy refusals; three-epoch blocker retained |
| `spatial-joint-selective-source-20261017.log` | exit0/31s/9 tasks | required-only deferred phase/rock preparation;4,965 join checks plus actual source restart; smaller retained graph, not skipped scientific cases |
| `spatial-joint-sources-broad-final-20261017.log` | exit0/1m27s/48 tasks |5,009 joins plus full pure/detached compatibility matrix, BEFORE expanded height diagnostic |
| `spatial-joint-sources-diagnostic-final-20261017.log` | exit0/1m34s/48 tasks | final captured source:5,011 joins,9,463 kernel,42,137 spatial,4,204 FORMAT4,5 joined cross-JVM; FORMAT2/3/index/work/provenance/joint refusals/dry-wet/graph regressions |

Final diagnostic captures actual positive stock/thickness below absolute-Y ULP;
it is not zero stock, overflow or repaired terrain. Three-epoch history remains
rejected. Separately declared single-epoch mixed-density positive is NOT its
substitute. Four `SPATIAL_RATIONAL_BITS_EXHAUSTED` and one raw-negative refusal
are retained alongside four successful cells from five inspected footprints.

## Performance Scope

Final diagnostic source epoch: same-JAR4 warmup pairs/8 alternating measured
pairs, six heights including repetition/air/rock. Full aggregate reference vs
required-only join median3.8880 ->3.74565ms;6,581,456 ->6,227,168 allocated
current-thread bytes; work44,473 ->43,687. Actual per-cell records equal, but
execution identities differ intentionally. Small local reduction only; not
cold planning/whole-game speedup. ~6.23MB still allocated for this small load.
Prior~26.85ms/~25.88MB harder partial query is a DIFFERENT workload/source epoch;
do not treat these as an improvement from26.85ms to3.75ms. Upstream history
compilation/native/light/FULL/client/retained heap and visible chunk rate omitted.

## Joined-Source Diagnostic Epoch Identities

Captured after the final diagnostic run; these are NOT the earlier JAR's sources.
That internal JAR readback is still
`9712a2e95d3c1a4980f57542f8c133593ff341da8b67e3edcf9f7fb2d3937020`.

```text
34eb2e37eb4fbe7b27e38dcc0f37762efbbddd97408fb5f0bcef19abf0f9de6b build.gradle
48821425c8edbcf5cc56ec60b8b5ae0c56455dfaf59da46d6ff3dbaa0701007f src/main/java/com/geolab/worldgen/causal/CausalSpatialJointColumnQuery.java
41266ab50b55f16d7df88719a712d443bbe730783b859305e8ee5930c1b04afc src/main/java/com/geolab/worldgen/causal/CausalJointColumnQuery.java
881a14a6c1ff2c80734cab5e4ba866f7b56181dd6048b09c840c0fcace09a32d src/main/java/com/geolab/worldgen/causal/CausalRockComponentCompiler.java
49173177e2270ff1e9afc64e393357a488988ec8b845e8c8281e0a0c7ccca024 src/main/java/com/geolab/worldgen/natural/SparseSedimentStratigraphy.java
05bbe4f5b25d4782197163c073a4274c809e1b6f7c491112b1fe047939927fc9 src/test/java/com/geolab/worldgen/causal/CausalSpatialJointColumnQueryTest.java
585f359f050cd80bf285252ae655348c5decd02324d5a3e5f83a13cf899458f9 src/test/java/com/geolab/worldgen/causal/CausalSpatialManifestArchiveTest.java
```

Raw logs are copied and independently hash-compared to `.tmp-recon` originals;
their identities follow below. Earlier rows are distinct source epochs, not
the final code or production acceptance. No native/live-world/client test ran.

```text
64886eea8c2d10bb465c5c5e0c95abb71f9e92e22ce96ee09a2233635bc847e8 spatial-joint-sources-first-20261017.log
d8a8d45a788025957a173c82ae43ab73f9a9bee99565e3752742f86bb02116c8 spatial-joint-sources-value-oracle-20261017.log
4f46faa3ab0da85966637adc85d3accecd8998f626a318bb2709e25e820607ad spatial-joint-sources-expanded-20261017.log
b02138bb68bdcfc26bc89b15d68f08656bb97c0da894dafca7b6b770b3c121eb spatial-joint-mixed-density-20261017.log
46975e54ac00a407cb982762a697fc446a6e8c80c3f91aee28cbd06b9dd859a3 spatial-joint-mixed-density-finite-20261017.log
0479138b6e67362be14b00ec196ed7e810c2fcc6803ba8bb45b4be2fdedeba8e spatial-joint-mixed-density-policy-20261017.log
628f212842668196e946d076ccb5db1a4198778a78fe1f3e4ec69922c99ed09b spatial-joint-selective-source-20261017.log
7856fd5366083d85ba79d7167efb6e51d51296217350dab7d737fe31ea9b86ab spatial-joint-sources-broad-final-20261017.log
cc7f537fa4ad90ecd878a68e5727e846f5ed280b8d32429e57bf511d6bb9d431 spatial-joint-sources-diagnostic-final-20261017.log
```

## Open Gates

Trace/absolute-height separation without dropping mass/chronology, natural
evolving inflow/receiver/physical closure, practical certified-query cost,
grains/weathering/refinement, mixed native source allocation/quantization/
residuals, saved executable dispatch, byte-bounded production ownership and
actual ServerLevel/FULL/player-world reopen/client flight remain open.
200-250 complete interactive visible fresh chunks/s, frame tails, long-range
updates and save-OOM acceptance are not established. Overall goal stays active.
