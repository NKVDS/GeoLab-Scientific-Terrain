// SPDX-License-Identifier: AGPL-3.0-only
package com.geolab.worldgen.v6.modules.alpine;

import com.geolab.worldgen.geology.ScientificRockType;
import com.geolab.worldgen.v6.core.V6WorldIdentity;
import com.geolab.worldgen.v6.spi.FoundationFieldBus;
import com.geolab.worldgen.v6.spi.V6ColumnProfile;

import static com.geolab.worldgen.v6.modules.alpine.AlpineSlopeTransfers.STEP;
import static com.geolab.worldgen.v6.modules.alpine.AlpineSlopeTransfers.center;
import static com.geolab.worldgen.v6.core.V6DeterministicHash.smoothRamp;

/** The same bedrock parcel is queried at both endpoints, independently of chunk order.
 * A rejected parcel stays in the wall. Rock volume is expressed as solid equivalents. */
public final class AlpineRockfall {
    private AlpineRockfall() {}

    public enum Sink { TALUS, SUPRAGLACIAL, ROCK_GLACIER }
    public record Parcel(int wallX, int wallZ, int oldWallY, int footX, int footZ, int oldFootY,
                         ScientificRockType rock, int blocks, Sink sink) {
        public boolean startsAt(int x, int z) { return x == wallX && z == wallZ; }
    }

    record Link(int wallX, int wallZ, int footX, int footZ, int capacity) {}

    // Translation preserves the offset in the donor cell. Only one source may claim
    // a receiving column. Unplaced weathering potential is never debited.
    static Link link(AlpineSlopeTransfers graph, int x, int z) {
        int i = Math.floorDiv(x, STEP), j = Math.floorDiv(z, STEP);
        int dx = x - center(i), dz = z - center(j);
        double radius = Math.hypot(dx + 0.5, dz + 0.5);
        if (radius >= STEP / 2) return null;
        var here = graph.source(i,j);
        var end = here.rockDepth() > 0 ? graph.receiver(here) : here;
        if (end.grade() > 0.72) return null;
        var donor = graph.cell(end.i(),end.j()).largestSource();
        if (donor == null || here.rockDepth() > 0 && (donor.i() != i || donor.j() != j)) return null;
        double taper = 1 - smoothRamp(3, STEP / 2, radius);
        int capacity = (int) Math.round(Math.min(3, donor.rockDepth()) * taper);
        if (capacity <= 0) return null;
        return new Link(center(donor.i())+dx, center(donor.j())+dz, center(end.i())+dx, center(end.j())+dz, capacity);
    }

    static Parcel resolve(Link link, FoundationFieldBus fields, V6ColumnProfile wall, int wallFloor, V6ColumnProfile foot) {
        if (wall.localSlopeTan() < 0.9 || wall.bedrockTopY() != wall.solidOrIceTopY() || wall.hasSurfaceWater()
                || foot.hasSurfaceWater() || foot.erraticClastBlocks() != 0 || foot.subglacialCavityBlocks() != 0
                || foot.solidOrIceTopY() + 8 > 3996 || wall.bedrockTopY() - foot.solidOrIceTopY() < 8) return null;
        Sink sink;
        if (foot.situationId().equals(AlpineSituation.TALUS_CONES_AND_COLLUVIAL_APRONS.situationId())
                && foot.depositThicknessBlocks() == 0 && foot.iceThicknessBlocks() == 0) sink = Sink.TALUS;
        else if (foot.situationId().equals(AlpineSituation.RELICT_ROCK_GLACIER_TONGUE.situationId())
                && foot.depositThicknessBlocks() > 0) sink = Sink.ROCK_GLACIER;
        else if (foot.situationId().equals(AlpineSituation.DEBRIS_MANTLED_SEMI_ABLATED_GLACIER.situationId())
                && foot.icePhase() == V6ColumnProfile.IcePhase.DEBRIS_MANTLED_ICE_CORE
                && foot.iceThicknessBlocks() >= 5) sink = Sink.SUPRAGLACIAL;
        else return null;
        int bed = V6WorldIdentity.toTrueElevationMetres(foot.bedrockTopY());
        double friction = fields.lithologyAt(link.footX,bed,link.footZ).frictionAngleDeg();
        double repose = Math.tan(Math.toRadians(Math.clamp(friction,29.0,38.5)));
        int amount = Math.min(wall.bedrockTopY() - wallFloor, link.capacity);
        amount = Math.min(amount, (int) Math.floor((repose - foot.localSlopeTan()) * 8));
        if (amount <= 0) return null;
        ScientificRockType rock = wall.surfaceBedrock();
        // Do not transport a second lithology as though it were the exposed stratum.
        for (int k = 1; k < amount; k++) {
            int elevation = V6WorldIdentity.toTrueElevationMetres(wall.bedrockTopY()-k);
            if (fields.lithologyAt(link.wallX,elevation,link.wallZ).rockType() != rock) {
                amount = k;
                break;
            }
        }
        return new Parcel(link.wallX,link.wallZ,wall.bedrockTopY(),link.footX,link.footZ,
                foot.solidOrIceTopY(),rock,amount,sink);
    }
}
