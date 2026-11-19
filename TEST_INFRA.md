# E2E Test Infra: Minecraft Scientific Teaching Geography System Generation Module (Batch 3)

## Test Philosophy
- **Opaque-box & Requirement-driven**: All test assertions derive strictly from `ORIGINAL_REQUEST.md` (R1-R4) and `docs/design/15-CLIMATE-FIELD-GENERATION-DRAFT.md`. Tests exercise functionality through public interface contracts and observable behaviors without depending on private internal algorithms.
- **Methodology**: Systematic 4-tier testing hierarchy combining Category-Partition, Boundary Value Analysis (BVA), Pairwise Combinatorial Testing, and Real-World Workload Scenarios.
- **Independent Execution**: Test runner must be easily executable in both headless CI environments (`gradlew`) and local developer setups, producing clear pass/fail diagnostics.

## Feature Inventory & Tier Breakdown

| # | Feature | Source (Requirement) | Tier 1 (Feature) | Tier 2 (Boundary) | Tier 3 (Pairwise) | Tier 4 (Scenario) |
|---|---------|---------------------|:----------------:|:-----------------:|:-----------------:|:-----------------:|
| 1 | Pole Distance Metric Lock (90,000m) | R1 / Survey §1.1 | 5 tests | 5 tests | ✓ | ✓ |
| 2 | Equator Coordinate Locking ($Z_{\text{eq}}$) | R1 / Survey §1.1 | 5 tests | 5 tests | ✓ | ✓ |
| 3 | Base Latitude Analytic Mapping | R1 / Survey §1.1 | 5 tests | 5 tests | ✓ | ✓ |
| 4 | Rossby Wave Meander Perturbation | R1 / Survey §1.1 | 5 tests | 5 tests | ✓ | ✓ |
| 5 | Effective Latitude Formulation | R1 / Survey §1.1 | 5 tests | 5 tests | ✓ | ✓ |
| 6 | Tri-Cell Atmospheric Wind Field | R1 / Survey §1.1 | 5 tests | 5 tests | ✓ | ✓ |
| 7 | Thermal & Moisture Background Fields | R1 / Survey §1.1 | 5 tests | 5 tests | ✓ | ✓ |
| 8 | Tropospheric Lapse Rate Projection | R1 / Survey §1.1 | 5 tests | 5 tests | ✓ | ✓ |
| 9 | Removal of Tanh Compression | R1 / Survey §1.1 | 5 tests | 5 tests | ✓ | ✓ |
| 10 | Section 4 Elevation Mapping Matrix | R1 / Survey §1.1 | 5 tests | 5 tests | ✓ | ✓ |
| 11 | Rock Mass Weakness Decoupling | R1 / Survey §1.1 | 5 tests | 5 tests | ✓ | ✓ |
| 12 | Weathering & C1 Bounds Upgrade | R1 / Survey §1.1 | 5 tests | 5 tests | ✓ | ✓ |
| 13 | Snow History Climate Wiring | R1 / Survey §1.1 | 5 tests | 5 tests | ✓ | ✓ |
| 14 | Region Skeleton Height Alignment | R1 / Survey §1.1 | 5 tests | 5 tests | ✓ | ✓ |
| 15 | Material-Aware Runoff Incision | R1 / Survey §1.1 | 5 tests | 5 tests | ✓ | ✓ |
| 16 | PHI = 35° Rock Avalanche Trigger | R1 / Survey §1.1 | 5 tests | 5 tests | ✓ | ✓ |
| 17 | 4-Page Wizard Structure | R2 / Survey §1.3 | 5 tests | 5 tests | ✓ | ✓ |
| 18 | Preset Editor Event Binding | R2 / Survey §1.3 | 5 tests | 5 tests | ✓ | ✓ |
| 19 | C1 Scientific Consistency Pruning | R2 / Survey §1.3 | 5 tests | 5 tests | ✓ | ✓ |
| 20 | Opening Choreography Animation (1.35s) | R2 / Survey §1.3 | 5 tests | 5 tests | ✓ | ✓ |
| 21 | 4-Act Camera Morph Animation (0.42s) | R2 / Survey §1.3 | 5 tests | 5 tests | ✓ | ✓ |
| 22 | Damped Physics Hover & Ghost Preview (0.28s) | R2 / Survey §1.3 | 5 tests | 5 tests | ✓ | ✓ |
| 23 | Dual-Layer Text Copy System | R2 / Survey §1.3 | 5 tests | 5 tests | ✓ | ✓ |
| 24 | Decision State Persistence in NBT | R3 / Survey §1.3 | 5 tests | 5 tests | ✓ | ✓ |
| 25 | UI-to-Pipeline Parameter Wiring | R3 / Survey §1.3 | 5 tests | 5 tests | ✓ | ✓ |
| 26 | C1 Enforcement Gate on World Creation | R3 / Survey §1.3 | 5 tests | 5 tests | ✓ | ✓ |
| 27 | Server Login Positioning Broadcast | R4 / Survey §1.4 | 5 tests | 5 tests | ✓ | ✓ |
| 28 | 40-Second Frosted Glass HUD Banner | R4 / Survey §1.4 | 5 tests | 5 tests | ✓ | ✓ |
| 29 | Coordinate & Elevation Display Rules | R4 / Survey §1.4 | 5 tests | 5 tests | ✓ | ✓ |
| 30 | Review Command & Keybind | R4 / Survey §1.4 | 5 tests | 5 tests | ✓ | ✓ |
| 31 | Future Earth Extensibility Provider | R4 / Survey §1.4 | 5 tests | 5 tests | ✓ | ✓ |

## Test Architecture
- **Test Package**: `src/test/java/com/geolab/worldgen/v5/e2e/`
- **Main Runner**: `com.geolab.worldgen.v5.e2e.E2ETestSuiteRunner`
- **Command Invocation**:
  ```powershell
  .\gradlew.bat --no-daemon verifyE2ETestSuite
  ```
  Or directly executing the runner via JavaExec.
- **Pass/Fail Semantics**:
  - Exit code `0`: All tests passed cleanly.
  - Non-zero exit code: One or more assertions failed; failure log prints exact violated contract, expected vs actual values, and feature citation.
- **Test Structure Layout**:
  - `runner/`: Runner entrypoint, runner options, failure accumulator, JSON/text test reporter.
  - `tier1/`: Feature isolation tests verifying primary nominal execution.
  - `tier2/`: Boundary condition, extreme value, clamp, and error injection tests.
  - `tier3/`: Pairwise combinatorial interaction matrix tests.
  - `tier4/`: Comprehensive end-to-end scientific world scenarios.

## Real-World Application Scenarios (Tier 4)
| # | Scenario | Features Exercised | Target Physical Geography |
|---|----------|--------------------|---------------------------|
| S1 | Tropical Alpine (Mount Kilimanjaro analogue) | F1-F8, F10, F13, F17, F24, F27-F29 | Low latitude ($3^\circ\text{S}$), Hadley ascending arm, high insolation, snow line $>4500\text{m}$, thermal zone A |
| S2 | Subtropical Arid Escarpment (Atacama/Andes rain shadow) | F1-F8, F15, F16, F19, F24, F28 | Hadley descending arm ($23.5^\circ\text{S}$), arid B, moisture Im-D/E, steep Culmann cliff $>35^\circ$ |
| S3 | Oceanic Temperate Fjord Range (Norwegian / Patagonian Andes) | F1-F8, F9, F13, F15, F17, F27 | Ferrel cell westerlies ($50^\circ\text{N}$), oceanic Do, hyper-humid Im-A, low snow line ($1600\text{m}$) |
| S4 | Continental Temperate Massive (Alps / Tianshan analogue) | F1-F8, F10-F14, F18, F24, F30 | Ferrel cell ($44^\circ\text{N}$), continental Dc, seasonal snow $f$, deep incision canyon |
| S5 | Subarctic High-Cold Plateau (Yukon / Siberian Verkhoyansk) | F1-F8, F10, F12, F13, F28, F29 | Subarctic E ($65^\circ\text{N}$), extreme winter cold, high weathering, permafrost/talus transition |
| S6 | Polar High Plateau (Antarctic Queen Maud Land analogue) | F1-F8, F10, F13, F27-F29 | Polar High ($80^\circ\text{S}$), easterlies, permanent ice/snow ETH, baseline elevation $400\text{--}2600\text{m}$ |
| S7 | Equatorial Deep Valley Gorge | F1-F8, F15, F16, F24, F26 | Equatorial trough ($0^\circ$), extreme incision, material erodibility variations |
| S8 | Mediterranean Winter-Rain Range | F1-F8, F10, F19, F24, F29 | Subtropical transition ($36^\circ\text{N}$), winter wet ($w$), C1 consistency constraint satisfaction |
| S9 | High Mountain Escarpment Avalanche Zone | F1-F8, F11, F15, F16, F26 | Fault-block skeleton, slope $>35^\circ$, rock cohesion threshold failure |
| S10 | Full Lifecycle Persistence & Banner Re-login | F1, F2, F24, F25, F27-F30 | Save creation, NBT write, disk reload, coordinate broadcast, 40s banner timer |
| S11 | Dynamic Banner Polar Travel & Boundary Clamp | F1-F5, F27-F30 | Travel from Equator $0^\circ$ to past Pole $92^\circ\text{N}$, clamp check $\pm 90^\circ$ |
| S12 | UI Draft Selection to World Generation E2E | F17, F19, F24, F25, F26 | Wizard P1 $\to$ P4 flow, C1 mutual exclusion, commit to chunk generator |
| S13 | Multi-Scale Relief Poisson Field Continuity | F9, F10, F14 | 8192 container, relief continuity across $6000\text{m}$ to $90\text{m}$ harmonics |
| S14 | Tropospheric Lapse Rate & Seasonal Snow Line | F7, F8, F13 | Thermal lapse $\Gamma = 0.0065^\circ\text{C/m}$, true elevation $H = Y+1024$, snow line migration |
| S15 | In-Game Review System & Keybind HUD Recall | F28, F30, F31 | Multiple banner invocations, keybind repeat, HUD state transitions |
| S16 | Vanilla World Isolation Gate | F27, F28 | Plain vanilla overworld player login, zero banner invocation confirmation |

## Coverage Thresholds
- **Tier 1 (Feature Coverage)**: 31 features × 5 tests = **155 test cases minimum**.
- **Tier 2 (Boundary & Corner Cases)**: 31 features × 5 tests = **155 test cases minimum**.
- **Tier 3 (Cross-Feature Combinations)**: Pairwise matrix across 5 parameter dimensions = **35 test cases minimum**.
- **Tier 4 (Real-World Scenarios)**: 16 realistic end-to-end geographical configurations = **16 test cases minimum**.
- **Total Minimum Test Cases**: **361 test cases**.
