package com.geolab.worldgen.v5.dag.ops;

import com.geolab.worldgen.natural.CoverLimitedWeathering;
import com.geolab.worldgen.v5.climate.L7ClimateFields;
import com.geolab.worldgen.v5.climate.PlanetaryCoordinateSystem;
import com.geolab.worldgen.v5.dag.FieldKey;
import com.geolab.worldgen.v5.dag.GeoOperator;
import com.geolab.worldgen.v5.dag.GeoStateWindow;
import com.geolab.worldgen.v5.dag.S2MacroPatchEngine;
import java.util.Set;

/** A finite cold accumulation pulse, four local ice displacements and a dry deglaciation.
 * All stocks are thicknesses over equal 4 x 4 m supports; debris travels with its donor ice. */
public final class RetreatGroundOperator implements GeoOperator {
    static final int STEPS = 4;
    // Versioned scenario durations, not a reconstruction of a dated valley.
    private static final int POSTGLACIAL_YEARS = 10_000;
    private static double bareWeatherRate(double erodibility) { return .00005*erodibility; }
    static double immediateExportWeatherBound(double erodibility) {
        return bareWeatherRate(erodibility)*POSTGLACIAL_YEARS;
    }
    private static final double SOLIDS = GeoStateWindow.DEPOSIT_SOLID_FRACTION;
    static final int COLD_PULSE_YEARS = 40;
    private static final double SNOW_DEGREE_DAY_FACTOR = .0032;
    private static final double ICE_DEGREE_DAY_FACTOR = .0054;
    private static final double ICE_TO_WATER_EQUIVALENT = .917;
    private final boolean redistributeSnow;
    private final boolean aspectMelt;

    public RetreatGroundOperator() { this(false); }

    public RetreatGroundOperator(boolean redistributeSnow) {
        this(redistributeSnow, false);
    }

    public RetreatGroundOperator(boolean redistributeSnow, boolean aspectMelt) {
        if (aspectMelt && !redistributeSnow) throw new IllegalArgumentException("aspect melt needs a snow budget");
        this.redistributeSnow = redistributeSnow;
        this.aspectMelt = aspectMelt;
    }

    @Override public String id() { return "v5.cryosphere.retreat_ground"; }
    @Override public int causalHaloRings4m() {
        return STEPS * 2 + (redistributeSnow ? CirqueSnowRedistribution.HALO : 0) + (aspectMelt ? 1 : 0);
    }
    @Override public Set<FieldKey> reads() {
        return Set.of(FieldKey.Z_BEDROCK, FieldKey.Z_ROCK_FLOOR, FieldKey.ERODIBILITY,
                FieldKey.H_REGOLITH, FieldKey.H_TALUS, FieldKey.H_GLACIAL_TILL,
                FieldKey.H_ALLUVIAL_GRAVEL, FieldKey.H_ALLUVIAL_SILT, FieldKey.CUT_GLACIAL);
    }
    @Override public Set<FieldKey> writes() {
        return Set.of(FieldKey.Z_BEDROCK, FieldKey.H_GLACIAL_TILL, FieldKey.H_REGOLITH, FieldKey.CUT_GLACIAL);
    }

    static double accumulatedIce(double mean, double amplitude, double moisture) {
        return accumulatedIceFromColdClimate(mean - 6, amplitude, moisture);
    }

    static double accumulatedIceFromColdClimate(double coldMean, double amplitude, double moisture) {
        return accumulatedIceFromColdClimate(coldMean, amplitude, moisture,
                .22 * Math.max(0, coldMean + amplitude));
    }

    static double accumulatedIceFromColdClimate(double coldMean, double amplitude, double moisture, boolean degreeDaySnow) {
        return degreeDaySnow
                ? accumulatedIceFromColdClimate(coldMean, amplitude, moisture,
                        annualSnowMeltFromPositiveDegreeDays(coldMean, amplitude))
                : accumulatedIceFromColdClimate(coldMean, amplitude, moisture);
    }

    static double accumulatedIceFromColdClimate(double coldMean, double amplitude, double moisture,
                                                 double annualMeltWaterEquivalent) {
        // Melt demand consumes seasonal snow before any excess becomes ice.
        return COLD_PULSE_YEARS * Math.max(0,
                annualSnowWaterEquivalent(coldMean, amplitude, moisture) - annualMeltWaterEquivalent)
                / ICE_TO_WATER_EQUIVALENT;
    }

    static double annualSnowWaterEquivalent(double coldMean, double amplitude, double moisture) {
        double winter = coldMean - amplitude, summer = coldMean + amplitude;
        return moisture * (.8 * Math.clamp((2-winter)/2, 0, 1)
                + .4 * Math.clamp((2-summer)/2, 0, 1));
    }

    static double annualColdIceBalance(double coldMean, double amplitude, double moisture) {
        return annualColdIceBalance(coldMean, amplitude, moisture, annualSnowMeltFromPositiveDegreeDays(coldMean, amplitude));
    }

    static double annualColdIceBalance(double coldMean, double amplitude, double moisture, double annualSnowMelt) {
        return iceBalanceFromSnow(annualSnowWaterEquivalent(coldMean, amplitude, moisture), annualSnowMelt);
    }

    static double iceBalanceFromSnow(double annualSnowWater, double annualSnowMelt) {
        double remainingWater = annualSnowWater - annualSnowMelt;
        // Hock (1999), table 3: use the bare-ice factor for thaw left after the snow melts.
        if (remainingWater < 0) remainingWater *= ICE_DEGREE_DAY_FACTOR / SNOW_DEGREE_DAY_FACTOR;
        return remainingWater / ICE_TO_WATER_EQUIVALENT;
    }

    static double annualSnowMeltFromPositiveDegreeDays(double meanC, double amplitudeC) {
        // Hock (1999), table 3: 0.0032 m water equivalent per positive degree day
        // for snow at one Storglaciaren station. Used as a scenario coefficient.
        double meltPerDegreeYear = SNOW_DEGREE_DAY_FACTOR * 365;
        if (meanC + amplitudeC <= 0) return 0;
        if (meanC - amplitudeC >= 0) return meltPerDegreeYear * meanC;
        double positiveHalfAngle = Math.acos(Math.clamp(-meanC / amplitudeC, -1, 1));
        double meanPositiveC = (meanC * positiveHalfAngle + amplitudeC * Math.sin(positiveHalfAngle)) / Math.PI;
        return meltPerDegreeYear * Math.max(0, meanPositiveC);
    }

    static double massBalanceTemperatureBias(com.geolab.worldgen.v5.S2WorldNbt.Identity identity) {
        if (S2MacroPatchEngine.hasConsistentGlacialClimate(identity.model())) return 0;
        if (!S2MacroPatchEngine.hasElaMassBalance(identity.model())) return 0;
        double latitude = PlanetaryCoordinateSystem.effectiveLatitude(0, 0, identity.equatorZ(), identity.planetWaveSeed());
        String zone = identity.climateThermalCode();
        double amplitude = L7ClimateFields.calculateSeasonalAmplitude(latitude, zone);
        double moisture = L7ClimateFields.calculateMoisturePotential(latitude, identity.moistureClass());
        double ela = com.geolab.worldgen.v5.climate.ElevationMappingMatrix.effectiveElaMetres(zone, identity.moistureClass());
        double meanAtEla = L7ClimateFields.calculateSeaLevelTemp(latitude, zone) - L7ClimateFields.LAPSE_RATE * ela;
        boolean seasonal = S2MacroPatchEngine.hasSeasonalCirqueSnow(identity.model());
        // The matrix gives the flat, season-neutral reference ELA. The saved
        // seasonal contrast can shift actual balance and must not tune it away.
        double referenceSnow = seasonal ? GlacialSnowSeason.snowWater(meanAtEla, meanAtEla, amplitude, moisture, 0) : 0;
        // Bias the temperature index at the regional reference ELA. Thermal
        // conduction and frost weathering still use the scenario's air temperature.
        double low = -amplitude, high = amplitude + 2;
        for (int i = 0; i < 48; i++) {
            double mid = .5 * (low + high);
            double balance = seasonal ? iceBalanceFromSnow(referenceSnow, annualSnowMeltFromPositiveDegreeDays(mid, amplitude))
                    : annualColdIceBalance(mid, amplitude, moisture);
            if (balance > 0) low = mid;
            else high = mid;
        }
        return .5 * (low + high) - meanAtEla;
    }

    static double halfYearSnowMeltFromPositiveDegreeDays(double meanC, double amplitudeC, boolean cold) {
        if (amplitudeC == 0) return .5 * annualSnowMeltFromPositiveDegreeDays(meanC, amplitudeC);
        double thawStart = Math.acos(Math.clamp(meanC / amplitudeC, -1, 1));
        double end = cold ? .5 * Math.PI : Math.PI;
        double start = Math.min(end, Math.max(thawStart, cold ? 0 : .5 * Math.PI));
        double integral = meanC * (end - start) - amplitudeC * (Math.sin(end) - Math.sin(start));
        return SNOW_DEGREE_DAY_FACTOR * 365 * Math.max(0, integral) / Math.PI;
    }

    // Dry interglacial with zero replenishment. Ablation is expressed in metres of
    // water equivalent/year; the small prescribed sublimation term also acts below freezing.
    static double deglaciationYears(double iceMetres, double warmSummerC) {
        return .917 * iceMetres / (.03 + .22 * Math.max(0, warmSummerC));
    }

    @Override public void apply(GeoStateWindow w, Context ctx) {
        var identity = ctx.worldIdentity();
        double massBalanceBias = massBalanceTemperatureBias(identity);
        double airOffset = GlacialClimateForcing.airTemperatureOffset(identity);
        double snowfallContrast = GlacialSnowSeason.contrast(identity);
        boolean thermal = S2MacroPatchEngine.hasBasalThermalGate(identity.model());
        boolean degreeDaySnow = S2MacroPatchEngine.hasDegreeDaySnow(identity.model());
        int n = w.area(), side = w.side(), b = w.activeInset4m();
        int[] offset = {-1, 1, -side, side};
        double[] bed = w.channel(FieldKey.Z_BEDROCK), floor = w.channel(FieldKey.Z_ROCK_FLOOR);
        double[] reg = w.channel(FieldKey.H_REGOLITH), tal = w.channel(FieldKey.H_TALUS);
        double[] erod = w.channel(FieldKey.ERODIBILITY), cut = w.channel(FieldKey.CUT_GLACIAL);
        double[] till = w.channel(FieldKey.H_GLACIAL_TILL);
        double[] ice = new double[n], mobile = new double[n], nextIce = new double[n], nextMobile = new double[n];
        double[] head = new double[n], peakIce = new double[n], summer = new double[n], fractions = new double[n*4];
        double[] initialSurface = thermal || redistributeSnow ? new double[n] : null;
        double[] coldMean = thermal ? new double[n] : null;
        double[] snowfall = redistributeSnow ? new double[n] : null;
        double[] snowMelt = redistributeSnow ? new double[n] : null;
        double[] inheritedCover = new double[n];
        if (S2MacroPatchEngine.hasConservativeHeadwaters(identity.model())) {
            var gravel = w.channel(FieldKey.H_ALLUVIAL_GRAVEL);
            var silt = w.channel(FieldKey.H_ALLUVIAL_SILT);
            for (int i = 0; i < n; i++) inheritedCover[i] = gravel[i]+silt[i];
        }
        for (int z=b; z<side-b; z++) {
            ctx.checkCancelled();
            for (int x=b; x<side-b; x++) {
                int i=z*side+x;
                double latitude=PlanetaryCoordinateSystem.effectiveLatitude(w.worldMetreX(x), w.worldMetreZ(z),
                        identity.equatorZ(),identity.planetWaveSeed());
                double surface = bed[i]+reg[i]+tal[i]+till[i]+inheritedCover[i];
                double mean = L7ClimateFields.calculateSeaLevelTemp(latitude,identity.climateThermalCode()) + airOffset
                        - L7ClimateFields.LAPSE_RATE*(surface-L7ClimateFields.SEA_LEVEL_Y);
                double amplitude = L7ClimateFields.calculateSeasonalAmplitude(latitude,identity.climateThermalCode());
                double moisture = L7ClimateFields.calculateMoisturePotential(latitude,identity.moistureClass());
                if (redistributeSnow) {
                    double iceIndexMean = mean - 6 + massBalanceBias;
                    snowfall[i] = GlacialSnowSeason.snowWater(mean - 6, iceIndexMean, amplitude, moisture, snowfallContrast);
                    snowMelt[i] = annualSnowMeltFromPositiveDegreeDays(iceIndexMean, amplitude);
                } else ice[i] = accumulatedIceFromColdClimate(mean-6, amplitude, moisture, degreeDaySnow);
                summer[i]=mean+amplitude+3;
                if (initialSurface != null)
                    initialSurface[i] = surface;
                if (thermal) coldMean[i] = mean-6;
            }
        }
        int snowInset = 0;
        if (redistributeSnow) {
            if (aspectMelt) {
                for (int z = b + 1; z < side - b - 1; z++) {
                    ctx.checkCancelled();
                    for (int x = b + 1; x < side - b - 1; x++) {
                        int i = z * side + x;
                        if (snowMelt[i] <= 0) continue;
                        double latitude = PlanetaryCoordinateSystem.effectiveLatitude(w.worldMetreX(x), w.worldMetreZ(z),
                                identity.equatorZ(), identity.planetWaveSeed());
                        snowMelt[i] *= GlacialSolarMelt.factorOnSurface(latitude, initialSurface, side, x, z,
                                GeoStateWindow.GRID_SPACING_METRES);
                    }
                }
            }
            var snow = CirqueSnowRedistribution.redistribute(side, GeoStateWindow.GRID_SPACING_METRES,
                    initialSurface, snowfall, ctx::checkCancelled);
            for (int i = 0; i < n; i++)
                ice[i] = COLD_PULSE_YEARS * Math.max(0, iceBalanceFromSnow(snow.retainedWater()[i], snowMelt[i]));
            snowInset = CirqueSnowRedistribution.HALO + (aspectMelt ? 1 : 0);
        }
        for (int step=0; step<STEPS; step++) {
            int start=b+snowInset+step*2;
            ctx.checkCancelled();
            for (int z=start; z<side-start; z++) for (int x=start; x<side-start; x++) {
                int i=z*side+x;
                head[i]=bed[i]+reg[i]+tal[i]+till[i]+inheritedCover[i]+ice[i];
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
                        .06*shearProxy*share*erod[i]*Math.exp(-(reg[i]+tal[i]+till[i]+inheritedCover[i])/.35));
                if (thermal && CirqueWallHistory.basalMarginC(coldMean[i],head[i]-initialSurface[i],ice[i]) < 0)
                    loss = 0;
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
                        bareWeatherRate(erod[i]), .5, reg[i]+tal[i]+till[i]+inheritedCover[i], 1-SOLIDS, POSTGLACIAL_YEARS));
                bed[i]-=weather; reg[i]+=weather/SOLIDS;
            }
        }
        w.consumeHaloRings(causalHaloRings4m());
    }
}
