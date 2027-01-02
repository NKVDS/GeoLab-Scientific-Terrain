// SPDX-License-Identifier: AGPL-3.0-only
package com.geolab.worldgen.v6.modules.alpine;

import static com.geolab.worldgen.v6.core.V6DeterministicHash.clamp;
import static com.geolab.worldgen.v6.core.V6DeterministicHash.smoothRamp;

import com.geolab.worldgen.v6.core.V6WorldIdentity;
import com.geolab.worldgen.v6.modules.alpine.GlaciatedAlpineModule.AlpinePointContext;
import com.geolab.worldgen.v6.spi.ContactTransitionOperators;

/** Continuous support of grounded ice at the valley margins and the firn-to-trunk contact.
 * The masks are dimensionless except for the elevation relative to the local ELA (metres).
 * They act before voxel rounding, crevasses, debris insulation and water placement.
 */
final class AlpineIceContact {
    private AlpineIceContact() {}

    enum Profile {
        LEGACY, LINKED, PARABOLIC, BRIDGED, COUPLED, ROUTED, WATERSHED, CATCHMENT;

        boolean watershed() { return this == WATERSHED || this == CATCHMENT; }
        boolean coupled() { return this == COUPLED || this == ROUTED || watershed(); }
        boolean bridged() { return this == BRIDGED || coupled(); }

        static Profile forWorld(V6WorldIdentity identity) {
            if (identity.usesCatchmentJudgment()) return CATCHMENT;
            if (identity.usesAlpineWatersheds()) return WATERSHED;
            if (identity.usesAlpineTransfers()) return ROUTED;
            if (identity.usesAlpineSurface()) return COUPLED;
            if (identity.usesBasalOpenings()) return BRIDGED;
            if (identity.usesValleyIceProfile()) return PARABOLIC;
            return identity.usesCirqueBasins() ? LINKED : LEGACY;
        }

        double section(double transverse) {
            if (this == LEGACY || this == LINKED) return 1.0 - smoothRamp(0.62, 0.84, transverse);
            // A parabolic trough beneath a level transverse ice surface has
            // H(x)/H(0) = 1 - (x/R)^2. Keep the inherited margin and centre flux.
            // The integral over half the section is 2R/3, with no flat inner shelf.
            return Math.max(0, 1 - transverse * transverse / (0.84 * 0.84));
        }
    }

    // Distances are normalised to the surveyed valley, with separate modern
    // and inherited margins. Weak supply can leave no tongue or preserved ridge.
    record Limits(double front, double former, double belt, double confinement) {}

    static Limits limits(AlpinePointContext c) {
        var s=c.skel();
        var history=s.region().history();
        double relief=Math.max(1,s.summitElevationM()-s.valleyFloorBaseM());
        double width=s.troughHalfWidthM();
        double confinement=smoothRamp(0.75,3.5,Math.sqrt(relief)/Math.sqrt(width*5))
                *smoothRamp(0,0.32,s.longitudinalSlope());
        double formerHead=clamp((s.summitElevationM()-history.formerElaM())/relief,0,1);
        double inherited=smoothRamp(0.08,0.86,history.scour());
        double former=clamp(Math.sqrt(formerHead*inherited)*(0.78+0.19*confinement),0,1);
        double modernHead=clamp((s.summitElevationM()-c.localElaM())/relief,0,1);
        double supply=smoothRamp(0.15,0.88,s.supraElaIceSupply());
        double front=clamp(Math.sqrt(modernHead*supply)*(0.86+0.12*confinement)
                *(1-0.22*history.retreat()),0,1);
        double belt=width/(relief+width)*(0.64+0.36*inherited);
        return new Limits(front,former,belt,confinement);
    }

    static double valleyM(AlpinePointContext c, Profile profile) {
        double transverse = c.skel().troughCrossDistM() / Math.max(30.0, c.skel().troughHalfWidthM());
        if (profile==Profile.CATCHMENT) {
            var m=limits(c);
            double front=m.front()*(1-(0.14+0.15*m.confinement())*transverse*transverse);
            if (front<=0 || c.skel().longitudinalProgress01()>=front) return 0;
            double supply=smoothRamp(0.14,1.1,c.skel().supraElaIceSupply());
            double feed=c.skel().troughHalfWidthM()*Math.sqrt(supply)*(0.44+0.23*m.confinement());
            double run=c.skel().longitudinalProgress01()/front;
            return ContactTransitionOperators.ablationSnoutIceThicknessM(feed*profile.section(transverse),
                    (run-0.46)/0.54);
        }
        double iceFront = 0.71 - 0.10 * transverse * transverse;
        double widthMask = profile.section(transverse);
        return ContactTransitionOperators.ablationSnoutIceThicknessM(
                (14.0 + 26.0 * Math.min(1.25, c.skel().supraElaIceSupply())) * widthMask,
                (c.skel().longitudinalProgress01() - 0.36) / (iceFront - 0.36));
    }

    static double firnM(AlpinePointContext c, double slopeTan) {
        return firnM(c, slopeTan, Profile.LEGACY);
    }

    private static double firnM(AlpinePointContext c, double slopeTan, Profile profile) {
        double bowlCapture = smoothRamp(0.34, 0.84, c.skel().cirqueBowlAffinity());
        double snowlineSupply = smoothRamp(-110.0, 70.0, c.rawBedElevationM() - c.localElaM());
        double moistureSupply = smoothRamp(-42.0, 36.0, c.climate().moistureIndexIm());
        double slopeRetention = clamp(1.12 - 0.32 * slopeTan, 0.32, 1.0);
        double thermalLoss = profile.coupled() && !basal(c, 27.0 * bowlCapture * snowlineSupply).temperate()
                ? 1.0 : profile.bridged()
                ? 1.0 - 0.55 * smoothRamp(90.0, 105.0, c.geothermal().heatFluxMwM2())
                : c.geothermal().hydrothermalAnomaly() ? 0.45 : 1.0;
        return 27.0 * (bowlCapture * snowlineSupply * moistureSupply * slopeRetention * thermalLoss);
    }

    static AlpineSurface.Basal basal(AlpinePointContext c, double thickness) {
        double temperature = c.climate().meanSeaLevelTempC()
                - c.climate().lapseRateCPerM() * (c.rawBedElevationM() + thickness);
        return AlpineSurface.basal(temperature, c.geothermal().heatFluxMwM2(), thickness);
    }

    static double valleySupport(double supply, double relativeElevationM) {
        // The lower edges coincide with the two hard eligibility limits in the judgment tree.
        // In a marginal reach, either inadequate ice flux or ablation can exhaust the tongue.
        return Math.sqrt(smoothRamp(0.24, 0.26, supply) * smoothRamp(-620.0, -530.0, relativeElevationM));
    }

    /** Fraction of trough-specific surface features remaining at the cirque boundary. */
    static double valleyExposure(double affinity) {
        return 1.0 - smoothRamp(0.23, 0.46, affinity);
    }

    static double thicknessM(AlpinePointContext c, double slopeTan, double valleyM, double thermalRetention, Profile profile) {
        var s = c.skel();
        double relative = c.rawBedElevationM() - c.localElaM();
        double bowl = s.cirqueBowlAffinity();
        double support = valleySupport(s.supraElaIceSupply(), relative);
        // Only a sufficiently wet, cold headwall can feed the trunk through the bowl.
        double feed = smoothRamp(-45.0, 45.0, relative) * smoothRamp(-25.0, -5.0, c.climate().moistureIndexIm());
        double link = feed + (1.0 - feed) * valleyExposure(bowl);
        double trunk = valleyM * support * thermalRetention * link;
        double firn = firnM(c, slopeTan, profile) * feed;
        double mix = smoothRamp(0.24, 0.68, bowl);
        // Exposed shoulders progressively lose support from the start of the ridge.
        double crest = 1.0 - smoothRamp(profile.bridged() ? 0.0 : 0.32, 0.56, s.ridgeCrestAffinity());
        return crest * ((1.0 - mix) * trunk + mix * firn);
    }
}
