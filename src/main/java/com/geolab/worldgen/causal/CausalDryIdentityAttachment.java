package com.geolab.worldgen.causal;

import java.util.Set;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.attachment.IAttachmentHolder;
import net.neoforged.neoforge.attachment.IAttachmentSerializer;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import net.neoforged.neoforge.registries.RegisterEvent;

/** Registered carrier only. Assignment/restoration is explicit and limited to detached QA artifacts. */
public final class CausalDryIdentityAttachment {
    public static final String KEY = "geolab:qa_causal_dry_origin";
    public static final AttachmentType<CausalDryChunkIdentity> TYPE = AttachmentType
            .<CausalDryChunkIdentity>builder(() -> {
                throw new IllegalStateException("QA origin requires an actual approved realization; no lazy default");
            }).serialize(new IAttachmentSerializer<CausalDryChunkIdentity>() {
                @Override public CausalDryChunkIdentity read(IAttachmentHolder holder, ValueInput input) {
                    if (!input.keySet().equals(Set.of("identity")))
                        throw new IllegalArgumentException("Origin attachment fields differ from schema");
                    var identity = CausalDryChunkIdentity.read(input.read("identity", CompoundTag.CODEC).orElseThrow());
                    if (!(holder instanceof ChunkAccess chunk))
                        throw new IllegalArgumentException("QA origin requires a chunk owner");
                    identity.requireOwner(chunk);
                    return identity;
                }
                @Override public boolean write(CausalDryChunkIdentity identity, ValueOutput output) {
                    output.store("identity", CompoundTag.CODEC, identity.write());
                    return true;
                }
            }).build();

    private CausalDryIdentityAttachment() { }

    public static void register(RegisterEvent event) {
        if (event.getRegistryKey().equals(NeoForgeRegistries.ATTACHMENT_TYPES.key()))
            event.register(NeoForgeRegistries.ATTACHMENT_TYPES.key(), helper ->
                    helper.register(Identifier.parse(KEY), TYPE));
    }

    public static void attach(CausalDryProgram program, CausalDryNativeChunk.Realization realization) {
        var chunk = realization.chunk();
        if (chunk.hasData(TYPE)) throw new IllegalArgumentException("QA origin already assigned");
        chunk.setData(TYPE, CausalDryChunkIdentity.from(program, realization));
    }

    public static CausalDryChunkIdentity requirePresent(CausalDryProgram program,
            CausalDryNativeSection.Palette palette, ChunkAccess chunk) {
        if (!chunk.hasData(TYPE)) throw new IllegalArgumentException("Required QA origin absent or skipped by native loader");
        var identity = chunk.getData(TYPE);
        identity.requireMatches(program, palette, chunk);
        return identity;
    }

    /** Native loader skips serializer exceptions. Preflight before mutation and verify presence afterwards. */
    public static void restoreExpected(CausalDryProgram program, CausalDryNativeSection.Palette palette,
            ChunkAccess chunk, HolderLookup.Provider registries, CompoundTag attachments) {
        if (chunk.hasData(TYPE)) throw new IllegalArgumentException("QA restore requires an unmarked destination");
        if (attachments == null || !(attachments.get(KEY) instanceof CompoundTag carrier)
                || !carrier.keySet().equals(Set.of("identity"))
                || !(carrier.get("identity") instanceof CompoundTag tag))
            throw new IllegalArgumentException("Required QA origin missing/malformed before native load");
        var expected = CausalDryChunkIdentity.read(tag);
        expected.requireMatches(program, palette, chunk);
        chunk.readAttachmentsFromNBT(registries, attachments);
        if (!requirePresent(program, palette, chunk).equals(expected))
            throw new IllegalArgumentException("Native loader changed QA origin");
    }
}
