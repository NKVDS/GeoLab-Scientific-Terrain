package com.geolab.worldgen.height;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInput;
import java.io.DataInputStream;
import java.io.DataOutput;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Objects;

/**
 * Versioned planning provenance for a scientific world.
 *
 * <p>This is deliberately separate from {@link TallWorldWorldMetadata}: that
 * record identifies the fixed tall-world envelope, while this record identifies
 * the planning publication consumed by a future native-metre bridge. It is a
 * carrier only. It does not approve plans, write blocks, migrate saves, or
 * reconstruct a live plan from the PrimaryLevelData marker.</p>
 */
public record ScientificPlanningLifecycle(
        int formatVersion,
        String recipeFingerprint,
        String approvalFingerprint,
        State state
) {
    public static final int FORMAT_VERSION = 1;
    private static final int MAGIC = 0x474C504C; // "GLPL"

    public enum State { PLANNING, APPROVED, REVOKED }

    public ScientificPlanningLifecycle {
        if (formatVersion != FORMAT_VERSION)
            throw new IllegalArgumentException("Unsupported scientific planning lifecycle version");
        if (recipeFingerprint == null || recipeFingerprint.isBlank())
            throw new IllegalArgumentException("Missing scientific recipe fingerprint");
        if (approvalFingerprint == null || approvalFingerprint.isBlank())
            throw new IllegalArgumentException("Missing scientific approval fingerprint");
        if (state == null) throw new IllegalArgumentException("Missing scientific planning state");
    }

    public static ScientificPlanningLifecycle planning(String recipeFingerprint, String approvalFingerprint) {
        return new ScientificPlanningLifecycle(FORMAT_VERSION, recipeFingerprint, approvalFingerprint, State.PLANNING);
    }

    public static ScientificPlanningLifecycle approved(String recipeFingerprint, String approvalFingerprint) {
        return new ScientificPlanningLifecycle(FORMAT_VERSION, recipeFingerprint, approvalFingerprint, State.APPROVED);
    }

    public ScientificPlanningLifecycle revoke() {
        return new ScientificPlanningLifecycle(formatVersion, recipeFingerprint, approvalFingerprint, State.REVOKED);
    }

    public boolean usable() { return state == State.APPROVED; }

    public boolean matchesRecipe(String expectedRecipeFingerprint) {
        return expectedRecipeFingerprint != null && recipeFingerprint.equals(expectedRecipeFingerprint);
    }

    public boolean matchesApproval(String expectedApprovalFingerprint) {
        return expectedApprovalFingerprint != null && approvalFingerprint.equals(expectedApprovalFingerprint);
    }

    public void requireUsable(String expectedRecipeFingerprint, String expectedApprovalFingerprint) {
        if (!usable() || !matchesRecipe(expectedRecipeFingerprint) || !matchesApproval(expectedApprovalFingerprint))
            throw new IllegalStateException("Scientific planning lifecycle is not the approved active publication");
    }

    /** Strict framed encoding for an isolated metadata payload; not Minecraft NBT. */
    public byte[] encode() throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream output = new DataOutputStream(bytes)) {
            write(output);
        }
        return bytes.toByteArray();
    }

    public void write(DataOutput output) throws IOException {
        Objects.requireNonNull(output, "output");
        output.writeInt(MAGIC);
        output.writeInt(formatVersion);
        output.writeUTF(recipeFingerprint);
        output.writeUTF(approvalFingerprint);
        output.writeUTF(state.name());
    }

    public static ScientificPlanningLifecycle read(DataInput input) throws IOException {
        Objects.requireNonNull(input, "input");
        int magic = input.readInt();
        if (magic != MAGIC) throw new IOException("Invalid scientific planning lifecycle magic");
        int version = input.readInt();
        String recipe = input.readUTF();
        String approval = input.readUTF();
        String stateName = input.readUTF();
        final State state;
        try { state = State.valueOf(stateName); }
        catch (IllegalArgumentException invalid) {
            throw new IOException("Invalid scientific planning lifecycle state", invalid);
        }
        return new ScientificPlanningLifecycle(version, recipe, approval, state);
    }

    public static ScientificPlanningLifecycle decode(byte[] encoded) throws IOException {
        Objects.requireNonNull(encoded, "encoded");
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(encoded))) {
            ScientificPlanningLifecycle value = read(input);
            if (input.available() != 0) throw new IOException("Trailing scientific planning lifecycle bytes");
            return value;
        }
    }
}
