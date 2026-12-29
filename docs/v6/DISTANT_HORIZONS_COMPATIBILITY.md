# Distant Horizons Compatibility

## Verified Artifact

Inspected on 2026-12-13 using `javap -p -c` and an isolated Java 25 API probe.

- Artifact `DistantHorizons-3.4.0-26.2-fabric-neoforge.jar`
- SHA-256 `91245a669b1634367b05af68fad10bcf276d5d234744a50073f51f00d6842a6f`
- Reported mod version `3.4.0` and API version `7.3.0`

`FullDataPointUtil.encode` masks both segment height and relative bottom Y to
12 bits. The executable probe encodes bottom Y 5000 and reads back 904. V6's
8192-block world therefore exceeds this artifact's exact LOD representation.
This finding concerns this pinned artifact. It does not establish the behavior
of future DH versions.

## Temporary Protection

`V6DistantHorizonsGuard` uses the public `IDhApiWorldProxy` through reflection.
In a local integrated-server GeoLab scientific tall world, the client requests `setReadOnly(true)`.
This flag affects all DH dimensions in the current world. Existing LOD rendering
stays enabled. No DH configuration file or persistent configuration value changes.

The verified artifact checks this flag before queuing new world-generation work
in `WorldGenerationQueue.tryQueueNewWorldGenRequestsAsync`, and before native
chunk updates in `SharedApi.applyChunkUpdate`. `SharedApi.setDhWorld(null)` resets
the flag when the DH world unloads.

The guard preserves a preexisting true flag. Otherwise it restores false when
leaving its scope, provided the captured DH level identity still matches. It
avoids restoring into a different newly loaded world. Dedicated servers never
load the client entrypoint. Ordinary worlds and absent DH installations cause no
API write. Only the pinned mod/API version is automatically guarded.

## Remaining Limits

- Activation is attempted when the V6 server level loads, on client level events,
  and on client ticks. Server events schedule the public DH API call on the client
  thread. There can be an early-startup interval before DH is ready.
- The public flag does not cancel already-running generation or import tasks.
- Remote multiplayer does not yet receive a verified V6 world identity, so this
  protection is currently limited to integrated servers with the admitted GeoLab 8192 overworld.
- This temporary guard prevents new incompatible LOD work. It does not provide
  an 8192-height LOD renderer or validate existing DH data.

## Verification

`V6DistantHorizonsGuardTest` covers ordinary worlds, delayed readiness, repeated
ticks, exit restoration, preexisting read-only state, world replacement, reentry,
missing DH, and one-time error reporting. With the pinned DH JAR on the test
classpath, the `installed-api` argument also verifies the real public signatures,
reflection calls and restoration using a fake world proxy, plus the real 12-bit
encoding behavior. That isolated probe is separate from an actual game run.

The frozen `0.4.0-v6.1` JAR was also tested with this exact DH artifact in an
isolated graphical client. The world-local guard reported active during a
180-second, 3848-metre flight at a 4-GiB heap and effective view/simulation
distances of 8. That run completed without OOM. It did not establish correct
8192-height LOD rendering. Its frame timings may include native window
minimization throttling, so they are not an unthrottled benchmark. Same-process
exit restoration remains covered by the API/unit tests, not this client run.

The public API reference is available at the
[DH API documentation](https://distant-horizons-team.gitlab.io/distant-horizons/com/seibel/distanthorizons/api/interfaces/world/IDhApiWorldProxy.html).
Its current hosted version can differ from the inspected artifact.
