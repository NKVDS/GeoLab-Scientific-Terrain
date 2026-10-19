package com.geolab.qa.throughput;

import com.geolab.worldgen.ScientificGenerationOptions;
import com.geolab.worldgen.natural.NaturalExtensionRegistry;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

public final class ChunkThroughputSetup {
    public static void main(String[] args) throws Exception {
        String run = args[1];
        if (!run.matches("[a-zA-Z0-9_-]{1,64}")) throw new IllegalArgumentException("Invalid trial id");
        Path project = Path.of(args[0]).toAbsolutePath().normalize();
        Path root = project.resolve("run-chunk-throughput-probe/trials").resolve(run);
        // ModDevGradle creates an empty game directory before staging.
        if (Files.exists(root)) try (var children = Files.list(root)) {
            if (children.findAny().isPresent()) throw new IllegalStateException("Throughput QA refuses a nonempty trial directory");
        }
        var defaults = NaturalExtensionRegistry.defaults();
        boolean dedicated = args.length > 2 && Boolean.parseBoolean(args[2]);
        boolean remediation=args.length>4&&Boolean.parseBoolean(args[4]);
        if(remediation&&!dedicated)throw new IllegalArgumentException("Remediation uses dedicated rocks");
        String profile = (remediation ? ScientificGenerationOptions.regionalAlpineRemediation(defaults.naturalSelections(),defaults.definitionsFingerprint())
                : dedicated ? ScientificGenerationOptions.regionalAlpineDedicatedRocks(
                defaults.naturalSelections(), defaults.definitionsFingerprint()) : ScientificGenerationOptions.regionalAlpineMaterials(
                defaults.naturalSelections(), defaults.definitionsFingerprint())).profile();
        var settings = JsonParser.parseString(Files.readString(project.resolve(
                "src/main/resources/data/geolab/worldgen/noise_settings/scientific_tall_bare_rock.json"))).getAsJsonObject();
        var router = settings.getAsJsonObject("noise_router");
        router.getAsJsonObject("final_density").addProperty("profile", profile);
        router.getAsJsonObject("preliminary_surface_level").getAsJsonObject("density").addProperty("profile", profile);
        String nativeChoice = args.length > 3 ? args[3] : "legacy";
        if (!nativeChoice.equals("legacy")) {
            if (!nativeChoice.equals("true") && !nativeChoice.equals("false")) throw new IllegalArgumentException("Invalid saved native choice");
            router.getAsJsonObject("final_density").addProperty("experimental_native_fill", Boolean.parseBoolean(nativeChoice));
            router.getAsJsonObject("preliminary_surface_level").getAsJsonObject("density")
                    .addProperty("experimental_native_fill", Boolean.parseBoolean(nativeChoice));
        }
        var preset = JsonParser.parseString(Files.readString(project.resolve(
                "src/main/resources/data/geolab/worldgen/world_preset/scientific_region_terrain.json"))).getAsJsonObject();
        preset.getAsJsonObject("dimensions").getAsJsonObject("minecraft:overworld")
                .getAsJsonObject("generator").add("settings", settings);
        Path pack = root.resolve("GeoLab-Throughput-QA/datapacks/geolab-throughput-qa");
        Path presetFile = pack.resolve("data/geolab/worldgen/world_preset/scientific_region_terrain.json");
        Files.createDirectories(presetFile.getParent());
        Files.writeString(presetFile, new GsonBuilder().setPrettyPrinting().create().toJson(preset), StandardOpenOption.CREATE_NEW);
        Files.writeString(pack.resolve("pack.mcmeta"), """
                {"pack":{"description":"Isolated default-material throughput QA","min_format":[107,1],"max_format":[107,1]}}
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
                level-name=GeoLab-Throughput-QA
                level-type=geolab:scientific_region_terrain
                level-seed=73
                initial-enabled-packs=vanilla,mod_data,file/geolab-throughput-qa
                generate-structures=true
                view-distance=32
                simulation-distance=10
                max-tick-time=-1
                pause-when-empty-seconds=-1
                """);
    }
}
