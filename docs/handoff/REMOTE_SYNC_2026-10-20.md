# Causal migration source checkpoint: 2026-10-20

Branch: `codex/complete-causal-migration`.
Base: `8cf47656ee3d4860bdf0195c42f805ad8063b479`.
This checkpoint contains the current migration source, tests, implementation
ledger and compact validation evidence. It is an unfinished development branch,
not a completed migration or a replacement installed game package.

To continue in an existing local clone with a clean working tree:

```sh
git fetch origin
git switch --track origin/codex/complete-causal-migration
```

If that local branch already exists, switch to it and fast-forward:

```sh
git switch codex/complete-causal-migration
git pull --ff-only
```

Use this repository's root `src/` and Gradle build. The October 19 checkpoint
already exported the former `build/v4-fixes` development tree to this root.
Do not substitute an older outer checkout or the historical October 6 proposal
class mappings.

Read [the October 20 implementation record](../implementation/CAUSAL_PRIMAL_MIGRATION_2026-10-20.md)
and [the migration ledger](../implementation/CAUSAL_MIGRATION_LEDGER_2026-10-15.md)
before continuing. Current connected path:

```text
FORMAT3 saved inputs / exclusive world lease
  -> actual geological source and porous incision packets
  -> original-primal fixed-clock natural dependency history
  -> exact per-origin source transport
  -> source-owned stock-roof spatial sediment queries
```

The separate mixed-cell native representation still consumes the existing
selected laboratory program. It is not yet connected to the new natural spatial
program. Its actual Minecraft section mapper has not been engine-compiled or
runtime-validated. Production fill still uses the old V4 heightfield bridge.

Twelve focused real-source pure-Java test mains passed with an unchanged
899-path source/config SHA-256 inventory. See the committed
[evidence summary](../implementation/evidence/CAUSAL-PRIMAL-20261020/summary.json).
This is not the historical complete verification matrix, engine or client
acceptance. To reproduce with Java25:

```sh
python3 tools/verify-causal-migration.py --java-home /path/to/jdk25 --run-id local-review
```

Formal engine build in the cloud stopped while downloading
`net.neoforged:neoform-runtime:2.0.27` from `maven.neoforged.net` (HTTP403).
On a local machine with the required repositories reachable, use the repository
Gradle wrapper and Java25 to run the formal build and registered verifiers.
The existing wrapper shell script has CRLF line endings; on Unix a direct
`java -classpath gradle/wrapper/gradle-wrapper.jar org.gradle.wrapper.GradleWrapperMain ...`
invocation avoids editing the wrapper for this checkpoint.

Remaining implementation includes final-stock-roof natural hydraulic closure,
exterior inflow/receiver/leakage, cut-rock/occupancy reconciliation, world-wide
durable source quotas/debits, the new natural spatial-to-native connection,
required grain/alpine processes, full-height rock sourcing, explicit world
codec/dispatch, actual section installation and biome ownership, constrained
features, light/FULL, game save/reopen, client visibility and controlled total
performance. M0–M7 remain PARTIAL; 200–250 complete visible fresh chunks/s is not
achieved or measured. Network access is not the only remaining blocker.

No player world, installed JAR, launcher setting, scientific safety gate or
default generation identity was changed. Toolchains, Gradle caches, temporary
classes/worlds, patch scratch and raw environment logs are excluded from this
source checkpoint. The other agent's promised report has not yet been received.
