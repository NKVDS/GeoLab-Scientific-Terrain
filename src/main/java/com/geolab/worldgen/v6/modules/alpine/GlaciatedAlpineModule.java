package com.geolab.worldgen.v6.modules.alpine;

import com.geolab.worldgen.geology.ScientificDepositType;
import com.geolab.worldgen.geology.ScientificRockType;
import com.geolab.worldgen.v6.core.V6DeterministicHash;
import com.geolab.worldgen.v6.core.V6WorldIdentity;
import com.geolab.worldgen.v6.mainbatch.CirqueErosion.Site;
import com.geolab.worldgen.v6.mainbatch.FrozenSituationDomain;
import com.geolab.worldgen.v6.mainbatch.TectonicSkeletonExtractor;
import com.geolab.worldgen.v6.mainbatch.TectonicSkeletonExtractor.SkeletonSample;
import com.geolab.worldgen.v6.prebatch.RegionalLandscape;
import com.geolab.worldgen.v6.modules.alpine.AlpineMicroforms.PondCandidate;
import com.geolab.worldgen.v6.modules.alpine.AlpineMicroforms.PondLayout;
import com.geolab.worldgen.v6.modules.alpine.AlpineMicroforms.PondSurface;
import com.geolab.worldgen.v6.spi.BoundaryPortContract;
import com.geolab.worldgen.v6.spi.BoundaryPortContract.BaseLevelRegime;
import com.geolab.worldgen.v6.spi.BoundaryPortContract.ElevationGradePort;
import com.geolab.worldgen.v6.spi.BoundaryPortContract.GrainClass;
import com.geolab.worldgen.v6.spi.BoundaryPortContract.HydroCryoPhase;
import com.geolab.worldgen.v6.spi.BoundaryPortContract.HydroCryoPhasePort;
import com.geolab.worldgen.v6.spi.BoundaryPortContract.PortAcceptanceSpec;
import com.geolab.worldgen.v6.spi.BoundaryPortContract.PortState;
import com.geolab.worldgen.v6.spi.BoundaryPortContract.SedimentCargoPort;
import com.geolab.worldgen.v6.spi.CausalDomainEnvelope;
import com.geolab.worldgen.v6.spi.CheckerRuleRegistry;
import com.geolab.worldgen.v6.spi.CheckerRuleRegistry.AdjustmentDirective;
import com.geolab.worldgen.v6.spi.CheckerRuleRegistry.Violation;
import com.geolab.worldgen.v6.spi.CompiledJudgmentTree;
import com.geolab.worldgen.v6.spi.CompiledJudgmentTree.GuardedRule;
import com.geolab.worldgen.v6.spi.ContactTransitionOperators;
import com.geolab.worldgen.v6.spi.FoundationFieldBus;
import com.geolab.worldgen.v6.spi.MacroLandformModule;
import com.geolab.worldgen.v6.spi.V6ColumnProfile;
import com.geolab.worldgen.v6.spi.V6ColumnProfile.IcePhase;
import com.geolab.worldgen.v6.spi.V6ColumnProfile.SurfaceWaterKind;
import com.geolab.worldgen.v6.spi.LithologyProvenanceVector;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicReferenceArray;

/**
 * Phase-1 Deliverable Landform System Module: {@code geolab:glaciated_alpine}.
 *
 * <p>Implements 100% lossless O(1) modular isolation (zero imports of any sibling landform module),
 * an exhaustive 24-leaf Situation &amp; Edge-Case Judgment Tree, and single-pass continuous
 * parametric 3D synthesis with upstream provenance inheritance and zero time-stepping PDE loops.</p>
 */
public final class GlaciatedAlpineModule implements MacroLandformModule {
    public static final String ID = V6WorldIdentity.GLACIATED_ALPINE_ID;
    private static final PortAcceptanceSpec CHANNEL_ACCEPTANCE = new PortAcceptanceSpec(ID, 0.0, 1.80, 450.0,
            BoundaryPortContract.maskOf(HydroCryoPhase.COLD_CHANNEL_RUNOFF),
            BoundaryPortContract.maskOf(GrainClass.COARSE_BRAIDED_GRAVEL),
            BoundaryPortContract.maskOf(BaseLevelRegime.GLACIAL_VALLEY_FLOOR, BaseLevelRegime.PIEDMONT_TRANSITION_BREAK));

    public record AlpinePointContext(
            int worldX,
            int worldZ,
            FoundationFieldBus.CrustSample crust,
            FoundationFieldBus.TectonicStressSample stress,
            FoundationFieldBus.MagmaIntrusionSample magma,
            FoundationFieldBus.GeothermalSample geothermal,
            FoundationFieldBus.Lithology3DSample summitLitho,
            FoundationFieldBus.Lithology3DSample bedLitho,
            FoundationFieldBus.PlanetaryClimateSample climate,
            double localElaM,
            SkeletonSample skel,
            double rawBedElevationM
    ) {
        public boolean isAboveEla() {
            return rawBedElevationM >= localElaM;
        }

        public boolean isAridRegime() {
            return climate.moistureIndexIm() < -25.0;
        }

        public double structuralAsymmetry() {
            return stress.thrustProximity();
        }
    }

    private static final CompiledJudgmentTree<AlpinePointContext, AlpineSituation> SITUATION_TREE =
            buildSituationJudgmentTree(false);
    private static final CompiledJudgmentTree<AlpinePointContext, AlpineSituation> REVISED_SITUATION_TREE =
            buildSituationJudgmentTree(true);
    private static final CompiledJudgmentTree<AlpinePointContext, AlpineSituation> CATCHMENT_TREE =
            buildSituationJudgmentTree(true,true);

    private static final List<String> DECLARED_SITUATIONS = Arrays.stream(AlpineSituation.values())
            .map(AlpineSituation::situationId)
            .toList();

    @Override
    public String moduleId() {
        return ID;
    }

    @Override
    public String displayNameZh() {
        return "高山高寒综合区域";
    }

    @Override
    public String displayNameEn() {
        return "High mountain and cold alpine landscapes";
    }

    @Override
    public CausalDomainEnvelope designatedEnvelopeFor(String thermalCode, String moistureClass, String mountainSkeleton) {
        // Exact geophysical & elevation envelopes from docs/v6/06-PHASE1-GLACIATED-ALPINE-SYSTEM-SPEC.md §1,
        // keeping maxSummitEnvelopeM <= 4960m (World Y <= 3936 <= 4000) without any tanh summit flattening.
        double skeletonLiftM = ("ELEVATED_ALPINE_PLATEAU".equalsIgnoreCase(mountainSkeleton)
                || "BROAD_OROGENIC_BELT".equalsIgnoreCase(mountainSkeleton)) ? 220.0 : 0.0;

        return switch (thermalCode == null ? "Dc" : thermalCode.trim()) {
            case "A" -> new CausalDomainEnvelope(ID, "A", 60.0, 74.0,
                    3350.0, 4120.0, 3100.0, 4960.0, 4620.0, true);
            case "B" -> new CausalDomainEnvelope(ID, "B", 54.0, 68.0,
                    2700.0, 3920.0, 2400.0, 4920.0, 4550.0, true);
            case "C" -> new CausalDomainEnvelope(ID, "C", 54.0, 68.0,
                    2650.0, 3880.0, 2350.0, 4920.0, 4180.0, true);
            case "Do" -> new CausalDomainEnvelope(ID, "Do", 45.0, 58.0,
                    1650.0 + skeletonLiftM * 0.5, 2950.0 + skeletonLiftM * 0.5,
                    1350.0, 4280.0, 2720.0, true);
            case "E" -> new CausalDomainEnvelope(ID, "E", 40.0, 52.0,
                    950.0 + skeletonLiftM * 0.4, 2150.0 + skeletonLiftM * 0.4,
                    720.0, 3480.0, 2050.0, true);
            case "F" -> new CausalDomainEnvelope(ID, "F", 37.0, 46.0,
                    450.0, 1450.0, 260.0, 2580.0, 1080.0, true);
            default -> new CausalDomainEnvelope(ID, "Dc", 48.0, 62.0,
                    2050.0 + skeletonLiftM, 3320.0 + skeletonLiftM * 0.6,
                    1750.0, 4580.0, 3520.0, true);
        };
    }

    @Override
    public double macroSuitabilityScore(FoundationFieldBus fieldBus, int worldX, int worldZ) {
        var crust = fieldBus.crustAt(worldX, worldZ);
        double ela = fieldBus.localElaElevationM(worldX, worldZ);
        double potentialSummit = crust.isostaticBaseElevationM() + 1250.0;
        double crustScore = V6DeterministicHash.smoothRamp(36.0, 52.0, crust.thicknessKm());
        double nivalScore = V6DeterministicHash.smoothRamp(-150.0, 500.0, potentialSummit - ela);
        return crustScore * nivalScore;
    }

    @Override
    public PortAcceptanceSpec systemEntryAcceptance() {
        // A local witness can be a flat basin floor. Directed water connections
        // are checked separately for a strictly descending hydraulic grade.
        return new PortAcceptanceSpec(
                ID,
                0.0,
                1.80,
                450.0,
                BoundaryPortContract.maskOf(
                        HydroCryoPhase.SOLID_ACTIVE_ICE,
                        HydroCryoPhase.ABLATING_ICE_MELTWATER_MIX,
                        HydroCryoPhase.COLD_CHANNEL_RUNOFF,
                        HydroCryoPhase.DRY_EPHEMERAL,
                        HydroCryoPhase.STANDING_WATER_BODY),
                BoundaryPortContract.maskOf(
                        GrainClass.BEDROCK_MONOLITH,
                        GrainClass.ANGULAR_BOULDER_TALUS,
                        GrainClass.DIAMICTON_TILL,
                        GrainClass.COARSE_BRAIDED_GRAVEL),
                BoundaryPortContract.maskOf(
                        BaseLevelRegime.OROGENIC_HIGH_RELIEF,
                        BaseLevelRegime.GLACIAL_VALLEY_FLOOR,
                        BaseLevelRegime.PIEDMONT_TRANSITION_BREAK)
        );
    }

    @Override
    public int manifestRootCount() { return AlpineSituation.ROOT_COUNT; }

    @Override
    public List<String> declaredSituationIds() {
        return DECLARED_SITUATIONS;
    }

    public static CompiledJudgmentTree<AlpinePointContext, AlpineSituation> situationTree() {
        return SITUATION_TREE;
    }

    @Override
    public DomainSynthesizer createSynthesizer(V6WorldIdentity worldIdentity) {
        return new AlpineDomainSynthesizer(worldIdentity);
    }

    private static final List<CheckerRuleRegistry.MainCheckRule<V6ColumnProfile>> COLUMN_CHECK_RULES =
            List.of((col, sink) -> {
            // Geothermal consistency rule specific to semi-ablated/active alpine glaciers:
            // Where Q_geo >= 115 mW/m^2, thick cold-based DENSE_GLACIER_CORE (> 18m) without basal melt/ablation is unscientific.
            if (col.geothermalFluxMwM2() >= 115.0
                    && col.icePhase() == IcePhase.DENSE_GLACIER_CORE
                    && col.iceThicknessBlocks() > 18) {
                sink.add(new Violation(
                        "MC-03-ALPINE-GEOTHERMAL-COLD-ICE-CLASH",
                        col.situationId(),
                        col.worldX(),
                        col.worldZ(),
                        "High geothermal flux (" + String.format("%.1f", col.geothermalFluxMwM2())
                                + " mW/m^2) contradicts thick cold-based dense glacier core",
                        AdjustmentDirective.FORCE_THERMAL_ABLATION_REGIME
                ));
            }
        });

    @Override
    public List<CheckerRuleRegistry.MainCheckRule<V6ColumnProfile>> moduleColumnCheckRules() {
        return COLUMN_CHECK_RULES;
    }

    private static CompiledJudgmentTree<AlpinePointContext, AlpineSituation> buildSituationJudgmentTree(boolean revisedTerrain) {
        return buildSituationJudgmentTree(revisedTerrain,false);
    }

    private static double crownReach(AlpinePointContext c) {
        var s=c.skel();
        double support=V6DeterministicHash.smoothRamp(70,240,c.summitLitho().ucsMpa());
        double opening=Math.max(1,s.cirqueOuterReachM())/Math.sqrt(Math.max(1,s.multiCirqueFacetCount()));
        double scour=s.region().inheritedScour();
        double shoulder=1+0.21*Math.cos(s.aspectAngleRad()-c.stress().jointStrikeRad())*c.structuralAsymmetry();
        return opening*(0.27+0.21*support)*(1-0.39*scour)*shoulder;
    }

    private static CompiledJudgmentTree<AlpinePointContext, AlpineSituation> buildSituationJudgmentTree(
            boolean revisedTerrain,boolean catchments) {
        // --- Subsystem 1 Leaves: Summits & Crests ---
        var broadCapLeaf = CompiledJudgmentTree.<AlpinePointContext, AlpineSituation>leaf(
                "MG-ALPINE-SUMMIT-BROAD-CAP", AlpineSituation.LOW_GLACIATION_BROAD_SUMMIT_CAP);
        var monolithHornLeaf = CompiledJudgmentTree.<AlpinePointContext, AlpineSituation>leaf(
                "MG-ALPINE-HORN-MONOLITH", AlpineSituation.TALL_NARROW_MONOLITH_HORN);
        var skewedHornLeaf = CompiledJudgmentTree.<AlpinePointContext, AlpineSituation>leaf(
                "MG-ALPINE-HORN-ASYMMETRIC", AlpineSituation.ASYMMETRIC_SKEWED_HORN);
        var stockyHornLeaf = CompiledJudgmentTree.<AlpinePointContext, AlpineSituation>leaf(
                "MG-ALPINE-HORN-STOCKY", AlpineSituation.LOW_STOCKY_POLYHEDRAL_HORN);
        var symmetricHornLeaf = CompiledJudgmentTree.<AlpinePointContext, AlpineSituation>leaf(
                "MG-ALPINE-HORN-SYMMETRIC", AlpineSituation.SYMMETRIC_PYRAMIDAL_HORN);

        var colSaddleLeaf = CompiledJudgmentTree.<AlpinePointContext, AlpineSituation>leaf(
                "MG-ALPINE-CREST-COL-SADDLE", AlpineSituation.GLACIAL_COL_SADDLE);
        var knifeAreteLeaf = CompiledJudgmentTree.<AlpinePointContext, AlpineSituation>leaf(
                "MG-ALPINE-CREST-KNIFE-ARETE", AlpineSituation.KNIFE_EDGED_ARETE);
        var asymRidgeLeaf = CompiledJudgmentTree.<AlpinePointContext, AlpineSituation>leaf(
                "MG-ALPINE-CREST-ASYMMETRIC-RIDGE", AlpineSituation.ASYMMETRIC_STRUCTURAL_RIDGE);

        var summitSubtree = CompiledJudgmentTree.priorityGroup(
                "MG-GROUP-SUMMIT-HORN-VARIANTS",
                List.of(
                        new GuardedRule<>("EDGE-BROAD-CAPROCK", 100,
                                c -> c.skel().multiCirqueFacetCount() <= 2
                                        || (c.summitLitho().beddingDipDeg() < 16.5 && c.skel().supraElaIceSupply() < 0.55),
                                broadCapLeaf),
                        new GuardedRule<>("EDGE-MONOLITH-TOWER", 85,
                                c -> c.summitLitho().ucsMpa() >= 200.0 && c.stress().jointDipDeg() >= 68.0,
                                monolithHornLeaf),
                        new GuardedRule<>("HORN-ASYMMETRIC-SKEWED", 70,
                                c -> c.structuralAsymmetry() >= 0.62,
                                skewedHornLeaf),
                        new GuardedRule<>("HORN-LOW-STOCKY", 55,
                                c -> c.summitLitho().ucsMpa() < 115.0,
                                stockyHornLeaf)
                ),
                symmetricHornLeaf
        );

        var crestSubtree = CompiledJudgmentTree.softThresholdBranch(
                "MG-BRANCH-COL-SADDLE",
                c -> c.skel().colSaddleAffinity() - 0.52,
                0.08,
                colSaddleLeaf,
                CompiledJudgmentTree.softThresholdBranch(
                        "MG-BRANCH-ARETE-VS-ASYM-RIDGE",
                        c -> 0.58 - c.structuralAsymmetry(),
                        0.08,
                        knifeAreteLeaf,
                        asymRidgeLeaf
                )
        );

        // --- Subsystem 2 Leaves: Cirque Headwaters ---
        var hangingCirqueLeaf = CompiledJudgmentTree.<AlpinePointContext, AlpineSituation>leaf(
                "MG-ALPINE-CIRQUE-HANGING", AlpineSituation.HANGING_SIDE_CIRQUE);
        var firnCirqueLeaf = CompiledJudgmentTree.<AlpinePointContext, AlpineSituation>leaf(
                "MG-ALPINE-CIRQUE-FIRN", AlpineSituation.ACCUMULATION_FIRN_CIRQUE);
        var tarnCirqueLeaf = CompiledJudgmentTree.<AlpinePointContext, AlpineSituation>leaf(
                "MG-ALPINE-CIRQUE-TARN", AlpineSituation.OVERDEEPENED_TARN_CIRQUE);
        var dryPermeableCirqueLeaf = CompiledJudgmentTree.<AlpinePointContext, AlpineSituation>leaf(
                "MG-ALPINE-CIRQUE-PERMEABLE-DRY", AlpineSituation.BREACHED_OR_PERMEABLE_DRY_CIRQUE);

        var cirqueSubtree = CompiledJudgmentTree.priorityGroup(
                "MG-GROUP-CIRQUE-HEADWATERS",
                List.of(
                        new GuardedRule<>("CIRQUE-HANGING-SIDE", 90,
                                c -> c.skel().hangingTributaryAffinity() >= 0.45 && c.skel().distToSummitM() < 140.0,
                                hangingCirqueLeaf),
                        new GuardedRule<>("CIRQUE-SUPRA-ELA-FIRN", 75,
                                c -> c.rawBedElevationM() >= c.localElaM() - 45.0 && !c.isAridRegime(),
                                firnCirqueLeaf),
                        new GuardedRule<>("CIRQUE-KARST-OR-ARID-DRY", 60,
                                c -> !c.skel().cirqueTarnEligible() || c.isAridRegime()
                                        || c.bedLitho().rockType() == ScientificRockType.LIMESTONE,
                                dryPermeableCirqueLeaf)
                ),
                tarnCirqueLeaf
        );

        // --- Subsystem 3, 4, 5, 6: Valley Glaciers, Semi-Ablated Variants, Troughs, Moraines & Outwash ---
        var geothermalCollapsingGlacierLeaf = CompiledJudgmentTree.<AlpinePointContext, AlpineSituation>leaf(
                "MG-ALPINE-GLACIER-GEOTHERMAL-COLLAPSE", AlpineSituation.GEOTHERMAL_ENHANCED_COLLAPSING_GLACIER);
        var activeTrunkGlacierLeaf = CompiledJudgmentTree.<AlpinePointContext, AlpineSituation>leaf(
                "MG-ALPINE-GLACIER-ACTIVE-TRUNK", AlpineSituation.ACTIVE_VALLEY_GLACIER_TRUNK);
        var debrisSemiAblatedLeaf = CompiledJudgmentTree.<AlpinePointContext, AlpineSituation>leaf(
                "MG-ALPINE-GLACIER-DEBRIS-SEMI-ABLATED", AlpineSituation.DEBRIS_MANTLED_SEMI_ABLATED_GLACIER);
        var cleanAblationTongueLeaf = CompiledJudgmentTree.<AlpinePointContext, AlpineSituation>leaf(
                "MG-ALPINE-GLACIER-CLEAN-ABLATION", AlpineSituation.CLEAN_RETREATING_ABLATION_TONGUE);

        var hangingMouthLeaf = CompiledJudgmentTree.<AlpinePointContext, AlpineSituation>leaf(
                "MG-ALPINE-TROUGH-HANGING-MOUTH", AlpineSituation.HANGING_TRIBUTARY_MOUTH);
        var steppedRiegelLeaf = CompiledJudgmentTree.<AlpinePointContext, AlpineSituation>leaf(
                "MG-ALPINE-TROUGH-STEPPED-RIEGEL", AlpineSituation.STEPPED_RIEGEL_AND_PATERNOSTER_BASINS);
        var parabolicTroughLeaf = CompiledJudgmentTree.<AlpinePointContext, AlpineSituation>leaf(
                "MG-ALPINE-TROUGH-PARABOLIC-U", AlpineSituation.PARABOLIC_U_TROUGH);

        var terminalMoraineLeaf = CompiledJudgmentTree.<AlpinePointContext, AlpineSituation>leaf(
                "MG-ALPINE-MORAINE-TERMINAL-LOOP", AlpineSituation.TERMINAL_AND_RECESSIONAL_MORAINE_LOOPS);
        var talusApronLeaf = CompiledJudgmentTree.<AlpinePointContext, AlpineSituation>leaf(
                "MG-ALPINE-DEBRIS-TALUS-APRON", AlpineSituation.TALUS_CONES_AND_COLLUVIAL_APRONS);
        var rockGlacierLeaf = CompiledJudgmentTree.<AlpinePointContext, AlpineSituation>leaf(
                "MG-ALPINE-DEBRIS-ROCK-GLACIER", AlpineSituation.RELICT_ROCK_GLACIER_TONGUE);

        var antecedentGorgeLeaf = CompiledJudgmentTree.<AlpinePointContext, AlpineSituation>leaf(
                "MG-ALPINE-OUTLET-ANTECEDENT-GORGE", AlpineSituation.ALPINE_ANTECEDENT_GORGE_OUTLET);
        var braidedOutwashLeaf = CompiledJudgmentTree.<AlpinePointContext, AlpineSituation>leaf(
                "MG-ALPINE-OUTLET-BRAIDED-OUTWASH", AlpineSituation.PROGLACIAL_BRAIDED_OUTWASH_HEAD);

        // Proglacial outlet margin (longitudinalProgress >= 0.84)
        var proglacialSubtree = CompiledJudgmentTree.softThresholdBranch(
                "MG-BRANCH-GORGE-VS-OUTWASH",
                c -> (c.stress().shearProximity() * 0.6 + (c.bedLitho().ucsMpa() / 250.0) * 0.5) - 0.72,
                0.06,
                antecedentGorgeLeaf,
                braidedOutwashLeaf
        );

        // Ice-occupied vs deglaciated valley corridor
        var glacierCorridorSubtree = CompiledJudgmentTree.priorityGroup(
                "MG-GROUP-GLACIER-CORRIDOR",
                List.of(
                        new GuardedRule<>("EDGE-GEOTHERMAL-COLLAPSING-GLACIER", 100,
                                c -> c.geothermal().heatFluxMwM2() >= 105.0 && c.skel().supraElaIceSupply() >= 0.22,
                                geothermalCollapsingGlacierLeaf),
                        new GuardedRule<>("EDGE-ARID-ROCK-GLACIER", 88,
                                revisedTerrain ? GlaciatedAlpineModule::hasColdShadedDebrisSupply
                                        : c -> c.isAridRegime() && c.rawBedElevationM() < c.localElaM() + 110.0,
                                rockGlacierLeaf),
                        new GuardedRule<>("GLACIER-ACTIVE-TRUNK", 75,
                                c -> c.skel().longitudinalProgress01() < (catchments
                                        ? AlpineIceContact.limits(c).front()*0.72 : 0.50)
                                        && c.rawBedElevationM() >= c.localElaM() - 360.0
                                        && c.skel().supraElaIceSupply() >= 0.35,
                                activeTrunkGlacierLeaf),
                        new GuardedRule<>("GLACIER-DEBRIS-SEMI-ABLATED", 60,
                                revisedTerrain ? c -> c.bedLitho().ucsMpa() < 155.0
                                        || (c.skel().longitudinalProgress01() >= 0.60 && c.bedLitho().ucsMpa() < 185.0)
                                        : c -> c.bedLitho().ucsMpa() < 155.0 || c.skel().longitudinalProgress01() >= 0.60,
                                debrisSemiAblatedLeaf)
                ),
                cleanAblationTongueLeaf
        );

        var deglaciatedTroughSubtree = CompiledJudgmentTree.priorityGroup(
                "MG-GROUP-DEGLACIATED-TROUGH",
                List.of(
                        new GuardedRule<>("TROUGH-HANGING-MOUTH", 92,
                                c -> c.skel().hangingTributaryAffinity() >= 0.42,
                                hangingMouthLeaf),
                        new GuardedRule<>("TROUGH-TERMINAL-MORAINE", 82,
                                catchments ? AlpineMicroforms::moraineCandidate :
                                c -> c.skel().longitudinalProgress01() >= 0.71 && c.skel().longitudinalProgress01() < 0.84,
                                terminalMoraineLeaf),
                        new GuardedRule<>("TROUGH-HARD-ROCK-RIEGEL", 70,
                                c -> c.bedLitho().ucsMpa() >= 195.0
                                        && (c.bedLitho().contactMetamorphicAureole()
                                            || c.bedLitho().rockType() == ScientificRockType.QUARTZITE
                                            || c.bedLitho().rockType() == ScientificRockType.HORNFELS),
                                steppedRiegelLeaf)
                ),
                parabolicTroughLeaf
        );

        var valleyFloorSubtree = CompiledJudgmentTree.branch(
                "MG-BRANCH-PROGLACIAL-MARGIN",
                c -> catchments ? AlpineMicroforms.outwashCandidate(c) :
                        c.skel().longitudinalProgress01() >= 0.84,
                proglacialSubtree,
                CompiledJudgmentTree.branch(
                        "MG-BRANCH-GLACIER-TONGUE-REACH",
                        c -> c.skel().longitudinalProgress01() < (catchments
                                ? AlpineIceContact.limits(c).front() : 0.71)
                                && c.skel().supraElaIceSupply() >= 0.24
                                && c.rawBedElevationM() >= c.localElaM() - 620.0,
                        glacierCorridorSubtree,
                        deglaciatedTroughSubtree
                )
        );

        // Valley wall / foot-slope talus transition vs inner trough floor
        CompiledJudgmentTree.Node<AlpinePointContext, AlpineSituation> valleyAndSlopeSubtree = CompiledJudgmentTree.softThresholdBranch(
                "MG-BRANCH-WALL-TALUS-VS-FLOOR",
                c -> (c.skel().troughCrossDistM() / Math.max(30.0, c.skel().troughHalfWidthM())) - 0.86,
                0.10,
                talusApronLeaf,
                valleyFloorSubtree
        );
        if (revisedTerrain) {
            valleyAndSlopeSubtree = CompiledJudgmentTree.priorityGroup(
                    "MG-GROUP-COLD-PERIGLACIAL-FOOTSLOPE",
                    List.of(new GuardedRule<>("EDGE-RELICT-ROCK-GLACIER-FOOTSLOPE", 100,
                            GlaciatedAlpineModule::hasColdShadedDebrisSupply, rockGlacierLeaf)),
                    valleyAndSlopeSubtree);
        }

        // Root structural partition: Summit Apex -> Connecting Arête/Col -> Cirque Amphitheatre -> Trough/Glacier/Outwash
        var root = CompiledJudgmentTree.softThresholdBranch(
                "MG-ROOT-SUMMIT-CONE",
                c -> (catchments ? crownReach(c) : 58.0) - c.skel().distToSummitM(),
                8.0,
                summitSubtree,
                CompiledJudgmentTree.softThresholdBranch(
                        "MG-ROOT-RIDGE-CREST",
                        c -> c.skel().ridgeCrestAffinity() - 0.56,
                        0.08,
                        crestSubtree,
                        CompiledJudgmentTree.softThresholdBranch(
                                "MG-ROOT-CIRQUE-AMPHITHEATRE",
                                c -> c.skel().cirqueBowlAffinity() - 0.46,
                                0.08,
                                cirqueSubtree,
                                valleyAndSlopeSubtree
                        )
                )
        );

        return new CompiledJudgmentTree<>("geolab:v6_glaciated_alpine_24_situations", root);
    }

    private static boolean hasColdShadedDebrisSupply(AlpinePointContext c) {
        if (c.climate().moistureIndexIm() >= -17.0 || c.rawBedElevationM() >= c.localElaM() + 110.0) {
            return false;
        }
        double meanLocalTempC = c.climate().meanSeaLevelTempC()
                - c.rawBedElevationM() * c.climate().lapseRateCPerM();
        double polewardAspect = -Math.signum(c.climate().latitudeDeg()) * Math.sin(c.skel().aspectAngleRad());
        double cross = c.skel().troughCrossDistM() / Math.max(30.0, c.skel().troughHalfWidthM());
        double progress = c.skel().longitudinalProgress01();
        return meanLocalTempC <= 1.0 && polewardAspect >= 0.23 && cross >= 0.34 && cross <= 0.88
                && progress >= 0.18 && progress < 0.63;
    }

    /** Read the basin evaluated by a frozen domain, including its dry controls.
     * A coordinate inside a site's support need not be inside the water footprint. */
    public static java.util.Optional<AlpineCirqueBasin> basinAt(FrozenSituationDomain domain, int x, int z) {
        if (domain.synthesizer() instanceof AlpineDomainSynthesizer alpine && alpine.cirqueBasins) {
            var bus = domain.fieldBus();
            return java.util.Optional.ofNullable(alpine.basin(bus, alpine.samplePoint(bus, x, z).cirqueSite()));
        }
        return java.util.Optional.empty();
    }

    public static AlpineSlopeTransfers transfers(FrozenSituationDomain domain) {
        if (!(domain.synthesizer() instanceof AlpineDomainSynthesizer alpine) || !alpine.coupledSurface) return null;
        return alpine.transfers(domain.fieldBus());
    }

    public static boolean isBar(FrozenSituationDomain domain, int x, int z) {
        if (!(domain.synthesizer() instanceof AlpineDomainSynthesizer alpine) || !alpine.alpineReaches) return false;
        var channel = alpine.drainage(domain.fieldBus()).sampleAt(x, z, true);
        return channel != null && channel.dischargeShare() == 0;
    }

    /** Search narrow features by their frozen footprint rather than by 32 m node centres. */
    public static java.util.Set<Long> waterPoints(FrozenSituationDomain domain, int x, int z, String key) {
        var result = new java.util.TreeSet<Long>();
        if (!(domain.synthesizer() instanceof AlpineDomainSynthesizer a) || !a.watersheds) return result;
        int size = FrozenSituationDomain.CORE_SIZE_M;
        if (key.equals("braided_channel") || key.equals("gravel_bar")) {
            a.drainage(domain.fieldBus()).collectBranches(x,z,size,key.equals("gravel_bar"),result);
        } else if (key.equals("lake_outlet") || key.equals("ephemeral_bed") || key.equals("ice_covered_lake")) {
            if (key.equals("ephemeral_bed"))
                a.waterways(domain.fieldBus()).collect(x,z,size,"geolab:alpine/"+key,result);
            int step=TectonicSkeletonExtractor.NUCLEUS_GRID_M;
            for (int j=Math.floorDiv(z,step)-1;j<=Math.floorDiv(z+size-1,step)+1;j++)
                for (int i=Math.floorDiv(x,step)-1;i<=Math.floorDiv(x+size-1,step)+1;i++)
                    for (var site : TectonicSkeletonExtractor.cirquesInCell(domain.fieldBus(),i,j)) {
                        if (site.x()+82<x || site.x()-82>=x+size || site.z()+82<z || site.z()-82>=z+size) continue;
                        var basin=a.basin(domain.fieldBus(),site);
                        if (key.equals("ice_covered_lake")) {
                            if (!basin.report().iceCovered()) continue;
                            for (int px=Math.max(x,site.x()-82);px<Math.min(x+size,site.x()+83);px++)
                                for (int pz=Math.max(z,site.z()-82);pz<Math.min(z+size,site.z()+83);pz++)
                                    if (basin.wetAt(px,pz)) result.add(AlpineWaterways.key(px,pz));
                            continue;
                        }
                        for (var p:basin.report().outlet()) if (p.x()>=x && p.z()>=z && p.x()<x+size && p.z()<z+size
                                && (key.equals("lake_outlet") ? basin.outflowAt(p.x(),p.z()) : basin.washAt(p.x(),p.z())))
                            result.add(AlpineWaterways.key(p.x(),p.z()));
                    }
        } else {
            a.waterways(domain.fieldBus()).collect(x,z,size,"geolab:alpine/"+key,result);
        }
        return result;
    }

    public static AlpineWatershed.Reach runoffAt(FrozenSituationDomain domain, int x, int z) {
        if (!(domain.synthesizer() instanceof AlpineDomainSynthesizer a) || !a.watersheds) return null;
        return a.waterways(domain.fieldBus()).drainage.at(x,z);
    }

    public static AlpineRockfall.Parcel rockfallAt(FrozenSituationDomain domain, int x, int z) {
        if (!(domain.synthesizer() instanceof AlpineDomainSynthesizer a) || !a.routedSurface) return null;
        return a.rockfall(domain.fieldBus(),x,z);
    }

    static final class AlpineDomainSynthesizer implements DomainSynthesizer {
        private static final int POND_CACHE_SIZE = 64;
        private final boolean revisedTerrain;
        private final boolean alpineReaches;
        private static final int BASIN_CACHE_SIZE = 8;
        // 165^2 byte mask, at most 256 outlet samples, report and site metadata per entry.
        private static final long BASIN_CACHE_BYTES = BASIN_CACHE_SIZE * 48L * 1024;
        private final boolean sculptedCrowns;
        private final boolean cirqueBasins;
        private final boolean iceMarginSupport;
        private final boolean coupledSurface;
        private final boolean routedSurface;
        private final boolean watersheds;
        private final boolean hydrography;
        private final boolean rangeNetwork;
        private final boolean catchments;
        private final AtomicReferenceArray<SurfacePoint> surfacePoints;
        private record SurfacePoint(FoundationFieldBus bus,int x,int z,
                                    TectonicSkeletonExtractor.SampledTerrainPoint point) {}
        private static final double SNOW_SHEDDING_TAN = 1.32;

        // A structural probe may check its own thin ice. A contact probe never
        // probes further, even across a chunk boundary or inside a pond rim.
        private enum Projection { FULL, STRUCTURE, ICE_CONTACT, BEFORE_ROCKFALL, BEFORE_RUNOFF }
        private final AlpineIceContact.Profile iceProfile;
        private final BasinEntry[] basinCache;
        private int nextBasin;
        private volatile BasinEntry recentBasin;

        private record BasinEntry(FoundationFieldBus fields, Site site, AlpineCirqueBasin basin) {
            boolean matches(FoundationFieldBus bus, Site target) {
                return fields == bus && site.equals(target);
            }
        }

        private AlpineCirqueBasin basin(FoundationFieldBus bus, Site site) {
            if (site == null) return null;
            BasinEntry last = recentBasin;
            if (last != null && last.matches(bus, site)) return last.basin();
            synchronized (basinCache) {
                for (var entry : basinCache) {
                    if (entry != null && entry.matches(bus, site)) {
                        recentBasin = entry;
                        return entry.basin();
                    }
                }
                // Reads only the foundation and the raw bed. Never re-enter column synthesis.
                var entry = new BasinEntry(bus, site, AlpineCirqueBasin.resolve(bus, site));
                basinCache[nextBasin] = entry;
                nextBasin = (nextBasin + 1) % BASIN_CACHE_SIZE;
                recentBasin = entry;
                return entry.basin();
            }
        }

        private final TectonicSkeletonExtractor.Geometry geometry;
        private final AtomicReferenceArray<PondEntry> pondCache;
        private volatile DrainageEntry drainageEntry;
        private record SlopeEntry(FoundationFieldBus bus, AlpineSlopeTransfers transfers) {}
        private volatile SlopeEntry slopeEntry;
        private record HydroEntry(FoundationFieldBus bus, AlpineWaterways network) {}
        private volatile HydroEntry hydroEntry;

        private AlpineWaterways waterways(FoundationFieldBus bus) {
            var current = hydroEntry;
            if (current != null && current.bus == bus) return current.network;
            var stage = hydrography ? Projection.BEFORE_RUNOFF : Projection.BEFORE_ROCKFALL;
            AlpineWatershed.Surface base = (x,z) -> synthesizeColumn(bus,x,z,0,stage);
            var budget = new AlpineWatershed(bus,transfers(bus),base,site -> basin(bus,site));
            var network = new AlpineWaterways(bus,base,budget,hydrography);
            hydroEntry = new HydroEntry(bus,network);
            return network;
        }

        private AlpineSlopeTransfers transfers(FoundationFieldBus bus) {
            var current = slopeEntry;
            if (current != null && current.bus == bus) return current.transfers;
            var fresh = new SlopeEntry(bus, new AlpineSlopeTransfers(bus));
            slopeEntry = fresh;
            return fresh.transfers;
        }

        private record DrainageEntry(FoundationFieldBus bus, AlpineDrainage drainage) {}

        private record PondEntry(FoundationFieldBus fieldBus, PondCandidate candidate, int attempt,
                                 boolean rockBasin, PondLayout layout) {
            boolean matches(FoundationFieldBus bus, PondCandidate target, int candidateAttempt, boolean rock) {
                return fieldBus == bus && candidate.equals(target) && attempt == candidateAttempt && rockBasin == rock;
            }
        }

        AlpineDomainSynthesizer(V6WorldIdentity identity) {
            revisedTerrain = identity.usesRevisedTerrain();
            alpineReaches = identity.usesAlpineReaches();
            sculptedCrowns = identity.usesSculptedCrowns();
            cirqueBasins = identity.usesCirqueBasins();
            iceMarginSupport = identity.usesIceMarginSupport();
            coupledSurface = identity.usesAlpineSurface();
            routedSurface = identity.usesAlpineTransfers();
            watersheds = identity.usesAlpineWatersheds();
            hydrography = identity.usesHydrography();
            rangeNetwork = identity.usesRangeNetwork();
            catchments = identity.usesCatchmentJudgment();
            surfacePoints=rangeNetwork ? new AtomicReferenceArray<>(512) : null;
            iceProfile = AlpineIceContact.Profile.forWorld(identity);
            basinCache = cirqueBasins ? new BasinEntry[BASIN_CACHE_SIZE] : null;
            geometry = TectonicSkeletonExtractor.Geometry.forWorld(identity);
            pondCache = revisedTerrain ? new AtomicReferenceArray<>(POND_CACHE_SIZE) : null;
        }

        private TectonicSkeletonExtractor.SampledTerrainPoint samplePoint(FoundationFieldBus bus, int x, int z) {
            if (!rangeNetwork) return TectonicSkeletonExtractor.evaluatePoint(bus,x,z,geometry);
            int slot=(x&31)+32*(z&15);
            var cached=surfacePoints.get(slot);
            if (cached!=null && cached.bus==bus && cached.x==x && cached.z==z) return cached.point;
            var point=TectonicSkeletonExtractor.evaluatePoint(bus,x,z,geometry);
            surfacePoints.set(slot,new SurfacePoint(bus,x,z,point));
            return point;
        }

        private double sampleBedrock(FoundationFieldBus bus, int x, int z) {
            if (rangeNetwork) {
                var point=surfacePoints.get((x&31)+32*(z&15));
                if (point!=null && point.bus==bus && point.x==x && point.z==z)
                    return point.point.continuousBedrockElevationM();
            }
            return TectonicSkeletonExtractor.evaluateBedrockElevationOnly(
                    bus, x, z, geometry);
        }

        // Estimate firn retention on the scale of the bowl's ice layer. Keep the
        // original four-metre local slope for crevasses, ledges, snow and diagnostics.
        private double firnSlope(FoundationFieldBus bus, AlpinePointContext c, double local) {
            if (!iceProfile.bridged() || c.skel().cirqueBowlAffinity() <= 0.34
                    || c.rawBedElevationM() - c.localElaM() <= -45 || c.climate().moistureIndexIm() <= -25) return local;
            int x = c.worldX(), z = c.worldZ(), r = 12;
            return Math.hypot(sampleBedrock(bus, x + r, z) - sampleBedrock(bus, x - r, z),
                    sampleBedrock(bus, x, z + r) - sampleBedrock(bus, x, z - r)) / (2.0 * r);
        }

        private SkeletonSample sampleSkeleton(FoundationFieldBus bus, int x, int z) {
            return TectonicSkeletonExtractor.sampleAt(bus, x, z, geometry);
        }

        @Override
        public V6ColumnProfile synthesizeColumn(FoundationFieldBus bus, int worldX, int worldZ, int mainAttempt) {
            return synthesizeColumn(bus, worldX, worldZ, mainAttempt, Projection.FULL);
        }

        private V6ColumnProfile synthesizeColumn(FoundationFieldBus bus, int worldX, int worldZ,
                                                int mainAttempt, Projection projection) {
            long seed = bus.worldSeed();
            var crust = bus.crustAt(worldX, worldZ);
            var stress = bus.stressAt(worldX, worldZ);
            var magma = bus.magmaAt(worldX, worldZ);
            var geo = bus.geothermalAt(worldX, worldZ);
            var climate = bus.climateAt(worldX, worldZ);
            double elaM = bus.localElaElevationM(worldX, worldZ);
            var sampledPoint = samplePoint(bus, worldX, worldZ);
            SkeletonSample skel = sampledPoint.skeleton();

            var summitLitho = bus.lithologyAt(worldX, (int) Math.round(skel.summitElevationM()), worldZ);

            // Step 1: Single-pass continuous parametric bedrock elevation synthesis (H in metres above sea level)
            double rawBedElevM = sampledPoint.continuousBedrockElevationM();

            // Clamp strictly to natural carrier limits without tanh summit compression
            rawBedElevM = V6DeterministicHash.clamp(rawBedElevM, -460.0, 4985.0);
            int bedrockElevInt = (int) Math.round(rawBedElevM);
            var exactBedLitho = bus.lithologyAt(worldX, bedrockElevInt, worldZ);
            var deepBasalLitho = bus.lithologyAt(worldX, -800, worldZ);

            AlpinePointContext ctx = new AlpinePointContext(
                    worldX, worldZ, crust, stress, magma, geo, summitLitho, exactBedLitho,
                    climate, elaM, skel, rawBedElevM
            );
            var relief=catchments ? RegionalLandscape.from(bus).relief() : null;
            var reach=relief==null ? null : relief.at(worldX,worldZ);
            boolean valley=reach!=null && reach.floor();
            if (rangeNetwork && !catchments) {
                var ranges=RegionalLandscape.from(bus).ranges();
                var floor=ranges.at(worldX,worldZ);
                if (floor!=null && floor.floor()) {
                    double dx=sampleBedrock(bus,worldX+4,worldZ)-rawBedElevM;
                    double dz=sampleBedrock(bus,worldX,worldZ-4)-rawBedElevM;
                    return AlpineCorridor.column(bus,ranges,floor,worldX,worldZ,V6WorldIdentity.toWorldY(rawBedElevM),
                            deepBasalLitho.rockType(),exactBedLitho.rockType(),Math.hypot(dx,dz)/4,
                            geo.heatFluxMwM2(),skel.upstreamProvenance(),transfers(bus));
                }
            }
            var basin = basin(bus, sampledPoint.cirqueSite());
            boolean basinSurface = basin != null && (coupledSurface
                    ? basin.wetAt(worldX, worldZ) || basin.outflowAt(worldX,worldZ)
                    || hydrography && (basin.washAt(worldX,worldZ) || basin.seepAt(worldX,worldZ)
                    || basin.report().belowSill() && basin.footprintAt(worldX,worldZ))
                        || basin.report().state() == AlpineCirqueBasin.State.INFILLED
                        && basin.footprintAt(worldX, worldZ)
                    : basin.controlsSurfaceAt(worldX, worldZ));
            AlpineSituation situation = resolveSituation(ctx, sampledPoint.summitStyle(), basin);

            // Estimate true local slope from fast analytical finite difference (4m baseline)
            double hEast = sampleBedrock(bus, worldX + 4, worldZ);
            double hNorth = sampleBedrock(bus, worldX, worldZ - 4);
            double slopeTan = Math.hypot((hEast - rawBedElevM) / 4.0, (hNorth - rawBedElevM) / 4.0);

            int bedrockTopY = V6WorldIdentity.toWorldY(rawBedElevM);
            ScientificRockType surfaceBedrock = exactBedLitho.rockType();
            var rockBasin = revisedTerrain && !cirqueBasins && situation == AlpineSituation.OVERDEEPENED_TARN_CIRQUE
                    ? AlpineMicroforms.pondCandidate(seed, worldX, worldZ) : null;
            if (rockBasin != null) {
                bedrockTopY -= (int) Math.round(1.6 * rockBasin.depressionAt(worldX, worldZ));
                surfaceBedrock = bus.lithologyAt(worldX,
                        V6WorldIdentity.toTrueElevationMetres(bedrockTopY), worldZ).rockType();
            }

            // Step 2: Material horizons, provenance-inherited clasts, ice phases, and wall-free tarns
            ScientificDepositType depositType = null;
            int depositBlocks = 0;
            ScientificRockType clastRock = null;
            int clastBlocks = 0;
            IcePhase icePhase = IcePhase.NONE;
            int iceBlocks = 0;
            int cavityBlocks = 0;
            int waterSurfaceY = V6ColumnProfile.NO_WATER;
            int groundwaterY = V6ColumnProfile.NO_WATER;
            int level = 0;
            int bankSnow = Integer.MAX_VALUE;
            SurfaceWaterKind waterKind = SurfaceWaterKind.NONE;
            LithologyProvenanceVector provenance = skel.upstreamProvenance();

            long colHash = V6DeterministicHash.hashCoords(seed ^ 0xC010_9911L, worldX, worldZ);
            double rand01 = V6DeterministicHash.unitDouble(colHash);
            // A weathering mantle follows a bench, not independent one-block pits.
            double mantle = hydrography ? 0.5 + 0.55*V6DeterministicHash.gradientNoise2D(
                    seed^0x54b677L,worldX/14.0,worldZ/14.0) : rand01;
            boolean forceThermalAblation = (mainAttempt > 0 && geo.heatFluxMwM2() >= 105.0);
            var pond = revisedTerrain && (situation == AlpineSituation.DEBRIS_MANTLED_SEMI_ABLATED_GLACIER
                    || watersheds && situation == AlpineSituation.CLEAN_RETREATING_ABLATION_TONGUE)
                    ? AlpineMicroforms.pondCandidate(seed, worldX, worldZ) : null;
            double retentionSlope = switch (situation) {
                case ACTIVE_VALLEY_GLACIER_TRUNK, CLEAN_RETREATING_ABLATION_TONGUE, ACCUMULATION_FIRN_CIRQUE,
                     DEBRIS_MANTLED_SEMI_ABLATED_GLACIER, GEOTHERMAL_ENHANCED_COLLAPSING_GLACIER ->
                        firnSlope(bus, ctx, slopeTan);
                default -> slopeTan;
            };
            var microforms = revisedTerrain ? AlpineMicroforms.sample(situation, ctx, seed, colHash, slopeTan, pond,
                    alpineReaches, iceProfile, retentionSlope,rangeNetwork) : null;
            if ((geometry == TectonicSkeletonExtractor.Geometry.VALLEY
                    || geometry == TectonicSkeletonExtractor.Geometry.DIVERSE
                    || geometry == TectonicSkeletonExtractor.Geometry.STRUCTURAL || cirqueBasins)
                    && (situation == AlpineSituation.PARABOLIC_U_TROUGH
                    || situation == AlpineSituation.HANGING_TRIBUTARY_MOUTH
                    || (situation == AlpineSituation.TERMINAL_AND_RECESSIONAL_MORAINE_LOOPS
                    && microforms != null && microforms.depositDepth() == 0))) {
                if (catchments && situation==AlpineSituation.TERMINAL_AND_RECESSIONAL_MORAINE_LOOPS)
                    situation=AlpineSituation.PARABOLIC_U_TROUGH;
                microforms = AlpineMicroforms.valleyDrift(ctx, seed, colHash, slopeTan);
            }
            boolean exposesIce = false;

            if (basinSurface) {
                // In format 13 an outlet trace is evidence only. Cover belongs to the local surface.
                depositBlocks = basin.siltAt(worldX, worldZ);
                if (!catchments && basin.seepAt(worldX,worldZ) && slopeTan<0.25) depositBlocks=1;
                if (depositBlocks > 0) depositType = ScientificDepositType.ALLUVIAL_SILT;
                if (basin.wetAt(worldX, worldZ)) {
                    waterSurfaceY=basin.report().waterY();
                    if (basin.report().iceCovered()) waterKind=SurfaceWaterKind.ICE_COVERED;
                }
                else if (basin.outflowAt(worldX,worldZ)) {
                    waterSurfaceY = bedrockTopY - basin.outletDrop(worldX,worldZ);
                    bedrockTopY = waterSurfaceY - 1;
                    if (hydrography && waterSurfaceY<basin.report().waterY()) level=1;
                    waterKind = SurfaceWaterKind.FLOWING;
                    surfaceBedrock = bus.lithologyAt(worldX,V6WorldIdentity.toTrueElevationMetres(bedrockTopY),worldZ).rockType();
                }
            } else if (microforms != null) {
                depositType = microforms.deposit();
                depositBlocks = microforms.depositDepth();
                clastRock = microforms.clast();
                clastBlocks = microforms.clastDepth();
                icePhase = microforms.icePhase();
                iceBlocks = microforms.iceDepth();
                cavityBlocks = microforms.cavityDepth();
                exposesIce = microforms.exposesIce();
                if (projection == Projection.FULL && pond != null && iceBlocks >= 5) {
                    waterSurfaceY = pondLayout(bus, pond, mainAttempt, false).waterYAt(worldX - pond.x(), worldZ - pond.z());
                }
                if (alpineReaches && situation == AlpineSituation.ACTIVE_VALLEY_GLACIER_TRUNK && iceBlocks >= 8) {
                    int connected=reach==null ? iceBlocks :
                            AlpineReach.retainedIce(bus,reach,ctx,transfers(bus).cover(worldX,worldZ),iceBlocks);
                    var mixed = confluenceCargo(bus, ctx, connected);
                    if (mixed != null) {
                        provenance = mixed;
                        icePhase = IcePhase.DEBRIS_MANTLED_ICE_CORE;
                        depositType = ScientificDepositType.GLACIAL_TILL;
                        depositBlocks = 1;
                        clastRock = mixed.sampleClast(colHash ^ 0x77AAL);
                        clastBlocks = 1;
                        exposesIce = true;
                    }
                }
            } else switch (situation) {
                case LOW_GLACIATION_BROAD_SUMMIT_CAP -> {
                    if (slopeTan < 0.42) {
                        depositType = ScientificDepositType.WEATHERED_REGOLITH;
                        depositBlocks = 1 + (mantle < 0.45 ? 1 : 0);
                    }
                }
                case SYMMETRIC_PYRAMIDAL_HORN, ASYMMETRIC_SKEWED_HORN,
                     TALL_NARROW_MONOLITH_HORN, LOW_STOCKY_POLYHEDRAL_HORN,
                     KNIFE_EDGED_ARETE, ASYMMETRIC_STRUCTURAL_RIDGE -> {
                    // Steep frost-shattered bare rock faces; thin regolith only on low-angle ledges
                    if (slopeTan < 0.35 && mantle < 0.30
                            && (!hydrography || !AlpineHabitat.sharpCrest(situation))) {
                        depositType = ScientificDepositType.WEATHERED_REGOLITH;
                        depositBlocks = 1;
                    }
                }
                case GLACIAL_COL_SADDLE -> {
                    if (slopeTan < 0.55) {
                        depositType = ScientificDepositType.GLACIAL_TILL;
                        depositBlocks = 1 + (int) (rand01 * 2.0);
                    }
                }
                case ACCUMULATION_FIRN_CIRQUE -> {
                    iceBlocks = (int) Math.round(cirqueBasins
                            ? AlpineMicroforms.linkedFirnM(ctx, retentionSlope, seed, iceProfile)
                            : AlpineIceContact.firnM(ctx, slopeTan));
                    if (iceBlocks > 0) {
                        depositType = ScientificDepositType.GLACIAL_TILL;
                        depositBlocks = 1;
                        icePhase = (geo.heatFluxMwM2() >= 105.0 || forceThermalAblation)
                                ? IcePhase.TEMPERATE_PACKED_ICE
                                : IcePhase.DENSE_GLACIER_CORE;
                    }
                }
                case HANGING_SIDE_CIRQUE -> {
                    double snowAvalancheFeed = V6DeterministicHash.smoothRamp(0.12, 0.64,
                            skel.supraElaIceSupply());
                    double shelteredBasin = V6DeterministicHash.smoothRamp(0.28, 0.76,
                            skel.cirqueBowlAffinity());
                    double shaded = 0.55 + 0.45 * V6DeterministicHash.smoothRamp(-0.05, 0.62,
                            Math.cos(skel.aspectAngleRad() - Math.atan2(climate.windV(), climate.windU() + 1.0e-9)));
                    iceBlocks = (int) Math.round(20.0 * snowAvalancheFeed * shelteredBasin * shaded);
                    if (iceBlocks > 0) {
                        depositType = ScientificDepositType.GLACIAL_TILL;
                        depositBlocks = 1;
                        icePhase = (geo.heatFluxMwM2() >= 105.0 || forceThermalAblation)
                                ? IcePhase.TEMPERATE_PACKED_ICE
                                : IcePhase.DENSE_GLACIER_CORE;
                    }
                }
                case OVERDEEPENED_TARN_CIRQUE -> {
                    // Wall-free overdeepened bedrock tarn: water fills ONLY columns whose natural bedrock/silt floor
                    // lies strictly below the constant nucleus spill-sill elevation!
                    int sillWorldY = V6WorldIdentity.toWorldY(skel.cirqueSpillSillM());
                    if (bedrockTopY < sillWorldY - 1 && slopeTan < 0.65) {
                        depositType = ScientificDepositType.ALLUVIAL_SILT;
                        depositBlocks = 1;
                    }
                    int solidTop = bedrockTopY + depositBlocks;
                    if (solidTop < sillWorldY && projection == Projection.FULL) {
                        waterSurfaceY = revisedTerrain
                                ? rockBasin == null ? V6ColumnProfile.NO_WATER
                                    : pondLayout(bus, rockBasin, mainAttempt, true)
                                            .waterYAt(worldX - rockBasin.x(), worldZ - rockBasin.z())
                                : sillWorldY;
                    }
                }
                case BREACHED_OR_PERMEABLE_DRY_CIRQUE -> {
                    if (cirqueBasins) {
                        if (slopeTan < 0.42 && skel.supraElaIceSupply() > 0.18) {
                            depositType = ScientificDepositType.GLACIAL_TILL;
                            depositBlocks = 1;
                        }
                    } else if (slopeTan < 0.62) {
                        depositType = ScientificDepositType.TALUS_BRECCIA;
                        depositBlocks = 1 + (int) (rand01 * 2.0);
                    }
                }
                case ACTIVE_VALLEY_GLACIER_TRUNK -> {
                    depositType = ScientificDepositType.GLACIAL_TILL;
                    depositBlocks = 1 + (rand01 < 0.4 ? 1 : 0);
                    double centerFactor = 1.0 - V6DeterministicHash.clamp(
                            skel.troughCrossDistM() / Math.max(25.0, skel.troughHalfWidthM()), 0.0, 1.0);
                    iceBlocks = Math.max(8, (int) Math.round(12.0 + 34.0 * centerFactor * Math.min(1.2, skel.supraElaIceSupply())));
                    icePhase = (geo.heatFluxMwM2() >= 105.0 || forceThermalAblation)
                            ? IcePhase.TEMPERATE_PACKED_ICE
                            : IcePhase.DENSE_GLACIER_CORE;
                    // Medial moraine clast ribbon near valley center
                    if (centerFactor > 0.84 && rand01 < 0.35) {
                        icePhase = IcePhase.DEBRIS_MANTLED_ICE_CORE;
                        clastRock = skel.upstreamProvenance().sampleClast(colHash ^ 0x77AAL);
                        clastBlocks = 1;
                    }
                }
                case CLEAN_RETREATING_ABLATION_TONGUE -> {
                    depositType = ScientificDepositType.GLACIAL_TILL;
                    depositBlocks = 1 + (int) (rand01 * 2.0);
                    double snoutProgress = V6DeterministicHash.clamp((skel.longitudinalProgress01() - 0.48) / 0.24, 0.0, 0.95);
                    double centerFactor = 1.0 - V6DeterministicHash.clamp(
                            skel.troughCrossDistM() / Math.max(24.0, skel.troughHalfWidthM() * 0.85), 0.0, 1.0);
                    double rawIce = ContactTransitionOperators.ablationSnoutIceThicknessM(22.0 * centerFactor, snoutProgress);
                    iceBlocks = (int) Math.round(rawIce);
                    if (iceBlocks > 0) {
                        icePhase = IcePhase.ABLATING_SURFACE_ICE;
                    }
                }
                case DEBRIS_MANTLED_SEMI_ABLATED_GLACIER -> {
                    double snoutProgress = V6DeterministicHash.clamp((skel.longitudinalProgress01() - 0.46) / 0.26, 0.0, 0.92);
                    double hummock = 0.75 + 0.45 * V6DeterministicHash.gradientNoise2D(seed ^ 0xDEB2_1501L, worldX / 22.0, worldZ / 22.0);
                    double rawIce = ContactTransitionOperators.ablationSnoutIceThicknessM(18.0 * hummock, snoutProgress);
                    iceBlocks = Math.max(4, (int) Math.round(rawIce));
                    icePhase = IcePhase.DEBRIS_MANTLED_ICE_CORE;
                    // Supraglacial debris mantle strictly inherited from upstream provenance
                    depositType = ScientificDepositType.GLACIAL_TILL;
                    depositBlocks = 1 + (rand01 < 0.55 ? 1 : 0);
                    if (rand01 < 0.38) {
                        clastRock = skel.upstreamProvenance().sampleClast(colHash ^ 0x33CCL);
                        clastBlocks = 1;
                    }
                }
                case GEOTHERMAL_ENHANCED_COLLAPSING_GLACIER -> {
                    // High geothermal basal melting: thinned, pitted ice roof with subglacial meltwater cavity portals
                    double collapseWave = V6DeterministicHash.gradientNoise2D(seed ^ 0x6E07_4E2AL, worldX / 18.0, worldZ / 18.0);
                    depositType = ScientificDepositType.GLACIAL_TILL;
                    depositBlocks = 1;
                    if (collapseWave < -0.45) {
                        // Collapsed thermokarst kettle / open meltwater conduit window
                        iceBlocks = 0;
                        icePhase = IcePhase.NONE;
                        depositType = ScientificDepositType.ALLUVIAL_GRAVEL;
                        depositBlocks = 1;
                    } else {
                        iceBlocks = 7 + (int) Math.round((collapseWave + 0.45) * 7.5);
                        icePhase = IcePhase.TEMPERATE_PACKED_ICE;
                        if (iceBlocks >= 8 && collapseWave > 0.15) {
                            cavityBlocks = 3; // Subglacial ice cave portal with basal meltwater stream
                        }
                    }
                }
                case TERMINAL_AND_RECESSIONAL_MORAINE_LOOPS -> {
                    depositType = ScientificDepositType.GLACIAL_TILL;
                    double moraineCrest = 1.0 + 0.6 * V6DeterministicHash.ridgedFbm2D(seed ^ 0x402A_19EL, worldX / 34.0, worldZ / 34.0, 2);
                    depositBlocks = Math.max(2, (int) Math.round(4.0 * moraineCrest));
                    if (rand01 < 0.32) {
                        clastRock = skel.upstreamProvenance().sampleClast(colHash ^ 0x91BBL);
                        clastBlocks = 1 + (rand01 < 0.08 ? 1 : 0);
                    }
                }
                case TALUS_CONES_AND_COLLUVIAL_APRONS -> {
                    double maxReposeTan = Math.tan(Math.toRadians(exactBedLitho.frictionAngleDeg() + 2.5));
                    if (slopeTan <= maxReposeTan) {
                        depositType = ScientificDepositType.TALUS_BRECCIA;
                        depositBlocks = 2 + (int) Math.round(rand01 * 3.0);
                        if (rand01 < 0.22) {
                            clastRock = skel.upstreamProvenance().sampleClast(colHash ^ 0x51A1L);
                            clastBlocks = 1;
                        }
                    } else {
                        depositType = ScientificDepositType.WEATHERED_REGOLITH;
                        depositBlocks = 1;
                    }
                }
                case RELICT_ROCK_GLACIER_TONGUE -> {
                    // Transverse wrinkled periglacial boulder-ice tongue (non-periodic ridged flow lobes)
                    double flowRidge = V6DeterministicHash.ridgedFbm2D(seed ^ 0x8C61_AC1EL, worldX / 24.0, worldZ / 24.0, 2);
                    iceBlocks = 4 + (int) Math.round(2.0 * flowRidge);
                    icePhase = IcePhase.DEBRIS_MANTLED_ICE_CORE;
                    depositType = ScientificDepositType.WEATHERED_REGOLITH;
                    depositBlocks = 2;
                    clastRock = skel.upstreamProvenance().sampleClast(colHash ^ 0x88DDL);
                    clastBlocks = 1;
                }
                case FLUVIAL_VALLEY -> {
                    if (slopeTan < 0.5 && skel.troughCrossDistM() < skel.troughHalfWidthM() * 0.45) {
                        depositType = ScientificDepositType.ALLUVIAL_GRAVEL;
                        depositBlocks = 1;
                    }
                }
                case STRUCTURAL_SUMMIT, STRUCTURAL_COL, BEDROCK_SPUR -> {
                    if (slopeTan < 0.38 && mantle < 0.42) {
                        depositType = ScientificDepositType.WEATHERED_REGOLITH;
                        depositBlocks = 1;
                    }
                }
                case PARABOLIC_U_TROUGH, STEPPED_RIEGEL_AND_PATERNOSTER_BASINS, HANGING_TRIBUTARY_MOUTH -> {
                    if (situation == AlpineSituation.STEPPED_RIEGEL_AND_PATERNOSTER_BASINS && exactBedLitho.ucsMpa() >= 195.0) {
                        // Striated bare rock riegel bar
                        depositBlocks = 0;
                    } else if (slopeTan < 0.55) {
                        depositType = (skel.troughCrossDistM() < 14.0)
                                ? ScientificDepositType.ALLUVIAL_GRAVEL
                                : ScientificDepositType.GLACIAL_TILL;
                        depositBlocks = 1 + (int) (rand01 * 2.0);
                    }
                }
                case PROGLACIAL_BRAIDED_OUTWASH_HEAD -> {
                    if (slopeTan < 0.45) {
                        double braid = Math.abs(V6DeterministicHash.gradientNoise2D(seed ^ 0xB2A1_D001L, worldX / 19.0, worldZ / 19.0));
                        depositType = (braid < 0.16) ? ScientificDepositType.ALLUVIAL_SILT : ScientificDepositType.ALLUVIAL_GRAVEL;
                        depositBlocks = 2 + (int) (rand01 * 3.0);
                    } else {
                        depositType = ScientificDepositType.WEATHERED_REGOLITH;
                        depositBlocks = 1;
                    }
                }
                case ALPINE_ANTECEDENT_GORGE_OUTLET -> {
                    if (skel.troughCrossDistM() < 12.0 && slopeTan < 0.45) {
                        depositType = ScientificDepositType.ALLUVIAL_GRAVEL;
                        depositBlocks = 1 + (rand01 < 0.5 ? 1 : 0);
                    }
                }
            }

            var transfer = coupledSurface ? transfers(bus) : null;
            var cover = transfer == null ? null : transfer.cover(worldX, worldZ);
            if (hydrography && situation==AlpineSituation.ACCUMULATION_FIRN_CIRQUE && iceBlocks>0) {
                // ELA provides a regional limit. Locally exposed firn also responds
                // to the supply and melt demand of the actual slope.
                double exposed = V6DeterministicHash.smoothRamp(0.15,0.95,retentionSlope);
                double deficit = V6DeterministicHash.smoothRamp(0,4000,cover.iceDemandMm()-cover.persistedMm());
                iceBlocks = (int)Math.round(iceBlocks*(1-deficit*(0.19+0.28*exposed)));
                if (iceBlocks==0) icePhase=IcePhase.NONE;
            }
            if (coupledSurface && situation == AlpineSituation.RELICT_ROCK_GLACIER_TONGUE && iceBlocks > 0) {
                var soil = transfer.cell(Math.floorDiv(worldX, AlpineSlopeTransfers.STEP),
                        Math.floorDiv(worldZ, AlpineSlopeTransfers.STEP)).soil();
                iceBlocks = (int) Math.round(iceBlocks * V6DeterministicHash.smoothRamp(0.025,0.24,soil.iceFraction()));
                if (iceBlocks == 0) icePhase = IcePhase.NONE;
            }
            if (routedSurface && situation == AlpineSituation.TALUS_CONES_AND_COLLUVIAL_APRONS
                    && depositType == ScientificDepositType.TALUS_BRECCIA) {
                // The scar and its paired deposit are applied together after the native bed is known.
                depositBlocks = clastBlocks = 0;
                depositType = null;
                clastRock = null;
            }
            if (coupledSurface && !routedSurface && situation == AlpineSituation.TALUS_CONES_AND_COLLUVIAL_APRONS
                    && !basinSurface && skel.cirqueBowlAffinity() < 0.34) {
                // Source and foot use the same directed release. Leave room at
                // the receiving stream instead of excavating its proved banks.
                int received = talusDepth(cover, exactBedLitho.frictionAngleDeg(), slopeTan);
                if (received > 0 && cover.source() != null) {
                    depositType = ScientificDepositType.TALUS_BRECCIA;
                    depositBlocks = received;
                    clastBlocks = received > 1 && rand01 < 0.4 ? 1 : 0;
                    clastRock = clastBlocks == 0 ? null : cover.source().rock();
                    provenance = LithologyProvenanceVector.single(cover.source().rock());
                } else if (depositType == ScientificDepositType.TALUS_BRECCIA) {
                    depositType = null;
                    depositBlocks = clastBlocks = 0;
                    clastRock = null;
                }
            }
            if (revisedTerrain && projection == Projection.FULL && depositType == ScientificDepositType.TALUS_BRECCIA
                    && !hasStableTalusSurface(bus, worldX, worldZ, mainAttempt, exactBedLitho.frictionAngleDeg())) {
                depositType = ScientificDepositType.WEATHERED_REGOLITH;
                depositBlocks = 1;
                clastRock = null;
                clastBlocks = 0;
            }

            if (coupledSurface && basin != null && basin.report().state() == AlpineCirqueBasin.State.GLACIER_FILLED
                    && iceBlocks > 0 && sampledPoint.cirqueCutM() > 0) {
                // The ice surface bridges a narrow overdeepening while the rock bed stays intact.
                iceBlocks += (int) Math.round(sampledPoint.cirqueCutM()
                        * V6DeterministicHash.smoothRamp(0, 8, iceBlocks));
            }

            if (revisedTerrain && !basinSurface && iceBlocks == 0 && depositBlocks == 0 && clastBlocks == 0
                    && waterSurfaceY == V6ColumnProfile.NO_WATER && skel.cirqueBowlAffinity() == 0.0
                    && !drainageEligible(situation) && slopeTan >= 0.40) {
                var ledge = AlpineBedrockLedges.apply(bus, worldX, worldZ, rawBedElevM,
                        (hEast - rawBedElevM) / 4.0, (rawBedElevM - hNorth) / 4.0);
                bedrockTopY = V6WorldIdentity.toWorldY(ledge.elevationM());
                surfaceBedrock = ledge.exposedRock();
            }
            if (coupledSurface && !routedSurface && cover.scarpM() > 0.5 && slopeTan > 0.9 && basin == null && iceBlocks == 0
                    && !drainageEligible(situation) && depositBlocks == 0 && clastBlocks == 0
                    && drainage(bus).sampleAt(worldX, worldZ, true) == null
                    && awayFromWater(bus, worldX, worldZ)) {
                // Bedding and release share the same rock-face displacement allowance.
                int floorY = V6WorldIdentity.toWorldY(rawBedElevM) - (int) AlpineBedrockLedges.MAX_DISPLACEMENT_M;
                bedrockTopY = Math.max(floorY, bedrockTopY - (int) Math.round(cover.scarpM()));
                surfaceBedrock = bus.lithologyAt(worldX, V6WorldIdentity.toTrueElevationMetres(bedrockTopY),
                        worldZ).rockType();
            }
            if (reach!=null && iceBlocks>0 && !basinSurface && isGlacierMargin(situation)) {
                int retained=AlpineReach.retainedIce(bus,reach,ctx,cover,iceBlocks);
                if (retained<iceBlocks) {
                    // Project the supported ice before checking its water, roof and cargo.
                    if (retained<cavityBlocks+4) cavityBlocks=0;
                    iceBlocks=retained;
                    waterSurfaceY=V6ColumnProfile.NO_WATER;
                    if (iceBlocks==0) {
                        icePhase=IcePhase.NONE;
                        exposesIce=false;
                        clastBlocks=depositBlocks=0;
                        depositType=null;
                        clastRock=null;
                        provenance=skel.upstreamProvenance();
                    }
                }
            }
            boolean inundatedBank=false;
            if (valley && !basinSurface) {
                if (iceBlocks==0) {
                    var evidence=AlpineReach.evidence(bus,relief,reach);
                    var bed=AlpineReach.decide(bus,relief,worldX,worldZ,reach,evidence,V6WorldIdentity.toWorldY(rawBedElevM),
                            exactBedLitho.ucsMpa(),slopeTan,cover,skel.region().inheritedScour());
                    iceBlocks=cavityBlocks=0;
                    icePhase=IcePhase.NONE;
                    exposesIce=false;
                    clastBlocks=0;
                    clastRock=null;
                    bedrockTopY=V6WorldIdentity.toWorldY(rawBedElevM)-bed.incision();
                    surfaceBedrock=bed.incision()==0 ? exactBedLitho.rockType()
                            : bus.lithologyAt(worldX,V6WorldIdentity.toTrueElevationMetres(bedrockTopY),worldZ).rockType();
                    situation=bed.site();
                    depositType=bed.material();
                    depositBlocks=bed.depth();
                    waterSurfaceY=bed.water();
                    waterKind=bed.phase();
                    level=bed.level();
                    inundatedBank=bed.moist();
                    provenance=skel.upstreamProvenance();
                }
            } else if (revisedTerrain && drainageEligible(situation)) {
                var channel = drainage(bus).sampleAt(worldX, worldZ, alpineReaches);
                if (channel != null && channel.dischargeShare() == 0.0) {
                    depositType = ScientificDepositType.ALLUVIAL_GRAVEL;
                    depositBlocks = 1;
                    provenance = channel.localCargo();
                    if (watersheds) situation = AlpineSituation.GRAVEL_BAR;
                } else if (channel != null) {
                    bedrockTopY = channel.floorY();
                    surfaceBedrock = bus.lithologyAt(worldX,
                            V6WorldIdentity.toTrueElevationMetres(bedrockTopY), worldZ).rockType();
                    depositType = null;
                    depositBlocks = 0;
                    clastRock = null;
                    clastBlocks = 0;
                    icePhase = IcePhase.NONE;
                    iceBlocks = 0;
                    cavityBlocks = 0;
                    if (channel.frozen()) {
                        icePhase = IcePhase.TEMPERATE_PACKED_ICE;
                        iceBlocks = channel.waterY() - channel.floorY();
                        exposesIce = true;
                    } else {
                        waterSurfaceY = channel.waterY();
                        if (hydrography) level=drainage(bus).flowLevel(channel,worldX,worldZ);
                        if (watersheds && channel.dischargeShare() < 1) situation = AlpineSituation.BRAIDED_CHANNEL;
                        waterKind = SurfaceWaterKind.FLOWING;
                    }
                    provenance = channel.localCargo();
                }
            }
            // A one-column remnant below the five-metre pond/roof threshold
            // needs either a sheltered bed or actual lateral ice contact. Leave
            // rock, drift and the independent seasonal snow calculation intact.
            if (iceMarginSupport && projection != Projection.ICE_CONTACT && projection != Projection.BEFORE_ROCKFALL
                    && iceBlocks > 0 && iceBlocks < 5 && cavityBlocks == 0
                    && waterSurfaceY == V6ColumnProfile.NO_WATER && isGlacierMargin(situation)
                    && bedrockTopY + depositBlocks + clastBlocks + iceBlocks + 4 <= 3996) {
                int base = icePhase == IcePhase.DEBRIS_MANTLED_ICE_CORE
                        ? bedrockTopY : bedrockTopY + depositBlocks + clastBlocks;
                if (unsupportedMargin(bus, worldX, worldZ, mainAttempt, bedrockTopY, base, iceBlocks)) {
                    icePhase = IcePhase.NONE;
                    iceBlocks = 0;
                    exposesIce = false;
                }
            }
            if (waterSurfaceY != V6ColumnProfile.NO_WATER && waterKind == SurfaceWaterKind.NONE) {
                waterKind = SurfaceWaterKind.STANDING;
            }

            if (coupledSurface && iceBlocks > 0 && isGlacierMargin(situation)) {
                var basal = AlpineIceContact.basal(ctx, iceBlocks - cavityBlocks);
                if (!basal.temperate()) {
                    iceBlocks -= cavityBlocks;
                    cavityBlocks = 0;
                    if (icePhase == IcePhase.TEMPERATE_PACKED_ICE || icePhase == IcePhase.DENSE_GLACIER_CORE)
                        icePhase = IcePhase.COLD_BASED_ICE;
                }
            }
            if (routedSurface && (projection == Projection.FULL || projection == Projection.BEFORE_RUNOFF)) {
                var parcel = rockfall(bus,worldX,worldZ);
                if (parcel != null) {
                    if (parcel.startsAt(worldX,worldZ)) {
                        bedrockTopY -= parcel.blocks();
                        surfaceBedrock = bus.lithologyAt(worldX,V6WorldIdentity.toTrueElevationMetres(bedrockTopY),worldZ).rockType();
                    } else {
                        if (parcel.sink() == AlpineRockfall.Sink.TALUS) depositType = ScientificDepositType.TALUS_BRECCIA;
                        // A visible clast consumes one unit of the same release.
                        clastBlocks = parcel.blocks() > 1 ? 1 : 0;
                        clastRock = clastBlocks == 0 ? null : parcel.rock();
                        depositBlocks += parcel.blocks() - clastBlocks;
                        provenance = LithologyProvenanceVector.single(parcel.rock());
                    }
                }
            }
            if (watersheds && projection==Projection.FULL && iceBlocks==0
                    && waterSurfaceY==V6ColumnProfile.NO_WATER && !basinSurface
                    && (hydrography || clastBlocks==0 && slopeTan<0.95)) {
                var segment = waterways(bus).at(worldX,worldZ);
                if (segment!=null && !segment.wet()) {
                    bankSnow = segment.snowLimit();
                    if (segment.type()!=AlpineSituation.STREAM_BANK && clastBlocks==0) {
                        situation=segment.type();
                        if (situation==AlpineSituation.EPHEMERAL_BED && depositBlocks>0) {
                            // Flood reworking is restricted to the unconsolidated layer.
                            depositType=ScientificDepositType.ALLUVIAL_GRAVEL;
                        }
                        if (segment.aquifer()!=V6ColumnProfile.NO_WATER && segment.aquifer()<=bedrockTopY-2)
                            groundwaterY=segment.aquifer();
                    } else if (bankSnow == 1 && situation!=AlpineSituation.GRAVEL_BAR
                            && depositType==ScientificDepositType.ALLUVIAL_GRAVEL) {
                        situation=AlpineSituation.STREAM_BANK;
                    }
                } else if (segment!=null && clastBlocks==0) {
                    int floor = segment.still() ? bedrockTopY+depositBlocks : segment.floor();
                    if (segment.y()>floor && floor <= bedrockTopY+depositBlocks
                            && bedrockTopY+depositBlocks-floor<=(hydrography ? 3 : 2)) {
                        if (floor<bedrockTopY) {
                            bedrockTopY=floor;
                            surfaceBedrock=bus.lithologyAt(worldX,V6WorldIdentity.toTrueElevationMetres(floor),worldZ).rockType();
                        }
                        depositBlocks=floor-bedrockTopY;
                        if (depositBlocks==0) depositType=null;
                        waterSurfaceY=segment.y();
                        waterKind=segment.still()?SurfaceWaterKind.STANDING:SurfaceWaterKind.FLOWING;
                        situation=segment.type();
                        level=segment.level();
                    }
                }
            }
            // A tributary ice margin loses lateral support on approach to the valley floor.
            // Limit the tongue before projection, so the floodplain never truncates a thick slab.
            if (rangeNetwork && !catchments && iceBlocks>0 && !basinSurface && waterSurfaceY==V6ColumnProfile.NO_WATER) {
                var section=RegionalLandscape.from(bus).ranges().at(worldX,worldZ);
                if (section!=null) {
                    double apron=Math.max(0,Math.abs(section.across())-section.floodWidth()-7);
                    double margin=0.64*apron+140*(1-section.weight());
                    int limit=(int)Math.floor(margin);
                    if (iceBlocks>limit) {
                        iceBlocks=limit;
                        if (iceBlocks<cavityBlocks+4) cavityBlocks=0;
                        if (iceBlocks==0) {
                            icePhase=IcePhase.NONE;
                            exposesIce=false;
                        }
                    }
                }
            }
            // Step 3: Elevation, slope, and geothermal-consistent snow cover
            int snowBlocks = 0;
            int snowLayers = 0;
            int solidOrIceTopY = (icePhase == IcePhase.DEBRIS_MANTLED_ICE_CORE && iceBlocks > 0)
                    ? (bedrockTopY + iceBlocks + depositBlocks + clastBlocks)
                    : (bedrockTopY + depositBlocks + clastBlocks + iceBlocks);
            double surfaceElevM = V6WorldIdentity.toTrueElevationMetres(solidOrIceTopY);

            if (coupledSurface) {
                if (!basinSurface && waterSurfaceY == V6ColumnProfile.NO_WATER && !exposesIce
                        && slopeTan < SNOW_SHEDDING_TAN && icePhase != IcePhase.DEBRIS_MANTLED_ICE_CORE) {
                    double hold = 1 - V6DeterministicHash.smoothRamp(0.48, SNOW_SHEDDING_TAN, slopeTan);
                    double snow = Math.min(3.75, cover.snowM() * hold);
                    int eighths = (int) Math.round(snow * 8.0);
                    snowBlocks = eighths / 8;
                    snowLayers = eighths % 8;
                }
            } else if (!basinSurface && waterSurfaceY == V6ColumnProfile.NO_WATER
                    && icePhase != IcePhase.DEBRIS_MANTLED_ICE_CORE
                    && !exposesIce
                    && !geo.hydrothermalAnomaly()) {
                double aboveSnowlineM = surfaceElevM - (elaM - 180.0);
                // Steep horn rock faces (> 53 deg, tan > 1.33) shed snow avalanches naturally!
                if (aboveSnowlineM > 0.0 && slopeTan < SNOW_SHEDDING_TAN && climate.moistureIndexIm() > -45.0) {
                    double snowDepthM = V6DeterministicHash.clamp(
                            (aboveSnowlineM / 380.0) * (1.15 - 0.65 * slopeTan), 0.0, 3.2);
                    if (skel.region() != null) {
                        var snapshot = RegionalLandscape.normal(climate, surfaceElevM, RegionalLandscape.referenceMonth(climate));
                        snowDepthM *= 0.20 + 0.80 * snapshot.snowFraction();
                    }
                    if (sculptedCrowns && skel.distToSummitM() < 200.0) {
                        double wind = Math.hypot(climate.windU(), climate.windV());
                        double lee = -((hEast - rawBedElevM) * climate.windU()
                                + (rawBedElevM - hNorth) * climate.windV()) / (4.0 * Math.max(1.0, wind));
                        double retention = V6DeterministicHash.clamp(1.0 + 0.55 * lee
                                + 0.45 * skel.cirqueBowlAffinity() - 0.28 * skel.ridgeCrestAffinity(), 0.25, 1.75);
                        snowDepthM = Math.min(3.2, snowDepthM * V6DeterministicHash.lerp(retention, 1.0,
                                V6DeterministicHash.smoothRamp(110.0, 200.0, skel.distToSummitM())));
                    }
                    snowBlocks = (int) Math.floor(snowDepthM);
                    snowLayers = Math.min(7, (int) Math.round((snowDepthM - snowBlocks) * 7.0));
                }
            }

            // Keep the flood bench and bars close to the water surface. Thin
            // unconsolidated cover towards the channel, never cut a rock wall.
            if (watersheds && iceBlocks==0 && waterSurfaceY==V6ColumnProfile.NO_WATER
                    && (drainageEligible(situation) || situation==AlpineSituation.GRAVEL_BAR)) {
                int ceiling = drainage(bus).benchY(worldX,worldZ);
                if (ceiling!=Integer.MAX_VALUE) {
                    int limit = situation==AlpineSituation.GRAVEL_BAR ? 1 : Math.max(0,ceiling-bedrockTopY);
                    if (clastBlocks+depositBlocks>limit) {
                        clastBlocks=0;
                        clastRock=null;
                        depositBlocks=Math.min(depositBlocks,limit);
                        if (depositBlocks==0) depositType=null;
                    }
                    int available=Math.max(0,limit-depositBlocks-clastBlocks);
                    snowBlocks=Math.min(snowBlocks,available);
                    if (snowBlocks>=available || available<2) snowLayers=0;
                    solidOrIceTopY=bedrockTopY+depositBlocks+clastBlocks;
                }
            }

            if (hydrography && (snowBlocks>0 || snowLayers>0)) {
                if (basin!=null && basin.shoreAt(worldX,worldZ)) bankSnow=Math.min(bankSnow,4);
                if (basin!=null && basin.besideOutlet(worldX,worldZ)) bankSnow=Math.min(bankSnow,1);
                int eighths = Math.min(bankSnow, snowBlocks*8 + snowLayers);
                snowBlocks=eighths/8;
                snowLayers=eighths%8;
            }

            // Final guard ensuring total column height never exceeds TallWorldSpec.NATURAL_MAX_Y (4000)
            int projectedTop = (waterSurfaceY != V6ColumnProfile.NO_WATER && waterSurfaceY > solidOrIceTopY)
                    ? waterSurfaceY
                    : (solidOrIceTopY + snowBlocks + (snowLayers > 0 ? 1 : 0));
            if (projectedTop > 3996) {
                int excess = projectedTop - 3996;
                bedrockTopY -= excess;
                if (waterSurfaceY != V6ColumnProfile.NO_WATER) waterSurfaceY -= excess;
            }

            if (watersheds) {
                if (situation == AlpineSituation.PROGLACIAL_BRAIDED_OUTWASH_HEAD)
                    situation = AlpineSituation.OUTWASH_PLAIN;
                if (situation == AlpineSituation.CLEAN_RETREATING_ABLATION_TONGUE
                        || situation == AlpineSituation.DEBRIS_MANTLED_SEMI_ABLATED_GLACIER) {
                    situation = icePhase == IcePhase.DEBRIS_MANTLED_ICE_CORE && depositBlocks > 0
                            ? AlpineSituation.DEBRIS_MANTLED_SEMI_ABLATED_GLACIER
                            : AlpineSituation.CLEAN_RETREATING_ABLATION_TONGUE;
                }
                if (hydrography && situation == AlpineSituation.ACCUMULATION_FIRN_CIRQUE && iceBlocks > cavityBlocks) {
                    // A local ELA is a regional predictor. An ice remnant can survive a negative year.
                    var thermal = AlpineSurface.basal(climate.meanSeaLevelTempC()
                            - surfaceElevM * climate.lapseRateCPerM(), geo.heatFluxMwM2(), iceBlocks - cavityBlocks);
                    if (cover.persistedMm() <= cover.iceDemandMm() + 0.91 * thermal.meltLimitMm()) {
                        situation = AlpineSituation.ABLATING_CIRQUE;
                        icePhase = IcePhase.ABLATING_SURFACE_ICE;
                    }
                }
                if (iceBlocks <= cavityBlocks && isGlacierMargin(situation))
                    situation = skel.cirqueBowlAffinity() > 0.46 ? AlpineSituation.CIRQUE_SLOPE : AlpineSituation.EXPOSED_GLACIAL_BED;
                if (situation == AlpineSituation.TALUS_CONES_AND_COLLUVIAL_APRONS && depositBlocks == 0)
                    situation = AlpineSituation.ROCK_WALL;
            }
            var skin = V6ColumnProfile.Cover.NONE;
            if (watersheds && iceBlocks==0 && clastBlocks==0 && depositBlocks>0 && !depositType.gravityFalling()
                    && waterSurfaceY==V6ColumnProfile.NO_WATER && slopeTan<0.74 && snowBlocks==0) {
                boolean near = inundatedBank || basin!=null && basin.footprintAt(worldX,worldZ)
                        || hydrography && (bankSnow<=1 || situation==AlpineSituation.SEEP);
                if (!near && slopeTan<0.14 && projection==Projection.FULL)
                    near = !awayFromWater(bus,worldX,worldZ) || waterways(bus).adjacent(worldX,worldZ);
                if (!hydrography || inundatedBank || AlpineHabitat.retainsSoil(situation,depositBlocks,slopeTan,
                        skel.ridgeCrestAffinity(),skel.distToSummitM(),cover.windLossMm(),cover.snowfallMm())) {
                    skin = AlpineHabitat.choose(situation,depositType,slopeTan,cover,
                            snowLayers,skel.region().inheritedScour(),skel.region().history().retreat(),near);
                    if (rangeNetwork) skin=AlpineHabitat.moistureLimit(skin,climate.moistureIndexIm(),near);
                    if (hydrography && (situation==AlpineSituation.SEEP || inundatedBank) && slopeTan<0.28
                            && snowLayers==0 && cover.soilIce()<0.25)
                        skin=V6ColumnProfile.Cover.WET_SOIL;
                }
            }
            var plant=V6ColumnProfile.Plant.NONE;
            int lens=0;
            if (rangeNetwork && projection==Projection.FULL && waterSurfaceY==V6ColumnProfile.NO_WATER
                    && iceBlocks==0 && clastBlocks==0 && depositBlocks>0) {
                boolean mobile=situation==AlpineSituation.EPHEMERAL_BED || situation==AlpineSituation.UNDERFLOW
                        || situation==AlpineSituation.EXPOSED_SHORE || situation==AlpineSituation.GRAVEL_BAR;
                plant=AlpineHabitat.plant(seed,worldX,worldZ,skin,depositBlocks,slopeTan,cover,
                        snowBlocks*8+snowLayers,mobile);
                if (!mobile && depositBlocks>1) lens=AlpineHabitat.groundIce(cover,transfer.at(worldX,worldZ).soil(),
                        depositType,depositBlocks,slopeTan);
            }
            return new V6ColumnProfile(
                    worldX,
                    worldZ,
                    ID,
                    situation.subsystemId(),
                    situation.situationId(),
                    bedrockTopY,
                    deepBasalLitho.rockType(),
                    surfaceBedrock,
                    depositType,
                    depositBlocks,
                    clastRock,
                    clastBlocks,
                    icePhase,
                    iceBlocks,
                    cavityBlocks,
                    waterSurfaceY,
                    snowBlocks,
                    snowLayers,
                    provenance,
                    slopeTan,
                    geo.heatFluxMwM2(),
                    waterKind, skin, level, groundwaterY, plant, lens
            );
        }

        private static boolean isGlacierMargin(AlpineSituation situation) {
            return switch (situation) {
                case ACTIVE_VALLEY_GLACIER_TRUNK, CLEAN_RETREATING_ABLATION_TONGUE,
                     DEBRIS_MANTLED_SEMI_ABLATED_GLACIER, GEOTHERMAL_ENHANCED_COLLAPSING_GLACIER,
                     ACCUMULATION_FIRN_CIRQUE, HANGING_SIDE_CIRQUE -> true;
                default -> false;
            };
        }

        private boolean unsupportedMargin(FoundationFieldBus bus, int x, int z, int attempt,
                                          int rock, int base, int thickness) {
            boolean downhill = false;
            for (int i = 0; i < 4; i++) {
                int dx = i == 0 ? 1 : i == 1 ? -1 : 0;
                int dz = i == 2 ? 1 : i == 3 ? -1 : 0;
                var next = synthesizeColumn(bus, x + dx, z + dz, attempt, Projection.ICE_CONTACT);
                // A shared face requires a common occupied metre. Exclude basal
                // water, air and surface debris. Mutual support survives in both
                // columns, independently of the order in which they are generated.
                int floor = next.mineralGroundTopY();
                if (next.iceThicknessBlocks() > 0
                        && floor + next.subglacialCavityBlocks() < base + thickness
                        && base < floor + next.iceThicknessBlocks()) return false;
                downhill |= rock - next.bedrockTopY() > SNOW_SHEDDING_TAN;
            }
            return downhill;
        }

        private boolean awayFromWater(FoundationFieldBus bus, int x, int z) {
            var net = drainage(bus);
            return net.sampleAt(x+1,z,true) == null && net.sampleAt(x-1,z,true) == null
                    && net.sampleAt(x,z+1,true) == null && net.sampleAt(x,z-1,true) == null;
        }

        private AlpineSituation resolveSituation(AlpinePointContext ctx,
                TectonicSkeletonExtractor.SummitStyle summitStyle, AlpineCirqueBasin basin) {
            if (ctx.skel().region() != null && basin != null) {
                int x = ctx.worldX(), z = ctx.worldZ();
                if (coupledSurface && basin.report().state() == AlpineCirqueBasin.State.GLACIER_FILLED) {
                    if (ctx.skel().cirqueBowlAffinity() > 0.34 && ctx.skel().distToSummitM() > (catchments ? crownReach(ctx) : 58)
                            && ctx.skel().ridgeCrestAffinity() < 0.48) return AlpineSituation.ACCUMULATION_FIRN_CIRQUE;
                    basin = null;
                }
                if (basin != null && basin.wetAt(x,z))
                    return basin.report().iceCovered() ? AlpineSituation.ICE_COVERED_LAKE : AlpineSituation.OVERDEEPENED_TARN_CIRQUE;
                if (watersheds && basin != null) {
                    if (basin.outflowAt(x,z)) return AlpineSituation.LAKE_OUTLET;
                    if (basin.washAt(x,z)) return AlpineSituation.EPHEMERAL_BED;
                    if (basin.seepAt(x,z)) return AlpineSituation.SEEP;
                    if (basin.shoreAt(x,z)) return AlpineSituation.CIRQUE_MARGIN;
                    if (basin.footprintAt(x,z) && basin.report().belowSill()) return AlpineSituation.EXPOSED_SHORE;
                    if (basin.footprintAt(x,z) && basin.report().stage() != null
                            && basin.report().stage().storage() == AlpineLakeTree.Storage.WET_FLOOR)
                        return AlpineSituation.SEASONAL_BASIN;
                }
                if (basin != null && !coupledSurface && (basin.shoreAt(x, z) || basin.spillwayAt(x, z))) return AlpineSituation.CIRQUE_MARGIN;
                if (basin != null && ((coupledSurface ? basin.footprintAt(x,z) : basin.controlsSurfaceAt(x, z))
                        || (x == basin.report().site().x() && z == basin.report().site().z()))) {
                    return switch (basin.report().state()) {
                        case UNRESOLVED -> AlpineSituation.UNRESOLVED_BASIN;
                        case ICE_BOUND -> AlpineSituation.FROZEN_BASIN;
                        case INFILLED -> AlpineSituation.INFILLED_BASIN;
                        case WATER_DEFICIT -> basin.report().budget().net() > -0.20 * basin.report().footprintM2()
                                ? AlpineSituation.SEASONAL_BASIN : AlpineSituation.BREACHED_OR_PERMEABLE_DRY_CIRQUE;
                        default -> AlpineSituation.BREACHED_OR_PERMEABLE_DRY_CIRQUE;
                    };
                }
            }
            if (!coupledSurface && basin != null && basin.controlsSurfaceAt(ctx.worldX(), ctx.worldZ())) {
                return basin.wetAt(ctx.worldX(), ctx.worldZ()) ? AlpineSituation.OVERDEEPENED_TARN_CIRQUE
                        : AlpineSituation.BREACHED_OR_PERMEABLE_DRY_CIRQUE;
            }
            var skel = ctx.skel();
            if (revisedTerrain && skel.distToSummitM() <= (catchments ? crownReach(ctx) : 58.0)) {
                if (skel.region() != null && summitStyle != TectonicSkeletonExtractor.SummitStyle.BROAD_CAP
                        && (skel.region().erodedSides() < 3 || skel.cirqueOpeningCount() < 3)) {
                    return AlpineSituation.STRUCTURAL_SUMMIT;
                }
                return switch (summitStyle) {
                    case BROAD_CAP -> AlpineSituation.LOW_GLACIATION_BROAD_SUMMIT_CAP;
                    case NARROW_MONOLITH -> AlpineSituation.TALL_NARROW_MONOLITH_HORN;
                    case STOCKY_POLYHEDRAL -> AlpineSituation.LOW_STOCKY_POLYHEDRAL_HORN;
                    case ASYMMETRIC -> AlpineSituation.ASYMMETRIC_SKEWED_HORN;
                    case SYMMETRIC -> AlpineSituation.SYMMETRIC_PYRAMIDAL_HORN;
                };
            }
            if (cirqueBasins) {
                var candidate = (catchments ? CATCHMENT_TREE : REVISED_SITUATION_TREE).evaluatePayload(ctx);
                if (skel.region() != null) {
                    var evidence = skel.region();
                    boolean glacial = evidence.inheritedScour() >= 0.10;
                    if (candidate == AlpineSituation.KNIFE_EDGED_ARETE && !evidence.opposedHeadwalls()) {
                        return AlpineSituation.BEDROCK_SPUR;
                    }
                    if (candidate == AlpineSituation.GLACIAL_COL_SADDLE && !evidence.opposedHeadwalls()) {
                        return AlpineSituation.STRUCTURAL_COL;
                    }
                if (candidate == AlpineSituation.OVERDEEPENED_TARN_CIRQUE)
                    return watersheds ? AlpineSituation.CIRQUE_SLOPE : AlpineSituation.UNRESOLVED_BASIN;
                    if (candidate == AlpineSituation.HANGING_TRIBUTARY_MOUTH && skel.hangingDropM() < 6) {
                        candidate = AlpineSituation.PARABOLIC_U_TROUGH;
                    }
                    if (!glacial) {
                        return switch (candidate) {
                            case TALUS_CONES_AND_COLLUVIAL_APRONS, RELICT_ROCK_GLACIER_TONGUE,
                                    ASYMMETRIC_STRUCTURAL_RIDGE, BEDROCK_SPUR, STRUCTURAL_COL -> candidate;
                            default -> AlpineSituation.FLUVIAL_VALLEY;
                        };
                    }
                    if (evidence.history().supply() < 0.10 && skel.supraElaIceSupply() < 0.10
                            && (candidate == AlpineSituation.ACCUMULATION_FIRN_CIRQUE
                            || candidate == AlpineSituation.HANGING_SIDE_CIRQUE)) {
                        return AlpineSituation.BREACHED_OR_PERMEABLE_DRY_CIRQUE;
                    }
                }
                return candidate == AlpineSituation.OVERDEEPENED_TARN_CIRQUE
                        ? AlpineSituation.BREACHED_OR_PERMEABLE_DRY_CIRQUE : candidate;
            }
            if (revisedTerrain && skel.cirqueBowlAffinity() > 0.0 && skel.cirqueTarnEligible()
                    && !ctx.isAridRegime() && ctx.bedLitho().rockType() != ScientificRockType.LIMESTONE
                    && ctx.rawBedElevationM() < ctx.localElaM() - 45.0
                    && ctx.rawBedElevationM() < skel.cirqueSpillSillM() - 1.0) {
                return AlpineSituation.OVERDEEPENED_TARN_CIRQUE;
            }
            return (revisedTerrain ? REVISED_SITUATION_TREE : SITUATION_TREE).evaluatePayload(ctx);
        }

        private static boolean drainageEligible(AlpineSituation situation) {
            return switch (situation) {
                case FLUVIAL_VALLEY, PARABOLIC_U_TROUGH, STEPPED_RIEGEL_AND_PATERNOSTER_BASINS,
                     HANGING_TRIBUTARY_MOUTH, PROGLACIAL_BRAIDED_OUTWASH_HEAD,
                     ALPINE_ANTECEDENT_GORGE_OUTLET -> true;
                default -> false;
            };
        }

        private record IceFeed(int bed, int roof, double summitX, double summitZ, ScientificRockType source) {}

        // Sample the unmantled ice geometry directly. Calling synthesizeColumn here
        // would recurse into the same junction when following a neighboring arm.
        private IceFeed iceFeed(FoundationFieldBus bus, int x, int z) {
            var point = samplePoint(bus, x, z);
            var s = point.skeleton();
            double h = V6DeterministicHash.clamp(point.continuousBedrockElevationM(), -460, 4985);
            var context = new AlpinePointContext(x, z, bus.crustAt(x, z), bus.stressAt(x, z),
                    bus.magmaAt(x, z), bus.geothermalAt(x, z), bus.lithologyAt(x, (int) Math.round(s.summitElevationM()), z),
                    bus.lithologyAt(x, (int) Math.round(h), z), bus.climateAt(x, z), bus.localElaElevationM(x, z), s, h);
            if (resolveSituation(context, point.summitStyle(), basin(bus, point.cirqueSite())) != AlpineSituation.ACTIVE_VALLEY_GLACIER_TRUNK) return null;
            int depth = activeIceDepth(bus, context);
            if (depth < 8) return null;
            int bed = V6WorldIdentity.toWorldY(h);
            var rock = bus.lithologyAt((int) Math.round(s.primarySummitX()), (int) Math.round(s.summitElevationM()),
                    (int) Math.round(s.primarySummitZ())).rockType();
            return new IceFeed(bed, bed + depth, s.primarySummitX(), s.primarySummitZ(), rock);
        }

        private int activeIceDepth(FoundationFieldBus bus, AlpinePointContext c) {
            int x = c.worldX(), z = c.worldZ();
            double east = sampleBedrock(bus, x + 4, z);
            double north = sampleBedrock(bus, x, z - 4);
            double slope = Math.hypot(east - c.rawBedElevationM(), north - c.rawBedElevationM()) / 4.0;
            int depth=AlpineMicroforms.sample(AlpineSituation.ACTIVE_VALLEY_GLACIER_TRUNK, c, bus.worldSeed(),
                    V6DeterministicHash.hashCoords(bus.worldSeed() ^ 0xC010_9911L, x, z), slope, null, true, iceProfile,
                    firnSlope(bus, c, slope)).iceDepth();
            if (!catchments) return depth;
            var p=RegionalLandscape.from(bus).relief().at(x,z);
            return p==null ? depth : AlpineReach.retainedIce(bus,p,c,transfers(bus).cover(x,z),depth);
        }

        private LithologyProvenanceVector confluenceCargo(FoundationFieldBus bus, AlpinePointContext c, int depth) {
            var s = c.skel();
            if (depth < 8 || s.troughCrossDistM() > Math.min(4, 0.045 * s.troughHalfWidthM())) return null;
            int x = c.worldX(), z = c.worldZ();
            double dx = s.primarySummitX() - x, dz = s.primarySummitZ() - z;
            double distance = Math.hypot(dx, dz);
            if (distance < 1) return null;
            double across = Math.clamp(s.troughHalfWidthM() * 0.16, 8, 15) / distance;
            double along = Math.min(10, depth * 0.45) / distance;
            int bed = V6WorldIdentity.toWorldY(c.rawBedElevationM());
            for (int direction : new int[]{1, -1}) {
                double ax = -direction * dz * along, az = direction * dx * along;
                int lx = (int) Math.round(ax + dx * across), lz = (int) Math.round(az + dz * across);
                int rx = (int) Math.round(ax - dx * across), rz = (int) Math.round(az - dz * across);
                var left = iceFeed(bus, x + lx, z + lz);
                if (left == null || left.roof() <= bed + depth + 1) continue;
                var right = iceFeed(bus, x + rx, z + rz);
                if (right == null || right.roof() <= bed + depth + 1
                        || Math.hypot(left.summitX() - right.summitX(), left.summitZ() - right.summitZ()) < 120) continue;
                if (connectedIce(bus, x, z, bed, depth, lx, lz)
                        && connectedIce(bus, x, z, bed, depth, rx, rz)) {
                    return LithologyProvenanceVector.blend(LithologyProvenanceVector.single(left.source()),
                            left.roof() - left.bed(), LithologyProvenanceVector.single(right.source()), right.roof() - right.bed());
                }
            }
            return null;
        }

        private boolean connectedIce(FoundationFieldBus bus, int x, int z, int bed, int depth, int dx, int dz) {
            int roof = bed + depth;
            int steps = Math.abs(dx) + Math.abs(dz);
            for (int i = 1; i <= steps; i++) {
                int ox = (int) Math.round((double) i * Math.abs(dx) / steps);
                int oz = i - ox;
                var feed = iceFeed(bus, x + Integer.signum(dx) * ox, z + Integer.signum(dz) * oz);
                if (feed == null || Math.min(roof, feed.roof()) - Math.max(bed, feed.bed()) < 4) return false;
                bed = feed.bed();
                roof = feed.roof();
            }
            return true;
        }

        AlpineDrainage drainage(FoundationFieldBus bus) {
            DrainageEntry current = drainageEntry;
            if (current != null && current.bus() == bus) return current.drainage();
            synchronized (this) {
                current = drainageEntry;
                if (current == null || current.bus() != bus) {
                    var network = new AlpineDrainage(bus.worldSeed(), (x, z) -> {
                        var point = samplePoint(bus, x, z);
                        var skeleton = point.skeleton();
                        int elevation = (int) Math.round(point.continuousBedrockElevationM());
                        var lithology = bus.lithologyAt(x, elevation, z);
                        var climate = bus.climateAt(x, z);
                        var context = new AlpinePointContext(x, z, bus.crustAt(x, z), bus.stressAt(x, z),
                                bus.magmaAt(x, z), bus.geothermalAt(x, z),
                                bus.lithologyAt(x, (int) Math.round(skeleton.summitElevationM()), z), lithology,
                                climate, bus.localElaElevationM(x, z), skeleton, point.continuousBedrockElevationM());
                        AlpineSituation situation = alpineReaches ? resolveSituation(context, point.summitStyle(), basin(bus, point.cirqueSite()))
                                : REVISED_SITUATION_TREE.evaluatePayload(context);
                    double waterBalance = rangeNetwork ? 0 : surfaceWaterBalance(climate, elevation, lithology.permeabilityLog10());
                        boolean alluvial = alpineReaches && skeleton.troughHalfWidthM() >= 45.0
                                && (situation == AlpineSituation.PROGLACIAL_BRAIDED_OUTWASH_HEAD
                                || situation == AlpineSituation.PARABOLIC_U_TROUGH
                                || situation == AlpineSituation.STEPPED_RIEGEL_AND_PATERNOSTER_BASINS);
                    var section=rangeNetwork && !catchments ? RegionalLandscape.from(bus).ranges().at(x,z) : null;
                    var valley=catchments ? RegionalLandscape.from(bus).relief().at(x,z) : null;
                    boolean localBed=(section==null || !section.floor()) && (valley==null || !valley.floor());
                    return new AlpineDrainage.TerrainPoint(V6WorldIdentity.toWorldY(point.continuousBedrockElevationM()),
                            waterBalance, localBed && drainageEligible(situation), lithology.rockType(), localBed && alluvial,
                                alpineReaches && situation == AlpineSituation.HANGING_TRIBUTARY_MOUTH
                                        ? skeleton.hangingDropM() : 0.0,
                                context.skel().region() != null
                                        ? RegionalLandscape.normal(climate, elevation, RegionalLandscape.referenceMonth(climate)).meanC() <= -3
                            : climate.meanSeaLevelTempC() - climate.lapseRateCPerM() * elevation <= -3.0,
                            rangeNetwork ? AlpineRunoff.source(climate,elevation,skeleton.supraElaIceSupply()>0.3
                                    && elevation<bus.localElaElevationM(x,z)) : null);
                    }, RegionalLandscape.from(bus) != null, watersheds, hydrography,catchments ? (x,z)->{
                        var frame=RegionalLandscape.from(bus);
                        var networkGrid=frame.network();
                        int step=com.geolab.worldgen.v6.prebatch.FrozenPreBatchTile.CELL_STEP_M;
                        var basin=networkGrid.reach(Math.floorDiv(x,step),Math.floorDiv(z,step));
                        var point=samplePoint(bus,x,z);
                        var rock=bus.lithologyAt(x,(int)Math.round(point.continuousBedrockElevationM()),z);
                        var snow=transfers(bus).cover(x,z);
                        boolean recharge=snow.meltMm()>snow.sublimatedMm() && snow.meltMm()>snow.rainMm();
                        boolean donor=basin.inletCount()>1 && basin.tributaryCells()>0 || recharge
                                && point.skeleton().supraElaIceSupply()>0 && snow.persistedMm()>0;
                        boolean loss=rock.permeabilityLog10()>-12.9 && snow.soilIce()<0.25;
                        double opening=Math.sqrt(basin.localAreaCells())/(1+Math.sqrt(basin.localAreaCells()))
                                /(1+point.skeleton().longitudinalSlope())*(1-0.45*snow.soilIce());
                        return new AlpineDrainage.Contact(donor,loss,opening);
                    } : null);
                    current = new DrainageEntry(bus, network);
                    drainageEntry = current;
                }
                return current.drainage();
            }
        }

        private static double surfaceWaterBalance(FoundationFieldBus.PlanetaryClimateSample climate,
                                                   int elevation, double permeability) {
            double localTemperature = climate.meanSeaLevelTempC() - climate.lapseRateCPerM() * elevation;
            double evaporativeDemand = Math.max(0.0, localTemperature + 5.0) * 30.0;
            double infiltration = climate.annualPrecipMm()
                    * V6DeterministicHash.smoothRamp(-15.0, -10.5, permeability);
            return climate.annualPrecipMm() - evaporativeDemand - infiltration;
        }

        private PondLayout pondLayout(FoundationFieldBus bus, PondCandidate candidate, int attempt, boolean rock) {
            int slot = (int) V6DeterministicHash.hashCoords(0L, candidate.x(), candidate.z()) & (POND_CACHE_SIZE - 1);
            var cached = pondCache.get(slot);
            if (cached != null && cached.matches(bus, candidate, attempt, rock)) {
                return cached.layout();
            }
            synchronized (pondCache) {
                cached = pondCache.get(slot);
                if (cached != null && cached.matches(bus, candidate, attempt, rock)) {
                    return cached.layout();
                }
                var layout = AlpineMicroforms.provePond(candidate, (x, z) -> {
                    V6ColumnProfile profile = synthesizeColumn(bus, x, z, attempt, Projection.STRUCTURE);
                    boolean supportsWater = rock
                            ? AlpineSituation.OVERDEEPENED_TARN_CIRQUE.situationId().equals(profile.situationId())
                            : (AlpineSituation.DEBRIS_MANTLED_SEMI_ABLATED_GLACIER.situationId().equals(profile.situationId())
                                    || watersheds && AlpineSituation.CLEAN_RETREATING_ABLATION_TONGUE.situationId()
                                    .equals(profile.situationId())) && profile.iceThicknessBlocks() >= 5;
                    if (rock && supportsWater) {
                        int elevation = V6WorldIdentity.toTrueElevationMetres(profile.bedrockTopY());
                        var bed = bus.lithologyAt(x, elevation, z);
                        supportsWater = bed.permeabilityLog10() < -13.2
                                && surfaceWaterBalance(bus.climateAt(x, z), elevation, bed.permeabilityLog10()) > 0.0;
                    }
                    return new PondSurface(profile.solidOrIceTopY(), supportsWater, profile.hasStandingWater());
                });
                pondCache.set(slot, new PondEntry(bus, candidate, attempt, rock, layout));
                return layout;
            }
        }

        private AlpineRockfall.Parcel rockfall(FoundationFieldBus bus, int x, int z) {
            var link = AlpineRockfall.link(transfers(bus), x,z);
            if (link == null) return null;
            int sx = link.wallX(), sz = link.wallZ(), tx = link.footX(), tz = link.footZ();
            var source = samplePoint(bus,sx,sz);
            if (source.cirqueSite() != null || samplePoint(bus,tx,tz).cirqueSite() != null
                    || AlpineMicroforms.pondCandidate(bus.worldSeed(),tx,tz) != null) return null;
            var wall = synthesizeColumn(bus,sx,sz,0,Projection.BEFORE_ROCKFALL);
            if (wall.localSlopeTan() < 0.9 || wall.solidOrIceTopY() != wall.bedrockTopY()
                    || !awayFromWater(bus,sx,sz) || !awayFromWater(bus,tx,tz)) return null;
            var foot = synthesizeColumn(bus,tx,tz,0,Projection.BEFORE_ROCKFALL);
            int floor = V6WorldIdentity.toWorldY(source.continuousBedrockElevationM())
                    - (int) AlpineBedrockLedges.MAX_DISPLACEMENT_M;
            return AlpineRockfall.resolve(link,bus,wall,floor,foot);
        }

        private static int talusDepth(AlpineSlopeTransfers.Cover cover, double frictionDeg, double slope) {
            double repose = Math.tan(Math.toRadians(frictionDeg));
            double stable = 1.0 - V6DeterministicHash.smoothRamp(0.48 * repose, repose, slope);
            return (int) Math.round(Math.min(8, cover.debrisM() * stable));
        }

        private boolean hasStableTalusSurface(FoundationFieldBus bus, int x, int z, int attempt, double frictionDeg) {
            V6ColumnProfile east = synthesizeColumn(bus, x + 8, z, attempt, Projection.STRUCTURE);
            V6ColumnProfile west = synthesizeColumn(bus, x - 8, z, attempt, Projection.STRUCTURE);
            V6ColumnProfile south = synthesizeColumn(bus, x, z + 8, attempt, Projection.STRUCTURE);
            V6ColumnProfile north = synthesizeColumn(bus, x, z - 8, attempt, Projection.STRUCTURE);
            double dx = maximumSurfaceDifference(east, west) / 16.0;
            double dz = maximumSurfaceDifference(south, north) / 16.0;
            return Math.hypot(dx, dz) <= Math.tan(Math.toRadians(V6DeterministicHash.clamp(frictionDeg, 29.0, 38.5)));
        }

        private static double maximumSurfaceDifference(V6ColumnProfile a, V6ColumnProfile b) {
            int aLow = a.depositType() == ScientificDepositType.TALUS_BRECCIA ? a.bedrockTopY() : a.solidOrIceTopY();
            int bLow = b.depositType() == ScientificDepositType.TALUS_BRECCIA ? b.bedrockTopY() : b.solidOrIceTopY();
            return Math.max(Math.abs(a.solidOrIceTopY() - bLow), Math.abs(b.solidOrIceTopY() - aLow));
        }

        @Override
        public com.geolab.worldgen.v6.spi.LithologyProvenanceVector expectedUpstreamProvenance(
                FoundationFieldBus bus, int worldX, int worldZ) {
            if (revisedTerrain) {
                var point = samplePoint(bus, worldX, worldZ);
                var skeleton = point.skeleton();
                if (rangeNetwork && !catchments) {
                    var profile=RegionalLandscape.from(bus).ranges().at(worldX,worldZ);
                    if (profile!=null && profile.floor()) return skeleton.upstreamProvenance();
                }
                double elevation = V6DeterministicHash.clamp(point.continuousBedrockElevationM(), -460.0, 4985.0);
                var context = new AlpinePointContext(worldX, worldZ, bus.crustAt(worldX, worldZ),
                        bus.stressAt(worldX, worldZ), bus.magmaAt(worldX, worldZ), bus.geothermalAt(worldX, worldZ),
                        bus.lithologyAt(worldX, (int) Math.round(skeleton.summitElevationM()), worldZ),
                        bus.lithologyAt(worldX, (int) Math.round(elevation), worldZ), bus.climateAt(worldX, worldZ),
                        bus.localElaElevationM(worldX, worldZ), skeleton, elevation);
                var situation = resolveSituation(context, point.summitStyle(), basin(bus, point.cirqueSite()));
                if (routedSurface) {
                    var parcel = rockfall(bus, worldX, worldZ);
                    if (parcel != null && !parcel.startsAt(worldX,worldZ)) {
                        int h = V6WorldIdentity.toTrueElevationMetres(parcel.oldWallY());
                        return LithologyProvenanceVector.single(bus.lithologyAt(parcel.wallX(),h,parcel.wallZ()).rockType());
                    }
                }
                if (coupledSurface && !routedSurface && situation == AlpineSituation.TALUS_CONES_AND_COLLUVIAL_APRONS
                        && skeleton.cirqueBowlAffinity() < 0.34) {
                    var cover = transfers(bus).cover(worldX, worldZ);
                    double riseX = sampleBedrock(bus, worldX + 4, worldZ) - elevation;
                    double riseZ = elevation - sampleBedrock(bus, worldX, worldZ - 4);
                    var source = cover.source();
                    if (source != null && talusDepth(cover, context.bedLitho().frictionAngleDeg(),
                            Math.hypot(riseX / 4.0, riseZ / 4.0)) > 0) {
                        int x = AlpineSlopeTransfers.center(source.i()), z = AlpineSlopeTransfers.center(source.j());
                        return LithologyProvenanceVector.single(bus.lithologyAt(x,
                                (int) Math.round(sampleBedrock(bus, x, z)),z).rockType());
                    }
                }
                if (alpineReaches && situation == AlpineSituation.ACTIVE_VALLEY_GLACIER_TRUNK
                        && skeleton.troughCrossDistM() <= 4) {
                    var mixed = confluenceCargo(bus, context, activeIceDepth(bus, context));
                    if (mixed!=null) return mixed;
                }
                if (drainageEligible(situation)) {
                    var channel = drainage(bus).sampleAt(worldX, worldZ, alpineReaches);
                    if (channel != null) return channel.localCargo();
                }
                return skeleton.upstreamProvenance();
            }
            return sampleSkeleton(bus, worldX, worldZ).upstreamProvenance();
        }

        @Override
        public long estimatedRetainedBytes() {
            return revisedTerrain ? 96L * 1024L + AlpineDrainage.MAX_RETAINED_BYTES
                    + (cirqueBasins ? BASIN_CACHE_BYTES : 0L)
                    + (watersheds ? 960L * 1024 : 0L)
                    + (rangeNetwork ? 512L * 1024 : 0L)
                    + (coupledSurface ? AlpineSlopeTransfers.CACHE_BYTES : 0L) : 0L;
        }

        @Override
        public List<BoundaryConnection> auditConnections(FoundationFieldBus bus, int minX, int minZ,
                int maxXExclusive, int maxZExclusive, int attempt) {
            if (!revisedTerrain) return List.of();
            var connections = new ArrayList<BoundaryConnection>();
            int windowSize = AlpineDrainage.WINDOW_SIZE_M;
            for (int wz = Math.floorDiv(minZ, windowSize); wz <= Math.floorDiv(maxZExclusive - 1, windowSize); wz++) {
                for (int wx = Math.floorDiv(minX, windowSize); wx <= Math.floorDiv(maxXExclusive - 1, windowSize); wx++) {
                    for (var edge : drainage(bus).connectionsAtWindow(wx * windowSize, wz * windowSize)) {
                        if (edge.sourceX() < minX || edge.sourceX() >= maxXExclusive
                                || edge.sourceZ() < minZ || edge.sourceZ() >= maxZExclusive) continue;
                        var emitted = new PortState(Long.toUnsignedString(edge.edgeId()),
                                new ElevationGradePort(V6WorldIdentity.toTrueElevationMetres(edge.sourceFloorY() + 1),
                                        edge.grade(), 3.0),
                                rangeNetwork ? HydroCryoPhasePort.graded(
                                        BoundaryPortContract.maskOf(HydroCryoPhase.COLD_CHANNEL_RUNOFF),
                                        supplyGrade(bus,edge.sourceX(),edge.sourceZ())) :
                                new HydroCryoPhasePort(BoundaryPortContract.maskOf(HydroCryoPhase.COLD_CHANNEL_RUNOFF),
                                        Math.max(0.15, edge.localContributingAreaM2() / 4096.0)),
                                new SedimentCargoPort(BoundaryPortContract.maskOf(GrainClass.COARSE_BRAIDED_GRAVEL),
                                        edge.expectedSourceProvenance()), BaseLevelRegime.GLACIAL_VALLEY_FLOOR);
                        connections.add(new BoundaryConnection(Long.toUnsignedString(edge.edgeId()), edge.sourceX(),
                                edge.sourceZ(), edge.targetX(), edge.targetZ(), edge.sourceFloorY(), edge.targetFloorY(),
                                emitted, CHANNEL_ACCEPTANCE, edge.expectedSourceProvenance(),
                                edge.expectedTargetProvenance(), edge.boundaryOutlet()));
                    }
                }
            }
            return List.copyOf(connections);
        }

        @Override
        public PortState emittedOutletPort(FoundationFieldBus bus, int worldX, int worldZ) {
            return emittedOutletPort(bus, worldX, worldZ, 0);
        }

        @Override
        public PortState emittedOutletPort(FoundationFieldBus bus, int worldX, int worldZ, int mainAttempt) {
            V6ColumnProfile col = synthesizeColumn(bus, worldX, worldZ, mainAttempt);
            return emittedOutletPort(bus, worldX, worldZ, mainAttempt, col);
        }

        private int supplyGrade(FoundationFieldBus bus,int x,int z) {
            var frame=RegionalLandscape.from(bus);
            var p=catchments ? null : frame.ranges().at(x,z);
            if (catchments) {
                var profile=frame.relief().at(x,z);
                if (profile!=null && profile.floor()) return AlpineReach.evidence(bus,frame.relief(),profile).supply().ordinal();
            }
            if (p!=null && p.floor()) return AlpineRunoff.region(bus,frame.ranges(),p).supply().ordinal();
            var basin=basin(bus,samplePoint(bus,x,z).cirqueSite());
            if (basin!=null && basin.report().stage()!=null && basin.report().stage().supply()!=null
                    && (basin.wetAt(x,z) || basin.outflowAt(x,z))) return basin.report().stage().supply().ordinal();
            var n=frame.network().node(Math.floorDiv(x,128),Math.floorDiv(z,128));
            return AlpineRunoff.local(bus,n,transfers(bus).at(n.worldX(),n.worldZ())).supply().ordinal();
        }

        /** Legacy mean volume rate per metre of wetted width at a sampled water port. */
        private double specificDischarge(FoundationFieldBus bus, V6ColumnProfile c, int attempt,
                                          AlpineDrainage.ChannelSample channel) {
            if (!c.hasFlowingWater()) return 0;
            int x=c.worldX(), z=c.worldZ();
            double annual;
            if (c.situationId().equals(AlpineSituation.LAKE_OUTLET.situationId())) {
                var lake=basin(bus,samplePoint(bus,x,z).cirqueSite());
                annual=lake==null ? 0 : lake.report().annualOverflowM3();
            } else if (channel!=null) {
                double balance=surfaceWaterBalance(bus.climateAt(x,z),
                        V6WorldIdentity.toTrueElevationMetres(c.solidOrIceTopY()),
                        bus.lithologyAt(x,V6WorldIdentity.toTrueElevationMetres(c.bedrockTopY()),z).permeabilityLog10());
                annual=channel.dischargeShare()*channel.localContributingAreaM2()*Math.max(0,balance)/1000;
            } else annual=waterways(bus).supplyingReach(x,z).outgoing();
            int width=Integer.MAX_VALUE;
            for (int axis=0;axis<2;axis++) {
                int span=1;
                for (int sign=-1;sign<=1;sign+=2) for (int i=1;i<=16;i++) {
                    int dx=axis==0 ? i*sign : 0;
                    int dz=axis==0 ? 0 : i*sign;
                    var other=synthesizeColumn(bus,x+dx,z+dz,attempt,Projection.FULL);
                    if (!other.hasFlowingWater()) break;
                    span++;
                }
                width=Math.min(width,span);
            }
            return annual/(31_557_600.0*width);
        }

        @Override
        public PortState emittedOutletPort(FoundationFieldBus bus, int worldX, int worldZ, int mainAttempt,
                                           V6ColumnProfile col) {
            SkeletonSample skel = sampleSkeleton(bus, worldX, worldZ);
            AlpineSituation matched = AlpineSituation.PARABOLIC_U_TROUGH;
            for (AlpineSituation s : AlpineSituation.values()) {
                if (s.situationId().equals(col.situationId())) {
                    matched = s;
                    break;
                }
            }
            double elevM = V6WorldIdentity.toTrueElevationMetres(col.solidOrIceTopY());
            double qSpec = Math.max(0.15, skel.supraElaIceSupply() * 2.4);
            var channel = revisedTerrain && col.surfaceWaterKind() == SurfaceWaterKind.FLOWING
                    ? drainage(bus).sampleAt(worldX, worldZ) : null;
            int phase=col.hasFlowingWater() ? BoundaryPortContract.maskOf(HydroCryoPhase.COLD_CHANNEL_RUNOFF)
                    : matched.emittedPhaseMask();
            if (hydrography) {
                qSpec=rangeNetwork ? 0 : specificDischarge(bus,col,mainAttempt,channel);
                if (col.hasStandingWater()) phase=BoundaryPortContract.maskOf(HydroCryoPhase.STANDING_WATER_BODY);
                else if (!col.hasFlowingWater() && col.iceThicknessBlocks()==0)
                    phase=BoundaryPortContract.maskOf(HydroCryoPhase.DRY_EPHEMERAL);
            }
            return new PortState(
                    matched.situationId(),
                    new ElevationGradePort(!col.hasFlowingWater() ? elevM : V6WorldIdentity.toTrueElevationMetres(col.waterSurfaceY()),
                            channel == null ? skel.longitudinalSlope() : channel.grade(), skel.troughHalfWidthM() * 2.0),
                    rangeNetwork ? HydroCryoPhasePort.graded(phase,col.hasSurfaceWater()
                            ? supplyGrade(bus,worldX,worldZ) : matched==AlpineSituation.EPHEMERAL_BED ? 1 : 0)
                            : new HydroCryoPhasePort(phase,
                            hydrography || channel == null ? qSpec : channel.dischargeShare()
                                    * Math.max(0.15, channel.localContributingAreaM2() / 4096.0)),
                    new SedimentCargoPort(matched.emittedGrainMask(), col.provenance()),
                    matched.baseLevelRegime()
            );
        }
    }
}
