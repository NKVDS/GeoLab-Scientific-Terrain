package com.geolab.worldgen.v5.dag;

import com.geolab.worldgen.geology.ScientificRockType;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.performance.PlanningCancellation;
import com.geolab.worldgen.v3.NearestLandformSearch;
import com.geolab.worldgen.v5.S2InheritedRelief;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

/**
 * Pure-Java asynchronous observation & lithology locator for V5 Wave-1 ({@code s2-layered-field-dag-v16}).
 *
 * <p>Operates strictly on {@code 128m x 128m} {@link FrozenMacroPatch} units via {@link NearestLandformSearch},
 * never passes player cancellation flags into {@link S2MacroPatchEngine#macroPatch(int, int)} (so
 * shared single-flight chunk loads are never aborted), enforces bounded cold-patch budgets, and
 * pre-screens dry stable 1m landing columns via {@link ColumnHorizons}.</p>
 */
public final class S2ObservationSearch {

    public static final int DEFAULT_RADIUS = 512;
    public static final int MAX_RADIUS = 4096;
    public static final int MAX_PATCH_BUDGET = 256;
    public static final int MAX_COLD_PATCH_BUDGET = 48;

    public static final Map<String, String> LANDFORM_LABELS;
    private static final Map<String, String> LEGACY_DAG_LABELS;
    private static final Map<String, String> RIDGE_LABELS;
    private static final Map<String, String> RETREAT_LABELS;
    public static final Map<String, ScientificRockType> ROCK_TYPES_BY_KEY;

    static {
        Map<String, String> labels = new LinkedHashMap<>();
        labels.put("rockfall_scar", "岩崩/滑塌陡壁剥蚀面 (Culmann崖壁)");
        labels.put("talus_apron", "崩积倒石堆 / 角砾碎石裙");
        labels.put("rockfall_boulder", "F09 孤立崩落巨砾 (次网格地物)");
        labels.put("fluvial_gorge", "流水深切峡谷 / 基岩溪槽");
        labels.put("spillway_channel", "泄水主槽保护带 (Q≥220 巨砾禁区)");
        labels.put("alluvial_gravel", "高能冲积砂砾扇 / 砾石河床");
        labels.put("alluvial_silt", "低能冲积粉砂滩 / 缓坡细粒层");
        labels.put("regolith_mantle", "高寒冻融风化残积覆盖坡");
        labels.put("snowpack", "高寒积雪覆盖带");
        labels.put("snowline_edge", "雪线—裸岩过渡边缘带");
        labels.put("lithology_contact", "构造基岩岩性接触带");
        labels.put("bare_bedrock", "高度暴露裸露基岩面");
        LEGACY_DAG_LABELS = Collections.unmodifiableMap(new LinkedHashMap<>(labels));
        labels.put("lee_snow_patch", "F30 背风积雪斑");
        labels.put("wind_scoured_crest", "F31 风吹少雪脊面");
        RIDGE_LABELS = Map.copyOf(labels);
        labels.put("retreat_till", "S31 退冰后出露的冰碛覆盖");
        labels.put("retreat_bedrock", "S31 退冰后出露的冰蚀岩床");
        RETREAT_LABELS = Map.copyOf(labels);
        labels.put("horn_symmetric", "S01 近对称三面角峰");
        labels.put("horn_asymmetric", "S01 不等侧三面角峰（偏斜角峰）");
        labels.put("residual_polyhedral_peak", "S01 残余多面角峰");
        labels.put("tall_narrow_peak", "S01 高窄角峰");
        labels.put("low_stocky_peak", "S01 矮壮角峰");
        labels.put("blunted_top_horn", "S01 顶部钝化角峰");
        // Compatibility alias retained for existing maps and teaching scripts.
        labels.put("asymmetric_horn", "S01 不等侧三面角峰（偏斜角峰，兼容别名）");
        labels.replaceAll((key, label) -> label.startsWith("S01 ") ? label+" · 模型候选" : label);
        labels.put("double_peak", "S02 同一峰冠的双峰");
        labels.put("toothed_peak", "S02 差异剥蚀的齿状峰列");
        labels.put(com.geolab.worldgen.v5.dag.ops.JointedCrown.KEY, "S02 节理块化顶 · 模型候选");
        labels.put("main_secondary_peak", "S02 山体主次峰（定位到次峰）");
        labels.put("intact_peak_shoulder", "S03 完整宽肩");
        labels.put("collapsed_peak_shoulder", "S03 局部肩崩");
        labels.put("remnant_peak_shoulder", "S03 残肩");
        labels.put("breached_peak_shoulder", "S03 峰肩侧缺口");
        labels.put("immature_blunt_peak", "S04 低冰蚀宽钝峰顶（发育阶段未判定）");
        labels.put("blunt_peak", "S04 钝化残峰 · 模型候选");
        labels.put("truncated_peak", "S04 削截峰顶 · 模型候选");
        labels.put("breached_peak", "S04 被切穿的原峰冠 · 模型候选");
        LANDFORM_LABELS = Collections.unmodifiableMap(labels);

        Map<String, ScientificRockType> rocks = new LinkedHashMap<>();
        for (ScientificRockType rock : ScientificRockType.values()) {
            rocks.put(rock.path().toLowerCase(Locale.ROOT), rock);
        }
        ROCK_TYPES_BY_KEY = Collections.unmodifiableMap(rocks);
    }

    public record Bounds(int minX, int minZ, int maxX, int maxZ) {
        public boolean contains(int wx, int wz) {
            return wx >= minX && wx <= maxX && wz >= minZ && wz <= maxZ;
        }

        public boolean intersectsPatch(int px, int pz) {
            int x0 = px * FrozenMacroPatch.PATCH_METRES;
            int z0 = pz * FrozenMacroPatch.PATCH_METRES;
            return x0 + FrozenMacroPatch.PATCH_METRES - 1 >= minX && x0 <= maxX
                    && z0 + FrozenMacroPatch.PATCH_METRES - 1 >= minZ && z0 <= maxZ;
        }
    }

    public record SearchMatch(
            String key,
            String label,
            int targetX,
            int targetY,
            int targetZ,
            int landingX,
            int landingY,
            int landingZ,
            double distanceMetres,
            String detailSummary,
            ScientificRockType primaryRock
    ) {}

    public record SearchOutcome(
            NearestLandformSearch.Status status,
            Optional<SearchMatch> match,
            int visitedPatches,
            int coldPatchesComputed,
            boolean coldBudgetExhausted
    ) {}

    private S2ObservationSearch() {}

    public static Map<String, String> landformLabels(String model) {
        return S2MacroPatchEngine.hasCirques(model) ? LANDFORM_LABELS :
                S2MacroPatchEngine.RETREAT_VERSION.equals(model) ? RETREAT_LABELS :
                S2MacroPatchEngine.RIDGE_VERSION.equals(model) ? RIDGE_LABELS : LEGACY_DAG_LABELS;
    }

    public static Optional<ScientificRockType> parseRockType(String raw) {
        if (raw == null || raw.isBlank()) return Optional.empty();
        String key = raw.trim().toLowerCase(Locale.ROOT);
        if (key.startsWith("geolab:")) {
            key = key.substring(7);
        }
        return Optional.ofNullable(ROCK_TYPES_BY_KEY.get(key));
    }

    public static SearchOutcome searchLandform(
            S2MacroPatchEngine engine,
            String queryKey,
            double originX,
            double originZ,
            int radius,
            Bounds bounds,
            BooleanSupplier cancelled) {
        return searchLandform(engine, queryKey, originX, originZ, radius, bounds, cancelled, null);
    }

    public static SearchOutcome searchLandform(
            S2MacroPatchEngine engine, String queryKey, double originX, double originZ,
            int radius, Bounds bounds, BooleanSupplier cancelled,
            java.util.function.Consumer<com.geolab.worldgen.v5.dag.ops.LocalPeakCrown.Measurement> observedCrown) {
        Objects.requireNonNull(engine, "engine");
        Objects.requireNonNull(queryKey, "queryKey");
        Objects.requireNonNull(bounds, "bounds");
        String normKey = normalizeTargetKey(queryKey);
        String humanLabel = landformLabels(engine.worldIdentity().model()).get(normKey);
        if (humanLabel == null) {
            throw new IllegalArgumentException("Unsupported S2 landform target: " + queryKey);
        }
        return runBoundedSearch(engine, normKey, humanLabel, null, originX, originZ, radius, bounds, cancelled, observedCrown);
    }

    public static SearchOutcome searchRock(
            S2MacroPatchEngine engine,
            ScientificRockType targetRock,
            double originX,
            double originZ,
            int radius,
            Bounds bounds,
            BooleanSupplier cancelled) {
        Objects.requireNonNull(engine, "engine");
        Objects.requireNonNull(targetRock, "targetRock");
        Objects.requireNonNull(bounds, "bounds");
        String key = "rock_" + targetRock.path();
        String label = S2CommandDiagnostics.rockDisplayNameZh(targetRock) + " (" + targetRock.blockId() + ")";
        return runBoundedSearch(engine, key, label, targetRock, originX, originZ, radius, bounds, cancelled, null);
    }

    private static String normalizeTargetKey(String raw) {
        String key = raw.trim().toLowerCase(Locale.ROOT);
        return key.startsWith("geolab:") ? key.substring(7) : key;
    }

    private static SearchOutcome runBoundedSearch(
            S2MacroPatchEngine engine,
            String searchKey,
            String humanLabel,
            ScientificRockType targetRock,
            double originX,
            double originZ,
            int radius,
            Bounds bounds,
            BooleanSupplier cancelled,
            java.util.function.Consumer<com.geolab.worldgen.v5.dag.ops.LocalPeakCrown.Measurement> observedCrown) {
        int clampedRadius = Math.clamp(radius, 1, MAX_RADIUS);
        NearestLandformSearch index = new NearestLandformSearch(FrozenMacroPatch.PATCH_METRES);
        String fullLabel = "geolab:" + searchKey;
        NearestLandformSearch.Query query = new NearestLandformSearch.Query(
                originX, originZ, clampedRadius, fullLabel, MAX_PATCH_BUDGET);

        Map<String, SearchMatch> details = new ConcurrentHashMap<>();
        AtomicInteger coldCounter = new AtomicInteger(0);
        AtomicBoolean coldBudgetHit = new AtomicBoolean(false);
        double radiusSq = (double) clampedRadius * clampedRadius;
        var crowns = ("double_peak".equals(searchKey) || "main_secondary_peak".equals(searchKey)
                || "toothed_peak".equals(searchKey) || "immature_blunt_peak".equals(searchKey)
                || com.geolab.worldgen.v5.dag.ops.JointedCrown.KEY.equals(searchKey)
                || com.geolab.worldgen.v5.dag.ops.ErodedSummit.isKey(searchKey))
                ? new PeakCrownSearch(engine,cancelled) : null;

        NearestLandformSearch.Result raw = index.search(query, cell -> {
            if (cancelled != null && cancelled.getAsBoolean()) {
                return List.of();
            }
            int px = cell.x();
            int pz = cell.z();
            if (!bounds.intersectsPatch(px, pz)) {
                return List.of();
            }

            SearchMatch bestInCell;
            if (crowns!=null) {
                if(coldBudgetHit.get()) return List.of();
                PeakCrownSearch.Hit hit;
                try {
                    hit=crowns.nearest(px,pz,searchKey,originX,originZ,radiusSq,bounds,observedCrown);
                } catch(PeakCrownSearch.Exhausted exhausted) {
                    coldBudgetHit.set(true);
                    return List.of();
                } catch(java.util.concurrent.CancellationException stopped) {
                    if(cancelled!=null && cancelled.getAsBoolean()) return List.of();
                    throw stopped;
                }
                if(hit==null) return List.of();
                var col=engine.projectColumn(hit.x(),hit.z());
                int y=col.fluidOrGroundTop();
                int[] land=pickSafeDryLanding(engine,hit.x(),hit.z(),y,bounds);
                bestInCell=new SearchMatch(searchKey,humanLabel,hit.x(),y,hit.z(),land[0],land[1],land[2],
                        hit.distance(),hit.description(),col.bedrockRock());
            } else if (searchKey.endsWith("_peak_shoulder")) {
                int x0=px*128,z0=pz*128;
                java.util.List<com.geolab.worldgen.v5.dag.ops.HornShoulder.Observation> shoulders;
                try {
                    shoulders = engine.horns().orElseThrow().shoulders(Math.max(x0,bounds.minX()),
                            Math.max(z0,bounds.minZ()),Math.min(x0+127,bounds.maxX()),Math.min(z0+127,bounds.maxZ()),
                            cancelled==null ? ()->false : cancelled);
                } catch (java.util.concurrent.CancellationException stopped) {
                    if (cancelled != null && cancelled.getAsBoolean()) return List.of();
                    throw stopped;
                }
                bestInCell = null;
                for (var shoulder : shoulders) {
                    int x=shoulder.x(), z=shoulder.z();
                    double distance=Math.hypot(x+.5-originX,z+.5-originZ);
                    if (!shoulder.key().equals(searchKey) || !bounds.contains(x,z) || distance*distance>radiusSq
                            || bestInCell!=null && bestInCell.distanceMetres()<=distance) continue;
                    var col=engine.projectColumn(x,z);
                    int y=col.fluidOrGroundTop();
                    int[] land=pickSafeDryLanding(engine,x,z,y,bounds);
                    bestInCell=new SearchMatch(searchKey,humanLabel,x,y,z,land[0],land[1],land[2],
                            distance,shoulder.describe(),col.bedrockRock());
                }
            } else if (isHornQuery(searchKey)) {
                try {
                    bestInCell = findHorn(engine,px,pz,searchKey,humanLabel,originX,originZ,radiusSq,bounds,cancelled);
                } catch (java.util.concurrent.CancellationException stopped) {
                    if (cancelled != null && cancelled.getAsBoolean()) return List.of();
                    throw stopped;
                }
            } else {
            Optional<FrozenMacroPatch> hot = engine.cachedMacroPatch(px, pz);
            FrozenMacroPatch patch;
            if (hot.isPresent()) {
                patch = hot.get();
            } else {
                // Analytic 32m coarse pre-filter for targetRock avoids triggering useless cold MacroPatch solves
                if (targetRock != null && !mightContainRockAnalytic(engine, px, pz, targetRock)) {
                    return List.of();
                }
                if (coldCounter.get() >= MAX_COLD_PATCH_BUDGET) {
                    coldBudgetHit.set(true);
                    return List.of();
                }
                coldCounter.incrementAndGet();
                // Do not pass user cancel directly into cache loader (shared single-flight protection)
                patch = engine.macroPatch(px, pz);
            }

            if (cancelled != null && cancelled.getAsBoolean()) {
                return List.of();
            }

            bestInCell = findBestInPatch(
                    engine, patch, searchKey, humanLabel, targetRock,
                    originX, originZ, radiusSq, bounds, cancelled);
            }
            if (bestInCell == null) {
                return List.of();
            }
            String id = String.format(Locale.ROOT, "geolab:s2_v16/%d/%d/%s", px, pz, searchKey);
            details.put(id, bestInCell);
            return List.of(new NearestLandformSearch.Target(
                    id, Set.of(fullLabel),
                    bestInCell.targetX() + 0.5, bestInCell.targetY(), bestInCell.targetZ() + 0.5,
                    mixSignature(px, pz, bestInCell.targetX(), bestInCell.targetZ())));
        }, () -> (cancelled != null && cancelled.getAsBoolean()));

        if (crowns!=null && coldBudgetHit.get() && raw.status()!=NearestLandformSearch.Status.CANCELLED)
            return new SearchOutcome(NearestLandformSearch.Status.BUDGET_EXHAUSTED,Optional.empty(),
                    raw.visitedCells(),crowns.coldCount(),true);
        Optional<SearchMatch> match = raw.status() == NearestLandformSearch.Status.FOUND
                ? Optional.ofNullable(details.get(raw.target().orElseThrow().id()))
                : Optional.empty();
        NearestLandformSearch.Status status = (raw.status() == NearestLandformSearch.Status.NOT_FOUND_IN_RADIUS
                && coldBudgetHit.get())
                ? NearestLandformSearch.Status.BUDGET_EXHAUSTED
                : raw.status();
        return new SearchOutcome(status, match, raw.visitedCells(), crowns==null ? coldCounter.get() : crowns.coldCount(), coldBudgetHit.get());
    }

    private static SearchMatch findHorn(S2MacroPatchEngine e,int px,int pz,String searchKey,String label,double ox,double oz,
                                        double radiusSq,Bounds b,BooleanSupplier cancelled) {
        var horns=e.horns().orElseThrow();
        String requested = "asymmetric_horn".equals(searchKey) ? "horn_asymmetric" : searchKey;
        int x0=px*FrozenMacroPatch.PATCH_METRES,z0=pz*FrozenMacroPatch.PATCH_METRES;
        SearchMatch best=null;
        double radius = Math.sqrt(radiusSq);
        int minX = Math.max(Math.max(x0,b.minX()),(int)Math.ceil(ox-radius-.5));
        int minZ = Math.max(Math.max(z0,b.minZ()),(int)Math.ceil(oz-radius-.5));
        int maxX = Math.min(Math.min(x0+127,b.maxX()),(int)Math.floor(ox+radius-.5));
        int maxZ = Math.min(Math.min(z0+127,b.maxZ()),(int)Math.floor(oz+radius-.5));
        if (minX > maxX || minZ > maxZ) return null;
        for(var p:horns.within(minX,minZ,maxX,maxZ,requested,cancelled==null ? ()->false : cancelled)) {
            int x=p.summitX(),z=p.summitZ();
            double dist=Math.hypot(x+.5-ox,z+.5-oz);
            if (!b.contains(x,z) || dist*dist>radiusSq || best!=null && dist>=best.distanceMetres()) continue;
            var col=e.projectColumn(x,z);
            int y=col.fluidOrGroundTop();
            int[] land=pickSafeDryLanding(e,x,z,y,b);
            best=new SearchMatch(requested,label,x,y,z,land[0],land[1],land[2],dist,
                    p.describe(S2MacroPatchEngine.hasSharedFaceExposure(e.worldIdentity().model())),col.bedrockRock());
        }
        return best;
    }

    private static boolean isHornQuery(String key) {
        return switch (key) {
            case "asymmetric_horn", "horn_symmetric", "horn_asymmetric",
                    "residual_polyhedral_peak", "tall_narrow_peak", "low_stocky_peak", "blunted_top_horn" -> true;
            default -> false;
        };
    }

    private static boolean mightContainRockAnalytic(S2MacroPatchEngine engine, int px, int pz, ScientificRockType target) {
        S2InheritedRelief relief = engine.inheritedRelief();
        S2BedrockLithologyField lith = engine.lithologyField();
        int baseX = px * FrozenMacroPatch.PATCH_METRES;
        int baseZ = pz * FrozenMacroPatch.PATCH_METRES;
        for (int dz = 16; dz < FrozenMacroPatch.PATCH_METRES; dz += 32) {
            int wz = baseZ + dz;
            for (int dx = 16; dx < FrozenMacroPatch.PATCH_METRES; dx += 32) {
                int wx = baseX + dx;
                double ySurf = relief.spectralSplitElevation1m(wx, wz);
                if (lith.sampleColumn(wx, wz, ySurf).rock() == target
                        || lith.sampleColumn(wx, wz, ySurf - 24.0).rock() == target
                        || lith.sampleColumn(wx, wz, ySurf - 48.0).rock() == target) {
                    return true;
                }
            }
        }
        return false;
    }

    private static SearchMatch findBestInPatch(
            S2MacroPatchEngine engine,
            FrozenMacroPatch patch,
            String searchKey,
            String humanLabel,
            ScientificRockType targetRock,
            double originX,
            double originZ,
            double radiusSq,
            Bounds bounds,
            BooleanSupplier cancelled) {
        // Fast path for F09 planned sub-grid microform boulders
        if ("rockfall_boulder".equals(searchKey)) {
            return findNearestBoulder(engine, patch, humanLabel, originX, originZ, radiusSq, bounds);
        }

        double bestDistSq = Double.POSITIVE_INFINITY;
        int bestWx = 0;
        int bestWz = 0;
        ColumnHorizons bestCols = null;
        String bestNote = "";
        int bestIdx = -1;

        for (int cz = 0; cz < 32; cz++) {
            if (cancelled != null && cancelled.getAsBoolean()) {
                return null;
            }
            int gz = patch.minGridZ() + cz;
            int wz = gz * 4 + 2;
            for (int cx = 0; cx < 32; cx++) {
                int gx = patch.minGridX() + cx;
                int wx = gx * 4 + 2;
                if (!bounds.contains(wx, wz)) {
                    continue;
                }
                double dx = (wx + 0.5) - originX;
                double dz = (wz + 0.5) - originZ;
                double d2 = dx * dx + dz * dz;
                if (d2 > radiusSq || d2 >= bestDistSq) {
                    continue;
                }

                int idx = cz * FrozenMacroPatch.CORE_SIDE + cx;
                String note = match4mCriterion(engine, patch, idx, cx, cz, gx, gz, wx, wz, searchKey, targetRock);
                if (note == null) {
                    continue;
                }

                ColumnHorizons cols = engine.projectColumn(wx, wz);
                if (!confirm1mCriterion(cols, searchKey, targetRock)) {
                    continue;
                }
                bestDistSq = d2;
                bestWx = wx;
                bestWz = wz;
                bestCols = cols;
                bestNote = note;
                bestIdx = idx;
            }
        }

        if (bestCols == null) {
            return null;
        }
        int targetY = bestCols.fluidOrGroundTop();
        int[] landing = pickSafeDryLanding(engine, bestWx, bestWz, targetY, bounds);
        return new SearchMatch(
                searchKey,
                humanLabel,
                bestWx, targetY, bestWz,
                landing[0], landing[1], landing[2],
                Math.sqrt(bestDistSq),
                bestNote + String.format(Locale.ROOT, " | H=%dm (Y=%d)", targetY + 1024, targetY),
                bestCols.bedrockRock()
        );
    }

    private static SearchMatch findNearestBoulder(
            S2MacroPatchEngine engine,
            FrozenMacroPatch patch,
            String humanLabel,
            double originX,
            double originZ,
            double radiusSq,
            Bounds bounds) {
        FrozenMacroPatch.PlannedMicroform bestMf = null;
        double bestDistSq = Double.POSITIVE_INFINITY;
        for (FrozenMacroPatch.PlannedMicroform mf : patch.microforms()) {
            if (mf.kind() != FrozenMacroPatch.PlannedMicroform.Kind.ROCKFALL_BOULDER) continue;
            int wx = mf.anchorBlockX();
            int wz = mf.anchorBlockZ();
            if (!bounds.contains(wx, wz)) continue;
            double dx = (wx + 0.5) - originX;
            double dz = (wz + 0.5) - originZ;
            double d2 = dx * dx + dz * dz;
            if (d2 <= radiusSq && d2 < bestDistSq) {
                bestDistSq = d2;
                bestMf = mf;
            }
        }
        if (bestMf == null) return null;

        int tx = bestMf.anchorBlockX();
        int tz = bestMf.anchorBlockZ();
        int edgeX = tx + bestMf.radiusX() + 2;
        int edgeZ = tz + bestMf.radiusZ() + 2;
        if (!bounds.contains(edgeX, edgeZ)) {
            edgeX = tx;
            edgeZ = tz;
        }
        int[] landing = pickSafeDryLanding(engine, edgeX, edgeZ, bestMf.baseGroundY(), bounds);
        return new SearchMatch(
                "rockfall_boulder",
                humanLabel,
                tx, bestMf.baseGroundY(), tz,
                landing[0], landing[1], landing[2],
                Math.sqrt(bestDistSq),
                "母岩=" + S2CommandDiagnostics.rockDisplayNameZh(bestMf.clastRock())
                        + " 半径=(" + bestMf.radiusX() + "," + bestMf.radiusY() + "," + bestMf.radiusZ() + ")",
                bestMf.clastRock()
        );
    }

    private static String match4mCriterion(
            S2MacroPatchEngine engine,
            FrozenMacroPatch patch,
            int idx,
            int cx,
            int cz,
            int gx,
            int gz,
            int wx,
            int wz,
            String searchKey,
            ScientificRockType targetRock) {
        double reg = patch.hRegolith(idx);
        double tal = patch.hTalus(idx);
        double till = patch.hGlacialTill(idx);
        double grv = patch.hAlluvialGravel(idx);
        double slt = patch.hAlluvialSilt(idx);
        double totalCover = reg + tal + till + grv + slt;
        double cutM = patch.cutMassWasting(idx);
        double cutF = patch.cutFluvial(idx);
        double q = patch.qDischarge(idx);
        double swe = patch.wSnow(idx);

        if (targetRock != null) {
            var sample = engine.lithologyField().sampleColumn(wx, wz, patch.zBedrock(idx));
            if (sample.rock() != targetRock) return null;
            return totalCover < 0.50
                    ? "裸露岩层 (覆土仅 " + String.format(Locale.ROOT, "%.2fm)", totalCover)
                    : "基岩下伏于 " + String.format(Locale.ROOT, "%.2fm", totalCover) + " 覆土下方";
        }

        return switch (searchKey) {
            case "retreat_till" -> till > 0 ? String.format(Locale.ROOT, "退冰覆盖 %.2fm", till) : null;
            case "retreat_bedrock" -> patch.cutGlacial(idx) > .01 ? "此处岩床有古冰剥蚀记录" : null;
            case "rockfall_scar" -> (cutM >= 0.35 && (tal + reg) < 0.50)
                    ? String.format(Locale.ROOT, "岩崩剥蚀=%.2fm, 残存覆土=%.2fm", cutM, tal + reg) : null;
            case "talus_apron" -> (tal >= 0.80)
                    ? String.format(Locale.ROOT, "崩积角砾厚=%.2fm", tal) : null;
            case "fluvial_gorge" -> (cutF >= 0.25 && q >= 100.0)
                    ? String.format(Locale.ROOT, "流水下切=%.2fm, Q=%.0f m³/yr", cutF, q) : null;
            case "spillway_channel" -> patch.isSpillwayKeepout(gx, gz)
                    ? String.format(Locale.ROOT, "泄水主槽 Q=%.0f m³/yr (禁砾带)", q) : null;
            case "alluvial_gravel" -> (grv >= 0.25)
                    ? String.format(Locale.ROOT, "冲积砂砾厚=%.2fm, Q=%.0f", grv, q) : null;
            case "alluvial_silt" -> (slt >= 0.25)
                    ? String.format(Locale.ROOT, "冲积粉砂厚=%.2fm, Q=%.0f", slt, q) : null;
            case "regolith_mantle" -> (reg >= 0.45 && tal < 0.15)
                    ? String.format(Locale.ROOT, "原地残积层厚=%.2fm", reg) : null;
            case "snowpack" -> (swe >= 0.08)
                    ? String.format(Locale.ROOT, "SWE=%.3fm", swe) : null;
            case "lee_snow_patch", "wind_scoured_crest" -> {
                double net = patch.netSnowDrift(wx, wz);
                boolean matches = "lee_snow_patch".equals(searchKey) ? net >= .01 : net <= -.01;
                yield matches ? String.format(Locale.ROOT, "四期风吹雪净收支 %+.3f m 水当量", net) : null;
            }
            case "snowline_edge" -> {
                if (swe < 0.04) yield null;
                boolean hasBareNeighbor = (cx > 0 && patch.wSnow(idx - 1) <= 1e-4)
                        || (cx + 1 < 32 && patch.wSnow(idx + 1) <= 1e-4)
                        || (cz > 0 && patch.wSnow(idx - FrozenMacroPatch.CORE_SIDE) <= 1e-4)
                        || (cz + 1 < 32 && patch.wSnow(idx + FrozenMacroPatch.CORE_SIDE) <= 1e-4);
                yield hasBareNeighbor ? String.format(Locale.ROOT, "雪线交界 SWE=%.3fm", swe) : null;
            }
            case "lithology_contact" -> {
                if (totalCover >= 1.20) yield null;
                ScientificRockType r0 = engine.lithologyField().sampleColumn(wx, wz, patch.zBedrock(idx)).rock();
                ScientificRockType rEast = engine.lithologyField().sampleColumn(wx + 4, wz, patch.zBedrock(idx)).rock();
                ScientificRockType rSouth = engine.lithologyField().sampleColumn(wx, wz + 4, patch.zBedrock(idx)).rock();
                if (rEast != r0) {
                    yield S2CommandDiagnostics.rockDisplayNameZh(r0) + " ↔ " + S2CommandDiagnostics.rockDisplayNameZh(rEast);
                }
                if (rSouth != r0) {
                    yield S2CommandDiagnostics.rockDisplayNameZh(r0) + " ↔ " + S2CommandDiagnostics.rockDisplayNameZh(rSouth);
                }
                yield null;
            }
            case "bare_bedrock" -> (totalCover < 0.15 && swe <= 1e-4)
                    ? "纯裸露基岩面" : null;
            default -> null;
        };
    }

    private static boolean confirm1mCriterion(ColumnHorizons cols, String searchKey, ScientificRockType targetRock) {
        if (targetRock != null) {
            return cols.bedrockRock() == targetRock;
        }
        return switch (searchKey) {
            case "retreat_till" -> cols.tillTop() > cols.talusTop() && cols.top() == cols.tillTop();
            case "retreat_bedrock" -> cols.top() == cols.bedrockTop();
            case "rockfall_scar" -> cols.top() - cols.bedrockTop() <= 1;
            case "talus_apron" -> cols.talusTop() > cols.regolithTop();
            case "alluvial_gravel" -> cols.gravelTop() > cols.tillTop();
            case "alluvial_silt" -> cols.siltTop() > cols.gravelTop();
            case "regolith_mantle" -> cols.regolithTop() > cols.bedrockTop();
            case "wind_scoured_crest" -> cols.snowBlocks() == 0;
            case "snowpack", "lee_snow_patch" -> cols.snowBlocks() > 0 || cols.snowLayers() >= 2;
            case "bare_bedrock" -> cols.top() == cols.bedrockTop();
            default -> true;
        };
    }

    private static int[] pickSafeDryLanding(
            S2MacroPatchEngine engine,
            int centerX,
            int centerZ,
            int fallbackY,
            Bounds bounds) {
        for (int r = 0; r <= 12; r += 2) {
            for (int dz = -r; dz <= r; dz += 2) {
                for (int dx = -r; dx <= r; dx += 2) {
                    if (r > 0 && Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
                    int wx = centerX + dx;
                    int wz = centerZ + dz;
                    if (!bounds.contains(wx, wz)) continue;
                    ColumnHorizons col = engine.projectColumn(wx, wz);
                    if (col.waterTop() > col.siltTop()) continue; // Avoid water pools
                    int surfY = col.fluidOrGroundTop() + col.snowBlocks();
                    if (surfY < TallWorldSpec.NATURAL_MIN_Y + 1 || surfY > TallWorldSpec.NATURAL_MAX_Y - 3) continue;
                    int standY = surfY + 1 + (col.snowLayers() >= 5 ? 1 : 0);
                    return new int[]{wx, standY, wz};
                }
            }
        }
        return new int[]{centerX, Math.clamp(fallbackY + 1, TallWorldSpec.NATURAL_MIN_Y + 1, TallWorldSpec.NATURAL_MAX_Y - 3), centerZ};
    }

    private static long mixSignature(int px, int pz, int x, int z) {
        long h = 0x9E3779B97F4A7C15L;
        h = (h ^ px) * 0xBF58476D1CE4E5B9L;
        h = (h ^ pz) * 0x94D049BB133111EBL;
        h = (h ^ x) * 0xBF58476D1CE4E5B9L;
        h = (h ^ z) * 0x94D049BB133111EBL;
        return h ^ (h >>> 31);
    }
}
