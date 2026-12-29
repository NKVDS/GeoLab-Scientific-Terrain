package com.geolab.worldgen.v6.modules.alpine;

import com.geolab.worldgen.v6.spi.BoundaryPortContract;
import com.geolab.worldgen.v6.spi.BoundaryPortContract.BaseLevelRegime;
import com.geolab.worldgen.v6.spi.BoundaryPortContract.GrainClass;
import com.geolab.worldgen.v6.spi.BoundaryPortContract.HydroCryoPhase;

/**
 * Complete 24 situations and edge-case variants across the 6 subsystems of Phase-1
 * Glaciated Alpine System ({@code geolab:glaciated_alpine}), as specified in {@code docs/v6/06}.
 */
public enum AlpineSituation {
    // --- Subsystem 1: Summits & Crests (8) ---
    SYMMETRIC_PYRAMIDAL_HORN(
            "SUMMIT_AND_CREST", "symmetric_pyramidal_horn",
            "对称多面金字塔角峰", BaseLevelRegime.OROGENIC_HIGH_RELIEF,
            BoundaryPortContract.maskOf(HydroCryoPhase.SOLID_ACTIVE_ICE, HydroCryoPhase.DRY_EPHEMERAL),
            BoundaryPortContract.maskOf(GrainClass.BEDROCK_MONOLITH, GrainClass.ANGULAR_BOULDER_TALUS)),
    ASYMMETRIC_SKEWED_HORN(
            "SUMMIT_AND_CREST", "asymmetric_skewed_horn",
            "单侧深切偏斜角峰", BaseLevelRegime.OROGENIC_HIGH_RELIEF,
            BoundaryPortContract.maskOf(HydroCryoPhase.SOLID_ACTIVE_ICE, HydroCryoPhase.DRY_EPHEMERAL),
            BoundaryPortContract.maskOf(GrainClass.BEDROCK_MONOLITH, GrainClass.ANGULAR_BOULDER_TALUS)),
    TALL_NARROW_MONOLITH_HORN(
            "SUMMIT_AND_CREST", "tall_narrow_monolith_horn",
            "花岗/石英岩高耸窄岩塔峰", BaseLevelRegime.OROGENIC_HIGH_RELIEF,
            BoundaryPortContract.maskOf(HydroCryoPhase.SOLID_ACTIVE_ICE, HydroCryoPhase.DRY_EPHEMERAL),
            BoundaryPortContract.maskOf(GrainClass.BEDROCK_MONOLITH, GrainClass.ANGULAR_BOULDER_TALUS)),
    LOW_STOCKY_POLYHEDRAL_HORN(
            "SUMMIT_AND_CREST", "low_stocky_polyhedral_horn",
            "宽基多面变质沉积岩角峰", BaseLevelRegime.OROGENIC_HIGH_RELIEF,
            BoundaryPortContract.maskOf(HydroCryoPhase.SOLID_ACTIVE_ICE, HydroCryoPhase.DRY_EPHEMERAL),
            BoundaryPortContract.maskOf(GrainClass.BEDROCK_MONOLITH, GrainClass.ANGULAR_BOULDER_TALUS)),
    LOW_GLACIATION_BROAD_SUMMIT_CAP(
            "SUMMIT_AND_CREST", "low_glaciation_broad_summit_cap",
            "低冰蚀缓倾硬岩宽钝峰帽", BaseLevelRegime.OROGENIC_HIGH_RELIEF,
            BoundaryPortContract.maskOf(HydroCryoPhase.SOLID_ACTIVE_ICE, HydroCryoPhase.DRY_EPHEMERAL),
            BoundaryPortContract.maskOf(GrainClass.BEDROCK_MONOLITH, GrainClass.ANGULAR_BOULDER_TALUS)),
    KNIFE_EDGED_ARETE(
            "SUMMIT_AND_CREST", "knife_edged_arete",
            "双侧咬合刀刃山脊", BaseLevelRegime.OROGENIC_HIGH_RELIEF,
            BoundaryPortContract.maskOf(HydroCryoPhase.SOLID_ACTIVE_ICE, HydroCryoPhase.DRY_EPHEMERAL),
            BoundaryPortContract.maskOf(GrainClass.BEDROCK_MONOLITH, GrainClass.ANGULAR_BOULDER_TALUS)),
    ASYMMETRIC_STRUCTURAL_RIDGE(
            "SUMMIT_AND_CREST", "asymmetric_structural_ridge",
            "顺层/断崖不对称单面山脊", BaseLevelRegime.OROGENIC_HIGH_RELIEF,
            BoundaryPortContract.maskOf(HydroCryoPhase.SOLID_ACTIVE_ICE, HydroCryoPhase.DRY_EPHEMERAL),
            BoundaryPortContract.maskOf(GrainClass.BEDROCK_MONOLITH, GrainClass.ANGULAR_BOULDER_TALUS)),
    GLACIAL_COL_SADDLE(
            "SUMMIT_AND_CREST", "glacial_col_saddle",
            "冰蚀垭口鞍部", BaseLevelRegime.OROGENIC_HIGH_RELIEF,
            BoundaryPortContract.maskOf(HydroCryoPhase.SOLID_ACTIVE_ICE, HydroCryoPhase.DRY_EPHEMERAL),
            BoundaryPortContract.maskOf(GrainClass.BEDROCK_MONOLITH, GrainClass.ANGULAR_BOULDER_TALUS)),

    // --- Subsystem 2: Cirque Headwaters (4) ---
    ACCUMULATION_FIRN_CIRQUE(
            "CIRQUE_HEADWATERS", "accumulation_firn_cirque",
            "雪线以上粒雪积累冰斗", BaseLevelRegime.OROGENIC_HIGH_RELIEF,
            BoundaryPortContract.maskOf(HydroCryoPhase.SOLID_ACTIVE_ICE),
            BoundaryPortContract.maskOf(GrainClass.DIAMICTON_TILL, GrainClass.ANGULAR_BOULDER_TALUS)),
    OVERDEEPENED_TARN_CIRQUE(
            "CIRQUE_HEADWATERS", "overdeepened_tarn_cirque",
            "退冰过深无造墙冰斗湖", BaseLevelRegime.OROGENIC_HIGH_RELIEF,
            BoundaryPortContract.maskOf(HydroCryoPhase.STANDING_WATER_BODY, HydroCryoPhase.COLD_CHANNEL_RUNOFF),
            BoundaryPortContract.maskOf(GrainClass.DIAMICTON_TILL, GrainClass.FINE_SUSPENDED_SILT_CLAY)),
    BREACHED_OR_PERMEABLE_DRY_CIRQUE(
            "CIRQUE_HEADWATERS", "breached_or_permeable_dry_cirque",
            "灰岩渗漏/切穿干涸冰斗盆", BaseLevelRegime.OROGENIC_HIGH_RELIEF,
            BoundaryPortContract.maskOf(HydroCryoPhase.DRY_EPHEMERAL, HydroCryoPhase.COLD_CHANNEL_RUNOFF),
            BoundaryPortContract.maskOf(GrainClass.ANGULAR_BOULDER_TALUS, GrainClass.DIAMICTON_TILL)),
    HANGING_SIDE_CIRQUE(
            "CIRQUE_HEADWATERS", "hanging_side_cirque",
            "高悬侧壁冰斗", BaseLevelRegime.OROGENIC_HIGH_RELIEF,
            BoundaryPortContract.maskOf(HydroCryoPhase.SOLID_ACTIVE_ICE, HydroCryoPhase.ABLATING_ICE_MELTWATER_MIX),
            BoundaryPortContract.maskOf(GrainClass.ANGULAR_BOULDER_TALUS, GrainClass.DIAMICTON_TILL)),

    // --- Subsystem 3: Active & Semi-Ablated Glaciers (4) ---
    ACTIVE_VALLEY_GLACIER_TRUNK(
            "GLACIER_AND_SEMI_ABLATED", "active_valley_glacier_trunk",
            "主干活动山岳冰川与中碛垄", BaseLevelRegime.GLACIAL_VALLEY_FLOOR,
            BoundaryPortContract.maskOf(HydroCryoPhase.SOLID_ACTIVE_ICE),
            BoundaryPortContract.maskOf(GrainClass.DIAMICTON_TILL, GrainClass.ANGULAR_BOULDER_TALUS)),
    CLEAN_RETREATING_ABLATION_TONGUE(
            "GLACIER_AND_SEMI_ABLATED", "clean_retreating_ablation_tongue",
            "洁净退缩消融冰舌", BaseLevelRegime.GLACIAL_VALLEY_FLOOR,
            BoundaryPortContract.maskOf(HydroCryoPhase.ABLATING_ICE_MELTWATER_MIX),
            BoundaryPortContract.maskOf(GrainClass.DIAMICTON_TILL, GrainClass.COARSE_BRAIDED_GRAVEL)),
    DEBRIS_MANTLED_SEMI_ABLATED_GLACIER(
            "GLACIER_AND_SEMI_ABLATED", "debris_mantled_semi_ablated_glacier",
            "表碛覆盖半消融冰川", BaseLevelRegime.GLACIAL_VALLEY_FLOOR,
            BoundaryPortContract.maskOf(HydroCryoPhase.ABLATING_ICE_MELTWATER_MIX),
            BoundaryPortContract.maskOf(GrainClass.DIAMICTON_TILL, GrainClass.ANGULAR_BOULDER_TALUS)),
    GEOTHERMAL_ENHANCED_COLLAPSING_GLACIER(
            "GLACIER_AND_SEMI_ABLATED", "geothermal_enhanced_collapsing_glacier",
            "高地热加速底融塌陷半消融冰川", BaseLevelRegime.GLACIAL_VALLEY_FLOOR,
            BoundaryPortContract.maskOf(HydroCryoPhase.ABLATING_ICE_MELTWATER_MIX, HydroCryoPhase.COLD_CHANNEL_RUNOFF),
            BoundaryPortContract.maskOf(GrainClass.DIAMICTON_TILL, GrainClass.COARSE_BRAIDED_GRAVEL)),

    // --- Subsystem 4: Glacial Troughs & Steps (3) ---
    PARABOLIC_U_TROUGH(
            "GLACIAL_TROUGH_AND_STEPS", "parabolic_u_trough",
            "抛物线型 U 形冰川槽谷与削断山嘴", BaseLevelRegime.GLACIAL_VALLEY_FLOOR,
            BoundaryPortContract.maskOf(HydroCryoPhase.COLD_CHANNEL_RUNOFF, HydroCryoPhase.ABLATING_ICE_MELTWATER_MIX),
            BoundaryPortContract.maskOf(GrainClass.DIAMICTON_TILL, GrainClass.COARSE_BRAIDED_GRAVEL)),
    STEPPED_RIEGEL_AND_PATERNOSTER_BASINS(
            "GLACIAL_TROUGH_AND_STEPS", "stepped_riegel_and_paternoster_basins",
            "硬岩冰坎岩槛与串珠状槽谷阶地", BaseLevelRegime.GLACIAL_VALLEY_FLOOR,
            BoundaryPortContract.maskOf(HydroCryoPhase.COLD_CHANNEL_RUNOFF, HydroCryoPhase.STANDING_WATER_BODY),
            BoundaryPortContract.maskOf(GrainClass.BEDROCK_MONOLITH, GrainClass.DIAMICTON_TILL)),
    HANGING_TRIBUTARY_MOUTH(
            "GLACIAL_TROUGH_AND_STEPS", "hanging_tributary_mouth",
            "支谷悬谷跌水口", BaseLevelRegime.GLACIAL_VALLEY_FLOOR,
            BoundaryPortContract.maskOf(HydroCryoPhase.COLD_CHANNEL_RUNOFF, HydroCryoPhase.ABLATING_ICE_MELTWATER_MIX),
            BoundaryPortContract.maskOf(GrainClass.ANGULAR_BOULDER_TALUS, GrainClass.DIAMICTON_TILL)),

    // --- Subsystem 5: Moraine & Periglacial Debris (3) ---
    TERMINAL_AND_RECESSIONAL_MORAINE_LOOPS(
            "MORAINE_AND_PERIGLACIAL_DEBRIS", "terminal_and_recessional_moraine_loops",
            "物源守恒终碛/退缩碛弧垄", BaseLevelRegime.PIEDMONT_TRANSITION_BREAK,
            BoundaryPortContract.maskOf(HydroCryoPhase.COLD_CHANNEL_RUNOFF, HydroCryoPhase.ABLATING_ICE_MELTWATER_MIX),
            BoundaryPortContract.maskOf(GrainClass.DIAMICTON_TILL, GrainClass.COARSE_BRAIDED_GRAVEL)),
    TALUS_CONES_AND_COLLUVIAL_APRONS(
            "MORAINE_AND_PERIGLACIAL_DEBRIS", "talus_cones_and_colluvial_aprons",
            "休止角岩崩倒石堆裙", BaseLevelRegime.GLACIAL_VALLEY_FLOOR,
            BoundaryPortContract.maskOf(HydroCryoPhase.DRY_EPHEMERAL, HydroCryoPhase.COLD_CHANNEL_RUNOFF),
            BoundaryPortContract.maskOf(GrainClass.ANGULAR_BOULDER_TALUS)),
    RELICT_ROCK_GLACIER_TONGUE(
            "MORAINE_AND_PERIGLACIAL_DEBRIS", "relict_rock_glacier_tongue",
            "寒旱冰缘石冰川舌", BaseLevelRegime.GLACIAL_VALLEY_FLOOR,
            BoundaryPortContract.maskOf(HydroCryoPhase.DRY_EPHEMERAL, HydroCryoPhase.ABLATING_ICE_MELTWATER_MIX),
            BoundaryPortContract.maskOf(GrainClass.ANGULAR_BOULDER_TALUS, GrainClass.DIAMICTON_TILL)),

    // --- Subsystem 6: Proglacial Margin & Outlet (2) ---
    PROGLACIAL_BRAIDED_OUTWASH_HEAD(
            "PROGLACIAL_OUTLET_MARGIN", "proglacial_braided_outwash_head",
            "冰前辫状冰水砾石外冲扇首", BaseLevelRegime.PIEDMONT_TRANSITION_BREAK,
            BoundaryPortContract.maskOf(HydroCryoPhase.COLD_CHANNEL_RUNOFF),
            BoundaryPortContract.maskOf(GrainClass.COARSE_BRAIDED_GRAVEL, GrainClass.MEDIUM_ALLUVIAL_SAND)),
    ALPINE_ANTECEDENT_GORGE_OUTLET(
            "PROGLACIAL_OUTLET_MARGIN", "alpine_antecedent_gorge_outlet",
            "断层先成深切峡谷出口", BaseLevelRegime.PIEDMONT_TRANSITION_BREAK,
            BoundaryPortContract.maskOf(HydroCryoPhase.COLD_CHANNEL_RUNOFF),
            BoundaryPortContract.maskOf(GrainClass.COARSE_BRAIDED_GRAVEL, GrainClass.BEDROCK_MONOLITH));

    private final String subsystemId;
    private final String situationId;
    private final String displayNameZh;
    private final BaseLevelRegime baseLevelRegime;
    private final int emittedPhaseMask;
    private final int emittedGrainMask;

    AlpineSituation(String subsystemId, String situationId, String displayNameZh,
                    BaseLevelRegime baseLevelRegime, int emittedPhaseMask, int emittedGrainMask) {
        this.subsystemId = subsystemId;
        this.situationId = "geolab:alpine/" + situationId;
        this.displayNameZh = displayNameZh;
        this.baseLevelRegime = baseLevelRegime;
        this.emittedPhaseMask = emittedPhaseMask;
        this.emittedGrainMask = emittedGrainMask;
    }

    public String subsystemId() { return subsystemId; }
    public String situationId() { return situationId; }
    public String displayNameZh() { return displayNameZh; }
    public BaseLevelRegime baseLevelRegime() { return baseLevelRegime; }
    public int emittedPhaseMask() { return emittedPhaseMask; }
    public int emittedGrainMask() { return emittedGrainMask; }
}
