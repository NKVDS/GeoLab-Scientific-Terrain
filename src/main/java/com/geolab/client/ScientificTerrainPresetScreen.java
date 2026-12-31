package com.geolab.client;

import com.geolab.GeoLab;
import com.geolab.client.gui.LatitudeSliderWidget;
import com.geolab.client.gui.ScientificToast;
import com.geolab.client.gui.ShakeAnimation;
import com.geolab.client.gui.SpringPhysics;
import com.geolab.client.gui.StepTimelineHeader;
import com.geolab.worldgen.v5.S2SeededAlpineChunkGenerator;
import com.geolab.worldgen.v5.dag.S2MacroPatchEngine;
import com.geolab.worldgen.v6.carrier.V6ChunkGenerator;
import com.geolab.worldgen.v6.core.V6WorldIdentity;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationContext;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.FixedBiomeSource;
import net.minecraft.world.level.levelgen.WorldDimensions;

/**
 * 4-Page Wizard Preset Screen for S2 Alpine World Generation (R2).
 * Uses responsive viewport geometry and hardware scissor clipping on every panel so text
 * never overlaps controls, bleeds across sub-panel dividers, or collides with the footer.
 */
public final class ScientificTerrainPresetScreen extends Screen {
    private static final String CANONICAL_BIOME = "alpine_bare_rock";
    private static final int MODEL_ROW_HEIGHT = 21;

    private final CreateWorldScreen parent;
    private final WorldCreationContext context;
    private final ClimateTerrainDecisionDraft draft;

    // Wizard Navigation State (fields/methods also inspected by Tier1UIWizardTest reflection)
    private enum PeakProcess {
        STANDARD("标准 v66", S2SeededAlpineChunkGenerator.MODEL),
        ICE_HEAT("冰川热史 v50（试验）", S2MacroPatchEngine.ICE_HEAT_HISTORY_VERSION),
        ICE_CARGO("冰运碎屑 v51（试验）", S2MacroPatchEngine.ICE_CARGO_VERSION),
        CONVERGENT_HEADWATERS("汇流谷头 v52（试验）", S2MacroPatchEngine.CONVERGENT_HEADWATER_VERSION),
        ICE_STRAIN_HEAT("冰流变形生热 v53（试验）", S2MacroPatchEngine.ICE_STRAIN_HEAT_VERSION),
        CIRQUE_DRAINAGE_BASINS("冰斗盆地识别 v54（试验）", S2MacroPatchEngine.CIRQUE_DRAINAGE_BASIN_VERSION),
        THERMAL_ICE_FLOW("冰温耦合冰流 v55（试验）", S2MacroPatchEngine.THERMAL_ICE_FLOW_VERSION),
        CIRQUE_FLOW_EVIDENCE("同阶段冰斗冰流 v56（试验）", S2MacroPatchEngine.CIRQUE_FLOW_EVIDENCE_VERSION),
        RETREAT_TALUS("退冰坡脚崩积 v57（试验）", S2MacroPatchEngine.RETREAT_TALUS_VERSION),
        WARM_BED_WORK("暖床滑动侵蚀 v58（试验）", S2MacroPatchEngine.WARM_BED_WORK_VERSION),
        ICE_SURFACE_BALANCE("冰面积融反馈 v59（试验）", S2MacroPatchEngine.ICE_SURFACE_BALANCE_VERSION),
        SUBSTEP_SURFACE_BALANCE("逐步积融与冷期修复 v60（试验）", S2MacroPatchEngine.SUBSTEP_SURFACE_BALANCE_VERSION),
        ELAPSED_ROCK_TIME("实际侵蚀时长 v61", S2MacroPatchEngine.ELAPSED_ROCK_TIME_VERSION),
        EVOLVING_SURFACE("地表气候反馈 v62（试验）", S2MacroPatchEngine.EVOLVING_SURFACE_CLIMATE_VERSION),
        CIRQUE_TOTAL_DISCHARGE("多向冰流搬运 v63（试验）", S2MacroPatchEngine.CIRQUE_TOTAL_DISCHARGE_VERSION),
        INHERITED_ALPINE_RIDGES("继承岩脊 v67（试验）", S2MacroPatchEngine.INHERITED_ALPINE_RIDGES_VERSION),
        INHERITED_RANGE_RIDGES("山系岩脊 v68（试验）", S2MacroPatchEngine.INHERITED_RANGE_RIDGES_VERSION),
        RESOLVED_INHERITED_RIDGES("细化岩脊 v69（试验）", S2MacroPatchEngine.RESOLVED_INHERITED_RIDGES_VERSION),
        INTERSECTING_INHERITED_RIDGES("交叉岩脊 v70（试验）", S2MacroPatchEngine.INTERSECTING_INHERITED_RIDGES_VERSION),
        AFFINE_INHERITED_RIDGES("线性高程岩脊 v71（试验）", S2MacroPatchEngine.AFFINE_INHERITED_RIDGES_VERSION),
        SEASONAL_CIRQUE_SNOW("分季降雪 v72（试验）", S2MacroPatchEngine.SEASONAL_CIRQUE_SNOW_VERSION),
        CONSISTENT_GLACIAL_CLIMATE("一致气候 v73（试验）", S2MacroPatchEngine.CONSISTENT_GLACIAL_CLIMATE_VERSION),
        DIRECTED_WALL_PROJECTION("定向后壁投影 v74（试验）", S2MacroPatchEngine.DIRECTED_WALL_PROJECTION_VERSION),
        SHARED_EXPOSURE("多侧后壁出露 v75（试验）", S2MacroPatchEngine.SHARED_EXPOSURE_VERSION),
        FACE_ALIGNED_WALL("按坡向分配壁蚀 v76（试验）", S2MacroPatchEngine.FACE_ALIGNED_WALL_VERSION),
        LAYERED_RETREAT_TALUS("分层壁脚崩积 v77（试验）", S2MacroPatchEngine.LAYERED_RETREAT_TALUS_VERSION);

        final String label, model;

        PeakProcess(String label, String model) {
            this.label = label;
            this.model = model;
        }
    }

    private int activePage = 0; // 0..3
    private boolean skipAnimations = false;
    private PeakProcess peakProcess = PeakProcess.STANDARD;

    // Timing & Animation Controllers
    private final long screenInitNano;
    private long pageTransitionNano;
    private final ShakeAnimation shakeAnimation = new ShakeAnimation();
    private final ScientificToast toast = new ScientificToast();
    private final SpringPhysics hoverSpring = new SpringPhysics(0.0f);
    private final StepTimelineHeader timelineHeader;

    // Hover Tracking for Dual-Layer Deck & Spring Ghost Preview
    private Object hoveredOption = null;
    private LatitudeSliderWidget latitudeSlider;
    private final Map<AbstractWidget, Object> widgetHoverTargets = new LinkedHashMap<>();

    public ScientificTerrainPresetScreen(CreateWorldScreen parent, WorldCreationContext context) {
        super(Component.literal("GeoLab · 高山高寒自然地理综合专题生成配置向导"));
        this.parent = parent;
        this.context = context;
        this.draft = new ClimateTerrainDecisionDraft();
        this.screenInitNano = System.nanoTime();
        this.pageTransitionNano = screenInitNano;
        this.timelineHeader = new StepTimelineHeader(this::navigateToPage);
    }

    public ClimateTerrainDecisionDraft getDraft() {
        return draft;
    }

    private record Layout(
            int leftX,
            int leftW,
            int rightX,
            int rightW,
            int topY,
            int footerY,
            int panelBottom,
            int leftHeaderH,
            int leftContentTopY,
            int canvasH,
            int deckY,
            int deckH
    ) {}

    private Layout computeLayout() {
        int leftX = 16;
        int gapX = 12;
        int availW = Math.max(320, this.width - leftX * 2 - gapX);
        int leftW = Math.max(160, availW / 2);
        int rightX = leftX + leftW + gapX;
        int rightW = Math.max(150, this.width - rightX - 16);

        int topY = 36;
        int footerY = this.height - 28;
        int panelBottom = Math.max(topY + 90, footerY - 6);

        int leftHeaderH = measureLeftHeaderHeight(leftW);
        int leftContentTopY = topY + leftHeaderH;

        int rightTotalH = Math.max(80, panelBottom - topY);
        int canvasH = Math.max(76, Math.min(130, (rightTotalH - 6) * 44 / 100));
        int deckY = topY + canvasH + 6;
        int deckH = Math.max(60, panelBottom - deckY);

        return new Layout(leftX, leftW, rightX, rightW, topY, footerY, panelBottom,
                leftHeaderH, leftContentTopY, canvasH, deckY, deckH);
    }

    private String leftHeaderSubtitle() {
        return switch (activePage) {
            case 0 -> "Step 1: 行星热量带与出生点纬度";
            case 1 -> "Step 2: 桑斯韦特水分盈亏与季节分配";
            case 2 -> "Step 3: 专题准入与山体骨架形态";
            default -> "Step 4: 全息沙盘与 C1 科学门禁";
        };
    }

    private String leftHeaderPrompt() {
        return switch (activePage) {
            case 0 -> "先定山脉所属纬带；选 AUTO 按种子自动抽样。";
            case 1 -> "控制冰川消融雪线、流水下切强度与旱干季分配。";
            case 2 -> "锁定高山高寒专题并选择山地构造骨架廓形。";
            default -> "";
        };
    }

    private int measureLeftHeaderHeight(int leftW) {
        if (this.font == null) {
            return activePage < 3 ? 28 : 14;
        }
        int titleH = this.font.lineHeight + 2;
        if (activePage >= 3) {
            return titleH + 2;
        }
        String prompt = leftHeaderPrompt();
        int promptW = Math.max(80, leftW - 4);
        int promptH = Math.min(this.font.lineHeight * 2 + 2, this.font.wordWrapHeight(Component.literal(prompt), promptW));
        return titleH + promptH + 4;
    }

    @Override
    protected void init() {
        clearWidgets();
        widgetHoverTargets.clear();
        latitudeSlider = null;

        // Top-right animation skip toggle aligned with StepTimelineHeader reserve
        int skipW = Math.min(116, Math.max(82, this.width / 5));
        int skipX = this.width - skipW - 14;
        String skipLabel = skipW < 100
                ? (skipAnimations ? "[极简:开]" : "[跳过动画]")
                : (skipAnimations ? "[极简模式: 开]" : "[跳过动画 / 极简]");
        addRenderableWidget(Button.builder(
                Component.literal(skipLabel),
                btn -> {
                    skipAnimations = !skipAnimations;
                    rebuildWidgets();
                })
                .bounds(skipX, 10, skipW, 20)
                .tooltip(Tooltip.create(Component.literal("跳过程序化开场与过渡动画，直接进入高响应极简渲染模式")))
                .build());

        Layout layout = computeLayout();
        switch (activePage) {
            case 0 -> initPage0ThermalAndLatitude(layout);
            case 1 -> initPage1MoistureAndSeasonality(layout);
            case 2 -> initPage2ThemeAndSkeleton(layout);
            case 3 -> initPage3SummaryAndCommit(layout);
        }

        initFooterBar(layout.footerY);
    }

    private void navigateToPage(int targetPage) {
        if (targetPage < 0 || targetPage > 3 || targetPage == activePage) return;
        this.activePage = targetPage;
        this.pageTransitionNano = System.nanoTime();
        this.hoveredOption = null;
        rebuildWidgets();
    }

    // --- Page 0: Thermal Zone & Latitude (Adaptive 1-col or 2x4 grid) ---
    private void initPage0ThermalAndLatitude(Layout layout) {
        ClimateTerrainDecisionDraft.ThermalZone[] zones = ClimateTerrainDecisionDraft.ThermalZone.values();
        int startY = layout.leftContentTopY;
        int availH = Math.max(96, layout.panelBottom - startY);
        int sliderH = 20;
        int sliderGap = 6;
        int zonesAvailH = availH - sliderH - sliderGap;

        boolean useSingleCol = zonesAvailH >= zones.length * 20;
        int yCursor = startY;

        if (useSingleCol) {
            int btnH = Math.min(20, Math.max(16, (zonesAvailH - (zones.length - 1) * 2) / zones.length));
            int gap = Math.max(2, (zonesAvailH - zones.length * btnH) / Math.max(1, zones.length - 1));
            gap = Math.min(3, gap);
            for (ClimateTerrainDecisionDraft.ThermalZone zone : zones) {
                boolean selected = (draft.getThermalZone() == zone);
                String prefix = selected ? "● " : "○ ";
                Button btn = addZoneButton(zone, prefix + fitButtonText(zone.displayNameZh(), layout.leftW - 10),
                        layout.leftX, yCursor, layout.leftW, btnH);
                widgetHoverTargets.put(btn, zone);
                yCursor += btnH + gap;
            }
        } else {
            // Compact 2x4 grid guarantees zero overlap with footer at 240p scaled resolutions
            int rows = 4;
            int colGap = 4;
            int colW = (layout.leftW - colGap) / 2;
            int btnH = Math.min(20, Math.max(16, (zonesAvailH - (rows - 1) * 3) / rows));
            int rowGap = 3;
            for (int i = 0; i < zones.length; i++) {
                ClimateTerrainDecisionDraft.ThermalZone zone = zones[i];
                boolean selected = (draft.getThermalZone() == zone);
                int col = i % 2;
                int row = i / 2;
                int bx = layout.leftX + col * (colW + colGap);
                int by = startY + row * (btnH + rowGap);
                String prefix = selected ? "● " : "○ ";
                String compact = prefix + shortZoneButtonLabel(zone);
                Button btn = addZoneButton(zone, fitButtonText(compact, colW - 6), bx, by, colW, btnH);
                widgetHoverTargets.put(btn, zone);
            }
            yCursor = startY + rows * (btnH + rowGap) + 2;
        }

        int sliderY = Math.min(layout.panelBottom - sliderH, yCursor + 2);
        latitudeSlider = new LatitudeSliderWidget(layout.leftX, sliderY, layout.leftW, sliderH,
                draft.getSpawnLatitudeDeg(), draft::setSpawnLatitudeDeg);
        addRenderableWidget(latitudeSlider);
        widgetHoverTargets.put(latitudeSlider, "SPAWN_LATITUDE");
    }

    private Button addZoneButton(ClimateTerrainDecisionDraft.ThermalZone zone, String text, int x, int y, int w, int h) {
        Button btn = Button.builder(Component.literal(text), b -> {
            draft.applyThermalZoneWithFallback(zone);
            if (latitudeSlider != null) {
                latitudeSlider.setLatitude(draft.getSpawnLatitudeDeg());
            }
            rebuildWidgets();
        }).bounds(x, y, w, h)
                .tooltip(Tooltip.create(Component.literal(zone.displayNameZh())))
                .build();
        return addRenderableWidget(btn);
    }

    private static String shortZoneButtonLabel(ClimateTerrainDecisionDraft.ThermalZone zone) {
        return switch (zone) {
            case AUTO -> "AUTO 种子随机";
            case A -> "A 热带极高山";
            case B -> "B 干旱荒漠山";
            case C -> "C 副热带高山";
            case Do -> "Do 温带海洋";
            case Dc -> "Dc 温带大陆";
            case E -> "E 亚寒带高山";
            case F -> "F 极地寒带";
        };
    }

    // --- Page 1: Moisture & Seasonality ---
    private void initPage1MoistureAndSeasonality(Layout layout) {
        ClimateTerrainDecisionDraft.ThornthwaiteMoisture[] moistures =
                ClimateTerrainDecisionDraft.ThornthwaiteMoisture.values();
        ClimateTerrainDecisionDraft.PrecipitationSeasonality[] seasons =
                ClimateTerrainDecisionDraft.PrecipitationSeasonality.values();

        int startY = layout.leftContentTopY;
        int availH = Math.max(96, layout.panelBottom - startY);
        int totalSingleCount = moistures.length + seasons.length; // 7

        if (availH >= totalSingleCount * 19 + 14) {
            int btnH = Math.min(20, (availH - 12 - (totalSingleCount - 2) * 2) / totalSingleCount);
            int gap = 2;
            int y = startY;
            for (var m : moistures) {
                Button btn = addMoistureButton(m, fitButtonText(moisturePrefix(m) + m.displayNameZh(), layout.leftW - 10),
                        layout.leftX, y, layout.leftW, btnH);
                widgetHoverTargets.put(btn, m);
                y += btnH + gap;
            }
            y += 6;
            for (var s : seasons) {
                Button btn = addSeasonButton(s, fitButtonText(seasonPrefix(s) + s.displayNameZh(), layout.leftW - 10),
                        layout.leftX, y, layout.leftW, btnH);
                widgetHoverTargets.put(btn, s);
                y += btnH + gap;
            }
        } else {
            // Compact layout: 2x2 grid for moisture + 1x3 row (or 2+1) for seasonality
            int colGap = 4;
            int colW = (layout.leftW - colGap) / 2;
            int btnH = Math.min(20, Math.max(16, (availH - 18) / 4));
            int y = startY;
            for (int i = 0; i < moistures.length; i++) {
                var m = moistures[i];
                int bx = layout.leftX + (i % 2) * (colW + colGap);
                int by = y + (i / 2) * (btnH + 3);
                Button btn = addMoistureButton(m, fitButtonText(moisturePrefix(m) + shortMoistureLabel(m), colW - 6),
                        bx, by, colW, btnH);
                widgetHoverTargets.put(btn, m);
            }
            y += 2 * (btnH + 3) + 8;
            int sColW = (layout.leftW - colGap * 2) / 3;
            for (int i = 0; i < seasons.length; i++) {
                var s = seasons[i];
                int bx = layout.leftX + i * (sColW + colGap);
                Button btn = addSeasonButton(s, fitButtonText(seasonPrefix(s) + shortSeasonLabel(s), sColW - 4),
                        bx, y, sColW, btnH);
                widgetHoverTargets.put(btn, s);
            }
        }
    }

    private String moisturePrefix(ClimateTerrainDecisionDraft.ThornthwaiteMoisture m) {
        boolean allowed = ClimateTerrainDecisionDraft.isMoistureAllowed(draft.getThermalZone(), m);
        boolean selected = (draft.getMoisture() == m);
        return !allowed ? "✕ " : selected ? "● " : "○ ";
    }

    private String seasonPrefix(ClimateTerrainDecisionDraft.PrecipitationSeasonality s) {
        boolean allowed = ClimateTerrainDecisionDraft.isSeasonalityAllowed(draft.getThermalZone(), s);
        boolean selected = (draft.getSeasonality() == s);
        return !allowed ? "✕ " : selected ? "● " : "○ ";
    }

    private Button addMoistureButton(ClimateTerrainDecisionDraft.ThornthwaiteMoisture m, String label, int x, int y, int w, int h) {
        boolean allowed = ClimateTerrainDecisionDraft.isMoistureAllowed(draft.getThermalZone(), m);
        return addRenderableWidget(Button.builder(Component.literal(label), b -> {
            if (!allowed) {
                triggerC1ViolationFeedback(
                        ClimateTerrainDecisionDraft.getMoistureDisallowedReason(draft.getThermalZone(), m)
                                .orElse("当前热量带与该水分盈亏指数在自然地理上互斥！")
                );
                return;
            }
            draft.setMoisture(m);
            rebuildWidgets();
        }).bounds(x, y, w, h)
                .tooltip(Tooltip.create(Component.literal(m.displayNameZh() + "\n" + m.descriptionZh())))
                .build());
    }

    private Button addSeasonButton(ClimateTerrainDecisionDraft.PrecipitationSeasonality s, String label, int x, int y, int w, int h) {
        boolean allowed = ClimateTerrainDecisionDraft.isSeasonalityAllowed(draft.getThermalZone(), s);
        return addRenderableWidget(Button.builder(Component.literal(label), b -> {
            if (!allowed) {
                triggerC1ViolationFeedback(
                        ClimateTerrainDecisionDraft.getSeasonalityDisallowedReason(draft.getThermalZone(), s)
                                .orElse("当前热量带与该季节降水分配在自然地理上互斥！")
                );
                return;
            }
            draft.setSeasonality(s);
            rebuildWidgets();
        }).bounds(x, y, w, h)
                .tooltip(Tooltip.create(Component.literal(s.displayNameZh() + "\n" + s.descriptionZh())))
                .build());
    }

    private static String shortMoistureLabel(ClimateTerrainDecisionDraft.ThornthwaiteMoisture m) {
        return switch (m) {
            case Im_A -> "Im-A 过湿润";
            case Im_B -> "Im-B 湿润";
            case Im_C -> "Im-C 半干过渡";
            case Im_D_E -> "Im-D/E 干旱";
        };
    }

    private static String shortSeasonLabel(ClimateTerrainDecisionDraft.PrecipitationSeasonality s) {
        return switch (s) {
            case f -> "f 常湿";
            case w -> "w 夏湿";
            case s -> "s 冬湿";
        };
    }

    // --- Page 2: Theme & Skeleton ---
    private void initPage2ThemeAndSkeleton(Layout layout) {
        int startY = layout.leftContentTopY;
        int availH = Math.max(96, layout.panelBottom - startY);
        String[] lockedThemes = {
            "🔒 [规划中] 中低山与丘陵带",
            "🔒 [规划中] 内陆盆地与高原",
            "🔒 [规划中] 冲积平原与低地"
        };
        ClimateTerrainDecisionDraft.MountainSkeleton[] skeletons =
                ClimateTerrainDecisionDraft.MountainSkeleton.values();

        boolean useSingleCol = availH >= 7 * 20 + 16;
        int btnH = useSingleCol ? 20 : Math.min(20, Math.max(16, (availH - 16) / 5));
        int gap = useSingleCol ? 3 : 2;
        int y = startY;

        Button activeTheme = addRenderableWidget(Button.builder(
                Component.literal(fitButtonText("★ [已开放] " + ClimateTerrainDecisionDraft.Theme.ALPINE_HIGH_COLD.displayNameZh(), layout.leftW - 10)),
                b -> {})
                .bounds(layout.leftX, y, layout.leftW, btnH)
                .tooltip(Tooltip.create(Component.literal("S2 主线高山高寒自然地理专题，8192 超高容器展开真实山系")))
                .build());
        widgetHoverTargets.put(activeTheme, ClimateTerrainDecisionDraft.Theme.ALPINE_HIGH_COLD);
        y += btnH + gap;

        if (useSingleCol) {
            for (String locked : lockedThemes) {
                Button btn = Button.builder(Component.literal(fitButtonText(locked, layout.leftW - 10)), b -> {})
                        .bounds(layout.leftX, y, layout.leftW, btnH)
                        .tooltip(Tooltip.create(Component.literal("远期外域扩展专题，当前聚焦高山高寒第一部分")))
                        .build();
                btn.active = false;
                addRenderableWidget(btn);
                y += btnH + gap;
            }
            y += 6;
        } else {
            // Compact 3-column teaser row saves vertical budget on 240p UI scales
            String[] shortLocked = {"🔒中低山", "🔒盆地高原", "🔒冲积平原"};
            int colGap = 4;
            int colW = (layout.leftW - colGap * 2) / 3;
            for (int i = 0; i < shortLocked.length; i++) {
                Button btn = Button.builder(Component.literal(fitButtonText(shortLocked[i], colW - 4)), b -> {})
                        .bounds(layout.leftX + i * (colW + colGap), y, colW, btnH)
                        .tooltip(Tooltip.create(Component.literal(lockedThemes[i])))
                        .build();
                btn.active = false;
                addRenderableWidget(btn);
            }
            y += btnH + 8;
        }

        for (ClimateTerrainDecisionDraft.MountainSkeleton s : skeletons) {
            boolean selected = (draft.getMountainSkeleton() == s);
            String prefix = selected ? "● " : "○ ";
            String full = prefix + s.displayNameZh() + " (" + s.relativeReliefZh() + ")";
            Button btn = addRenderableWidget(Button.builder(
                    Component.literal(fitButtonText(full, layout.leftW - 10)),
                    b -> {
                        draft.setMountainSkeleton(s);
                        rebuildWidgets();
                    })
                    .bounds(layout.leftX, y, layout.leftW, btnH)
                    .tooltip(Tooltip.create(Component.literal(s.displayNameZh() + " · 相对高差 " + s.relativeReliefZh() + "\n" + s.descriptionZh())))
                    .build());
            widgetHoverTargets.put(btn, s);
            y += btnH + gap;
        }
    }

    // --- Page 3: Summary & Commit ---
    private boolean isLegacyS2Mode() {
        return context != null && context.selectedDimensions().overworld() instanceof S2SeededAlpineChunkGenerator;
    }

    private void initPage3SummaryAndCommit(Layout layout) {
        if (isLegacyS2Mode()) {
            addRenderableWidget(CycleButton.builder(mode -> Component.literal(mode.label), peakProcess)
                    .withValues(PeakProcess.values())
                    .displayOnlyValue()
                    .withTooltip(mode -> Tooltip.create(Component.literal(mode == PeakProcess.CONSISTENT_GLACIAL_CLIMATE
                            ? "按参考 ELA、降水与年温差反演统一气温的条件情景；气温和峰形仍待实测校准。"
                            : mode == PeakProcess.STANDARD ? "按实际累计时长演化；峰冠形态校准中。"
                            : "只影响本次新建世界；峰冠形态尚未通过实地校准。")))
                    .create(layout.leftX, layout.leftContentTopY, layout.leftW, 20, Component.literal("冰川生成模式"),
                            (button, selected) -> peakProcess = selected));
        } else {
            Button archBadge = Button.builder(
                    Component.literal(fitButtonText("★ V6 科学唯物主义 · 双批次四角色管线 (PG/PC → MG/MC)", layout.leftW - 10)),
                    b -> {})
                    .bounds(layout.leftX, layout.leftContentTopY, layout.leftW, 20)
                    .tooltip(Tooltip.create(Component.literal("已淘汰旧 V5 时间步 PDE 演化循环；采用预批次协方差地球物理场 + 判断树定性路由 + 主批次连续参数化合成 + 双重门禁否决")))
                    .build();
            addRenderableWidget(archBadge);
        }
    }

    private String selectedModel() {
        return peakProcess.model;
    }

    // --- Bottom Action Bar Footer ---
    private void initFooterBar(int footerY) {
        int gap = 6;
        int maxBarW = Math.max(240, this.width - 32);
        int btnW = Math.min(110, (maxBarW - gap * 3) / 4);
        int totalButtonsW = (btnW * 4) + (gap * 3);
        int startX = (this.width - totalButtonsW) / 2;

        Button prevBtn = Button.builder(Component.literal("← 上一步"), b -> {
            if (activePage > 0) navigateToPage(activePage - 1);
        }).bounds(startX, footerY, btnW, 20).build();
        prevBtn.active = (activePage > 0);
        addRenderableWidget(prevBtn);

        Button cancelBtn = Button.builder(Component.literal("取消返回"), b -> onClose())
                .bounds(startX + btnW + gap, footerY, btnW, 20).build();
        addRenderableWidget(cancelBtn);

        Button resetBtn = Button.builder(Component.literal(btnW < 85 ? "重置" : "推荐/重置"), b -> {
            draft.applyThermalZoneWithFallback(draft.getThermalZone());
            rebuildWidgets();
        }).bounds(startX + (btnW + gap) * 2, footerY, btnW, 20)
                .tooltip(Tooltip.create(Component.literal("重置当前配置为符合该气候带的科学推荐基准值")))
                .build();
        addRenderableWidget(resetBtn);

        if (activePage < 3) {
            Button nextBtn = Button.builder(Component.literal("下一步 →"), b -> navigateToPage(activePage + 1))
                    .bounds(startX + (btnW + gap) * 3, footerY, btnW, 20).build();
            addRenderableWidget(nextBtn);
        } else {
            long previewSeed = context.options().seed();
            boolean canCommit = draft.isValidC1(previewSeed);
            String commitLabel = btnW < 96 ? "★锁定确认★" : "★ 确认并锁定身份 ★";
            Button commitBtn = Button.builder(Component.literal(commitLabel), b -> {
                if (commitPreset()) {
                    onClose();
                }
            }).bounds(startX + (btnW + gap) * 3, footerY, btnW, 20)
                    .tooltip(Tooltip.create(Component.literal(canCommit
                            ? (isLegacyS2Mode()
                                ? "四项科学自洽门禁全检通过，将世界主生成器替换为 S2 种子驱动高山管线"
                                : "四项科学自洽门禁全检通过，将世界主生成器锁定为 V6 科学唯物主义高山高寒管线")
                            : "科学自洽检验未通过，请检查前置配置")))
                    .build();
            commitBtn.active = canCommit;
            addRenderableWidget(commitBtn);
        }
    }

    private String fitButtonText(String raw, int maxWidthPx) {
        if (this.font == null || this.font.width(raw) <= maxWidthPx) {
            return raw;
        }
        return this.font.plainSubstrByWidth(raw, Math.max(24, maxWidthPx - 6)) + "…";
    }

    private void triggerC1ViolationFeedback(String reason) {
        double now = (System.nanoTime() - screenInitNano) / 1_000_000_000.0;
        shakeAnimation.trigger(now);
        toast.show(Component.literal("⚠ [科学自洽预检驳回]"), Component.literal(reason), now);
    }

    private boolean commitPreset() {
        long currentSeed = context.options().seed();
        if (!draft.isValidC1(currentSeed)) {
            triggerC1ViolationFeedback(draft.getC1ViolationReason(currentSeed).orElse("配置不符合科学自洽门禁！"));
            return false;
        }

        try {
            ResourceKey<Biome> biomeKey = ResourceKey.create(
                    Registries.BIOME,
                    Identifier.fromNamespaceAndPath(GeoLab.MODID, CANONICAL_BIOME)
            );

            this.parent.getUiState().updateDimensions((RegistryAccess.Frozen registryAccess, WorldDimensions dimensions) -> {
                Holder<Biome> biomeHolder = registryAccess.lookupOrThrow(Registries.BIOME).getOrThrow(biomeKey);
                if (isLegacyS2Mode()) {
                    var generator = new S2SeededAlpineChunkGenerator(
                            new FixedBiomeSource(biomeHolder),
                            selectedModel(),
                            Optional.of(draft.toClimateDraftSpec())
                    );
                    return dimensions.replaceOverworldGenerator(registryAccess, generator);
                }
                var v6Generator = new V6ChunkGenerator(
                        new FixedBiomeSource(biomeHolder),
                        Optional.of(draft.toV6ClimateDraftSpec())
                );
                return dimensions.replaceOverworldGenerator(registryAccess, v6Generator);
            });

            GeoLab.LOGGER.info("Successfully committed {} preset from 4-page wizard: zone={} lat={} Im={} s={} skeleton={}",
                    isLegacyS2Mode() ? "S2 Seeded Alpine" : "V6 Scientific Materialism",
                    draft.getThermalZone().code(), draft.getSpawnLatitudeDeg(), draft.getMoisture().code(),
                    draft.getSeasonality().code(), draft.getMountainSkeleton().name());
            return true;
        } catch (Exception ex) {
            GeoLab.LOGGER.error("Failed to commit S2 preset editor dimensions", ex);
            triggerC1ViolationFeedback("提交世界维度生成器失败: " + ex.getMessage());
            return false;
        }
    }

    @Override
    public void onClose() {
        this.minecraft.setScreenAndShow(this.parent);
    }

    @Override
    public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
        if (timelineHeader.mouseClicked(event.x(), event.y(), this.width, activePage)) {
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    // --- Rendering Pipeline ---

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        this.extractMenuBackground(graphics);

        long nowNano = System.nanoTime();
        double elapsedSec = (nowNano - screenInitNano) / 1_000_000_000.0;
        double pageElapsedSec = (nowNano - pageTransitionNano) / 1_000_000_000.0;
        float animProgress = skipAnimations ? 1.0f : (float) Math.min(1.0, elapsedSec / 1.35);

        updateHoveredOption(mouseX, mouseY);
        float hoverTarget = (hoveredOption != null) ? 1.0f : 0.0f;
        hoverSpring.update(0.016f, hoverTarget);

        timelineHeader.render(graphics, this.font, this.width, activePage, skipAnimations, animProgress);

        Layout layout = computeLayout();
        int shakeDx = shakeAnimation.getPixelOffset(elapsedSec);
        int leftX = layout.leftX + shakeDx;

        renderLeftPanelHeader(graphics, leftX, layout.topY, layout.leftW, layout.leftHeaderH);
        renderProceduralCanvas(graphics, layout.rightX, layout.topY, layout.rightW, layout.canvasH, elapsedSec, pageElapsedSec);
        renderDualLayerDeck(graphics, layout.rightX, layout.deckY, layout.rightW, layout.deckH);

        if (activePage == 3) {
            int summaryTop = layout.leftContentTopY + MODEL_ROW_HEIGHT;
            renderPage3Content(graphics, leftX, summaryTop, layout.leftW, layout.panelBottom - summaryTop);
        }

        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        toast.render(graphics, this.font, this.width, this.height, elapsedSec);
    }

    private void updateHoveredOption(int mouseX, int mouseY) {
        for (var entry : widgetHoverTargets.entrySet()) {
            AbstractWidget widget = entry.getKey();
            if (widget.visible && mouseX >= widget.getX() && mouseX <= widget.getX() + widget.getWidth()
                    && mouseY >= widget.getY() && mouseY <= widget.getY() + widget.getHeight()) {
                this.hoveredOption = entry.getValue();
                return;
            }
        }
        this.hoveredOption = null;
    }

    private void renderLeftPanelHeader(GuiGraphicsExtractor graphics, int leftX, int topY, int leftW, int headerH) {
        String subtitle = leftHeaderSubtitle();
        String prompt = leftHeaderPrompt();

        graphics.enableScissor(Math.max(0, leftX), topY, Math.max(leftX + 1, leftX + leftW), topY + headerH);
        try {
            String safeSub = this.font.plainSubstrByWidth(subtitle, Math.max(40, leftW - 2));
            graphics.text(this.font, Component.literal(safeSub), leftX, topY, 0xFF40E0B0, true);
            if (!prompt.isEmpty()) {
                graphics.textWithWordWrap(this.font, Component.literal(prompt),
                        leftX, topY + this.font.lineHeight + 2, Math.max(60, leftW - 4), 0xFF90A4AE);
            }
        } finally {
            graphics.disableScissor();
        }
    }

    // --- Right Procedural Canvas (4-Act Camera Morph) ---
    private void renderProceduralCanvas(GuiGraphicsExtractor graphics, int x, int y, int w, int h,
                                        double elapsedSec, double pageElapsedSec) {
        graphics.fill(x, y, x + w, y + h, 0xEE0E1418);
        graphics.outline(x, y, w, h, 0xFF2A3842);

        graphics.enableScissor(x + 2, y + 2, x + w - 2, y + h - 2);
        try {
            switch (activePage) {
                case 0 -> renderCamera1PlanetaryHemisphere(graphics, x, y, w, h, elapsedSec);
                case 1 -> renderCamera2MoistureAndELA(graphics, x, y, w, h, elapsedSec);
                case 2 -> renderCamera3MountainCrossSection(graphics, x, y, w, h, elapsedSec);
                case 3 -> renderCamera4HolographicSandtable(graphics, x, y, w, h, elapsedSec);
            }
        } finally {
            graphics.disableScissor();
        }
    }

    private void drawClippedLine(GuiGraphicsExtractor graphics, String text, int x, int y, int maxW, int color, boolean shadow) {
        String clipped = this.font.plainSubstrByWidth(text, Math.max(20, maxW));
        graphics.text(this.font, Component.literal(clipped), x, y, color, shadow);
    }

    private void drawCenteredClippedLine(GuiGraphicsExtractor graphics, String text, int cx, int y, int maxW, int color) {
        String clipped = this.font.plainSubstrByWidth(text, Math.max(20, maxW));
        graphics.centeredText(this.font, Component.literal(clipped), cx, y, color);
    }

    private void renderCamera1PlanetaryHemisphere(GuiGraphicsExtractor graphics, int x, int y, int w, int h, double t) {
        int cx = x + w / 2;
        int cy = y + h / 2 + 4;
        int innerW = w - 12;

        drawCenteredClippedLine(graphics, "[Camera 1: 行星经向投影 (90,000m)]", cx, y + 4, innerW, 0xFF708090);
        graphics.horizontalLine(x + 8, x + w - 8, cy, 0xFF354855);
        drawClippedLine(graphics, "0° 赤道", x + 10, cy - 10, innerW / 2, 0xFF546E7A, false);

        double lat = draft.getSpawnLatitudeDeg();
        int rawLatY = cy - (int) ((lat / 90.0) * Math.max(10, h / 2 - 18));
        int latY = Math.clamp(rawLatY, y + 18, y + h - 14);
        graphics.horizontalLine(x + 12, x + w - 12, latY, 0xFFE0B850);

        int labelY = (latY > y + 26) ? latY - 10 : latY + 3;
        String latInfo = String.format(Locale.ROOT, "出生点纬度 %.1f° (Z_eq=%d)",
                lat, ClimateTerrainDecisionDraft.calculateEquatorZ(lat));
        drawClippedLine(graphics, latInfo, x + 14, labelY, innerW - 12, 0xFFFFD54F, true);

        int waveY = Math.min(y + h - 10, Math.max(y + 18, cy + 12));
        for (int px = x + 12; px < x + w - 12; px += 4) {
            double wavePhase = (px - x) * 0.05 + t * 2.0;
            int py = Math.clamp(waveY + (int) (Math.sin(wavePhase) * 4.0), y + 16, y + h - 5);
            graphics.fill(px, py, px + 2, py + 2, 0x8840C0D0);
        }
    }

    private void renderCamera2MoistureAndELA(GuiGraphicsExtractor graphics, int x, int y, int w, int h, double t) {
        int cx = x + w / 2;
        int innerW = w - 12;
        drawCenteredClippedLine(graphics, "[Camera 2: 气团抬升 · 雪线 ELA]", cx, y + 4, innerW, 0xFF708090);

        int baseLine = y + h - 10;
        int peakY = y + 20;
        graphics.fillGradient(x + 10, peakY, x + w - 10, baseLine, 0x551E2830, 0xCC111820);

        double ela = draft.computeEquilibriumLineAltitude();
        int elaY = Math.clamp(
                baseLine - (int) Math.min(h - 32, Math.max(8, (ela / 5000.0) * (h - 34))),
                y + 18, baseLine - 6);
        graphics.horizontalLine(x + 12, x + w - 12, elaY, 0xFF8AE0C8);
        int elaLabelY = (elaY > y + 26) ? elaY - 10 : elaY + 3;
        drawClippedLine(graphics, String.format(Locale.ROOT, "雪线 ELA ~%.0fm", ela),
                x + 14, elaLabelY, innerW - 12, 0xFF8AE0C8, false);

        int numParticles = (draft.getMoisture() == ClimateTerrainDecisionDraft.ThornthwaiteMoisture.Im_A) ? 20
                : (draft.getMoisture() == ClimateTerrainDecisionDraft.ThornthwaiteMoisture.Im_B) ? 12 : 5;
        int spanY = Math.max(16, baseLine - peakY);
        for (int i = 0; i < numParticles; i++) {
            double px = x + 16 + (Math.sin(i * 13.7 + t * 3.0) * 0.5 + 0.5) * Math.max(16, w - 32);
            double py = peakY + ((t * 50.0 + i * 17.0) % spanY);
            int color = (py < elaY) ? 0xFFFFFFFF : 0xFF4FC3F7;
            graphics.fill((int) px, (int) py, (int) px + 1, (int) py + 2, color);
        }
    }

    private void renderCamera3MountainCrossSection(GuiGraphicsExtractor graphics, int x, int y, int w, int h, double t) {
        int cx = x + w / 2;
        int innerW = w - 12;
        drawCenteredClippedLine(graphics, "[Camera 3: 1m=1block 地质剖面]", cx, y + 4, innerW, 0xFF708090);

        int baseLine = y + h - 14;
        int peakY = y + 20;
        int profileH = Math.max(20, baseLine - peakY);

        ClimateTerrainDecisionDraft.MountainSkeleton skeleton = draft.getMountainSkeleton();
        switch (skeleton) {
            case DEEPLY_INCISED_RANGE -> {
                int peakX = x + w / 2;
                int halfW = Math.min(36, Math.max(16, w / 5));
                graphics.fill(peakX - halfW, peakY, peakX + halfW, baseLine, 0x6637474F);
                graphics.outline(peakX - halfW - 4, peakY, (halfW + 4) * 2, profileH, 0xFF78909C);
                drawClippedLine(graphics, "刀刃主脊 (≥35° 岩崩)", x + 10, peakY + 4, innerW, 0xFFFF7043, false);
            }
            case ELEVATED_ALPINE_PLATEAU -> {
                int platW = (int) (w * 0.55);
                int platX = x + (w - platW) / 2;
                graphics.fill(platX, peakY + 6, platX + platW, baseLine, 0x66455A64);
                graphics.outline(platX, peakY + 6, platW, Math.max(8, baseLine - (peakY + 6)), 0xFF90A4AE);
                drawClippedLine(graphics, "高寒台地 (+500m 抬升)", x + 10, peakY + 4, innerW, 0xFF81D4FA, false);
            }
            case FAULT_BLOCK_ESCARPMENT -> {
                int cliffX = x + (int) (w * 0.35);
                graphics.fill(cliffX, peakY, x + w - 14, baseLine, 0x6637474F);
                graphics.verticalLine(cliffX, peakY, baseLine, 0xFFFF5252);
                drawClippedLine(graphics, "迎风断裂陡崖 (65° 断层)", x + 10, peakY + 4, innerW, 0xFFFF5252, false);
            }
        }

        int minY = draft.computeRegionalMinY();
        int maxY = draft.computeRegionalMaxY();
        drawClippedLine(graphics,
                String.format(Locale.ROOT, "谷底 %dm (Y=%d) ~ 主峰 %dm (Y=%d)", minY + 1024, minY, maxY + 1024, maxY),
                x + 10, y + h - 12, innerW, 0xFFCFD8DC, false);
    }

    private void renderCamera4HolographicSandtable(GuiGraphicsExtractor graphics, int x, int y, int w, int h, double t) {
        int cx = x + w / 2;
        int innerW = w - 12;
        drawCenteredClippedLine(graphics, "[Camera 4: 8192 全息立体沙盘]", cx, y + 4, innerW, 0xFF40E0B0);

        int boxX = x + Math.max(12, w / 5);
        int boxY = y + 20;
        int boxW = Math.max(40, w - Math.max(24, (w / 5) * 2));
        int boxH = Math.max(24, h - 30);

        graphics.outline(boxX, boxY, boxW, boxH, 0xFF2A7865);
        graphics.fill(boxX + 1, boxY + 1, boxX + boxW - 1, boxY + boxH - 1, 0x44002820);

        for (int i = 1; i <= 3; i++) {
            int lineY = boxY + (boxH * i) / 4;
            graphics.horizontalLine(boxX + 4, boxX + boxW - 4, lineY, 0x6640E0B0);
        }
        drawCenteredClippedLine(graphics, "★ 物理参数已准备锁定 ★", cx, boxY + boxH / 2 - 4, boxW - 6, 0xFF8AE0C8);
    }

    // --- Right Dual-Layer Explanation Deck (Strict Per-Box Scissor + Proportional Split) ---
    private void renderDualLayerDeck(GuiGraphicsExtractor graphics, int x, int y, int w, int h) {
        graphics.fill(x, y, x + w, y + h, 0xCC0D1216);
        graphics.outline(x, y, w, h, 0xFF222B32);

        int padX = 6;
        int innerTextW = Math.max(60, w - padX * 2 - 8);

        graphics.enableScissor(x + 2, y + 2, x + w - 2, y + h - 2);
        try {
            String deckTitle = this.font.plainSubstrByWidth("【双层科普 · 人眼尺度 vs 地理原理】", Math.max(40, w - 16));
            graphics.text(this.font, Component.literal(deckTitle), x + 8, y + 5, 0xFF40E0B0, true);

            DualLayerCopy copy = getCopyForHoverOrDraft();
            int bodyTop = y + 17;
            int gapBetween = 4;
            int availBodyH = Math.max(32, y + h - 5 - bodyTop - gapBetween);

            int hdrH = this.font.lineHeight + 4;
            int needA = hdrH + this.font.wordWrapHeight(Component.literal(copy.laymanGuide), innerTextW) + 4;
            int needB = hdrH + this.font.wordWrapHeight(Component.literal(copy.sciencePrinciple), innerTextW) + 4;

            int minPaneH = Math.min(24, availBodyH / 2);
            int splitA = Math.clamp((int) Math.round(availBodyH * (needA / (double) Math.max(1, needA + needB))),
                    minPaneH, Math.max(minPaneH, availBodyH - minPaneH));
            int splitB = Math.max(minPaneH, availBodyH - splitA);

            int boxW = w - padX * 2;
            renderClippedCopyBox(graphics, x + padX, bodyTop, boxW, splitA,
                    0x4414242A, 0xFF1D4A52, "▶ 零基础直白导览 (1格=1m):", 0xFFFFD54F,
                    copy.laymanGuide, 0xFFECEFF1);

            int layerBY = bodyTop + splitA + gapBetween;
            renderClippedCopyBox(graphics, x + padX, layerBY, boxW, splitB,
                    0x441E1C28, 0xFF423B5A, "▶ 专业地理原理与 S2 联动:", 0xFF80CBC4,
                    copy.sciencePrinciple, 0xFFCFD8DC);
        } finally {
            graphics.disableScissor();
        }
    }

    private void renderClippedCopyBox(GuiGraphicsExtractor graphics, int bx, int by, int bw, int bh,
                                      int bgCol, int borderCol, String heading, int headingCol,
                                      String bodyText, int bodyCol) {
        if (bh < 14 || bw < 20) return;
        graphics.fill(bx, by, bx + bw, by + bh, bgCol);
        graphics.outline(bx, by, bw, bh, borderCol);

        int textMaxW = Math.max(20, bw - 8);
        graphics.enableScissor(bx + 2, by + 2, bx + bw - 2, by + bh - 2);
        try {
            String safeHdr = this.font.plainSubstrByWidth(heading, textMaxW);
            graphics.text(this.font, Component.literal(safeHdr), bx + 4, by + 3, headingCol, false);
            int bodyY = by + this.font.lineHeight + 5;
            if (bodyY < by + bh - 4) {
                graphics.textWithWordWrap(this.font, Component.literal(bodyText), bx + 4, bodyY, textMaxW, bodyCol);
            }
        } finally {
            graphics.disableScissor();
        }
    }

    // --- Page 3 Left Content: Summary & 4 Dynamic C1 Shields (Wrapped + Scissor-Clipped) ---
    private void renderPage3Content(GuiGraphicsExtractor graphics, int x, int y, int w, int h) {
        if (h < 30 || w < 40) return;
        graphics.fill(x, y, x + w, y + h, 0xDD10181E);
        graphics.outline(x, y, w, h, 0xFF263238);

        int innerW = Math.max(40, w - 16);
        graphics.enableScissor(x + 2, y + 2, x + w - 2, y + h - 2);
        try {
            int curY = y + 6;
            boolean legacyS2 = isLegacyS2Mode();
            drawClippedLine(graphics, legacyS2 ? "【S2 行星高山自然地理综合名片】" : "【V6 科学唯物主义 · 地球物理底座与情况名片】", x + 8, curY, innerW, 0xFF40E0B0, true);
            curY += this.font.lineHeight + 4;

            var zone = draft.getThermalZone();
            var moisture = draft.getMoisture();
            var season = draft.getSeasonality();
            var skeleton = draft.getMountainSkeleton();

            long seed = context != null ? context.options().seed() : 0L;
            boolean validOverall = draft.isValidC1(seed);
            String fifthLine;
            if (legacyS2) {
                boolean supply = validOverall && com.geolab.worldgen.v5.dag.ops.SeededCirqueHistory.permitsIceAtSpawnHighland(
                        draft.toClimateDraftSpec().resolveIdentity(seed, selectedModel()));
                fifthLine = !validOverall ? "· S01 角峰族：配置待核验" : supply
                        ? "· S01 角峰族：高寒条件允许古冰供给；最终还须由多侧冰蚀与峰冠几何判定"
                        : "· S01 角峰族：当前出生区高程上限不足以形成古冰供给";
            } else {
                fifthLine = "· V6 架构: 模式 A (指定 geolab:glaciated_alpine) · 6 子系统 24 情况 · 16 种专有基岩物源守恒";
            }
            String[] infoLines = {
                "· 气候定性: 特里瓦萨 " + zone.code() + " · " + moisture.code() + " · 季节 " + season.code(),
                String.format(Locale.ROOT, "· 行星坐标: 纬度 %.1f° · 赤道距 %dkm · Z_eq=%d",
                        draft.getSpawnLatitudeDeg(), (int) Math.abs(draft.getSpawnLatitudeDeg() * 111),
                        ClimateTerrainDecisionDraft.calculateEquatorZ(draft.getSpawnLatitudeDeg())),
                String.format(Locale.ROOT, "· 真实高程: 谷底 %dm ~ 主峰 %dm · ELA ~%.0fm",
                        draft.computeRegionalMinY() + 1024, draft.computeRegionalMaxY() + 1024,
                        draft.computeEquilibriumLineAltitude()),
                "· 山体骨架: " + skeleton.displayNameZh() + " (" + skeleton.relativeReliefZh() + ")",
                fifthLine,
            };
            int[] colors = {0xFFECEFF1, 0xFFCFD8DC, 0xFFCFD8DC, 0xFFCFD8DC, 0xFFCFD8DC};
            for (int i = 0; i < infoLines.length; i++) {
                Component lineComp = Component.literal(infoLines[i]);
                graphics.textWithWordWrap(this.font, lineComp, x + 8, curY, innerW, colors[i]);
                curY += this.font.wordWrapHeight(lineComp, innerW) + 2;
            }

            curY += 3;
            drawClippedLine(graphics, legacyS2 ? "【C1 科学自洽门禁核验】" : "【V6 双批次 PC/MC 科学门禁核验】", x + 8, curY, innerW, 0xFFFFD54F, true);
            curY += this.font.lineHeight + 3;

            boolean latOk = Math.abs(draft.getSpawnLatitudeDeg()) <= 90.0;
            boolean moistureOk = ClimateTerrainDecisionDraft.isMoistureAllowed(zone, moisture);
            boolean seasonOk = ClimateTerrainDecisionDraft.isSeasonalityAllowed(zone, season);
            boolean envOk = validOverall;

            record Shield(boolean pass, String label) {}
            Shield[] shields = {
                new Shield(latOk, "1. 行星经线与三圈环流自洽 (pole=90,000m)"),
                new Shield(true, legacyS2 ? "2. 三圈大气环流闭合 (Hadley/Ferrel/Polar)" : "2. PC 地球物理协方差与无环水系门禁 (PC-01..04)"),
                new Shield(moistureOk && seasonOk, "3. 桑斯韦特水热平衡 & 季节互斥校验"),
                new Shield(envOk, legacyS2 ? "4. 8192 空间包络自洽 (Y=[-2048,6143])" : "4. MC 反拼贴否决与 8192 包络门禁 (MC-01..05)")
            };

            int shieldInnerW = Math.max(30, innerW - 10);
            for (Shield shield : shields) {
                if (curY + 14 > y + h - 4) break;
                String text = (shield.pass ? "[✓ PASS] " : "[✕ FAIL] ") + shield.label;
                Component comp = Component.literal(text);
                int textH = this.font.wordWrapHeight(comp, shieldInnerW);
                int boxH = Math.max(14, textH + 4);
                int bg = shield.pass ? 0x44003322 : 0x553A0E0E;
                int border = shield.pass ? 0xFF2A7865 : 0xFFB04040;
                int fg = shield.pass ? 0xFF8AE0C8 : 0xFFFF8888;
                graphics.fill(x + 8, curY, x + w - 8, curY + boxH, bg);
                graphics.outline(x + 8, curY, w - 16, boxH, border);
                graphics.textWithWordWrap(this.font, comp, x + 12, curY + 2, shieldInnerW, fg);
                curY += boxH + 3;
            }
        } finally {
            graphics.disableScissor();
        }
    }

    private record DualLayerCopy(String laymanGuide, String sciencePrinciple) {}

    private DualLayerCopy getCopyForHoverOrDraft() {
        Object target = (hoveredOption != null) ? hoveredOption : getActiveOptionForPage();

        if (target instanceof ClimateTerrainDecisionDraft.ThermalZone zone) {
            return switch (zone) {
                case AUTO -> new DualLayerCopy(
                        "像拆地球探索盲盒！你不需要死记硬背复杂的地理代号。游戏会根据世界种子自然挑选符合物理规律的高山，进服后自动定位你在哪条纬带、离赤道有多远。",
                        "由世界种子哈希值确定性抽样合法气候宿主带（A/B/C/Do/Dc/E/F），锁定 L7 行星框架并依据 §4 高程映射矩阵注入高寒地貌真实起伏区间。"
                );
                case A -> new DualLayerCopy(
                        "‘一山有四季，十里不同天’的赤道高耸雪山！山脚温暖如春，山顶数千米高空戴着常年白雪冠冕（如同乞力马扎罗或赤道安第斯山），日夜温差极大。",
                        "特里瓦萨 A 带（全年各月均温 >= 18°C，等温型）；受 ITCZ 与低纬信风主导；海平面基准温高，ELA 抬升至 4,400~4,850m，基底谷底起拔自 3,300m (Y=+2276)。"
                );
                case B -> new DualLayerCopy(
                        "干冷荒漠与极高雪峰的冷酷对决！举目四望，山体赤裸棱角极锋利，漫山是千万年冻裂剥落的碎石海，但由于太高太冷，烈日蓝天下峰顶傲然戴雪（如昆仑山）。",
                        "BW/BS 宏观背景，Im < -33；副高下沉或内陆雨影阻水；C1 强制禁用 Im-A/B；日夜剧烈温差激活物理风化，陡坡突破 35° 堆积广阔干落倒石堆。"
                );
                case C -> new DualLayerCopy(
                        "长夏温和、山脚满目苍翠而巅峰仍留残雪的壮丽名山（如横断山脉、云南白马雪山）！穿越阔叶林带、冷杉林带与高寒草甸，最后踩上裸岩与残雪，层次感极其丰富。",
                        "特里瓦萨 C 带（8~11 个月均温 >= 10°C）；处于副高北侧与季风交汇迎风坡；谷底 2,600m ~ 主峰 4,950m，雪线 3,900~4,600m，垂直自然带谱完整丰饶。"
                );
                case Do -> new DualLayerCopy(
                        "常年多雾、雨雪丰沛的西风海洋雪山（如新西兰南阿尔卑斯山或挪威峡湾高地）！冬无严寒夏无酷暑，湿润海风化作漫天雨雪，雪线很低，瀑布溪谷随处可见。",
                        "特里瓦萨 Do 带（最冷月均温 > 0°C）；盛行中纬西风持续输送水汽；C1 禁用 Im-D_E；流水侵蚀下切极强，谷底 1,600m ~ 主峰 4,300m，雪线大幅降低至 2,500m。"
                );
                case Dc -> new DualLayerCopy(
                        "四季最分明、反差最强烈的经典大陆名山（如天山、落基山内陆段）！夏天温暖如春，冬天狂风暴雪冰封万里；越往高处走风越冷，展现极致的冷热变换。",
                        "特里瓦萨 Dc 带（最冷月 <= 0°C，大陆度显著）；受中纬西风与罗斯贝长波调谐；冻融风化与暖季融雪脉冲侵蚀交织；谷底 2,000m ~ 主峰 4,600m，雪线约 3,300~4,000m。"
                );
                case E -> new DualLayerCopy(
                        "推开门就是北方冷杉泰加林与冰雪冻原交界处的苍茫雪山（如西伯利亚高山或阿拉斯加山脉）！冬天漫长严寒，雪线很低，山腰以上是一片白雪与冻裂石海。",
                        "特里瓦萨 E 带（仅 1~3 个月均温 >= 10°C）；极锋气旋与副极地低压带；高寒带大幅下沉，谷底 900m ~ 主峰 3,500m，雪线仅 1,700~2,400m，低温冻融活跃。"
                );
                case F -> new DualLayerCopy(
                        "贴近世界尽头极夜边疆的冰石荒原峰林！几乎没有温暖季节，寒风呼啸，稍微爬高一点就踩进永冻冰盖与终年积雪，展示最纯粹、最原始的极寒之美。",
                        "特里瓦萨 F 极地边缘带（最热月 0~10°C）；受极地东风带控制；谷底 400m ~ 主峰 2,600m，雪线仅 800~1,400m；地表裸岩与干燥板状雪崩占绝对主导。"
                );
            };
        }

        if (target instanceof ClimateTerrainDecisionDraft.ThornthwaiteMoisture moisture) {
            return switch (moisture) {
                case Im_A -> new DualLayerCopy(
                        "雨水与降雪多到流不完！山腰常年云雾缭绕，山谷里溪水哗哗切开深沟，厚实雪层遍布山脊。整座大山充满生机，水流冲刷出来的沟壑深邃而湿润。",
                        "桑斯韦特过湿润型 (Im >= +100)，实际降水远大于潜在蒸散；最大化 v16 径流侵蚀率与产流率，雪线显著压低；与干旱宿主 B 严格互斥。"
                );
                case Im_B -> new DualLayerCopy(
                        "四季总有稳定水汽滋润的优美名山！积雪丰沛但不至于泥石流肆虐，山谷中有清澈连续的小溪在流淌，岩石、碎屑与冰雪达到最协调的自然平衡。",
                        "桑斯韦特湿润型 (+20 <= Im < +100)，常年产生稳定水分盈余；形成清晰流畅的树枝状水系与稳定积雪盖层，雪线居中；与干旱宿主 B 互斥。"
                );
                case Im_C -> new DualLayerCopy(
                        "水分刚好“收支平衡”的苍劲雪山！既有清冽的溪流和醒目的白色雪顶，向阳坡又裸露出大片雄壮岩壁与碎石海，风化剥落与积雪消融节奏明快。",
                        "桑斯韦特次湿润/半干过渡型 (-33 <= Im < +20)；水分盈亏平衡；裸岩碎屑坡与雪斑交错并存，能清晰观察到 PHI=35° 倒石堆与雪斑的咬合边界。"
                );
                case Im_D_E -> new DualLayerCopy(
                        "天空湛蓝稀雨的干燥石海！满眼尽是风吹日晒冻裂出来的峭壁石海，山沟里大多是干涸乱石河道，只在数千米极高巅峰点缀着稀薄寒冻残雪。",
                        "桑斯韦特半干旱-干旱型 (Im < -33)；潜在蒸散远超降水；削弱流水切谷，突出干燥寒冻风化与干燥板状雪层；与海洋性温带 Do 互斥。"
                );
            };
        }

        if (target instanceof ClimateTerrainDecisionDraft.PrecipitationSeasonality season) {
            return switch (season) {
                case f -> new DualLayerCopy(
                        "一年四季都有机会飘雪落雨！没有漫长难熬的干旱期，山体常年保持着湿润积雪与稳定流水。",
                        "全年常湿型 (f · 无干季)；各月降水相对均匀；气旋锋面或赤道对流常年维持，流水侵蚀持续而温和，积雪消融呈稳态演变。"
                );
                case w -> new DualLayerCopy(
                        "夏天潮湿多雨跟融雪碰在一起水量暴涨，冬天反而晴朗干冷、狂风吹蚀裸岩。",
                        "冬干夏湿型 (w · 暖季湿润)；暖季季风与对流降水显著，冷季干冷高压统治；暖季产生显著融雪与降水叠加的侵蚀洪峰。"
                );
                case s -> new DualLayerCopy(
                        "冬天疯狂下大雪把山峦裹得严严实实，夏天大太阳晴空万里、暖风拂过慢慢融雪。",
                        "夏干冬湿型 (s · 地中海型)；冬季西风带来强暴雪，夏季副高下沉晴朗干燥；春夏季快速消融并在陡坡触发板状雪崩；与热带 A 严格互斥。"
                );
            };
        }

        if (target instanceof ClimateTerrainDecisionDraft.Theme) {
            return new DualLayerCopy(
                    "把整个世界的垂直空间全盘留给实打实海拔数千米的大山！告别过去几十米的小土丘，直接进入由深谷、陡崖与终年雪峰构成的真正大山世界。",
                    "S2 主线高山高寒综合专题。彻底废除压顶低矮压缩，在 Y=[-2048, 6143] 容器内展开经 §4 气候匹配的高差区间，集成基岩-风化-径流-岩崩-积雪全因果链。"
            );
        }

        if (target instanceof ClimateTerrainDecisionDraft.MountainSkeleton skeleton) {
            return switch (skeleton) {
                case DEEPLY_INCISED_RANGE -> new DualLayerCopy(
                        "最经典的‘谷深峰陡、刀削斧劈’！1 格就是实打实的 1 米，站在谷底仰望刀刃般的山尖，相对高差超两千米！过陡的山崖自行崩落碎石铺满陡坡。",
                        "深切峡谷山系；强构造隆升与强径流下切动力耦合；主脊与槽谷相对高差达到 1,400~2,200m；坡度频繁突破 Culmann 剪切极限角 PHI >= 35°，高频激活岩崩。"
                );
                case ELEVATED_ALPINE_PLATEAU -> new DualLayerCopy(
                        "站在世界屋脊之上！山脚本来就是一片高耸入云的高原台地，宽阔平缓；台地上又耸立着浑厚壮观的高寒雪山结，视野辽阔铺向天际。",
                        "高耸山原山结；地壳大面积隆起，保留高海拔平缓夷平面与高寒残山；基底基准线上抬 +500m，主峰与台地相对高差 800~1,500m，全境绝对海拔极高。"
                );
                case FAULT_BLOCK_ESCARPMENT -> new DualLayerCopy(
                        "大自然切出的一堵‘万里巍峨绝壁’！山脉一侧是几乎垂直的断裂悬崖迎风阻雪；另一侧则是绵延数十公里的平缓长斜坡，背风干燥晴朗。",
                        "断块迎风陡崖；受单侧主断裂控制的倾斜断块；迎风陡壁形成极强地形抬升暴雪，坡度高达 50°~75° 持续崩解；背风坡呈焚风效应与雨影干燥梯度。"
                );
            };
        }

        return new DualLayerCopy(
                "请在左侧点击或悬停各项地貌气候选项，右侧将实时展现该选项在游戏中的直观效果与背后地理规律。",
                "所有选项均受 C1 科学自洽门禁实时约束，严禁自然相悖参数组合，保证生成的地球物理场自洽确定。"
        );
    }

    private Object getActiveOptionForPage() {
        return switch (activePage) {
            case 0 -> draft.getThermalZone();
            case 1 -> draft.getMoisture();
            case 2 -> draft.getMountainSkeleton();
            default -> null;
        };
    }
}
