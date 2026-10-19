package com.geolab.worldgen.causal;

import com.geolab.worldgen.contract.*;
import com.geolab.worldgen.geology.GeologicalContinuousProfile;
import com.geolab.worldgen.geology.GeologicalCubeMaterialQuery;
import com.geolab.worldgen.geology.GeologicalMaterialQueryProgram;
import com.geolab.worldgen.natural.NaturalSparseParentPlan;
import com.geolab.worldgen.natural.NaturalJointGeologicalSupport;
import com.geolab.worldgen.natural.SparseFinalHydrology;
import com.geolab.worldgen.natural.SparseHistoryReconstruction;
import com.geolab.worldgen.natural.SparseLandscapeEvolution;
import com.geolab.worldgen.natural.SparseRockModel;
import com.geolab.worldgen.natural.SparseRockProvenance;
import com.geolab.worldgen.natural.SparseSedimentStratigraphy;
import com.geolab.worldgen.natural.SparseSpatialSedimentStratigraphy;
import com.geolab.worldgen.metre.StagedMetrePatch;
import com.geolab.worldgen.natural.SparseFinalSedimentQuery;
import com.geolab.worldgen.natural.SparseSedimentStockProjection;
import com.geolab.worldgen.natural.SparseConservativeHydraulicDomain;
import com.geolab.worldgen.natural.SparseExactHydraulicTopology;
import com.geolab.worldgen.natural.SparseExactBasinStorage;
import com.geolab.worldgen.natural.SparseConservativeBasinWater;
import com.geolab.worldgen.natural.SparseConservativeSedimentStratigraphy;
import com.geolab.worldgen.natural.SparseBasinBoundaryFeedback;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Complete shared manifest inputs, without a saved program or executable exterior.
 * Decoding alone does not compile geology, solve boundaries or grant publication. */
public final class CausalRockManifestArchive {
    public static final int FORMAT = 2;
    public static final int STRATIFIED_FORMAT = 3;
    public static final int SPATIAL_STRATIFIED_FORMAT = 4;
    public static final int SPATIAL_STOCK_FORMAT = 5;
    public static final int PRIMAL_STOCK_FORMAT = 6;
    public static final int CONSERVATIVE_WATER_FORMAT = 7;
    public static final int JOINT_GEOLOGICAL_FORMAT = 8;
    public static final int JOINT_CAPABILITY_FORMAT = 9;
    public static final int JOINT_CAPABILITY_FEEDBACK_FORMAT = 10;
    public static final int JOINT_INTACT_ROCK_FORMAT = 11;
    public enum SurfaceRouting { LEGACY_DIFFUSION_FACES, PRIMAL_TRIANGLE_EDGES }
    public record JointSupport(NaturalJointGeologicalSupport.Limits limits, int maximumExpansions) {
        public JointSupport {
            Objects.requireNonNull(limits);
            if (maximumExpansions < 0) throw new IllegalArgumentException("Negative joint expansion allowance");
        }
    }
    public record CapabilitySelection(CausalJointCapabilityCompiler.Declaration declaration,
                                      PlanningWorkGraph.Limits graph, SparseSedimentStockProjection.Limits roof) {
        public CapabilitySelection { Objects.requireNonNull(declaration); Objects.requireNonNull(graph); Objects.requireNonNull(roof); }
    }
    public record HydraulicFeedbackSelection(int maximumExpansions) {
        public HydraulicFeedbackSelection {if(maximumExpansions<0)throw new IllegalArgumentException("Negative saved hydraulic expansion allowance");}
    }
    public static final int MAX_BYTES = 2_097_152;
    private static final int MAGIC = 0x4743524D;
    private static final int MAX_TEXT = CausalDryDeclarationArchive.MAX_TEXT_BYTES;
    private static final List<String> VERSIONS = List.of("qa-manifest-inputs/exterior-required/no-authority",
            CausalRockComponentCompiler.MODEL, CausalRockComponentCompiler.EXECUTOR, CausalRockComponentCompiler.EVIDENCE,
            NaturalSparseParentPlan.VERSION, GeologicalContinuousProfile.VERSION, SparseRockModel.VERSION,
            SparseLandscapeEvolution.VERSION, SparseRockProvenance.VERSION,
            SparseHistoryReconstruction.METERED_PREPARATION_VERSION, SparseFinalHydrology.VERSION,
            GeologicalMaterialQueryProgram.VERSION, CausalRockEvolutionCompiler.ROCK_QUERY_VERSION, SparseFinalSedimentQuery.VERSION,
            GeologicalCubeMaterialQuery.VERSION, CausalRockEvolutionCompiler.ROCK_COLUMN_VERSION,
            SparseFinalSedimentQuery.PACKING_VERSION, CausalJointColumnQuery.VERSION);
    private static List<String> versions(boolean stratified, boolean spatial, boolean stocks, SurfaceRouting routing, boolean conservativeWater, boolean joint) {
        if (joint) {
            var result = new ArrayList<>(List.of(VERSIONS.getFirst(), CausalJointGeologicalCompiler.MODEL,
                    CausalJointGeologicalCompiler.EXECUTOR, NaturalJointGeologicalSupport.MODEL,
                    GeologicalContinuousProfile.VERSION, SparseRockModel.VERSION, SparseLandscapeEvolution.VERSION,
                    SparseLandscapeEvolution.PRIMAL_ROUTING, SparseSedimentStratigraphy.MODEL,
                    SparseSedimentStratigraphy.STOCK_EXECUTOR, SparseSpatialSedimentStratigraphy.MODEL,
                    SparseSpatialSedimentStratigraphy.STOCK_EXECUTOR, SparseHistoryReconstruction.METERED_PREPARATION_VERSION));
            result.addAll(CausalConservativeWaterCompiler.VERSIONS);
            return List.copyOf(result);
        }
        if (!stratified) return VERSIONS;
        var result = new ArrayList<>(VERSIONS);
        result.set(1, CausalRockComponentCompiler.STRATIFIED_MODEL);
        result.set(8, SparseSedimentStratigraphy.MODEL);
        result.add(stocks ? SparseSedimentStratigraphy.STOCK_EXECUTOR : SparseSedimentStratigraphy.EXECUTOR);
        if (spatial) {
            result.set(1, stocks ? CausalRockComponentCompiler.SPATIAL_STOCK_MODEL : CausalRockComponentCompiler.SPATIAL_STRATIFIED_MODEL);
            result.add(SparseSpatialSedimentStratigraphy.MODEL);
            result.add(stocks ? SparseSpatialSedimentStratigraphy.STOCK_EXECUTOR : SparseSpatialSedimentStratigraphy.EXECUTOR);
        }
        if (routing == SurfaceRouting.PRIMAL_TRIANGLE_EDGES) {
            result.set(1, CausalRockComponentCompiler.PRIMAL_STOCK_MODEL);
            result.add(SparseLandscapeEvolution.PRIMAL_ROUTING);
        }
        if (conservativeWater) {
            result.set(1, CausalRockComponentCompiler.CONSERVATIVE_WATER_MODEL);
            result.addAll(CausalConservativeWaterCompiler.VERSIONS);
        }
        return List.copyOf(result);
    }
    private CausalRockManifestArchive() { }

    private static List<String> capabilityVersions(boolean water) {
        var result = new ArrayList<>(List.of(VERSIONS.getFirst(), CausalJointCapabilityCompiler.MODEL,
                CausalJointCapabilityCompiler.EXECUTOR, "saved-layer-activation-and-graph-admission-v1",
                NaturalJointGeologicalSupport.MODEL, GeologicalContinuousProfile.VERSION, SparseRockModel.VERSION,
                SparseLandscapeEvolution.VERSION, SparseLandscapeEvolution.PRIMAL_ROUTING, SparseSedimentStratigraphy.MODEL,
                SparseSedimentStratigraphy.STOCK_EXECUTOR, SparseSpatialSedimentStratigraphy.MODEL,
                SparseSpatialSedimentStratigraphy.STOCK_EXECUTOR, SparseHistoryReconstruction.METERED_PREPARATION_VERSION,
                SparseConservativeSedimentStratigraphy.MODEL, SparseConservativeSedimentStratigraphy.EXECUTOR));
        if (water) result.addAll(List.of(CausalConservativeWaterCompiler.EXECUTOR, SparseConservativeHydraulicDomain.EXECUTOR,
                SparseExactHydraulicTopology.EXECUTOR, SparseExactBasinStorage.EXECUTOR,
                SparseConservativeBasinWater.MODEL, SparseConservativeBasinWater.EXECUTOR));
        return List.copyOf(result);
    }
    private static List<String> capabilityVersions(boolean water,boolean feedback) {
        var versions=capabilityVersions(water);
        if(!feedback)return versions;
        var result=new ArrayList<>(versions);
        result.addAll(List.of(CausalJointCapabilityExpansion.MODEL,CausalJointCapabilityExpansion.EXECUTOR,
                SparseBasinBoundaryFeedback.EXECUTOR,"saved-whole-history-hydraulic-feedback-v1"));
        return List.copyOf(result);
    }
    private static List<String> capabilityVersions(boolean water,boolean feedback,boolean intactRock) {
        var original=capabilityVersions(water,feedback);
        if(!intactRock)return original;
        var result=new ArrayList<>(original);
        result.addAll(List.of("saved-joint-intact-rock-selection-v1",CausalJointCapabilityCompiler.ROCK_EXECUTOR,
                GeologicalMaterialQueryProgram.VERSION,GeologicalCubeMaterialQuery.VERSION,
                CausalRockEvolutionCompiler.ROCK_QUERY_VERSION,CausalRockEvolutionCompiler.ROCK_COLUMN_VERSION));
        return List.copyOf(result);
    }

    /** No view bounds or exterior witnesses: neither is intrinsic shared-manifest input. */
    public record Inputs(CausalDryCompiler.Declaration geology, String epoch, long approvalEpoch,
                         double minimumSourcedY, CausalRockEvolutionCompiler.Forcing forcing,
                         SparseLandscapeEvolution.Plan evolution, NaturalSparseParentPlan.Limits parentLimits,
                         int maximumSegments, SparseRockProvenance.Limits particleLimits,
                         Optional<SparseFinalHydrology.Limits> finalWater, long maximumCombinedWork,
                         Optional<SparseSedimentStratigraphy.Limits> stratigraphyLimits,
                         Optional<SparseSpatialSedimentStratigraphy.Limits> spatialStratigraphyLimits, boolean stockTrace,
                         SurfaceRouting surfaceRouting, Optional<CausalConservativeWaterCompiler.Limits> conservativeWater,
                         Optional<JointSupport> jointSupport, Optional<CapabilitySelection> capabilitySelection,
                         Optional<HydraulicFeedbackSelection> hydraulicFeedback,
                         Optional<CausalJointCapabilityCompiler.IntactRockLimits> intactRock) {
        public Inputs {
            Objects.requireNonNull(geology); Objects.requireNonNull(epoch); Objects.requireNonNull(forcing);
            Objects.requireNonNull(evolution); Objects.requireNonNull(parentLimits); Objects.requireNonNull(particleLimits);
            finalWater = Objects.requireNonNull(finalWater);
            stratigraphyLimits = Objects.requireNonNull(stratigraphyLimits);
            spatialStratigraphyLimits = Objects.requireNonNull(spatialStratigraphyLimits);
            Objects.requireNonNull(surfaceRouting);
            conservativeWater = Objects.requireNonNull(conservativeWater);
            jointSupport = Objects.requireNonNull(jointSupport);
            capabilitySelection = Objects.requireNonNull(capabilitySelection);
            hydraulicFeedback = Objects.requireNonNull(hydraulicFeedback);
            intactRock = Objects.requireNonNull(intactRock);
            if (spatialStratigraphyLimits.isPresent() && stratigraphyLimits.isEmpty())
                throw new IllegalArgumentException("Spatial strata requires its selected nodal source law");
            if (stockTrace && spatialStratigraphyLimits.isEmpty())
                throw new IllegalArgumentException("Stock trace requires explicit spatial stock executor selection");
            if (surfaceRouting == SurfaceRouting.PRIMAL_TRIANGLE_EDGES && !stockTrace)
                throw new IllegalArgumentException("Primal routing requires its selected spatial stock model");
            if (conservativeWater.isPresent() && (surfaceRouting != SurfaceRouting.PRIMAL_TRIANGLE_EDGES || finalWater.isPresent()))
                throw new IllegalArgumentException("Conservative water requires primal stock routing and excludes legacy water");
            if (jointSupport.isPresent() && conservativeWater.isEmpty() && capabilitySelection.isEmpty())
                throw new IllegalArgumentException("Joint geological selection requires its complete stock-water chain");
            if (capabilitySelection.isPresent()) {
                var selected = capabilitySelection.orElseThrow();
                if (jointSupport.isEmpty() || surfaceRouting != SurfaceRouting.PRIMAL_TRIANGLE_EDGES || !stockTrace
                        || finalWater.isPresent() || selected.declaration().requiresWater() != conservativeWater.isPresent())
                    throw new IllegalArgumentException("Capability selection requires explicit joint stocks and matching selected water law");
                if (conservativeWater.isPresent() && !selected.roof().equals(conservativeWater.orElseThrow().sediment()))
                    throw new IllegalArgumentException("Contradictory selected conservative-roof limits");
            }
            if(hydraulicFeedback.isPresent()&&(capabilitySelection.isEmpty()||!capabilitySelection.orElseThrow().declaration().requiresWater()))
                throw new IllegalArgumentException("Hydraulic feedback requires explicit finite-water capability selection");
            if(intactRock.isPresent()&&capabilitySelection.isEmpty())
                throw new IllegalArgumentException("Intact rock requires explicit joint capability selection");
            // Inactive legacy limits are not scientific input to the selected law.
            if (stratigraphyLimits.isPresent()) particleLimits = new SparseRockProvenance.Limits(1, 1);
            if (epoch.isBlank() || approvalEpoch < 0 || !Double.isFinite(minimumSourcedY) || minimumSourcedY < -1_000_000
                    || maximumSegments < 1 || maximumSegments > 1_000_000 || maximumCombinedWork < 1)
                throw new IllegalArgumentException("Invalid saved manifest input");
        }
        public Inputs(CausalDryCompiler.Declaration geology, String epoch, long approvalEpoch,
                      double minimumSourcedY, CausalRockEvolutionCompiler.Forcing forcing,
                      SparseLandscapeEvolution.Plan evolution, NaturalSparseParentPlan.Limits parentLimits,
                      int maximumSegments, SparseRockProvenance.Limits particleLimits,
                      Optional<SparseFinalHydrology.Limits> finalWater, long maximumCombinedWork,
                      Optional<SparseSedimentStratigraphy.Limits> stratigraphyLimits,
                      Optional<SparseSpatialSedimentStratigraphy.Limits> spatialStratigraphyLimits, boolean stockTrace,
                      SurfaceRouting surfaceRouting, Optional<CausalConservativeWaterCompiler.Limits> conservativeWater,
                      Optional<JointSupport> jointSupport, Optional<CapabilitySelection> capabilitySelection,
                      Optional<HydraulicFeedbackSelection> hydraulicFeedback) {
            this(geology,epoch,approvalEpoch,minimumSourcedY,forcing,evolution,parentLimits,maximumSegments,particleLimits,
                    finalWater,maximumCombinedWork,stratigraphyLimits,spatialStratigraphyLimits,stockTrace,surfaceRouting,
                    conservativeWater,jointSupport,capabilitySelection,hydraulicFeedback,Optional.empty());
        }
        public Inputs(CausalDryCompiler.Declaration geology, String epoch, long approvalEpoch,
                      double minimumSourcedY, CausalRockEvolutionCompiler.Forcing forcing,
                      SparseLandscapeEvolution.Plan evolution, NaturalSparseParentPlan.Limits parentLimits,
                      int maximumSegments, SparseRockProvenance.Limits particleLimits,
                      Optional<SparseFinalHydrology.Limits> finalWater, long maximumCombinedWork,
                      Optional<SparseSedimentStratigraphy.Limits> stratigraphyLimits,
                      Optional<SparseSpatialSedimentStratigraphy.Limits> spatialStratigraphyLimits, boolean stockTrace,
                      SurfaceRouting surfaceRouting, Optional<CausalConservativeWaterCompiler.Limits> conservativeWater,
                      Optional<JointSupport> jointSupport, Optional<CapabilitySelection> capabilitySelection) {
            this(geology,epoch,approvalEpoch,minimumSourcedY,forcing,evolution,parentLimits,maximumSegments,particleLimits,
                    finalWater,maximumCombinedWork,stratigraphyLimits,spatialStratigraphyLimits,stockTrace,surfaceRouting,
                    conservativeWater,jointSupport,capabilitySelection,Optional.empty());
        }
        public Inputs(CausalDryCompiler.Declaration geology, String epoch, long approvalEpoch,
                      double minimumSourcedY, CausalRockEvolutionCompiler.Forcing forcing,
                      SparseLandscapeEvolution.Plan evolution, NaturalSparseParentPlan.Limits parentLimits,
                      int maximumSegments, SparseRockProvenance.Limits particleLimits,
                      Optional<SparseFinalHydrology.Limits> finalWater, long maximumCombinedWork,
                      Optional<SparseSedimentStratigraphy.Limits> stratigraphyLimits,
                      Optional<SparseSpatialSedimentStratigraphy.Limits> spatialStratigraphyLimits, boolean stockTrace,
                      SurfaceRouting surfaceRouting, Optional<CausalConservativeWaterCompiler.Limits> conservativeWater,
                      Optional<JointSupport> jointSupport) {
            this(geology, epoch, approvalEpoch, minimumSourcedY, forcing, evolution, parentLimits, maximumSegments,
                    particleLimits, finalWater, maximumCombinedWork, stratigraphyLimits, spatialStratigraphyLimits,
                    stockTrace, surfaceRouting, conservativeWater, jointSupport, Optional.empty());
        }
        public Inputs(CausalDryCompiler.Declaration geology, String epoch, long approvalEpoch,
                      double minimumSourcedY, CausalRockEvolutionCompiler.Forcing forcing,
                      SparseLandscapeEvolution.Plan evolution, NaturalSparseParentPlan.Limits parentLimits,
                      int maximumSegments, SparseRockProvenance.Limits particleLimits,
                      Optional<SparseFinalHydrology.Limits> finalWater, long maximumCombinedWork,
                      Optional<SparseSedimentStratigraphy.Limits> stratigraphyLimits,
                      Optional<SparseSpatialSedimentStratigraphy.Limits> spatialStratigraphyLimits, boolean stockTrace,
                      SurfaceRouting surfaceRouting, Optional<CausalConservativeWaterCompiler.Limits> conservativeWater) {
            this(geology, epoch, approvalEpoch, minimumSourcedY, forcing, evolution, parentLimits, maximumSegments,
                    particleLimits, finalWater, maximumCombinedWork, stratigraphyLimits, spatialStratigraphyLimits,
                    stockTrace, surfaceRouting, conservativeWater, Optional.empty());
        }
        public Inputs(CausalDryCompiler.Declaration geology, String epoch, long approvalEpoch,
                      double minimumSourcedY, CausalRockEvolutionCompiler.Forcing forcing,
                      SparseLandscapeEvolution.Plan evolution, NaturalSparseParentPlan.Limits parentLimits,
                      int maximumSegments, SparseRockProvenance.Limits particleLimits,
                      Optional<SparseFinalHydrology.Limits> finalWater, long maximumCombinedWork,
                      Optional<SparseSedimentStratigraphy.Limits> stratigraphyLimits,
                      Optional<SparseSpatialSedimentStratigraphy.Limits> spatialStratigraphyLimits, boolean stockTrace,
                      SurfaceRouting surfaceRouting) {
            this(geology, epoch, approvalEpoch, minimumSourcedY, forcing, evolution, parentLimits, maximumSegments,
                    particleLimits, finalWater, maximumCombinedWork, stratigraphyLimits, spatialStratigraphyLimits,
                    stockTrace, surfaceRouting, Optional.empty());
        }
        public Inputs(CausalDryCompiler.Declaration geology, String epoch, long approvalEpoch,
                      double minimumSourcedY, CausalRockEvolutionCompiler.Forcing forcing,
                      SparseLandscapeEvolution.Plan evolution, NaturalSparseParentPlan.Limits parentLimits,
                      int maximumSegments, SparseRockProvenance.Limits particleLimits,
                      Optional<SparseFinalHydrology.Limits> finalWater, long maximumCombinedWork,
                      Optional<SparseSedimentStratigraphy.Limits> stratigraphyLimits,
                      Optional<SparseSpatialSedimentStratigraphy.Limits> spatialStratigraphyLimits, boolean stockTrace) {
            this(geology, epoch, approvalEpoch, minimumSourcedY, forcing, evolution, parentLimits, maximumSegments,
                    particleLimits, finalWater, maximumCombinedWork, stratigraphyLimits, spatialStratigraphyLimits,
                    stockTrace, SurfaceRouting.LEGACY_DIFFUSION_FACES);
        }
        public Inputs(CausalDryCompiler.Declaration geology, String epoch, long approvalEpoch,
                      double minimumSourcedY, CausalRockEvolutionCompiler.Forcing forcing,
                      SparseLandscapeEvolution.Plan evolution, NaturalSparseParentPlan.Limits parentLimits,
                      int maximumSegments, SparseRockProvenance.Limits particleLimits,
                      Optional<SparseFinalHydrology.Limits> finalWater, long maximumCombinedWork,
                      Optional<SparseSedimentStratigraphy.Limits> stratigraphyLimits,
                      Optional<SparseSpatialSedimentStratigraphy.Limits> spatialStratigraphyLimits) {
            this(geology, epoch, approvalEpoch, minimumSourcedY, forcing, evolution, parentLimits, maximumSegments,
                    particleLimits, finalWater, maximumCombinedWork, stratigraphyLimits, spatialStratigraphyLimits, false);
        }
        public Inputs(CausalDryCompiler.Declaration geology, String epoch, long approvalEpoch,
                      double minimumSourcedY, CausalRockEvolutionCompiler.Forcing forcing,
                      SparseLandscapeEvolution.Plan evolution, NaturalSparseParentPlan.Limits parentLimits,
                      int maximumSegments, SparseRockProvenance.Limits particleLimits,
                      Optional<SparseFinalHydrology.Limits> finalWater, long maximumCombinedWork,
                      Optional<SparseSedimentStratigraphy.Limits> stratigraphyLimits) {
            this(geology, epoch, approvalEpoch, minimumSourcedY, forcing, evolution, parentLimits, maximumSegments,
                    particleLimits, finalWater, maximumCombinedWork, stratigraphyLimits, Optional.empty());
        }
        public Inputs(CausalDryCompiler.Declaration geology, String epoch, long approvalEpoch,
                      double minimumSourcedY, CausalRockEvolutionCompiler.Forcing forcing,
                      SparseLandscapeEvolution.Plan evolution, NaturalSparseParentPlan.Limits parentLimits,
                      int maximumSegments, SparseRockProvenance.Limits particleLimits,
                      Optional<SparseFinalHydrology.Limits> finalWater, long maximumCombinedWork) {
            this(geology, epoch, approvalEpoch, minimumSourcedY, forcing, evolution, parentLimits, maximumSegments,
                    particleLimits, finalWater, maximumCombinedWork, Optional.empty());
        }
        public static Inputs from(CausalRockComponentCompiler.Manifest manifest) {
            Objects.requireNonNull(manifest);
            return new Inputs(manifest.geology().declaration(), manifest.epoch(), manifest.approvalEpoch(),
                    manifest.minimumSourcedY(), manifest.forcing(), manifest.evolution(), manifest.parentLimits(),
                    manifest.maximumSegments(), manifest.particleLimits(), manifest.finalWater(), manifest.maximumCombinedWork());
        }
        public static Inputs surfaceStratified(CausalRockComponentCompiler.Manifest manifest, SparseSedimentStratigraphy.Limits limits) {
            Objects.requireNonNull(manifest); Objects.requireNonNull(limits);
            return new Inputs(manifest.geology().declaration(), manifest.epoch(), manifest.approvalEpoch(),
                    manifest.minimumSourcedY(), manifest.forcing(), manifest.evolution(), manifest.parentLimits(),
                    manifest.maximumSegments(), manifest.particleLimits(), manifest.finalWater(), manifest.maximumCombinedWork(), Optional.of(limits));
        }
        public static Inputs spatialStratified(CausalRockComponentCompiler.Manifest manifest, SparseSedimentStratigraphy.Limits limits,
                                               SparseSpatialSedimentStratigraphy.Limits spatialLimits) {
            Objects.requireNonNull(manifest); Objects.requireNonNull(limits); Objects.requireNonNull(spatialLimits);
            return new Inputs(manifest.geology().declaration(), manifest.epoch(), manifest.approvalEpoch(), manifest.minimumSourcedY(), manifest.forcing(),
                    manifest.evolution(), manifest.parentLimits(), manifest.maximumSegments(), manifest.particleLimits(), manifest.finalWater(),
                    manifest.maximumCombinedWork(), Optional.of(limits), Optional.of(spatialLimits));
        }
        public static Inputs spatialStock(CausalRockComponentCompiler.Manifest manifest, SparseSedimentStratigraphy.Limits limits,
                                          SparseSpatialSedimentStratigraphy.Limits spatialLimits) {
            Objects.requireNonNull(manifest); Objects.requireNonNull(limits); Objects.requireNonNull(spatialLimits);
            return new Inputs(manifest.geology().declaration(), manifest.epoch(), manifest.approvalEpoch(), manifest.minimumSourcedY(), manifest.forcing(),
                    manifest.evolution(), manifest.parentLimits(), manifest.maximumSegments(), manifest.particleLimits(), manifest.finalWater(),
                    manifest.maximumCombinedWork(), Optional.of(limits), Optional.of(spatialLimits), true);
        }
        public static Inputs primalSpatialStock(CausalRockComponentCompiler.Manifest manifest, SparseSedimentStratigraphy.Limits limits,
                                                SparseSpatialSedimentStratigraphy.Limits spatialLimits) {
            Objects.requireNonNull(manifest); Objects.requireNonNull(limits); Objects.requireNonNull(spatialLimits);
            return new Inputs(manifest.geology().declaration(), manifest.epoch(), manifest.approvalEpoch(), manifest.minimumSourcedY(), manifest.forcing(),
                    manifest.evolution(), manifest.parentLimits(), manifest.maximumSegments(), manifest.particleLimits(), manifest.finalWater(),
                    manifest.maximumCombinedWork(), Optional.of(limits), Optional.of(spatialLimits), true, SurfaceRouting.PRIMAL_TRIANGLE_EDGES);
        }
        public static Inputs primalConservativeWater(CausalRockComponentCompiler.Manifest manifest, SparseSedimentStratigraphy.Limits limits,
                SparseSpatialSedimentStratigraphy.Limits spatialLimits, CausalConservativeWaterCompiler.Limits waterLimits) {
            Objects.requireNonNull(waterLimits);
            var i = primalSpatialStock(manifest, limits, spatialLimits);
            return new Inputs(i.geology, i.epoch, i.approvalEpoch, i.minimumSourcedY, i.forcing, i.evolution, i.parentLimits,
                    i.maximumSegments, i.particleLimits, i.finalWater, i.maximumCombinedWork, i.stratigraphyLimits,
                    i.spatialStratigraphyLimits, i.stockTrace, i.surfaceRouting, Optional.of(waterLimits));
        }
        public static Inputs jointGeological(CausalRockComponentCompiler.Manifest manifest, CausalJointGeologicalCompiler.Limits limits) {
            Objects.requireNonNull(limits);
            var i = primalConservativeWater(manifest, limits.nodal(), limits.spatial(), limits.water());
            return new Inputs(i.geology, i.epoch, i.approvalEpoch, i.minimumSourcedY, i.forcing, i.evolution, i.parentLimits,
                    i.maximumSegments, i.particleLimits, i.finalWater, i.maximumCombinedWork, i.stratigraphyLimits,
                    i.spatialStratigraphyLimits, i.stockTrace, i.surfaceRouting, i.conservativeWater,
                    Optional.of(new JointSupport(limits.support(), limits.maximumExpansions())));
        }
        public static Inputs jointCapabilities(CausalRockComponentCompiler.Manifest manifest,
                                               CausalJointCapabilityCompiler.Declaration declaration,
                                               CausalJointCapabilityCompiler.Limits limits) {
            Objects.requireNonNull(manifest); Objects.requireNonNull(declaration); Objects.requireNonNull(limits);
            if (declaration.requiresWater() && manifest.finalWater().isPresent())
                throw new IllegalArgumentException("Distinct final-water laws cannot be selected together");
            var l = limits.scientific();
            return new Inputs(manifest.geology().declaration(), manifest.epoch(), manifest.approvalEpoch(), manifest.minimumSourcedY(),
                    manifest.forcing(), manifest.evolution(), manifest.parentLimits(), manifest.maximumSegments(), manifest.particleLimits(),
                    Optional.empty(), manifest.maximumCombinedWork(), Optional.of(l.nodal()), Optional.of(l.spatial()), true,
                    SurfaceRouting.PRIMAL_TRIANGLE_EDGES, declaration.requiresWater() ? Optional.of(l.water()) : Optional.empty(),
                    Optional.of(new JointSupport(l.support(), l.maximumExpansions())),
                    Optional.of(new CapabilitySelection(declaration, limits.graph(), l.water().sediment())));
        }
        public static Inputs jointCapabilityFeedback(CausalRockComponentCompiler.Manifest manifest,
                                                      CausalJointCapabilityCompiler.Declaration declaration,
                                                      CausalJointCapabilityExpansion.Limits limits) {
            Objects.requireNonNull(declaration);Objects.requireNonNull(limits);
            if(!declaration.requiresWater())throw new IllegalArgumentException("Inactive hydraulic feedback is not a saved surface responsibility");
            var i=jointCapabilities(manifest,declaration,limits.perAttempt());
            return new Inputs(i.geology,i.epoch,i.approvalEpoch,i.minimumSourcedY,i.forcing,i.evolution,i.parentLimits,
                    i.maximumSegments,i.particleLimits,i.finalWater,i.maximumCombinedWork,i.stratigraphyLimits,
                    i.spatialStratigraphyLimits,i.stockTrace,i.surfaceRouting,i.conservativeWater,i.jointSupport,
                    i.capabilitySelection,Optional.of(new HydraulicFeedbackSelection(limits.maximumHydraulicExpansions())));
        }
        public static Inputs jointCapabilitiesWithIntactRock(CausalRockComponentCompiler.Manifest manifest,
                CausalJointCapabilityCompiler.Declaration declaration,CausalJointCapabilityCompiler.Limits limits,
                CausalJointCapabilityCompiler.IntactRockLimits rockLimits) {
            return selectIntactRock(jointCapabilities(manifest,declaration,limits),rockLimits);
        }
        public static Inputs jointCapabilityFeedbackWithIntactRock(CausalRockComponentCompiler.Manifest manifest,
                CausalJointCapabilityCompiler.Declaration declaration,CausalJointCapabilityExpansion.Limits limits,
                CausalJointCapabilityCompiler.IntactRockLimits rockLimits) {
            return selectIntactRock(jointCapabilityFeedback(manifest,declaration,limits),rockLimits);
        }
        private static Inputs selectIntactRock(Inputs i,CausalJointCapabilityCompiler.IntactRockLimits limits) {
            return new Inputs(i.geology,i.epoch,i.approvalEpoch,i.minimumSourcedY,i.forcing,i.evolution,i.parentLimits,
                    i.maximumSegments,i.particleLimits,i.finalWater,i.maximumCombinedWork,i.stratigraphyLimits,
                    i.spatialStratigraphyLimits,i.stockTrace,i.surfaceRouting,i.conservativeWater,i.jointSupport,
                    i.capabilitySelection,i.hydraulicFeedback,Optional.of(limits));
        }
        /** Saved product/activation is authoritative; caller supplies only live support/exterior. */
        public CausalJointCapabilityCompiler.Outcome compileCapabilities(List<NaturalJointGeologicalSupport.Tile> supportRequest,
                                                                        CausalJointGeologicalCompiler.Exterior exterior) {
            Objects.requireNonNull(supportRequest); Objects.requireNonNull(exterior); PlanningCancellation.checkpoint();
            if(hydraulicFeedback.isPresent())throw new IllegalStateException("Saved hydraulic feedback requires compileCapabilityFeedback; single-shot dispatch is not equivalent");
            var selected = capabilitySelection.orElseThrow(() -> new IllegalStateException("Joint capability executor was not selected by this archive"));
            if(intactRock.isPresent())return CausalJointCapabilityCompiler.compileWithIntactRock(recompiledManifest(),supportRequest,exterior,
                    selected.declaration(),capabilityLimits(selected),intactRock.orElseThrow());
            return CausalJointCapabilityCompiler.compile(recompiledManifest(), supportRequest, exterior, selected.declaration(), capabilityLimits(selected));
        }
        public CausalJointCapabilityExpansion.Outcome compileCapabilityFeedback(List<NaturalJointGeologicalSupport.Tile> supportRequest,
                                                                               CausalJointGeologicalCompiler.Exterior exterior) {
            Objects.requireNonNull(supportRequest);Objects.requireNonNull(exterior);PlanningCancellation.checkpoint();
            var feedback=hydraulicFeedback.orElseThrow(()->new IllegalStateException("Hydraulic feedback executor was not selected by this archive"));
            var selected=capabilitySelection.orElseThrow();
            if(intactRock.isPresent())return CausalJointCapabilityExpansion.compileWithIntactRock(recompiledManifest(),supportRequest,exterior,
                    selected.declaration(),new CausalJointCapabilityExpansion.Limits(capabilityLimits(selected),feedback.maximumExpansions()),intactRock.orElseThrow());
            return CausalJointCapabilityExpansion.compile(recompiledManifest(),supportRequest,exterior,selected.declaration(),
                    new CausalJointCapabilityExpansion.Limits(capabilityLimits(selected),feedback.maximumExpansions()));
        }
        private CausalJointCapabilityCompiler.Limits capabilityLimits(CapabilitySelection selected) {
            var joint = jointSupport.orElseThrow();
            // These inactive placeholders are never serialized or included in the surface recipe.
            var water = conservativeWater.orElseGet(() -> new CausalConservativeWaterCompiler.Limits(selected.roof(),
                    new SparseConservativeHydraulicDomain.Limits(1, 1, 128, 1), new SparseExactHydraulicTopology.Limits(1, 1),
                    new SparseExactBasinStorage.Limits(1, 1, 1), new SparseConservativeBasinWater.Limits(1, 1, 0, 1)));
            return new CausalJointCapabilityCompiler.Limits(new CausalJointGeologicalCompiler.Limits(joint.limits(),
                    joint.maximumExpansions(), stratigraphyLimits.orElseThrow(), spatialStratigraphyLimits.orElseThrow(), water), selected.graph());
        }
        /** Live support and both exterior witness kinds are obligations, not saved intrinsic inputs. */
        public CausalJointGeologicalCompiler.Outcome compileJoint(List<NaturalJointGeologicalSupport.Tile> supportRequest,
                                                                 CausalJointGeologicalCompiler.Exterior exterior) {
            Objects.requireNonNull(supportRequest); Objects.requireNonNull(exterior); PlanningCancellation.checkpoint();
            if (capabilitySelection.isPresent()) throw new IllegalStateException("Saved capability selection requires compileCapabilities; fixed joint dispatch is not equivalent");
            var joint = jointSupport.orElseThrow(() -> new IllegalStateException("Joint geological executor was not selected by this archive"));
            var limits = new CausalJointGeologicalCompiler.Limits(joint.limits(), joint.maximumExpansions(),
                    stratigraphyLimits.orElseThrow(), spatialStratigraphyLimits.orElseThrow(), conservativeWater.orElseThrow());
            return CausalJointGeologicalCompiler.compile(recompiledManifest(), supportRequest, exterior, limits);
        }
        /** Explicit first gate only. prepare/finish must still solve actual exterior/physical obligations. */
        public CausalRockComponentCompiler.Manifest recompileGeology() {
            if (stratigraphyLimits.isPresent()) throw new IllegalStateException("Selected source law requires Inputs.prepare; do not downgrade to legacy manifest dispatch");
            return recompiledManifest();
        }
        /** Explicit dispatch with live exterior. Decoding never executes this. */
        public CausalRockComponentCompiler.Prepared prepare(StagedMetrePatch.Bounds supportRequest, CausalWetCompiler.Exterior exterior) {
            Objects.requireNonNull(supportRequest); Objects.requireNonNull(exterior); PlanningCancellation.checkpoint();
            if (capabilitySelection.isPresent()) throw new IllegalStateException("Saved capability selection requires compileCapabilities; rectangular dispatch is not equivalent");
            if (jointSupport.isPresent()) throw new IllegalStateException("Joint geological selection requires compileJoint; rectangular dispatch is not equivalent");
            var manifest = recompiledManifest();
            if (conservativeWater.isPresent())
                return CausalRockComponentCompiler.preparePrimalConservativeWater(manifest, supportRequest, exterior,
                        stratigraphyLimits.orElseThrow(), spatialStratigraphyLimits.orElseThrow(), conservativeWater.orElseThrow());
            if (surfaceRouting == SurfaceRouting.PRIMAL_TRIANGLE_EDGES)
                return CausalRockComponentCompiler.preparePrimalSpatialStock(manifest, supportRequest, exterior,
                        stratigraphyLimits.orElseThrow(), spatialStratigraphyLimits.orElseThrow());
            if (stockTrace) return CausalRockComponentCompiler.prepareSpatialStock(manifest, supportRequest, exterior,
                    stratigraphyLimits.orElseThrow(), spatialStratigraphyLimits.orElseThrow());
            if (spatialStratigraphyLimits.isPresent()) return CausalRockComponentCompiler.prepareSpatialStratified(manifest, supportRequest, exterior,
                    stratigraphyLimits.orElseThrow(), spatialStratigraphyLimits.orElseThrow());
            return stratigraphyLimits.isPresent()
                    ? CausalRockComponentCompiler.prepareSurfaceStratified(manifest, supportRequest, exterior, stratigraphyLimits.orElseThrow())
                    : CausalRockComponentCompiler.prepare(manifest, supportRequest, exterior);
        }
        private CausalRockComponentCompiler.Manifest recompiledManifest() {
            PlanningCancellation.checkpoint();
            var program = CausalDryCompiler.compile(geology);
            var result = new CausalRockComponentCompiler.Manifest(program, epoch, approvalEpoch, minimumSourcedY, forcing,
                    evolution, parentLimits, maximumSegments, particleLimits, finalWater, maximumCombinedWork);
            PlanningCancellation.checkpoint();
            return result;
        }
    }

    public static byte[] write(Inputs inputs) {
        Objects.requireNonNull(inputs); PlanningCancellation.checkpoint();
        var bytes = new BoundedBytes();
        try (var out = new DataOutputStream(bytes)) {
            boolean stratified = inputs.stratigraphyLimits().isPresent();
            boolean spatial = inputs.spatialStratigraphyLimits().isPresent();
            boolean primal = inputs.surfaceRouting() == SurfaceRouting.PRIMAL_TRIANGLE_EDGES;
            boolean conservative = inputs.conservativeWater().isPresent();
            boolean joint = inputs.jointSupport().isPresent();
            boolean capabilities = inputs.capabilitySelection().isPresent();
            boolean feedback = inputs.hydraulicFeedback().isPresent();
            boolean intact = inputs.intactRock().isPresent();
            var versions = capabilities ? capabilityVersions(conservative,feedback,intact) : versions(stratified, spatial, inputs.stockTrace(), inputs.surfaceRouting(), conservative, joint);
            out.writeInt(MAGIC); out.writeInt(intact ? JOINT_INTACT_ROCK_FORMAT : feedback ? JOINT_CAPABILITY_FEEDBACK_FORMAT : capabilities ? JOINT_CAPABILITY_FORMAT : joint ? JOINT_GEOLOGICAL_FORMAT : conservative ? CONSERVATIVE_WATER_FORMAT : primal ? PRIMAL_STOCK_FORMAT : inputs.stockTrace() ? SPATIAL_STOCK_FORMAT : spatial ? SPATIAL_STRATIFIED_FORMAT : stratified ? STRATIFIED_FORMAT : FORMAT);
            if (capabilities) capabilitySelection(out, inputs.capabilitySelection().orElseThrow());
            if(intact)out.writeBoolean(feedback);
            if(feedback)out.writeInt(inputs.hydraulicFeedback().orElseThrow().maximumExpansions());
            if(intact) {
                var r=inputs.intactRock().orElseThrow();out.writeLong(r.maximumMaterialWork());out.writeLong(r.maximumCubePreparationWork());
            }
            out.writeInt(versions.size());
            for (String version : versions) text(out, version);
            byte[] geology = CausalDryDeclarationArchive.write(inputs.geology());
            out.writeInt(geology.length); out.write(geology);
            text(out, inputs.epoch()); out.writeLong(inputs.approvalEpoch()); out.writeDouble(inputs.minimumSourcedY());
            var f = inputs.forcing();
            out.writeDouble(f.rainfallMetresPerYear()); out.writeDouble(f.runoffFraction()); out.writeDouble(f.sedimentPorosity());
            var p = f.parameters();
            out.writeDouble(p.diffusivitySquareMetresPerYear()); out.writeDouble(p.streamErodibility());
            out.writeDouble(p.transportConcentration()); out.writeDouble(p.minimumChannelDischargeCubicMetresPerSecond());
            var plan = inputs.evolution();
            out.writeInt(count(plan.epochs().size(), 4096));
            for (var epoch : plan.epochs()) {
                PlanningCancellation.checkpoint();
                text(out, epoch.id()); out.writeDouble(epoch.durationYears()); out.writeDouble(epoch.rainfallMultiplier());
                out.writeInt(epoch.processes().size());
                for (var process : SparseLandscapeEvolution.Process.values())
                    if (epoch.processes().contains(process)) text(out, process.name());
            }
            var l = plan.limits();
            out.writeInt(l.maximumNodes()); out.writeInt(l.maximumEdges()); out.writeInt(l.maximumSteps()); out.writeLong(l.maximumWork());
            out.writeDouble(l.maximumStepYears()); out.writeDouble(l.minimumStepYears()); out.writeDouble(l.cflFraction());
            out.writeDouble(l.relativeBalanceTolerance());
            var parent = inputs.parentLimits();
            out.writeInt(parent.spacingMetres()); out.writeInt(parent.maximumNodes()); out.writeLong(parent.maximumWork());
            out.writeInt(parent.maximumExpansions()); out.writeInt(inputs.maximumSegments());
            if (stratified) {
                var s = inputs.stratigraphyLimits().orElseThrow();
                out.writeInt(s.maximumNodes()); out.writeInt(s.maximumLayers()); out.writeInt(s.maximumComponents()); out.writeLong(s.maximumWork());
            } else {
                out.writeInt(inputs.particleLimits().maximumComponents()); out.writeLong(inputs.particleLimits().maximumWork());
            }
            if (spatial) {
                var s = inputs.spatialStratigraphyLimits().orElseThrow();
                out.writeInt(s.maximumNodes()); out.writeInt(s.maximumLayers()); out.writeInt(s.maximumEntries()); out.writeLong(s.maximumWork());
            }
            out.writeBoolean(inputs.finalWater().isPresent());
            if (inputs.finalWater().isPresent()) {
                var w = inputs.finalWater().orElseThrow();
                out.writeInt(w.maximumNodes()); out.writeInt(w.maximumTriangles()); out.writeLong(w.maximumWork());
                out.writeInt(w.maximumHeadIterations()); out.writeDouble(w.relativeVolumeTolerance()); out.writeDouble(w.maximumHeadMetres());
            }
            out.writeLong(inputs.maximumCombinedWork());
            if (conservative) waterLimits(out, inputs.conservativeWater().orElseThrow());
            if (joint) {
                var selection = inputs.jointSupport().orElseThrow(); var s = selection.limits();
                out.writeInt(s.maximumTiles()); out.writeInt(s.maximumSquares()); out.writeInt(s.maximumNodes());
                out.writeInt(s.maximumSegments()); out.writeLong(s.maximumWork()); out.writeInt(selection.maximumExpansions());
            }
        } catch (IOException failure) { throw new IllegalArgumentException("Cannot encode shared manifest inputs", failure); }
        PlanningCancellation.checkpoint(); return bytes.toByteArray();
    }

    public static Inputs read(byte[] encoded) {
        Objects.requireNonNull(encoded); PlanningCancellation.checkpoint();
        if (encoded.length > MAX_BYTES) throw new IllegalArgumentException("Shared archive exceeds byte admission");
        try (var in = new DataInputStream(new ByteArrayInputStream(encoded.clone()))) {
            if (in.readInt() != MAGIC) throw new IllegalArgumentException("Unsupported shared archive header");
            int format = in.readInt();
            if (format != FORMAT && format != STRATIFIED_FORMAT && format != SPATIAL_STRATIFIED_FORMAT && format != SPATIAL_STOCK_FORMAT && format != PRIMAL_STOCK_FORMAT && format != CONSERVATIVE_WATER_FORMAT && format != JOINT_GEOLOGICAL_FORMAT && format != JOINT_CAPABILITY_FORMAT && format != JOINT_CAPABILITY_FEEDBACK_FORMAT && format != JOINT_INTACT_ROCK_FORMAT) throw new IllegalArgumentException("Unsupported shared archive format");
            boolean intact = format == JOINT_INTACT_ROCK_FORMAT;
            boolean capabilities = format == JOINT_CAPABILITY_FORMAT || format == JOINT_CAPABILITY_FEEDBACK_FORMAT || intact;
            var selection = capabilities ? Optional.of(capabilitySelection(in)) : Optional.<CapabilitySelection>empty();
            boolean feedback = format == JOINT_CAPABILITY_FEEDBACK_FORMAT || intact && bool(in);
            var selectedFeedback = feedback ? Optional.of(new HydraulicFeedbackSelection(in.readInt())) : Optional.<HydraulicFeedbackSelection>empty();
            var selectedRock = intact ? Optional.of(new CausalJointCapabilityCompiler.IntactRockLimits(in.readLong(),in.readLong()))
                    : Optional.<CausalJointCapabilityCompiler.IntactRockLimits>empty();
            boolean joint = format == JOINT_GEOLOGICAL_FORMAT || capabilities;
            boolean conservative = format == CONSERVATIVE_WATER_FORMAT || format == JOINT_GEOLOGICAL_FORMAT
                    || selection.filter(s -> s.declaration().requiresWater()).isPresent();
            var routing = format == PRIMAL_STOCK_FORMAT || conservative || joint ? SurfaceRouting.PRIMAL_TRIANGLE_EDGES : SurfaceRouting.LEGACY_DIFFUSION_FACES;
            boolean stocks = format == SPATIAL_STOCK_FORMAT || format == PRIMAL_STOCK_FORMAT || conservative || joint;
            boolean spatial = format == SPATIAL_STRATIFIED_FORMAT || stocks;
            boolean stratified = format == STRATIFIED_FORMAT || spatial;
            var versions = capabilities ? capabilityVersions(conservative,feedback,intact) : versions(stratified, spatial, stocks, routing, conservative, joint);
            if (in.readInt() != versions.size()) throw new IllegalArgumentException("Unsupported shared archive module count");
            for (String version : versions) if (!text(in).equals(version))
                throw new IllegalArgumentException("Unsupported shared archive executor/model/module");
            int length = count(in.readInt(), CausalDryDeclarationArchive.MAX_BYTES);
            if (length > in.available()) throw new IllegalArgumentException("Truncated nested geological declaration");
            var geology = CausalDryDeclarationArchive.read(in.readNBytes(length));
            String epoch = text(in); long approval = in.readLong(); double minimum = number(in);
            var forcing = new CausalRockEvolutionCompiler.Forcing(number(in), number(in), number(in),
                    new SparseLandscapeEvolution.Parameters(number(in), number(in), number(in), number(in)));
            int epochs = count(in.readInt(), 4096);
            if (epochs == 0) throw new IllegalArgumentException("No executed evolution epochs declared");
            var history = new ArrayList<SparseLandscapeEvolution.Epoch>(epochs);
            for (int n = 0; n < epochs; n++) {
                PlanningCancellation.checkpoint();
                String id = text(in); double duration = number(in), rain = number(in);
                int processes = count(in.readInt(), SparseLandscapeEvolution.Process.values().length), last = -1;
                var selected = EnumSet.noneOf(SparseLandscapeEvolution.Process.class);
                for (int i = 0; i < processes; i++) {
                    var process = SparseLandscapeEvolution.Process.valueOf(text(in));
                    if (process.ordinal() <= last) throw new IllegalArgumentException("Unordered/duplicate process set");
                    last = process.ordinal(); selected.add(process);
                }
                history.add(new SparseLandscapeEvolution.Epoch(id, duration, rain, selected));
            }
            var limits = new SparseLandscapeEvolution.Limits(in.readInt(), in.readInt(), in.readInt(), in.readLong(),
                    number(in), number(in), number(in), number(in));
            var plan = new SparseLandscapeEvolution.Plan(history, limits);
            var parent = new NaturalSparseParentPlan.Limits(in.readInt(), in.readInt(), in.readLong(), in.readInt());
            int segments = in.readInt();
            Optional<SparseSedimentStratigraphy.Limits> strata = stratified
                    ? Optional.of(new SparseSedimentStratigraphy.Limits(in.readInt(), in.readInt(), in.readInt(), in.readLong())) : Optional.empty();
            var particle = stratified ? new SparseRockProvenance.Limits(1, 1) : new SparseRockProvenance.Limits(in.readInt(), in.readLong());
            Optional<SparseSpatialSedimentStratigraphy.Limits> spatialLimits = spatial
                    ? Optional.of(new SparseSpatialSedimentStratigraphy.Limits(in.readInt(), in.readInt(), in.readInt(), in.readLong())) : Optional.empty();
            Optional<SparseFinalHydrology.Limits> water = bool(in) ? Optional.of(new SparseFinalHydrology.Limits(
                    in.readInt(), in.readInt(), in.readLong(), in.readInt(), number(in), number(in))) : Optional.empty();
            long combinedWork = in.readLong();
            var selectedWater = conservative ? Optional.of(waterLimits(in)) : Optional.<CausalConservativeWaterCompiler.Limits>empty();
            var selectedJoint = joint ? Optional.of(new JointSupport(new NaturalJointGeologicalSupport.Limits(
                    in.readInt(), in.readInt(), in.readInt(), in.readInt(), in.readLong()), in.readInt())) : Optional.<JointSupport>empty();
            var result = new Inputs(geology, epoch, approval, minimum, forcing, plan, parent, segments, particle, water, combinedWork, strata, spatialLimits, stocks, routing, selectedWater, selectedJoint, selection, selectedFeedback,selectedRock);
            if (in.read() != -1) throw new IllegalArgumentException("Trailing shared manifest data");
            PlanningCancellation.checkpoint(); return result;
        } catch (IOException failure) { throw new IllegalArgumentException("Malformed shared manifest inputs", failure); }
    }

    private static void capabilitySelection(DataOutputStream out, CapabilitySelection selection) throws IOException {
        var declaration = selection.declaration(); var profile = declaration.activation();
        text(out, declaration.products().name()); text(out, profile.scope().id()); text(out, profile.declaredProfile());
        for (var layer : PlanningLayer.values()) {
            PlanningCancellation.checkpoint(); text(out, layer.name()); text(out, profile.state(layer).name());
        }
        out.writeInt(selection.graph().maximumNodes()); out.writeLong(selection.graph().maximumWorkUnits());
        var s = selection.roof();
        out.writeInt(s.maximumTriangles()); out.writeInt(s.maximumNodes()); out.writeInt(s.maximumLayers());
        out.writeInt(s.maximumEntries()); out.writeInt(s.maximumRationalBits()); out.writeLong(s.maximumWork());
    }
    private static CapabilitySelection capabilitySelection(DataInputStream in) throws IOException {
        var product = CausalJointCapabilityCompiler.Products.valueOf(text(in));
        String scopeId = text(in); var scope = WorldScope.fromId(scopeId);
        if (!scope.id().equals(scopeId)) throw new IllegalArgumentException("Noncanonical capability scope");
        String profile = text(in); var states = new EnumMap<PlanningLayer, LayerAvailability>(PlanningLayer.class);
        for (var layer : PlanningLayer.values()) {
            PlanningCancellation.checkpoint();
            if (!layer.name().equals(text(in))) throw new IllegalArgumentException("Missing, duplicate or unordered saved layer");
            states.put(layer, LayerAvailability.valueOf(text(in)));
        }
        var graph = new PlanningWorkGraph.Limits(in.readInt(), in.readLong());
        var roof = new SparseSedimentStockProjection.Limits(in.readInt(), in.readInt(), in.readInt(), in.readInt(), in.readInt(), in.readLong());
        return new CapabilitySelection(new CausalJointCapabilityCompiler.Declaration(product, ActivationProfile.resolved(scope, profile, states)), graph, roof);
    }

    private static void waterLimits(DataOutputStream out, CausalConservativeWaterCompiler.Limits l) throws IOException {
        var s=l.sediment(); out.writeInt(s.maximumTriangles()); out.writeInt(s.maximumNodes()); out.writeInt(s.maximumLayers());
        out.writeInt(s.maximumEntries()); out.writeInt(s.maximumRationalBits()); out.writeLong(s.maximumWork());
        var d=l.domain(); out.writeInt(d.maximumNodes()); out.writeInt(d.maximumTriangles()); out.writeInt(d.maximumRationalBits()); out.writeLong(d.maximumWork());
        var t=l.topology(); out.writeInt(t.maximumBasins()); out.writeLong(t.maximumWork());
        var c=l.storage(); out.writeInt(c.maximumBasins()); out.writeInt(c.maximumTriangles()); out.writeLong(c.maximumWork());
        var a=l.allocation(); out.writeInt(a.maximumBasins()); out.writeInt(a.maximumPools()); out.writeInt(a.maximumRefinements()); out.writeLong(a.maximumWork());
    }
    private static CausalConservativeWaterCompiler.Limits waterLimits(DataInputStream in) throws IOException {
        return new CausalConservativeWaterCompiler.Limits(
                new SparseSedimentStockProjection.Limits(in.readInt(),in.readInt(),in.readInt(),in.readInt(),in.readInt(),in.readLong()),
                new SparseConservativeHydraulicDomain.Limits(in.readInt(),in.readInt(),in.readInt(),in.readLong()),
                new SparseExactHydraulicTopology.Limits(in.readInt(),in.readLong()),
                new SparseExactBasinStorage.Limits(in.readInt(),in.readInt(),in.readLong()),
                new SparseConservativeBasinWater.Limits(in.readInt(),in.readInt(),in.readInt(),in.readLong()));
    }

    private static int count(int n, int maximum) {
        if (n < 0 || n > maximum) throw new IllegalArgumentException("Shared archive count exceeds admission");
        return n;
    }
    private static double number(DataInputStream in) throws IOException {
        double n = in.readDouble();
        if (!Double.isFinite(n)) throw new IllegalArgumentException("Nonfinite shared archive input");
        return n;
    }
    private static boolean bool(DataInputStream in) throws IOException {
        int value = in.readUnsignedByte();
        if (value > 1) throw new IllegalArgumentException("Noncanonical stage activation");
        return value == 1;
    }
    private static void text(DataOutputStream out, String value) throws IOException {
        if (value.isBlank() || value.length() > MAX_TEXT) throw new IllegalArgumentException("Shared archive text exceeds admission");
        var bytes = StandardCharsets.UTF_8.newEncoder().onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT).encode(CharBuffer.wrap(value));
        if (bytes.remaining() > MAX_TEXT) throw new IllegalArgumentException("Shared archive UTF8 exceeds admission");
        out.writeInt(bytes.remaining()); out.write(bytes.array(), bytes.position(), bytes.remaining());
    }
    private static String text(DataInputStream in) throws IOException {
        int length = count(in.readInt(), MAX_TEXT);
        if (length == 0 || length > in.available()) throw new IllegalArgumentException("Missing/truncated shared archive text");
        String value = StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(in.readNBytes(length))).toString();
        if (value.isBlank()) throw new IllegalArgumentException("Blank shared archive text");
        return value;
    }
    private static final class BoundedBytes extends ByteArrayOutputStream {
        @Override public synchronized void write(int b) { admit(1); super.write(b); }
        @Override public synchronized void write(byte[] bytes, int offset, int length) { admit(length); super.write(bytes, offset, length); }
        private void admit(int length) {
            if (length < 0 || length > MAX_BYTES - count) throw new IllegalArgumentException("Shared archive exceeds byte admission");
        }
    }
}
