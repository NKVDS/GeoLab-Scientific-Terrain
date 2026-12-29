package com.geolab.worldgen.v6.spi;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Immutable-snapshot registry of {@link MacroLandformModule} plugins.
 *
 * <p>Supports both the global production registry and isolated test instances so M0 verification
 * can prove bitwise isolation when dynamically mounting additional landform modules.</p>
 */
public final class V6ModuleRegistry {
    private static final V6ModuleRegistry GLOBAL = new V6ModuleRegistry();

    private final Map<String, MacroLandformModule> modules = new LinkedHashMap<>();
    private volatile String cachedManifestHash;

    public V6ModuleRegistry() {}

    public static V6ModuleRegistry global() {
        return GLOBAL;
    }

    public synchronized V6ModuleRegistry register(MacroLandformModule module) {
        Objects.requireNonNull(module, "module");
        String id = Objects.requireNonNull(module.moduleId(), "moduleId").trim();
        if (id.isEmpty()) throw new IllegalArgumentException("Empty MacroLandformModule id");
        MacroLandformModule existing = modules.get(id);
        if (existing != null && existing.getClass() != module.getClass()) {
            throw new IllegalStateException("Conflicting MacroLandformModule registration for " + id);
        }
        modules.put(id, module);
        cachedManifestHash = null;
        return this;
    }

    public synchronized Optional<MacroLandformModule> find(String moduleId) {
        return Optional.ofNullable(modules.get(moduleId));
    }

    public synchronized MacroLandformModule require(String moduleId) {
        MacroLandformModule m = modules.get(moduleId);
        if (m == null) {
            throw new IllegalStateException("Required V6 MacroLandformModule is not registered: " + moduleId);
        }
        return m;
    }

    public synchronized List<MacroLandformModule> allSorted() {
        List<MacroLandformModule> list = new ArrayList<>(modules.values());
        list.sort(Comparator.comparing(MacroLandformModule::moduleId));
        return Collections.unmodifiableList(list);
    }

    /**
     * Computes a deterministic SHA-256 manifest hash over registered module IDs.
     * In Mode A (DESIGNATED_SYSTEM), the hash depends strictly on the designated module ID
     * so installing future modules never invalidates existing Mode-A world saves!
     */
    public synchronized String manifestHashForScope(boolean designatedMode, String designatedModuleId) {
        String canonical;
        if (designatedMode) {
            MacroLandformModule m = require(designatedModuleId);
            canonical = "modeA|" + m.moduleId() + "|situations=" + m.declaredSituationIds().size();
        } else {
            if (cachedManifestHash != null) return cachedManifestHash;
            StringBuilder sb = new StringBuilder("modeB");
            for (MacroLandformModule m : allSorted()) {
                sb.append('|').append(m.moduleId()).append(':').append(m.declaredSituationIds().size());
            }
            canonical = sb.toString();
        }
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(digest.length * 2);
            for (byte b : digest) hex.append(String.format("%02x", b & 0xff));
            String result = hex.toString();
            if (!designatedMode) cachedManifestHash = result;
            return result;
        } catch (NoSuchAlgorithmException impossible) {
            throw new AssertionError(impossible);
        }
    }
}
