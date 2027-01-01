// SPDX-License-Identifier: AGPL-3.0-only
package com.geolab.worldgen.v6.survey;

import com.geolab.worldgen.v6.core.V6PipelineEngine;
import com.geolab.worldgen.v6.spi.V6ColumnProfile;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Follow actual face-connected ice. Adjacent XZ footprints alone do not establish contact. */
final class IceBody {
    static final int MAX_AREA = 600_000;
    private static final int MAX_CHUNKS = 6000;
    private static final int[][] NEIGHBOURS = {{0, -1}, {-1, 0}, {1, 0}, {0, 1}};
    private static final Comparator<Stack> ORDER = Comparator.comparingInt(Stack::z).thenComparingInt(Stack::x);

    /** Ground excludes supraglacial debris. The air and water below the ice contribute no ice. */
    record Stack(int x, int z, int rock, int ground, int cavity, int upper, int surface,
                 V6ColumnProfile.IcePhase phase, String situation) {
        static Stack read(V6ColumnProfile c) {
            int ground = c.mineralGroundTopY();
            int upper = ground + c.iceThicknessBlocks();
            var s = new Stack(c.worldX(), c.worldZ(), c.bedrockTopY(), ground, c.subglacialCavityBlocks(),
                    upper, c.topY(), c.icePhase(), c.situationId());
            if ((s.thickness() > 0) != (c.icePhase() != V6ColumnProfile.IcePhase.NONE)) {
                throw new IllegalStateException("Inconsistent ice phase at " + s.x + "," + s.z);
            }
            for (int y = ground + 1; y <= upper; y++) {
                String material = c.materialWithStrata(y, null, SurveyPalette.NAMES);
                boolean ice = material.equals("blue") || material.equals("packed") || material.equals("ice");
                if (ice != (y >= s.lower())) throw new IllegalStateException("Ice interval differs from blocks");
            }
            return s;
        }
        int lower() { return ground + cavity + 1; }
        int thickness() { return upper - lower() + 1; }
        boolean touches(Stack s) {
            return Math.abs(x - s.x) + Math.abs(z - s.z) == 1
                    && Math.max(lower(), s.lower()) <= Math.min(upper, s.upper);
        }
    }

    record Result(List<Stack> ice, List<Stack> rim, int chunks) {
        long volume() { return ice.stream().mapToLong(Stack::thickness).sum(); }
        long cavities() { return ice.stream().mapToLong(Stack::cavity).sum(); }
        int maximum() { return ice.stream().mapToInt(Stack::thickness).max().orElseThrow(); }
        double mean() { return (double) volume() / ice.size(); }
    }

    private record Chunk(int x, int z) {}
    private static final class Tile {
        private final Stack[] stacks = new Stack[256];
        // Unexamined, candidate rim, accepted ice. A rim cell might join via a different neighbour.
        private final byte[] state = new byte[256];
    }

    private final V6PipelineEngine engine;
    private final Map<Chunk, Tile> tiles = new HashMap<>();
    private final List<Stack> queue = new ArrayList<>();
    private final int limit;

    private IceBody(V6PipelineEngine engine, int limit) {
        this.engine = engine;
        if (limit < 1 || limit > MAX_AREA) throw new IllegalArgumentException("Invalid ice search limit");
        this.limit = limit;
    }

    static Result trace(V6PipelineEngine engine, int x, int z, int limit) {
        var search = new IceBody(engine, limit);
        search.visit(x, z, null);
        if (search.queue.isEmpty()) throw new IllegalArgumentException("No ice at survey point");
        for (int i = 0; i < search.queue.size(); i++) {
            var p = search.queue.get(i);
            for (int[] d : NEIGHBOURS) search.visit(p.x + d[0], p.z + d[1], p);
        }
        List<Stack> rim = new ArrayList<>();
        for (var tile : search.tiles.values()) {
            for (int i = 0; i < 256; i++) if (tile.state[i] == 1) rim.add(tile.stacks[i]);
        }
        search.queue.sort(ORDER);
        rim.sort(ORDER);
        return new Result(List.copyOf(search.queue), List.copyOf(rim), search.tiles.size());
    }

    private void visit(int x, int z, Stack from) {
        if (x < -29_999_984 || x > 29_999_983 || z < -29_999_984 || z > 29_999_983) {
            throw new IllegalStateException("Ice extent unresolved at world boundary");
        }
        Tile tile = tiles.computeIfAbsent(new Chunk(x >> 4, z >> 4), pos -> {
            if (tiles.size() == MAX_CHUNKS) throw new IllegalStateException("Ice extent unresolved at chunk limit");
            var loaded = new Tile();
            var columns = engine.projectChunkColumns(pos.x, pos.z);
            for (int i = 0; i < 256; i++) loaded.stacks[i] = Stack.read(columns[i]);
            return loaded;
        });
        int i = (z & 15) * 16 + (x & 15);
        if (tile.state[i] == 2) return;
        Stack s = tile.stacks[i];
        if (s.x != x || s.z != z) throw new IllegalStateException("Mismatched chunk order");
        if (s.thickness() > 0 && (from == null || s.touches(from))) {
            if (queue.size() >= limit) throw new IllegalStateException("Ice extent unresolved above " + limit + " m2");
            queue.add(s);
            tile.state[i] = 2;
        } else {
            tile.state[i] = 1;
        }
    }

    static Result write(V6PipelineEngine engine, int x, int z, Path dir) throws IOException {
        Result result = trace(engine, x, z, MAX_AREA);
        Files.createDirectories(dir);
        columns(dir.resolve("ice.csv"), result.ice);
        columns(dir.resolve("margin.csv"), result.rim);
        var id = engine.identity();
        if (id.usesAlpineSurface()) BalanceSurvey.write(engine, result, dir);
        String data = "seed=" + id.worldSeed() + "\nx=" + x + "\nz=" + z + "\nformat=" + id.formatVersion()
                + "\nthermal=" + id.climateThermalCode() + "\nlatitude=" + id.spawnLatitudeDeg()
                + "\nmoisture=" + id.moistureClass() + "\nseason=" + id.seasonCode()
                + "\nskeleton=" + id.mountainSkeleton() + "\nchecked_chunks=" + result.chunks
                + "\narea_m2=" + result.ice.size() + "\nvolume_m3=" + result.volume()
                + "\ncavity_m3=" + result.cavities() + "\nmean_m=" + result.mean()
                + "\nmax_m=" + result.maximum() + "\nmargin_m2=" + result.rim.size() + "\n";
        Files.writeString(dir.resolve("ice.properties"), data, StandardOpenOption.CREATE_NEW);
        System.out.printf(Locale.ROOT, "V6_ICE_BODY_OK seed=%d x=%d z=%d format=%d area=%d volume=%d mean=%.3f max=%d cavity=%d chunks=%d%n",
                id.worldSeed(), x, z, id.formatVersion(), result.ice.size(), result.volume(), result.mean(),
                result.maximum(), result.cavities(), result.chunks);
        return result;
    }

    private static void columns(Path path, List<Stack> stacks) throws IOException {
        try (var out = Files.newBufferedWriter(path, StandardOpenOption.CREATE_NEW)) {
            out.write("x,z,rock_y,ground_y,cavity_m,upper_y,surface_y,ice_m,phase,situation\n");
            for (var s : stacks) {
                out.write(s.x + "," + s.z + "," + s.rock + "," + s.ground + "," + s.cavity + "," + s.upper
                        + "," + s.surface + "," + s.thickness() + "," + s.phase + "," + s.situation + "\n");
            }
        }
    }
}
