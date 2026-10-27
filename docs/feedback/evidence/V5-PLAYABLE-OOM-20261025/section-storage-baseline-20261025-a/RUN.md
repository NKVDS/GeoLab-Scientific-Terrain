# Native Section Payload Baseline

Product: `geolab-0.3.8-playtest.13.jar`, SHA-256
`8833450c3955ac63ded3b1deda19bac9804d6e3a02ab9e4e5f831d46064aac56`.
Branch `codex/v5-s1-minimal-scene-20261024`, HEAD
`8cf47656ee3d4860bdf0195c42f805ad8063b479`.

Trial `section-storage-20261025-a` passed `verifyV5S1WorldStorage` in 1m 22s.
The optional QA-only `-Pv5WorldSectionStorage=true` performs a census of nine
boundary-focused actual full chunks (4608 sections), their native copies, and
native section network-write/read populations, in both fresh and independent
JVM reopen. It compares all blocks and biomes and checks copied edits are
independent. The original QA JAR/source here predates the packed-storage repair;
it has not been replaced with the newer QA.

Both processes record 1,646,592 block-array bytes per population, including
1,599,488 equal-but-distinct bytes within individual chunks. Mixed-lithology
chunks have roughly 190-208 identical deep packed arrays; other sampled chunks
have only one or two nonzero arrays. This sample intentionally covers edges;
it does not represent the frequency distribution of an explored world.

Fresh biome payload is 36,864 bytes (36,792 equal-but-distinct), in tiny 8-byte
arrays; reopen has zero nonempty biome arrays. Biome pooling is not justified
by this measurement. Section wire lengths are 1,733,165 fresh / 1,686,297 reopen.

The fixture measures primitive array payload and identity, not container,
palette, lock, section or wrapper overhead, retained heap, client residency,
GPU use or FPS. It does not attribute the original OOM.

Execution used the same bounded command as the following repair trial's
[RUN.md](../packed-storage-20261025-a/RUN.md), with run ID above and the unchanged
`.13` product. Two visible processors, 2 GiB game heap, 1.5 GiB Gradle heap,
sequential tasks, headless mode and `-x downloadAssets` were used. Fresh/reopen,
save pressure, sender fixture and independent edit readback passed; startup
OSHI warnings and a roughly five-second fresh save remain in the raw logs.
No desktop, windowed game, original-world, settings or branch changes occurred.

See `fresh.log`, `reopen.log`, receipts, TSV files, original QA JAR/source and
`SHA256SUMS.txt` in this directory.
