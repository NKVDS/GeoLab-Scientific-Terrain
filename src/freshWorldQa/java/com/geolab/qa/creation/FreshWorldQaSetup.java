package com.geolab.qa.creation;

import com.geolab.worldgen.ScientificGenerationOptions;
import com.geolab.worldgen.natural.NaturalExtensionRegistry;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;

/** Stage ordinary datapack selection; no publication or identity bypass. */
public final class FreshWorldQaSetup {
    public static void main(String[] args) throws Exception {
        Path project = Path.of(args[0]).toAbsolutePath().normalize();
        Path root = project.resolve("run-fresh-world-creation-probe");
        Path world = root.resolve("GeoLab-Fresh-Creation-QA");
        if (Files.exists(world.resolve("level.dat")) || Files.exists(world.resolve("region")))
            throw new IllegalStateException("Fresh-world QA refuses an existing save");
        var defaults = NaturalExtensionRegistry.defaults();
        String profile = ScientificGenerationOptions.regionalAlpineMaterials(
                defaults.naturalSelections(), defaults.definitionsFingerprint()).profile();
        var settings = JsonParser.parseString(Files.readString(project.resolve(
                "src/main/resources/data/geolab/worldgen/noise_settings/scientific_tall_bare_rock.json"))).getAsJsonObject();
        var router = settings.getAsJsonObject("noise_router");
        router.getAsJsonObject("final_density").addProperty("profile", profile);
        router.getAsJsonObject("preliminary_surface_level").getAsJsonObject("density").addProperty("profile", profile);
        var preset = JsonParser.parseString(Files.readString(project.resolve(
                "src/main/resources/data/geolab/worldgen/world_preset/scientific_region_terrain.json"))).getAsJsonObject();
        preset.getAsJsonObject("dimensions").getAsJsonObject("minecraft:overworld")
                .getAsJsonObject("generator").add("settings", settings);
        Path pack = world.resolve("datapacks/geolab-fresh-world-qa");
        Path presetFile = pack.resolve("data/geolab/worldgen/world_preset/scientific_region_terrain.json");
        Files.createDirectories(presetFile.getParent());
        Files.writeString(presetFile, new GsonBuilder().setPrettyPrinting().create().toJson(preset));
        Files.writeString(pack.resolve("pack.mcmeta"), """
                {"pack":{"description":"Isolated fresh material world QA","min_format":[107,1],"max_format":[107,1]}}
                """);
        Files.writeString(root.resolve("expected-profile.txt"), profile + "\n");
        Files.writeString(root.resolve("eula.txt"), "eula=true\n");
        Files.writeString(root.resolve("server.properties"), """
                server-ip=127.0.0.1
                server-port=0
                online-mode=false
                enable-query=false
                enable-rcon=false
                management-server-enabled=false
                level-name=GeoLab-Fresh-Creation-QA
                level-type=geolab:scientific_region_terrain
                level-seed=73
                initial-enabled-packs=vanilla,mod_data,file/geolab-fresh-world-qa
                generate-structures=false
                view-distance=2
                simulation-distance=2
                """);
    }
}
