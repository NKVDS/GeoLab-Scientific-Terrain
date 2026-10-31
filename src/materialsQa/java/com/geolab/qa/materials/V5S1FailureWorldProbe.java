package com.geolab.qa.materials;

import com.geolab.GeoLab;
import com.geolab.worldgen.natural.SparseLandscapeEvolution;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.NodeState;
import com.geolab.worldgen.v5.V5S1ChunkGenerator;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Map;
import java.util.TreeSet;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/** QA observation assumption: well-mixed passive failure-origin scalar, not voxel-exclusive provenance. */
final class V5S1FailureWorldProbe {
    record Result(String sitesSha256, int sources, int receivers, int omissions, int alteredSourceRejections,
                  int alteredReceiverRejections, double released, double retained, double mobile,
                  double exported, double remainder,
                  double maximumSedimentResidual, double maximumOriginResidual, int releaseOrigins,
                  int receiverOrigins, int originReceiverPairs, String strongControlFingerprint,
                  String sourceTp, String receiverTp) {}
    private record Site(String role, String originId, NodeState node, NodeState before, NodeState counterfactual,
                        int x, int z, double failureSolid) {}

    private V5S1FailureWorldProbe() {}

    static Result run(ServerLevel level, V5S1ChunkGenerator generator, Path root, boolean reopen) throws Exception {
        assertTracerReplayContract();
        var scene = generator.requireScene();
        if (scene.request().seed() != 73) throw new IllegalStateException("Failure native probe is bounded to delivery seed 73");
        var history = scene.history();
        int failureIndex = failureEpochIndex(history.history());
        var failureEpoch = history.history().get(failureIndex);
        var terminal = history.history().getLast();
        var before = new TreeMap<String, NodeState>();
        var sediment = new HashMap<String, Double>();
        var mobile = new HashMap<String, Double>();
        var sedimentTracer = new TreeMap<String, TreeMap<String, Double>>();
        var mobileTracer = new TreeMap<String, TreeMap<String, Double>>();
        var failureReleaseBySource = new TreeMap<String, Double>();
        var postBedrockCutByNode = new TreeMap<String, Double>();
        var finalSedimentByOrigin = new TreeMap<String, Double>();
        var finalMobileByOrigin = new TreeMap<String, Double>();
        var exportByOrigin = new TreeMap<String, Double>();
        var exportedByPort = new TreeMap<String, Double>();
        failureEpoch.before().forEach(n -> {
            before.put(n.id(), n);
            sediment.put(n.id(), n.sedimentSolidCubicMetres());
            mobile.put(n.id(), n.mobileSolidCubicMetres());
            sedimentTracer.put(n.id(), new TreeMap<>());
            mobileTracer.put(n.id(), new TreeMap<>());
        });
        double released = 0;
        int transferCount = 0;
        for (var transfer : history.transfers()) {
            if (!isFromEpoch(history.history(), failureIndex, transfer.epochId())) continue;
            transferCount++;
            double volume = transfer.solidCubicMetres();
            String donor = transfer.fromId(), receiver = transfer.toId();
            switch (transfer.kind()) {
                case BEDROCK_SLOPE_FAILURE -> {
                    requireNode(sediment, receiver, transfer.kind());
                    sediment.merge(receiver, volume, Double::sum);
                    sedimentTracer.get(receiver).merge(donor, volume, Double::sum);
                    failureReleaseBySource.merge(donor, volume, Double::sum);
                    released += volume;
                }
                case TALUS, HILLSLOPE -> {
                    requireNode(sediment, donor, transfer.kind());
                    requireNode(sediment, receiver, transfer.kind());
                    double stock = sediment.get(donor);
                    moveTotal(sediment, donor, receiver, volume, transfer.kind());
                    moveTagged(sedimentTracer, donor, sedimentTracer, receiver, volume, stock, transfer.kind(),
                            transfer.epochId(), transfer.step());
                }
                case REGOLITH_PRODUCTION -> {
                    String destination = nodeId(receiver);
                    requireNode(sediment, destination, transfer.kind());
                    sediment.merge(destination, volume, Double::sum);
                    if (epochIndex(history.history(), transfer.epochId()) > failureIndex)
                        postBedrockCutByNode.merge(destination, volume, Double::sum);
                }
                case BEDROCK_DETACHMENT -> {
                    String source = nodeId(donor);
                    String destination = nodeId(receiver);
                    requireNode(mobile, destination, transfer.kind());
                    mobile.merge(destination, volume, Double::sum);
                    if (epochIndex(history.history(), transfer.epochId()) > failureIndex)
                        postBedrockCutByNode.merge(source, volume, Double::sum);
                }
                case SEDIMENT_ENTRAINMENT -> {
                    String source = nodeId(donor), destination = nodeId(receiver);
                    requireNode(sediment, source, transfer.kind());
                    requireNode(mobile, destination, transfer.kind());
                    double stock = sediment.get(source);
                    moveTagged(sedimentTracer, source, mobileTracer, destination, volume, stock, transfer.kind(),
                            transfer.epochId(), transfer.step());
                    moveTotal(sediment, source, null, volume, transfer.kind());
                    mobile.merge(destination, volume, Double::sum);
                }
                case STREAM_TRANSPORT -> {
                    String source = nodeId(donor), destination = nodeId(receiver);
                    requireNode(mobile, source, transfer.kind());
                    requireNode(mobile, destination, transfer.kind());
                    double stock = mobile.get(source);
                    moveTotal(mobile, source, destination, volume, transfer.kind());
                    moveTagged(mobileTracer, source, mobileTracer, destination, volume, stock, transfer.kind(),
                            transfer.epochId(), transfer.step());
                }
                case DEPOSITION -> {
                    String source = nodeId(donor), destination = nodeId(receiver);
                    requireNode(mobile, source, transfer.kind());
                    requireNode(sediment, destination, transfer.kind());
                    double stock = mobile.get(source);
                    moveTagged(mobileTracer, source, sedimentTracer, destination, volume, stock, transfer.kind(),
                            transfer.epochId(), transfer.step());
                    debit(mobile, source, volume, transfer.kind());
                    sediment.merge(destination, volume, Double::sum);
                }
                case BOUNDARY_EXPORT -> {
                    String source = nodeId(donor);
                    requireNode(mobile, source, transfer.kind());
                    double stock = mobile.get(source);
                    moveTotal(mobile, source, null, volume, transfer.kind());
                    moveTaggedToExport(mobileTracer, source, volume, stock, exportByOrigin, transfer.kind());
                    exportedByPort.merge(receiver, volume, Double::sum);
                }
                case BOUNDARY_IMPORT -> throw new IllegalStateException("Failure tracer cannot accept external solid import");
            }
        }
        double retained = 0, mobileTotal = 0, maximumResidual = 0;
        for (var node : terminal.after()) {
            double actual = node.sedimentSolidCubicMetres(), replay = sediment.get(node.id());
            double actualMobile = node.mobileSolidCubicMetres(), replayMobile = mobile.get(node.id());
            double origin = sum(sedimentTracer.get(node.id())), mobileOrigin = sum(mobileTracer.get(node.id()));
            double residual = Math.max(Math.abs(actual - replay), Math.abs(actualMobile - replayMobile));
            maximumResidual = Math.max(maximumResidual, residual);
            if (residual > tolerance(Math.max(actual, actualMobile)) || origin < -tolerance(actual)
                    || origin > actual + tolerance(actual) || mobileOrigin < -tolerance(actualMobile)
                    || mobileOrigin > actualMobile + tolerance(actualMobile))
                throw new IllegalStateException("Failure tracer fails final sediment/mobile closure: " + node.id());
            sedimentTracer.get(node.id()).forEach((id, solid) -> finalSedimentByOrigin.merge(id, solid, Double::sum));
            mobileTracer.get(node.id()).forEach((id, solid) -> finalMobileByOrigin.merge(id, solid, Double::sum));
            retained += origin;
            mobileTotal += mobileOrigin;
            double failureCut = (nodeAt(failureEpoch.before(), node.id()).bedrockYMetres()
                    - nodeAt(failureEpoch.after(), node.id()).bedrockYMetres())
                    * node.areaSquareMetres();
            if (Math.abs(failureCut - failureReleaseBySource.getOrDefault(node.id(), 0.0)) > tolerance(failureCut))
                throw new IllegalStateException("Failure-epoch source cut does not equal its release: " + node.id());
            double laterCut = (nodeAt(failureEpoch.after(), node.id()).bedrockYMetres()
                    - node.bedrockYMetres()) * node.areaSquareMetres();
            if (Math.abs(laterCut - postBedrockCutByNode.getOrDefault(node.id(), 0.0)) > tolerance(laterCut))
                throw new IllegalStateException("Post-failure bedrock cut does not equal untagged detachment/regolith: " + node.id());
            double totalCut = (nodeAt(failureEpoch.before(), node.id()).bedrockYMetres()
                    - node.bedrockYMetres()) * node.areaSquareMetres();
            double accountedCut = failureReleaseBySource.getOrDefault(node.id(), 0.0) + laterCut;
            if (Math.abs(totalCut - accountedCut) > tolerance(totalCut))
                throw new IllegalStateException("Failure plus post-failure bedrock cuts do not equal total source lowering: " + node.id());
        }
        double maximumOriginResidual = 0;
        var sourceCut = failureReleaseBySource;
        for (var origin : sourceCut.entrySet()) {
            double exportedOrigin = exportByOrigin.getOrDefault(origin.getKey(), 0.0);
            double residual = Math.abs(origin.getValue() - finalSedimentByOrigin.getOrDefault(origin.getKey(), 0.0)
                    - finalMobileByOrigin.getOrDefault(origin.getKey(), 0.0) - exportedOrigin);
            maximumOriginResidual = Math.max(maximumOriginResidual, residual);
            if (residual > tolerance(origin.getValue()))
                throw new IllegalStateException("Whole-suffix tracer loses individual failure origin: " + origin.getKey());
        }
        double exported = exportByOrigin.values().stream().mapToDouble(Double::doubleValue).sum();
        double remainder = released - retained - mobileTotal - exported;
        if (Math.abs(remainder) > tolerance(released))
            throw new IllegalStateException("Whole-suffix failure tracer does not close to retained + mobile + export");
        var counter = V5S1FailureCounterfactual.withoutFailure(scene);
        var strong = V5S1FailureCounterfactual.withStrongControl(scene);
        if (!counter.history().getLast().after().equals(strong.history().getLast().after()))
            throw new IllegalStateException("Strong no-release control differs from same-prefix no-failure state");
        var sources = new ArrayList<Site>();
        var receivers = new ArrayList<Site>();
        int omissions = 0;
        var rows = new StringBuilder("# assumption=well-mixed-passive-per-source-failure-origin;not-voxel-exclusive;not-calibrated-cone\n")
                .append("# history=").append(scene.fingerprint()).append(" counterfactual=").append(counter.fingerprint()).append('\n')
                .append("# strong_control=").append(strong.fingerprint()).append(" strong_control_releases=0 exact_prefailure_prefix=true no_failure_equal_strong_final=true\n")
                .append("# released=").append(released).append(" retained=").append(retained).append(" mobile=").append(mobileTotal)
                .append(" exported=").append(exported).append(" remainder=").append(remainder)
                .append(" maximum_sediment_residual=").append(maximumResidual).append(" maximum_origin_residual=").append(maximumOriginResidual)
                .append(" actual_release_origins=").append(sourceCut.size()).append(" transfers=").append(transferCount).append('\n');
        sourceCut.forEach((id, volume) -> rows.append("# origin=").append(id).append(" released=").append(volume)
                .append(" retained=").append(finalSedimentByOrigin.getOrDefault(id, 0.0))
                .append(" mobile=").append(finalMobileByOrigin.getOrDefault(id, 0.0))
                .append(" exported=").append(exportByOrigin.getOrDefault(id, 0.0))
                .append(" residual=").append(volume - finalSedimentByOrigin.getOrDefault(id, 0.0)
                        - finalMobileByOrigin.getOrDefault(id, 0.0) - exportByOrigin.getOrDefault(id, 0.0)).append('\n'));
        rows.append("role\torigin_source\tnode\tworld_x\tsurface_y\tworld_z\tfailure_origin_solid_m3\tbefore_rock_y\tafter_rock_y\tno_failure_surface_y\tactual_surface_y\tsurface_without_this_origin_y\tobservation\n");
        int offsetX = (int) ((scene.request().width() - 1) * scene.request().cellSizeMetres()) / 2;
        int offsetZ = (int) ((scene.request().depth() - 1) * scene.request().cellSizeMetres()) / 2;
        for (var node : terminal.after()) {
            boolean source = sourceCut.getOrDefault(node.id(), 0.0) > 0;
            boolean receiver = sum(sedimentTracer.get(node.id())) > 0;
            if (!source && !receiver) continue;
            var noFailure = counter.node(node.id());
            String omission = node.xMetres() != Math.rint(node.xMetres()) || node.zMetres() != Math.rint(node.zMetres()) ? "noninteger_node" : null;
            int x = (int) node.xMetres() - offsetX, z = (int) node.zMetres() - offsetZ;
            if (omission == null && !level.getWorldBorder().isWithinBounds(new BlockPos(x, 0, z))) omission = "outside_world_border";
            if (source) {
                var site = new Site("source", node.id(), node, before.get(node.id()), noFailure, x, z, sourceCut.get(node.id()));
                String reason = omission != null ? omission : Math.floor(node.bedrockYMetres()) >= Math.floor(noFailure.bedrockYMetres())
                        ? "subvoxel_bedrock_cut" : Math.floor(node.surfaceYMetres()) >= Math.floor(noFailure.surfaceYMetres())
                        ? "no_visible_counterfactual_source_lowering" : null;
                if (reason == null) { sources.add(site); append(rows, site, "model_visible_source_candidate"); }
                else { append(rows, site, reason); omissions++; }
            }
            if (receiver) {
                for (var origin : sedimentTracer.get(node.id()).entrySet()) {
                if (origin.getValue() <= tolerance(sourceCut.get(origin.getKey()))) continue;
                var site = new Site("receiver", origin.getKey(), node, before.get(node.id()), noFailure, x, z, origin.getValue());
                String reason = omission != null ? omission : Math.floor(node.surfaceYMetres()) <= Math.floor(noFailure.surfaceYMetres())
                        || Math.floor(node.surfaceYMetres()) <= Math.floor(node.bedrockYMetres()) ? "no_visible_counterfactual_deposit"
                        : node.id().equals(origin.getKey()) ? "not_downstream_of_this_source"
                        : Math.floor(node.surfaceYMetres()) <= Math.floor(surfaceWithoutOrigin(site))
                        ? "this_origin_has_no_voxel_visible_thickness" : null;
                if (reason == null) { receivers.add(site); append(rows, site, "model_visible_retained_origin_candidate"); }
                else { append(rows, site, reason); omissions++; }
                }
            }
        }
        var provenSources = new ArrayList<Site>();
        var provenReceivers = new TreeMap<String, Site>();
        var provenPairs = new ArrayList<Site>();
        var receiverOrigins = new TreeSet<String>();
        var sourceCoordinates = new TreeSet<String>();
        for (var source : sources) {
            var downstream = receivers.stream().filter(r -> r.originId().equals(source.originId())).toList();
            if (downstream.isEmpty()) { append(rows, source, "source_without_visible_retained_own_origin"); omissions++; continue; }
            provenSources.add(source);
            if (!sourceCoordinates.add(source.x() + "," + source.z()))
                throw new IllegalStateException("Distinct failure origins alias the same native source column");
            receiverOrigins.add(source.originId());
            for (var receiver : downstream) {
                provenPairs.add(receiver);
                provenReceivers.putIfAbsent(receiver.node().id(), receiver);
            }
        }
        rows.append("# supported_visible_sources=").append(provenSources.size())
                .append(" distinct_visible_receivers=").append(provenReceivers.size())
                .append(" receiver_origins=").append(receiverOrigins.size()).append(" origin_receiver_pairs=").append(provenPairs.size())
                .append(" omissions=").append(omissions).append('\n');
        if (provenSources.size() < 2 || provenReceivers.size() < 2 || receiverOrigins.size() < 2) {
            Files.writeString(root.resolve(reopen ? "failure-sites-unavailable-reopen.tsv" : "failure-sites-unavailable-fresh.tsv"),
                    rows.toString(), StandardOpenOption.CREATE_NEW);
            throw new IllegalStateException("Insufficient distinct native multi-source failure proof: actual_origins="
                    + sourceCut.size() + " sources=" + provenSources.size() + " receivers=" + provenReceivers.size()
                    + " receiver_origins=" + receiverOrigins.size() + " released=" + released + " retained=" + retained + " omissions=" + omissions);
        }
        var nativeSites = new ArrayList<>(provenSources);
        nativeSites.addAll(provenReceivers.values());
        int alteredSources = 0, alteredReceivers = 0;
        for (var site : nativeSites) {
            verifySaved(root, site, reopen);
            requireNative(level, generator, site);
            int y = site.role().equals("source") ? (int) Math.floor(site.node().bedrockYMetres()) : (int) Math.floor(site.node().surfaceYMetres());
            var pos = new BlockPos(site.x(), y, site.z());
            var original = level.getBlockState(pos);
            try {
                level.setBlock(pos, Blocks.DIAMOND_BLOCK.defaultBlockState(), 2);
                if (nativeMatches(level, generator, site)) throw new IllegalStateException("Failure native predicate accepts altered " + site.role());
            } finally { level.setBlock(pos, original, 2); }
            requireNative(level, generator, site);
            append(rows, site, "native_column_and_restored_negative_control");
            if (site.role().equals("source")) alteredSources++; else alteredReceivers++;
        }
        for (var site : provenPairs) append(rows, site, "native_verified_column_with_this_origin_voxel_support");
        String manifest = rows.toString();
        if (reopen && !Files.readString(root.resolve("failure-sites-fresh.tsv")).equals(manifest))
            throw new IllegalStateException("Independently recomputed failure site manifest differs after reopen");
        Files.writeString(root.resolve(reopen ? "failure-sites-reopen.tsv" : "failure-sites-fresh.tsv"), manifest, StandardOpenOption.CREATE_NEW);
        String digest = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(manifest.getBytes(StandardCharsets.UTF_8)));
        var result = new Result(digest, provenSources.size(), provenReceivers.size(), omissions, alteredSources, alteredReceivers,
                released, retained, mobileTotal, exported, remainder, maximumResidual, maximumOriginResidual, sourceCut.size(),
                receiverOrigins.size(), provenPairs.size(), strong.fingerprint(), tp(provenSources.getFirst()), tp(provenReceivers.firstEntry().getValue()));
        GeoLab.LOGGER.info("V5_S1_FAILURE_WORLD_OK reopen={} sources={} receivers={} release_origins={} receiver_origins={} origin_receiver_pairs={} source_tp={} receiver_tp={} sites_sha256={} released={} retained={} mobile={} exported={} remainder={} actual_world=true client=false tracer=well_mixed_passive_per_source voxel_exclusive=false calibrated=false",
                reopen, result.sources(), result.receivers(), result.releaseOrigins(), result.receiverOrigins(), result.originReceiverPairs(),
                result.sourceTp(), result.receiverTp(), digest, released, retained, mobileTotal, exported, remainder);
        return result;
    }

    private static void verifySaved(Path root, Site site, boolean reopen) throws Exception {
        if (!reopen) return;
        var pos = new ChunkPos(Math.floorDiv(site.x(), 16), Math.floorDiv(site.z(), 16));
        var saved = V5S1WorldProbe.savedChunk(root.resolve("v5-s1-world"), pos);
        if (saved == null || saved.read("Status", ChunkStatus.CODEC).orElseThrow() != ChunkStatus.FULL
                || saved.getInt("xPos").orElseThrow() != Math.floorDiv(site.x(), 16)
                || saved.getInt("zPos").orElseThrow() != Math.floorDiv(site.z(), 16))
            throw new IllegalStateException("Failure site lacks previously saved FULL chunk: " + pos);
    }

    private static void requireNative(ServerLevel level, V5S1ChunkGenerator generator, Site site) {
        if (!nativeMatches(level, generator, site)) throw new IllegalStateException("Failure native column disagrees with final generator: " + site);
    }

    private static boolean nativeMatches(ServerLevel level, V5S1ChunkGenerator generator, Site site) {
        var column = generator.column(site.x(), site.z()).orElseThrow();
        if (column.bedrockTopY() != (int) Math.floor(site.node().bedrockYMetres())
                || column.surfaceY() != (int) Math.floor(site.node().surfaceYMetres())) return false;
        var chunk = level.getChunk(Math.floorDiv(site.x(), 16), Math.floorDiv(site.z(), 16));
        var cursor = new BlockPos.MutableBlockPos();
        for (int y = level.getMinY(); y <= level.getMaxY(); y++)
            if (!chunk.getBlockState(cursor.set(site.x(), y, site.z())).equals(generator.expectedState(site.x(), y, site.z()))) return false;
        return !site.role().equals("receiver") || chunk.getBlockState(cursor.set(site.x(), column.surfaceY(), site.z())).is(Blocks.GRAVEL);
    }

    private static int failureEpochIndex(java.util.List<SparseLandscapeEvolution.EpochHistory> history) {
        int found = -1;
        for (int i = 0; i < history.size(); i++) {
            if (history.get(i).epochId().contains("terminal-dry-debris-adjustment")) {
                if (found >= 0) throw new IllegalStateException("Failure tracer requires one unique failure epoch");
                found = i;
            }
        }
        if (found < 0) throw new IllegalStateException("Failure tracer cannot locate failure epoch");
        return found;
    }

    private static int epochIndex(java.util.List<SparseLandscapeEvolution.EpochHistory> history, String id) {
        for (int i = 0; i < history.size(); i++) if (history.get(i).epochId().equals(id)) return i;
        throw new IllegalStateException("Failure tracer references unknown epoch: " + id);
    }

    private static boolean isFromEpoch(java.util.List<SparseLandscapeEvolution.EpochHistory> history, int first, String id) {
        return epochIndex(history, id) >= first;
    }

    private static NodeState nodeAt(java.util.List<NodeState> nodes, String id) {
        return nodes.stream().filter(node -> node.id().equals(id)).findFirst()
                .orElseThrow(() -> new IllegalStateException("Failure tracer missing node: " + id));
    }

    private static String nodeId(String id) {
        int slash = id.indexOf('/');
        return slash < 0 ? id : id.substring(0, slash);
    }

    private static void requireNode(Map<String, Double> stock, String id, SparseLandscapeEvolution.TransferKind kind) {
        if (!stock.containsKey(id)) throw new IllegalStateException("Failure tracer " + kind + " references unknown node " + id);
    }

    private static void moveTotal(Map<String, Double> stock, String donor, String receiver, double amount,
                                  SparseLandscapeEvolution.TransferKind kind) {
        debit(stock, donor, amount, kind);
        if (receiver != null) stock.merge(receiver, amount, Double::sum);
    }

    private static void debit(Map<String, Double> stock, String donor, double amount,
                              SparseLandscapeEvolution.TransferKind kind) {
        double available = stock.getOrDefault(donor, Double.NaN);
        if (!Double.isFinite(available) || amount > available + tolerance(available))
            throw new IllegalStateException("Failure tracer " + kind + " overdraws " + donor
                    + " amount=" + amount + " available=" + available);
        stock.put(donor, available - amount);
    }

    private static void moveTagged(Map<String, TreeMap<String, Double>> from, String donor,
                                   Map<String, TreeMap<String, Double>> to, String receiver,
                                   double amount, double donorStock,
                                   SparseLandscapeEvolution.TransferKind kind, String epochId, int step) {
        if (amount <= 0) return;
        double taggedStock = sum(from.getOrDefault(donor, new TreeMap<>()));
        double allowedOverdraw = tolerance(donorStock);
        if (amount > donorStock + allowedOverdraw
                || taggedStock < -allowedOverdraw || taggedStock > donorStock + allowedOverdraw)
            throw new IllegalStateException("Failure tracer " + kind + " tagged overdraw at " + donor
                    + " amount=" + amount + " donorStock=" + donorStock + " taggedStock=" + taggedStock
                    + " untaggedStock=" + (donorStock - taggedStock) + " tolerance=" + allowedOverdraw
                    + " receiver=" + receiver + " epoch=" + epochId + " step=" + step);
        if (donorStock <= 0) {
            if (taggedStock > 0)
                throw new IllegalStateException("Failure tracer has positive tags in nonpositive donor stock at " + donor
                        + " amount=" + amount + " donorStock=" + donorStock + " taggedStock=" + taggedStock
                        + " epoch=" + epochId + " step=" + step);
            return;
        }
        double fraction = Math.min(1, amount / donorStock);
        var entries = new ArrayList<>(from.getOrDefault(donor, new TreeMap<>()).entrySet());
        for (var entry : entries) {
            double moved = entry.getValue() * fraction;
            from.get(donor).merge(entry.getKey(), -moved, Double::sum);
            to.computeIfAbsent(receiver, ignored -> new TreeMap<>()).merge(entry.getKey(), moved, Double::sum);
        }
    }

    private static void moveTaggedToExport(Map<String, TreeMap<String, Double>> from, String donor,
                                           double amount, double donorStock, Map<String, Double> exports,
                                           SparseLandscapeEvolution.TransferKind kind) {
        if (amount <= 0) return;
        double taggedStock = sum(from.getOrDefault(donor, new TreeMap<>()));
        double allowedOverdraw = tolerance(donorStock);
        if (amount > donorStock + allowedOverdraw
                || taggedStock < -allowedOverdraw || taggedStock > donorStock + allowedOverdraw)
            throw new IllegalStateException("Failure tracer " + kind + " export overdraw at " + donor);
        if (donorStock <= 0) {
            if (taggedStock > 0) throw new IllegalStateException("Failure tracer export has positive tags in nonpositive donor stock at " + donor);
            return;
        }
        double fraction = Math.min(1, amount / donorStock);
        for (var entry : new ArrayList<>(from.getOrDefault(donor, new TreeMap<>()).entrySet())) {
            double moved = entry.getValue() * fraction;
            from.get(donor).merge(entry.getKey(), -moved, Double::sum);
            exports.merge(entry.getKey(), moved, Double::sum);
        }
    }

    private static void assertTracerReplayContract() {
        var empty = new TreeMap<String, TreeMap<String, Double>>();
        empty.put("d", new TreeMap<>());
        moveTagged(empty, "d", empty, "r", 1.1102230246251565e-16, 0,
                SparseLandscapeEvolution.TransferKind.SEDIMENT_ENTRAINMENT, "qa-empty", 0);
        var tagged = new TreeMap<String, TreeMap<String, Double>>();
        tagged.put("d", new TreeMap<>(Map.of("origin", 2e-7)));
        boolean positiveTagRejected = false;
        try {
            moveTagged(tagged, "d", tagged, "r", 1e-16, 0,
                    SparseLandscapeEvolution.TransferKind.SEDIMENT_ENTRAINMENT, "qa-positive-tag", 0);
        } catch (IllegalStateException expected) { positiveTagRejected = true; }
        if (!positiveTagRejected) throw new IllegalStateException("Tracer self-check accepted positive tags with zero donor stock");
        boolean overspendRejected = false;
        try {
            moveTagged(empty, "d", empty, "r", 2e-7, 0,
                    SparseLandscapeEvolution.TransferKind.SEDIMENT_ENTRAINMENT, "qa-overspend", 0);
        } catch (IllegalStateException expected) { overspendRejected = true; }
        if (!overspendRejected) throw new IllegalStateException("Tracer self-check accepted amount above stock tolerance");
        var proportional = new TreeMap<String, TreeMap<String, Double>>();
        proportional.put("d", new TreeMap<>(Map.of("a", 2d, "b", 1d)));
        moveTagged(proportional, "d", proportional, "r", 3d, 6d,
                SparseLandscapeEvolution.TransferKind.SEDIMENT_ENTRAINMENT, "qa-proportional", 0);
        if (Math.abs(proportional.get("d").get("a") - 1d) > 1e-12
                || Math.abs(proportional.get("d").get("b") - .5d) > 1e-12
                || Math.abs(sum(proportional.get("r")) - 1.5d) > 1e-12)
            throw new IllegalStateException("Tracer self-check changed origin proportions");
    }

    private static double tolerance(double volume) { return 1e-7 + Math.abs(volume) * 1e-9; }
    private static double sum(Map<String, Double> origins) { return origins.values().stream().mapToDouble(Double::doubleValue).sum(); }
    private static double surfaceWithoutOrigin(Site site) {
        return site.node().surfaceYMetres() - site.failureSolid() / (site.node().areaSquareMetres() * (1 - site.node().porosity()));
    }
    private static String tp(Site site) { return "/tp @s " + site.x() + " " + ((int) Math.floor(site.node().surfaceYMetres()) + 2) + " " + site.z(); }
    private static void append(StringBuilder rows, Site site, String observation) {
        rows.append(site.role()).append('\t').append(site.originId()).append('\t').append(site.node().id()).append('\t').append(site.x()).append('\t')
                .append((int) Math.floor(site.node().surfaceYMetres())).append('\t').append(site.z()).append('\t').append(site.failureSolid()).append('\t')
                .append(site.before().bedrockYMetres()).append('\t').append(site.node().bedrockYMetres()).append('\t')
                .append(site.counterfactual().surfaceYMetres()).append('\t').append(site.node().surfaceYMetres()).append('\t')
                .append(site.role().equals("receiver") ? Double.toString(surfaceWithoutOrigin(site)) : "not_applicable")
                .append('\t').append(observation).append('\n');
    }
}
