// SPDX-License-Identifier: AGPL-3.0-only
package com.geolab.worldgen.v6.survey;

import com.geolab.worldgen.v6.core.V6PipelineEngine;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/** Follow each distinct ice body encountered by a systematic point survey, including beyond its edges. */
final class IceGrid {
    private IceGrid() {}

    static void write(V6PipelineEngine engine, int x, int z, Path output, int radius, int spacing) throws IOException {
        if (spacing <= 0 || radius < 0 || radius > 8
                || Math.max(Math.abs((long) x), Math.abs((long) z)) + (long) radius * spacing > 29_999_983) {
            throw new IllegalArgumentException("Ice grid outside world or invalid spacing");
        }
        int side = 2 * radius + 1;
        int left = x - radius * spacing, north = z - radius * spacing;
        var samples = new IceBody.Stack[side * side];
        var owner = new int[samples.length];
        int hits = 0;
        for (int i = 0; i < samples.length; i++) {
            int px = left + i % side * spacing, pz = north + i / side * spacing;
            samples[i] = IceBody.Stack.read(engine.projectColumn(px, pz));
            if (samples[i].thickness() > 0) hits++;
        }

        Files.createDirectories(output);
        int bodies = 0;
        for (int i = 0; i < samples.length; i++) {
            var start = samples[i];
            if (start.thickness() == 0 || owner[i] != 0) continue;
            // One complete component in memory at a time. Neither the probe
            // lattice nor a thickest-point criterion limits the actual trace.
            var body = IceBody.write(engine, start.x(), start.z(), output.resolve("body-" + (++bodies)));
            for (var cell : body.ice()) {
                int dx = cell.x() - left, dz = cell.z() - north;
                if (dx < 0 || dz < 0 || dx % spacing != 0 || dz % spacing != 0
                        || dx / spacing >= side || dz / spacing >= side) continue;
                int index = dz / spacing * side + dx / spacing;
                if (owner[index] != 0 || !cell.equals(samples[index])) {
                    throw new IllegalStateException("Overlap or point/chunk mismatch at " + cell.x() + "," + cell.z());
                }
                owner[index] = bodies;
            }
        }

        var id = engine.identity();
        String meta = "seed=" + id.worldSeed() + "\nformat=" + id.formatVersion()
                + "\nthermal=" + id.climateThermalCode() + "\nlatitude=" + id.spawnLatitudeDeg()
                + "\nmoisture=" + id.moistureClass() + "\nseason=" + id.seasonCode() + "\nskeleton=" + id.mountainSkeleton()
                + "\nx=" + x + "\nz=" + z + "\nside=" + side + "\nspacing_m=" + spacing
                + "\nhits=" + hits + "\nbodies=" + bodies + "\n";
        var csv = new StringBuilder("x,z,rock_y,net_m,body\n");
        for (int i = 0; i < samples.length; i++) {
            var p = samples[i];
            if ((p.thickness() > 0) != (owner[i] > 0)) throw new IllegalStateException("Missing body for ice sample");
            csv.append(p.x()).append(',').append(p.z()).append(',').append(p.rock()).append(',')
                    .append(p.thickness()).append(',').append(owner[i]).append('\n');
        }
        // A failed or bounded trace must never receive a complete grid summary.
        Files.writeString(output.resolve("grid.csv"), csv, StandardOpenOption.CREATE_NEW);
        Files.writeString(output.resolve("grid.properties"), meta, StandardOpenOption.CREATE_NEW);
        System.out.printf("V6_ICE_GRID_OK seed=%d points=%d hits=%d bodies=%d%n", id.worldSeed(), samples.length, hits, bodies);
    }
}
