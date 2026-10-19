package com.geolab.worldgen.natural;

import com.geolab.worldgen.metre.MetreRegionalEnvironment;
import com.geolab.worldgen.metre.StagedMetrePatch;
import java.util.ArrayList;

/** Inherited alpine substrate, structure and climate. No deep-time genesis claim.
 * The climate is a declared cold-topic teaching input, not a calibrated survey. */
public final class RegionalAlpineEnvironment implements MetreRegionalEnvironment.ContinuousFields {
    public static final String VERSION = "regional-inherited-cold-alpine-v1";
    private final NaturalTerrainField inherited;
    private final RegionalParentDrainage drainage;
    public RegionalAlpineEnvironment(long seed) { this(seed,null); }
    public RegionalAlpineEnvironment(long seed,RegionalParentDrainage drainage) {
        this(seed,drainage,drainage!=null&&drainage.remediation());
    }
    public RegionalAlpineEnvironment(long seed,RegionalParentDrainage drainage,boolean remediation) {
        inherited = new NaturalTerrainField(seed,true,remediation);this.drainage=drainage;
        if(drainage!=null&&drainage.seed()!=seed)throw new IllegalArgumentException("Foreign parent drainage");
        if(drainage!=null&&drainage.remediation()!=remediation)throw new IllegalArgumentException("Mismatched parent host layout");
    }
    public String fingerprint() { return drainage==null?NaturalDigests.digest(VERSION, inherited.fingerprint(), "sea-temperature=6C")
            : NaturalDigests.digest(VERSION,inherited.fingerprint(),"sea-temperature=6C",drainage.fingerprint()); }
    @Override public MetreRegionalEnvironment.Control at(double x, double z) {
        var c = inherited.at(x, z);
        return new MetreRegionalEnvironment.Control(drainage==null?c.groundAltitudeMetres():drainage.heightFromHost(x,z,-1024+c.groundAltitudeMetres())+1024, c.rockResistance(),
                c.jointDensity(), c.jointStrike(), c.permeability(), c.lateralContrast(), c.ancientIce(),
                6, c.lapseCPerMetre(), c.precipitationMetresPerSecond(), c.snowSupply(), c.windAxis());
    }
    @Override public double groundAltitude(double x,double z) {
        double altitude=inherited.groundAltitude(x,z);
        return drainage==null?altitude:drainage.heightFromHost(x,z,-1024+altitude)+1024;
    }
    public MetreRegionalEnvironment freeze(long seed, StagedMetrePatch.Bounds bounds, String identity) {
        if (seed != inherited.seed()) throw new IllegalArgumentException("Foreign parent seed");
        // Halo samples belong to the same absolute field, including adjacent regions.
        var grid = new MetreRegionalEnvironment.Grid(Math.subtractExact(bounds.minX(), 16),
                Math.subtractExact(bounds.minZ(), 16), (bounds.width() + 31) / 16 + 2,
                (bounds.depth() + 31) / 16 + 2, 16);
        var controls = new ArrayList<MetreRegionalEnvironment.Control>();
        for (int z = 0; z < grid.depth(); z++) for (int x = 0; x < grid.width(); x++)
            controls.add(at(grid.minX() + x * 16, grid.minZ() + z * 16));
        return MetreRegionalEnvironment.freezeContinuous(seed, identity, fingerprint(),
                MetreRegionalEnvironment.Reference.scientific(), grid, controls, 4096, this);
    }
}
