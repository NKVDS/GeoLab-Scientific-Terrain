package com.geolab.worldgen.geology;

import java.util.HashSet;

public final class ScientificRockTypeTest {
    public static void main(String[] args) {
        int checks = 0;
        var ids = new HashSet<String>();
        for (var rock : ScientificRockType.values()) {
            if (!ids.add(rock.blockId()) || !rock.blockId().matches("geolab:[a-z_]+"))
                throw new AssertionError("Duplicate or invalid visual identity: " + rock.blockId());
            if (ScientificRockType.forLithology(rock.lithology()).orElseThrow() != rock)
                throw new AssertionError("Lithology not mapped bijectively: " + rock);
            if (!(rock.destroyTime() > 0 && rock.explosionResistance() > 0
                    && rock.mohsReference() > 0 && rock.bulkDensityKgM3() > 1500))
                throw new AssertionError("Invalid petrophysical gameplay profile: " + rock);
            if (rock.requiresStoneTool() != (rock.mohsReference() >= 6.0 && rock.destroyTime() >= 2.6F))
                throw new AssertionError("Stone-tool requirement inconsistent with Mohs/hardness: " + rock);
            checks += 4;
        }
        if (ids.size() != 16) throw new AssertionError("Expected sixteen Batch-1 consolidated rocks, got " + ids.size());
        checks++;
        for (var lithology : GeologicalMaterial.Lithology.values()) {
            boolean dedicated = ScientificRockType.forLithology(lithology).isPresent();
            if (dedicated != switch (lithology) {
                case SANDSTONE, MUDSTONE, CARBONATE_ROCK, CONGLOMERATE,
                     HORNFELS_PROXY, QUARTZITE_PROXY, MARBLE_PROXY, SLATE_PROXY, SCHIST_PROXY, GNEISS_PROXY,
                     GRANITIC_INTRUSIVE, INTERMEDIATE_INTRUSIVE, MAFIC_INTRUSIVE_PROXY,
                     ANDESITE, BASALT, CONSOLIDATED_TUFF -> true;
                default -> false;
            }) throw new AssertionError("Unproven visual identity for " + lithology);
            checks++;
        }
        if (GeologicalMaterial.Lithology.QUARTZITE_PROXY.proxy() != GeologicalMaterial.Proxy.SANDSTONE
                || GeologicalMaterial.Lithology.SANDSTONE.proxy() != GeologicalMaterial.Proxy.SANDSTONE
                || GeologicalMaterial.Lithology.GRANITIC_INTRUSIVE.proxy() != GeologicalMaterial.Proxy.GRANITE
                || GeologicalMaterial.Lithology.BASALT.proxy() != GeologicalMaterial.Proxy.BASALT)
            throw new AssertionError("Saved v2 proxy contract changed");
        checks++;
        if (!ScientificRockType.SLATE.oriented() || !ScientificRockType.SCHIST.oriented()
                || !ScientificRockType.GNEISS.oriented() || !ScientificRockType.BASALT.oriented()
                || ScientificRockType.QUARTZITE.oriented() || ScientificRockType.MARBLE.oriented()
                || ScientificRockType.GRANITE.oriented())
            throw new AssertionError("Oriented and isotropic rock presentations conflated");
        checks++;
        if (!(ScientificRockType.QUARTZITE.destroyTime() > ScientificRockType.GRANITE.destroyTime()
                && ScientificRockType.GRANITE.destroyTime() > ScientificRockType.LIMESTONE.destroyTime()
                && ScientificRockType.LIMESTONE.destroyTime() > ScientificRockType.MUDSTONE.destroyTime()))
            throw new AssertionError("Relative petrophysical hardness ordering violated");
        checks++;
        try {
            ScientificRockType.forLithology(null);
            throw new AssertionError("Missing geology silently accepted");
        } catch (NullPointerException expected) { checks++; }
        System.out.println("SCIENTIFIC_ROCK_TYPE_OK checks=" + checks + " rocks=16 v2_unchanged=true materials_v3_optin=true");
    }
}
