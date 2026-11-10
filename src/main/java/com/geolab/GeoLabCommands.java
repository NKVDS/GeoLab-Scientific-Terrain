package com.geolab;

import com.geolab.worldgen.AlpineRegionPlanner;
import com.geolab.worldgen.HornPeakDensityFunction;
import com.geolab.worldgen.ScientificGenerationBridge;
import com.geolab.worldgen.ScientificGenerationOptions;
import com.geolab.worldgen.catalog.NaturalCommandCatalog;
import com.geolab.worldgen.natural.NaturalExtensionRegistry;
import com.geolab.worldgen.v3.NearestLandformSearch;
import com.geolab.worldgen.v5.V5S1ChunkGenerator;
import com.geolab.worldgen.v5.V5S1DebrisFeatureWitness;
import com.geolab.worldgen.v5.V5S1DebrisCorridor;
import com.geolab.worldgen.v5.V5S1BlockMapper;
import com.geolab.worldgen.performance.PlanningCancellation;
import com.geolab.worldgen.v5.V5S1ObservationSearch;
import com.geolab.worldgen.v5.V5S1LiveObservation;
import com.geolab.worldgen.v5.V5S1WorldLifecycle;
import com.geolab.worldgen.v5.S2SeededAlpineChunkGenerator;
import com.geolab.worldgen.v5.S2LoadedColumnObservation;
import com.geolab.worldgen.v5.S2LoadedSurfaceSurvey;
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
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;

/** Bounded read-only plan search off the server thread; only final validation/TP touches chunks. */
public final class GeoLabCommands {
    private static final Map<String, String> TARGETS = targetLabels();
    private static volatile Function<ScientificGenerationBridge, NaturalCommandCatalog.Directory> naturalDirectory = bridge -> {
        throw new IllegalStateException("No independently observed natural detector directory is bound");
    };
    private static final ExecutorService SEARCH = Executors.newFixedThreadPool(2, task -> {
        Thread t = new Thread(task, "GeoLab-landform-search"); t.setDaemon(true); return t;
    });
    private record Pending(MinecraftServer server, ServerPlayer player, AtomicBoolean cancelled) {}
    private static final Map<UUID, Pending> PENDING = new ConcurrentHashMap<>();
    private record Landing(double x, double y, double z) {}
    public record TeleportResult(boolean moved,String message,double x,double y,double z){}
    private GeoLabCommands() {}

    /** Bind only a world/profile-specific observation directory; registration is not morphology evidence. */
    public static void bindNaturalDirectory(Function<ScientificGenerationBridge, NaturalCommandCatalog.Directory> provider) {
        naturalDirectory = java.util.Objects.requireNonNull(provider);
    }

    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("geolab")
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("inspect").executes(c -> inspectS2(c.getSource())))
                .then(Commands.literal("list").executes(c -> {
                    try {
                        if (c.getSource().getLevel().getChunkSource().getGenerator() instanceof S2SeededAlpineChunkGenerator) {
                            c.getSource().sendSuccess(() -> Component.literal("S2 高山高寒现场反馈：/geolab inspect\n"
                                    + "读取脚下已加载方块柱，并显示种子、生成版本及坐标供复现。\n附近表面观察点：/geolab observe alpine"), false);
                            return 1;
                        }
                        if (c.getSource().getLevel().getChunkSource().getGenerator() instanceof V5S1ChunkGenerator) {
                            var labels = V5S1ObservationSearch.LABELS;
                            c.getSource().sendSuccess(() -> Component.literal("V5 S1 冻结投影观测点候选：\n"
                                    + labels.entrySet().stream().map(e -> e.getKey() + " - " + e.getValue())
                                    .reduce((a, b) -> a + "\n" + b).orElse("")
                                    + "\n整条物源观察路线：/geolab observe corridor [radius]"), false);
                            return labels.size();
                        }
                        HornPeakDensityFunction density = density(c.getSource().getLevel());
                        Map<String, String> labels = targetLabels(c.getSource(), density);
                        String heading = isNatural(density)
                                ? Component.translatable("geolab.command.natural_directory").getString() : "GeoLab地貌：";
                        c.getSource().sendSuccess(() -> Component.literal(heading + "\n" + labels.entrySet().stream()
                                .map(e -> e.getKey()+" — "+e.getValue()).reduce((a,b)->a+"\n"+b).orElse("")), false);
                        return labels.size();
                    } catch (IllegalArgumentException | IllegalStateException unavailable) {
                        c.getSource().sendFailure(Component.translatable("geolab.command.natural_unavailable"));
                        return 0;
                    }
                }))
                .then(Commands.literal("cancel").executes(c -> {
                    Pending p=PENDING.get(c.getSource().getPlayerOrException().getUUID());
                    if(p!=null)p.cancelled.set(true);
                    c.getSource().sendSuccess(() -> Component.literal(p == null ? "No active search." : "Search cancelled."), false);
                    return p==null?0:1;
                }))
                .then(branch("locate", false)).then(branch("tp", true))
                .then(Commands.literal("observe")
                        .then(Commands.literal("alpine").executes(c -> surveyS2(c.getSource())))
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

    private static int surveyS2(CommandSourceStack source) throws CommandSyntaxException {
        var level = source.getLevel();
        var player = source.getPlayerOrException();
        if (!(level.getChunkSource().getGenerator() instanceof S2SeededAlpineChunkGenerator generator)
                || level.getHeight() != 384) {
            source.sendFailure(Component.literal("此观察命令用于普通高度的 S2 高山高寒世界。"));
            return 0;
        }
        var origin = player.blockPosition();
        if (Math.abs((long) origin.getX()) > 29_999_968 || Math.abs((long) origin.getZ()) > 29_999_968) {
            source.sendFailure(Component.literal("当前位置过于接近世界边界，未开始调查。"));
            return 0;
        }
        var result = S2LoadedSurfaceSurvey.survey(origin.getX(), origin.getZ(), (x, z) -> {
            var chunk = level.getChunkSource().getChunkNow(Math.floorDiv(x, 16), Math.floorDiv(z, 16));
            if (chunk == null) return null;
            return S2LoadedSurfaceSurvey.top(level.getMinY(), level.getMaxY(), y -> {
                var state = chunk.getBlockState(new BlockPos(x, y, z));
                return state.isAir() ? S2LoadedSurfaceSurvey.Kind.EMPTY
                        : state.is(Blocks.STONE) ? S2LoadedSurfaceSurvey.Kind.ROCK
                        : state.is(Blocks.GRAVEL) ? S2LoadedSurfaceSurvey.Kind.DEBRIS
                        : state.is(Blocks.SNOW) || state.is(Blocks.SNOW_BLOCK) ? S2LoadedSurfaceSurvey.Kind.SNOW
                        : S2LoadedSurfaceSurvey.Kind.OTHER;
            });
        });
        var text = new StringBuilder("S2 附近表面观察点：seed=").append(level.getSeed())
                .append("，model=").append(generator.model())
                .append("\n中心 ").append(origin.getX()).append(",").append(origin.getZ())
                .append("；±32米方窗，每8米采样；已加载=").append(result.loaded())
                .append("，未加载=").append(result.unavailable());
        for (var point : result.points()) {
            String label = switch (point.kind()) {
                case ROCK -> "石头裸露表面";
                case DEBRIS -> "砂砾表面";
                case SNOW -> "积雪表面";
                default -> throw new IllegalStateException("Unexpected observation kind");
            };
            text.append("\n").append(label).append("：").append(point.x()).append(' ')
                    .append(point.y()).append(' ').append(point.z()).append("（表面方块坐标）");
        }
        if (result.points().isEmpty()) text.append("\n本次采样没有找到对应表面。");
        text.append("\n仅为采样点中水平最近的现场表面，包含玩家改动；未验证步行通路、落脚安全或地貌成因。未找到不代表周围不存在。");
        source.sendSuccess(() -> Component.literal(text.toString()), false);
        return result.points().size();
    }

    /** A single loaded column costs at most 384 block reads; no history work or chunk ticket. */
    private static int inspectS2(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        ServerLevel level = source.getLevel();
        if (!(level.getChunkSource().getGenerator() instanceof S2SeededAlpineChunkGenerator generator)) {
            source.sendFailure(Component.literal("/geolab inspect 用于 S2 高山高寒世界。"));
            return 0;
        }
        BlockPos position = player.blockPosition();
        int x = position.getX(), z = position.getZ();
        var chunk = level.getChunkSource().getChunkNow(Math.floorDiv(x, 16), Math.floorDiv(z, 16));
        if (chunk == null) {
            source.sendFailure(Component.literal("当前位置区块尚未加载；本命令不会请求生成区块。"));
            return 0;
        }
        if (level.getHeight() != generator.getGenDepth()) {
            source.sendFailure(Component.literal("当前维度高度与 S2 生成器不匹配，未读取地形。"));
            return 0;
        }
        var observed = S2LoadedColumnObservation.read(level.getMinY(), level.getMaxY(), y -> {
            var state = chunk.getBlockState(new BlockPos(x, y, z));
            var material = state.isAir() ? S2LoadedColumnObservation.Material.AIR
                    : state.is(Blocks.STONE) ? S2LoadedColumnObservation.Material.STONE
                    : state.is(Blocks.GRAVEL) ? S2LoadedColumnObservation.Material.GRAVEL
                    : state.is(Blocks.SNOW_BLOCK) ? S2LoadedColumnObservation.Material.SNOW_BLOCK
                    : state.is(Blocks.SNOW) ? S2LoadedColumnObservation.Material.SNOW_LAYER
                    : S2LoadedColumnObservation.Material.OTHER;
            return new S2LoadedColumnObservation.Block(material,
                    state.is(Blocks.SNOW) ? state.getValue(SnowLayerBlock.LAYERS) : 0, state.toString());
        });
        String top = observed.topY().isPresent() ? Integer.toString(observed.topY().getAsInt()) : "无非空气方块";
        String text = String.format(Locale.ROOT,
                "S2 现场反馈：seed=%d，model=%s\n位置=%d %d %d；实际最高方块 Y=%s，%s\n"
                        + "全柱统计：石头=%d，砂砾=%d，雪块=%d，雪层合计=%d/8，其他方块=%d；雪厚合计=%.3f 米。\n"
                        + "仅读取当前已加载方块，包含玩家改动；未重算初始生成，不判定冰川、奇观或 3:2。",
                level.getSeed(), generator.model(), x, position.getY(), z, top, observed.topDescription(),
                observed.stoneBlocks(), observed.gravelBlocks(), observed.snowBlocks(),
                observed.snowLayerEighths(), observed.otherBlocks(), observed.snowMetres());
        source.sendSuccess(() -> Component.literal(text), false);
        return 1;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> branch(String name, boolean teleport) {
        // Brigadier builders are mutable: never reuse the same argument builder
        // between locate and tp, or their execution callbacks overwrite each other.
        return Commands.literal(name).then(Commands.argument("target", StringArgumentType.word())
                .suggests((c,b)-> {
                    try {
                        if (c.getSource().getLevel().getChunkSource().getGenerator() instanceof V5S1ChunkGenerator)
                            return SharedSuggestionProvider.suggest(V5S1ObservationSearch.LABELS.keySet(), b);
                        return SharedSuggestionProvider.suggest(targetLabels(c.getSource(), density(c.getSource().getLevel())).keySet(), b);
                    } catch (IllegalArgumentException | IllegalStateException unavailable) {
                        return SharedSuggestionProvider.suggest(List.<String>of(), b);
                    }
                })
                .executes(c->begin(c,0,teleport))
                .then(Commands.argument("radius",IntegerArgumentType.integer(1,32768))
                        .executes(c->begin(c,IntegerArgumentType.getInteger(c,"radius"),teleport))));
    }

    private static int begin(CommandContext<CommandSourceStack> context, int radius, boolean teleport) throws CommandSyntaxException {
        CommandSourceStack source=context.getSource();
        ServerPlayer player=source.getPlayerOrException();
        String text=StringArgumentType.getString(context,"target").toLowerCase(Locale.ROOT);
        ServerLevel level=source.getLevel();
        if (level.getChunkSource().getGenerator() instanceof V5S1ChunkGenerator generator)
            return beginV5(source, player, level, generator, text, radius, teleport);
        HornPeakDensityFunction density=density(level);
        final String target;
        final Map<String, String> labels;
        try {
            target=isNatural(density)?canonicalLabel(text):text.startsWith("geolab:")?text.substring(7):text;
            labels = targetLabels(source, density);
        } catch (IllegalArgumentException | IllegalStateException unavailable) {
            source.sendFailure(Component.translatable("geolab.command.natural_unavailable"));
            return 0;
        }
        if(!labels.containsKey(target)) { source.sendFailure(Component.literal("未知地貌，请用 /geolab list 或Tab补全。")); return 0; }
        if(density==null || (density.terrain()==null&&density.scientific()==null
                && density.generationRevision()!=ScientificGenerationBridge.GENERATION_REVISION)) {
            source.sendFailure(Component.literal("当前维度没有GeoLab地形生成器。")); return 0;
        }
        if(density.generationRevision()==ScientificGenerationBridge.GENERATION_REVISION) {
            try {
                density.requireScientificPublication().requireWorld(level);
                density.requireScientificPublication().requireSearchLabel(canonicalLabel(target));
            }
            catch(IllegalArgumentException | IllegalStateException blocked) {
                source.sendFailure(Component.literal("原生地形目录尚不可用："+blocked.getMessage())); return 0;
            }
        }
        double x=source.getPosition().x,z=source.getPosition().z;
        final int searchRadius;
        try {
            searchRadius = radius != 0 ? radius : density.generationRevision()==ScientificGenerationBridge.GENERATION_REVISION
                    ? density.requireScientificPublication().defaultSearchRadius(x,z,8192,canonicalLabel(target)) : 8192;
        } catch(IllegalArgumentException | IllegalStateException blocked) {
            source.sendFailure(Component.literal("原生地形目录尚不可用："+blocked.getMessage())); return 0;
        }
        if(searchRadius<1) { source.sendFailure(Component.literal("当前位置没有完整的已观测搜索范围，未传送。")); return 0; }
        MinecraftServer server=source.getServer();
        Pending pending=new Pending(server,player,new AtomicBoolean());
        if(PENDING.size()>=8 || PENDING.putIfAbsent(player.getUUID(),pending)!=null) {
            source.sendFailure(Component.literal("已有搜索尚未结束，或服务器搜索队列已满。可用 /geolab cancel。")); return 0;
        }
        source.sendSuccess(()->Component.literal("正在查找最近的 "+labels.get(target)+"（半径"+searchRadius+"格，不生成沿途区块）……"),false);
        SEARCH.execute(()->{
            try {
                NearestLandformSearch.Result result=find(density,x,z,target,searchRadius,pending.cancelled);
                server.execute(()->{
                    try {
                        if(pending.cancelled.get() || server.getPlayerList().getPlayer(player.getUUID())!=player || player.level()!=level) return;
                        if(density.generationRevision()==ScientificGenerationBridge.GENERATION_REVISION) {
                            // An async search result is not authorization after revocation.
                            var bridge=density.requireScientificPublication();
                            bridge.requireWorld(level); bridge.observations();
                            if (isNatural(density) && !targetLabels(source, density).containsKey(target))
                                throw new IllegalStateException("Natural detector criterion was revoked");
                        }
                        finish(source,player,level,result,teleport,searchRadius,
                                density.generationRevision()==ScientificGenerationBridge.GENERATION_REVISION);
                    } catch(IllegalArgumentException | IllegalStateException revoked) {
                        source.sendFailure(Component.literal("地形批准或观测范围已失效，未传送："+revoked.getMessage()));
                    } finally { PENDING.remove(player.getUUID(),pending); }
                });
            } catch(Throwable error) {
                GeoLab.LOGGER.error("GeoLab bounded search failed target={} at={},{}",target,x,z,error);
                server.execute(()->{
                    PENDING.remove(player.getUUID(),pending);
                    if(!pending.cancelled.get())source.sendFailure(Component.literal("地貌搜索失败，未传送；请查看日志中的原因。"));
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
                    } finally { PENDING.remove(player.getUUID(), pending); }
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
            source.sendFailure(Component.literal("当前世界没有身份匹配的 V5 场景，无法准备物源观察路线。"));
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
                            // Rebuild the source so an OP revocation during preparation
                            // cannot reuse the invocation's captured permission snapshot.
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
                        } finally { PENDING.remove(player.getUUID(), pending); }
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
        PENDING.entrySet().removeIf(e->{if(e.getValue().server==event.getServer()){e.getValue().cancelled.set(true);return true;}return false;});
    }

    public static HornPeakDensityFunction density(ServerLevel level) {
        HornPeakDensityFunction[] result={null};
        level.getChunkSource().randomState().router().finalDensity().mapAll(new DensityFunction.Visitor(){
            @Override public DensityFunction apply(DensityFunction f){if(f instanceof HornPeakDensityFunction h)result[0]=h;return f;}
        });
        return result[0];
    }

    /** Uses the exact bound runtime planner, never a new planner with a different seed fingerprint/profile. */
    public static NearestLandformSearch.Result find(HornPeakDensityFunction density,double x,double z,String target,int radius,AtomicBoolean cancel) {
        if(density.generationRevision()==ScientificGenerationBridge.GENERATION_REVISION)
            return density.requireScientificPublication().search(
                    new NearestLandformSearch.Query(x,z,radius,canonicalLabel(target),4096),cancel::get);
        NearestLandformSearch search=new NearestLandformSearch(AlpineRegionPlanner.REGION_SIZE);
        String label=canonicalLabel(target);
        return search.search(new NearestLandformSearch.Query(x,z,radius,label,4096),cell->{
            if(density.scientific()!=null){
                List<NearestLandformSearch.Target> found=new ArrayList<>();
                // A cross-region object is indexed by its actual observation
                // anchor, not its owner. Complete owner support is one-cell halo.
                for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++) {
                    if(!density.scientific().containsSite(cell.x()+dx,cell.z()+dz))continue;
                    for(var object:density.scientific().targets(cell.x()+dx,cell.z()+dz))
                        if(search.index(object.x(),object.z()).equals(cell))found.add(object);
                }
                return found;
            }
            AlpineRegionPlanner.Plan plan=density.terrain().planner().plan(cell.x(),cell.z());
            List<NearestLandformSearch.Target> result=new ArrayList<>();
            AlpineRegionPlanner.Kind kind=anchorKind(plan.variant().family());
            AlpineRegionPlanner.Event anchor=plan.events(kind).stream().findFirst().orElse(null);
            if(anchor==null)return result;
            double px=(anchor.start().x()+anchor.end().x())*.5,pz=(anchor.start().z()+anchor.end().z())*.5;
            int bx=(int)Math.floor(px),bz=(int)Math.floor(pz);
            var actual=density.column(bx,bz);
            if(plan.variant().family()==AlpineRegionPlanner.Family.LAKE&&!actual.hasWater())return result;
            Set<String> labels=Set.of("geolab:"+plan.variant().name().toLowerCase(Locale.ROOT),"geolab:"+plan.variant().family().name().toLowerCase(Locale.ROOT));
            result.add(new NearestLandformSearch.Target("geolab:region/"+cell.x()+"/"+cell.z(),labels,px,actual.surface(),pz,
                    AlpineRegionPlanner.mix(((long)cell.x()<<32)^(cell.z()&0xffffffffL)^plan.variant().name().hashCode())));
            return result;
        },cancel::get);
    }

    private static AlpineRegionPlanner.Kind anchorKind(AlpineRegionPlanner.Family family) {
        return switch(family){case LAKE->AlpineRegionPlanner.Kind.LAKE_BASIN;case VALLEY->AlpineRegionPlanner.Kind.VALLEY;
            case DEBRIS->AlpineRegionPlanner.Kind.DEBRIS_DEPOSIT;case HORN,RIDGE->AlpineRegionPlanner.Kind.CREST;};
    }

    private static void finish(CommandSourceStack source,ServerPlayer player,ServerLevel level,NearestLandformSearch.Result result,boolean teleport,int radius,boolean observedDirectory) {
        if(result.status()!=NearestLandformSearch.Status.FOUND){
            source.sendFailure(Component.literal(switch(result.status()){
                case NOT_FOUND_IN_RADIUS->observedDirectory ? "半径"+radius+"格内未登记此类观测点。" : "半径"+radius+"格内没有此类地貌。";
                case BUDGET_EXHAUSTED->"搜索达到计算上限，尚未证明最近目标；未传送，可缩小半径或换位置。";
                case CANCELLED->"已取消搜索。";default->"搜索未完成。";}));return;
        }
        var target=result.target().orElseThrow();
        if(!teleport){source.sendSuccess(()->Component.literal(String.format(Locale.ROOT,"最近地貌观测点：%.0f %.0f %.0f，水平距离%.1f格。",target.x(),target.groundY(),target.z(),result.distance())),false);return;}
        TeleportResult moved=teleportToTarget(player,target);
        if(moved.moved())source.sendSuccess(()->Component.literal(String.format(Locale.ROOT,"已到达地貌上方安全落点：%.1f %.1f %.1f（目标水平距离%.1f格）。",moved.x(),moved.y(),moved.z(),result.distance())),false);
        else source.sendFailure(Component.literal(moved.message()));
    }

    /** Server-thread commit, shared with opt-in actual-world player regression. */
    public static TeleportResult teleportToTarget(ServerPlayer player,NearestLandformSearch.Target target){
        return teleportToTarget(player, target, 96, (x, z) -> true);
    }

    private static TeleportResult teleportToTarget(ServerPlayer player, NearestLandformSearch.Target target,
                                                   int radius, java.util.function.BiPredicate<Integer, Integer> allowed) {
        ServerLevel level=player.level();
        Landing landing=landing(level,player,(int)Math.floor(target.x()),(int)Math.floor(target.z()),radius,allowed);
        if(landing==null)return new TeleportResult(false,"目标附近没有安全干燥落点，未传送。",player.getX(),player.getY(),player.getZ());
        var event=EventHooks.onEntityTeleportCommand(player,level,landing.x,landing.y,landing.z);
        if(event.isCanceled())return new TeleportResult(false,"传送被其他模组取消。",player.getX(),player.getY(),player.getZ());
        double px=event.getTargetX(),py=event.getTargetY(),pz=event.getTargetZ();
        if(!Double.isFinite(px) || !Double.isFinite(pz) || !allowed.test((int)Math.floor(px),(int)Math.floor(pz))
                || !safe(level,player,px,py,pz))return new TeleportResult(false,"最终传送位置不安全（或被其他模组改动），未传送。",player.getX(),player.getY(),player.getZ());
        boolean success=player.teleportTo(level,px,py,pz,Set.of(),player.getYRot(),player.getXRot(),true);
        if(success){player.setDeltaMovement(Vec3.ZERO);player.resetFallDistance();
            return new TeleportResult(true,"ok",px,py,pz);
        }
        return new TeleportResult(false,"传送没有完成。",player.getX(),player.getY(),player.getZ());
    }

    private static Landing landing(ServerLevel level,ServerPlayer player,int x,int z,int maxRadius,
                                   java.util.function.BiPredicate<Integer,Integer> allowed){
        // Near the target, not a high-air teleport or a newly built platform.
        for(int radius=0;radius<=maxRadius;radius+=4)for(int dz=-radius;dz<=radius;dz+=4)for(int dx=-radius;dx<=radius;dx+=4){
            if(Math.max(Math.abs(dx),Math.abs(dz))!=radius)continue;
            int px=x+dx,pz=z+dz;
            if(!allowed.test(px,pz))continue;
            if(!level.getWorldBorder().isWithinBounds(new BlockPos(px,0,pz)))continue;
            int top=level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,px,pz);
            if(safe(level,player,px+.5,top+.05,pz+.5))return new Landing(px+.5,top+.05,pz+.5);
        }
        return null;
    }
    private static boolean safe(ServerLevel level,ServerPlayer player,double x,double y,double z){
        if(!Double.isFinite(x)||!Double.isFinite(y)||!Double.isFinite(z)||y<level.getMinY()+1||y>level.getMaxY()-2)return false;
        BlockPos feet=BlockPos.containing(x,y,z),below=feet.below();
        if(!level.getWorldBorder().isWithinBounds(feet))return false;
        var floor=level.getBlockState(below);
        if(floor.is(Blocks.MAGMA_BLOCK)||floor.is(Blocks.CAMPFIRE)||floor.is(Blocks.SOUL_CAMPFIRE)||floor.is(Blocks.CACTUS)||floor.is(Blocks.POWDER_SNOW))return false;
        return floor.isFaceSturdy(level,below,Direction.UP)&&level.getBlockState(feet).isAir()&&level.getBlockState(feet.above()).isAir()
                &&level.noCollision(player,player.getBoundingBox().move(x-player.getX(),y-player.getY(),z-player.getZ()));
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

    private static Map<String,String> targetLabels(){
        Map<String,String> m=new LinkedHashMap<>();
        m.put("summit","原生最终顶面峰顶（未认定角峰）");m.put("col","原生顶面合并鞍部（未验证通行）");
        m.put("standing_water","原生连续同水位积水");m.put("enclosed_water","原生方块围合积水（未验证流体稳定）");
        m.put("bedrock_pool","原生基岩底围合积水（未认定冰斗湖）");m.put("deposited_body","原生已扣账连续沉积体");
        m.put("deposit_clay","原生黏土代理沉积体");m.put("deposit_cobblestone","原生圆石代理沉积体");
        m.put("deposit_andesite","原生安山岩代理沉积体");m.put("deposit_coarse_dirt","原生砂土代理沉积体");
        m.put("horn_symmetric","近对称角峰");m.put("horn_asymmetric","不等侧角峰");
        m.put("residual_polyhedral_peak","残余多面角峰");m.put("tall_narrow_peak","高窄角峰");m.put("low_stocky_peak","矮壮角峰");
        m.put("double_peak","同一峰冠的双峰");m.put("toothed_peak","最终齿状峰冠");m.put("blocky_peak","最终块化峰顶");
        m.put("residual_peak","侵蚀后的残峰");m.put("truncated_peak","削截峰顶");m.put("breached_peak","被切穿的原峰冠");
        m.put("two_sided_ridge","双侧陡残脊");m.put("one_sided_ridge","单侧陡残脊");
        m.put("narrow_ridge","窄残脊");m.put("wide_ridge","宽残脊");m.put("branching_ridge","实际多分支残脊");
        m.put("wide_col","宽鞍部");m.put("narrow_pass","窄垭口（未验证步行）");m.put("saddle_chain","串联鞍部");
        m.put("ridge_breach","实际脊线缺口");m.put("broken_ridge","高脊已中断");
        m.put("toothed_ridge","残脊齿列");m.put("blocky_ridge","块化残脊");m.put("blunted_ridge","钝化残脊");
        m.put("horn","角峰区域");m.put("valley","U形谷区域");m.put("ridge","刃脊区域");m.put("debris","岩屑堆积区域");m.put("lake","冰斗湖区域");
        m.put("cirque","冰斗");m.put("dry_cirque","干冰斗");m.put("open_cirque","开放排水冰斗");m.put("blunt_peak","非角峰/钝化残峰");
        m.put("moraine","冰碛堆积残留");m.put("roche_moutonnee","羊背石式基岩丘");m.put("erratic","冰川漂砾");
        m.put("lateral_moraine","侧向冰碛残留带");m.put("ice_margin_moraine","冰缘阶段残留堤");
        m.put("breached_moraine","有开口的冰碛残堤");m.put("moraine_sequence","多阶段退缩残堤组");
        m.put("till_cover","冰碛物覆盖体");m.put("thin_till_cover","薄层冰碛覆盖");
        m.put("patchy_till_cover","片状冰碛覆盖");m.put("thick_till_cover","厚层冰碛覆盖");
        m.put("truncated_spur","截头山嘴／冰蚀削截面");
        m.put("wet_fracture","静态含水裂隙");m.put("dry_fracture","干裂隙");m.put("spring","裂隙泉出口");m.put("no_subsurface_connection","无地下联通对照");
        m.put("lake_ice","指定湖冰");m.put("shore_ice","岸边连片冰");m.put("lake_ice_patch","开水包围的局部冰斑");
        String[] names={"完整角峰","偏斜角峰","齿状峰顶","肩部崩塌","宽底槽谷","岩槛阶梯谷","悬谷支流","部分填积谷","碎石坡裙","岩屑锥","巨石崩塌堆积","遗留岩屑舌","窄刃脊","分叉脊","鞍部串联脊","缺口脊","淤填浅盆","基岩冰斗湖","加深盆地","局部深槽"};
        var variants=AlpineRegionPlanner.Variant.values();for(int i=0;i<variants.length;i++)m.put(variants[i].name().toLowerCase(Locale.ROOT),names[i]);
        return Collections.unmodifiableMap(m);
    }
}
