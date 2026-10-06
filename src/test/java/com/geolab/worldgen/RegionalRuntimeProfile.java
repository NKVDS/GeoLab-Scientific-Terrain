package com.geolab.worldgen;
import com.geolab.worldgen.natural.NaturalExtensionRegistry;
import java.nio.file.Files;
import java.nio.file.Path;
/** Produces the exact editor-default profile for isolated packaged-product runtime QA. */
public final class RegionalRuntimeProfile {
    public static void main(String[] args) throws Exception {
        var base = NaturalExtensionRegistry.regionalAlpineDefaults();
        var options = ScientificGenerationOptions.regionalAlpineMaterials(base.naturalSelections(), base.definitionsFingerprint());
        ScientificWorldCreationPolicy.requireCreatable(options);
        Path output = Path.of(args[0]); Files.createDirectories(output.getParent());
        Files.writeString(output, options.profile());
        System.out.println("REGIONAL_RUNTIME_PROFILE model=" + options.modelId() + " modules=" + options.moduleIds().size());
    }
}
