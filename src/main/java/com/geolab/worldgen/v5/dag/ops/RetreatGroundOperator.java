package com.geolab.worldgen.v5.dag.ops;

import com.geolab.worldgen.natural.CoverLimitedWeathering;
import com.geolab.worldgen.v5.climate.L7ClimateFields;
import com.geolab.worldgen.v5.climate.PlanetaryCoordinateSystem;
import com.geolab.worldgen.v5.dag.FieldKey;
import com.geolab.worldgen.v5.dag.GeoOperator;
import com.geolab.worldgen.v5.dag.GeoStateWindow;
import java.util.Set;

/** A finite cold accumulation pulse, four local ice displacements and a dry deglaciation.
 * All stocks are thicknesses over equal 4 x 4 m supports; debris travels with its donor ice. */
public final class RetreatGroundOperator implements GeoOperator {
    static final int STEPS = 4;
    // Versioned scenario durations, not a reconstruction of a dated valley.
    private static final int POSTGLACIAL_YEARS = 10_000;
    private static final double SOLIDS = GeoStateWindow.DEPOSIT_SOLID_FRACTION;
    @Override public String id() { return "v5.cryosphere.retreat_ground"; }
    @Override public int causalHaloRings4m() { return STEPS * 2; }
    @Override public Set<FieldKey> reads() {
        return Set.of(FieldKey.Z_BEDROCK, FieldKey.Z_ROCK_FLOOR, FieldKey.ERODIBILITY,
                FieldKey.H_REGOLITH, FieldKey.H_TALUS);
    }
    @Override public Set<FieldKey> writes() {
        return Set.of(FieldKey.Z_BEDROCK, FieldKey.H_GLACIAL_TILL, FieldKey.H_REGOLITH, FieldKey.CUT_GLACIAL);
    }

    static double accumulatedIce(double mean, double amplitude, double moisture) {
        double winter = mean - 6 - amplitude, summer = mean - 6 + amplitude;
        double snow = moisture * (.8 * Math.clamp((2-winter)/2, 0, 1)
                + .4 * Math.clamp((2-summer)/2, 0, 1));
        // 40 repeated cold years; melt demand consumes winter snow before any excess becomes ice.
        return 40 * Math.max(0, snow - .22 * Math.max(0, summer)) / .917;
    }

    // Dry interglacial with zero replenishment. Ablation is expressed in metres of
    // water equivalent/year; the small prescribed sublimation term also acts below freezing.
    static double deglaciationYears(double iceMetres, double warmSummerC) {
        return .917 * iceMetres / (.03 + .22 * Math.max(0, warmSummerC));
    }

    @Override public void apply(GeoStateWindow w, Context ctx) {
        var identity = ctx.worldIdentity();
        int n = w.area(), side = w.side(), b = w.activeInset4m();
        int[] offset = {-1, 1, -side, side};
        double[] bed = w.channel(FieldKey.Z_BEDROCK), floor = w.channel(FieldKey.Z_ROCK_FLOOR);
        double[] reg = w.channel(FieldKey.H_REGOLITH), tal = w.channel(FieldKey.H_TALUS);
        double[] erod = w.channel(FieldKey.ERODIBILITY), cut = w.channel(FieldKey.CUT_GLACIAL);
        double[] till = w.channel(FieldKey.H_GLACIAL_TILL);
        double[] ice = new double[n], mobile = new double[n], nextIce = new double[n], nextMobile = new double[n];
        double[] head = new double[n], peakIce = new double[n], summer = new double[n], fractions = new double[n*4];
        for (int z=b; z<side-b; z++) {
            ctx.checkCancelled();
            for (int x=b; x<side-b; x++) {
                int i=z*side+x;
                double latitude=PlanetaryCoordinateSystem.effectiveLatitude(w.worldMetreX(x), w.worldMetreZ(z),
                        identity.equatorZ(),identity.planetWaveSeed());
                double mean = L7ClimateFields.calculateSeaLevelTemp(latitude,identity.climateThermalCode())
                        - L7ClimateFields.LAPSE_RATE*(bed[i]+reg[i]+tal[i]+till[i]-L7ClimateFields.SEA_LEVEL_Y);
                double amplitude = L7ClimateFields.calculateSeasonalAmplitude(latitude,identity.climateThermalCode());
                ice[i]=accumulatedIce(mean, amplitude, L7ClimateFields.calculateMoisturePotential(latitude,identity.moistureClass()));
                summer[i]=mean+amplitude+3;
            }
        }
        for (int step=0; step<STEPS; step++) {
            int start=b+step*2;
            ctx.checkCancelled();
            for (int z=start; z<side-start; z++) for (int x=start; x<side-start; x++) {
                int i=z*side+x;
                head[i]=bed[i]+reg[i]+tal[i]+till[i]+ice[i];
                peakIce[i]=Math.max(peakIce[i],ice[i]);
            }
            for (int z=start+1; z<side-start-1; z++) for (int x=start+1; x<side-start-1; x++) {
                int i=z*side+x;
                double sum=0;
                for (int d=0; d<4; d++) {
                    double drop=Math.max(0,head[i]-head[i+offset[d]]);
                    fractions[4*i+d]=drop; sum+=drop;
                }
                // Donor-limited finite-volume flux, including a head-gradient limiter. Thin,
                // stationary ice cannot quarry rock; existing loose cover shields the bed.
                double shearProxy=ice[i]*sum/4;
                double share=sum==0 || ice[i]==0 ? 0 : Math.min(.8,Math.min(.08*shearProxy,sum/(8*ice[i])));
                for (int d=0; d<4; d++) fractions[4*i+d]=sum==0 ? 0 : share*(fractions[4*i+d]/sum);
                double loss=Math.min(Math.max(0,bed[i]-floor[i]),
                        .06*shearProxy*share*erod[i]*Math.exp(-(reg[i]+tal[i]+till[i])/.35));
                bed[i]-=loss; cut[i]+=loss; mobile[i]+=loss;
            }
            for (int z=start+2; z<side-start-2; z++) for (int x=start+2; x<side-start-2; x++) {
                int i=z*side+x;
                double retained=1;
                double incomingIce=0,incomingDebris=0;
                for (int d=0; d<4; d++) {
                    retained-=fractions[4*i+d];
                    int j=i+offset[d]; double f=fractions[4*j+(d^1)];
                    incomingIce+=ice[j]*f; incomingDebris+=mobile[j]*f;
                }
                nextIce[i]=ice[i]*retained+incomingIce;
                nextMobile[i]=mobile[i]*retained+incomingDebris;
            }
            double[] swap=ice; ice=nextIce; nextIce=swap;
            swap=mobile; mobile=nextMobile; nextMobile=swap;
        }
        int interior=b+causalHaloRings4m();
        for (int z=interior; z<side-interior; z++) for (int x=interior; x<side-interior; x++) {
            int i=z*side+x;
            // Terminal prescribed dry ablation of the finite old ice stock, not a prediction
            // of a contemporary ice field. No debris can arrive independently of the ice.
            if (mobile[i]<0 || !Double.isFinite(ice[i]) || ice[i]<0 || (mobile[i]>0 && ice[i]==0))
                throw new IllegalStateException("C1: invalid retreat inventory");
            double retreatYears = deglaciationYears(ice[i], summer[i]);
            if (!(retreatYears <= POSTGLACIAL_YEARS)) throw new IllegalStateException("C1: old ice did not retreat");
            till[i]+=mobile[i]/SOLIDS;
            if (Math.max(peakIce[i],ice[i])>0) {
                double weather=Math.min(Math.max(0,bed[i]-floor[i]), CoverLimitedWeathering.bedrockLoss(
                        .00005*erod[i], .5, reg[i]+tal[i]+till[i], 1-SOLIDS, POSTGLACIAL_YEARS));
                bed[i]-=weather; reg[i]+=weather/SOLIDS;
            }
        }
        w.consumeHaloRings(causalHaloRings4m());
    }
}
