package com.geolab.qa.materials;

import com.geolab.GeoLab;
import com.geolab.worldgen.causal.CausalDryChunkIdentity;
import com.geolab.worldgen.causal.CausalDryCompiler;
import com.geolab.worldgen.causal.CausalDryIdentityAttachment;
import com.geolab.worldgen.causal.CausalDryNativeChunk;
import com.geolab.worldgen.causal.CausalDryProgram;
import com.geolab.worldgen.causal.CausalDryNativeSection;
import com.geolab.worldgen.geology.GeologicalHistory;
import com.geolab.worldgen.height.TallWorldSpec;
import java.util.Set;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.ticks.ProtoChunkTicks;

/** Corruption and wrong-live-context checks run against the registered native attachment serializer. */
final class CausalDryIdentityProbe {
    private static int checks;

    static void verify(CausalDryProgram program, CausalDryNativeChunk.Realization source,
                       PalettedContainerFactory factory, HolderLookup.Provider registries) {
        checks = 0;
        var chunk = source.chunk();
        var palette = source.palette();
        var identity = CausalDryIdentityAttachment.requirePresent(program, palette, chunk);
        var original = identity.write();
        check(!identity.publicationAuthorized(), "Saved origin has no publication authority");
        check(chunk.isUnsaved(), "Attachment assignment marks native storage dirty");
        reject(() -> CausalDryIdentityAttachment.attach(program, source), "Cannot replace assigned origin");
        var input = original.copy();
        var decoded = CausalDryChunkIdentity.read(input);
        input.putLong("seed", 17);
        check(decoded.equals(identity), "Decoder owns its scalar carrier");
        var output = decoded.write();
        output.putLong("seed", 19);
        check(decoded.equals(identity), "Encoder cannot expose mutable internal carrier");

        for (var key : original.keySet()) {
            var missing = original.copy(); missing.remove(key);
            reject(() -> CausalDryChunkIdentity.read(missing), "Every field is required: " + key);
            var wrongType = original.copy();
            wrongType.put(key, original.get(key) instanceof IntTag ? LongTag.valueOf(1) : IntTag.valueOf(1));
            reject(() -> CausalDryChunkIdentity.read(wrongType), "No NBT numeric/string coercion: " + key);
        }
        var extra = original.copy(); extra.putInt("future", 1);
        reject(() -> CausalDryChunkIdentity.read(extra), "Unknown field requires explicit schema migration");
        for (var key : Set.of("purpose", "scope", "model", "planner_executor", "native_executor", "evidence", "palette")) {
            var invalid = original.copy(); invalid.putString(key, "unsupported");
            reject(() -> CausalDryChunkIdentity.read(invalid), "Unsupported version/model/palette: " + key);
        }
        for (var key : Set.of("tall_world", "recipe", "approval", "history", "realization")) {
            for (String value : new String[]{"A".repeat(64), "0".repeat(63), "x".repeat(129)}) {
                var invalid = original.copy(); invalid.putString(key, value);
                reject(() -> CausalDryChunkIdentity.read(invalid), "Strict bounded lowercase SHA256: " + key);
            }
        }
        var future = original.copy(); future.putInt("format", 2);
        reject(() -> CausalDryChunkIdentity.read(future), "Unsupported format");
        for (var key : Set.of("recipe", "history", "approval", "seed")) {
            var changed = original.copy();
            if (key.equals("seed")) changed.putLong(key, program.declaration().seed() + 1);
            else changed.putString(key, "0".repeat(64));
            if (key.equals("approval")) rebind(changed);
            var mismatched = CausalDryChunkIdentity.read(changed);
            reject(() -> mismatched.requireMatches(program, palette, chunk), "Independently live-bound comparison: " + key);
        }
        var moved = original.copy(); moved.putInt("chunk_x", 1); rebind(moved);
        reject(() -> CausalDryChunkIdentity.read(moved).requireOwner(chunk), "Coherent moved origin cannot fit old owner");
        var outOfWorld = original.copy(); outOfWorld.putInt("chunk_x", Integer.MAX_VALUE); rebind(outOfWorld);
        reject(() -> CausalDryChunkIdentity.read(outOfWorld), "Absolute world coordinate bounds");
        reject(() -> identity.requireOwner(empty(factory, -64, 384)), "Ordinary-height owner refused");
        var declaration = program.declaration();
        var differentProgram = CausalDryCompiler.compile(new CausalDryCompiler.Declaration(
                declaration.seed() + 1, declaration.epoch(), declaration.history(), declaration.historicalSupport(),
                declaration.outputDomain(), declaration.stripping(), declaration.requiredCapabilities()));
        reject(() -> CausalDryChunkIdentity.from(differentProgram, source), "Factory refuses foreign native source");
        reject(() -> identity.requireMatches(differentProgram, palette, chunk), "Actual independently compiled program mismatch");
        var otherPalette = palette == CausalDryNativeSection.Palette.LEGACY_PROXY
                ? CausalDryNativeSection.Palette.DEDICATED_ROCKS : CausalDryNativeSection.Palette.LEGACY_PROXY;
        reject(() -> identity.requireMatches(program, otherPalette, chunk), "Supported but wrong palette refused");

        var absent = empty(factory, TallWorldSpec.MIN_Y, TallWorldSpec.HEIGHT);
        check(!absent.hasData(CausalDryIdentityAttachment.TYPE), "Unmarked native chunk stays unmarked");
        check(absent.writeAttachmentsToNBT(registries) == null, "Unmarked native chunk writes no attachment");
        reject(() -> absent.getData(CausalDryIdentityAttachment.TYPE), "Lazy default cannot fabricate valid provenance");
        check(!absent.hasData(CausalDryIdentityAttachment.TYPE), "Failed lazy access does not install data");
        reject(() -> CausalDryIdentityAttachment.requirePresent(program, palette, absent), "Absence is not approval");
        reject(() -> CausalDryIdentityAttachment.restoreExpected(program, palette, absent, registries, null), "Missing native carrier refused");
        var attachments = chunk.writeAttachmentsToNBT(registries);
        var restored = empty(factory, TallWorldSpec.MIN_Y, TallWorldSpec.HEIGHT);
        CausalDryIdentityAttachment.restoreExpected(program, palette, restored, registries, attachments);
        check(restored.getData(CausalDryIdentityAttachment.TYPE).equals(identity), "Actual native serializer roundtrip");
        check(attachments.equals(restored.writeAttachmentsToNBT(registries)), "Native reserialization retains carrier exactly");
        reject(() -> CausalDryIdentityAttachment.restoreExpected(program, palette, restored, registries, attachments),
                "Restore refuses existing metadata instead of retaining stale data after native skip");
        var wrongCarrier = attachments.copy();
        wrongCarrier.putInt(CausalDryIdentityAttachment.KEY, 1);
        reject(() -> CausalDryIdentityAttachment.restoreExpected(program, palette, absent, registries, wrongCarrier),
                "Wrong native carrier type refused before mutation");
        var extraWrapper = attachments.copy();
        var extended = new CompoundTag(); extended.put("identity", original.copy()); extended.putInt("future", 1);
        extraWrapper.put(CausalDryIdentityAttachment.KEY, extended);
        reject(() -> CausalDryIdentityAttachment.restoreExpected(program, palette, absent, registries, extraWrapper),
                "Unknown native wrapper fields refused before mutation");
        reject(() -> CausalDryIdentityAttachment.restoreExpected(differentProgram, palette, absent, registries, attachments),
                "Wrong live context refused before native mutation");
        check(!absent.hasData(CausalDryIdentityAttachment.TYPE), "All malformed/mismatched preflights leave destination unchanged");

        var broken = attachments.copy();
        var badOrigin = original.copy(); badOrigin.putInt("format", 2);
        var carrier = new CompoundTag(); carrier.put("identity", badOrigin);
        broken.put(CausalDryIdentityAttachment.KEY, carrier);
        reject(() -> CausalDryIdentityAttachment.restoreExpected(program, palette, absent, registries, broken),
                "Preflight rejects corruption before any native attachment mutation");
        check(!absent.hasData(CausalDryIdentityAttachment.TYPE), "Rejected preflight keeps destination unmarked");
        // NeoForge deliberately logs and skips serializer exceptions: exercise that behavior directly.
        absent.readAttachmentsFromNBT(registries, broken);
        check(!absent.hasData(CausalDryIdentityAttachment.TYPE), "Native loader skipped invalid version");
        reject(() -> CausalDryIdentityAttachment.requirePresent(program, palette, absent),
                "Post-load guard catches native skip instead of accepting missing metadata");
        GeoLab.LOGGER.info("CAUSAL_DRY_NATIVE_IDENTITY_OK checks={} palette={} strict_schema=true corrupt_native_skip_guard=true preflight_before_mutation=true independent_live_match=true unmarked_unchanged=true origin_only=true publication_authorized=false", checks, palette);
    }

    private static void rebind(CompoundTag tag) {
        tag.putString("realization", GeologicalHistory.digest(CausalDryNativeChunk.EXECUTOR,
                tag.getString("approval").orElseThrow(), Integer.toString(tag.getInt("chunk_x").orElseThrow()),
                Integer.toString(tag.getInt("chunk_z").orElseThrow()), tag.getString("palette").orElseThrow()));
    }
    private static ProtoChunk empty(PalettedContainerFactory factory, int minY, int height) {
        return new ProtoChunk(new ChunkPos(0, 0), UpgradeData.EMPTY, new LevelChunkSection[height / 16],
                new ProtoChunkTicks<>(), new ProtoChunkTicks<>(), LevelHeightAccessor.create(minY, height), factory, null);
    }
    private static void reject(Runnable action, String message) {
        checks++;
        try { action.run(); } catch (IllegalArgumentException | IllegalStateException expected) { return; }
        throw new AssertionError(message);
    }
    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }
}
