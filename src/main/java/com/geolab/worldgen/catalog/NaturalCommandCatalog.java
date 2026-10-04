package com.geolab.worldgen.catalog;

import com.geolab.worldgen.ScientificGenerationOptions;
import com.geolab.worldgen.extension.ExtensionRegistry;
import com.geolab.worldgen.extension.ExtensionTypes.Id;
import com.geolab.worldgen.natural.NaturalExtensionRegistry;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Advertises runtime detector criteria, never a landform inferred from a module's name. */
public final class NaturalCommandCatalog {
    private NaturalCommandCatalog() {}

    /** Runtime bridge supplies only criteria its bound observation directory can actually search. */
    public interface Directory {
        String optionsFingerprint();
        List<Label> labels();
    }
    public record Label(String labelId, String moduleId, String variantId, String detectorVersion,
                        String displayName) {
        public Label {
            new Id(labelId);
            new Id(moduleId);
            if (variantId != null) new Id(variantId);
            if (detectorVersion == null || detectorVersion.isBlank() || displayName == null || displayName.isBlank())
                throw new IllegalArgumentException("Missing detector directory identity");
        }
    }

    public static Map<String, String> labels(ScientificGenerationOptions options, ExtensionRegistry registry,
                                             Directory directory) {
        if (!options.isNatural()) throw new IllegalArgumentException("Not a natural model directory");
        NaturalExtensionRegistry.requireDefinitions(options, registry);
        if (directory == null || !options.fingerprint().equals(directory.optionsFingerprint()))
            throw new IllegalArgumentException("Natural detector directory is absent or belongs to another profile");
        var labels = new TreeMap<String, String>();
        for (Label label : directory.labels()) {
            var selection = options.naturalSelections().get(label.moduleId());
            var module = registry.modules().get(new Id(label.moduleId()));
            if (selection == null || module == null)
                throw new IllegalArgumentException("Directory label belongs to an unselected module " + label.moduleId());
            String detectorVersion = module.detectorVersion();
            if (label.variantId() != null) {
                var variant = registry.variants().get(new Id(label.variantId()));
                if (variant == null || !variant.baseModuleId().equals(module.id())
                        || !label.variantId().equals(selection.variantId()))
                    throw new IllegalArgumentException("Directory label belongs to an unselected variant " + label.variantId());
                detectorVersion = variant.detectorVersion();
            }
            if (!detectorVersion.equals(label.detectorVersion()))
                throw new IllegalArgumentException("Directory label detector definition has changed " + label.labelId());
            if (labels.putIfAbsent(label.labelId(), label.displayName()) != null)
                throw new IllegalArgumentException("Duplicate natural detector label " + label.labelId());
        }
        return Collections.unmodifiableMap(labels);
    }
}
