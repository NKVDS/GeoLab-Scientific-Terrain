# V5 S1 v19 variable tributary width

> [!WARNING]
> **S1 历史原型归档（2026-11-13 作废）**：S1 现已冻结，请以 **[V5 总纲](README.md)** 为准。

This conservative slice adds model identity `v5-s1-inherited-open-hollow-variable-tributary-width-history-v19`.
It keeps the v17/v18 centerlines, amplitudes, routing graph, chronology, lithology and material inputs unchanged.

Only the initial cross-channel swale support radius changes. Before incision, the model routes a frozen reference
mesh built without the side swales over the same nodes, primal/routing edges, and supported east outlet. Each node
starts with its finite-element control-volume area; area is accumulated downstream along the steepest strictly
descending route, using the solver's lexical tie-break. Any unresolved sink or area-balance failure rejects v19.
The resulting reference contributing area is mapped through a bounded logarithmic relation to a radius of 1.5-3.0
solver cells. The reference is not recomputed after incision or during the evolving history; the relation is an
uncalibrated inherited-geometry assumption, not a calibrated area-width law or dynamic discharge coupling.

The normal playable scientific-region preset selects v19 for new worlds. Existing saved v17/v18 generator and
archive identities remain accepted for exact restoration and are not migrated. S1 wide/deep/curved valley forms,
hanging tributaries, external geomorphic calibration, real-client visual inspection, sustained exploration and
performance remain unverified; this slice does not complete M03 or S13.
