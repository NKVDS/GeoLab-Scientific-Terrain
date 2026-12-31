// SPDX-License-Identifier: AGPL-3.0-only
package com.geolab.worldgen.v6.survey;

import com.geolab.worldgen.v6.spi.V6ColumnProfile.IcePhase;
import java.nio.file.Files;
import java.util.Comparator;

public final class IceBodyTest {
    private IceBodyTest() {}

    public static void main(String[] args) throws Exception {
        var a = new IceBody.Stack(0, 0, 4, 5, 0, 9, 9, IcePhase.DENSE_GLACIER_CORE, "A");
        var b = new IceBody.Stack(1, 0, 5, 5, 4, 14, 14, IcePhase.TEMPERATE_PACKED_ICE, "B");
        var c = new IceBody.Stack(0, 1, 8, 8, 0, 12, 12, IcePhase.DEBRIS_MANTLED_ICE_CORE, "C");
        check(!a.touches(b), "A cavity cannot serve as an ice bridge");
        check(a.touches(c) && c.touches(a), "One touching layer suffices");
        check(!b.touches(c), "A corner is not a face");
        var engine = V6TerrainSurvey.engine(51338, new String[]{"Dc", "43", "Im-C", "w", "DEEPLY_INCISED_RANGE"}, 0, 8);
        try {
            IceBody.trace(engine, 462, -676, 30);
            throw new AssertionError("Clipped survey accepted");
        } catch (IllegalStateException expected) {
            check(expected.getMessage().contains("unresolved above 30"), "Unexpected limit failure");
        }
        var body = IceBody.trace(engine, 462, -676, IceBody.MAX_AREA);
        check(body.ice().size() == 6579 && body.volume() == 93912 && body.cavities() == 157, "Changed ice volume");
        check(body.rim().size() == 472 && body.maximum() == 26, "Changed bounds");
        var back = IceBody.trace(engine, body.ice().getFirst().x(), body.ice().getFirst().z(), IceBody.MAX_AREA);
        check(body.equals(back), "Origin dependence");
        // Nine neighbouring probes of the same body must yield only one complete export.
        var output = Files.createTempDirectory("geolab-ice-grid-");
        try {
            IceGrid.write(engine, 462, -676, output, 1, 1);
            var lines = Files.readAllLines(output.resolve("grid.csv"));
            check(lines.size() == 10 && lines.stream().skip(1).allMatch(line -> line.endsWith(",1")),
                    "Duplicate or absent grid assignment");
            check(Files.readString(output.resolve("grid.properties")).contains("hits=9\nbodies=1\n"),
                    "Duplicate components");
            check(Files.readString(output.resolve("body-1/ice.properties")).contains("volume_m3=93912\n"),
                    "Grid clipped the body");
            try {
                IceGrid.write(engine, 29_999_000, 0, output, 8, 128);
                throw new AssertionError("Grid crosses the world boundary");
            } catch (IllegalArgumentException expected) {
                check(expected.getMessage().contains("outside world"), "Unexpected boundary failure");
            }
        } finally {
            try (var paths = Files.walk(output)) {
                for (var file : paths.sorted(Comparator.reverseOrder()).toList()) Files.delete(file);
            }
        }
        System.out.println("V6_ICE_BODY_TEST_OK chunks=" + body.chunks() + " volume=" + body.volume());
    }

    private static void check(boolean ok, String reason) {
        if (!ok) throw new AssertionError(reason);
    }
}
