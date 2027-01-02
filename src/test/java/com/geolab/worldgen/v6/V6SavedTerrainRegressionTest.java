package com.geolab.worldgen.v6;

import com.geolab.worldgen.geology.ScientificRockType;
import com.geolab.worldgen.v6.core.V6ClimateDraftSpec;
import com.geolab.worldgen.v6.core.V6PipelineEngine;
import com.geolab.worldgen.v6.core.V6WorldIdentity;
import com.geolab.worldgen.v6.modules.alpine.GlaciatedAlpineModule;
import com.geolab.worldgen.v6.spi.V6ColumnProfile;
import com.geolab.worldgen.v6.spi.V6ModuleRegistry;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.util.HexFormat;

/** Saved formats must keep projecting the same terrain into previously untouched chunks. */
public final class V6SavedTerrainRegressionTest {
    private static final String RANGE = "DEEPLY_INCISED_RANGE";
    private static final String PLATEAU = "ELEVATED_ALPINE_PLATEAU";
    private static final ScientificRockType[] ROCKS = ScientificRockType.values();

    // Formats 1–7 captured on f09f35f. Formats 8–11 use the 361eb53, b3ff815, 688735c and cde0846 survey JARs.
    private static final String[] EXPECTED = {
            "0a4c7a666228bbb8d378d361cba4ba6fa708b0520a657e67f143923c3ba4e906",
            "05a60b6751dc5322dc2cc5c30deafc112f31c41ed34f7b9e1db27d6000074f08",
            "65460393f08b9dc7aa2267039d6ade0dd519990710b22bdfdb36bb243a4f23a0",
            "b89846bcd0a818dbf3509f5b8a3a3a893b5d31edf2ad4c4bfcd2698805c54a9c",
            "4c661763756037afd68fc1cc44cc08d43a5ea8474e7cc8bbc8a98a5a353ae024",
            "e408de37b6f7aa26a3dae30a49b7be805dd6fda11431b04048bc7233900b1d11",
            "a0f2147078584d69ecd7cd8db5bc9ea5b1ccc345ce1e61c844065eee6e999323",
            "4036e00c01a3a9b99d15be8003e7c1ccd2f2dc9388c5e069e8a8393f6a62f87a",
            "bafd7971d4730d4a2bcb100bb5a83ee8fbad4e1806f94165956c27723dc3bb55",
            "4df5334b320491f402d14691eb9566b1d88d397b2286c6d186c9b502963afd8b",
            "7ffb7a1eb41db9ae544c3999a668207f813470eb4aaf060ba0f1245022e00a54",
            "553a9a18ab7d7fe25bce835859a5cbb573afab36b8bc98254bb5d52cd7ed0b44",
            // V6.13 playtest JAR 59d4a355, before closing the slope budgets.
            "3db4f01a36a7f8e0247960934c277f58c76ee86aa1985c202670e87b274027f3",
            // V6.14 archived product 98da2e05.
            "6ba75b28b1316fcaa94eedcddac722e150a30e08fdd4c950c5b19b643b774909",
            // V6.15 product d655d315, including cover and the two field surveys.
            "3c4aca883245843bdd3c9db6900ff21ae1bec4aab63dcc4b97b121f53627b5be",
            // V6.16 product 6e133077, including native flow levels and subsurface water.
            "10e41c0d0d981f96f5058a202503c98819e07d30ab0208764f1573aba8a73088",
            // 6.17 product 26a0d321, including the original structural corridors and plant layer.
            "a50904e680ec8e3ecba3a8ac5cc3aae170d429e3b95e8de79a7395edb2b2fd76"
    };

    private V6SavedTerrainRegressionTest() {}

    public static void main(String[] args) throws Exception {
        var registry = new V6ModuleRegistry().register(new GlaciatedAlpineModule());
        for (int format = 1; format <= EXPECTED.length; format++) {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (var out = new DataOutputStream(new DigestOutputStream(OutputStream.nullOutputStream(), digest))) {
                // Crown, dry rock, channel and satellites on both sides of a domain seam.
                sample(out, registry, format, 73, "Dc", 42.5, "Im-B", "w", RANGE,
                        223, -303, 340, -420, -513, 320, -512, 320);
                sample(out, registry, format, 73, "Dc", 43.0, "Im-C", "w", RANGE,
                        1750, 1364, 1748, 1308);
                sample(out, registry, format, 50_001, "Dc", 43.0, "Im-C", "w", RANGE,
                        1600, -1781, 1424, -266);
                sample(out, registry, format, 51_338, "Do", 46.5, "Im-A", "f", PLATEAU,
                        -516, 1031, 1098, -1883);
                sample(out, registry, format, 52_675, "B", 29.0, "Im-D_E", "w", "FAULT_BLOCK_ESCARPMENT",
                        -2049, -12, -2048, -12);
                if (format >= V6WorldIdentity.CIRQUE_BASINS_VERSION) {
                    // Tarns, dry control, ice portal, feeder, thermal collapse and an active trunk.
                    sample(out, registry, format, 73, "Dc", 42.5, "Im-B", "w", RANGE,
                            -1089, 2120, -1081, 2107, -421, -358, -473, -885);
                    sample(out, registry, format, 51_338, "Dc", 43, "Im-C", "w", RANGE,
                            462, -676, 466, -678);
                    sample(out, registry, format, 51_338, "Do", 46.5, "Im-A", "f", PLATEAU,
                            1159, -1866, 1168, -1866);
                    sample(out, registry, format, 88_341, "Do", 46.5, "Im-A", "f", PLATEAU, 731, 546);
                    sample(out, registry, format, 73, "Do", 46.5, "Im-A", "f", PLATEAU, -934, 569);
                }
                if (format >= V6WorldIdentity.VALLEY_ICE_PROFILE_VERSION) {
                    // Distinct trunks, ice contact, high flux, firn on steep bedrock and a cooled polar trough.
                    sample(out, registry, format, 73, "Dc", 42.5, "Im-B", "w", RANGE,
                            -655, 171, -705, 159, -744, 149, -669, 159);
                    sample(out, registry, format, 51_338, "Dc", 42.5, "Im-B", "w", RANGE, 462, -676);
                    sample(out, registry, format, 50_002, "Do", 46.5, "Im-A", "f", PLATEAU, 221, -847);
                    sample(out, registry, format, 88_341, "F", 71, "Im-C", "f", RANGE, 731, 548);
                    sample(out, registry, format, 50_001, "Do", 46.5, "Im-A", "f", PLATEAU, -193, 345);
                }
                if (format >= V6WorldIdentity.BASAL_OPENINGS_VERSION) {
                    // Thin detached columns, intact crest ice, a geothermal exit, and steep firn.
                    sample(out, registry, format, 73, "Do", 46.5, "Im-A", "f", PLATEAU,
                            -949, 533, -944, 533, -1020, 517, -1025, 517);
                    sample(out, registry, format, 51_338, "Dc", 43, "Im-C", "w", RANGE, 467, -677, 522, -697);
                    sample(out, registry, format, 50_002, "Do", 46.5, "Im-A", "f", PLATEAU, 287, -855);
                    sample(out, registry, format, 88_341, "F", 71, "Im-C", "f", RANGE, 798, 461);
                }
                if (format >= V6WorldIdentity.ICE_MARGIN_SUPPORT_VERSION) {
                    // Disconnected ice on a face, the protected seam, and contrasting firn and rock outcrops.
                    sample(out, registry, format, 73, "Do", 46.5, "Im-A", "f", PLATEAU,
                            -1018, 490, -1016, 496, -865, 506, -951, 520);
                    sample(out, registry, format, 50_002, "Do", 46.5, "Im-A", "f", PLATEAU,
                            271, -848, 296, -864);
                    sample(out, registry, format, 51_338, "Dc", 43, "Im-C", "w", RANGE,
                            503, -695, 529, -703);
                }
                // Format 12 reference captured before changing the generator at 30c9176.
                if (format >= V6WorldIdentity.REGIONAL_LANDFORMS_VERSION) {
                    sample(out, registry, format, -164967214050149781L, "F", 70, "Im-B", "f", PLATEAU,
                            -3467, -700, -3445, -709, -3600, -295, -3031, -1216, -481, -584, -3742, -1084);
                    sample(out, registry, format, 73, "Dc", 42.5, "Im-B", "w", RANGE,
                            -195, 82, -840, -720, -275, -219, -144, 48);
                    sample(out, registry, format, 73, "Dc", 43, "Im-C", "w", RANGE, 1378, 1122, 1319, 1123);
                }
                if (format >= V6WorldIdentity.ALPINE_WATERSHED_VERSION) {
                    sample(out, registry, format, 4293595612900914243L, "C", 28, "Im-A", "w", PLATEAU,
                            335, -814, 64, -703, -140, 195, 120, -99, 64, -576, 3552, -2720);
                    sample(out, registry, format, -3788939384591287680L, "Do", 45, "Im-A", "f", RANGE,
                            -91, 48, -89, 52, 64, -832, 700, -960, 2116, 3893, 316, -884);
                }
                if (format >= V6WorldIdentity.RANGE_NETWORK_VERSION) {
                    sample(out, registry, format, -3788939384591287680L, "Dc", 43, "Im-A", "f", RANGE,
                            4618,-6674, 4669,-7007);
                    sample(out, registry, format, -3788939384591287680L, "Do", 45, "Im-A", "f", RANGE,
                            4797,-9153, 3089,-745, 3072,-698, 3118,-725);
                }
            }
            String actual = HexFormat.of().formatHex(digest.digest());
            System.out.println("format=" + format + " columns="
                    + (format >= V6WorldIdentity.RANGE_NETWORK_VERSION ? 19456
                    : format >= V6WorldIdentity.ALPINE_WATERSHED_VERSION ? 17920
                            : format >= V6WorldIdentity.REGIONAL_LANDFORMS_VERSION ? 14848
                            : format >= V6WorldIdentity.ICE_MARGIN_SUPPORT_VERSION ? 11776
                    : format >= V6WorldIdentity.BASAL_OPENINGS_VERSION ? 9728
                    : format >= V6WorldIdentity.VALLEY_ICE_PROFILE_VERSION ? 7680
                    : format == V6WorldIdentity.CIRQUE_BASINS_VERSION ? 5632 : 3072) + " sha256=" + actual);
            if (!actual.equals(EXPECTED[format - 1])) {
                throw new AssertionError("Saved terrain changed in format " + format);
            }
        }
        System.out.println("V6_SAVED_TERRAIN_REGRESSION_OK");
    }

    private static void sample(DataOutputStream out, V6ModuleRegistry registry, int format, long seed,
                               String climate, double lat, String moisture, String season, String skeleton,
                               int... positions) throws IOException {
        var draft = new V6ClimateDraftSpec("DESIGNATED_SYSTEM", GlaciatedAlpineModule.ID,
                climate, lat, moisture, season, skeleton);
        var id = draft.resolveIdentity(seed, registry);
        var saved = new V6WorldIdentity(format, id.architectureMajor(), id.scopeMode(), id.designatedSystemId(),
                seed, id.minY(), id.height(), id.seaLevelY(), id.poleDistanceMetres(), id.spawnLatitudeDeg(),
                id.equatorZ(), id.planetWaveSeed(), id.climateThermalCode(), id.moistureClass(), id.seasonCode(),
                id.mountainSkeleton(), id.regionalMinY(), id.regionalMaxY(), id.moduleManifestHash());
        var engine = new V6PipelineEngine(saved, registry);
        out.writeUTF(saved.generationIdentity());
        for (int i = 0; i < positions.length; i += 2) {
            var columns = engine.projectChunkColumns(positions[i] >> 4, positions[i + 1] >> 4);
            for (var column : columns) recordColumn(out, column, format);
        }
    }

    private static void recordColumn(DataOutputStream out, V6ColumnProfile c, int format) throws IOException {
        out.writeInt(c.worldX());
        out.writeInt(c.worldZ());
        out.writeUTF(c.situationId());
        out.writeInt(c.bedrockTopY());
        out.writeUTF(c.basalBedrock().name());
        out.writeUTF(c.surfaceBedrock().name());
        out.writeUTF(c.depositType() == null ? "" : c.depositType().name());
        out.writeInt(c.depositThicknessBlocks());
        out.writeUTF(c.erraticClastRock() == null ? "" : c.erraticClastRock().name());
        out.writeInt(c.erraticClastBlocks());
        out.writeUTF(c.icePhase().name());
        out.writeInt(c.iceThicknessBlocks());
        out.writeInt(c.subglacialCavityBlocks());
        out.writeInt(c.waterSurfaceY());
        out.writeUTF(c.surfaceWaterKind().name());
        if (format >= V6WorldIdentity.HYDROGRAPHY_VERSION) {
            out.writeInt(c.flowLevel());
            out.writeInt(c.groundwaterY());
        }
        if (format >= V6WorldIdentity.ALPINE_WATERSHED_VERSION) out.writeUTF(c.groundCover().name());
        if (format >= V6WorldIdentity.RANGE_NETWORK_VERSION) {
            out.writeUTF(c.plant().name());
            out.writeInt(c.groundIceDepth());
        }
        out.writeInt(c.snowBlocks());
        out.writeInt(c.snowLayers());
        // Ignore sub-nanounit variation between JVM implementations of trigonometry.
        for (var rock : ROCKS) out.writeLong(Math.round(c.provenance().fraction(rock) * 1e9));
        out.writeLong(Math.round(c.localSlopeTan() * 1e9));
        out.writeLong(Math.round(c.geothermalFluxMwM2() * 1e9));
    }
}
