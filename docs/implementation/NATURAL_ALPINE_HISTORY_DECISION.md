# Natural Alpine History: Process-Generated Horns and Aretes

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

Date: 2026-10-04. Status: implementation decision and acceptance specification, not executed physics or game acceptance.

## 1. Decision

Implement a coupled alpine-history path on the new globally addressed **orthogonal square control volumes** agreed in `NATURAL_PARENT_SOURCE_DECISION.md`. Each global centre key `(i,j)` owns area `h^2` and has four cardinal faces of width and centre distance `h`. Do not mix this production topology with the existing legacy CORNER/CENTRE barycentric/cotangent fixtures. Upgrade glacier transport to a complete two-horizontal-dimensional shallow-ice flux, add seasonal, water-limited frost damage, detach only mechanically unstable joint-bounded rock, and route that actual rock as conservative rockfall. Headwall retreat is the resulting bedrock geometry change. Horns and aretes are observations of the surviving final rock, never requested erosion shapes.

This is a bounded, reduced scientific model, not a full-Stokes glacier, fracture-mechanics research code, or universal landform predictor. It can generate a pointed residual peak between at least three retreating cirque headwalls, or a narrow residual crest between opposing headwalls, without prescribing either feature. It may instead generate no such feature. Report that outcome; do not sharpen a summit, cut a crown, lower steep slopes to a chosen angle, or retune the history using detector output.

Use two release levels:

1. **Executed alpine process:** resolved geometry, applicability, material/water/energy accounting, and process tests pass. The feature detector can still return ABSENT or UNKNOWN.
2. **Process-attributed horn/arete:** the final realized geometry passes the independent detector, the initial surface did not already contain that feature, and spatially bound removal histories and controls support the formation claim.

The descriptive multi-side origin is supported by [USGS glacier geology](https://www.usgs.gov/geology-and-ecology-of-national-parks/geology-glacier-national-park). That source is not a quantitative erosion law.

## 2. Existing Code and Narrow Boundaries

The inspected sources are under `src/main/java/com/geolab/worldgen/`:

| Existing boundary | Reuse or change |
| --- | --- |
| New global parent mesh/stage/source contracts in `NATURAL_PARENT_SOURCE_DECISION.md` | Use its independent square-CV centre keys, fixed areas/cardinal faces, account/dependency/observation separation and recipe-fixed stage clock. Never derive nodes from a requested slot. |
| `natural/NaturalSparseParentPlan.java`, legacy `NodeKey`, `build` | Keep existing CORNER/CENTRE finite fixtures and validation intact; do not reuse their nominal cotangent widths as production glacier faces. |
| `natural/SparseGlacialHistory.java` | Keep finite ice/rock stocks, explicit applicability and source evidence, atomic trials, transfer receipts, and bounded epochs. Replace independent directional flux cubing by the vector operator below. |
| `natural/SparseLandscapeEvolution.java` | Reuse subsequent ice-free sediment/water evolution. Do not implement another runoff or stream solver here. |
| `natural/SparseProcessChronology.java` | Reuse exact mesh/source binding, COMPLETE-only receipts, inherited spatial stocks, finite source ports, and versioned chronology. Coordinate extensions with the checkpoint owner. |
| `natural/SparseHistoryReconstruction.java`, `SparseNativeRealization.java` | Preserve the executed history through reconstruction and final realization; attach detector evidence to that actual final surface fingerprint. |
| `metre/MetrePeakRidgeObservation.java` | Some radial-drop/crest-width observations are reusable. Remove the requirement to receive `MetrePeakCrown.Proposal` or cirque-cut labels for this natural path. |

Add only the following responsibilities; names are proposed, not current APIs:

- Production mesh owner supplies `GlobalNaturalMesh`: square-CV centres/cardinal face geometry and canonical observation triangles. Alpine adds a narrow `SquareGlacierStencil` for complete face/cell gradients and their global dependencies; do not add another mesh or modify legacy hillslope geometry merely to share a glacier stencil.
- `SparseFrostHeadwallProcess`: thermal columns, finite connected crack-water/ice, material damage, exposed joint-block candidates, mechanical detachment, and representable bedrock cuts.
- `SparseRockfallTransport`: bounded packet flight/contact/deposition with exact solids ownership and unresolved in-transit state.
- `SparseAlpineHistory`: orders accepted substeps and mints a checkpoint through the existing chronology authority. It does not accept generic material credits or caller-fabricated COMPLETE receipts.
- `NaturalAlpineObservation`: discovers final peaks/crests, evaluates morphology and process attribution separately, and returns PRESENT, ABSENT, or UNKNOWN with support and resolution reasons.

Checkpoint and spatial meltwater work is concurrently owned outside this document. The inspected new chronology already has node liquid water, glacier ice, ice-carried debris, and remaining erodible rock; landscape continuation has an explicit stored-water release policy. These are integration contracts, not a claim that the proposed frost state or these changing signatures already compile together.

## 3. Geometry: Make One Discretization Explicit

### 3.1 Legacy mesh is not the production square CV

For square spacing `h [m]`, the current builder makes four corner-corner-centre triangles of projected area `h^2/4`. Each vertex receives `h^2/12` per incident triangle. Thus storage uses barycentric lumped areas. It emits centre-corner edges with `distance = width = h/sqrt(2)` and no corner-corner square-side edges; those values encode cotangent stiffness weights.

Barycentric mass lumping combined with cotangent stiffness is a legitimate finite-element choice. It is not automatically a conservation defect. However, those algebraic weights are not literal barycentric median-dual face lengths/normals, and they are not the new square-CV faces. Keep this as compatibility geometry, with its existing tests and explicit network limitations. Do not retrofit it into the production path by relabeling widths.

### 3.2 Chosen production geometry and full gradient

Use the agreed production lattice and derive ice dependencies from it:

- Global cell `(i,j)` is centred at `((i+.5)h,(j+.5)h)`, area `A_i=h^2`, with four cardinal neighbour centres. Every face has actual width `ell_f=h`, distance `h`, and normal `(+-1,0)` or `(0,+-1)`.
- Signed integer keys/floor division, sorted endpoint face IDs and orientation are canonical at negative coordinates and region corners. A requested observation rectangle never changes area, neighbours, stencil, sources, or clock.
- Each face is evaluated once at its named global time/substage. Sender and receiver use the same signed executed receipt. Sum all donor-face demands before applying its common stock limiter.
- Keep complete account domain B separate from the dependency closure D and the observation O. A face crossing B imports/exports the **executed contemporary** neighbour transfer; it is not an arbitrary fixed datum or a new finite source. Declared physical source reservoirs remain finite and separately owned.
- Resolve the entire gradient and donor-limiter space-time stencil through the global parent evaluator. Unknown exterior history or a missing stencil value makes dependent ice outputs UNKNOWN, not NO_FLUX. An observation halo is not a physical ice divide.

For an x-normal face between cells `(i,j)` and `(i+1,j)`, one initial second-order, affine-exact face reconstruction is:

```text
g_x = (s_(i+1,j)-s_(i,j))/h
g_z = (s_(i,j+1)+s_(i+1,j+1)-s_(i,j-1)-s_(i+1,j-1))/(4*h)
```

The z-normal reconstruction is the coordinate-swapped expression. Here `s [m]` and `g_f=grad(s)` is a complete dimensionless vector. Use a documented positive thickness interpolation, initially `H_f=(H_left+H_right)/2`, and supported symmetric material interpolation. Evaluate `F_f=h*q_f dot n_f`; it is a square-face quadrature approximation, not an exact integral of an arbitrary field. A dry donor cannot supply fictitious ice merely because `H_f>0`. A documented margin/flux limiter and consistency/convergence tests are required; Jarosch's published conservative methods are a reference, not proof that this candidate stencil already passes those tests.

Compute cell-local complete gradients from centred cardinal differences, or a separately specified affine-exact quadrature reconstruction, for erosion and applicability. Do not use a maximum face component as speed. Observation triangles join these same centre nodes using the globally fixed diagonal agreed by the parent mesh. Their full-lattice triangle/3 allocation sums to `h^2` per node. They reconstruct/observe the nodal bed, but do not change glacier flux into a triangle-median-dual calculation. Keep observed/complementary subaccounts and final metre-column allocation consistent with that parent contract.

A future FEM, median-dual or one-dimensional flow-tube mode needs a separately versioned complete discretization and tests; it is not mixed into this production mesh.

## 4. Vector Glacier Operator

### 4.1 Inputs and units

Use SI seconds internally; convert an epoch's years once using the shared `SECONDS_PER_YEAR` constant. Required spatial input includes actual initial bedrock and sediment, glacier ice, finite removable bedrock, precipitation/temperature history, grounded/isothermal applicability, lithology-specific coefficients, and explicit exterior evidence. Existing broad terrain is not proof of temperate basal sliding.

| Symbol | Meaning | Unit / support |
| --- | --- | --- |
| `A_i`, `H`, `b`, `s` | projected storage area, ice thickness, ice-bed height, ice surface (`s=b+H`) | `m^2`, `m`, `m`, `m`; `b` includes actual sediment surface |
| `A` | Glen softness for `n=3` | `Pa^-3 s^-1`; prescribed thermal/material evidence |
| `f_s` | existing OGGM-style sliding coefficient | `m^2 Pa^-3 s^-1`; prescribed grounded basal evidence |
| `rho_i`, `rho_w`, `g` | densities and gravity | `kg/m^3`, `kg/m^3`, `m/s^2` |
| `K`, `l` | empirical bedrock erosion coefficient and exponent | `K [m^(1-l) s^(l-1)]` for velocities in `m/s`; `l` dimensionless |
| `R_i` | remaining erodible rock at node | solid `m^3`; inherited, not refreshed per epoch |
| `P(t)`, `T(t)` | precipitation and temperature forcing | water-equivalent `m/s`, `K`; seasonal/aspect forcing has independent evidence |

### 4.2 Flux and erosion

For a complete face or local vector `g=grad(s)` and grounded `n=3` ice:

```text
q_d = -(2*A/5) * (rho_i*g_gravity)^3 * H^5 * |grad_s|^2 * grad_s [m^2/s]
u_b = -f_s * (rho_i*g_gravity)^3 * H^2 * |grad_s|^2 * grad_s     [m/s]
q_b = H*u_b                                           [m^2/s]
F_f = integral_f (q_d+q_b) dot n_f dl                 [m^3/s]
V_i = A_i*H_i                                        [m^3]
dV_i/dt = snowfall_i - ablation_i - sum_outward F_f
```

The deformation flux follows [Jarosch, Schoof and Anslow (2013)](https://tc.copernicus.org/articles/7/229/2013/). Sliding units and the scalar precursor are specified by [OGGM ice dynamics](https://docs.oggm.org/en/stable/ice-dynamics.html). Vector extension and square-face reconstruction here are engineering discretization decisions, not a claim to implement either project's complete solver. `g_gravity` is gravity and `grad_s` is the surface-gradient vector. For slopes `(a,a)`, each vector component contains `2*a^3`, not `a^3`: independently cubing face slopes loses the transverse contribution.

Compute erosion from the local **magnitude of basal velocity**, not deformation velocity, maximum edge component, or the norm of an average over spatially distinct face velocities whose opposite vectors cancel at a divide. A legitimate centred surface gradient at an actual smooth summit may be zero; do not invent basal motion there:

```text
E(x) = K(x) * |u_b(x)|^l                               [m/s]
requested_i = dt * A_i * E_i                          [solid m^3]
actual_i = min(requested_i, remaining exposed erodible rock_i)
delta_b_i = actual_i / A_i                             [m]
```

Use a documented cell-local velocity/erosion reconstruction; debit the **realized** nodal cut at its full cell area, not an unrepresented continuum request or an observer-clipped area. Sediment-covered bedrock stays protected unless an explicit entrainment/exposure operator supplies the missing mechanism. `E=K|u_b|^l` is empirical; [Cook et al. (2020)](https://www.nature.com/articles/s41467-020-14583-8) supports calibration rather than a universal quarrying law. Keeping current `l=1` is an explicit reduced closure. If the implementation accepts `l!=1`, it must also change coefficient units and input validation.

### 4.3 Acceptance and margins

Compile a recipe-fixed glacier clock from its global stencil and declared bounds on `H`, surface slope, `A`, `f_s`, climate/import rates and geometry change. A clock-compilation starting point bounds the absolute Jacobian row sum `C=max_i sum_j |partial(-div q_i)/partial H_j| [1/s]` over those input bounds, then imposes `dt <= cfl/C`; include thickness and transverse-gradient dependence rather than using just a one-dimensional diffusivity. This is a bounded sensitivity ceiling, **not by itself a stability or monotonicity proof** for the candidate transverse stencil. Derive a sufficient numerical bound for the chosen limiter/stencil and verify it before release; if that fails, replace the stencil rather than loosen the tests. The actual values are checked at every required dependency node: a bound violation is UNKNOWN, not clipping or silent clock changes. Mesh-wide minimum adaptive steps depending on a requested support rectangle cannot be the production global clock.

At each fixed step, sum all requested outgoing ice and use donor-limited shared fluxes so a stock is never spent twice. The limiter needs each donor's complete outgoing-demand stencil, not only the observed face; enumerate and close those dependencies. Advect each mobile material from its donor concentration; do not clip a negative result afterwards and call the ledger balanced. Physical source imports draw from the finite original inventory; account-boundary imports come from the same executed global neighbour receipt, not newly invented source stock. Reject the entire trial if finite arithmetic, a stock, physical support, or a balance fails.

Check `|grad(s)|` and a caller-supported physical thickness/length aspect bound before and after every accepted substep, including precipitation, imports, deposition, and ice thickening. Distinguish physical flow length `L` from the grid spacing: choosing a larger `h` does not make a steep headwall a valid shallow-ice glacier. Refinement must not change the asserted physical regime.

Steep exposed rock belongs to the headwall process, not a forced glacier flux. Resolve the glacier footprint/toe separately from its ice-free headwall; do not spread positive thickness onto an unsupported cliff through coarse interpolation. If a wet region or margin requires non-shallow stress, hanging ice, calving, or unresolved bergschrund mechanics, return UNKNOWN or supply a separately validated higher-order solver. A local support gate is not authorization to erase or reshape the unsupported cliff.

## 5. Seasonal Frost Damage With Finite Water

### 5.1 Mechanism and non-negotiable distinction

Ice segregation can fracture rock; laboratory evidence is provided by [Murton, Peterson and Ozouf (2006)](https://pubmed.ncbi.nlm.nih.gov/17110573/). Do not approximate all weathering as a count of crossings through zero Celsius or a fixed nine-percent expansion per cycle. A cold, water-fed crack can grow during sustained subfreezing conditions.

[Rempel, Marshall and Roering (2016)](https://jillamarshall.com/wp-content/uploads/2016/12/rempel_modelingfrostcracking_espl_2016.pdf) relates segregation-induced porosity increase to damage, with pressure threshold, temperature-dependent permeability, and liquid supply. Its annual expression is not a direct erosion law. Its full-cycle simplification cannot be used as an instantaneous rate by dropping the time-dependent term. Persistent saturation and negligible growth latent heat are assumptions of that formulation; finite stock and energy treatment below changes the model and requires verification. Do not copy frozen-soil permeability defaults as measured alpine-rock properties.

### 5.2 Required fields

For globally addressed exposed rock facets and their connected joint blocks, require:

- Seasonal exposed-rock or bergschrund thermal boundary `T_s(t)` or heat flux, snow/ice/debris insulation, deep thermal boundary, and their evidence; elevation lapse alone is insufficient. Aspect-dependent forcing comes from real orientation/insolation or supplied measurements, not a preferred ridge direction.
- Normal-column depth/spacing `[m]`, conductivity `[W/(m K)]`, heat capacity `[J/(m^3 K)]`, latent heat `[J/kg]`, pore/crack dimensions and finite void capacity `[m^3]`.
- Temperature/saturation-dependent permeability `[m^2]`, water viscosity `[Pa s]`, connected-path area/length `[m^2]/[m]`, pressure `[Pa]`, and finite liquid reservoir and crack ice `[m^3]`.
- Material pressure/fracture threshold, joint orientations, block boundaries and density, initial cohesion/tensile strength `[Pa]`, friction angle, crack compliance `[m^3/Pa]`, and calibrated damage/weakening parameters. Unresolved joints do not become invented rockfall sources.

Columns are surface-normal, not simply world-vertical on steep faces. Independent one-dimensional columns are applicable only where neglected lateral heat/water exchange and column overlap are bounded by stated evidence. Refine or use connected thermal cells where that condition fails. Retain damage when a facet becomes ice covered; change thermal forcing, not its material history. Newly exposed deeper rock receives a known subsurface state or UNKNOWN, never a free reset of damaged surface properties.

### 5.3 Implementable reduced closure

Solve coupled thermal/phase and connected crack-flow substeps. The following specifies an engineering closure to implement and calibrate, not an already validated law of detachment:

```text
partial e/partial t = div(lambda*grad T) - div(advected water enthalpy)
e = C_vol*(T-T_m) - rho_i*L*theta_i                    [J/m^3]
p_i-p_w approximately (rho_i*L/T_m)*(T_m-T)            [Pa]
Q = -(k/mu)*(A_path/L_path)*delta(p_w+rho_w*g*y)       [m^3/s]
```

`theta_i` is ice volume per column bulk volume; porosity/phase capacity is finite. The pressure relation uses Kelvin and its explicitly documented equal-density/near-melting approximation. Include curvature/salinity effects or restrict the supported regime if those are significant. A water-filled, mechanically constrained crack may use `p_i = p_ext + max(V_i-V_free,0)/C_V(D)`; an underfilled open crack exerts no fictitious pressure. Solve pressure, filling, temperature and supply together rather than independently assigning both an arbitrary pressure and ice volume.

Limit **liquid mass** entering every crack by the connected donor stock, and freezing mass by heat removal and available aperture/compliance. A liquid volume `dW` becomes ice volume `dW*rho_w/rho_i`; thaw is the inverse. Finite premelted liquid and conductivity are retained if supported. All external thermal work, transported water enthalpy, phase latent heat, crack mechanical work and internal energy change must close the corresponding energy ledger; the simple thermal enthalpy equation above must include the mechanical-work sink when opening a constrained crack. A prescribed boundary temperature can supply thermal work, but that conducted work is measured; it does not supply water.

One initial, caller-calibrated irreversible weakening closure is:

```text
dD/dt = c_D * max((p_i-p_ext)/P_c - 1, 0)^m * (1-D)   [1/s]
0 <= D <= 1; c_D [1/s], m dimensionless
c_joint(D) = c_joint0*(1-D)                           [Pa]
```

Use a bounded exact update or accepted substeps, not a post-hoc damage clamp. Threshold `P_c` is tied to rock/crack support, not slope or a target feature. This damage-to-cohesion rule is a **new empirical closure needing independent calibration**; pressure alone does not prove a detached block. If it is unsupported, retain a damage diagnostic and do not authorize frost rock removal. More complete fracture mechanics can later replace this closure without changing the stock/geometry contract.

Run dry, disconnected-empty-crack, uniform-temperature/hydraulic-equilibrium, low-permeability, and no-freezing controls. Specify initial crack liquid/ice and stored pressure in every control: an isolated initially filled crack may still freeze or release stored elastic work, so disconnection alone is not a universal no-damage proof. Without admissible water or pre-existing ice/pressure and the needed thermal work, cold air creates no new segregation damage. Damage does not disappear upon thaw; crack ice does. Frost water is inherited node/reservoir water, not additional glacier meltwater or a new precipitation budget.

## 6. Mechanical Detachment and Real Headwall Retreat

Enumerate connected, joint-bounded exposed blocks from the supplied fracture field. Each candidate has actual volume, support surfaces, material ownership, and a representable removal cut. A fracture distribution may be a globally seeded, physically parameterized virtual material field for a teaching experiment; it must be locked before the history and identified as synthetic rather than surveyed.

For a simple daylighting planar sliding block, a reduced statics check is:

```text
F_drive = M*g*sin(theta_joint) + supported tangential forcing
F_resist = c_joint*A_joint
           + max(M*g*cos(theta_joint)-p_water*A_joint,0)*tan(phi)
```

Require an exposed escape path, valid joint geometry and tensile/support checks as appropriate. Joint dip is not the sampled surface slope. This equation is a declared planar-block statics approximation; nonplanar interlocking wedges, overhangs, ice buttressing removal and three-dimensional fracture failure need corresponding support or UNKNOWN. Do not manufacture an escape path or use `slope > threshold` as the block test.

Once unstable, propose a cut `b_after <= b_before` within the block's finite owned bedrock. On the full production centre-node reconstruction, the globally fixed triangles allocate `h^2` per node:

```text
V_cut = sum_t (A_t/3)*sum_(vertices i of t)(b_before_i-b_after_i)
      = sum_i A_i*(b_before_i-b_after_i)               [solid m^3]
```

The triangle sum includes all triangles incident to changed centre values with an authoritative unchanged exterior ring, not a truncated observation patch. It is exact for this declared P1/nodal-lumped geometry; the difference from a detailed three-dimensional joint block remains an explicitly bounded representation error. Accept only the measured representable cut, accounting every affected full global cell. For partial observation triangles, use the parent observed/complementary subaccount allocation; do not pretend an observer-clipped triangle integral is the whole cell stock. Subtract the authoritative cut once from remaining erodible stock and add exactly the same solid volume to owned rockfall packets. If the projected cut exceeds stock, reduce/recompute the cut or reject; never cap only the material receipt while keeping a larger geometry cut. There is no independent lateral-retreat material credit.

For a resolved planar exposed face with upward normal component `n_y>0`, normal recession `d_n` changes graph height by `d_b=d_n/n_y`; the exact before/after volume remains authoritative. This offers actual horizontal headwall recession in a 2.5-D graph without a cirque or horn template. Near-vertical faces need globally addressed refinement and bounded geometry error. A graph cannot claim overhangs or an exact vertical wall, and an ill-conditioned normal cut must be UNKNOWN rather than an enormous lowering. Detachment removes physical blocks; it does not continue until a prescribed repose angle or summit width is reached.

Record stable block decisions as well as detachments where needed for causal comparison. Deglaciation changes exposure/thermal and physical support only through explicit geometry and forces; it does not automatically release a fixed percentage of every nearby wall. [Hartmeyer et al. (2020)](https://esurf.copernicus.org/articles/8/729/2020/) documents field rockfall associated with deglaciating headwalls and structural control, not a universal retreat-rate coefficient.

## 7. Conservative Rockfall and Shared Chronology

For each detached packet store unique lineage ID, global block source, solid volume/mass, position, velocity, size/shape, optional angular state, retained pore liquid/ice and thermal state. Initial motion comes from supported block motion/gravity or explicitly debited elastic/pressure work, not a random unbudgeted launch kick. In free flight use gravity (`d2r/dt2=(0,-g,0)`), optionally supported drag. Integrate contacts against the actual current terrain with contact normals and caller-supported friction/restitution. Use a proven rigid-body/contact implementation where available; audit its license, deterministic replay and stock integration before adopting it. Do not hand-roll a full polyhedral engine in the glacier solver.

The official [RAMMS non-smooth mechanics description](https://ramms.ch/ramms-rockfall/non-smooth-mechanics-framework/) provides the appropriate separation of flight, rigid-body orientation, unilateral contact and contact forces. A point/spherical packet with calibrated passive contact is a restricted first implementation, not a claim to reproduce non-spherical trajectories. Verify total translational plus rotational mechanical energy cannot increase at a passive fixed-terrain collision; individual apparent restitution ratios are not a sufficient energy test.

Stationary packets become sediment/mobile solid at their **actual** receiver using explicit deposit porosity. Flight/contact does not remove a second bedrock volume. Fragmentation needs owned-volume partition; in its absence, keep a packet intact. If a receiver is outside the resolved parent support, spend no material on a guessed local deposition: use an explicitly authorized physical external export or retain the packet in a typed in-transit inventory and report incomplete transport. Exhausted trajectory/contact/work budgets cannot silently settle it.

Packets landing on glacier ice are supraglacial debris, not instant basal abrasive material. Add a separate stock and a supported transport/settlement/insulation closure; else gate this coupled path where such deposition matters. The current bulk mixed-generated-debris closure may remain for its existing basal-rock products, but it is not automatic evidence for headwall rockfall entrainment. Preserve basal, supraglacial, sediment, mobile and in-transit stores in accounting and causal provenance. Thaw of packet crack ice releases water once at its actual location.

Order accepted transactions through one chronology, for example:

1. Apply one partitioned seasonal climate interval to its glacier, exposed-rock and reservoir areas.
2. Advance glacier vector transport/erosion within support; update actual ice/bedrock/debris and local liquid water.
3. Advance exposed-rock thermal/crack state and damage; test mechanical block support and commit real cuts/packets.
4. Advance packet flight/contact/deposition, then supported sediment and water routing. Re-evaluate exposure and applicability on the resulting geometry.
5. Close every ledger, bind the complete state and accepted chronological interval, and mint the checkpoint. Retry/rejected trials spend no sources or material.

Use recipe-fixed substages/clock shared across independently requested regions, with decreasing-step convergence checks; bounded rockfall/thermal substeps must be chosen by deterministic global state/recipe rules, not the observation envelope, cache state or machine speed. Do not accelerate an annual frost cycle into one repeated scalar cut. Long histories may use a periodic thermal response cache only when its dependencies, finite reservoir evolution and damage changes justify it. Climate history, logical work/step budget, and every process fingerprint remain part of the receipt.

Extend the existing COMPLETE-only checkpoint contract for thermal cells, fracture damage, crack liquid/ice, packet state and distinct debris stores. Match exact context/mesh/source/checkpoint fingerprints. If refinement changes topology, require a conservative, tested remapping receipt for all solid, water, ice, energy and damage state; do not initialize fresh stocks on new vertices. Do not construct an alternative arbitrary-state continuation to bypass the existing private receipt authority.

Required cumulative ledgers, all in physical volumes except energy:

```text
R_initial + S_initial + finite_solid_sources_initial
  + executed_solid_imports
  = R_final + sediment + mobile + basal_debris + supraglacial_debris
    + in_transit_solids + finite_solid_sources_remaining + solid_exports

W_initial + (rho_i/rho_w)*I_initial + finite_water_sources_initial
  + precipitation + authorized_water_imports
  = liquid_final + (rho_i/rho_w)*(glacier_ice + crack_ice + packet_ice)
    + finite_water_sources_remaining + exports + explicit_nonrunoff_losses

U_thermal_final-U_thermal_initial = conducted_boundary_heat + advected_enthalpy
                                    + explicit_other_thermal_work
                                    - mechanical_crack_work         [J]
```

`R` is remaining finite removable bedrock; each cut transfers `R` to loose solid. `S_initial` contains every inherited loose-solid store, including basal/supraglacial debris and in-transit packets. Across the open account-domain B, executed solid imports and exports reference the same shared global face receipts on both sides; they neither create finite source stock nor disappear at an observation boundary. Internal freeze/thaw, ablation and water routing cancel inside the combined water ledger. Glacier-source ice is counted at the same explicit density ratio. Pore/packet water is not part of rock solid volume. Rain/snow share the same atmospheric precipitation once, using a documented ownership partition over projected catchment area; precipitation must not grow just because a steep face has larger true surface area. This stage must preserve Sol's spatial meltwater rather than regenerate it from an aggregate ablation total.

## 8. Formation Experiment, Not a Landform Recipe

Lock a scientifically described fixture before inspecting its outcome: smooth broad relief and geology, low-amplitude globally addressed long-wave irregularity, finite erodible depth, material/joints, physical exterior receivers, and seasonal climate. An optional preceding landscape stage can make shallow drainage basins. No initial pointed crown, carved cirque, thin ridge, named horn target, prescribed radial cuts, or feature-shaped coefficient masks are allowed. The initial detector must return ABSENT with sufficient support, rather than UNKNOWN, for a claimed newly formed feature.

Choose a physically supportable glacier/headwall scale and refine headwalls globally as needed. Multi-basin ice transport must be generated by surface/climate and inherited topography. Observe whether glacier excavation and mechanically released headwalls surround a surviving rock summit/crest. Require the actual sequence of valley lowering, exposed headwall damage/detachment, recession, and final deglaciation; coefficients that produce only glacier bed erosion are not proof of headwall retreat.

Use one-sided, two-opposed-basin and three-or-more-basin cases with the **same** process operators, not one operator per feature label. The two-sided case may leave an arete, and the enclosed multi-sided case may leave a horn. The experiment is falsifiable: no formation is a valid result. Synthetic teaching parameters and material support must be marked synthetic; do not present calibrated geomorphic rates until independent rate/temperature/rock data support them.

## 9. Final-Geometry Detector and Causal Witness

Run the detector on a frozen **final realized** triangulated/column surface and its material map, not solely the proposed sparse bed or a compiler's labels. Require the exact realization/source fingerprint and closed geometric support; independently compare reconstructed volume and relief with the executed state. If realization smooths away a narrow crest or deposits cover its rock, do not report the hidden sparse feature as a realized horn/arete.

The detector discovers candidates without proposal IDs. Observation thresholds are documented definitions and resolution/error bounds, never feedback targets for erosion.

- **Horn morphology:** surviving connected bedrock maximum; sufficient closed radial relief/prominence; narrow summit/plateau relative to surrounding headwalls; at least three independent eroded basin/headwall sides enclosing the maximum (not all in one open semicircle). Resolve plateaus and tied maxima deterministically. A deposit pile, ice/snow summit, arbitrary needle or one-sided escarpment fails the rock morphology test.
- **Arete morphology:** a connected bedrock crest separating independent basins; opposite relief and headwall support on both sides over a substantial measured crest length; constrained crest width at multiple perpendicular sections; resolved endpoints/saddles and no unsupported jumps. One favorable cross-section does not certify the whole crest.
- **UNKNOWN:** incomplete angular/side support, exterior censoring, unresolved summit/crest width, incompatible material/realization fingerprint or geometry error comparable with a decision threshold. Report missing evidence, not a fabricated divide.

For a process-attributed feature, attach:

| Witness | Required content |
| --- | --- |
| Exact history | Initial/final fingerprints, full accepted chronology, final material survival, process/config versions, support and remaining work/stock. |
| Spatial removal | Every relevant glacier/frost-headwall removal receipt binds real before/after cut volume, global cells/block, time, basin/headwall footprint and material destination. |
| Independent sides | Connected eroded headwall/basin components are discovered from geometry/flow and supported removal footprints; separate labels or arbitrary angular bins are insufficient. For a horn require at least three enclosing sides; for an arete require opposing sides along the measured crest. |
| Residual geometry | Initial-to-final summit/crest narrowing and surrounding excavation, with preserved rock continuity. Distinguish inherited sharpness, depositional relief and net removal. |
| Controls | Locked initial state and forcing, with zero sliding, zero frost weakening, zero rock detachment and full-process reruns as applicable; record absence or reduced formation metrics without assuming a particular outcome. |

Feature emergence plus localized removal and controlled process sensitivity is evidence for this model's formation pathway, not proof that every natural example has the same origin. A nonzero coefficient or a `GLACIER`/`HORN` label is never a causal witness. Basal erosion alone may create relief; requiring headwall/frost contribution means showing its measured change, not insisting a control must always erase the feature.

## 10. Executable Acceptance Tests

Follow the existing isolated Java `main` test pattern (`SparseGlacialHistoryTest`), with assertions and a deterministic success marker. Extend the new `GlobalNaturalMesh` tests and add proposed `SquareGlacierStencilTest`, `SparseVectorGlacierTest`, `SparseFrostHeadwallProcessTest`, `SparseRockfallTransportTest`, and `NaturalAlpineFormationTest` under the current natural test package. Execute through the repository's isolated compile/run harness once implementations exist; this document does not claim these future tests were run.

Tests must compare numerical state, transfers and ledgers, not screenshots or named effects. Use declared, scale-aware tolerances; flux/ledger tolerances are stricter than geometry classification tolerances. For symmetry, compare mapped physical fields and receipts, not coordinate-dependent IDs/fingerprints.

| Test / executable assertion | Failure prevented |
| --- | --- |
| `squareGeometryCloses()`: each key owns `h^2`, exactly four cardinal faces with width/distance `h`, and opposite signed face normals close. Negative/corner keys are canonical; full-lattice observation triangle/3 area is `h^2`. No legacy node can bind to this mesh. | Mixed topology, observer-clipped storage or corner area duplication. |
| `obliquePlaneFlux()`: constant supported `H`, affine `s=s0+a*x+b*z`, constant coefficients; face/cell gradients reproduce `(a,b)` and face flux matches analytic `q dot n*h`. Set `a=b!=0` and assert transverse factor two. | Directional cube mistaken for vector SIA. |
| `rotateReflectReplay()`: rotate 90 degrees and reflect a complete canonical fixture, climate/material tensors, sources and boundaries; mapped ice/bedrock/erosion match. Also permute iteration order. | Grid-axis bias, sign errors and order-dependent stock spending. |
| `radialDomeConverges()`: frozen-bed, no accumulation/sliding/erosion on a sufficient halo; run the exact isothermal similarity solution at decreasing `h`/`dt`, compare L1 thickness and margin location and conserve ice volume. | A mass-balanced but inconsistent transport operator. |
| `donorAndPostStepSupport()`: four-face outgoing demand, finite source import, snowfall and incoming thickening; no negative ice/rock, no duplicate debit, and post-step gradient/aspect violations reject atomically. | Positivity fixes hiding lost mass or unsupported final ice. |
| `globalClockAndReceiptReplay()`: separate/combined adjacent-region observations, reverse order, cold/warm/evicted caches and equivalent concurrency use the same fixed clock, shared face receipts and final fields; declared bound violations invalidate every dependent result. | Request-dependent glacier time, duplicated boundary sources or stale neighbours. |
| `finiteFrostFreezeThaw()`: isolated finite reservoir and explicit thermal boundary; freeze/thaw water-equivalent and energy close. Dry/empty-disconnected/hydraulically equilibrated uniform-temperature controls do not grow segregation damage; initially filled isolated cracks spend only their actual liquid/ice and pressure-work stores. | Infinite saturation, duplicated meltwater, or thermal-free freezing. |
| `damageIsNotErosion()`: damage grows on a constrained but mechanically stable block; geometry/loose-rock volume stays unchanged. Thaw retains damage but releases only actual crack ice water. | Automatic damage-to-rock credit. |
| `jointDetachmentCutsOnce()`: unstable daylighting joint block detaches; a stable block at the same surface slope does not. Integrate final P1 cut and assert equality to remaining-rock debit and packet solids. Exhaust stock and rerun. | Arbitrary slope lowering and repeated mining of the same rock. |
| `rockfallPassiveConservative()`: exact ballistic landing in a simple supported geometry, passive contacts and finite deposition; track solids, water, ice and energy. Fragmentation partitions, export requires a physical receiver, exhausted budgets retain in-transit state. | Lost/duplicated rock or guessed settlement. |
| `twoSidesVersusOne()`: run a locked broad-relief fixture and its one-sided control; final independent crest observations require opposite excavation along its length and are ABSENT/UNKNOWN when support is missing. | One cross-section or template label certifying an arete. |
| `threeSidesEncloseResidual()`: absent initial feature; execute at least three independent supported basin/headwall processes; validate final horn morphology and actual surrounding cuts, or fail the claimed-formation gate with measured reasons. Mirror/rotate and refine this fixture. | Preseeded horn, deposit pile or nonenclosing sides. |
| `deglaciationClosesSpatialStocks()`: landscape -> glacier -> frost/rockfall -> warm retreat -> landscape; melt equals depleted ice times density ratio at real nodes, complete retreat releases carried debris, and all remaining rock/water/source stocks and history fingerprints continue. No re-survey credit. | Aggregate runoff relabeling, erased debris, density reinterpretation or stock reset. |
| `formationAblations()`: lock input and compare full/zero-sliding/zero-frost/zero-detachment histories; check recorded geometric/process contribution and final evidence, not a mandatory hand-chosen detector answer. | Causal claims from family names. |
| `supportAndBudgetAtomicity()`: missing exterior/thermal/joint/receiver support, stale checkpoint, insufficient work/time/contact budget, nonfinite arithmetic or unrepresentable cut cannot mint COMPLETE or native material authority. Last committed checkpoint remains unchanged. | Plausible-looking partial outputs masquerading as a scientific complete history. |

The radial benchmark is described in [Bueler et al., Exact time-dependent similarity solutions](https://bueler.github.io/papers/simice.pdf); for `n=3`, its zero-accumulation radius scales as `t^(1/18)` and centre thickness as `t^(-1/9)` at constant volume. It tests only the corresponding frozen-bed isothermal SIA regime, not alpine headwall fracture.

Test scales and synthetic coefficients may accelerate a mechanics fixture, but actual formation evidence also needs a physically supported scale/parameter history and documented convergence. Do not multiply erosion time or rates invisibly to fit runtime. Record how many seasonal cycles and geometric changes were actually executed.

## 11. Delivery Gates

1. Commit geometry/vector tests and versioned discretization contract before changing glacier results. Preserve old bounded-network behavior as explicitly labeled compatibility mode if consumers need it.
2. Pass full-gradient symmetry, exact-solution convergence, positivity, post-step applicability and glacier ledgers. No horn claim at this gate.
3. Pass finite thermal/water/crack tests, independent damage calibration/support, mechanical block cuts, passive rockfall and inherited checkpoint tests. Unsupported damage may remain diagnostic, not removal authority.
4. Freeze the multi-sided experiment before outcomes; execute full histories and ablations with adequate time/work resolution. Record absent formation honestly.
5. Run final-realization detector and causal witness tests, including realization error, material survival, closed support, rotated/reflected/refined cases and deglaciation mass/water continuation. Only then expose process-attributed horn/arete observations to the natural plan producer.

All gates remain design work in this document. No glacier-vector upgrade, frost/rockfall implementation, calibration, new test execution, Gradle run, deployment or Minecraft launch was performed while producing it.
