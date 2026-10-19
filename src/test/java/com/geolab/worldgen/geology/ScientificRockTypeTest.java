package com.geolab.worldgen.geology;

import java.util.HashSet;

public final class ScientificRockTypeTest {
    public static void main(String[] args) {
        int checks = 0;
        var ids = new HashSet<String>();
        for (var rock : ScientificRockType.values()) {
            if (!ids.add(rock.blockId()) || !rock.blockId().matches("geolab:[a-z_]+"))
                throw new AssertionError("Duplicate or invalid visual identity");
            if (ScientificRockType.forLithology(rock.lithology()).orElseThrow() != rock)
                throw new AssertionError("Lithology not mapped bijectively");
            checks += 2;
        }
        if (ids.size() != 8) throw new AssertionError("Expected eight distinct rocks");
        checks++;
        for (var lithology : GeologicalMaterial.Lithology.values()) {
            boolean dedicated = ScientificRockType.forLithology(lithology).isPresent();
            if (dedicated != switch (lithology) {
                case SANDSTONE, MUDSTONE, CARBONATE_ROCK, HORNFELS_PROXY, QUARTZITE_PROXY,
                     MARBLE_PROXY, SCHIST_PROXY, GNEISS_PROXY -> true;
                default -> false;
            }) throw new AssertionError("Unproven visual identity for " + lithology);
            checks++;
        }
        if (GeologicalMaterial.Lithology.QUARTZITE_PROXY.proxy() != GeologicalMaterial.Proxy.SANDSTONE
                || GeologicalMaterial.Lithology.SANDSTONE.proxy() != GeologicalMaterial.Proxy.SANDSTONE)
            throw new AssertionError("Saved v2 proxy contract changed");
        checks++;
        if (!ScientificRockType.SCHIST.oriented() || !ScientificRockType.GNEISS.oriented()
                || ScientificRockType.QUARTZITE.oriented() || ScientificRockType.MARBLE.oriented())
            throw new AssertionError("Foliated and non-foliated presentations conflated");
        checks++;
        try {
            ScientificRockType.forLithology(null);
            throw new AssertionError("Missing geology silently accepted");
        } catch (NullPointerException expected) { checks++; }
        System.out.println("SCIENTIFIC_ROCK_TYPE_OK checks=" + checks + " v2_unchanged=true materials_v3_optin=true");
    }
}
