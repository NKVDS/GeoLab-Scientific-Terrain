// SPDX-License-Identifier: AGPL-3.0-only
package com.geolab.worldgen.v6.survey;

import com.geolab.worldgen.geology.ScientificDepositType;
import com.geolab.worldgen.geology.ScientificRockType;
import com.geolab.worldgen.v6.spi.V6ColumnProfile;

/** Stable material identifiers shared by the headless survey and block readback checks. */
public final class SurveyPalette {
    private SurveyPalette() {}

    public static final V6ColumnProfile.Palette<String> NAMES = new V6ColumnProfile.Palette<>() {
        public String rock(ScientificRockType rock) { return rock.name(); }
        public String deposit(ScientificDepositType deposit) { return deposit.name(); }
        public String plant(V6ColumnProfile.Plant plant) { return plant.name(); }
        public String air() { return "air"; }
        public String blueIce() { return "blue"; }
        public String packedIce() { return "packed"; }
        public String ice() { return "ice"; }
        public String water(boolean falling) { return falling ? "falling" : "water"; }
        public String snow(int layers) { return "snow" + layers; }
    };
}
