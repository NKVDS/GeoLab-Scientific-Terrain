# V5 / V4 admission split (2026-10-31)

> [!WARNING]
> **S1 历史原型归档（2026-11-13 作废）**：S1 现已冻结，请以 **[V5 总纲](README.md)** 为准。

The playable and finite-bedrock V5 S1 generators have an independent scene,
saved identity, native column writer, and fresh/reopen lifecycle. They were
incorrectly routed through `TallWorldProductionAdmission`, whose decision is
deliberately fail-closed for the unfinished V4 native publication path.

This change gives V5 S1 its own engine capability tuple and uses it only when
the selected generator is V5. V4 noise publication continues to use the
existing fail-closed admission. The runtime stem gate also selects the
capability by generator type, so a V5 save can reopen while an unadmitted V4
scientific world remains blocked.

The split only removes the false cross-version block. It does not certify
terrain calibration, long-flight performance, shaders, or the F08 production
connection; `V5S1FootSlopePostprocess.productionConnected()` remains false.

Focused verification:

```text
V5_S1_PRODUCTION_ADMISSION_OK checks=5
```

The full Gradle check still depends on the local Gradle/NeoForge dependency
availability and must be rerun before packaging a new client JAR.
