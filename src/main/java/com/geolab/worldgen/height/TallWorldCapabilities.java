package com.geolab.worldgen.height;

import java.util.List;

/**
 * Evidence supplied by the real Minecraft adapter before a tall world opens.
 *
 * <p>The booleans are intentionally explicit. A single "supports tall worlds"
 * flag would make it too easy to pass H1b after only changing the dimension
 * JSON while leaving packed positions, storage, or the client view unsafe.</p>
 */
public record TallWorldCapabilities(
        boolean fullBlockCoordinates,
        boolean widePositionNetwork,
        boolean wideSectionStorage,
        boolean dimensionBounds,
        boolean lightingQueues,
        boolean collisionAndRaycast,
        boolean clientViewArea,
        boolean saveReload,
        boolean oldWorldIsolation
) {
    /**
     * The H1b evidence checklist is deliberately part of the code contract.
     * Keeping the identifiers in one place prevents a new consumer from being
     * added to the engine without also becoming a release-blocking capability.
     */
    public enum Requirement {
        FULL_BLOCK_COORDINATES("full_block_coordinates"),
        WIDE_POSITION_NETWORK("wide_position_network"),
        WIDE_SECTION_STORAGE("wide_section_storage"),
        DIMENSION_BOUNDS("dimension_bounds"),
        LIGHTING_QUEUES("lighting_queues"),
        COLLISION_AND_RAYCAST("collision_and_raycast"),
        CLIENT_VIEW_AREA("client_view_area"),
        SAVE_RELOAD("save_reload"),
        OLD_WORLD_ISOLATION("old_world_isolation");

        private final String id;

        Requirement(String id) {
            this.id = id;
        }

        public String id() {
            return id;
        }
    }

    public static List<Requirement> requirements() {
        return List.of(Requirement.values());
    }

    public static TallWorldCapabilities contractOnly() {
        return new TallWorldCapabilities(false, false, false, false, false, false, false, false, false);
    }

    public boolean h1bReady() {
        return missing().isEmpty();
    }

    public List<String> missing() {
        return requirements().stream()
                .filter(requirement -> !satisfied(requirement))
                .map(Requirement::id)
                .toList();
    }

    public boolean satisfied(Requirement requirement) {
        return switch (requirement) {
            case FULL_BLOCK_COORDINATES -> fullBlockCoordinates;
            case WIDE_POSITION_NETWORK -> widePositionNetwork;
            case WIDE_SECTION_STORAGE -> wideSectionStorage;
            case DIMENSION_BOUNDS -> dimensionBounds;
            case LIGHTING_QUEUES -> lightingQueues;
            case COLLISION_AND_RAYCAST -> collisionAndRaycast;
            case CLIENT_VIEW_AREA -> clientViewArea;
            case SAVE_RELOAD -> saveReload;
            case OLD_WORLD_ISOLATION -> oldWorldIsolation;
        };
    }
}
