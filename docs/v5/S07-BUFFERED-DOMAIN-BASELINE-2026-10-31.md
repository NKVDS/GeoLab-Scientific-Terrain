# S07 Buffered-Domain Baseline Rejection

> [!WARNING]
> **S1 历史原型归档（2026-11-13 作废）**：S1 现已冻结，请以 **[V5 总纲](README.md)** 为准。

Status: fixed v29 experiment stopped before candidate construction. Not a ridge feasibility result, new preset, or playable delivery. Installed product remains `.39` / v26. Full acceptance remains 0/79 and 0/6.

## Fixed Scenario

- seed 73, 33 x 33 nodes at 16 m spacing, 512 m square; base Y=1000, rainfall 0.8 m/year, duration 1000 years, east outlet `32:16`.
- Existing 2113-node, 6500-edge and work limits unchanged. This is a new domain: inherited host relief, tributaries and main profile rescale with the request. It is not the original 256 m scene padded with empty space.
- The prescribed additive ridge has support x=48..256 m, z=320..448 m, peaks `7:24` / `11:24`, saddle `9:24`, 48 m mother ridge and 32 m peak lobes. A filled control adds 32 m at the saddle.
- Fixed gates require complete initial and historical drainage, zero retained runoff at all epoch endpoints, actual incident-triangle topology, meaningful continuous/mapped effect and unchanged physical inputs. No changed outlets, budgets or post-run tuning.

## Observed Failure

The freshly compiled `verifyV5S1BufferedRidgeSaddle` exits 1 at **v26 baseline initial drainage**, before either ridge candidate is constructed or evolved. Baseline comparison localizes the first failing generation to v22:

| Initial model | 33 x 33 drainage | `29:16` surface m | `30:16` surface m |
| --- | --- | --- | --- |
| v17, v19, v20 | Complete | Not used for this comparison | Not used |
| v21 | Complete | 1001.4816695885552 | 1000.849126104457 |
| v22, v23, v24, v26 | Unresolved sink `29:16` | 1000.7973618934705 | 1000.849126104457 |

Every actual face/routing neighbor of `29:16` is higher in v22. The profile subtracts about 0.684307695 m there but nothing at the next east node; the host's original eastward drop is only about 0.632543484 m. A bounded height subtraction alone therefore does not guarantee an open descending longitudinal profile. This is a deterministic inherited-geometry defect, not evidence that the new ridge failed, nor a measured client crash.

## Decision

Preserve v29 and all old model outputs. Reject v29 from serialized dispatch and preset admission; do not build or deploy it. Fix the profile's construction constraint under a **new identity**, using the actual uncut host graph's descending margin before applying the requested initial relief. No terminal fill, extra outlet, removed rainfall, hidden storage or weakened historical drainage gate is permitted. The existing v22 default-scene tests do not prove support for this expanded domain.
