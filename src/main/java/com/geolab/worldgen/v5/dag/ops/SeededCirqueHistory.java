package com.geolab.worldgen.v5.dag.ops;

import com.geolab.worldgen.v5.S2InheritedRelief;
import com.geolab.worldgen.v5.S2WorldNbt;
import com.geolab.worldgen.v5.climate.L7ClimateFields;
import com.geolab.worldgen.v5.climate.PlanetaryCoordinateSystem;
import com.geolab.worldgen.v5.dag.S2BedrockLithologyField;
import com.geolab.worldgen.v5.dag.S2MacroPatchEngine;

/** Samples the saved regional host, not a seed-specific test mountain. */
public final class SeededCirqueHistory {
    private static final double COLD_STAGE_OFFSET_C = 6;
    // Scenario warming towards the saved present climate across the final four 40-year pulses.
    private static final double[] WARMING_C = {0, 0, 0, 0, 1.5, 3, 4.5, 6};
    public record Window(int minNodeX, int minNodeZ, CirqueWallHistory.Input input, CirqueWallHistory.Result result) {}

    /** Necessary ice-supply condition at the spawn meridian's upper regional bound, not a summit search. */
    public static boolean permitsIceAtSpawnHighland(S2WorldNbt.Identity identity) {
        double latitude = PlanetaryCoordinateSystem.effectiveLatitude(0, 0, identity.equatorZ(), identity.planetWaveSeed());
        return coldSupply(identity, latitude, identity.regionalMaxY()) > 0;
    }

    private static double coldSupply(S2WorldNbt.Identity identity, double latitude, double bedY) {
        double t = L7ClimateFields.calculateSeaLevelTemp(latitude, identity.climateThermalCode())
                + GlacialClimateForcing.airTemperatureOffset(identity)
                - L7ClimateFields.LAPSE_RATE*(bedY-L7ClimateFields.SEA_LEVEL_Y);
        double amp = L7ClimateFields.calculateSeasonalAmplitude(latitude, identity.climateThermalCode());
        double coldAir = t - COLD_STAGE_OFFSET_C;
        double coldMean = coldAir + RetreatGroundOperator.massBalanceTemperatureBias(identity);
        double moisture = L7ClimateFields.calculateMoisturePotential(latitude, identity.moistureClass());
        double contrast = GlacialSnowSeason.contrast(identity);
        if (!Double.isNaN(contrast))
            return RetreatGroundOperator.iceBalanceFromSnow(GlacialSnowSeason.snowWater(coldAir, coldMean, amp, moisture, contrast),
                    RetreatGroundOperator.annualSnowMeltFromPositiveDegreeDays(coldMean, amp));
        return RetreatGroundOperator.accumulatedIceFromColdClimate(coldMean, amp, moisture,
                S2MacroPatchEngine.hasDegreeDaySnow(identity.model()));
    }

    public static CirqueWallHistory.Input sample(S2InheritedRelief relief, S2WorldNbt.Identity identity,
                                                S2BedrockLithologyField rock, int minNodeX, int minNodeZ,
                                                int side, Runnable checkpoint) {
        return sample(relief,identity,rock,minNodeX,minNodeZ,side,checkpoint,null);
    }
    static CirqueWallHistory.Input sample(S2InheritedRelief relief, S2WorldNbt.Identity identity,
                                          S2BedrockLithologyField rock, int minNodeX, int minNodeZ,
                                          int side, Runnable checkpoint, AntecedentValleyOperator valleys) {
        return sample(relief,identity,rock,minNodeX,minNodeZ,side,checkpoint,valleys,COLD_STAGE_OFFSET_C,
                S2MacroPatchEngine.hasDegreeDaySnow(identity.model())
                        ? RetreatGroundOperator::annualSnowMeltFromPositiveDegreeDays : null);
    }

    static CirqueWallHistory.Input sample(S2InheritedRelief relief, S2WorldNbt.Identity identity,
                                          S2BedrockLithologyField rock, int minNodeX, int minNodeZ,
                                          int side, Runnable checkpoint, AntecedentValleyOperator valleys,
                                          double coldStageOffsetC,
                                          java.util.function.DoubleBinaryOperator annualMeltWaterEquivalent) {
        if (side < 5 || side > CirqueWallHistory.MAX_SIDE) throw new IllegalArgumentException("cirque support size");
        int n = side*side;
        if (valleys != null) valleys.prepareTiles(minNodeX,minNodeZ,side,checkpoint);
        double[] bed = new double[n];
        double[] alluvialSolid = S2MacroPatchEngine.hasConservativeHeadwaters(identity.model()) ? new double[n] : null;
        for (int z = 0; z < side; z++) {
            checkpoint.run();
            int wz = Math.multiplyExact(minNodeZ+z, CirqueWallHistory.SPACING);
            for (int x = 0; x < side; x++) {
                int i = z*side+x, wx = Math.multiplyExact(minNodeX+x, CirqueWallHistory.SPACING);
                bed[i] = valleys == null ? relief.spectralSplitElevation1m(wx, wz)
                        : valleys.coarseBed(minNodeX+x, minNodeZ+z, checkpoint);
                if (valleys!=null) bed[i] -= valleys.coarseCut(minNodeX+x,minNodeZ+z,checkpoint);
                if (valleys!=null && alluvialSolid!=null)
                    alluvialSolid[i] = valleys.coarseSediment(minNodeX+x,minNodeZ+z,checkpoint);
            }
        }
        return sampleSurface(identity,rock,minNodeX,minNodeZ,side,checkpoint,bed,alluvialSolid,
                coldStageOffsetC,annualMeltWaterEquivalent);
    }

    static CirqueWallHistory.Input sampleSurface(S2WorldNbt.Identity identity, S2BedrockLithologyField rock,
            int minNodeX,int minNodeZ,int side,Runnable checkpoint,double[] bed,double[] alluvialSolid,
            double coldStageOffsetC,java.util.function.DoubleBinaryOperator annualMeltWaterEquivalent) {
        int n=bed.length;
        if(n!=side*side || alluvialSolid!=null && alluvialSolid.length!=n)
            throw new IllegalArgumentException("surface forcing extent");
        double massBalanceBias = RetreatGroundOperator.massBalanceTemperatureBias(identity);
        double airOffset = GlacialClimateForcing.airTemperatureOffset(identity);
        double snowfallContrast = GlacialSnowSeason.contrast(identity);
        boolean aspectMelt = S2MacroPatchEngine.hasAspectMelt(identity.model());
        double[] floor = new double[n], skin = new double[n], supply = new double[n], frost = new double[n], meltSeason = new double[n];
        boolean thermal = S2MacroPatchEngine.hasBasalThermalGate(identity.model());
        boolean legacySliding = !thermal && S2MacroPatchEngine.hasSliding(identity.model());
        double[] coldMeanAtInitialBedC = thermal ? new double[n] : null;
        double[] cohesionPa = S2MacroPatchEngine.hasCoupledHeadwalls(identity.model()) ? new double[n] : null;
        double[] coldAblation = S2MacroPatchEngine.hasCirqueAblation(identity.model()) ? new double[n] : null;
        boolean redistributedSnow = S2MacroPatchEngine.hasCirqueSnowRedistribution(identity.model());
        double[] annualSnowWater = redistributedSnow ? new double[n] : null;
        double[] annualSnowMeltWater = redistributedSnow ? new double[n] : null;
        double[] iceBed = aspectMelt ? iceBed(bed, alluvialSolid) : null;
        for (int z = 0; z < side; z++) {
            checkpoint.run();
            int wz = Math.multiplyExact(minNodeZ+z, CirqueWallHistory.SPACING);
            for (int x = 0; x < side; x++) {
                int i = z*side+x, wx = Math.multiplyExact(minNodeX+x, CirqueWallHistory.SPACING);
                var strata = S2MacroPatchEngine.hasFractures(identity.model())
                        ? rock.fracturedColumn(wx, wz, bed[i]) : rock.sampleColumn(wx, wz, bed[i]);
                skin[i] = strata.weakZoneThicknessMetres();
                if (cohesionPa!=null) cohesionPa[i] = strata.cohesionPa();
                floor[i] = bed[i] - skin[i];
                double latitude = PlanetaryCoordinateSystem.effectiveLatitude(wx, wz, identity.equatorZ(), identity.planetWaveSeed());
                double t = L7ClimateFields.calculateSeaLevelTemp(latitude, identity.climateThermalCode()) + airOffset
                        - L7ClimateFields.LAPSE_RATE*(bed[i]-L7ClimateFields.SEA_LEVEL_Y);
                double amp = L7ClimateFields.calculateSeasonalAmplitude(latitude, identity.climateThermalCode());
                double coldMean = t - coldStageOffsetC;
                double iceIndexMean = coldMean + massBalanceBias;
                double moisture = L7ClimateFields.calculateMoisturePotential(latitude,identity.moistureClass());
                if (annualMeltWaterEquivalent == null && coldAblation == null) {
                    supply[i] = RetreatGroundOperator.accumulatedIceFromColdClimate(coldMean, amp, moisture);
                } else {
                    double snowMelt = annualMeltWaterEquivalent == null
                            ? RetreatGroundOperator.annualSnowMeltFromPositiveDegreeDays(iceIndexMean, amp)
                            : annualMeltWaterEquivalent.applyAsDouble(iceIndexMean, amp);
                    if (aspectMelt && snowMelt > 0)
                        snowMelt *= GlacialSolarMelt.factorOnSurface(latitude, iceBed, side, x, z, CirqueWallHistory.SPACING);
                    if (redistributedSnow) {
                        annualSnowWater[i] = GlacialSnowSeason.snowWater(coldMean, iceIndexMean, amp, moisture, snowfallContrast);
                        annualSnowMeltWater[i] = snowMelt;
                    }
                    if (!Double.isNaN(snowfallContrast)) {
                        double balance = RetreatGroundOperator.iceBalanceFromSnow(annualSnowWater[i], snowMelt);
                        supply[i] = RetreatGroundOperator.COLD_PULSE_YEARS * Math.max(0, balance);
                        coldAblation[i] = RetreatGroundOperator.COLD_PULSE_YEARS * Math.max(0, -balance);
                    } else {
                        supply[i] = RetreatGroundOperator.accumulatedIceFromColdClimate(iceIndexMean, amp, moisture, snowMelt);
                        if (coldAblation != null)
                            coldAblation[i] = RetreatGroundOperator.COLD_PULSE_YEARS
                                    * Math.max(0, -RetreatGroundOperator.annualColdIceBalance(iceIndexMean, amp, moisture, snowMelt));
                    }
                }
                // Fraction of a sinusoidal cold-stage year in a prescribed frost-cracking
                // window [-8,-3] C. No exact frost susceptibility is claimed for individual lithologies.
                frost[i] = annualFrostFraction(coldMean, amp);
                if (thermal) coldMeanAtInitialBedC[i] = coldMean;
                if (legacySliding) meltSeason[i] = Math.acos(Math.clamp(-coldMean/amp,-1,1))/Math.PI;
            }
        }
        return new CirqueWallHistory.Input(side,bed,floor,skin,supply,frost,meltSeason,coldMeanAtInitialBedC,
                cohesionPa,alluvialSolid,coldAblation,annualSnowWater,annualSnowMeltWater);
    }

    private static double[] iceBed(double[] bed, double[] alluvialSolid) {
        if (alluvialSolid == null) return bed;
        double[] surface = bed.clone();
        for (int i = 0; i < surface.length; i++) surface[i] += alluvialSolid[i] / CirqueWallHistory.SOLID_FRACTION;
        return surface;
    }

    private SeededCirqueHistory() {}

    public static CirqueWallHistory.Input occupationStock(CirqueWallHistory.Input in, S2WorldNbt.Identity identity) {
        double[] floor = new double[in.floor().length];
        for (int i=0;i<floor.length;i++)
            floor[i] = Math.min(in.bed()[i],identity.regionalMinY());
        return new CirqueWallHistory.Input(in.side(),in.bed(),floor,in.fractureDepth(),in.coldIce(),in.frostActivity(),
                in.meltSeason(),in.coldMeanAtInitialBedC(),in.cohesionPa(),in.initialAlluvialSolid(),in.coldAblation(),
                in.annualSnowWater(),in.annualSnowMeltWater());
    }

    static CirqueWallHistory.Result evolve(CirqueWallHistory.Input in, S2WorldNbt.Identity identity,
                                           S2BedrockLithologyField rock, int minNodeX, int minNodeZ, Runnable checkpoint) {
        return evolve(in, identity, rock, minNodeX, minNodeZ, checkpoint, COLD_STAGE_OFFSET_C);
    }

    static CirqueWallHistory.Result evolve(CirqueWallHistory.Input in, S2WorldNbt.Identity identity,
                                           S2BedrockLithologyField rock, int minNodeX, int minNodeZ,
                                           Runnable checkpoint, double coldStageOffsetC) {
        return evolve(in, identity, rock, minNodeX, minNodeZ, checkpoint, coldStageOffsetC, 0);
    }

    // Bounded-domain duration experiment; never selected by saved-world dispatch.
    static CirqueWallHistory.Result evolve(CirqueWallHistory.Input in, S2WorldNbt.Identity identity,
                                           S2BedrockLithologyField rock, int minNodeX, int minNodeZ,
                                           Runnable checkpoint, double coldStageOffsetC, int precedingColdStages) {
        return evolve(in, identity, rock, minNodeX, minNodeZ, checkpoint, coldStageOffsetC,
                precedingColdStages, CirqueIceTransport.STEP_YEARS);
    }

    static CirqueWallHistory.Result evolve(CirqueWallHistory.Input in, S2WorldNbt.Identity identity,
                                           S2BedrockLithologyField rock, int minNodeX, int minNodeZ,
                                           Runnable checkpoint, double coldStageOffsetC, int precedingColdStages, double iceStepYears) {
        return evolve(in,identity,rock,minNodeX,minNodeZ,checkpoint,coldStageOffsetC,precedingColdStages,iceStepYears,null);
    }

    static CirqueWallHistory.Result evolve(CirqueWallHistory.Input in, S2WorldNbt.Identity identity,
                                           S2BedrockLithologyField rock, int minNodeX, int minNodeZ,
                                           Runnable checkpoint, double coldStageOffsetC, int precedingColdStages, double iceStepYears,
                                           CirqueWallHistory.IcePulseObserver observer) {
        return evolve(in,identity,rock,minNodeX,minNodeZ,checkpoint,coldStageOffsetC,precedingColdStages,iceStepYears,observer,false);
    }

    static CirqueWallHistory.Result evolve(CirqueWallHistory.Input in, S2WorldNbt.Identity identity,
                                           S2BedrockLithologyField rock, int minNodeX, int minNodeZ,
                                           Runnable checkpoint, double coldStageOffsetC, int precedingColdStages, double iceStepYears,
                                           CirqueWallHistory.IcePulseObserver observer, boolean snowOnIce) {
        return evolve(in,identity,rock,minNodeX,minNodeZ,checkpoint,coldStageOffsetC,precedingColdStages,
                iceStepYears,observer,snowOnIce,null,false);
    }

    static CirqueWallHistory.Result evolveWithContact(CirqueWallHistory.Input in, S2WorldNbt.Identity identity,
            S2BedrockLithologyField rock, int minX, int minZ, Runnable checkpoint, CirqueWallHistory.WallVisibility visibility) {
        return evolveWithContact(in,identity,rock,minX,minZ,checkpoint,visibility,null);
    }

    static CirqueWallHistory.Result evolveWithContact(CirqueWallHistory.Input in, S2WorldNbt.Identity identity,
            S2BedrockLithologyField rock, int minX, int minZ, Runnable checkpoint,
            CirqueWallHistory.WallVisibility visibility, CirqueWallHistory.IcePulseObserver observer) {
        return evolveWallTrial(in,identity,rock,minX,minZ,checkpoint,visibility,observer,false);
    }

    static CirqueWallHistory.Result evolveWallTrial(CirqueWallHistory.Input in, S2WorldNbt.Identity identity,
            S2BedrockLithologyField rock, int minX, int minZ, Runnable checkpoint,
            CirqueWallHistory.WallVisibility visibility, CirqueWallHistory.IcePulseObserver observer, boolean layeredTalus) {
        return evolve(in,identity,rock,minX,minZ,checkpoint,COLD_STAGE_OFFSET_C,0,
                CirqueIceTransport.STEP_YEARS,observer,false,visibility,layeredTalus);
    }

    private static CirqueWallHistory.Result evolve(CirqueWallHistory.Input in, S2WorldNbt.Identity identity,
            S2BedrockLithologyField rock, int minNodeX, int minNodeZ, Runnable checkpoint, double coldStageOffsetC,
            int precedingColdStages, double iceStepYears, CirqueWallHistory.IcePulseObserver observer,
            boolean snowOnIce, CirqueWallHistory.WallVisibility visibility, boolean layeredTalus) {
        String model = identity.model();
        if (precedingColdStages != 0 && !S2MacroPatchEngine.hasElapsedRockTime(model))
            throw new IllegalArgumentException("Extended cold history requires elapsed rock time");
        if (S2MacroPatchEngine.STRATIGRAPHIC_HEADWALL_VERSION.equals(model) || S2MacroPatchEngine.hasDegreeDaySnow(model)) {
            CirqueWallHistory.ExposedRock exposedRock = (x,z,y) -> rock.fracturedColumn(
                    Math.multiplyExact(minNodeX+x,CirqueWallHistory.SPACING),
                    Math.multiplyExact(minNodeZ+z,CirqueWallHistory.SPACING),y);
            if (S2MacroPatchEngine.hasTransientCirqueClimate(model)) {
                var phases = stageClimate(in, identity, minNodeX, minNodeZ, checkpoint, coldStageOffsetC,
                        precedingColdStages, iceStepYears, observer, snowOnIce, visibility, layeredTalus);
                return CirqueWallHistory.evolveSynchronousIceRockWithClimate(in, checkpoint, exposedRock, minNodeX, minNodeZ,
                        phases, S2MacroPatchEngine.hasVectorIceFlux(model), S2MacroPatchEngine.hasMarginalHeadwalls(model),
                        S2MacroPatchEngine.hasSustainedCirques(model), S2MacroPatchEngine.hasTransientMargins(model),
                        S2MacroPatchEngine.hasIceHeatHistory(model), S2MacroPatchEngine.hasIceCargo(model),
                        S2MacroPatchEngine.hasIceStrainHeating(model), S2MacroPatchEngine.hasThermalIceFlow(model),
                        precedingColdStages == 0 && S2MacroPatchEngine.hasCirqueFlowEvidence(model), S2MacroPatchEngine.hasRetreatTalus(model),
                        S2MacroPatchEngine.hasWarmBedWork(model), S2MacroPatchEngine.hasCirqueTotalDischarge(model),
                        S2MacroPatchEngine.hasCausalBasalAbrasion(model));
            }
            if (S2MacroPatchEngine.hasSynchronousIceRock(model))
                return CirqueWallHistory.evolveSynchronousIceRock(in, checkpoint, exposedRock, minNodeX, minNodeZ);
            if (S2MacroPatchEngine.hasContinuousCirqueIce(model))
                return CirqueWallHistory.evolveContinuousIceTransport(in, checkpoint, exposedRock);
            if (S2MacroPatchEngine.hasFiniteIceTransport(model))
                return CirqueWallHistory.evolveIceTransport(in, checkpoint, exposedRock);
            if (S2MacroPatchEngine.CIRQUE_FACE_EXPOSURE_VERSION.equals(model))
                return CirqueWallHistory.evolveLocalFaceExposure(in, checkpoint, exposedRock);
            return CirqueWallHistory.evolveStratigraphicHeadwalls(in, checkpoint, exposedRock);
        }
        if (S2MacroPatchEngine.FACE_RECESSION_VERSION.equals(identity.model()))
            return CirqueWallHistory.evolveExposedFaceRecession(in, checkpoint);
        if (S2MacroPatchEngine.BASAL_SEDIMENT_VERSION.equals(identity.model()))
            return CirqueWallHistory.evolveThermalBasalSediment(in, checkpoint);
        if (S2MacroPatchEngine.EXPOSED_HEADWALL_VERSION.equals(identity.model()))
            return CirqueWallHistory.evolveExposedHeadwalls(in, checkpoint);
        if (S2MacroPatchEngine.hasDebrisTransport(identity.model()))
            return CirqueWallHistory.evolveDebrisTransport(in, checkpoint);
        if (S2MacroPatchEngine.hasConservativeHeadwaters(identity.model()))
            return CirqueWallHistory.evolveConservativeHeadwalls(in, checkpoint, CirqueWallHistory.OCCUPATION_YEARS);
        if (S2MacroPatchEngine.hasCoupledHeadwalls(identity.model())) return CirqueWallHistory.evolveCoupledHeadwalls(in, checkpoint);
        if (S2MacroPatchEngine.hasBasalThermalGate(identity.model())) return CirqueWallHistory.evolveThermalSliding(in, checkpoint);
        if (S2MacroPatchEngine.hasSliding(identity.model())) return CirqueWallHistory.evolveSliding(in, checkpoint);
        return CirqueWallHistory.evolveOccupation(in, checkpoint);
    }

    static java.util.function.IntFunction<CirqueWallHistory.Input> transientClimate(CirqueWallHistory.Input cold,
            S2WorldNbt.Identity identity, int minNodeX, int minNodeZ, Runnable checkpoint) {
        var phases = stageClimate(cold, identity, minNodeX, minNodeZ, checkpoint);
        double[] ground = iceBed(cold.bed(), cold.initialAlluvialSolid());
        double[] bare = new double[ground.length];
        return stage -> phases.beginStage(stage, cold.bed(), ground, bare);
    }

    static CirqueWallHistory.StageClimate stageClimate(CirqueWallHistory.Input cold, S2WorldNbt.Identity identity,
                                                         int minNodeX, int minNodeZ, Runnable checkpoint) {
        return stageClimate(cold, identity, minNodeX, minNodeZ, checkpoint, COLD_STAGE_OFFSET_C, 0,
                CirqueIceTransport.STEP_YEARS, null, false, null, false);
    }

    private static CirqueWallHistory.StageClimate stageClimate(CirqueWallHistory.Input cold, S2WorldNbt.Identity identity,
            int minNodeX, int minNodeZ, Runnable checkpoint, double coldStageOffsetC, int precedingColdStages, double iceStepYears,
            CirqueWallHistory.IcePulseObserver observer, boolean snowOnIce, CirqueWallHistory.WallVisibility visibility,
            boolean layeredTalus) {
        if (!Double.isFinite(coldStageOffsetC) || coldStageOffsetC < 0)
            throw new IllegalArgumentException("initial cold-stage departure");
        double warmingScale = coldStageOffsetC / COLD_STAGE_OFFSET_C;
        int side = cold.side(), count = cold.bed().length;
        double massBalanceBias = RetreatGroundOperator.massBalanceTemperatureBias(identity);
        double snowfallContrast = GlacialSnowSeason.contrast(identity);
        double[] amplitude = new double[count], moisture = new double[count];
        boolean aspectMelt = S2MacroPatchEngine.hasAspectMelt(identity.model());
        boolean surfaceBalance = S2MacroPatchEngine.hasIceSurfaceBalance(identity.model());
        boolean substepBalance = S2MacroPatchEngine.hasSubstepSurfaceBalance(identity.model());
        boolean evolvingSurface = S2MacroPatchEngine.hasEvolvingSurfaceClimate(identity.model());
        double[] latitudeField = evolvingSurface ? new double[count] : null;
        double[] iceSurface = evolvingSurface ? new double[count] : null;
        double[] solarFactor = aspectMelt && !evolvingSurface ? new double[count] : null;
        double[] initialGround = solarFactor != null ? iceBed(cold.bed(), cold.initialAlluvialSolid()) : null;
        for (int z = 0; z < side; z++) {
            checkpoint.run();
            int wz = (minNodeZ + z) * CirqueWallHistory.SPACING;
            for (int x = 0; x < side; x++) {
                int wx = (minNodeX + x) * CirqueWallHistory.SPACING;
                double latitude = PlanetaryCoordinateSystem.effectiveLatitude(wx, wz,
                        identity.equatorZ(), identity.planetWaveSeed());
                amplitude[z * side + x] = L7ClimateFields.calculateSeasonalAmplitude(latitude, identity.climateThermalCode());
                moisture[z * side + x] = L7ClimateFields.calculateMoisturePotential(latitude, identity.moistureClass());
                if (evolvingSurface) latitudeField[z * side + x] = latitude;
                else if (aspectMelt)
                    solarFactor[z * side + x] = GlacialSolarMelt.factorOnSurface(latitude, initialGround, side, x, z, CirqueWallHistory.SPACING);
            }
        }
        double[] mean = new double[count], frost = new double[count], snow = new double[count], melt = new double[count];
        var warmed = new CirqueWallHistory.Input(side, cold.bed(), cold.floor(), cold.fractureDepth(), cold.coldIce(),
                frost, cold.meltSeason(), mean, cold.cohesionPa(), cold.initialAlluvialSolid(), cold.coldAblation(), snow, melt);
        return new CirqueWallHistory.StageClimate() {
            @Override public boolean layersLocalTalus() {
                return layeredTalus || S2MacroPatchEngine.hasLayeredRetreatTalus(identity.model());
            }
            @Override public CirqueWallHistory.WallVisibility wallVisibility() { return visibility; }
            @Override public int precedingColdStages() { return precedingColdStages; }
            @Override public double iceStepYears() { return iceStepYears; }
            @Override public CirqueWallHistory.IcePulseObserver pulseObserver() { return observer; }
            @Override public boolean routesSnowOnIceSurface() { return snowOnIce; }
            @Override public boolean sharesExposureByDepth() { return S2MacroPatchEngine.hasSharedFaceExposure(identity.model()); }
            @Override public boolean updatesEachIceStep() { return substepBalance; }
            @Override public boolean updatesBedEachIceStep() { return S2MacroPatchEngine.hasDynamicIceBed(identity.model()); }
            @Override public boolean limitsWallLossToCurrentExposure() {
                return S2MacroPatchEngine.hasExposedWallStock(identity.model());
            }
            @Override public boolean usesElapsedRockTime() { return S2MacroPatchEngine.hasElapsedRockTime(identity.model()); }
            @Override public boolean sustainedColdStage(int stage) { return WARMING_C[stage] == 0; }
            @Override public CirqueWallHistory.Input beginStage(int stage, double[] rock, double[] ground, double[] ice) {
                return beginIceStep(stage, rock, ground, ice);
            }

            @Override public CirqueWallHistory.Input beginIceStep(int stage, double[] rock, double[] ground, double[] ice) {
                var forcing = at(stage, ground, ice);
                if (evolvingSurface) {
                    // Frost follows current rock elevation. Cover and ice affect
                    // exposure separately from the rock's air-temperature reference.
                    for (int i = 0; i < count; i++) {
                        double rockAir = mean[i] - L7ClimateFields.LAPSE_RATE * (rock[i] - cold.bed()[i]);
                        frost[i] = annualFrostFraction(rockAir, amplitude[i]);
                    }
                }
                return forcing;
            }

            @Override public CirqueWallHistory.Input at(int stage, double[] ground, double[] ice) {
                double change = WARMING_C[stage] * warmingScale;
                if (change == 0 && !surfaceBalance) return cold;
                checkpoint.run();
                if (evolvingSurface)
                    for (int i = 0; i < count; i++) iceSurface[i] = ground[i] + ice[i];
                for (int i = 0; i < count; i++) {
                    double temperature = cold.coldMeanAtInitialBedC()[i] + change;
                    mean[i] = temperature;
                    if (!evolvingSurface) frost[i] = annualFrostFraction(temperature, amplitude[i]);
                    double iceIndexMean = temperature + massBalanceBias;
                    // Thermal transport applies its own per-step lapse correction to mean[].
                    double lapse = surfaceBalance ? L7ClimateFields.LAPSE_RATE * (ground[i] + ice[i] - cold.bed()[i]) : 0;
                    if (surfaceBalance) iceIndexMean -= lapse;
                    snow[i] = GlacialSnowSeason.snowWater(temperature - lapse, iceIndexMean, amplitude[i], moisture[i], snowfallContrast);
                    melt[i] = RetreatGroundOperator.annualSnowMeltFromPositiveDegreeDays(iceIndexMean, amplitude[i]);
                    if (evolvingSurface && melt[i] > 0)
                        melt[i] *= GlacialSolarMelt.factorOnSurface(latitudeField[i], iceSurface, side,
                                i % side, i / side, CirqueWallHistory.SPACING);
                    else if (solarFactor != null) melt[i] *= solarFactor[i];
                }
                // Transport consumes each forcing before requesting the next one.
                return warmed;
            }
        };
    }

    private static double annualFrostFraction(double mean, double amplitude) {
        return (Math.asin(Math.clamp((-3-mean)/amplitude,-1,1))
                - Math.asin(Math.clamp((-8-mean)/amplitude,-1,1)))/Math.PI;
    }

    static int historyHalo(String model) {
        if (S2MacroPatchEngine.hasDynamicIceBed(model)) return CirqueWallHistory.DYNAMIC_BED_HALO + 1;
        if (S2MacroPatchEngine.hasAspectMelt(model)) return CirqueWallHistory.VECTOR_ICE_HALO + 1;
        if (S2MacroPatchEngine.hasVectorIceFlux(model)) return CirqueWallHistory.VECTOR_ICE_HALO;
        if (S2MacroPatchEngine.hasSynchronousIceRock(model)) return CirqueWallHistory.SPLIT_ICE_HALO;
        if (S2MacroPatchEngine.hasCirqueSnowRedistribution(model)) return CirqueWallHistory.SNOW_REDISTRIBUTION_HALO;
        if (S2MacroPatchEngine.CIRQUE_ICE_TRANSPORT_VERSION.equals(model)) return CirqueWallHistory.ICE_TRANSPORT_HALO;
        if (S2MacroPatchEngine.hasDebrisTransport(model)) return CirqueWallHistory.DEBRIS_TRANSPORT_HALO;
        if (S2MacroPatchEngine.hasConservativeHeadwaters(model)) return CirqueWallHistory.CONSERVATIVE_HALO;
        return S2MacroPatchEngine.hasSliding(model) ? CirqueWallHistory.SLIDING_HALO : CirqueWallHistory.CATCHMENT_HALO;
    }
}
