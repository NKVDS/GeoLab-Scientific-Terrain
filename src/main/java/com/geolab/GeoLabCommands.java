package com.geolab;

import com.geolab.worldgen.AlpineRegionPlanner;
import com.geolab.worldgen.HornPeakDensityFunction;
import com.geolab.worldgen.ScientificGenerationBridge;
import com.geolab.worldgen.ScientificGenerationOptions;
import com.geolab.worldgen.catalog.NaturalCommandCatalog;
import com.geolab.worldgen.geology.ScientificRockType;
import com.geolab.worldgen.natural.NaturalExtensionRegistry;
import com.geolab.worldgen.performance.PlanningCancellation;
import com.geolab.worldgen.v3.NearestLandformSearch;
import com.geolab.worldgen.v5.S2SeededAlpineChunkGenerator;
import com.geolab.worldgen.v5.S2WorldAccess;
import com.geolab.worldgen.v5.S2WorldLifecycle;
import com.geolab.worldgen.v5.S2WorldNbt;
import com.geolab.worldgen.v5.V5S1BlockMapper;
import com.geolab.worldgen.v5.V5S1ChunkGenerator;
import com.geolab.worldgen.v5.V5S1DebrisCorridor;
import com.geolab.worldgen.v5.V5S1DebrisFeatureWitness;
import com.geolab.worldgen.v5.V5S1LiveObservation;
import com.geolab.worldgen.v5.V5S1ObservationSearch;
import com.geolab.worldgen.v5.V5S1WorldLifecycle;
import com.geolab.worldgen.v5.climate.PlanetaryCoordinateSystem;
import com.geolab.worldgen.v5.dag.S2CommandDiagnostics;
import com.geolab.worldgen.v5.dag.S2MacroPatchEngine;
import com.geolab.worldgen.v5.dag.S2ObservationSearch;
import com.geolab.worldgen.v6.carrier.V6ChunkGenerator;
import com.geolab.worldgen.v6.carrier.V6CommandDiagnostics;
import com.geolab.worldgen.v6.carrier.V6ObservationSearch;
import com.geolab.worldgen.v6.carrier.V6ScenicSpawn;
import com.geolab.worldgen.v6.carrier.V6WorldLifecycle;
import com.geolab.worldgen.v6.core.V6PipelineEngine;
import com.geolab.worldgen.v6.core.V6WorldAccess;
import com.geolab.worldgen.v6.core.V6WorldIdentity;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.coordinates.ColumnPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ColumnPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;

/**
 * Unified GeoLab scientific exploration, provenance inspection, and bounded teleport command router.
 * Supports V5 Wave-1 {@code s2-layered-field-dag-v16}, historical S2 {@code v1..v15}, V5 S1, and V3/V4.
 */
public final class GeoLabCommands {
    private static final Map<String, String> TARGETS = targetLabels();
    private static volatile Function<ScientificGenerationBridge, NaturalCommandCatalog.Directory> naturalDirectory = bridge -> {
        throw new IllegalStateException("No independently observed natural detector directory is bound");
    };
    private static final ExecutorService SEARCH = Executors.newFixedThreadPool(2, task -> {
        Thread t = new Thread(task, "GeoLab-landform-search");
        t.setDaemon(true);
        return t;
    });
    private static final ExecutorService EXPLAIN_POOL = new ThreadPoolExecutor(
            1, 2, 30L, TimeUnit.SECONDS, new ArrayBlockingQueue<>(16), task -> {
        Thread t = new Thread(task, "GeoLab-cell-explain");
        t.setDaemon(true);
        return t;
    });

    private record Pending(MinecraftServer server, ServerPlayer player, AtomicBoolean cancelled) {}
    private static final Map<UUID, Pending> PENDING = new ConcurrentHashMap<>();
    private static final Map<UUID, Pending> EXPLAIN_PENDING = new ConcurrentHashMap<>();

    private record Landing(double x, double y, double z) {}
    public record TeleportResult(boolean moved, String message, double x, double y, double z) {}

    private record S2Context(
            S2SeededAlpineChunkGenerator generator,
            S2WorldNbt.Identity identity,
            Optional<S2MacroPatchEngine> engine
    ) {}

    private record V6Context(
            V6ChunkGenerator generator,
            V6WorldIdentity identity,
            V6PipelineEngine engine
    ) {}

    private GeoLabCommands() {}

    /** Bind only a world/profile-specific observation directory; registration is not morphology evidence. */
    public static void bindNaturalDirectory(Function<ScientificGenerationBridge, NaturalCommandCatalog.Directory> provider) {
        naturalDirectory = java.util.Objects.requireNonNull(provider);
    }

    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("geolab")
                .executes(GeoLabCommands::executeOverview)
                .then(Commands.literal("status").executes(GeoLabCommands::executeStatus))
                .then(Commands.literal("explain")
                        .executes(c -> executeExplain(c, null))
                        .then(Commands.argument("pos", ColumnPosArgument.columnPos())
                                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                                .executes(c -> executeExplain(c, ColumnPosArgument.getColumnPos(c, "pos")))))
                .then(Commands.literal("climate")
                        .executes(c -> executeClimate(c, null, null))
                        .then(Commands.argument("pos", ColumnPosArgument.columnPos())
                                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                                .executes(c -> executeClimate(c, ColumnPosArgument.getColumnPos(c, "pos"), null))
                                .then(Commands.argument("y", IntegerArgumentType.integer(-2048, 6143))
                                        .executes(c -> executeClimate(c, ColumnPosArgument.getColumnPos(c, "pos"),
                                                IntegerArgumentType.getInteger(c, "y"))))))
                .then(Commands.literal("fields")
                        .executes(c -> executeFields(c, null))
                        .then(Commands.argument("id", StringArgumentType.word())
                                .suggests((c, b) -> {
                                    if (tryV6Context(c.getSource()).isPresent()) {
                                        return SharedSuggestionProvider.suggest(V6CommandDiagnostics.registeredFieldIds(), b);
                                    }
                                    var s2Opt = tryS2Context(c.getSource());
                                    if (s2Opt.isPresent() && s2Opt.get().engine().isPresent()) {
                                        return SharedSuggestionProvider.suggest(
                                                S2CommandDiagnostics.registeredFieldAndOperatorIds(s2Opt.get().engine().get()), b);
                                    }
                                    return SharedSuggestionProvider.suggest(List.<String>of(), b);
                                })
                                .executes(c -> executeFields(c, StringArgumentType.getString(c, "id")))))
                .then(Commands.literal("perf")
                        .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .executes(c -> executePerf(c, false))
                        .then(Commands.literal("operators").executes(c -> executePerf(c, true))))
                .then(Commands.literal("list").executes(GeoLabCommands::executeList))
                .then(Commands.literal("cancel").executes(GeoLabCommands::executeCancel))
                .then(Commands.literal("surface")
                        .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .executes(c -> executeSurface(c, null))
                        .then(Commands.argument("pos", ColumnPosArgument.columnPos())
                                .executes(c -> executeSurface(c, ColumnPosArgument.getColumnPos(c, "pos")))))
                .then(Commands.literal("skyline")
                        .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .executes(c -> beginV6Skyline(c, false))
                        .then(Commands.literal("go").executes(c -> beginV6Skyline(c, true))))
                .then(branch("locate", false))
                .then(branch("tp", true))
                .then(Commands.literal("observe")
                        .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .then(Commands.literal("corridor")
                                .executes(c -> beginCorridor(c, 512, 0, 0))
                                .then(Commands.argument("radius", IntegerArgumentType.integer(1, 32768))
                                        .executes(c -> beginCorridor(c, IntegerArgumentType.getInteger(c, "radius"), 0, 0))))
                        .then(Commands.literal("corridor_go")
                                .then(Commands.argument("route", IntegerArgumentType.integer(1, 256))
                                        .then(Commands.argument("station", IntegerArgumentType.integer(1, 256))
                                                .executes(c -> beginCorridor(c, 512,
                                                        IntegerArgumentType.getInteger(c, "route"),
                                                        IntegerArgumentType.getInteger(c, "station")))
                                                .then(Commands.argument("radius", IntegerArgumentType.integer(1, 32768))
                                                        .executes(c -> beginCorridor(c, IntegerArgumentType.getInteger(c, "radius"),
                                                                IntegerArgumentType.getInteger(c, "route"),
                                                                IntegerArgumentType.getInteger(c, "station")))))))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> branch(String name, boolean teleport) {
        // Brigadier builders are mutable: never reuse one subtree between locate and tp.
        return Commands.literal(name)
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("rock")
                        .then(Commands.argument("rock_type", StringArgumentType.word())
                                .suggests((c, b) -> {
                                    if (tryV6Context(c.getSource()).isPresent()) {
                                        return SharedSuggestionProvider.suggest(V6ObservationSearch.ROCK_TYPES_BY_KEY.keySet(), b);
                                    }
                                    var s2Opt = tryS2Context(c.getSource());
                                    if (s2Opt.isPresent() && s2Opt.get().engine().isPresent()) {
                                        return SharedSuggestionProvider.suggest(S2ObservationSearch.ROCK_TYPES_BY_KEY.keySet(), b);
                                    }
                                    return SharedSuggestionProvider.suggest(List.<String>of(), b);
                                })
                                .executes(c -> beginRockSearch(c, S2ObservationSearch.DEFAULT_RADIUS, teleport))
                                .then(Commands.argument("radius", IntegerArgumentType.integer(1, S2ObservationSearch.MAX_RADIUS))
                                        .executes(c -> beginRockSearch(c, IntegerArgumentType.getInteger(c, "radius"), teleport)))))
                .then(Commands.argument("target", StringArgumentType.word())
                        .suggests((c, b) -> {
                            try {
                                ServerLevel level = c.getSource().getLevel();
                                ChunkGenerator gen = level.getChunkSource().getGenerator();
                                if (gen instanceof V6ChunkGenerator) {
                                    return SharedSuggestionProvider.suggest(V6ObservationSearch.SITUATION_LABELS.keySet(), b);
                                }
                                if (gen instanceof S2SeededAlpineChunkGenerator s2Gen) {
                                    return s2Gen.macroPatchEngine().isPresent()
                                            ? SharedSuggestionProvider.suggest(S2ObservationSearch.landformLabels(s2Gen.modelVersion()).keySet(), b)
                                            : SharedSuggestionProvider.suggest(List.<String>of(), b);
                                }
                                if (gen instanceof V5S1ChunkGenerator) {
                                    return SharedSuggestionProvider.suggest(V5S1ObservationSearch.LABELS.keySet(), b);
                                }
                                return SharedSuggestionProvider.suggest(targetLabels(c.getSource(), density(level)).keySet(), b);
                            } catch (IllegalArgumentException | IllegalStateException unavailable) {
                                return SharedSuggestionProvider.suggest(List.<String>of(), b);
                            }
                        })
                        .executes(c -> begin(c, 0, teleport))
                        .then(Commands.argument("radius", IntegerArgumentType.integer(1, 32768))
                                .executes(c -> begin(c, IntegerArgumentType.getInteger(c, "radius"), teleport))));
    }

    // --- Top-Level Overview & New S2 Wave-1 Read-Only / Diagnostic Handlers ---

    private static int executeOverview(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        ServerLevel level = source.getLevel();
        ChunkGenerator gen = level.getChunkSource().getGenerator();
        boolean isOp = Commands.hasPermission(Commands.LEVEL_GAMEMASTERS).test(source);

        List<String> lines = new ArrayList<>();
        if (gen instanceof V6ChunkGenerator v6Gen) {
            String sys = v6Gen.boundIdentity().map(V6WorldIdentity::designatedSystemId).orElse("geolab:glaciated_alpine");
            lines.add("【GeoLab V6 科学唯物主义指令导航】双批次门禁管线 (PG → PC → MG → MC) · 系统=" + sys);
            lines.add("· /geolab status — V6 世界身份、行星气候骨架与 8192 包络体检");
            lines.add("· /geolab climate — 脚下三圈环流纬带、局地雪线 ELA 与温度梯度");
            lines.add("· /geolab planet — 切换顶部行星地理定位仪 HUD（客户端）");
            lines.add("· /geolab explain — 剖析预批次地球物理场、主批次情况判断树与物源守恒层序");
            lines.add("· /geolab fields [id] — 查看 FoundationFieldBus 开放物理场总线通道读数");
            lines.add("· /geolab list — 查看 24 种具体高山情况与 16 种自有地质基岩目录");
            if (isOp) {
                lines.add("· /geolab locate|tp <具体情况> [半径] 及 locate|tp rock <岩石名> [半径]");
                lines.add("· /geolab perf — 双批次无锁单飞缓存命中与内存驻留诊断");
                lines.add("· /geolab skyline [go] — 查找近距离山峰观景机位；go 仅允许创造或旁观模式");
            }
        } else if (gen instanceof S2SeededAlpineChunkGenerator s2Gen) {
            boolean hasMacroPatch = s2Gen.macroPatchEngine().isPresent();
            lines.add("【GeoLab 科学地理指令导航】当前模型=" + s2Gen.modelVersion()
                    + (hasMacroPatch ? " (V5 Wave-1 宏分片 DAG)" : " (历史兼容模式)"));
            lines.add("· /geolab status — 世界身份、气候骨架与 8192 包络体检");
            lines.add("· /geolab climate — 脚下 L7 行星纬度、环流风场与冷暖温度");
            lines.add("· /geolab planet — 切换顶部行星地理定位仪 HUD（客户端）");
            if (hasMacroPatch) {
                lines.add("· /geolab explain — 剖析脚下列地质岩性、三源剥蚀与地层层序");
                lines.add("· /geolab fields [id] — 查看开放物理场 FieldKey 与 DAG 算子光环");
                lines.add("· /geolab list — 查看当前模型支持搜寻的地貌与基岩");
            }
            if (isOp && hasMacroPatch) {
                lines.add("· /geolab locate|tp <地貌> [半径] 及 locate|tp rock <岩石名> [半径]");
                lines.add("· /geolab perf [operators] — MacroPatch 缓存命中与并发诊断");
            }
        } else if (gen instanceof V5S1ChunkGenerator) {
            lines.add("【GeoLab V5 S1 指令导航】/geolab status | list | locate | tp | observe | cancel");
        } else if (density(level) != null) {
            lines.add("【GeoLab V3/V4 指令导航】/geolab status | list | locate | tp | cancel");
        } else {
            source.sendFailure(Component.literal("当前维度未使用 GeoLab 科学地形生成器。"));
            return 0;
        }
        source.sendSuccess(() -> Component.literal(String.join("\n", lines)), false);
        return 1;
    }

    private static int executeStatus(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        ServerLevel level = source.getLevel();
        ChunkGenerator gen = level.getChunkSource().getGenerator();
        if (gen instanceof V6ChunkGenerator v6Gen) {
            boolean matched = V6WorldLifecycle.matches(source.getServer().getWorldData(), v6Gen);
            V6WorldIdentity id = resolveV6Identity(source, v6Gen);
            List<String> lines = V6CommandDiagnostics.buildStatusLines(id, matched);
            MutableComponent msg = Component.literal(String.join("\n", lines));
            if (source.getEntity() instanceof ServerPlayer) {
                msg.append(Component.literal("\n")).append(planetButton());
            }
            source.sendSuccess(() -> msg, false);
            return matched ? 1 : 0;
        }
        if (gen instanceof S2SeededAlpineChunkGenerator s2Gen) {
            boolean matched = S2WorldLifecycle.matches(source.getServer().getWorldData(), s2Gen);
            S2WorldNbt.Identity id = resolveIdentity(source, s2Gen);
            List<String> lines = S2CommandDiagnostics.buildStatusLines(
                    id, s2Gen.modelVersion(), matched, s2Gen.macroPatchEngine().isPresent());
            MutableComponent msg = Component.literal(String.join("\n", lines));
            if (source.getEntity() instanceof ServerPlayer) {
                msg.append(Component.literal("\n")).append(planetButton());
            }
            source.sendSuccess(() -> msg, false);
            return matched ? 1 : 0;
        }
        if (gen instanceof V5S1ChunkGenerator v5Gen) {
            boolean matched = V5S1WorldLifecycle.matches(source.getServer().getWorldData(), v5Gen);
            source.sendSuccess(() -> Component.literal(
                    "【GeoLab V5 S1 状态】模型=" + v5Gen.requireScene().history().context().parentId()
                            + " | 种子=" + v5Gen.requireScene().request().seed()
                            + " | Lifecycle=" + (matched ? "已锁定 ✓" : "不匹配 ⚠")), false);
            return matched ? 1 : 0;
        }
        HornPeakDensityFunction density = density(level);
        if (density != null) {
            source.sendSuccess(() -> Component.literal(
                    "【GeoLab V3/V4 状态】profile=" + density.profile() + " | rev=" + density.generationRevision()), false);
            return 1;
        }
        source.sendFailure(Component.literal("当前维度未使用 GeoLab 科学地形生成器。"));
        return 0;
    }

    private static int executeExplain(CommandContext<CommandSourceStack> context, ColumnPos explicitPos)
            throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        if (source.getLevel().getChunkSource().getGenerator() instanceof V6ChunkGenerator) {
            return executeV6Explain(source, explicitPos);
        }
        Optional<S2Context> ctxOpt = requireS2MacroEngine(source, "explain");
        if (ctxOpt.isEmpty()) return 0;

        S2Context ctx = ctxOpt.get();
        S2MacroPatchEngine engine = ctx.engine().orElseThrow();
        int wx = explicitPos != null ? explicitPos.x() : (int) Math.floor(source.getPosition().x);
        int wz = explicitPos != null ? explicitPos.z() : (int) Math.floor(source.getPosition().z);

        ServerLevel level = source.getLevel();
        if (!level.getWorldBorder().isWithinBounds(new BlockPos(wx, 0, wz))) {
            source.sendFailure(Component.literal("目标坐标 (" + wx + ", " + wz + ") 超出当前世界边界。"));
            return 0;
        }

        int px = S2MacroPatchEngine.patchCoordFromBlock(wx);
        int pz = S2MacroPatchEngine.patchCoordFromBlock(wz);
        // Even a hot local column may need neighbouring counterfactual profiles in v19.
        if (engine.horns().isEmpty() && engine.cachedMacroPatch(px, pz).isPresent()) {
            S2CommandDiagnostics.ExplainReport report = S2CommandDiagnostics.buildExplainReport(engine, wx, wz, true);
            sendExplainMessage(source, report);
            return 1;
        }

        // Cold MacroPatch miss: run off server main thread via dedicated EXPLAIN_POOL
        ServerPlayer player = source.getPlayerOrException();
        MinecraftServer server = source.getServer();
        Pending pending = new Pending(server, player, new AtomicBoolean());
        if (EXPLAIN_PENDING.size() >= 16 || EXPLAIN_PENDING.putIfAbsent(player.getUUID(), pending) != null) {
            source.sendFailure(Component.literal("已有剖面解析正在后台求解，请稍候或使用 /geolab cancel。"));
            return 0;
        }
        source.sendSuccess(() -> Component.literal(String.format(Locale.ROOT,
                "正在后台核对 (%d, %d) 地形与成因（分片 %d, %d）……",
                wx, wz, px, pz)), false);
        try {
            EXPLAIN_POOL.execute(() -> {
                try {
                    if (pending.cancelled.get()) return;
                    S2CommandDiagnostics.ExplainReport report = S2CommandDiagnostics.buildExplainReport(engine, wx, wz, false);
                    server.execute(() -> {
                        try {
                            if (pending.cancelled.get()
                                    || server.getPlayerList().getPlayer(player.getUUID()) != player
                                    || player.level() != level) {
                                return;
                            }
                            if (level.getChunkSource().getGenerator() != ctx.generator()
                                    || !S2WorldLifecycle.matches(server.getWorldData(), ctx.generator())) {
                                return;
                            }
                            if (explicitPos != null && !Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)
                                    .test(player.createCommandSourceStack())) {
                                source.sendFailure(Component.literal("权限已变化，取消远程剖面解析。"));
                                return;
                            }
                            sendExplainMessage(source, report);
                        } finally {
                            EXPLAIN_PENDING.remove(player.getUUID(), pending);
                        }
                    });
                } catch (Throwable err) {
                    GeoLab.LOGGER.error("S2 explain async failed at {},{}", wx, wz, err);
                    server.execute(() -> {
                        EXPLAIN_PENDING.remove(player.getUUID(), pending);
                        if (!pending.cancelled.get()) {
                            source.sendFailure(Component.literal("剖面成因解析失败，详情见服务端日志。"));
                        }
                    });
                }
            });
        } catch (RuntimeException full) {
            EXPLAIN_PENDING.remove(player.getUUID(), pending);
            source.sendFailure(Component.literal("后台剖面解析队列已满，请稍后再试。"));
            return 0;
        }
        return 1;
    }

    private static void sendExplainMessage(CommandSourceStack source, S2CommandDiagnostics.ExplainReport report) {
        var expl = report.explanation();
        MutableComponent msg = Component.literal(String.join("\n", report.lines()));
        msg.append(Component.literal("\n快捷操作: "))
                .append(suggestTpButton(expl.worldX(), report.safeSuggestedY(), expl.worldZ()));
        if (source.getEntity() instanceof ServerPlayer) {
            msg.append(Component.literal(" ")).append(planetButton());
        }
        source.sendSuccess(() -> msg, false);
    }

    private static int executeClimate(CommandContext<CommandSourceStack> context, ColumnPos explicitPos, Integer explicitY) {
        CommandSourceStack source = context.getSource();
        ServerLevel level = source.getLevel();
        if (level.getChunkSource().getGenerator() instanceof V6ChunkGenerator) {
            Optional<V6Context> v6Opt = requireV6Context(source);
            if (v6Opt.isEmpty()) return 0;
            int wx = explicitPos != null ? explicitPos.x() : (int) Math.floor(source.getPosition().x);
            int wz = explicitPos != null ? explicitPos.z() : (int) Math.floor(source.getPosition().z);
            int blockY = explicitY != null ? explicitY
                    : (explicitPos != null ? V6WorldIdentity.toWorldY(1500) : (int) Math.floor(source.getPosition().y));
            List<String> lines = V6CommandDiagnostics.buildClimateReport(v6Opt.get().engine(), wx, wz, blockY);
            MutableComponent msg = Component.literal(String.join("\n", lines));
            if (source.getEntity() instanceof ServerPlayer) {
                msg.append(Component.literal("\n")).append(planetButton());
            }
            source.sendSuccess(() -> msg, false);
            return 1;
        }
        if (!(level.getChunkSource().getGenerator() instanceof S2SeededAlpineChunkGenerator s2Gen)) {
            source.sendFailure(Component.literal("当前维度不是 GeoLab S2 行星气候世界。"));
            return 0;
        }
        if (!S2WorldLifecycle.matches(source.getServer().getWorldData(), s2Gen)) {
            source.sendFailure(Component.literal("S2 世界身份与存档不匹配，拒绝读取气候场。"));
            return 0;
        }
        S2WorldNbt.Identity id = resolveIdentity(source, s2Gen);
        double wx = explicitPos != null ? explicitPos.x() + 0.5 : source.getPosition().x;
        double wz = explicitPos != null ? explicitPos.z() + 0.5 : source.getPosition().z;
        int blockY = explicitY != null ? explicitY
                : (explicitPos != null ? PlanetaryCoordinateSystem.toBlockY(1500) : (int) Math.floor(source.getPosition().y));

        List<String> lines = S2CommandDiagnostics.buildClimateReport(id, wx, wz, blockY);
        MutableComponent msg = Component.literal(String.join("\n", lines));
        if (source.getEntity() instanceof ServerPlayer) {
            msg.append(Component.literal("\n")).append(planetButton());
        }
        source.sendSuccess(() -> msg, false);
        return 1;
    }

    private static int executeFields(CommandContext<CommandSourceStack> context, String filterId) {
        CommandSourceStack source = context.getSource();
        if (source.getLevel().getChunkSource().getGenerator() instanceof V6ChunkGenerator) {
            Optional<V6Context> v6Opt = requireV6Context(source);
            if (v6Opt.isEmpty()) return 0;
            int wx = (int) Math.floor(source.getPosition().x);
            int wz = (int) Math.floor(source.getPosition().z);
            List<String> lines = V6CommandDiagnostics.buildFieldsReport(v6Opt.get().engine(), wx, wz, filterId);
            source.sendSuccess(() -> Component.literal(String.join("\n", lines)), false);
            return 1;
        }
        Optional<S2Context> ctxOpt = requireS2MacroEngine(source, "fields");
        if (ctxOpt.isEmpty()) return 0;
        S2MacroPatchEngine engine = ctxOpt.get().engine().orElseThrow();
        List<String> lines = S2CommandDiagnostics.buildFieldsReport(engine, filterId);
        source.sendSuccess(() -> Component.literal(String.join("\n", lines)), false);
        return 1;
    }

    private static int executePerf(CommandContext<CommandSourceStack> context, boolean detailedOperators) {
        CommandSourceStack source = context.getSource();
        if (source.getLevel().getChunkSource().getGenerator() instanceof V6ChunkGenerator) {
            Optional<V6Context> v6Opt = requireV6Context(source);
            if (v6Opt.isEmpty()) return 0;
            List<String> lines = V6CommandDiagnostics.buildPerfReport(v6Opt.get().engine(), PENDING.size(), 8);
            source.sendSuccess(() -> Component.literal(String.join("\n", lines)), false);
            return 1;
        }
        Optional<S2Context> ctxOpt = requireS2MacroEngine(source, "perf");
        if (ctxOpt.isEmpty()) return 0;
        S2MacroPatchEngine engine = ctxOpt.get().engine().orElseThrow();
        List<String> lines = S2CommandDiagnostics.buildPerfReport(engine, PENDING.size(), 8, detailedOperators);
        source.sendSuccess(() -> Component.literal(String.join("\n", lines)), false);
        return 1;
    }

    private static int executeList(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        try {
            ServerLevel level = source.getLevel();
            ChunkGenerator gen = level.getChunkSource().getGenerator();
            if (gen instanceof V6ChunkGenerator) {
                var labels = V6ObservationSearch.SITUATION_LABELS;
                StringBuilder sb = new StringBuilder("【GeoLab V6 冰川高山系统具体情况观测目录】共 ")
                        .append(labels.size()).append(" 项：\n");
                labels.forEach((k, v) -> sb.append("  ").append(k).append(" — ").append(v).append('\n'));
                sb.append("【16 种自有地质基岩专项搜索】/geolab locate|tp rock <rock_type> [半径]：\n  ")
                        .append(String.join(", ", V6ObservationSearch.ROCK_TYPES_BY_KEY.keySet()));
                source.sendSuccess(() -> Component.literal(sb.toString()), false);
                return labels.size();
            }
            if (gen instanceof S2SeededAlpineChunkGenerator s2Gen) {
                if (s2Gen.macroPatchEngine().isPresent()) {
                    var labels = S2ObservationSearch.landformLabels(s2Gen.modelVersion());
                    StringBuilder sb = new StringBuilder("【S2 宏分片地貌观测目录】共 ")
                            .append(labels.size()).append(" 类：\n");
                    labels.forEach((k, v) ->
                            sb.append("  ").append(k).append(" — ").append(v).append('\n'));
                    sb.append("【16 种自有基岩专项搜索】/geolab locate|tp rock <rock_type> [半径]：\n  ")
                            .append(String.join(", ", S2ObservationSearch.ROCK_TYPES_BY_KEY.keySet()));
                    source.sendSuccess(() -> Component.literal(sb.toString()), false);
                    return labels.size();
                }
                source.sendSuccess(() -> Component.literal(
                        "当前 S2 存档运行在历史模型 " + s2Gen.modelVersion() + "（未采用宏分片 DAG）；支持 /geolab status 与 /geolab climate。"), false);
                return 1;
            }
            if (gen instanceof V5S1ChunkGenerator) {
                var labels = V5S1ObservationSearch.LABELS;
                source.sendSuccess(() -> Component.literal("V5 S1 冻结投影观测点候选：\n"
                        + labels.entrySet().stream().map(e -> e.getKey() + " - " + e.getValue())
                        .reduce((a, b) -> a + "\n" + b).orElse("")
                        + "\n整条物源观察路线：/geolab observe corridor [radius]"), false);
                return labels.size();
            }
            HornPeakDensityFunction density = density(level);
            Map<String, String> labels = targetLabels(source, density);
            String heading = isNatural(density)
                    ? Component.translatable("geolab.command.natural_directory").getString() : "GeoLab地貌：";
            source.sendSuccess(() -> Component.literal(heading + "\n" + labels.entrySet().stream()
                    .map(e -> e.getKey() + " — " + e.getValue()).reduce((a, b) -> a + "\n" + b).orElse("")), false);
            return labels.size();
        } catch (IllegalArgumentException | IllegalStateException unavailable) {
            source.sendFailure(Component.translatable("geolab.command.natural_unavailable"));
            return 0;
        }
    }

    private static int executeCancel(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        Pending p = PENDING.get(player.getUUID());
        Pending ep = EXPLAIN_PENDING.get(player.getUUID());
        boolean cancelledAny = false;
        if (p != null) {
            p.cancelled.set(true);
            cancelledAny = true;
        }
        if (ep != null) {
            ep.cancelled.set(true);
            cancelledAny = true;
        }
        boolean finalCancelled = cancelledAny;
        context.getSource().sendSuccess(() -> Component.literal(
                finalCancelled ? "已取消你的后台地貌/剖面检索任务。" : "当前没有进行中的检索任务。"), false);
        return finalCancelled ? 1 : 0;
    }

    // --- S2 V16 Landform & Rock Async Search Handlers ---

    private static int beginRockSearch(CommandContext<CommandSourceStack> context, int radius, boolean teleport)
            throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        if (source.getLevel().getChunkSource().getGenerator() instanceof V6ChunkGenerator) {
            Optional<V6Context> v6Opt = requireV6Context(source);
            if (v6Opt.isEmpty()) return 0;
            String rawRock = StringArgumentType.getString(context, "rock_type");
            Optional<ScientificRockType> rockOpt = V6ObservationSearch.parseRockType(rawRock);
            if (rockOpt.isEmpty()) {
                source.sendFailure(Component.literal("未知的 GeoLab 基岩类型: '" + rawRock + "'。可用 /geolab list 查看 16 种基岩。"));
                return 0;
            }
            int searchRadius = Math.min(Math.max(1, radius), V6ObservationSearch.MAX_RADIUS);
            return startV6Search(source, v6Opt.get(), rockOpt.get().path(), rockOpt.get(), searchRadius, teleport);
        }
        Optional<S2Context> ctxOpt = requireS2MacroEngine(source, teleport ? "tp rock" : "locate rock");
        if (ctxOpt.isEmpty()) return 0;

        String rawRock = StringArgumentType.getString(context, "rock_type");
        Optional<ScientificRockType> rockOpt = S2ObservationSearch.parseRockType(rawRock);
        if (rockOpt.isEmpty()) {
            source.sendFailure(Component.literal("未知的 GeoLab 基岩类型: '" + rawRock + "'。可用 /geolab list 查看 16 种基岩。"));
            return 0;
        }
        return startS2Search(source, ctxOpt.get(), rockOpt.get().path(), rockOpt.get(), radius, teleport);
    }

    private static int beginS2Landform(CommandContext<CommandSourceStack> context, String targetRaw, int radius, boolean teleport)
            throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        Optional<S2Context> ctxOpt = requireS2MacroEngine(source, teleport ? "tp" : "locate");
        if (ctxOpt.isEmpty()) return 0;

        String normKey = targetRaw.startsWith("geolab:") ? targetRaw.substring(7) : targetRaw;
        if (!S2ObservationSearch.landformLabels(ctxOpt.get().generator().modelVersion()).containsKey(normKey)) {
            source.sendFailure(Component.literal("未知的 S2 宏分片地貌目标 '" + targetRaw + "'，请先运行 /geolab list 查看目录。"));
            return 0;
        }
        int searchRadius = radius == 0 ? S2ObservationSearch.DEFAULT_RADIUS : Math.min(radius, S2ObservationSearch.MAX_RADIUS);
        return startS2Search(source, ctxOpt.get(), normKey, null, searchRadius, teleport);
    }

    private static int startS2Search(
            CommandSourceStack source,
            S2Context ctx,
            String key,
            ScientificRockType targetRock,
            int searchRadius,
            boolean teleport) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        ServerLevel level = source.getLevel();
        MinecraftServer server = source.getServer();
        S2MacroPatchEngine engine = ctx.engine().orElseThrow();

        var border = level.getWorldBorder();
        S2ObservationSearch.Bounds bounds = new S2ObservationSearch.Bounds(
                (int) Math.ceil(border.getMinX()),
                (int) Math.ceil(border.getMinZ()),
                (int) Math.floor(border.getMaxX() - 1),
                (int) Math.floor(border.getMaxZ() - 1));

        double originX = source.getPosition().x;
        double originZ = source.getPosition().z;

        Pending pending = new Pending(server, player, new AtomicBoolean());
        if (PENDING.size() >= 8 || PENDING.putIfAbsent(player.getUUID(), pending) != null) {
            source.sendFailure(Component.literal("已有搜索尚未结束，或服务器搜索队列已满。可用 /geolab cancel。"));
            return 0;
        }

        String displayLabel = targetRock != null
                ? S2CommandDiagnostics.rockDisplayNameZh(targetRock) + " (" + targetRock.blockId() + ")"
                : S2ObservationSearch.LANDFORM_LABELS.get(key);
        source.sendSuccess(() -> Component.literal("正在后台沿 MacroPatch 搜索最近的 "
                + displayLabel + "（半径 " + searchRadius + "m，不卡主线程）……"), false);

        SEARCH.execute(() -> {
            try {
                S2ObservationSearch.SearchOutcome outcome = targetRock != null
                        ? S2ObservationSearch.searchRock(engine, targetRock, originX, originZ, searchRadius, bounds, pending.cancelled::get)
                        : S2ObservationSearch.searchLandform(engine, key, originX, originZ, searchRadius, bounds, pending.cancelled::get);

                server.execute(() -> {
                    try {
                        if (pending.cancelled.get()
                                || PENDING.get(player.getUUID()) != pending
                                || server.getPlayerList().getPlayer(player.getUUID()) != player
                                || player.level() != level) {
                            return;
                        }
                        if (!Commands.hasPermission(Commands.LEVEL_GAMEMASTERS).test(player.createCommandSourceStack())) {
                            source.sendFailure(Component.literal("搜索期间权限已撤销，已放弃" + (teleport ? "传送" : "返回结果") + "。"));
                            return;
                        }
                        if (level.getChunkSource().getGenerator() != ctx.generator()
                                || !S2WorldLifecycle.matches(server.getWorldData(), ctx.generator())
                                || ctx.generator().macroPatchEngine().orElse(null) != engine) {
                            source.sendFailure(Component.literal("世界生成器或身份状态已变化，已中止操作。"));
                            return;
                        }
                        finishS2Search(source, player, level, engine, outcome, searchRadius, teleport);
                    } finally {
                        PENDING.remove(player.getUUID(), pending);
                    }
                });
            } catch (PlanningCancellation.Cancelled stopped) {
                server.execute(() -> PENDING.remove(player.getUUID(), pending));
            } catch (Throwable err) {
                GeoLab.LOGGER.error("S2 observation search failed key={} at={},{}", key, originX, originZ, err);
                server.execute(() -> {
                    PENDING.remove(player.getUUID(), pending);
                    if (!pending.cancelled.get() && server.getPlayerList().getPlayer(player.getUUID()) == player) {
                        source.sendFailure(Component.literal("S2 地貌检索失败，请查看服务端日志。"));
                    }
                });
            }
        });
        return 1;
    }

    private static void finishS2Search(
            CommandSourceStack source,
            ServerPlayer player,
            ServerLevel level,
            S2MacroPatchEngine engine,
            S2ObservationSearch.SearchOutcome outcome,
            int radius,
            boolean teleport) {
        if (outcome.status() != NearestLandformSearch.Status.FOUND || outcome.match().isEmpty()) {
            String reason = switch (outcome.status()) {
                case NOT_FOUND_IN_RADIUS -> String.format(Locale.ROOT,
                        "半径 %dm 内未发现该 S2 地貌/岩性（检索 %d 片 MacroPatch，冷算 %d 片）。可增大半径或更换方向。",
                        radius, outcome.visitedPatches(), outcome.coldPatchesComputed());
                case BUDGET_EXHAUSTED -> String.format(Locale.ROOT,
                        "已达单次安全检索预算上限（检索 %d 片 / 冷算 %d 片%s），为保护服务端吞吐未继续冷算，建议先靠近该地质带再搜或缩小目标。",
                        outcome.visitedPatches(), outcome.coldPatchesComputed(),
                        outcome.coldBudgetExhausted() ? ", 冷求解预算耗尽" : "");
                case CANCELLED -> "已取消搜索。";
                default -> "搜索未找到结果。";
            };
            source.sendFailure(Component.literal(reason));
            return;
        }

        S2ObservationSearch.SearchMatch match = outcome.match().get();
        if (!teleport) {
            MutableComponent msg = Component.literal(String.format(Locale.ROOT,
                    "找到最近 [%s]：目标 (%d, %d, %d) · 水平距离 %.1fm | 基岩=%s | %s (扫过 %d 片, 冷算 %d 片)\n快捷操作: ",
                    match.label(),
                    match.targetX(), match.targetY(), match.targetZ(),
                    match.distanceMetres(),
                    S2CommandDiagnostics.rockDisplayNameZh(match.primaryRock()),
                    match.detailSummary(),
                    outcome.visitedPatches(), outcome.coldPatchesComputed()));
            msg.append(suggestTpButton(match.landingX(), match.landingY(), match.landingZ()))
                    .append(Component.literal(" "))
                    .append(explainButton(match.targetX(), match.targetZ()));
            source.sendSuccess(() -> msg, false);
            return;
        }

        // Targeted minimal-radius teleport anchored on pre-screened dry landing column
        var targetObj = new NearestLandformSearch.Target(
                "geolab:s2_v16/" + match.key(),
                Set.of("geolab:" + match.key()),
                match.landingX() + 0.5,
                match.landingY(),
                match.landingZ() + 0.5,
                0L);
        TeleportResult moved = teleportToTarget(player, targetObj, 12,
                (lx, lz) -> Math.hypot(lx - match.targetX(), lz - match.targetZ()) <= 20);
        if (moved.moved()) {
            MutableComponent msg = Component.literal(String.format(Locale.ROOT,
                    "已安全传送至 [%s] 观测点 (%.1f, %.1f, %.1f) | 距目标 %.1fm | %s\n",
                    match.label(), moved.x(), moved.y(), moved.z(),
                    Math.hypot(moved.x() - match.targetX(), moved.z() - match.targetZ()),
                    match.detailSummary()));
            msg.append(explainButton(match.targetX(), match.targetZ()))
                    .append(Component.literal(" "))
                    .append(planetButton());
            source.sendSuccess(() -> msg, false);
        } else {
            source.sendFailure(Component.literal(moved.message()));
        }
    }

    // --- Context Helpers & Clickable MC 26.2 Chat Widgets ---

    private static Optional<V6Context> tryV6Context(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        if (!(level.getChunkSource().getGenerator() instanceof V6ChunkGenerator v6Gen)) {
            return Optional.empty();
        }
        if (!V6WorldLifecycle.matches(source.getServer().getWorldData(), v6Gen)) {
            return Optional.empty();
        }
        return v6Gen.pipelineEngine().map(eng -> new V6Context(v6Gen, resolveV6Identity(source, v6Gen), eng));
    }

    private static Optional<V6Context> requireV6Context(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        if (!(level.getChunkSource().getGenerator() instanceof V6ChunkGenerator v6Gen)) {
            source.sendFailure(Component.literal("当前维度未使用 GeoLab V6 科学唯物主义生成器。"));
            return Optional.empty();
        }
        if (!V6WorldLifecycle.matches(source.getServer().getWorldData(), v6Gen) || v6Gen.pipelineEngine().isEmpty()) {
            source.sendFailure(Component.literal("V6 世界身份与存档不匹配或未绑定，拒绝执行。"));
            return Optional.empty();
        }
        return Optional.of(new V6Context(v6Gen, resolveV6Identity(source, v6Gen), v6Gen.pipelineEngine().orElseThrow()));
    }

    private static V6WorldIdentity resolveV6Identity(CommandSourceStack source, V6ChunkGenerator v6Gen) {
        if (source.getServer().getWorldData() instanceof V6WorldAccess access) {
            var opt = access.geolab$v6Identity();
            if (opt.isPresent()) return opt.get();
        }
        if (v6Gen.boundIdentity().isPresent()) {
            return v6Gen.boundIdentity().get();
        }
        long seed = v6Gen.boundSeed().orElse(source.getServer().getWorldGenSettings().options().seed());
        return v6Gen.resolveWorldIdentity(seed);
    }

    private static int executeV6Explain(CommandSourceStack source, ColumnPos explicitPos) throws CommandSyntaxException {
        Optional<V6Context> ctxOpt = requireV6Context(source);
        if (ctxOpt.isEmpty()) return 0;
        V6Context ctx = ctxOpt.get();
        int wx = explicitPos != null ? explicitPos.x() : (int) Math.floor(source.getPosition().x);
        int wz = explicitPos != null ? explicitPos.z() : (int) Math.floor(source.getPosition().z);
        ServerLevel level = source.getLevel();
        if (!level.getWorldBorder().isWithinBounds(new BlockPos(wx, 0, wz))) {
            source.sendFailure(Component.literal("目标坐标 (" + wx + ", " + wz + ") 超出当前世界边界。"));
            return 0;
        }
        if (!(source.getEntity() instanceof ServerPlayer player)) {
            V6CommandDiagnostics.ExplainReport report = V6CommandDiagnostics.buildExplainReport(ctx.engine(), wx, wz);
            source.sendSuccess(() -> Component.literal(String.join("\n", report.lines())), false);
            return 1;
        }
        MinecraftServer server = source.getServer();
        Pending pending = new Pending(server, player, new AtomicBoolean());
        if (EXPLAIN_PENDING.size() >= 16 || EXPLAIN_PENDING.putIfAbsent(player.getUUID(), pending) != null) {
            source.sendFailure(Component.literal("已有剖面解析正在后台求解，请稍候或使用 /geolab cancel。"));
            return 0;
        }
        EXPLAIN_POOL.execute(() -> {
            try {
                if (pending.cancelled.get()) return;
                V6CommandDiagnostics.ExplainReport report = V6CommandDiagnostics.buildExplainReport(ctx.engine(), wx, wz);
                server.execute(() -> {
                    try {
                        if (pending.cancelled.get()
                                || server.getPlayerList().getPlayer(player.getUUID()) != player
                                || player.level() != level
                                || level.getChunkSource().getGenerator() != ctx.generator()
                                || !V6WorldLifecycle.matches(server.getWorldData(), ctx.generator())) {
                            return;
                        }
                        MutableComponent msg = Component.literal(String.join("\n", report.lines()));
                        msg.append(Component.literal("\n快捷操作: "))
                                .append(suggestTpButton(report.worldX(), report.safeSuggestedY(), report.worldZ()))
                                .append(Component.literal(" "))
                                .append(planetButton());
                        source.sendSuccess(() -> msg, false);
                    } finally {
                        EXPLAIN_PENDING.remove(player.getUUID(), pending);
                    }
                });
            } catch (Throwable err) {
                GeoLab.LOGGER.error("V6 explain async failed at {},{}", wx, wz, err);
                server.execute(() -> {
                    EXPLAIN_PENDING.remove(player.getUUID(), pending);
                    if (!pending.cancelled.get()) {
                        source.sendFailure(Component.literal("V6 剖面成因解析失败，详情见服务端日志。"));
                    }
                });
            }
        });
        return 1;
    }

    private static int beginV6Situation(CommandContext<CommandSourceStack> context, String targetRaw, int radius, boolean teleport)
            throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        Optional<V6Context> ctxOpt = requireV6Context(source);
        if (ctxOpt.isEmpty()) return 0;
        String normKey = V6ObservationSearch.normalizeKey(targetRaw);
        if (!V6ObservationSearch.SITUATION_LABELS.containsKey(normKey)) {
            source.sendFailure(Component.literal("未知的 V6 具体情况目标 '" + targetRaw + "'，请先运行 /geolab list 查看目录。"));
            return 0;
        }
        int searchRadius = radius == 0 ? V6ObservationSearch.DEFAULT_RADIUS : Math.min(radius, V6ObservationSearch.MAX_RADIUS);
        return startV6Search(source, ctxOpt.get(), normKey, null, searchRadius, teleport);
    }

    private static int startV6Search(
            CommandSourceStack source,
            V6Context ctx,
            String key,
            ScientificRockType targetRock,
            int searchRadius,
            boolean teleport) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        ServerLevel level = source.getLevel();
        MinecraftServer server = source.getServer();
        V6PipelineEngine engine = ctx.engine();

        var border = level.getWorldBorder();
        V6ObservationSearch.Bounds bounds = new V6ObservationSearch.Bounds(
                (int) Math.ceil(border.getMinX()),
                (int) Math.ceil(border.getMinZ()),
                (int) Math.floor(border.getMaxX() - 1),
                (int) Math.floor(border.getMaxZ() - 1));

        double originX = source.getPosition().x;
        double originZ = source.getPosition().z;

        Pending pending = new Pending(server, player, new AtomicBoolean());
        if (PENDING.size() >= 8 || PENDING.putIfAbsent(player.getUUID(), pending) != null) {
            source.sendFailure(Component.literal("已有搜索尚未结束，或服务器搜索队列已满。可用 /geolab cancel。"));
            return 0;
        }

        String displayLabel = targetRock != null
                ? V6CommandDiagnostics.rockDisplayNameZh(targetRock) + " (" + targetRock.blockId() + ")"
                : V6ObservationSearch.SITUATION_LABELS.get(key);
        source.sendSuccess(() -> Component.literal("正在后台沿 V6 情况域搜索最近的 "
                + displayLabel + "（半径 " + searchRadius + "m，不生成沿途区块）……"), false);

        SEARCH.execute(() -> {
            try {
                V6ObservationSearch.SearchOutcome outcome = targetRock != null
                        ? V6ObservationSearch.searchRock(engine, targetRock, originX, originZ, searchRadius, bounds, pending.cancelled::get)
                        : V6ObservationSearch.searchSituation(engine, key, originX, originZ, searchRadius, bounds, pending.cancelled::get);
                server.execute(() -> {
                    try {
                        if (pending.cancelled.get()
                                || PENDING.get(player.getUUID()) != pending
                                || server.getPlayerList().getPlayer(player.getUUID()) != player
                                || player.level() != level) {
                            return;
                        }
                        if (!Commands.hasPermission(Commands.LEVEL_GAMEMASTERS).test(player.createCommandSourceStack())) {
                            source.sendFailure(Component.literal("搜索期间权限已撤销，已放弃操作。"));
                            return;
                        }
                        if (level.getChunkSource().getGenerator() != ctx.generator()
                                || !V6WorldLifecycle.matches(server.getWorldData(), ctx.generator())
                                || ctx.generator().pipelineEngine().orElse(null) != engine) {
                            source.sendFailure(Component.literal("世界生成器或身份状态已变化，已中止操作。"));
                            return;
                        }
                        finishV6Search(source, player, outcome, searchRadius, teleport);
                    } finally {
                        PENDING.remove(player.getUUID(), pending);
                    }
                });
            } catch (PlanningCancellation.Cancelled stopped) {
                server.execute(() -> PENDING.remove(player.getUUID(), pending));
            } catch (Throwable err) {
                GeoLab.LOGGER.error("V6 observation search failed key={} at={},{}", key, originX, originZ, err);
                server.execute(() -> {
                    PENDING.remove(player.getUUID(), pending);
                    if (!pending.cancelled.get() && server.getPlayerList().getPlayer(player.getUUID()) == player) {
                        source.sendFailure(Component.literal("V6 地貌检索失败，请查看服务端日志。"));
                    }
                });
            }
        });
        return 1;
    }

    private static int beginV6Skyline(CommandContext<CommandSourceStack> context, boolean teleport)
            throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        Optional<V6Context> ctxOpt = requireV6Context(source);
        if (ctxOpt.isEmpty()) return 0;
        V6Context ctx = ctxOpt.orElseThrow();
        if (!ctx.identity().usesRevisedTerrain()) {
            source.sendFailure(Component.literal("此观景搜索仅适用于新版 V6 地形，历史世界保持原有生成身份。"));
            return 0;
        }
        ServerPlayer player = source.getPlayerOrException();
        if (teleport && !canUseAerialView(player)) {
            source.sendFailure(Component.literal("空中观景传送仅允许创造或旁观模式；当前游戏模式未改变。"));
            return 0;
        }
        ServerLevel level = source.getLevel();
        MinecraftServer server = source.getServer();
        int x = (int) Math.floor(source.getPosition().x);
        int z = (int) Math.floor(source.getPosition().z);
        Pending pending = new Pending(server, player, new AtomicBoolean());
        if (PENDING.size() >= 8 || PENDING.putIfAbsent(player.getUUID(), pending) != null) {
            source.sendFailure(Component.literal("已有搜索尚未结束，或服务器搜索队列已满。可用 /geolab cancel。"));
            return 0;
        }
        source.sendSuccess(() -> Component.literal("正在附近四个 V6 地貌区中核验山峰视线，不生成沿途区块……"), false);
        SEARCH.execute(() -> {
            try {
                var view = V6ScenicSpawn.findAerial(ctx.engine(), x, z, pending.cancelled::get);
                server.execute(() -> {
                    try {
                        if (pending.cancelled.get() || PENDING.get(player.getUUID()) != pending
                                || server.getPlayerList().getPlayer(player.getUUID()) != player || player.level() != level
                                || !Commands.hasPermission(Commands.LEVEL_GAMEMASTERS).test(player.createCommandSourceStack())
                                || level.getChunkSource().getGenerator() != ctx.generator()
                                || !V6WorldLifecycle.matches(server.getWorldData(), ctx.generator())
                                || ctx.generator().pipelineEngine().orElse(null) != ctx.engine()) return;
                        if (view.isEmpty()) {
                            source.sendFailure(Component.literal("附近四个地貌区未找到通过视线核验的山峰机位，位置未改变。"));
                            return;
                        }
                        V6ScenicSpawn.AerialView target = view.orElseThrow();
                        if (!level.getWorldBorder().isWithinBounds(new BlockPos(target.cameraX(), target.cameraY(), target.cameraZ()))
                                || !level.getWorldBorder().isWithinBounds(new BlockPos(target.summit().worldX(), target.summit().topY(), target.summit().worldZ()))) {
                            source.sendFailure(Component.literal("观景机位或山峰超出当前世界边界，位置未改变。"));
                            return;
                        }
                        if (teleport) {
                            TeleportResult moved = teleportToV6Skyline(player, target);
                            if (!moved.moved()) {
                                source.sendFailure(Component.literal(moved.message()));
                                return;
                            }
                        }
                        String result = String.format(Locale.ROOT,
                                "%s V6 山峰观景机位 (%d, %d, %d)；山峰 (%d, %d, %d) [%s]。\n"
                                        + "水平距离约 80 m。",
                                teleport ? "已传送至" : "找到", target.cameraX(), target.cameraY(), target.cameraZ(),
                                target.summit().worldX(), target.summit().topY(), target.summit().worldZ(), target.summit().situationId());
                        source.sendSuccess(() -> Component.literal(result), false);
                    } finally {
                        PENDING.remove(player.getUUID(), pending);
                    }
                });
            } catch (Throwable error) {
                GeoLab.LOGGER.error("V6 skyline search failed at {},{}", x, z, error);
                server.execute(() -> {
                    PENDING.remove(player.getUUID(), pending);
                    if (!pending.cancelled.get() && server.getPlayerList().getPlayer(player.getUUID()) == player)
                        source.sendFailure(Component.literal("V6 观景机位核验失败，详情见服务端日志。"));
                });
            }
        });
        return 1;
    }

    private static int executeSurface(CommandContext<CommandSourceStack> context, ColumnPos pos)
            throws CommandSyntaxException {
        var source = context.getSource();
        var player = source.getPlayerOrException();
        var level = player.level();
        if (source.getLevel() != level || level.dimension() != net.minecraft.world.level.Level.OVERWORLD
                || requireV6Context(source).isEmpty()) {
            source.sendFailure(Component.literal("仅可在当前 V6 主世界返回地表。"));
            return 0;
        }
        int x = pos == null ? player.getBlockX() : pos.x();
        int z = pos == null ? player.getBlockZ() : pos.z();
        if (!level.getWorldBorder().isWithinBounds(new BlockPos(x, 0, z))) {
            source.sendFailure(Component.literal("目标超出世界边界。"));
            return 0;
        }
        // Get a full chunk first. An absent heightmap must never be mistaken for the world floor.
        var chunk = level.getChunk(x >> 4, z >> 4);
        int top = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x & 15, z & 15);
        if (top < level.getMinY() || level.getBlockState(new BlockPos(x, top, z)).isAir()) {
            source.sendFailure(Component.literal("未找到实际地表，已取消传送。"));
            return 0;
        }
        TeleportResult moved;
        if (canUseAerialView(player)) {
            moved = teleportToAir(player, new BlockPos(x, top + 2, z), player.getYRot(), player.getXRot());
        } else {
            var dry = landing(level, player, x, z, 4, (a, b) -> true);
            if (dry == null) {
                source.sendFailure(Component.literal("目标附近没有安全干燥落点，未传送。"));
                return 0;
            }
            moved = commitLanding(player, dry, (a, b) -> a == (int) Math.floor(dry.x) && b == (int) Math.floor(dry.z));
        }
        if (!moved.moved()) {
            source.sendFailure(Component.literal(moved.message()));
            return 0;
        }
        source.sendSuccess(() -> Component.literal(String.format(Locale.ROOT,
                "已返回地表 %.1f %.1f %.1f", moved.x(), moved.y(), moved.z())), false);
        return 1;
    }

    private static boolean canUseAerialView(ServerPlayer player) {
        return player.isSpectator() || player.isCreative() && player.getAbilities().mayfly;
    }

    /** Server-thread commit for the explicit V6 skyline go command. */
    public static TeleportResult teleportToV6Skyline(ServerPlayer player, V6ScenicSpawn.AerialView target) {
        if (!canUseAerialView(player))
            return new TeleportResult(false, "空中观景传送仅允许创造或旁观模式。", player.getX(), player.getY(), player.getZ());
        return teleportToAir(player, new BlockPos(target.cameraX(), target.cameraY(), target.cameraZ()),
                target.yaw(), target.pitch());
    }

    private static TeleportResult teleportToAir(ServerPlayer player, BlockPos feet, float yaw, float pitch) {
        ServerLevel level = player.level();
        double x = feet.getX() + 0.5, y = feet.getY(), z = feet.getZ() + 0.5;
        var event = EventHooks.onEntityTeleportCommand(player, level, x, y, z);
        if (event.isCanceled() || event.getTargetX() != x || event.getTargetY() != y || event.getTargetZ() != z)
            return new TeleportResult(false, "传送被其他模组取消或改动，观景机位未应用。", player.getX(), player.getY(), player.getZ());
        if (!level.getWorldBorder().isWithinBounds(feet) || y < level.getMinY() || y + 2 > level.getMaxY())
            return new TeleportResult(false, "观景机位超出当前世界边界。", player.getX(), player.getY(), player.getZ());
        level.getChunkAt(feet);
        if (!level.getBlockState(feet).isAir() || !level.getBlockState(feet.above()).isAir())
            return new TeleportResult(false, "实机机位被方块占据，未传送。", player.getX(), player.getY(), player.getZ());
        boolean wasFlying = player.getAbilities().flying;
        player.getAbilities().flying = true;
        boolean moved = player.teleportTo(level, x, y, z, Set.of(), yaw, pitch, true);
        if (moved) {
            player.onUpdateAbilities();
            player.setDeltaMovement(Vec3.ZERO);
            player.resetFallDistance();
            return new TeleportResult(true, "ok", x, y, z);
        }
        player.getAbilities().flying = wasFlying;
        return new TeleportResult(false, "观景传送没有完成。", player.getX(), player.getY(), player.getZ());
    }

    private static void finishV6Search(
            CommandSourceStack source,
            ServerPlayer player,
            V6ObservationSearch.SearchOutcome outcome,
            int radius,
            boolean teleport) {
        if (outcome.status() != V6ObservationSearch.Status.FOUND || outcome.match().isEmpty()) {
            String reason = switch (outcome.status()) {
                case NOT_FOUND_IN_RADIUS -> String.format(Locale.ROOT,
                        "半径 %dm 内未发现该 V6 具体情况/岩性（检索 %d 个 512m 情况域）。可增大半径或更换方向。",
                        radius, outcome.visitedDomains());
                case BUDGET_EXHAUSTED -> String.format(Locale.ROOT,
                        "已达单次安全检索预算上限（检索 %d 个情况域），建议缩小目标或分段检索。",
                        outcome.visitedDomains());
                case CANCELLED -> "已取消搜索。";
                default -> "搜索未找到结果。";
            };
            source.sendFailure(Component.literal(reason));
            return;
        }
        V6ObservationSearch.SearchMatch match = outcome.match().get();
        if (!teleport) {
            MutableComponent msg = Component.literal(String.format(Locale.ROOT,
                    "找到最近 [%s]：目标 (%d, %d, %d) · 水平距离 %.1fm | 基岩=%s | %s (扫过 %d 个情况域)\n快捷操作: ",
                    match.label(), match.targetX(), match.targetY(), match.targetZ(),
                    match.distanceMetres(),
                    V6CommandDiagnostics.rockDisplayNameZh(match.primaryRock()),
                    match.detailSummary(), outcome.visitedDomains()));
            msg.append(suggestTpButton(match.landingX(), match.landingY(), match.landingZ()))
                    .append(Component.literal(" "))
                    .append(explainButton(match.targetX(), match.targetZ()));
            source.sendSuccess(() -> msg, false);
            return;
        }
        var targetObj = new NearestLandformSearch.Target(
                "geolab:v6/" + match.key(),
                Set.of("geolab:" + match.key()),
                match.landingX() + 0.5,
                match.landingY(),
                match.landingZ() + 0.5,
                0L);
        TeleportResult moved = teleportToTarget(player, targetObj, 12,
                (lx, lz) -> Math.hypot(lx - match.targetX(), lz - match.targetZ()) <= 24);
        if (moved.moved()) {
            MutableComponent msg = Component.literal(String.format(Locale.ROOT,
                    "已安全传送至 [%s] 观测点 (%.1f, %.1f, %.1f) | 距目标 %.1fm | %s\n",
                    match.label(), moved.x(), moved.y(), moved.z(),
                    Math.hypot(moved.x() - match.targetX(), moved.z() - match.targetZ()),
                    match.detailSummary()));
            msg.append(explainButton(match.targetX(), match.targetZ()))
                    .append(Component.literal(" "))
                    .append(planetButton());
            source.sendSuccess(() -> msg, false);
        } else {
            source.sendFailure(Component.literal(moved.message()));
        }
    }

    private static Optional<S2Context> tryS2Context(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        if (!(level.getChunkSource().getGenerator() instanceof S2SeededAlpineChunkGenerator s2Gen)) {
            return Optional.empty();
        }
        if (!S2WorldLifecycle.matches(source.getServer().getWorldData(), s2Gen)) {
            return Optional.empty();
        }
        return Optional.of(new S2Context(s2Gen, resolveIdentity(source, s2Gen), s2Gen.macroPatchEngine()));
    }

    private static Optional<S2Context> requireS2MacroEngine(CommandSourceStack source, String cmdName) {
        ServerLevel level = source.getLevel();
        if (!(level.getChunkSource().getGenerator() instanceof S2SeededAlpineChunkGenerator s2Gen)) {
            source.sendFailure(Component.literal("指令 /geolab " + cmdName + " 仅适用于 S2 宏分片世界。"));
            return Optional.empty();
        }
        if (!S2WorldLifecycle.matches(source.getServer().getWorldData(), s2Gen)) {
            source.sendFailure(Component.literal("S2 世界身份与存档不匹配，拒绝执行。"));
            return Optional.empty();
        }
        if (s2Gen.macroPatchEngine().isEmpty()) {
            source.sendFailure(Component.literal("当前存档运行在历史 S2 模型 (" + s2Gen.modelVersion()
                    + ")，不具备开放物理场 DAG，无法执行 /geolab " + cmdName + "。"));
            return Optional.empty();
        }
        return Optional.of(new S2Context(s2Gen, resolveIdentity(source, s2Gen), s2Gen.macroPatchEngine()));
    }

    private static S2WorldNbt.Identity resolveIdentity(CommandSourceStack source, S2SeededAlpineChunkGenerator s2Gen) {
        if (source.getServer().getWorldData() instanceof S2WorldAccess access) {
            var opt = access.geolab$s2Identity();
            if (opt.isPresent()) return opt.get();
        }
        long seed = s2Gen.boundSeed().orElse(source.getServer().getWorldGenSettings().options().seed());
        return s2Gen.resolveWorldIdentity(seed);
    }

    private static MutableComponent suggestTpButton(int x, int y, int z) {
        return ComponentUtils.wrapInSquareBrackets(Component.literal(x + " " + y + " " + z))
                .withStyle(style -> style.withColor(ChatFormatting.GREEN)
                        .withClickEvent(new ClickEvent.SuggestCommand("/tp @s " + x + " " + y + " " + z))
                        .withHoverEvent(new HoverEvent.ShowText(Component.literal("点击填入安全传送指令"))));
    }

    private static MutableComponent explainButton(int x, int z) {
        return ComponentUtils.wrapInSquareBrackets(Component.literal("剖面溯源"))
                .withStyle(style -> style.withColor(ChatFormatting.AQUA)
                        .withClickEvent(new ClickEvent.RunCommand("/geolab explain " + x + " " + z))
                        .withHoverEvent(new HoverEvent.ShowText(Component.literal("一键运行 /geolab explain 解析成因"))));
    }

    private static MutableComponent planetButton() {
        return ComponentUtils.wrapInSquareBrackets(Component.literal("行星定位仪"))
                .withStyle(style -> style.withColor(ChatFormatting.GOLD)
                        .withClickEvent(new ClickEvent.RunCommand("/geolab planet"))
                        .withHoverEvent(new HoverEvent.ShowText(Component.literal("点击开启顶部真实行星定位仪 HUD"))));
    }

    // --- Existing Legacy V3 / V4 / V5 S1 Locate & Corridor Search (Kept 100% Compatible) ---

    private static int begin(CommandContext<CommandSourceStack> context, int radius, boolean teleport) throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        ServerPlayer player = source.getPlayerOrException();
        String text = StringArgumentType.getString(context, "target").toLowerCase(Locale.ROOT);
        ServerLevel level = source.getLevel();
        ChunkGenerator chunkGen = level.getChunkSource().getGenerator();
        if (chunkGen instanceof V6ChunkGenerator) {
            return beginV6Situation(context, text, radius, teleport);
        }
        if (chunkGen instanceof S2SeededAlpineChunkGenerator) {
            return beginS2Landform(context, text, radius, teleport);
        }
        if (chunkGen instanceof V5S1ChunkGenerator generator) {
            return beginV5(source, player, level, generator, text, radius, teleport);
        }
        HornPeakDensityFunction density = density(level);
        final String target;
        final Map<String, String> labels;
        try {
            target = isNatural(density) ? canonicalLabel(text) : text.startsWith("geolab:") ? text.substring(7) : text;
            labels = targetLabels(source, density);
        } catch (IllegalArgumentException | IllegalStateException unavailable) {
            source.sendFailure(Component.translatable("geolab.command.natural_unavailable"));
            return 0;
        }
        if (!labels.containsKey(target)) {
            source.sendFailure(Component.literal("未知地貌，请用 /geolab list 或Tab补全。"));
            return 0;
        }
        if (density == null || (density.terrain() == null && density.scientific() == null
                && density.generationRevision() != ScientificGenerationBridge.GENERATION_REVISION)) {
            source.sendFailure(Component.literal("当前维度没有GeoLab地形生成器。"));
            return 0;
        }
        if (density.generationRevision() == ScientificGenerationBridge.GENERATION_REVISION) {
            try {
                density.requireScientificPublication().requireWorld(level);
                density.requireScientificPublication().requireSearchLabel(canonicalLabel(target));
            } catch (IllegalArgumentException | IllegalStateException blocked) {
                source.sendFailure(Component.literal("原生地形目录尚不可用：" + blocked.getMessage()));
                return 0;
            }
        }
        double x = source.getPosition().x, z = source.getPosition().z;
        final int searchRadius;
        try {
            searchRadius = radius != 0 ? radius : density.generationRevision() == ScientificGenerationBridge.GENERATION_REVISION
                    ? density.requireScientificPublication().defaultSearchRadius(x, z, 8192, canonicalLabel(target)) : 8192;
        } catch (IllegalArgumentException | IllegalStateException blocked) {
            source.sendFailure(Component.literal("原生地形目录尚不可用：" + blocked.getMessage()));
            return 0;
        }
        if (searchRadius < 1) {
            source.sendFailure(Component.literal("当前位置没有完整的已观测搜索范围，未传送。"));
            return 0;
        }
        MinecraftServer server = source.getServer();
        Pending pending = new Pending(server, player, new AtomicBoolean());
        if (PENDING.size() >= 8 || PENDING.putIfAbsent(player.getUUID(), pending) != null) {
            source.sendFailure(Component.literal("已有搜索尚未结束，或服务器搜索队列已满。可用 /geolab cancel。"));
            return 0;
        }
        source.sendSuccess(() -> Component.literal("正在查找最近的 " + labels.get(target) + "（半径" + searchRadius + "格，不生成沿途区块）……"), false);
        SEARCH.execute(() -> {
            try {
                NearestLandformSearch.Result result = find(density, x, z, target, searchRadius, pending.cancelled);
                server.execute(() -> {
                    try {
                        if (pending.cancelled.get() || server.getPlayerList().getPlayer(player.getUUID()) != player || player.level() != level) return;
                        if (density.generationRevision() == ScientificGenerationBridge.GENERATION_REVISION) {
                            var bridge = density.requireScientificPublication();
                            bridge.requireWorld(level);
                            bridge.observations();
                            if (isNatural(density) && !targetLabels(source, density).containsKey(target))
                                throw new IllegalStateException("Natural detector criterion was revoked");
                        }
                        finish(source, player, level, result, teleport, searchRadius,
                                density.generationRevision() == ScientificGenerationBridge.GENERATION_REVISION);
                    } catch (IllegalArgumentException | IllegalStateException revoked) {
                        source.sendFailure(Component.literal("地形批准或观测范围已失效，未传送：" + revoked.getMessage()));
                    } finally {
                        PENDING.remove(player.getUUID(), pending);
                    }
                });
            } catch (Throwable error) {
                GeoLab.LOGGER.error("GeoLab bounded search failed target={} at={},{}", target, x, z, error);
                server.execute(() -> {
                    PENDING.remove(player.getUUID(), pending);
                    if (!pending.cancelled.get()) source.sendFailure(Component.literal("地貌搜索失败，未传送；请查看日志中的原因。"));
                });
            }
        });
        return 1;
    }

    private static int beginV5(CommandSourceStack source, ServerPlayer player, ServerLevel level,
                               V5S1ChunkGenerator generator, String text, int radius, boolean teleport) {
        String label = canonicalLabel(text);
        if (!V5S1ObservationSearch.LABELS.containsKey(label.substring(label.indexOf(':') + 1))
                || !label.startsWith("geolab:")) {
            source.sendFailure(Component.literal("未知的 S1 观测标签，请使用 /geolab list 查看。"));
            return 0;
        }
        MinecraftServer server = source.getServer();
        if (!V5S1WorldLifecycle.matches(server.getWorldData(), generator)) {
            source.sendFailure(Component.literal("V5 保存场景身份不匹配，已拒绝搜索。"));
            return 0;
        }
        var scene = generator.requireScene();
        var border = level.getWorldBorder();
        var bounds = new V5S1ObservationSearch.Bounds((int) Math.ceil(border.getMinX()), (int) Math.ceil(border.getMinZ()),
                (int) Math.floor(border.getMaxX() - 1), (int) Math.floor(border.getMaxZ() - 1));
        int searchRadius = radius == 0 ? 512 : radius;
        var query = new NearestLandformSearch.Query(source.getPosition().x, source.getPosition().z,
                searchRadius, label, 4096);
        Pending pending = new Pending(server, player, new AtomicBoolean());
        if (PENDING.size() >= 8 || PENDING.putIfAbsent(player.getUUID(), pending) != null) {
            source.sendFailure(Component.literal("已有搜索正在进行或队列已满，可用 /geolab cancel 取消。"));
            return 0;
        }
        source.sendSuccess(() -> Component.literal("正在查找最近的 S1 观测点；仅最终候选会加载区块。"), false);
        SEARCH.execute(() -> {
            try {
                var witness = V5S1ObservationSearch.isDebrisLabel(label)
                        ? PlanningCancellation.run(pending.cancelled::get, () -> V5S1DebrisFeatureWitness.compile(scene)) : null;
                var result = V5S1ObservationSearch.find(scene, query, bounds, pending.cancelled::get, witness);
                server.execute(() -> {
                    try {
                        if (pending.cancelled.get() || server.getPlayerList().getPlayer(player.getUUID()) != player
                                || player.level() != level) return;
                        if (!V5S1WorldLifecycle.matches(server.getWorldData(), generator)
                                || generator.requireScene() != scene) throw new IllegalStateException("场景身份已变化");
                        if (V5S1ObservationSearch.isDebrisLabel(label)
                                && (witness == null || !witness.sceneFingerprint().equals(scene.fingerprint())
                                || !witness.historyFingerprint().equals(scene.history().fingerprint())))
                            throw new IllegalStateException("岩屑观察证据缺失或不属于当前场景");
                        if (result.status() != NearestLandformSearch.Status.FOUND) {
                            source.sendFailure(Component.literal("S1 搜索未找到可验证候选：" + result.status()
                                    + "；半径=" + searchRadius + " 格，检查单元=" + result.visitedCells() + "。未传送。"));
                            return;
                        }
                        var target = result.target().orElseThrow();
                        int x = (int) Math.floor(target.x()), z = (int) Math.floor(target.z());
                        if (!V5S1LiveObservation.matches(level, generator, x, z, label, witness)) {
                            source.sendFailure(Component.literal("最近的冻结投影候选与实时方块或世界边界不符，未传送。"));
                            return;
                        }
                        String evidence = V5S1ObservationSearch.isDebrisLabel(label)
                                ? debrisEvidence(witness, x, z) : "";
                        if (!teleport) {
                            source.sendSuccess(() -> Component.literal(String.format(Locale.ROOT,
                                    "最近 S1 冻结投影候选（目标方块已核验）：%.1f %.0f %.1f；水平距离 %.1f 格。%s",
                                    target.x(), target.groundY(), target.z(), result.distance(), evidence)), false);
                            return;
                        }
                        TeleportResult moved = teleportToTarget(player, target, 8, (px, pz) ->
                                generator.column(px, pz).isPresent()
                                        && Math.hypot(px - x, pz - z) <= 8);
                        if (moved.moved()) source.sendSuccess(() -> Component.literal(String.format(Locale.ROOT,
                                "已到达并核验 S1 候选附近：%.1f %.1f %.1f。%s",
                                moved.x(), moved.y(), moved.z(), evidence)), false);
                        else source.sendFailure(Component.literal(moved.message()));
                    } catch (IllegalArgumentException | IllegalStateException error) {
                        source.sendFailure(Component.literal("S1 搜索已拒绝：" + error.getMessage()));
                    } finally {
                        PENDING.remove(player.getUUID(), pending);
                    }
                });
            } catch (PlanningCancellation.Cancelled stopped) {
                server.execute(() -> PENDING.remove(player.getUUID(), pending));
            } catch (Throwable error) {
                GeoLab.LOGGER.error("V5 S1 observation search failed", error);
                server.execute(() -> {
                    PENDING.remove(player.getUUID(), pending);
                    if (!pending.cancelled.get() && server.getPlayerList().getPlayer(player.getUUID()) == player)
                        source.sendFailure(Component.literal("S1 搜索失败，未传送；详情见日志。"));
                });
            }
        });
        return 1;
    }

    private static String debrisEvidence(V5S1DebrisFeatureWitness witness, int x, int z) {
        var site = witness.projectionSites().stream()
                .filter(value -> value.worldX() == x && value.worldZ() == z).findFirst()
                .orElseThrow(() -> new IllegalStateException("岩屑候选缺少投影剖面"));
        var profile = site.profile();
        long change = profile.integerSurfaceChange();
        String signedChange = change > 0 ? "+" + change : Long.toString(change);
        return String.format(Locale.ROOT,
                "观测列 %d/%d；节点 %s，走廊 #%d；终端投影点地表 %d→%d 格（整数变化 %s 格）。%s"
                        + "这不是实时搬运动画，也不是经科学标定的岩屑锥；离散点不证明整个堆积体形态。",
                site.worldX(), site.worldZ(), site.nodeId(), site.componentId(),
                profile.beforeSurfaceY(), profile.afterSurfaceY(), signedChange,
                change == 0 ? "整数高度不变不等于没有输送。" : "");
    }

    /** Preview never touches chunks; a go invocation recompiles the same deterministic route. */
    private static int beginCorridor(CommandContext<CommandSourceStack> context, int radius,
                                     int routeNumber, int stationNumber) throws CommandSyntaxException {
        var source = context.getSource();
        var player = source.getPlayerOrException();
        var level = source.getLevel();
        var server = source.getServer();
        if (!(level.getChunkSource().getGenerator() instanceof V5S1ChunkGenerator generator)
                || !V5S1WorldLifecycle.matches(server.getWorldData(), generator)) {
            source.sendFailure(Component.literal("当前世界没有身份匹配的 V5 场景，无法准备物源观察路线（S2 世界请使用 /geolab locate 与 /geolab explain）。"));
            return 0;
        }
        var scene = generator.requireScene();
        var border = level.getWorldBorder();
        var bounds = new V5S1ObservationSearch.Bounds((int) Math.ceil(border.getMinX()), (int) Math.ceil(border.getMinZ()),
                (int) Math.floor(border.getMaxX() - 1), (int) Math.floor(border.getMaxZ() - 1));
        double originX = source.getPosition().x, originZ = source.getPosition().z;
        var pending = new Pending(server, player, new AtomicBoolean());
        if (PENDING.size() >= 8 || PENDING.putIfAbsent(player.getUUID(), pending) != null) {
            source.sendFailure(Component.literal("已有搜索正在进行或队列已满，可用 /geolab cancel 取消。"));
            return 0;
        }
        source.sendSuccess(() -> Component.literal("正在后台准备物源观察路线。"), false);
        try {
            SEARCH.execute(() -> {
                try {
                    var result = PlanningCancellation.run(pending.cancelled::get,
                            () -> V5S1DebrisCorridor.compile(scene, V5S1DebrisCorridor.Limits.development()));
                    if (result.routes().size() > 256)
                        throw new IllegalStateException("物源路线超过本次观察的数量上限");
                    int selected = -1;
                    double nearest = Double.POSITIVE_INFINITY;
                    for (int i = 0; i < result.routes().size(); i++) {
                        if (pending.cancelled.get()) {
                            server.execute(() -> PENDING.remove(player.getUUID(), pending));
                            return;
                        }
                        var candidate = result.routes().get(i);
                        if (routeNumber != 0 && routeNumber != i + 1) continue;
                        if (!corridorWithin(candidate, bounds, originX, originZ, radius)) continue;
                        var anchor = candidate.stations().getFirst();
                        double distance = Math.hypot(anchor.worldX() + .5 - originX, anchor.worldZ() + .5 - originZ);
                        if (distance < nearest || (distance == nearest && (selected < 0
                                || String.valueOf(candidate.id()).compareTo(String.valueOf(result.routes().get(selected).id())) < 0))) {
                            selected = i;
                            nearest = distance;
                        }
                    }
                    final int selectedRoute = selected;
                    server.execute(() -> {
                        try {
                            if (pending.cancelled.get() || PENDING.get(player.getUUID()) != pending
                                    || server.getPlayerList().getPlayer(player.getUUID()) != player || player.level() != level) return;
                            if (!Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)
                                    .test(player.createCommandSourceStack())) {
                                source.sendFailure(Component.literal("当前权限不足，物源观察已取消。"));
                                return;
                            }
                            if (level.getChunkSource().getGenerator() != generator || generator.requireScene() != scene
                                    || !V5S1WorldLifecycle.matches(server.getWorldData(), generator)
                                    || !result.sceneFingerprint().equals(scene.fingerprint())
                                    || !result.historyFingerprint().equals(scene.history().fingerprint()))
                                throw new IllegalStateException("物源路线或世界身份已变化");
                            if (selectedRoute < 0) {
                                source.sendFailure(Component.literal("本次候选中未找到范围内的完整物源路线；低供料或零失稳场景可能没有此类路线。"));
                                return;
                            }
                            var route = result.routes().get(selectedRoute);
                            if (route.stations().stream().anyMatch(s -> !level.getWorldBorder()
                                    .isWithinBounds(new BlockPos(s.worldX(), 0, s.worldZ()))))
                                throw new IllegalStateException("观察站已超出当前世界边界");
                            if (stationNumber == 0) {
                                StringBuilder text = new StringBuilder(String.format(Locale.ROOT,
                                        "物源观察路线 %d：释放 %.3f m³，终态来源保留 %.3f m³。\n"
                                                + "按均匀混合假设关联物源；观察站坐标如下：\n",
                                        selectedRoute + 1,
                                        route.releasedSolidCubicMetres(), route.retainedSourceSolidCubicMetres()));
                                for (int i = 0; i < route.stations().size(); i++) {
                                    var s = route.stations().get(i);
                                    text.append(String.format(Locale.ROOT, "%d. %s %d %d %d；/geolab observe corridor_go %d %d %d\n",
                                            i + 1, corridorKind(s), s.worldX(), s.surfaceY() + (s.snowLayers() > 0 ? 2 : 1), s.worldZ(),
                                            selectedRoute + 1, i + 1, radius));
                                }
                                source.sendSuccess(() -> Component.literal(text.toString().stripTrailing()), false);
                                return;
                            }
                            if (stationNumber > route.stations().size())
                                throw new IllegalArgumentException("路线没有这个观察站，请先查看 /geolab observe corridor");
                            var station = route.stations().get(stationNumber - 1);
                            if (!V5S1LiveObservation.matchesCorridorStation(level, generator, station)) {
                                source.sendFailure(Component.literal("所选观察站与当前方块不符，未传送。"));
                                return;
                            }
                            var target = new NearestLandformSearch.Target("geolab:v5-corridor/" + route.id() + "/" + stationNumber,
                                    Set.of("geolab:debris_corridor"), station.worldX() + .5,
                                    station.surfaceY() + (station.snowLayers() > 0 ? 1 : 0), station.worldZ() + .5, 0);
                            var moved = teleportToTarget(player, target, 8, (x, z) ->
                                    V5S1BlockMapper.worldColumn(scene, x, z).isPresent()
                                            && Math.hypot(x - station.worldX(), z - station.worldZ()) <= 8);
                            if (moved.moved()) source.sendSuccess(() -> Component.literal(String.format(Locale.ROOT,
                                    "已到达并核验路线 %d 的第 %d 站附近：%.1f %.1f %.1f（%s）。",
                                    selectedRoute + 1, stationNumber, moved.x(), moved.y(), moved.z(), corridorKind(station))), false);
                            else source.sendFailure(Component.literal(moved.message()));
                        } catch (IllegalArgumentException | IllegalStateException refused) {
                            source.sendFailure(Component.literal("物源观察已拒绝：" + refused.getMessage()));
                        } finally {
                            PENDING.remove(player.getUUID(), pending);
                        }
                    });
                } catch (PlanningCancellation.Cancelled stopped) {
                    server.execute(() -> PENDING.remove(player.getUUID(), pending));
                } catch (Throwable failed) {
                    GeoLab.LOGGER.error("V5 source corridor preparation failed", failed);
                    server.execute(() -> {
                        PENDING.remove(player.getUUID(), pending);
                        if (!pending.cancelled.get() && server.getPlayerList().getPlayer(player.getUUID()) == player
                                && player.level() == level)
                            source.sendFailure(Component.literal("物源路线准备失败，请查看日志。"));
                    });
                }
            });
        } catch (RuntimeException unavailable) {
            PENDING.remove(player.getUUID(), pending);
            source.sendFailure(Component.literal("物源观察队列暂不可用，请稍后重试。"));
            return 0;
        }
        return 1;
    }

    private static boolean corridorWithin(V5S1DebrisCorridor.Route route, V5S1ObservationSearch.Bounds bounds,
                                           double x, double z, int radius) {
        return !route.stations().isEmpty() && route.stations().size() <= 256
                && route.stations().stream().allMatch(s -> bounds.contains(s.worldX(), s.worldZ())
                        && Math.hypot(s.worldX() + .5 - x, s.worldZ() + .5 - z) <= radius);
    }

    private static String corridorKind(V5S1DebrisCorridor.Station station) {
        return switch (station.kind()) {
            case SOURCE -> "失稳来源";
            case TRANSFER -> "搬运观察";
            case DEPOSIT -> "终态保留沉积";
        };
    }

    public static void onStopping(ServerStoppingEvent event) {
        PENDING.entrySet().removeIf(e -> {
            if (e.getValue().server == event.getServer()) {
                e.getValue().cancelled.set(true);
                return true;
            }
            return false;
        });
        EXPLAIN_PENDING.entrySet().removeIf(e -> {
            if (e.getValue().server == event.getServer()) {
                e.getValue().cancelled.set(true);
                return true;
            }
            return false;
        });
    }

    public static HornPeakDensityFunction density(ServerLevel level) {
        HornPeakDensityFunction[] result = {null};
        level.getChunkSource().randomState().router().finalDensity().mapAll(new DensityFunction.Visitor() {
            @Override
            public DensityFunction apply(DensityFunction f) {
                if (f instanceof HornPeakDensityFunction h) result[0] = h;
                return f;
            }
        });
        return result[0];
    }

    /** Uses the exact bound runtime planner, never a new planner with a different seed fingerprint/profile. */
    public static NearestLandformSearch.Result find(HornPeakDensityFunction density, double x, double z,
                                                    String target, int radius, AtomicBoolean cancel) {
        if (density.generationRevision() == ScientificGenerationBridge.GENERATION_REVISION)
            return density.requireScientificPublication().search(
                    new NearestLandformSearch.Query(x, z, radius, canonicalLabel(target), 4096), cancel::get);
        NearestLandformSearch search = new NearestLandformSearch(AlpineRegionPlanner.REGION_SIZE);
        String label = canonicalLabel(target);
        return search.search(new NearestLandformSearch.Query(x, z, radius, label, 4096), cell -> {
            if (density.scientific() != null) {
                List<NearestLandformSearch.Target> found = new ArrayList<>();
                for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
                    if (!density.scientific().containsSite(cell.x() + dx, cell.z() + dz)) continue;
                    for (var object : density.scientific().targets(cell.x() + dx, cell.z() + dz))
                        if (search.index(object.x(), object.z()).equals(cell)) found.add(object);
                }
                return found;
            }
            AlpineRegionPlanner.Plan plan = density.terrain().planner().plan(cell.x(), cell.z());
            List<NearestLandformSearch.Target> result = new ArrayList<>();
            AlpineRegionPlanner.Kind kind = anchorKind(plan.variant().family());
            AlpineRegionPlanner.Event anchor = plan.events(kind).stream().findFirst().orElse(null);
            if (anchor == null) return result;
            double px = (anchor.start().x() + anchor.end().x()) * .5, pz = (anchor.start().z() + anchor.end().z()) * .5;
            int bx = (int) Math.floor(px), bz = (int) Math.floor(pz);
            var actual = density.column(bx, bz);
            if (plan.variant().family() == AlpineRegionPlanner.Family.LAKE && !actual.hasWater()) return result;
            Set<String> labels = Set.of("geolab:" + plan.variant().name().toLowerCase(Locale.ROOT),
                    "geolab:" + plan.variant().family().name().toLowerCase(Locale.ROOT));
            result.add(new NearestLandformSearch.Target("geolab:region/" + cell.x() + "/" + cell.z(), labels, px, actual.surface(), pz,
                    AlpineRegionPlanner.mix(((long) cell.x() << 32) ^ (cell.z() & 0xffffffffL) ^ plan.variant().name().hashCode())));
            return result;
        }, cancel::get);
    }

    private static AlpineRegionPlanner.Kind anchorKind(AlpineRegionPlanner.Family family) {
        return switch (family) {
            case LAKE -> AlpineRegionPlanner.Kind.LAKE_BASIN;
            case VALLEY -> AlpineRegionPlanner.Kind.VALLEY;
            case DEBRIS -> AlpineRegionPlanner.Kind.DEBRIS_DEPOSIT;
            case HORN, RIDGE -> AlpineRegionPlanner.Kind.CREST;
        };
    }

    private static void finish(CommandSourceStack source, ServerPlayer player, ServerLevel level,
                               NearestLandformSearch.Result result, boolean teleport, int radius, boolean observedDirectory) {
        if (result.status() != NearestLandformSearch.Status.FOUND) {
            source.sendFailure(Component.literal(switch (result.status()) {
                case NOT_FOUND_IN_RADIUS -> observedDirectory ? "半径" + radius + "格内未登记此类观测点。" : "半径" + radius + "格内没有此类地貌。";
                case BUDGET_EXHAUSTED -> "搜索达到计算上限，尚未证明最近目标；未传送，可缩小半径或换位置。";
                case CANCELLED -> "已取消搜索。";
                default -> "搜索未完成。";
            }));
            return;
        }
        var target = result.target().orElseThrow();
        if (!teleport) {
            source.sendSuccess(() -> Component.literal(String.format(Locale.ROOT,
                    "最近地貌观测点：%.0f %.0f %.0f，水平距离%.1f格。",
                    target.x(), target.groundY(), target.z(), result.distance())), false);
            return;
        }
        TeleportResult moved = teleportToTarget(player, target);
        if (moved.moved()) source.sendSuccess(() -> Component.literal(String.format(Locale.ROOT,
                "已到达地貌上方安全落点：%.1f %.1f %.1f（目标水平距离%.1f格）。",
                moved.x(), moved.y(), moved.z(), result.distance())), false);
        else source.sendFailure(Component.literal(moved.message()));
    }

    /** Server-thread commit, shared with opt-in actual-world player regression. */
    public static TeleportResult teleportToTarget(ServerPlayer player, NearestLandformSearch.Target target) {
        return teleportToTarget(player, target, 96, (x, z) -> true);
    }

    private static TeleportResult teleportToTarget(ServerPlayer player, NearestLandformSearch.Target target,
                                                   int radius, java.util.function.BiPredicate<Integer, Integer> allowed) {
        ServerLevel level = player.level();
        Landing landing = landing(level, player, (int) Math.floor(target.x()), (int) Math.floor(target.z()), radius, allowed);
        if (landing == null) return new TeleportResult(false, "目标附近没有安全干燥落点，未传送。", player.getX(), player.getY(), player.getZ());
        return commitLanding(player, landing, allowed);
    }

    private static TeleportResult commitLanding(ServerPlayer player, Landing landing,
            java.util.function.BiPredicate<Integer, Integer> allowed) {
        ServerLevel level = player.level();
        var event = EventHooks.onEntityTeleportCommand(player, level, landing.x, landing.y, landing.z);
        if (event.isCanceled()) return new TeleportResult(false, "传送被其他模组取消。", player.getX(), player.getY(), player.getZ());
        double px = event.getTargetX(), py = event.getTargetY(), pz = event.getTargetZ();
        if (!Double.isFinite(px) || !Double.isFinite(pz) || !allowed.test((int) Math.floor(px), (int) Math.floor(pz))
                || !safe(level, player, px, py, pz))
            return new TeleportResult(false, "最终传送位置不安全（或被其他模组改动），未传送。", player.getX(), player.getY(), player.getZ());
        boolean success = player.teleportTo(level, px, py, pz, Set.of(), player.getYRot(), player.getXRot(), true);
        if (success) {
            player.setDeltaMovement(Vec3.ZERO);
            player.resetFallDistance();
            return new TeleportResult(true, "ok", px, py, pz);
        }
        return new TeleportResult(false, "传送没有完成。", player.getX(), player.getY(), player.getZ());
    }

    private static Landing landing(ServerLevel level, ServerPlayer player, int x, int z, int maxRadius,
                                   java.util.function.BiPredicate<Integer, Integer> allowed) {
        for (int radius = 0; radius <= maxRadius; radius += 4) for (int dz = -radius; dz <= radius; dz += 4) for (int dx = -radius; dx <= radius; dx += 4) {
            if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) continue;
            int px = x + dx, pz = z + dz;
            if (!allowed.test(px, pz)) continue;
            if (!level.getWorldBorder().isWithinBounds(new BlockPos(px, 0, pz))) continue;
            int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, px, pz);
            if (safe(level, player, px + .5, top + .05, pz + .5)) return new Landing(px + .5, top + .05, pz + .5);
        }
        return null;
    }

    private static boolean safe(ServerLevel level, ServerPlayer player, double x, double y, double z) {
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z) || y < level.getMinY() + 1 || y > level.getMaxY() - 2)
            return false;
        BlockPos feet = BlockPos.containing(x, y, z), below = feet.below();
        if (!level.getWorldBorder().isWithinBounds(feet)) return false;
        var floor = level.getBlockState(below);
        if (floor.is(Blocks.MAGMA_BLOCK) || floor.is(Blocks.CAMPFIRE) || floor.is(Blocks.SOUL_CAMPFIRE)
                || floor.is(Blocks.CACTUS) || floor.is(Blocks.POWDER_SNOW)) return false;
        return floor.isFaceSturdy(level, below, Direction.UP) && level.getBlockState(feet).isAir()
                && level.getBlockState(feet.above()).isAir()
                && level.noCollision(player, player.getBoundingBox().move(x - player.getX(), y - player.getY(), z - player.getZ()));
    }

    private static String canonicalLabel(String target) {
        return target.contains(":") ? target : "geolab:" + target;
    }

    private static boolean isNatural(HornPeakDensityFunction density) {
        return density != null && density.profile().startsWith(ScientificGenerationOptions.PROFILE_PREFIX)
                && ScientificGenerationOptions.fromProfile(density.profile()).isNatural();
    }

    private static Map<String, String> targetLabels(CommandSourceStack source, HornPeakDensityFunction density) {
        if (!isNatural(density)) return TARGETS;
        var bridge = density.requireScientificPublication();
        bridge.requireWorld(source.getLevel());
        return NaturalCommandCatalog.labels(ScientificGenerationOptions.fromProfile(density.profile()),
                NaturalExtensionRegistry.registry(), naturalDirectory.apply(bridge));
    }

    private static Map<String, String> targetLabels() {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("summit", "原生最终顶面峰顶（未认定角峰）");
        m.put("col", "原生顶面合并鞍部（未验证通行）");
        m.put("standing_water", "原生连续同水位积水");
        m.put("enclosed_water", "原生方块围合积水（未验证流体稳定）");
        m.put("bedrock_pool", "原生基岩底围合积水（未认定冰斗湖）");
        m.put("deposited_body", "原生已扣账连续沉积体");
        m.put("deposit_clay", "原生黏土代理沉积体");
        m.put("deposit_cobblestone", "原生圆石代理沉积体");
        m.put("deposit_andesite", "原生安山岩代理沉积体");
        m.put("deposit_coarse_dirt", "原生砂土代理沉积体");
        m.put("horn_symmetric", "近对称角峰");
        m.put("horn_asymmetric", "不等侧角峰");
        m.put("residual_polyhedral_peak", "残余多面角峰");
        m.put("tall_narrow_peak", "高窄角峰");
        m.put("low_stocky_peak", "矮壮角峰");
        m.put("double_peak", "同一峰冠的双峰");
        m.put("toothed_peak", "最终齿状峰冠");
        m.put("blocky_peak", "最终块化峰顶");
        m.put("residual_peak", "侵蚀后的残峰");
        m.put("truncated_peak", "削截峰顶");
        m.put("breached_peak", "被切穿的原峰冠");
        m.put("two_sided_ridge", "双侧陡残脊");
        m.put("one_sided_ridge", "单侧陡残脊");
        m.put("narrow_ridge", "窄残脊");
        m.put("wide_ridge", "宽残脊");
        m.put("branching_ridge", "实际多分支残脊");
        m.put("wide_col", "宽鞍部");
        m.put("narrow_pass", "窄垭口（未验证步行）");
        m.put("saddle_chain", "串联鞍部");
        m.put("ridge_breach", "实际脊线缺口");
        m.put("broken_ridge", "高脊已中断");
        m.put("toothed_ridge", "残脊齿列");
        m.put("blocky_ridge", "块化残脊");
        m.put("blunted_ridge", "钝化残脊");
        m.put("horn", "角峰区域");
        m.put("valley", "U形谷区域");
        m.put("ridge", "刃脊区域");
        m.put("debris", "岩屑堆积区域");
        m.put("lake", "冰斗湖区域");
        m.put("cirque", "冰斗");
        m.put("dry_cirque", "干冰斗");
        m.put("open_cirque", "开放排水冰斗");
        m.put("blunt_peak", "非角峰/钝化残峰");
        m.put("moraine", "冰碛堆积残留");
        m.put("roche_moutonnee", "羊背石式基岩丘");
        m.put("erratic", "冰川漂砾");
        m.put("lateral_moraine", "侧向冰碛残留带");
        m.put("ice_margin_moraine", "冰缘阶段残留堤");
        m.put("breached_moraine", "有开口的冰碛残堤");
        m.put("moraine_sequence", "多阶段退缩残堤组");
        m.put("till_cover", "冰碛物覆盖体");
        m.put("thin_till_cover", "薄层冰碛覆盖");
        m.put("patchy_till_cover", "片状冰碛覆盖");
        m.put("thick_till_cover", "厚层冰碛覆盖");
        m.put("truncated_spur", "截头山嘴／冰蚀削截面");
        m.put("wet_fracture", "静态含水裂隙");
        m.put("dry_fracture", "干裂隙");
        m.put("spring", "裂隙泉出口");
        m.put("no_subsurface_connection", "无地下联通对照");
        m.put("lake_ice", "指定湖冰");
        m.put("shore_ice", "岸边连片冰");
        m.put("lake_ice_patch", "开水包围的局部冰斑");
        String[] names = {"完整角峰", "偏斜角峰", "齿状峰顶", "肩部崩塌", "宽底槽谷", "岩槛阶梯谷", "悬谷支流", "部分填积谷",
                "碎石坡裙", "岩屑锥", "巨石崩塌堆积", "遗留岩屑舌", "窄刃脊", "分叉脊", "鞍部串联脊", "缺口脊",
                "淤填浅盆", "基岩冰斗湖", "加深盆地", "局部深槽"};
        var variants = AlpineRegionPlanner.Variant.values();
        for (int i = 0; i < variants.length; i++) m.put(variants[i].name().toLowerCase(Locale.ROOT), names[i]);
        return Collections.unmodifiableMap(m);
    }
}
