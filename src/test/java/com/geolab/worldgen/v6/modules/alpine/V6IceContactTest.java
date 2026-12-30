// SPDX-License-Identifier: AGPL-3.0-only
package com.geolab.worldgen.v6.modules.alpine;

import com.geolab.worldgen.v6.carrier.V6CommandDiagnostics;
import com.geolab.worldgen.v6.carrier.V6IcePortal;
import com.geolab.worldgen.v6.survey.V6TerrainSurvey;
import com.geolab.worldgen.v6.core.V6PipelineEngine;
import com.geolab.worldgen.v6.spi.V6ColumnProfile;
import com.geolab.worldgen.v6.survey.SurveyPalette;

/** Two whole survey windows through the production chunk path. No height smoothing in the test. */
public final class V6IceContactTest {
    private static final int SIDE = 176;
    private final V6ColumnProfile[] columns = new V6ColumnProfile[SIDE * SIDE];
    private final int minX, minZ;

    private V6IceContactTest(int x, int z, String thermal, double latitude, String moisture, String season, String range, int format) {
        minX = x - SIDE / 2;
        minZ = z - SIDE / 2;
        var engine = V6TerrainSurvey.engine(51338L, new String[]{
                thermal, Double.toString(latitude), moisture, season, range}, 0, format);
        int chunks = 0;
        for (int cz = minZ >> 4; cz <= (minZ + SIDE - 1) >> 4; cz++) {
            for (int cx = minX >> 4; cx <= (minX + SIDE - 1) >> 4; cx++) {
                for (var col : engine.projectChunkColumns(cx, cz)) {
                    int dx = col.worldX() - minX, dz = col.worldZ() - minZ;
                    if (dx >= 0 && dx < SIDE && dz >= 0 && dz < SIDE) columns[dz * SIDE + dx] = col;
                }
                chunks++;
            }
        }
        int maxTop = 0, maxIce = 0, iceCells = 0, water = 0;
        for (int i = 0; i < columns.length; i++) {
            var c = columns[i];
            if (c.iceThicknessBlocks() > 0) iceCells++;
            if (c.hasStandingWater()) water += c.waterSurfaceY() - c.solidOrIceTopY();
            if (i % SIDE != 0) {
                maxTop = Math.max(maxTop, Math.abs(c.topY() - columns[i - 1].topY()));
                maxIce = Math.max(maxIce, Math.abs(c.iceThicknessBlocks() - columns[i - 1].iceThicknessBlocks()));
            }
            if (i >= SIDE) {
                maxTop = Math.max(maxTop, Math.abs(c.topY() - columns[i - SIDE].topY()));
                maxIce = Math.max(maxIce, Math.abs(c.iceThicknessBlocks() - columns[i - SIDE].iceThicknessBlocks()));
            }
        }
        System.out.printf("V6_ICE_WINDOW format=%d %s centre=%d,%d chunks=%d pairs=%d max_top_step=%d max_ice_step=%d ice_cells=%d water=%d%n",
                format, thermal, x, z, chunks, 2 * SIDE * (SIDE - 1), maxTop, maxIce, iceCells, water);
        // Local fixture limits, not universal caps on glacier cliffs.
        require(maxTop <= 15 && maxIce <= 10, "Contact step reappeared nearby");
        require(iceCells > 5000, "Missing glacier");
        require(water == (thermal.equals("Do") ? (format == 8 ? 106 : 104) : 0), "Pond volume changed");
        require(engine.projectColumn(x, z).equals(at(x, z)), "Chunk and point projections disagree");
        if (thermal.equals("Dc")) {
            if (format == 8) checkPortal(engine);
            else checkNewPortal(engine);
        }
    }

    private void checkNewPortal(V6PipelineEngine engine) {
        var open = V6IcePortal.trace(engine, 460, -673);
        require(open.state() == V6IcePortal.State.OPEN && open.route().size() == 2, "Missing new ice outlet");
        require(V6IcePortal.trace(engine, 459, -672).state() == V6IcePortal.State.ENCLOSED, "Sealed air chamber");
        require(V6IcePortal.trace(engine, 462, -676).state() == V6IcePortal.State.NO_AIR, "Former portal has no air");
        var origin = at(460, -673);
        int base = origin.mineralGroundTopY();
        require(origin.materialWithStrata(base + 1, null, SurveyPalette.NAMES).equals("water"), "No basal meltwater");
        for (int h = 1; h <= 4; h++) {
            var block = origin.materialWithStrata(base + origin.subglacialCavityBlocks() + h, null, SurveyPalette.NAMES);
            require(block.equals("blue") || block.equals("packed"), "Missing roof");
        }
        for (int i = 0; i < 2; i++) {
            var q = open.route().get(i);
            require(q.x() == 460 + i && q.z() == -673 && q.y() == 2423, "Wrong outlet path");
            require(at(q.x(), q.z()).materialWithStrata(q.y(), null, SurveyPalette.NAMES).equals("air"), "Closed exit");
        }
        require(at(461, -673).topY() < 2423, "Exit below surface");
        System.out.println("V6_PROFILE_PORTAL_OK route=" + open.route());
    }

    private void checkPortal(V6PipelineEngine engine) {
        var open = V6IcePortal.trace(engine, 462, -676);
        require(open.state() == V6IcePortal.State.OPEN && open.route().size() == 6, "Lost six-cell outlet");
        var origin = at(462, -676);
        require(origin.materialWithStrata(2427, null, SurveyPalette.NAMES).equals("water"), "No meltwater");
        for (int y = 2430; y <= 2438; y++) {
            String block = origin.materialWithStrata(y, null, SurveyPalette.NAMES);
            require(block.equals("blue") || block.equals("packed"), "Thin ice roof");
        }
        V6IcePortal.Cell previous = null;
        for (var cell : open.route()) {
            var col = at(cell.x(), cell.z());
            require(col.materialWithStrata(cell.y(), null, SurveyPalette.NAMES).equals("air"), "Obstructed passage");
            if (previous != null) {
                require(Math.abs(cell.x() - previous.x()) + Math.abs(cell.y() - previous.y())
                        + Math.abs(cell.z() - previous.z()) == 1, "Non-adjacent route");
            }
            previous = cell;
        }
        require(previous.y() > at(previous.x(), previous.z()).topY(), "Exit below surface");
        require(V6IcePortal.trace(engine, 466, -678).state() == V6IcePortal.State.ENCLOSED, "Sealed counterexample");
        require(V6IcePortal.trace(engine, 466, -677).state() == V6IcePortal.State.UNRESOLVED, "Search limit lost");
        require(V6IcePortal.trace(engine, 460, -674).state() == V6IcePortal.State.NO_AIR, "Meltwater alone");
        require(V6CommandDiagnostics.buildExplainReport(engine, 462, -676).lines().stream()
                .anyMatch(line -> line.contains("6 格空气") && line.contains("464,2426,-675")), "Missing portal evidence");
        System.out.println("V6_ICE_PORTAL_OK states=4 route=" + open.route());
    }

    private V6ColumnProfile at(int x, int z) {
        return columns[(z - minZ) * SIDE + x - minX];
    }

    public static void main(String[] args) {
        require(AlpineIceContact.valleySupport(0.24, 0) == 0 && AlpineIceContact.valleySupport(1, -620) == 0,
                "Unsupported tongue");
        require(AlpineIceContact.valleySupport(0.25, -575) > 0 && AlpineIceContact.valleySupport(0.25, -575) < 1,
                "No marginal regime");
        require(AlpineIceContact.valleySupport(0.60, -100) == 1, "Lost well-fed ice");
        var section = AlpineIceContact.Profile.PARABOLIC;
        double integral = 0;
        for (int i = 0; i < 1000; i++) {
            double r = (i + 0.5) / 1000;
            double h = section.section(0.84 * r);
            require(Math.abs(h + r * r - 1.0) < 1e-12, "Cross-section does not follow the wall");
            integral += h / 1000;
        }
        require(Math.abs(integral - 2.0 / 3) < 1e-6, "Wrong integrated cross-section");
        require(section.section(0) == 1 && section.section(0.84) == 0 && section.section(1) == 0, "Ice limits");
        for (int format : new int[]{8, 9}) checkWindows(format);
        System.out.println("V6_ICE_CONTACT_OK");
    }

    private static void checkWindows(int format) {
        var lower = new V6IceContactTest(466, -678, "Dc", 43.0, "Im-C", "w", "DEEPLY_INCISED_RANGE", format);
        lower.contact(504, -664, 504, -663, 2283, 2278, 7);
        lower.contact(392, -638, 392, -637, 2484, 2480, 6);
        lower.contact(465, -674, 466, -674, 2411, 2409, 4);
        var upper = new V6IceContactTest(1098, -1883, "Do", 46.5, "Im-A", "f", "ELEVATED_ALPINE_PLATEAU", format);
        upper.contact(1159, -1866, 1160, -1866, 1384, 1383, 4);
        require(upper.at(1159, -1866).iceThicknessBlocks() >= 20 && upper.at(1160, -1866).iceThicknessBlocks() >= 20,
                "Artificial gap between active ice and its firn feeder");
        require(upper.at(1098, -1883).hasStandingWater(), "Supraglacial pond lost");
    }

    private void contact(int x, int z, int nx, int nz, int bed, int nextBed, int maxStep) {
        var a = at(x, z);
        var b = at(nx, nz);
        require(a.bedrockTopY() == bed && b.bedrockTopY() == nextBed, "Bed moved");
        require(!a.situationId().equals(b.situationId()), "Missing classification boundary");
        require(Math.abs(a.topY() - b.topY()) <= maxStep, "Step at " + x + "," + z);
    }

    private static void require(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
