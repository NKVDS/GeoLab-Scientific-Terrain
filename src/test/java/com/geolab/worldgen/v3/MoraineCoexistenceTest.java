package com.geolab.worldgen.v3;

import java.util.ArrayList;
import java.util.List;
import static com.geolab.worldgen.v3.FiveScaleAtlas.*;

/** Moraine form selection cannot silently suppress independent sibling proposals.
 * Later material-budget rejection remains legitimate and is tested separately. */
public final class MoraineCoexistenceTest {
    public static void main(String[] args) {
        int lateral=0,segmented=0,expectedDebris=0,expectedRemnants=0;
        List<String> missing=new ArrayList<>();
        for(long seed:new long[]{19870423L,6260681785106862296L,831L}) {
            var atlas=new FiveScaleAtlas(seed,new Grid(-2,-2,5,5,WORLD_CELL));
            var model=new ScientificTerrainV3(seed,"typical_landscape",atlas);
            for(int rz=-2;rz<=2;rz++)for(int rx=-2;rx<=2;rx++) {
                var site=model.site(rx,rz);
                for(var d:site.deposits())if(d.cover()==ScientificTerrainV3.Cover.TILL) {
                    if(d.shape()==ScientificTerrainV3.DepositShape.SCREE_APRON)lateral++;
                    if(d.shape()==ScientificTerrainV3.DepositShape.MORAINE_REMNANT)segmented++;
                }
                for(var cut:site.cuts()) {
                    for(var expected:CirqueWallDebris.propose(seed,cut,site.conditions())) {
                        expectedDebris++;
                        if(!site.deposits().contains(expected))missing.add(seed+":"+expected.id());
                    }
                    // Remnant occupancy/identity do not use the valley position.
                    // A valid tangent suffices for this independent occupancy oracle.
                    var valley=new DrainageGeometry.Hit(0,0,0,0,1,0);
                    for(var expected:GlacialRockAssemblage.propose(seed,cut.id(),valley,site.conditions()).remnants()) {
                        expectedRemnants++;
                        if(site.rocks().stream().noneMatch(r->r.id().equals(expected.id())))
                            missing.add(seed+":"+expected.id());
                    }
                }
            }
        }
        if(lateral==0||segmented==0||expectedDebris==0||expectedRemnants==0)
            throw new AssertionError("Fixture does not exercise siblings and both early-exit branches");
        if(!missing.isEmpty())throw new AssertionError("Suppressed independent proposals: "+missing.size()+" first="+missing.getFirst());
        System.out.printf("MORAINE_COEXISTENCE_TEST_OK seeds=3 owners=75 lateral=%d parentRidges=%d debris=%d remnants=%d%n",
                lateral,segmented,expectedDebris,expectedRemnants);
    }
}
