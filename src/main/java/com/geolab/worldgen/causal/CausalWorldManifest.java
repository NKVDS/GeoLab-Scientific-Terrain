package com.geolab.worldgen.causal;

import com.geolab.worldgen.contract.WorldScope;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.natural.GlobalPrimalNaturalHistory;
import com.geolab.worldgen.natural.GlobalPrimalSourceTrace;
import com.geolab.worldgen.natural.GlobalPrimalSedimentSurface;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;

/** Saved inputs for the explicit causal world executor. Reading this carrier
 * neither runs a planner nor grants scientific approval or installation rights.
 * The legacy generation revision/native-fill switch never selects this model. */
public final class CausalWorldManifest {
    public static final int FORMAT = 3;
    public static final String MODEL = "scientific-causal-primal-source-owned-world-v1";
    public static final String EXECUTOR = "causal-primal-demand-native-world-v1";
    public static final String EVIDENCE = "physical-source-and-native-residual-world-receipts-v1";
    public static final int MAX_BYTES = CausalRockManifestArchive.MAX_BYTES + 262_144;
    private static final int MAGIC = 0x4743574D;
    private static final int MAX_TEXT_BYTES = 1024;
    private static final int MAX_EPOCHS = 1024;

    private final CausalRockManifestArchive.Inputs inputs;
    private final GlobalPrimalNaturalHistory.Recipe clock;
    private final GlobalPrimalNaturalHistory.Limits dependencies;
    private final CausalNativeRepresentation.Declaration representation;
    private final GlobalPrimalSourceTrace.Limits sourceTrace;
    private final GlobalPrimalSedimentSurface.Policy spatial;
    private final byte[] encoded;
    private final String fingerprint;

    private CausalWorldManifest(CausalRockManifestArchive.Inputs inputs,
            GlobalPrimalNaturalHistory.Recipe clock, GlobalPrimalNaturalHistory.Limits dependencies,
            CausalNativeRepresentation.Declaration representation, GlobalPrimalSourceTrace.Limits sourceTrace,
            GlobalPrimalSedimentSurface.Policy spatial) {
        this.inputs = Objects.requireNonNull(inputs);
        this.clock = Objects.requireNonNull(clock);
        this.dependencies = Objects.requireNonNull(dependencies);
        this.representation = Objects.requireNonNull(representation);
        this.sourceTrace = Objects.requireNonNull(sourceTrace);
        this.spatial = Objects.requireNonNull(spatial);
        var selection = inputs.capabilitySelection().orElseThrow(() ->
                new IllegalArgumentException("Causal world requires an explicit process selection"));
        if (selection.declaration().activation().scope() != WorldScope.REGIONAL_ALPINE
                || inputs.intactRock().isEmpty()
                || inputs.surfaceRouting() != CausalRockManifestArchive.SurfaceRouting.PRIMAL_TRIANGLE_EDGES
                || clock.spacingMetres() != inputs.parentLimits().spacingMetres())
            throw new IllegalArgumentException("World source, scope, topology or spacing mismatch");
        if (clock.epochs().size() > MAX_EPOCHS)
            throw new IllegalArgumentException("World clock exceeds saved epoch allowance");
        var forcing = inputs.forcing();
        if (forcing.parameters().diffusivitySquareMetresPerYear() > clock.maximumDiffusivity()
                || forcing.parameters().streamErodibility() > clock.maximumStreamErodibility()
                || forcing.sedimentPorosity() < clock.minimumPorosity()
                || forcing.sedimentPorosity() > clock.maximumPorosity())
            throw new IllegalArgumentException("Geological forcing exceeds saved global clock applicability");
        encoded = encode();
        fingerprint = hash(encoded);
    }

    public static CausalWorldManifest create(CausalRockManifestArchive.Inputs inputs,
            GlobalPrimalNaturalHistory.Recipe clock, GlobalPrimalNaturalHistory.Limits dependencies,
            CausalNativeRepresentation.Declaration representation, GlobalPrimalSourceTrace.Limits sourceTrace,
            GlobalPrimalSedimentSurface.Policy spatial) {
        PlanningCancellation.checkpoint();
        return new CausalWorldManifest(inputs, clock, dependencies, representation, sourceTrace, spatial);
    }

    public CausalRockManifestArchive.Inputs inputs() { return inputs; }
    public GlobalPrimalNaturalHistory.Recipe clock() { return clock; }
    public GlobalPrimalNaturalHistory.Limits dependencies() { return dependencies; }
    public CausalNativeRepresentation.Declaration representation() { return representation; }
    public GlobalPrimalSourceTrace.Limits sourceTraceLimits() { return sourceTrace; }
    public GlobalPrimalSedimentSurface.Policy spatialPolicy() { return spatial; }
    public long seed() { return inputs.geology().seed(); }
    public String fingerprint() { return fingerprint; }
    public byte[] write() { return encoded.clone(); }

    /** All mandatory runtime identities are saved, not inferred from a current default. */
    private byte[] encode() {
        try {
            var bytes = new BoundedBytes();
            var out = new DataOutputStream(bytes);
            out.writeInt(MAGIC); out.writeInt(FORMAT);
            for (String identity : List.of(MODEL, EXECUTOR, EVIDENCE,
                    GlobalPrimalNaturalHistory.VERSION, GlobalPrimalSourceTrace.VERSION, GlobalPrimalSedimentSurface.VERSION, CausalNativeRepresentation.VERSION,
                    TallWorldSpec.scientificBareRock().fingerprint())) text(out, identity);
            block(out, CausalRockManifestArchive.write(inputs));
            text(out, clock.id()); out.writeInt(clock.spacingMetres());
            out.writeInt(clock.epochs().size());
            for (var epoch : clock.epochs()) {
                PlanningCancellation.checkpoint();
                text(out, epoch.id()); out.writeDouble(epoch.durationYears());
                out.writeDouble(epoch.rainfallMultiplier());
                out.writeByte(epoch.diffusion() ? 1 : 0); out.writeByte(epoch.streamErosion() ? 1 : 0);
            }
            for (double value : new double[]{clock.maximumStepYears(), clock.maximumDiffusivity(),
                    clock.maximumStreamErodibility(), clock.minimumPorosity(), clock.maximumPorosity(),
                    clock.dischargeCeilingCubicMetresPerSecond(), clock.cflFraction(), clock.relativeBalanceTolerance()})
                out.writeDouble(value);
            out.writeInt(dependencies.maximumGlobalNodes()); out.writeInt(dependencies.maximumStageKeys());
            out.writeInt(dependencies.maximumFaces()); out.writeLong(dependencies.maximumLogicalWork());
            out.writeInt(dependencies.maximumStackDepth()); out.writeLong(dependencies.maximumElapsedMillis());
            out.writeInt(sourceTrace.maximumEntries()); out.writeInt(sourceTrace.maximumRationalBits());
            var reconstruction = spatial.reconstruction(); var observation = spatial.observation();
            out.writeInt(reconstruction.maximumTriangles()); out.writeInt(reconstruction.maximumSourceEntries());
            out.writeInt(reconstruction.maximumRationalBits()); out.writeLong(reconstruction.maximumWork());
            out.writeInt(observation.maximumSourceEntries()); out.writeInt(observation.maximumRationalBits());
            out.writeLong(observation.maximumWork()); out.writeDouble(observation.absoluteSolidErrorM3());
            out.writeDouble(observation.absoluteMassErrorKg()); out.writeInt(observation.maximumDepth()); out.writeInt(observation.maximumTerms());
            block(out, CausalNativeRepresentation.encodeDeclaration(representation));
            out.flush(); return bytes.toByteArray();
        } catch (IOException error) { throw new IllegalArgumentException("Cannot encode causal world", error); }
    }

    public static CausalWorldManifest read(byte[] encoded) {
        Objects.requireNonNull(encoded); PlanningCancellation.checkpoint();
        if (encoded.length < 16 || encoded.length > MAX_BYTES)
            throw new IllegalArgumentException("Causal world manifest size outside allowance");
        try {
            var in = new DataInputStream(new ByteArrayInputStream(encoded));
            if (in.readInt() != MAGIC || in.readInt() != FORMAT)
                throw new IllegalArgumentException("Unsupported causal world format");
            for (String expected : List.of(MODEL, EXECUTOR, EVIDENCE,
                    GlobalPrimalNaturalHistory.VERSION, GlobalPrimalSourceTrace.VERSION, GlobalPrimalSedimentSurface.VERSION, CausalNativeRepresentation.VERSION,
                    TallWorldSpec.scientificBareRock().fingerprint()))
                if (!expected.equals(text(in))) throw new IllegalArgumentException("Causal world executor differs");
            var inputs = CausalRockManifestArchive.read(block(in, CausalRockManifestArchive.MAX_BYTES));
            String id = text(in); int spacing = in.readInt(), count = in.readInt();
            if (count < 1 || count > MAX_EPOCHS || (long) count * 22 > in.available())
                throw new IllegalArgumentException("Invalid causal world epoch count");
            var epochs = new ArrayList<GlobalPrimalNaturalHistory.Epoch>(count);
            for (int i = 0; i < count; i++) {
                PlanningCancellation.checkpoint();
                epochs.add(new GlobalPrimalNaturalHistory.Epoch(text(in), in.readDouble(),
                        in.readDouble(), bool(in), bool(in)));
            }
            var clock = new GlobalPrimalNaturalHistory.Recipe(id, spacing, epochs,
                    in.readDouble(), in.readDouble(), in.readDouble(), in.readDouble(),
                    in.readDouble(), in.readDouble(), in.readDouble(), in.readDouble());
            var limits = new GlobalPrimalNaturalHistory.Limits(in.readInt(), in.readInt(), in.readInt(),
                    in.readLong(), in.readInt(), in.readLong());
            var sourceTrace = new GlobalPrimalSourceTrace.Limits(in.readInt(), in.readInt());
            var reconstruction = new GlobalPrimalSedimentSurface.Limits(in.readInt(), in.readInt(), in.readInt(), in.readLong());
            var observation = new GlobalPrimalSedimentSurface.QueryLimits(in.readInt(), in.readInt(), in.readLong(),
                    in.readDouble(), in.readDouble(), in.readInt(), in.readInt());
            var spatial = new GlobalPrimalSedimentSurface.Policy(reconstruction, observation);
            var representation = CausalNativeRepresentation.decodeDeclaration(block(in, 16_384));
            if (in.available() != 0) throw new IllegalArgumentException("Trailing causal world fields");
            var result = create(inputs, clock, limits, representation, sourceTrace, spatial);
            if (!Arrays.equals(encoded, result.encoded))
                throw new IllegalArgumentException("Noncanonical causal world encoding");
            return result;
        } catch (IOException error) { throw new IllegalArgumentException("Truncated causal world manifest", error); }
    }

    private static boolean bool(DataInputStream in) throws IOException {
        int value = in.readUnsignedByte();
        if (value > 1) throw new IllegalArgumentException("Noncanonical saved boolean");
        return value == 1;
    }
    private static void block(DataOutputStream out, byte[] value) throws IOException {
        out.writeInt(value.length); out.write(value);
    }
    private static byte[] block(DataInputStream in, int maximum) throws IOException {
        int count = in.readInt();
        if (count < 1 || count > maximum || count > in.available())
            throw new IllegalArgumentException("Saved block exceeds remaining input or allowance");
        return in.readNBytes(count);
    }
    private static void text(DataOutputStream out, String value) throws IOException {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 1 || bytes.length > MAX_TEXT_BYTES)
            throw new IllegalArgumentException("Saved identity exceeds text allowance");
        block(out, bytes);
    }
    private static String text(DataInputStream in) throws IOException {
        return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(block(in, MAX_TEXT_BYTES))).toString();
    }
    private static String hash(byte[] bytes) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)); }
        catch (NoSuchAlgorithmException unavailable) { throw new AssertionError(unavailable); }
    }
    private static final class BoundedBytes extends ByteArrayOutputStream {
        @Override public synchronized void write(int value) {
            if (count == MAX_BYTES) throw new IllegalArgumentException("Causal world manifest too large");
            super.write(value);
        }
        @Override public synchronized void write(byte[] bytes, int offset, int length) {
            Objects.checkFromIndexSize(offset, length, bytes.length);
            if (length > MAX_BYTES - count) throw new IllegalArgumentException("Causal world manifest too large");
            super.write(bytes, offset, length);
        }
    }
}
