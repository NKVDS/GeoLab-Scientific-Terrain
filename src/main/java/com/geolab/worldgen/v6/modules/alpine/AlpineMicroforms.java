package com.geolab.worldgen.v6.modules.alpine;

import static com.geolab.worldgen.v6.core.V6DeterministicHash.clamp;
import static com.geolab.worldgen.v6.core.V6DeterministicHash.gradientNoise2D;
import static com.geolab.worldgen.v6.core.V6DeterministicHash.hashCoords;
import static com.geolab.worldgen.v6.core.V6DeterministicHash.mix64;
import static com.geolab.worldgen.v6.core.V6DeterministicHash.smoothRamp;
import static com.geolab.worldgen.v6.core.V6DeterministicHash.unitDouble;

import com.geolab.worldgen.geology.ScientificDepositType;
import com.geolab.worldgen.geology.ScientificRockType;
import com.geolab.worldgen.v6.modules.alpine.GlaciatedAlpineModule.AlpinePointContext;
import com.geolab.worldgen.v6.spi.ContactTransitionOperators;
import com.geolab.worldgen.v6.spi.V6ColumnProfile;
import com.geolab.worldgen.v6.spi.V6ColumnProfile.IcePhase;
import java.util.BitSet;

/** Small, compactly supported landforms riding on the alpine catchment geometry. */
final class AlpineMicroforms {
    static final int POND_CELL_M = 96;
    static final int POND_RADIUS_M = 9;
    private static final int POND_DIAMETER = POND_RADIUS_M * 2 + 1;
    private static final int POND_AREA = POND_DIAMETER * POND_DIAMETER;
    private static final int POND_SAMPLE_LIMIT = 96;

    private AlpineMicroforms() {}

    record Layers(ScientificDepositType deposit, int depositDepth, ScientificRockType clast, int clastDepth,
                  IcePhase icePhase, int iceDepth, int cavityDepth, boolean exposesIce) {}

    static Layers sample(AlpineSituation situation, AlpinePointContext c, long seed, long clastHash,
                         double slopeTan, PondCandidate pond) {
        return sample(situation, c, seed, clastHash, slopeTan, pond, false);
    }

    static Layers sample(AlpineSituation situation, AlpinePointContext c, long seed, long clastHash,
                         double slopeTan, PondCandidate pond, boolean routedIce) {
        return sample(situation, c, seed, clastHash, slopeTan, pond, routedIce, AlpineIceContact.Profile.LEGACY, slopeTan);
    }

    static Layers sample(AlpineSituation situation, AlpinePointContext c, long seed, long clastHash,
                         double slopeTan, PondCandidate pond, boolean routedIce, AlpineIceContact.Profile profile, double firnSlope) {
        return sample(situation,c,seed,clastHash,slopeTan,pond,routedIce,profile,firnSlope,false);
    }

    static Layers sample(AlpineSituation situation, AlpinePointContext c, long seed, long clastHash,
                         double slopeTan, PondCandidate pond, boolean routedIce, AlpineIceContact.Profile profile,
                         double firnSlope,boolean structural) {
        // Both tongue facies share the same ice and debris fields. A one-block
        // lithology contact under the ice must not switch the whole column.
        if (profile.watershed() && situation == AlpineSituation.CLEAN_RETREATING_ABLATION_TONGUE)
            situation = AlpineSituation.DEBRIS_MANTLED_SEMI_ABLATED_GLACIER;
        return switch (situation) {
            case ACTIVE_VALLEY_GLACIER_TRUNK, CLEAN_RETREATING_ABLATION_TONGUE,
                 DEBRIS_MANTLED_SEMI_ABLATED_GLACIER, GEOTHERMAL_ENHANCED_COLLAPSING_GLACIER ->
                    glacier(situation, c, seed, clastHash, slopeTan, pond, routedIce, profile, firnSlope);
            case TERMINAL_AND_RECESSIONAL_MORAINE_LOOPS ->
                    moraine(c,seed,clastHash,slopeTan,profile,structural);
            case TALUS_CONES_AND_COLLUVIAL_APRONS -> talus(c, seed, clastHash, slopeTan);
            case RELICT_ROCK_GLACIER_TONGUE -> rockGlacier(c, seed, clastHash);
            case PROGLACIAL_BRAIDED_OUTWASH_HEAD -> outwash(c,seed,slopeTan,profile);
            default -> null;
        };
    }

    private static Layers glacier(AlpineSituation situation, AlpinePointContext c,
                                  long seed, long clastHash, double slopeTan, PondCandidate pond,
                                  boolean routedIce, AlpineIceContact.Profile profile, double firnSlope) {
        double cross = c.skel().troughCrossDistM();
        double halfWidth = Math.max(30.0, c.skel().troughHalfWidthM());
        double transverse = cross / halfWidth;
        double progress = c.skel().longitudinalProgress01();
        double supply = c.skel().supraElaIceSupply();
        double warp = gradientNoise2D(seed ^ 0x1CE5_40BFL, c.worldX() / 87.0, c.worldZ() / 87.0);
        boolean sharedIce = profile != AlpineIceContact.Profile.LEGACY;
        double thicknessM = AlpineIceContact.valleyM(c, profile);
        double runnel = runoffThread(seed, c.worldX(), c.worldZ(), cross, halfWidth);
        double exposure = 1.0;
        if (sharedIce) {
            double heat = smoothRamp(90.0, 105.0, c.geothermal().heatFluxMwM2());
            if (profile.coupled() && !AlpineIceContact.basal(c, thicknessM).temperate()) heat = 0;
            double retention = heat == 0 ? 1.0 : thermalRetention(c, seed, runnel, heat, profile);
            thicknessM = AlpineIceContact.thicknessM(c, firnSlope, thicknessM, retention, profile);
            exposure = AlpineIceContact.valleyExposure(c.skel().cirqueBowlAffinity()) * (1.0 - heat);
        }
        double core = smoothRamp(4.0, 13.0, thicknessM) * exposure;
        boolean responsive=profile==AlpineIceContact.Profile.CATCHMENT;
        double span=Math.sqrt(thicknessM*halfWidth);
        double extension=smoothRamp(0.04,0.31,slopeTan)*smoothRamp(0.16,0.52,supply);
        double along=progress*Math.max(halfWidth,c.skel().cirqueOuterReachM());
        double crevasse;
        if (responsive) {
            double spacing=Math.max(1,span*(0.95-0.5*extension));
            double stressArc=along+span*(0.29*warp-0.43*transverse*transverse);
            crevasse=thicknessM*0.32*extension*jitteredRibbon(seed^0xC2E7_455EL,
                    stressArc,spacing,spacing*0.025,spacing*0.14)*core;
        } else crevasse=crevasseCutM(seed, progress, cross, warp, slopeTan)*core;
        double meltIncision = 3.8 * runnel * core * smoothRamp(0.33, 0.58, progress);
        double activeInfluence = (1.0 - smoothRamp(0.41, 0.57, progress))
                * smoothRamp(-500.0, -290.0, c.rawBedElevationM() - c.localElaM())
                * smoothRamp(0.22, 0.50, supply);
        double exposedCut = Math.max(crevasse * (0.26 + 0.74 * activeInfluence),
                meltIncision * (1.0 - 0.45 * activeInfluence));
        if (profile.coupled() && c.skel().region() != null) {
            // A steep receiving reach and supported ice are both needed for intersecting fracture bands.
            double step = brokenIceSupport(c.skel().region().valley().grade(), slopeTan, supply, thicknessM);
            double crossCut = responsive ? smoothRamp(0.2,0.73,transverse)
                    *jitteredRibbon(seed^0xBBC190L,cross+along+span*warp,Math.max(1,span),0.55,2.8)
                    : jitteredRibbon(seed ^ 0xBBC190L, cross + 11 * warp, 14, 0.65, 2.8);
            double transverseCut = responsive ? crevasse/Math.max(1,thicknessM*0.32)
                    : jitteredRibbon(seed ^ 0x1FF119L, progress * 550 + 7 * warp, 21, 0.85, 3.7);
            exposedCut = Math.max(exposedCut, Math.min(9, thicknessM * 0.48)
                    * Math.max(crossCut, transverseCut) * core * step);
        }
        double edge=responsive ? 0.84*(1-0.23*AlpineIceContact.limits(c).confinement()
                -0.14*smoothRamp(0,1,supply)) : 0.64;
        double sideMoraine = line(transverse-edge-0.07*warp,0.018,0.057)
                *smoothRamp(0.07,0.28,progress);
        double medialMoraine = routedIce ? 0 : line(transverse - 0.13 - 0.10 * warp, 0.012, 0.041)
                * smoothRamp(0.47, 0.84, supply)
                * smoothRamp(0.18, 0.65, c.skel().hangingTributaryAffinity());
        double moraineRibbon = Math.max(sideMoraine, medialMoraine) * core;
        double cover = 0.0;
        double shield = 0.0;
        int cavity = 0;
        IcePhase icePhase;

        switch (situation) {
            case ACTIVE_VALLEY_GLACIER_TRUNK -> {
                cover = 2.5 * moraineRibbon;
                thicknessM -= exposedCut;
                icePhase = IcePhase.DENSE_GLACIER_CORE;
            }
            case CLEAN_RETREATING_ABLATION_TONGUE -> {
                cover = 2.0 * moraineRibbon;
                thicknessM -= exposedCut;
                icePhase = IcePhase.ABLATING_SURFACE_ICE;
            }
            case DEBRIS_MANTLED_SEMI_ABLATED_GLACIER -> {
                double patches = gradientNoise2D(seed ^ 0xDEB2_1501L, c.worldX() / 31.0, c.worldZ() / 31.0);
                double debrisSupply = 1.0 - smoothRamp(115.0, 190.0, c.bedLitho().ucsMpa());
                if (profile.watershed()) {
                    debrisSupply = 0.55 * smoothRamp(0.36,0.73,progress) + 0.45 * smoothRamp(0.25,0.80,transverse);
                }
                double debris = smoothRamp(-0.33, 0.40, patches + 0.40 * debrisSupply);
                double mantleMask = Math.max(debris * (1.0 - 0.95 * runnel), moraineRibbon);
                cover = (1.0 + 4.0 * mantleMask) * core * smoothRamp(0.08, 0.52, mantleMask);
                double kettle = pond == null ? 0 : pond.depressionAt(c.worldX(), c.worldZ()) * core;
                cover *= 1.0 - smoothRamp(0.0, 4.0, kettle);
                if (profile.watershed())
                    cover *= 1 - smoothRamp(0.48, 1.25, firnSlope);
                if (profile.coupled()) {
                    // Format 14 uses the same retained mantle as the annual ice budget.
                    double depth = profile != AlpineIceContact.Profile.COUPLED ? Math.round(cover)
                            : 0.02 * mantleMask + 0.46 * mantleMask * mantleMask;
                    shield = 4.0 * (1.0 - AlpineSurface.debrisMeltFactor(depth)) * core - meltIncision;
                    if (profile.watershed())
                        shield = 2.5 * (1 - AlpineSurface.debrisMeltFactor(cover)) * core * smoothRamp(0, 1, cover)
                                - Math.max(meltIncision, exposedCut * (1 - smoothRamp(0, 2, cover)));
                } else {
                    shield = 6.5 * (mantleMask - 0.32) * core - meltIncision;
                }
                shield -= kettle;
                icePhase = IcePhase.ABLATING_SURFACE_ICE;
            }
            case GEOTHERMAL_ENHANCED_COLLAPSING_GLACIER -> {
                double collapsedRoof = collapse(c, seed, runnel);
                if (profile.coupled() && !AlpineIceContact.basal(c, thicknessM).temperate()) {
                    icePhase = IcePhase.COLD_BASED_ICE;
                    break;
                }
                if (profile.bridged()) {
                    var opening = AlpineBasalMelt.open(thicknessM, runnel, collapsedRoof);
                    thicknessM = opening.grossM();
                    cavity = opening.cavityM();
                } else {
                    if (!sharedIce) thicknessM *= thermalFactor(c, collapsedRoof);
                    double collapseMargin = line(collapsedRoof - 0.27, 0.10, 0.27);
                    cavity = (int) Math.round(4.0 * Math.max(runnel, collapseMargin));
                }
                icePhase = IcePhase.TEMPERATE_PACKED_ICE;
            }
            default -> throw new IllegalArgumentException("Not a glacier situation: " + situation);
        }

        int ice = Math.max(0, (int) Math.round(thicknessM + shield));
        if (ice == 0) {
            return new Layers(ScientificDepositType.GLACIAL_TILL, 1, null, 0, IcePhase.NONE, 0, 0, false);
        }
        if (icePhase == IcePhase.DENSE_GLACIER_CORE && c.geothermal().heatFluxMwM2() >= 105.0) {
            icePhase = IcePhase.TEMPERATE_PACKED_ICE;
        }
        int mantle = (int) Math.round(cover);
        ScientificRockType clast = null;
        if (mantle > 0) {
            icePhase = IcePhase.DEBRIS_MANTLED_ICE_CORE;
            double blockField = gradientNoise2D(seed ^ 0xB01D_1501L, c.worldX() / 7.0, c.worldZ() / 7.0);
            if (mantle >= 1 && blockField > 0.16) {
                clast = c.skel().upstreamProvenance().sampleClast(mix64(clastHash));
            }
        }
        return new Layers(ScientificDepositType.GLACIAL_TILL, Math.max(1, mantle), clast,
                clast == null ? 0 : 1, icePhase, ice, Math.min(cavity, Math.max(0, ice - 4)),
                exposedCut >= 1.25 || pond != null);
    }

    static double linkedFirnM(AlpinePointContext c, double slopeTan, long seed, AlpineIceContact.Profile profile) {
        double heat = smoothRamp(90.0, 105.0, c.geothermal().heatFluxMwM2());
        if (profile.coupled() && !AlpineIceContact.basal(c,
                AlpineIceContact.valleyM(c, profile)).temperate()) heat = 0;
        double retention = 1.0;
        if (heat > 0.0) {
            double runnel = runoffThread(seed, c.worldX(), c.worldZ(), c.skel().troughCrossDistM(),
                    Math.max(30.0, c.skel().troughHalfWidthM()));
            retention = thermalRetention(c, seed, runnel, heat, profile);
        }
        return AlpineIceContact.thicknessM(c, slopeTan, AlpineIceContact.valleyM(c, profile), retention, profile);
    }

    private static double collapse(AlpinePointContext c, long seed, double runnel) {
        double pitting = gradientNoise2D(seed ^ 0x6E07_4E2AL, c.worldX() / AlpineBasalMelt.PIT_SCALE_M, c.worldZ() / AlpineBasalMelt.PIT_SCALE_M);
        return smoothRamp(0.18, 0.64, -pitting + 0.3 * runnel);
    }

    private static double thermalFactor(AlpinePointContext c, double collapsedRoof) {
        double thermal = smoothRamp(105.0, 150.0, c.geothermal().heatFluxMwM2());
        return (0.66 - 0.24 * thermal) * (1.0 - collapsedRoof);
    }

    private static double thermalRetention(AlpinePointContext c, long seed, double runnel, double heat,
                                           AlpineIceContact.Profile profile) {
        // Format 10 accounts for local failure separately, after the regional response.
        double remaining = thermalFactor(c, profile.bridged() ? 0 : collapse(c, seed, runnel));
        return 1.0 - heat * (1.0 - remaining);
    }

    static Layers valleyDrift(AlpinePointContext c, long seed, long clastHash, double slopeTan) {
        // A shared deposition field gives thin edges to valley fill and abandoned till ridges.
        int x = c.worldX(), z = c.worldZ();
        double width = c.skel().troughHalfWidthM();
        double cross = c.skel().troughCrossDistM();
        double drift = gradientNoise2D(seed ^ 0xD151L, x / 27.0, z / 27.0);
        double wash = gradientNoise2D(seed ^ 0xD152L, x / 8.0, z / 8.0);
        double retention = 1.0 - smoothRamp(0.18, 0.67, slopeTan);
        double lateral = 1.0 - smoothRamp(0.38, 0.86, cross / width);
        double supply = clamp(0.9 + 0.65 * c.skel().supraElaIceSupply() + drift + 0.45 * wash, 0.0, 2.5);
        int depth = (int) Math.round(1.75 * supply * retention * lateral);
        if (depth == 0) return new Layers(null, 0, null, 0, IcePhase.NONE, 0, 0, false);
        boolean sorted = cross < width * (0.13 + 0.12 * drift + 0.06 * wash)
                && c.skel().longitudinalProgress01() > 0.45;
        var deposit = sorted ? ScientificDepositType.ALLUVIAL_GRAVEL : ScientificDepositType.GLACIAL_TILL;
        var rock = !sorted && wash > 0.36 && depth > 1
                ? c.skel().upstreamProvenance().sampleClast(mix64(clastHash)) : null;
        return new Layers(deposit, depth, rock, rock == null ? 0 : 1, IcePhase.NONE, 0, 0, false);
    }

    static boolean moraineCandidate(AlpinePointContext c) {
        var m=AlpineIceContact.limits(c);
        double p=c.skel().longitudinalProgress01();
        return c.skel().region().inheritedScour()>0 && m.former()>m.front()
                && p>=m.front() && p<=m.former()+m.belt();
    }

    static boolean outwashCandidate(AlpinePointContext c) {
        var m=AlpineIceContact.limits(c);
        return c.skel().longitudinalProgress01()>Math.max(m.front(),m.former()+m.belt())
                && c.skel().region().inheritedScour()>0 && c.skel().region().valley().grade()<0.28
                && (c.skel().supraElaIceSupply()>0 || c.skel().region().history().retreat()>0);
    }

    private static double preservedRidge(AlpinePointContext c,double drift,double supply,double breach) {
        var s=c.skel();
        var m=AlpineIceContact.limits(c);
        double gap=m.former()-m.front();
        if (gap<=0 || supply<=0) return 0;
        double cross=s.troughCrossDistM()/s.troughHalfWidthM();
        double source=supply*(1-0.47*smoothRamp(90,235,c.bedLitho().ucsMpa()));
        double band=Math.min(m.belt(),gap)*Math.sqrt(source);
        double arc=s.longitudinalProgress01()+band*(cross*cross+0.24*drift);
        double end=line(arc-m.former(),band*0.08,band);
        // A secondary ridge needs a separate bedrock pinning point within
        // the deglaciated reach. Close or unconfined margins can leave none.
        double pin=smoothRamp(0.12,0.52,s.region().valley().grade())*m.confinement();
        double retreat=s.region().history().retreat();
        double setback=gap*retreat*(0.36+0.44*pin);
        double inner=setback>band ? pin*line(arc-m.former()+setback,band*0.07,band*0.75) : 0;
        double lateral=line(cross-0.79+0.19*m.confinement()-0.09*drift,0.02,0.13);
        double flank=lateral*m.confinement()*smoothRamp(0,band,arc-m.front())
                *(1-smoothRamp(m.former()-band,m.former()+band,arc));
        double height=Math.sqrt(s.troughHalfWidthM())*source*(1-breach);
        return height*Math.max(flank,Math.max(end,inner)*(1-smoothRamp(0.56,0.9,cross)));
    }

    private static Layers moraine(AlpinePointContext c,long seed,long clastHash,double slopeTan,
                                  AlpineIceContact.Profile profile,boolean structural) {
        boolean coupled=profile.coupled();
        double cross = c.skel().troughCrossDistM();
        double width = Math.max(30.0, c.skel().troughHalfWidthM());
        double drift = gradientNoise2D(seed ^ 0x402A_19EL, c.worldX() / 109.0, c.worldZ() / 109.0);
        double breach = runoffThread(seed, c.worldX(), c.worldZ(), cross, width);
        double glacialRelief = c.skel().summitElevationM() - c.localElaM();
        double supply = smoothRamp(-260.0, 360.0, glacialRelief);
        if (coupled && c.skel().region() != null) {
            var history = c.skel().region().history();
            supply = c.skel().region().inheritedScour() * (0.35 + 0.65 * history.retreat());
        }
        double progress = c.skel().longitudinalProgress01();
        double height = profile==AlpineIceContact.Profile.CATCHMENT ? preservedRidge(c,drift,supply,breach)
                : coupled && c.skel().region() != null
                ? inheritedMoraine(progress, cross / width, drift, supply, breach, c.skel().region().history().retreat())
                : moraineHeightM(progress, cross / width, drift, supply, breach);
        if (structural && profile!=AlpineIceContact.Profile.CATCHMENT) {
            double confined=1-smoothRamp(48,106,width);
            double fraction=cross/width;
            double lateral=line(fraction-0.64-0.09*drift,0.025,0.16)
                    *smoothRamp(0.69,0.75,progress)*(1-smoothRamp(0.795,0.86,progress));
            double debris=gradientNoise2D(seed^0x7772L,c.worldX()/24.0,c.worldZ()/24.0);
            double stagnant=smoothRamp(0.45,0.9,c.skel().region().history().retreat())
                    *(1-confined)*(1-smoothRamp(0.24,0.76,fraction));
            double hummocks=5*smoothRamp(-0.5,0.42,debris)*stagnant;
            height=Math.max(height*(1-0.6*confined),supply*(1-breach)*(8*lateral*confined+hummocks));
        }
        height *= 1.0 - smoothRamp(0.64, 1.10, slopeTan);
        int depth = (int) Math.round(height);
        if (depth <= 0) {
            return new Layers(null, 0, null, 0, IcePhase.NONE, 0, 0, false);
        }
        double blockField = gradientNoise2D(seed ^ 0xB01D_19EL, c.worldX() / 8.0, c.worldZ() / 8.0);
        ScientificRockType boulder = depth > 1 && blockField > -0.12
                ? c.skel().upstreamProvenance().sampleClast(mix64(clastHash)) : null;
        return new Layers(ScientificDepositType.GLACIAL_TILL, depth, boulder, boulder == null ? 0 : 1,
                IcePhase.NONE, 0, 0, false);
    }

    private static Layers talus(AlpinePointContext c, long seed, long clastHash, double slopeTan) {
        double width = Math.max(30.0, c.skel().troughHalfWidthM());
        double cross = c.skel().troughCrossDistM() / width;
        double phi = clamp(c.bedLitho().frictionAngleDeg(), 29.0, 38.5);
        double reposeTan = Math.tan(Math.toRadians(phi));
        double sourceGully = smoothRamp(0.12, 0.86, 0.5 + 0.5 * gradientNoise2D(
                seed ^ 0x51A1_9E35L, c.worldX() / 88.0, c.worldZ() / 88.0));
        double releaseM = 30.0 + 25.0 * sourceGully;
        double fromWallM = Math.max(0.0, (1.38 - cross) * width);
        double stableSlope = 1.0 - smoothRamp(reposeTan * 0.50, reposeTan * 0.72, slopeTan);
        double wallWedgeM = 0.25 * ContactTransitionOperators.talusReposeElevationM(0.0, releaseM, fromWallM, phi)
                * (1.0 - smoothRamp(1.25, 1.58, cross))
                * smoothRamp(0.56, 0.86, cross);
        double lowerFoot = smoothRamp(220.0, 285.0, c.skel().distToSummitM())
                * (1.0 - smoothRamp(425.0, 510.0, c.skel().distToSummitM()));
        double apronM = Math.max(wallWedgeM, 4.0 * lowerFoot * sourceGully) * stableSlope;
        int depth = (int) Math.round(Math.min(8.0, apronM));
        if (depth <= 0) {
            boolean regolith = slopeTan < 0.51 && sourceGully > 0.38;
            return new Layers(regolith ? ScientificDepositType.WEATHERED_REGOLITH : null,
                    regolith ? 1 : 0, null, 0, IcePhase.NONE, 0, 0, false);
        }
        double coarseToe = Math.max(smoothRamp(4.0, 26.0, fromWallM), lowerFoot);
        double blockField = gradientNoise2D(seed ^ 0xB01D_721EL, c.worldX() / 8.0, c.worldZ() / 8.0);
        ScientificRockType block = coarseToe > 0.16 && blockField > -0.10
                ? c.skel().upstreamProvenance().sampleClast(mix64(clastHash)) : null;
        return new Layers(ScientificDepositType.TALUS_BRECCIA, depth, block, block == null ? 0 : 1,
                IcePhase.NONE, 0, 0, false);
    }

    private static Layers rockGlacier(AlpinePointContext c, long seed, long clastHash) {
        double cross = c.skel().troughCrossDistM() / Math.max(30.0, c.skel().troughHalfWidthM());
        double progress = c.skel().longitudinalProgress01();
        double lobe = line(cross - 0.61, 0.11, 0.28) * smoothRamp(0.17, 0.27, progress)
                * (1.0 - smoothRamp(0.56, 0.63, progress));
        double warp = gradientNoise2D(seed ^ 0x8C61_AC1EL, c.worldX() / 61.0, c.worldZ() / 61.0);
        double stripes = 0.62 + 0.38 * jitteredRibbon(seed ^ 0x8C61_AC1EL,
                progress * 380.0 + 16.0 * cross * cross + 10.0 * warp, 23.0, 1.0, 6.0);
        int ice = (int) Math.round(9.0 * lobe * stripes);
        if (ice <= 0) {
            return new Layers(null, 0, null, 0, IcePhase.NONE, 0, 0, false);
        }
        int cover = Math.max(1, (int) Math.round(6.0 * lobe * stripes));
        double blockField = gradientNoise2D(seed ^ 0xB01D_AC1EL, c.worldX() / 7.0, c.worldZ() / 7.0);
        ScientificRockType clast = blockField > 0.05
                ? c.skel().upstreamProvenance().sampleClast(mix64(clastHash)) : null;
        return new Layers(ScientificDepositType.WEATHERED_REGOLITH, cover, clast, clast == null ? 0 : 1,
                IcePhase.DEBRIS_MANTLED_ICE_CORE, ice, 0, false);
    }

    private static Layers outwash(AlpinePointContext c,long seed,double slopeTan,AlpineIceContact.Profile profile) {
        double cross = c.skel().troughCrossDistM();
        double width = Math.max(30.0, c.skel().troughHalfWidthM());
        double channel = runoffThread(seed, c.worldX(), c.worldZ(), cross, width);
        double widthMask = 1.0 - smoothRamp(0.49, 0.81, cross / width);
        double downstream, capacity;
        if (profile==AlpineIceContact.Profile.CATCHMENT) {
            var m=AlpineIceContact.limits(c);
            double edge=Math.max(m.front(),m.former()+m.belt());
            downstream=smoothRamp(edge,1,c.skel().longitudinalProgress01());
            double supply=c.skel().region().inheritedScour()*c.skel().region().history().retreat();
            capacity=Math.sqrt(width)*supply*(1-m.confinement());
        } else {
            downstream=smoothRamp(0.84,0.96,c.skel().longitudinalProgress01());
            capacity=6;
        }
        double fan = widthMask * downstream * (1.0 - smoothRamp(0.22, 0.60, slopeTan));
        int barDepth = (int) Math.round(capacity * fan * (1.0 - 0.94 * channel));
        if (barDepth <= 0) {
            return new Layers(null, 0, null, 0, IcePhase.NONE, 0, 0, false);
        }
        ScientificDepositType sediment = channel > 0.52 && slopeTan < 0.12
                ? ScientificDepositType.ALLUVIAL_SILT : ScientificDepositType.ALLUVIAL_GRAVEL;
        return new Layers(sediment, barDepth, null, 0, IcePhase.NONE, 0, 0, false);
    }

    static double crevasseCutM(long seed, double progress, double crossM, double warp, double slopeTan) {
        double acrossIceM = progress * 520.0 - 0.0018 * crossM * crossM + 8.5 * warp;
        double tensileStress = smoothRamp(0.04, 0.24, slopeTan) * (1.0 - smoothRamp(0.72, 1.24, slopeTan));
        return 8.0 * tensileStress * jitteredRibbon(seed ^ 0xC2E7_455EL, acrossIceM, 31.0, 1.2, 4.7);
    }

    static double brokenIceSupport(double reachGrade, double slope, double supply, double ice) {
        return smoothRamp(0.13, 0.48, reachGrade) * smoothRamp(0.28, 0.84, slope)
                * smoothRamp(0.22, 0.53, supply) * smoothRamp(8, 18, ice);
    }

    static double inheritedMoraine(double progress, double transverse, double drift, double supply,
                                    double breach, double retreat) {
        double arc = progress + 0.095 * transverse * transverse + 0.012 * drift;
        double outer = 0.796 + 0.032 * supply;
        double main = 12 * line(arc - outer, 0.003, 0.017);
        double inner = 9 * line(arc - (outer - 0.048 * retreat), 0.003, 0.016)
                * smoothRamp(0.25, 0.60, retreat);
        double late = 5 * line(arc - (outer - 0.089 * retreat), 0.002, 0.013)
                * smoothRamp(0.60, 0.95, retreat);
        double extent = smoothRamp(0.71, 0.731, progress) * (1 - smoothRamp(0.825, 0.84, progress));
        return Math.max(main, Math.max(inner, late)) * extent * supply
                * (1 - smoothRamp(0.59, 0.84, transverse)) * (1 - breach);
    }

    static double moraineHeightM(double progress, double transverse, double drift, double supply, double breach) {
        double sideSupport = 1.0 - smoothRamp(0.59, 0.84, transverse);
        double arc = progress + 0.095 * transverse * transverse + 0.012 * drift;
        double ridge = Math.max(16.0 * line(arc - 0.788, 0.004, 0.027),
                Math.max(9.0 * line(arc - 0.746, 0.003, 0.020), 6.0 * line(arc - 0.829, 0.002, 0.014)));
        double toe = smoothRamp(0.71, 0.735, progress) * (1.0 - smoothRamp(0.822, 0.84, progress));
        return ridge * sideSupport * toe * supply * (1.0 - breach);
    }

    static double runoffThread(long seed, int x, int z, double crossM, double halfWidth) {
        double warp = gradientNoise2D(seed ^ 0xB2A1_D001L, x / 73.0, z / 73.0);
        double braid = gradientNoise2D(seed ^ 0x7E17_AF91L, x / 127.0, z / 127.0);
        double central = line(crossM - (2.0 + 3.5 * warp), 1.3, 4.0);
        double tributaryCenter = 5.0 + halfWidth * smoothRamp(0.14, 0.64, braid) * 0.29;
        double tributary = line(crossM - tributaryCenter, 0.7, 3.3) * smoothRamp(-0.57, -0.12, braid);
        return Math.max(central, tributary);
    }

    private static double jitteredRibbon(long seed, double location, double spacing, double inner, double outer) {
        int station = (int) Math.floor(location / spacing);
        double shift = 0.30 + 0.40 * unitDouble(hashCoords(seed, station, 0));
        return line(location - (station + shift) * spacing, inner, outer);
    }

    private static double line(double signedDistance, double inner, double outer) {
        return 1.0 - smoothRamp(inner, outer, Math.abs(signedDistance));
    }

    record PondCandidate(int x, int z) {
        double depressionAt(int worldX, int worldZ) {
            double radius = Math.hypot(worldX - x, worldZ - z);
            return 7.0 * (1.0 - smoothRamp(1.5, POND_RADIUS_M - 1.0, radius));
        }
    }

    static PondCandidate pondCandidate(long seed, int worldX, int worldZ) {
        int cellX = Math.floorDiv(worldX, POND_CELL_M);
        int cellZ = Math.floorDiv(worldZ, POND_CELL_M);
        PondCandidate candidate = pondCandidateForCell(seed, cellX, cellZ);
        int dx = worldX - candidate.x();
        int dz = worldZ - candidate.z();
        return dx * dx + dz * dz <= POND_RADIUS_M * POND_RADIUS_M ? candidate : null;
    }

    static PondCandidate pondCandidateForCell(long seed, int cellX, int cellZ) {
        long key = hashCoords(seed ^ 0x9E37_10DEL, cellX, cellZ);
        int inset = POND_RADIUS_M + 2;
        int jitterWidth = POND_CELL_M - inset * 2;
        int anchorX = cellX * POND_CELL_M + inset + (int) (jitterWidth * unitDouble(key));
        int anchorZ = cellZ * POND_CELL_M + inset + (int) (jitterWidth * unitDouble(mix64(key)));
        return new PondCandidate(anchorX, anchorZ);
    }

    record PondSurface(int gradeY, boolean iceSupportsWater, boolean standingWater) {}

    @FunctionalInterface
    interface PondTerrain {
        PondSurface at(int x, int z);
    }

    static final class PondLayout {
        static final PondLayout EMPTY = new PondLayout(V6ColumnProfile.NO_WATER, new BitSet(0));
        private final int levelY;
        private final BitSet wetColumns;

        private PondLayout(int levelY, BitSet wetColumns) {
            this.levelY = levelY;
            this.wetColumns = wetColumns;
        }

        int waterYAt(int dx, int dz) {
            return Math.abs(dx) <= POND_RADIUS_M && Math.abs(dz) <= POND_RADIUS_M && wetColumns.get(index(dx, dz))
                    ? levelY : V6ColumnProfile.NO_WATER;
        }
    }

    // Explore the connected depression itself, sampling the same integer floors later placed as blocks.
    // A wet cell at the limit certifies an open route out of the candidate area, so it cannot retain this head.
    static PondLayout provePond(PondCandidate anchor, PondTerrain terrain) {
        PondSurface center = terrain.at(anchor.x(), anchor.z());
        if (!center.iceSupportsWater() || center.standingWater() || center.gradeY() > 3994) return PondLayout.EMPTY;
        int levelY = center.gradeY() + 2;
        BitSet seen = new BitSet(POND_AREA);
        BitSet wet = new BitSet(POND_AREA);
        int[] queue = new int[POND_AREA];
        int tail = 1;
        int samples = 1;
        queue[0] = index(0, 0);
        wet.set(queue[0]);
        seen.set(queue[0]);
        for (int head = 0; head < tail; head++) {
            int current = queue[head];
            int dx = current % POND_DIAMETER - POND_RADIUS_M;
            int dz = current / POND_DIAMETER - POND_RADIUS_M;
            if (dx * dx + dz * dz >= (POND_RADIUS_M - 1) * (POND_RADIUS_M - 1)) return PondLayout.EMPTY;
            for (int edge = 0; edge < 4; edge++) {
                int neighbor = current + switch (edge) {
                    case 0 -> -1;
                    case 1 -> 1;
                    case 2 -> -POND_DIAMETER;
                    default -> POND_DIAMETER;
                };
                if (seen.get(neighbor)) continue;
                if (++samples > POND_SAMPLE_LIMIT) return PondLayout.EMPTY;
                seen.set(neighbor);
                int nx = anchor.x() + neighbor % POND_DIAMETER - POND_RADIUS_M;
                int nz = anchor.z() + neighbor / POND_DIAMETER - POND_RADIUS_M;
                PondSurface next = terrain.at(nx, nz);
                if (next.standingWater()) return PondLayout.EMPTY;
                if (next.gradeY() >= levelY) continue;
                if (!next.iceSupportsWater() || levelY - next.gradeY() > 4) return PondLayout.EMPTY;
                wet.set(neighbor);
                queue[tail++] = neighbor;
            }
        }
        return tail < 6 ? PondLayout.EMPTY : new PondLayout(levelY, wet);
    }

    private static int index(int dx, int dz) {
        return (dz + POND_RADIUS_M) * POND_DIAMETER + dx + POND_RADIUS_M;
    }

}
