package com.geolab.worldgen.v5;

import com.geolab.worldgen.height.TallWorldAdmission;
import com.geolab.worldgen.height.TallWorldCapabilities;
import com.geolab.worldgen.height.TallWorldProductionAdmission;
import com.geolab.worldgen.height.TallWorldSpec;

/** Guards the V5/V4 admission split without starting Minecraft. */
public final class V5S1ProductionAdmissionTest {
    private static int checks;

    public static void main(String[] args) {
        var spec = TallWorldSpec.scientificBareRock();
        var v5 = V5S1ProductionAdmission.capabilities();
        check(v5.h1bReady(), "V5 S1 engine adapter is admitted");
        check(TallWorldAdmission.canCommit(TallWorldSpec.SCIENTIFIC_REGION_PRESET, spec, v5, false),
                "V5 fresh-world commit is admitted");
        for (String preset : new String[]{
                TallWorldSpec.SCIENTIFIC_REGION_PLAYABLE_PRESET,
                TallWorldSpec.SCIENTIFIC_REGION_FINITE_BEDROCK_PRESET
        }) {
            var routedRecipe = TallWorldSpec.forPreset(preset);
            check(TallWorldAdmission.canCommit(routedRecipe.presetId(), routedRecipe, v5, false),
                    "V5 routed fresh-world commit is admitted for " + preset);
        }
        check(!TallWorldAdmission.canCommit(TallWorldSpec.SCIENTIFIC_REGION_PRESET, spec, v5, true),
                "V5 existing-world migration remains refused");
        check(!TallWorldProductionAdmission.capabilities().h1bReady(),
                "V4 native publication remains fail-closed");
        check(!TallWorldCapabilities.contractOnly().h1bReady(),
                "contract-only evidence remains fail-closed");
        System.out.println("V5_S1_PRODUCTION_ADMISSION_OK checks=" + checks);
    }

    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }
}
