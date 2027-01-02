package com.geolab.worldgen.v6.modules.alpine;

import com.geolab.worldgen.v6.spi.BoundaryPortContract;
import com.geolab.worldgen.v6.spi.BoundaryPortContract.BaseLevelRegime;
import com.geolab.worldgen.v6.spi.BoundaryPortContract.GrainClass;
import com.geolab.worldgen.v6.spi.BoundaryPortContract.HydroCryoPhase;

/**
 * The 24 original roots and subsequent regional refinements of the 6 alpine subsystems.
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
            "高耸窄岩塔峰", BaseLevelRegime.OROGENIC_HIGH_RELIEF,
            BoundaryPortContract.maskOf(HydroCryoPhase.SOLID_ACTIVE_ICE, HydroCryoPhase.DRY_EPHEMERAL),
            BoundaryPortContract.maskOf(GrainClass.BEDROCK_MONOLITH, GrainClass.ANGULAR_BOULDER_TALUS)),
    LOW_STOCKY_POLYHEDRAL_HORN(
            "SUMMIT_AND_CREST", "low_stocky_polyhedral_horn",
            "宽基多面角峰", BaseLevelRegime.OROGENIC_HIGH_RELIEF,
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
            "冰斗湖", BaseLevelRegime.OROGENIC_HIGH_RELIEF,
            BoundaryPortContract.maskOf(HydroCryoPhase.STANDING_WATER_BODY, HydroCryoPhase.COLD_CHANNEL_RUNOFF),
            BoundaryPortContract.maskOf(GrainClass.DIAMICTON_TILL, GrainClass.FINE_SUSPENDED_SILT_CLAY)),
    BREACHED_OR_PERMEABLE_DRY_CIRQUE(
            "CIRQUE_HEADWATERS", "breached_or_permeable_dry_cirque",
            "无水冰斗盆地", BaseLevelRegime.OROGENIC_HIGH_RELIEF,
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
            "谷冰川主干", BaseLevelRegime.GLACIAL_VALLEY_FLOOR,
            BoundaryPortContract.maskOf(HydroCryoPhase.SOLID_ACTIVE_ICE),
            BoundaryPortContract.maskOf(GrainClass.DIAMICTON_TILL, GrainClass.ANGULAR_BOULDER_TALUS)),
    CLEAN_RETREATING_ABLATION_TONGUE(
            "GLACIER_AND_SEMI_ABLATED", "clean_retreating_ablation_tongue",
            "洁净消融冰舌区", BaseLevelRegime.GLACIAL_VALLEY_FLOOR,
            BoundaryPortContract.maskOf(HydroCryoPhase.ABLATING_ICE_MELTWATER_MIX),
            BoundaryPortContract.maskOf(GrainClass.DIAMICTON_TILL, GrainClass.COARSE_BRAIDED_GRAVEL)),
    DEBRIS_MANTLED_SEMI_ABLATED_GLACIER(
            "GLACIER_AND_SEMI_ABLATED", "debris_mantled_semi_ablated_glacier",
            "表碛覆盖消融冰舌区", BaseLevelRegime.GLACIAL_VALLEY_FLOOR,
            BoundaryPortContract.maskOf(HydroCryoPhase.ABLATING_ICE_MELTWATER_MIX),
            BoundaryPortContract.maskOf(GrainClass.DIAMICTON_TILL, GrainClass.ANGULAR_BOULDER_TALUS)),
    GEOTHERMAL_ENHANCED_COLLAPSING_GLACIER(
            "GLACIER_AND_SEMI_ABLATED", "geothermal_enhanced_collapsing_glacier",
            "地热异常冰川区", BaseLevelRegime.GLACIAL_VALLEY_FLOOR,
            BoundaryPortContract.maskOf(HydroCryoPhase.ABLATING_ICE_MELTWATER_MIX, HydroCryoPhase.COLD_CHANNEL_RUNOFF),
            BoundaryPortContract.maskOf(GrainClass.DIAMICTON_TILL, GrainClass.COARSE_BRAIDED_GRAVEL)),

    // --- Subsystem 4: Glacial Troughs & Steps (3) ---
    PARABOLIC_U_TROUGH(
            "GLACIAL_TROUGH_AND_STEPS", "parabolic_u_trough",
            "冰蚀槽谷", BaseLevelRegime.GLACIAL_VALLEY_FLOOR,
            BoundaryPortContract.maskOf(HydroCryoPhase.COLD_CHANNEL_RUNOFF, HydroCryoPhase.ABLATING_ICE_MELTWATER_MIX),
            BoundaryPortContract.maskOf(GrainClass.DIAMICTON_TILL, GrainClass.COARSE_BRAIDED_GRAVEL)),
    STEPPED_RIEGEL_AND_PATERNOSTER_BASINS(
            "GLACIAL_TROUGH_AND_STEPS", "stepped_riegel_and_paternoster_basins",
            "硬岩冰坎岩槛与串珠状槽谷阶地", BaseLevelRegime.GLACIAL_VALLEY_FLOOR,
            BoundaryPortContract.maskOf(HydroCryoPhase.COLD_CHANNEL_RUNOFF, HydroCryoPhase.STANDING_WATER_BODY),
            BoundaryPortContract.maskOf(GrainClass.BEDROCK_MONOLITH, GrainClass.DIAMICTON_TILL)),
    HANGING_TRIBUTARY_MOUTH(
            "GLACIAL_TROUGH_AND_STEPS", "hanging_tributary_mouth",
            "支谷悬口", BaseLevelRegime.GLACIAL_VALLEY_FLOOR,
            BoundaryPortContract.maskOf(HydroCryoPhase.COLD_CHANNEL_RUNOFF, HydroCryoPhase.ABLATING_ICE_MELTWATER_MIX),
            BoundaryPortContract.maskOf(GrainClass.ANGULAR_BOULDER_TALUS, GrainClass.DIAMICTON_TILL)),

    // --- Subsystem 5: Moraine & Periglacial Debris (3) ---
    TERMINAL_AND_RECESSIONAL_MORAINE_LOOPS(
            "MORAINE_AND_PERIGLACIAL_DEBRIS", "terminal_and_recessional_moraine_loops",
            "冰缘堆积带", BaseLevelRegime.PIEDMONT_TRANSITION_BREAK,
            BoundaryPortContract.maskOf(HydroCryoPhase.COLD_CHANNEL_RUNOFF, HydroCryoPhase.ABLATING_ICE_MELTWATER_MIX),
            BoundaryPortContract.maskOf(GrainClass.DIAMICTON_TILL, GrainClass.COARSE_BRAIDED_GRAVEL)),
    TALUS_CONES_AND_COLLUVIAL_APRONS(
            "MORAINE_AND_PERIGLACIAL_DEBRIS", "talus_cones_and_colluvial_aprons",
            "休止角岩崩倒石堆裙", BaseLevelRegime.GLACIAL_VALLEY_FLOOR,
            BoundaryPortContract.maskOf(HydroCryoPhase.DRY_EPHEMERAL, HydroCryoPhase.COLD_CHANNEL_RUNOFF),
            BoundaryPortContract.maskOf(GrainClass.ANGULAR_BOULDER_TALUS)),
    RELICT_ROCK_GLACIER_TONGUE(
            "MORAINE_AND_PERIGLACIAL_DEBRIS", "relict_rock_glacier_tongue",
            "石冰川舌", BaseLevelRegime.GLACIAL_VALLEY_FLOOR,
            BoundaryPortContract.maskOf(HydroCryoPhase.DRY_EPHEMERAL, HydroCryoPhase.ABLATING_ICE_MELTWATER_MIX),
            BoundaryPortContract.maskOf(GrainClass.ANGULAR_BOULDER_TALUS, GrainClass.DIAMICTON_TILL)),

    // --- Subsystem 6: Proglacial Margin & Outlet (2) ---
    PROGLACIAL_BRAIDED_OUTWASH_HEAD(
            "PROGLACIAL_OUTLET_MARGIN", "proglacial_braided_outwash_head",
            "冰前冲积扇", BaseLevelRegime.PIEDMONT_TRANSITION_BREAK,
            BoundaryPortContract.maskOf(HydroCryoPhase.COLD_CHANNEL_RUNOFF),
            BoundaryPortContract.maskOf(GrainClass.COARSE_BRAIDED_GRAVEL, GrainClass.MEDIUM_ALLUVIAL_SAND)),
    ALPINE_ANTECEDENT_GORGE_OUTLET(
            "PROGLACIAL_OUTLET_MARGIN", "alpine_antecedent_gorge_outlet",
            "深切峡谷出口", BaseLevelRegime.PIEDMONT_TRANSITION_BREAK,
            BoundaryPortContract.maskOf(HydroCryoPhase.COLD_CHANNEL_RUNOFF),
            BoundaryPortContract.maskOf(GrainClass.COARSE_BRAIDED_GRAVEL, GrainClass.BEDROCK_MONOLITH)),

    // The geometry alone does not warrant a genetic label.
    STRUCTURAL_SUMMIT("SUMMIT_AND_CREST", "structural_summit", "构造多面峰", BaseLevelRegime.OROGENIC_HIGH_RELIEF),
    STRUCTURAL_COL("SUMMIT_AND_CREST", "structural_col", "山脊鞍部", BaseLevelRegime.OROGENIC_HIGH_RELIEF),
    BEDROCK_SPUR("SUMMIT_AND_CREST", "bedrock_spur", "基岩山脊", BaseLevelRegime.OROGENIC_HIGH_RELIEF),
    FLUVIAL_VALLEY("GLACIAL_TROUGH_AND_STEPS", "fluvial_valley", "流水切割谷", BaseLevelRegime.GLACIAL_VALLEY_FLOOR),
    CIRQUE_MARGIN("CIRQUE_HEADWATERS", "cirque_margin", "冰斗岸缘或溢口", BaseLevelRegime.OROGENIC_HIGH_RELIEF),
    UNRESOLVED_BASIN("CIRQUE_HEADWATERS", "unresolved_basin", "冰斗坡面", BaseLevelRegime.OROGENIC_HIGH_RELIEF),
    FROZEN_BASIN("CIRQUE_HEADWATERS", "frozen_basin", "冻结条件冰斗盆地", BaseLevelRegime.OROGENIC_HIGH_RELIEF),
    ICE_COVERED_LAKE("CIRQUE_HEADWATERS", "ice_covered_lake", "冰封冰斗湖", BaseLevelRegime.OROGENIC_HIGH_RELIEF,
            BoundaryPortContract.maskOf(HydroCryoPhase.STANDING_WATER_BODY),
            BoundaryPortContract.maskOf(GrainClass.BEDROCK_MONOLITH, GrainClass.MEDIUM_ALLUVIAL_SAND)),
    INFILLED_BASIN("CIRQUE_HEADWATERS", "infilled_basin", "沉积填满的旧湖盆", BaseLevelRegime.OROGENIC_HIGH_RELIEF),
    SEASONAL_BASIN("CIRQUE_HEADWATERS", "seasonal_basin", "冰斗湿底", BaseLevelRegime.OROGENIC_HIGH_RELIEF),
    CIRQUE_SLOPE("CIRQUE_HEADWATERS", "cirque_slope", "冰斗坡面", BaseLevelRegime.OROGENIC_HIGH_RELIEF),
    EXPOSED_SHORE("CIRQUE_HEADWATERS", "exposed_shore", "低水位湖滩", BaseLevelRegime.OROGENIC_HIGH_RELIEF),
    EXPOSED_GLACIAL_BED("GLACIAL_TROUGH_AND_STEPS", "exposed_glacial_bed", "冰蚀谷床", BaseLevelRegime.GLACIAL_VALLEY_FLOOR),
    ROCK_WALL("MORAINE_AND_PERIGLACIAL_DEBRIS", "rock_wall", "裸岩坡", BaseLevelRegime.GLACIAL_VALLEY_FLOOR),
    BRAIDED_CHANNEL("PROGLACIAL_OUTLET_MARGIN", "braided_channel", "辫状河汊", BaseLevelRegime.GLACIAL_VALLEY_FLOOR),
    GRAVEL_BAR("PROGLACIAL_OUTLET_MARGIN", "gravel_bar", "分汊河道 · 砾石心滩", BaseLevelRegime.GLACIAL_VALLEY_FLOOR),
    MOUNTAIN_STREAM("GLACIAL_TROUGH_AND_STEPS", "mountain_stream", "山地溪流", BaseLevelRegime.GLACIAL_VALLEY_FLOOR),
    SPRING("GLACIAL_TROUGH_AND_STEPS", "spring", "坡脚泉", BaseLevelRegime.GLACIAL_VALLEY_FLOOR),
    VALLEY_POOL("GLACIAL_TROUGH_AND_STEPS", "valley_pool", "谷地洼塘", BaseLevelRegime.GLACIAL_VALLEY_FLOOR),
    MORAINE_LAKE("MORAINE_AND_PERIGLACIAL_DEBRIS", "moraine_lake", "冰碛坝湖", BaseLevelRegime.GLACIAL_VALLEY_FLOOR),
    ROCKFALL_LAKE("MORAINE_AND_PERIGLACIAL_DEBRIS", "rockfall_lake", "崩积堰塞湖", BaseLevelRegime.GLACIAL_VALLEY_FLOOR),
    LAKE_OUTLET("CIRQUE_HEADWATERS", "lake_outlet", "出湖溪流", BaseLevelRegime.OROGENIC_HIGH_RELIEF),
    ABLATING_CIRQUE("CIRQUE_HEADWATERS", "ablating_cirque", "消融冰斗冰体", BaseLevelRegime.OROGENIC_HIGH_RELIEF,
            BoundaryPortContract.maskOf(HydroCryoPhase.ABLATING_ICE_MELTWATER_MIX),
            BoundaryPortContract.maskOf(GrainClass.DIAMICTON_TILL, GrainClass.BEDROCK_MONOLITH)),
    SEEP("GLACIAL_TROUGH_AND_STEPS", "seep", "渗水湿地", BaseLevelRegime.GLACIAL_VALLEY_FLOOR),
    LOSING_STREAM("GLACIAL_TROUGH_AND_STEPS", "losing_stream", "下渗河段", BaseLevelRegime.GLACIAL_VALLEY_FLOOR),
    UNDERFLOW("GLACIAL_TROUGH_AND_STEPS", "underflow", "潜流砾床", BaseLevelRegime.GLACIAL_VALLEY_FLOOR),
    EPHEMERAL_BED("GLACIAL_TROUGH_AND_STEPS", "ephemeral_bed", "季节性冲沟床", BaseLevelRegime.GLACIAL_VALLEY_FLOOR),
    STREAM_BANK("GLACIAL_TROUGH_AND_STEPS", "stream_bank", "溪岸冲积带", BaseLevelRegime.GLACIAL_VALLEY_FLOOR),
    STEP_POOL("GLACIAL_TROUGH_AND_STEPS", "step_pool", "阶梯深潭", BaseLevelRegime.GLACIAL_VALLEY_FLOOR),
    OUTWASH_PLAIN("PROGLACIAL_OUTLET_MARGIN", "outwash_plain", "冰水冲积地", BaseLevelRegime.PIEDMONT_TRANSITION_BREAK),
    RANGE_RIVER("MOUNTAIN_VALLEY", "range_river", "山间干流", BaseLevelRegime.GLACIAL_VALLEY_FLOOR),
    VALLEY_TRIBUTARY("MOUNTAIN_VALLEY", "valley_tributary", "支谷河道", BaseLevelRegime.GLACIAL_VALLEY_FLOOR),
    FLOOD_PLAIN("MOUNTAIN_VALLEY", "flood_plain", "河漫滩", BaseLevelRegime.GLACIAL_VALLEY_FLOOR),
    WET_FLOOD_PLAIN("MOUNTAIN_VALLEY", "wet_flood_plain", "湿润河漫滩", BaseLevelRegime.GLACIAL_VALLEY_FLOOR),
    STRUCTURAL_POOL("MOUNTAIN_VALLEY", "structural_pool", "山间构造洼地积水", BaseLevelRegime.GLACIAL_VALLEY_FLOOR),
    RANGE_BRAID("MOUNTAIN_VALLEY", "range_braid", "山间分汊河道", BaseLevelRegime.GLACIAL_VALLEY_FLOOR),
    VALLEY_MANTLE("MOUNTAIN_VALLEY", "valley_mantle", "山谷风化缓坡", BaseLevelRegime.GLACIAL_VALLEY_FLOOR),
    VALLEY_ROCK("MOUNTAIN_VALLEY", "valley_rock", "山谷岩床", BaseLevelRegime.GLACIAL_VALLEY_FLOOR);

    public static final int ROOT_COUNT = ALPINE_ANTECEDENT_GORGE_OUTLET.ordinal() + 1;

    AlpineSituation(String subsystem, String id, String label, BaseLevelRegime level) {
        this(subsystem, id, label, level,
                BoundaryPortContract.maskOf(HydroCryoPhase.DRY_EPHEMERAL, HydroCryoPhase.COLD_CHANNEL_RUNOFF),
                BoundaryPortContract.maskOf(GrainClass.BEDROCK_MONOLITH, GrainClass.COARSE_BRAIDED_GRAVEL));
    }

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
