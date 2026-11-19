# V5 build verification (2026-10-31)

> [!WARNING]
> **S1 历史原型归档（2026-11-13 作废）**：S1 现已冻结，请以 **[V5 总纲](README.md)** 为准。

Branch: `codex/v5-generation-chain-20261027`.

## Results

- Offline Gradle 9.2.1 verification succeeded with the populated `.gradle-local-5` cache:
  `compileJava compileTestJava verifyV5S1Scene verifyV5S1FiniteBedrockLayer verifyV5S1FootSlopePostprocess`.
- A forced recompilation (`--rerun-tasks`) also succeeded for `compileJava compileTestJava
  verifyV5S1PlayableContinuation`; the continuation guard reported `checks=622779`.
- `V5_S1_SCENE_OK checks=68598` and `V5_S1_FINITE_BEDROCK_LAYER_OK checks=556` passed.
- The F08 diagnostic guard remains explicit: `V5_S1_FOOT_SLOPE_POSTPROCESS_OK checks=12 production_connected=false`.
- `V5S1PlayableChunkGenerator` now keeps a thread-local 16x16 column working set for the
  current chunk and scene. It does not change continuation samples or v17/v18 identities;
  no client benchmark has been claimed for this optimization.
- `git diff --check` passes for the checked-out source changes.
- The built `build/libs/geolab-0.3.8-playtest.32.jar` and the fixed PCL2 instance copy have the same SHA-256:
  `FDDB1047DF1A23CE455A9E4FF95E8221FEA91CAB00D5BCC64E3CA70DFA2819D5`.
- The JAR contains `ScientificSodiumPackedStorageMixin`, `V5S1PlayableChunkGenerator$ColumnCache`,
  and the client mixin registration. The instance has exactly one active GeoLab JAR; Sodium and Iris were preserved.
- The fixed PCL2 instance was redeployed from the verified build and the previous GeoLab JAR was retained under `playtest-backups/deploy-20261031-160858/original-geolab-jars`.
- The prior online attempt did time out resolving `neoform-runtime:2.0.27`; this was bypassed by the already-populated offline cache. It is retained here as an environment note, not as the final build result.

## Runtime boundary

No Minecraft window was started and no desktop was controlled. The Sodium probe is a headless class-transform/storage check; it does not prove GPU rendering, a real client world, long-flight memory behavior, or OOM resolution. The `.32` package is ready for a user-created fresh test world only; existing saves remain untouched.
