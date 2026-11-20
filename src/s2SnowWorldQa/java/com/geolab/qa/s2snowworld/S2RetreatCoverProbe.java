package com.geolab.qa.s2snowworld;

import com.geolab.worldgen.natural.SparseGlacialHistory;
import com.geolab.worldgen.natural.SparseLandscapeEvolution;
import com.geolab.worldgen.v5.S2DeglaciatedGround;
import com.geolab.worldgen.v5.S2InheritedGlacierEvolution;
import com.geolab.worldgen.v5.S2InheritedRelief;
import com.geolab.worldgen.v5.S2RetreatCoverChunk;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.chunk.PalettedContainerFactory;

/** Standalone section readback in the running product's block registry; never writes to the world. */
final class S2RetreatCoverProbe {
    private static final String EVIDENCE = "conditional seeded open-land margin for native cover readback";
    private static final S2InheritedGlacierEvolution.Domain DOMAIN =
            new S2InheritedGlacierEvolution.Domain(73, -63, 101, 3, 3, 16);

    private static S2DeglaciatedGround ground() {
        var relief = new S2InheritedRelief(DOMAIN.seed());
        var margins = new ArrayList<SparseGlacialHistory.IceBoundary>();
        for (int z = DOMAIN.minGridZ(); z < DOMAIN.minGridZ() + DOMAIN.depth(); z++) {
            for (int x = DOMAIN.minGridX(); x < DOMAIN.minGridX() + DOMAIN.width(); x++) {
                for (var direction : Direction.Plane.HORIZONTAL) {
                    int ox = x + direction.getStepX(), oz = z + direction.getStepZ();
                    if (ox >= DOMAIN.minGridX() && ox < DOMAIN.minGridX() + DOMAIN.width()
                            && oz >= DOMAIN.minGridZ() && oz < DOMAIN.minGridZ() + DOMAIN.depth()) continue;
                    var side = S2InheritedGlacierEvolution.Side.valueOf(direction.name());
                    var port = S2InheritedGlacierEvolution.portId(x, z, side);
                    margins.add(SparseGlacialHistory.IceBoundary.iceFreeLandMargin(port,
                            relief.elevation((ox + .5) * 16, (oz + .5) * 16), 16, EVIDENCE));
                }
            }
        }
        var request = new S2InheritedGlacierEvolution.Request(DOMAIN, .2, 1, .35,
                new SparseGlacialHistory.Parameters(2.4e-24, 1e-17, .01),
                new SparseGlacialHistory.Physics(917, 1000, 9.81, .3, .1, EVIDENCE, EVIDENCE),
                margins, List.of(epoch("cold", -5), epoch("warm-retreat", 10)),
                new SparseLandscapeEvolution.Limits(9, 24, 128, 200000, .25, 1e-8, .2, 1e-10), EVIDENCE);
        var result = S2InheritedGlacierEvolution.evaluate(request, () -> false);
        if (result.completed() == null) throw new IllegalStateException(result.detail());
        return result.completed().reconstructRetreatedGround();
    }

    private static SparseGlacialHistory.Epoch epoch(String id, int temperature) {
        return new SparseGlacialHistory.Epoch(id, 4,
                new SparseGlacialHistory.Climate(temperature, 128, 0, 1, 0, 2, 0, .8, EVIDENCE));
    }

    static Properties verify(PalettedContainerFactory factory) {
        var ground = ground();
        int maxX = DOMAIN.minGridX() + DOMAIN.width(), maxZ = DOMAIN.minGridZ() + DOMAIN.depth();
        var result = new Properties();
        result.setProperty("detached_retreat_history", ground.historyFingerprint());
        for (int years : new int[]{0, 1000}) {
            int till = 0, regolith = 0, sections = 0;
            for (int cz = DOMAIN.minGridZ(); cz < maxZ; cz++) for (int cx = DOMAIN.minGridX(); cx < maxX; cx++) {
                var plan = new S2RetreatCoverChunk(ground, years, cx, cz);
                var columns = new S2DeglaciatedGround.WeatheredColumn[256];
                int bottom = Integer.MAX_VALUE, top = Integer.MIN_VALUE;
                for (int i = 0; i < 256; i++) {
                    var column = ground.weatheredMetreColumn(16 * cx + i % 16, 16 * cz + i / 16, years);
                    columns[i] = column;
                    bottom = Math.min(bottom, (int) Math.floor(column.bedrockY()) - 1);
                    top = Math.max(top, (int) Math.ceil(column.groundY()) + 1);
                }
                for (int sy = Math.floorDiv(bottom, 16); sy <= Math.floorDiv(top, 16); sy++) {
                    var section = plan.realizeSection(sy, factory);
                    sections++;
                    for (int i = 0; i < 256; i++) for (int y = 0; y < 16; y++) {
                        int wy = sy * 16 + y;
                        var c = columns[i];
                        // An integer block top belongs to a rounded contact iff its lower half-metre face
                        // lies at/below that contact and strictly above the rounded underlying surface.
                        String expected = wy - .5 > c.groundY() || wy - .5 <= c.bedrockY() ? "minecraft:air"
                                : wy - .5 > c.regolithTopY() ? "geolab:glacial_till" : "geolab:weathered_regolith";
                        var block = section.getBlockState(i % 16, y, i / 16).getBlock();
                        String actual = BuiltInRegistries.BLOCK.getKey(block).toString();
                        if (!actual.equals(expected))
                            throw new IllegalStateException("Detached cover mismatch at " + (16 * cx + i % 16)
                                    + "," + wy + "," + (16 * cz + i / 16) + ": " + actual + " expected " + expected);
                        if (actual.equals("geolab:glacial_till")) till++;
                        if (actual.equals("geolab:weathered_regolith")) regolith++;
                    }
                }
            }
            if (years == 0 ? till != 75 || regolith != 0 : till == 0 || regolith == 0)
                throw new IllegalStateException("Detached deposit witnesses missing: " + till + "," + regolith);
            result.setProperty("detached_till_blocks_" + years + "yr", Integer.toString(till));
            result.setProperty("detached_regolith_blocks_" + years + "yr", Integer.toString(regolith));
            result.setProperty("detached_cover_sections_" + years + "yr", Integer.toString(sections));
        }
        return result;
    }
}
