package com.geolab.worldgen.causal;

import com.geolab.worldgen.contract.WorldScope;
import com.geolab.worldgen.geology.GeologicalHistory;
import com.geolab.worldgen.height.TallWorldSpec;
import java.util.Objects;
import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;

/** Immutable QA origin provenance. Neither approval authority nor a hash of mutable block contents. */
public final class CausalDryChunkIdentity {
    public static final int FORMAT = 1;
    private static final String PURPOSE = "qa-detached-origin/no-publication-authority";
    private static final Set<String> KEYS = Set.of("format", "purpose", "scope", "seed", "model",
            "planner_executor", "native_executor", "evidence", "tall_world", "recipe", "approval",
            "history", "chunk_x", "chunk_z", "palette", "realization");
    private static final Set<String> HASHES = Set.of("tall_world", "recipe", "approval", "history", "realization");
    private final CompoundTag data;

    private CausalDryChunkIdentity(CompoundTag owned) { data = owned; }

    public static CausalDryChunkIdentity from(CausalDryProgram program, CausalDryNativeChunk.Realization source) {
        Objects.requireNonNull(source);
        if (!source.source().programFingerprint().equals(program.fingerprint()))
            throw new IllegalArgumentException("Native origin belongs to another approved program");
        var identity = expected(program, source.palette(), source.chunk().getPos());
        if (!identity.string("realization").equals(source.fingerprint())
                || source.source().occupancy().chunkX() != source.chunk().getPos().x()
                || source.source().occupancy().chunkZ() != source.chunk().getPos().z())
            throw new IllegalArgumentException("Native origin source/executor/address mismatch");
        identity.requireOwner(source.chunk());
        return identity;
    }

    private static CausalDryChunkIdentity expected(CausalDryProgram program,
            CausalDryNativeSection.Palette palette, ChunkPos pos) {
        Objects.requireNonNull(program); Objects.requireNonNull(palette); Objects.requireNonNull(pos);
        program.approval().requireMaterializableCandidate();
        var recipe = program.approval().recipe();
        var domain = program.declaration().outputDomain();
        double minX = (double) pos.x() * 16 + .5, minZ = (double) pos.z() * 16 + .5;
        if (!domain.contains(minX, minZ) || !domain.contains(minX + 15, minZ + 15))
            throw new IllegalArgumentException("Origin address exceeds approved output support");
        var tag = new CompoundTag();
        tag.putInt("format", FORMAT);
        tag.putString("purpose", PURPOSE);
        tag.putString("scope", recipe.scope().id());
        tag.putLong("seed", recipe.seed());
        tag.putString("model", recipe.algorithmVersion());
        tag.putString("planner_executor", CausalDryCompiler.EXECUTOR);
        tag.putString("native_executor", CausalDryNativeChunk.EXECUTOR);
        tag.putString("evidence", CausalDryCompiler.EVIDENCE);
        tag.putString("tall_world", TallWorldSpec.scientificBareRock().fingerprint());
        tag.putString("recipe", recipe.fingerprint().hex());
        tag.putString("approval", program.fingerprint());
        tag.putString("history", program.declaration().history().fingerprint());
        tag.putInt("chunk_x", pos.x()); tag.putInt("chunk_z", pos.z());
        tag.putString("palette", palette.name());
        tag.putString("realization", binding(program.fingerprint(), pos.x(), pos.z(), palette.name()));
        return read(tag);
    }

    /** Strict bounded scalar carrier; persisted fingerprints never reconstruct or approve a program. */
    public static CausalDryChunkIdentity read(CompoundTag tag) {
        Objects.requireNonNull(tag);
        if (!tag.keySet().equals(KEYS)) throw new IllegalArgumentException("Origin fields differ from schema");
        for (var key : KEYS) {
            if (key.equals("format") || key.equals("chunk_x") || key.equals("chunk_z")) {
                if (!(tag.get(key) instanceof IntTag)) throw new IllegalArgumentException("Origin int required: " + key);
            } else if (key.equals("seed")) {
                if (!(tag.get(key) instanceof LongTag)) throw new IllegalArgumentException("Origin long seed required");
            } else {
                if (!(tag.get(key) instanceof StringTag)) throw new IllegalArgumentException("Origin string required: " + key);
                String value = tag.getString(key).orElseThrow();
                if (value.isEmpty() || value.length() > 128)
                    throw new IllegalArgumentException("Origin string exceeds schema bound: " + key);
                if (HASHES.contains(key) && !value.matches("[0-9a-f]{64}"))
                    throw new IllegalArgumentException("Origin fingerprint malformed: " + key);
            }
        }
        var result = new CausalDryChunkIdentity(tag.copy());
        if (tag.getInt("format").orElseThrow() != FORMAT
                || !result.string("purpose").equals(PURPOSE)
                || !result.string("scope").equals(WorldScope.REGIONAL_ALPINE.id())
                || !result.string("model").equals(CausalDryCompiler.MODEL)
                || !result.string("planner_executor").equals(CausalDryCompiler.EXECUTOR)
                || !result.string("native_executor").equals(CausalDryNativeChunk.EXECUTOR)
                || !result.string("evidence").equals(CausalDryCompiler.EVIDENCE)
                || !result.string("tall_world").equals(TallWorldSpec.scientificBareRock().fingerprint()))
            throw new IllegalArgumentException("Unsupported QA origin model/executor/envelope");
        CausalDryNativeSection.Palette.valueOf(result.string("palette"));
        int x = result.coordinate("chunk_x"), z = result.coordinate("chunk_z");
        if (x < -1_875_000 || x >= 1_875_000 || z < -1_875_000 || z >= 1_875_000
                || !result.string("realization").equals(binding(result.string("approval"), x, z, result.string("palette"))))
            throw new IllegalArgumentException("Origin realization binding/address invalid");
        return result;
    }

    public CompoundTag write() { return data.copy(); }
    public boolean publicationAuthorized() { return false; }

    public void requireOwner(ChunkAccess owner) {
        Objects.requireNonNull(owner);
        if (owner.getPos().x() != coordinate("chunk_x") || owner.getPos().z() != coordinate("chunk_z")
                || owner.getMinY() != TallWorldSpec.MIN_Y || owner.getHeight() != TallWorldSpec.HEIGHT)
            throw new IllegalArgumentException("Origin does not match native owner address/envelope");
    }

    /** Compare to independently supplied live approval; never infer approval from saved metadata. */
    public void requireMatches(CausalDryProgram program, CausalDryNativeSection.Palette palette, ChunkAccess owner) {
        requireOwner(owner);
        if (!equals(expected(program, palette, owner.getPos())))
            throw new IllegalArgumentException("Saved QA origin differs from live scientific program/executor");
    }

    private String string(String key) { return data.getString(key).orElseThrow(); }
    private int coordinate(String key) { return data.getInt(key).orElseThrow(); }
    private static String binding(String approval, int x, int z, String palette) {
        return GeologicalHistory.digest(CausalDryNativeChunk.EXECUTOR, approval,
                Integer.toString(x), Integer.toString(z), palette);
    }
    @Override public boolean equals(Object other) {
        return other instanceof CausalDryChunkIdentity identity && data.equals(identity.data);
    }
    @Override public int hashCode() { return data.hashCode(); }
}
