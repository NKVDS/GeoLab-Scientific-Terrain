package com.geolab.worldgen.causal;

import static com.geolab.worldgen.geology.GeologicalHistory.*;
import com.geolab.worldgen.geology.GeologicalHistory;
import com.geolab.worldgen.geology.GeologicalFrame;
import com.geolab.worldgen.geology.GeologicalMaterial;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** QA input archive, not a serialized approval, cache or production-world format. */
public final class CausalDryDeclarationArchive {
    public static final int FORMAT = 1;
    public static final int MAX_BYTES = 524_288;
    public static final int MAX_TEXT_BYTES = 1_024;
    private static final int MAGIC = 0x47434441;
    private static final String PURPOSE = "qa-inputs/recompile-required/no-publication-authority";
    private CausalDryDeclarationArchive() { }

    public static byte[] write(CausalDryCompiler.Declaration declaration) {
        Objects.requireNonNull(declaration);
        PlanningCancellation.checkpoint();
        var h = declaration.history();
        count(h.layers().size(), 64); count(h.intrusions().size(), 64); count(h.frame().changes().size(), 32);
        if (!h.metamorphism().isEmpty() || !h.unconformities().isEmpty() || h.volcanism().isPresent()
                || h.frame().changes().stream().anyMatch(c -> !(c instanceof GeologicalFrame.Fold))
                || h.intrusions().stream().anyMatch(i -> i.kind() != IntrusionKind.DIKE_X))
            throw new IllegalArgumentException("Unsupported archive process; no process may be silently omitted");
        var bytes = new BoundedBytes();
        try (var out = new DataOutputStream(bytes)) {
            out.writeInt(MAGIC); out.writeInt(FORMAT);
            text(out, PURPOSE); text(out, CausalDryCompiler.MODEL); text(out, CausalDryCompiler.EXECUTOR);
            text(out, CausalDryCompiler.EVIDENCE); text(out, GeologicalHistory.VERSION);
            text(out, TallWorldSpec.scientificBareRock().fingerprint());
            out.writeLong(declaration.seed()); text(out, declaration.epoch());
            domain(out, declaration.historicalSupport()); domain(out, declaration.outputDomain());
            var s = declaration.stripping();
            text(out, s.id()); out.writeInt(s.order()); out.writeDouble(s.rateMetresPerYear()); out.writeDouble(s.years());
            text(out, s.receiverId()); out.writeDouble(s.receiverCapacityKg());
            enums(out, declaration.requiredCapabilities(), CausalDryCompiler.Capability.class);
            var p = h.parent();
            text(out, p.id()); enums(out, p.allowed(), Background.class); out.writeBoolean(p.modernVolcanism());
            out.writeDouble(p.maximumOpeningMetres()); out.writeDouble(p.strikeRadians()); out.writeDouble(h.paleoSurfaceY());
            out.writeInt(h.layers().size());
            for (var l : h.layers()) {
                PlanningCancellation.checkpoint();
                text(out, l.id()); out.writeDouble(l.baseY()); out.writeDouble(l.topY()); material(out, l.material());
                var r = l.result();
                text(out, r.sourceId()); text(out, r.cementSourceId()); out.writeDouble(r.solidSupplyM3());
                out.writeDouble(r.cementSolidM3()); out.writeDouble(r.initialPorosity()); out.writeDouble(r.finalPorosity());
                out.writeDouble(r.depositedBulkM3()); out.writeDouble(r.consolidatedBulkM3()); out.writeDouble(r.grainDensityKgM3());
                text(out, r.paleoEnvironment()); out.writeInt(r.depositionOrder()); out.writeInt(r.lithificationOrder());
                out.writeDouble(l.historicalAreaM2());
            }
            out.writeInt(h.intrusions().size());
            for (var i : h.intrusions()) {
                PlanningCancellation.checkpoint();
                text(out, i.id()); text(out, i.kind().name());
                var b = i.body();
                out.writeDouble(b.minX()); out.writeDouble(b.maxX()); out.writeDouble(b.minY());
                out.writeDouble(b.maxY()); out.writeDouble(b.minZ()); out.writeDouble(b.maxZ());
                var m = i.supply();
                text(out, m.id()); out.writeDouble(m.massKg()); out.writeDouble(m.densityKgM3()); out.writeDouble(m.silicaWeightFraction());
                var a = i.accommodation();
                out.writeDouble(a.leftDisplacementX()); out.writeDouble(a.rightDisplacementX());
                out.writeDouble(a.sweptLeftM3()); out.writeDouble(a.sweptRightM3()); text(out, a.mechanism());
                var c = i.cooling();
                out.writeDouble(c.magmaC()); out.writeDouble(c.countryC()); out.writeDouble(c.diffusivityM2S());
                out.writeDouble(c.elapsedSeconds()); out.writeDouble(c.contactProxyThresholdC()); text(out, c.model());
                out.writeInt(i.emplacementOrder()); out.writeInt(i.coolingOrder()); material(out, i.rock());
            }
            out.writeInt(h.frame().changes().size());
            for (var change : h.frame().changes()) {
                PlanningCancellation.checkpoint();
                var f = (GeologicalFrame.Fold) change;
                text(out, "vertical-shear-fold-v1"); text(out, f.id()); out.writeInt(f.order());
                out.writeDouble(f.amplitudeMetres()); out.writeDouble(f.wavelengthMetres()); out.writeDouble(f.strikeRadians());
            }
        } catch (IOException failure) {
            throw new IllegalArgumentException("Cannot encode bounded causal declaration", failure);
        }
        PlanningCancellation.checkpoint();
        return bytes.toByteArray();
    }

    /** Reconstructs real inputs and reruns geological constructors, but does NOT compile/freeze them. */
    public static CausalDryCompiler.Declaration read(byte[] encoded) {
        Objects.requireNonNull(encoded);
        PlanningCancellation.checkpoint();
        if (encoded.length > MAX_BYTES) throw new IllegalArgumentException("Archive exceeds byte admission");
        try (var in = new DataInputStream(new ByteArrayInputStream(encoded.clone()))) {
            if (in.readInt() != MAGIC || in.readInt() != FORMAT) throw new IllegalArgumentException("Unsupported archive header");
            require(text(in), PURPOSE); require(text(in), CausalDryCompiler.MODEL); require(text(in), CausalDryCompiler.EXECUTOR);
            require(text(in), CausalDryCompiler.EVIDENCE); require(text(in), GeologicalHistory.VERSION);
            require(text(in), TallWorldSpec.scientificBareRock().fingerprint());
            long seed = in.readLong(); String epoch = text(in);
            var support = domain(in); var output = domain(in);
            var stripping = new CausalDryCompiler.Stripping(text(in), in.readInt(), number(in), number(in), text(in), number(in));
            var capabilities = enums(in, CausalDryCompiler.Capability.class);
            var parent = new Parent(text(in), enums(in, Background.class), bool(in), number(in), number(in));
            double roof = number(in);
            int layersCount = count(in.readInt(), 64);
            if (layersCount == 0) throw new IllegalArgumentException("Archive requires sourced country layers");
            var layers = new ArrayList<Layer>(layersCount);
            for (int n = 0; n < layersCount; n++) {
                PlanningCancellation.checkpoint();
                String id = text(in); double base = number(in), top = number(in); var material = material(in);
                var sediment = new Sedimentation(text(in), text(in), number(in), number(in), number(in), number(in),
                        number(in), number(in), number(in), text(in), in.readInt(), in.readInt());
                layers.add(new Layer(id, base, top, material, sediment, number(in)));
            }
            int intrusionCount = count(in.readInt(), 64);
            var intrusions = new ArrayList<Intrusion>(intrusionCount);
            for (int n = 0; n < intrusionCount; n++) {
                PlanningCancellation.checkpoint();
                String id = text(in); require(text(in), IntrusionKind.DIKE_X.name());
                var box = new Box(number(in), number(in), number(in), number(in), number(in), number(in));
                var magma = new MagmaSupply(text(in), number(in), number(in), number(in));
                var opening = new Accommodation(number(in), number(in), number(in), number(in), text(in));
                var cooling = new Cooling(number(in), number(in), number(in), number(in), number(in), text(in));
                intrusions.add(new Intrusion(id, box, magma, opening, cooling, in.readInt(), in.readInt(), material(in)));
            }
            int foldCount = count(in.readInt(), 32);
            var changes = new ArrayList<GeologicalFrame.Change>(foldCount);
            for (int n = 0; n < foldCount; n++) {
                PlanningCancellation.checkpoint(); require(text(in), "vertical-shear-fold-v1");
                changes.add(new GeologicalFrame.Fold(text(in), in.readInt(), number(in), number(in), number(in)));
            }
            if (in.read() != -1) throw new IllegalArgumentException("Trailing declaration data");
            var history = new GeologicalHistory(parent, layers, intrusions, roof, new GeologicalFrame(changes), List.of(), List.of());
            var result = new CausalDryCompiler.Declaration(seed, epoch, history, support, output, stripping, capabilities);
            PlanningCancellation.checkpoint();
            return result;
        } catch (IOException failure) {
            throw new IllegalArgumentException("Malformed causal declaration", failure);
        }
    }

    private static void domain(DataOutputStream out, CausalDryCompiler.Domain d) throws IOException {
        out.writeInt(d.minX()); out.writeInt(d.maxX()); out.writeInt(d.minZ()); out.writeInt(d.maxZ());
    }
    private static CausalDryCompiler.Domain domain(DataInputStream in) throws IOException {
        return new CausalDryCompiler.Domain(in.readInt(), in.readInt(), in.readInt(), in.readInt());
    }
    private static void material(DataOutputStream out, GeologicalMaterial m) throws IOException {
        text(out, m.unitId()); text(out, m.lithology().name()); text(out, m.origin());
        var p = m.properties();
        out.writeDouble(p.grainDensityKgM3()); out.writeDouble(p.porosity()); out.writeDouble(p.conductivityMPerS());
        out.writeDouble(p.resistance()); out.writeDouble(p.jointDensity()); text(out, p.calibration());
        var s = m.structure();
        out.writeDouble(s.normalX()); out.writeDouble(s.normalY()); out.writeDouble(s.normalZ()); out.writeBoolean(s.foliated());
        out.writeDouble(s.connectedApertureMetres()); text(out, s.evidence()); text(out, m.alteration());
    }
    private static GeologicalMaterial material(DataInputStream in) throws IOException {
        return new GeologicalMaterial(text(in), GeologicalMaterial.Lithology.valueOf(text(in)), text(in),
                new GeologicalMaterial.Properties(number(in), number(in), number(in), number(in), number(in), text(in)),
                new GeologicalMaterial.Structure(number(in), number(in), number(in), bool(in), number(in), text(in)), text(in));
    }
    private static <E extends Enum<E>> void enums(DataOutputStream out, Set<E> values, Class<E> type) throws IOException {
        out.writeInt(count(values.size(), type.getEnumConstants().length));
        for (var value : type.getEnumConstants()) if (values.contains(value)) text(out, value.name());
    }
    private static <E extends Enum<E>> Set<E> enums(DataInputStream in, Class<E> type) throws IOException {
        int n = count(in.readInt(), type.getEnumConstants().length);
        var result = EnumSet.noneOf(type); int last = -1;
        for (int i = 0; i < n; i++) {
            var value = Enum.valueOf(type, text(in));
            if (value.ordinal() <= last) throw new IllegalArgumentException("Unordered/duplicate archive set");
            result.add(value); last = value.ordinal();
        }
        return Set.copyOf(result);
    }
    private static int count(int n, int max) {
        if (n < 0 || n > max) throw new IllegalArgumentException("Archive count exceeds admission");
        return n;
    }
    private static double number(DataInputStream in) throws IOException {
        double value = in.readDouble();
        if (!Double.isFinite(value)) throw new IllegalArgumentException("Nonfinite archived input");
        return value;
    }
    private static boolean bool(DataInputStream in) throws IOException {
        int value = in.readUnsignedByte();
        if (value > 1) throw new IllegalArgumentException("Noncanonical archive boolean");
        return value == 1;
    }
    private static void text(DataOutputStream out, String value) throws IOException {
        if (value.isBlank() || value.length() > MAX_TEXT_BYTES) throw new IllegalArgumentException("Archive text exceeds admission");
        try {
            var data = StandardCharsets.UTF_8.newEncoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).encode(java.nio.CharBuffer.wrap(value));
            if (data.remaining() > MAX_TEXT_BYTES) throw new IllegalArgumentException("Archive UTF8 exceeds admission");
            out.writeInt(data.remaining()); out.write(data.array(), data.position(), data.remaining());
        } catch (CharacterCodingException failure) { throw new IllegalArgumentException("Invalid archive text", failure); }
    }
    private static String text(DataInputStream in) throws IOException {
        int length = count(in.readInt(), MAX_TEXT_BYTES);
        if (length == 0 || length > in.available()) throw new IllegalArgumentException("Missing/truncated archive text");
        var data = in.readNBytes(length);
        String value = StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(data)).toString();
        if (value.isBlank()) throw new IllegalArgumentException("Blank archive text");
        return value;
    }
    private static void require(String actual, String expected) {
        if (!actual.equals(expected)) throw new IllegalArgumentException("Unsupported archive model/version/process");
    }
    private static final class BoundedBytes extends ByteArrayOutputStream {
        @Override public synchronized void write(int b) { admit(1); super.write(b); }
        @Override public synchronized void write(byte[] b, int offset, int length) { admit(length); super.write(b, offset, length); }
        private void admit(int length) {
            if (length < 0 || length > MAX_BYTES - count) throw new IllegalArgumentException("Archive exceeds byte admission");
        }
    }
}
