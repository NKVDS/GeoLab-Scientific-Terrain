package com.geolab.worldgen.causal;

import com.geolab.worldgen.geology.GeologicalFrame;
import com.geolab.worldgen.geology.GeologicalHistory;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

/** Real input/field/ledger parity, malformed admission and explicit recompile controls. */
public final class CausalDryDeclarationArchiveTest {
    private static long checks;
    public static void main(String[] args) {
        for (boolean strip : List.of(false, true)) for (boolean folds : List.of(false, true))
            roundtrip(CausalDryProgramTest.fixture(73, strip, folds));
        var d = CausalDryProgramTest.fixture(Long.MIN_VALUE, true, true);
        roundtrip(copy(d, "\u5730\u8d28/\u03b1/\ud83c\udf0b", d.history(), d.stripping(), d.requiredCapabilities()));
        var h = d.history();
        var noIntrusion = new GeologicalHistory(new GeologicalHistory.Parent(h.parent().id(), h.parent().allowed(),
                false, h.parent().maximumOpeningMetres(), -0.0), h.layers(), List.of(), h.paleoSurfaceY(),
                h.frame(), List.of(), List.of());
        roundtrip(copy(d, d.epoch(), noIntrusion, d.stripping(), d.requiredCapabilities()));
        malformed(d);
        mutationMatrix(d);
        nonAuthority(d);
        cancellation(d);
        System.out.println("CAUSAL_DRY_DECLARATION_ARCHIVE_OK checks=" + checks
                + " actual_inputs=true explicit_recompile=true query_ledger_parity=true publication_authority=false"
                + " full_world_reopen=false full_chunk_throughput=UNMEASURED");
    }

    private static void roundtrip(CausalDryCompiler.Declaration original) {
        byte[] encoded = CausalDryDeclarationArchive.write(original);
        var loaded = CausalDryDeclarationArchive.read(encoded);
        check(loaded != original && loaded.history() != original.history(), "no live history reference shortcut");
        check(loaded.seed() == original.seed() && loaded.epoch().equals(original.epoch()), "world input parity");
        check(loaded.historicalSupport().equals(original.historicalSupport()) && loaded.outputDomain().equals(original.outputDomain()), "physical domains");
        check(loaded.requiredCapabilities().equals(original.requiredCapabilities()) && loaded.stripping().equals(original.stripping()), "process inputs");
        var a = original.history(); var b = loaded.history();
        check(a.parent().equals(b.parent()) && a.layers().equals(b.layers()) && a.intrusions().equals(b.intrusions()), "all source/thermal/material/property inputs");
        check(a.frame().changes().equals(b.frame().changes()) && a.paleoSurfaceY() == b.paleoSurfaceY(), "ordered actual deformation");
        check(a.fingerprint().equals(b.fingerprint()), "derived history identity");
        check(Arrays.equals(encoded, CausalDryDeclarationArchive.write(loaded)), "canonical exact binary roundtrip");
        var source = CausalDryCompiler.compile(original); var rebuilt = CausalDryCompiler.compile(loaded);
        check(source != rebuilt && source.fingerprint().equals(rebuilt.fingerprint()), "independently compiled approval parity");
        check(source.removal().equals(rebuilt.removal()), "actual removal and finite receiver allocation parity");
        check(source.minimumSurface() == rebuilt.minimumSurface() && source.maximumSurface() == rebuilt.maximumSurface(), "analytic envelope");
        for (int z = -32; z < 32; z++) for (int x = -32; x < 32; x++) {
            check(Double.doubleToRawLongBits(source.surfaceY(x + .5, z + .5))
                    == Double.doubleToRawLongBits(rebuilt.surfaceY(x + .5, z + .5)), "exact surface parity");
            check(source.column(x, z).equals(rebuilt.column(x, z)), "all interval provenance/properties/orientations");
            for (int y : new int[] { -2048, 0, 799, 800, 1500, 2000 })
                check(source.material(x + .5, y + .5, z + .5).equals(rebuilt.material(x + .5, y + .5, z + .5)), "actual 3D query parity");
        }
        for (var pos : List.of(new int[] {-1, 0}, new int[] {0, -1}))
            check(source.realize(pos[0], pos[1]).rocks().equals(rebuilt.realize(pos[0], pos[1]).rocks()), "detached realized chunk parity");
        Arrays.fill(encoded, (byte) 0);
        check(CausalDryDeclarationArchive.write(loaded)[0] != 0, "decoded object owns inputs, not caller bytes");
        rejects(() -> loaded.requiredCapabilities().clear(), UnsupportedOperationException.class, "capabilities immutable");
        System.out.println("CAUSAL_DRY_ARCHIVE_PARITY bytes=" + CausalDryDeclarationArchive.write(original).length
                + " columns=4096 explicit_compile=true stripping=" + original.stripping().thicknessMetres()
                + " folds=" + original.history().frame().changes().size());
    }

    private static void malformed(CausalDryCompiler.Declaration d) {
        var bytes = CausalDryDeclarationArchive.write(d);
        for (int n = 0; n < bytes.length; n++) {
            var prefix = Arrays.copyOf(bytes, n);
            rejects(() -> CausalDryDeclarationArchive.read(prefix), IllegalArgumentException.class, "every truncated prefix refuses");
        }
        rejects(() -> CausalDryDeclarationArchive.read(new byte[CausalDryDeclarationArchive.MAX_BYTES + 1]), IllegalArgumentException.class, "byte admission before clone");
        var trailing = Arrays.copyOf(bytes, bytes.length + 1);
        rejects(() -> CausalDryDeclarationArchive.read(trailing), IllegalArgumentException.class, "trailing data");
        corruptInt(bytes, 0, 0); corruptInt(bytes, 4, 2);
        corruptInt(bytes, 8, Integer.MAX_VALUE); corruptInt(bytes, 8, -1);
        corruptByte(bytes, 12, 0xFF);
        for (String version : List.of(CausalDryCompiler.MODEL, CausalDryCompiler.EXECUTOR, CausalDryCompiler.EVIDENCE,
                GeologicalHistory.VERSION, "vertical-shear-fold-v1", "DIKE_X"))
            corruptByte(bytes, position(bytes, version), '?');
        int strip = position(bytes, d.stripping().id()) + utf8(d.stripping().id()).length;
        var nonfinite = bytes.clone(); ByteBuffer.wrap(nonfinite).putDouble(strip + 4, Double.NaN);
        rejects(() -> CausalDryDeclarationArchive.read(nonfinite), IllegalArgumentException.class, "NaN refuses");
        var infinity = bytes.clone(); ByteBuffer.wrap(infinity).putDouble(strip + 4, Double.POSITIVE_INFINITY);
        rejects(() -> CausalDryDeclarationArchive.read(infinity), IllegalArgumentException.class, "infinity refuses");
        int rock = position(bytes, "ROCK");
        corruptInt(bytes, rock - 8, Integer.MAX_VALUE); corruptInt(bytes, rock - 8, -1);
        // Replace the second capability with a length-preserving duplicate stream.
        int terrain = position(bytes, "TERRAIN");
        var dup = new java.io.ByteArrayOutputStream();
        dup.writeBytes(Arrays.copyOf(bytes, terrain - 4));
        dup.writeBytes(ByteBuffer.allocate(4).putInt(4).array()); dup.writeBytes(utf8("ROCK"));
        dup.writeBytes(Arrays.copyOfRange(bytes, terrain + 7, bytes.length));
        var duplicateSet = dup.toByteArray();
        rejects(() -> CausalDryDeclarationArchive.read(duplicateSet), IllegalArgumentException.class, "duplicate set refuses");
        int parentEnd = position(bytes, "INTRUSIVE") + "INTRUSIVE".length();
        corruptByte(bytes, parentEnd, 2);
        corruptInt(bytes, parentEnd + 1 + 24, 65);
        corruptInt(bytes, parentEnd + 1 + 24, -1);
        corruptInt(bytes, parentEnd + 1 + 24, 0);
        rejects(() -> CausalDryDeclarationArchive.write(copy(d, "a".repeat(1025), d.history(), d.stripping(), d.requiredCapabilities())), IllegalArgumentException.class, "bounded writer text");
        rejects(() -> CausalDryDeclarationArchive.write(copy(d, "\u4e2d".repeat(400), d.history(), d.stripping(), d.requiredCapabilities())), IllegalArgumentException.class, "byte rather than character bound");
        rejects(() -> CausalDryDeclarationArchive.write(copy(d, "invalid/\ud800", d.history(), d.stripping(), d.requiredCapabilities())), IllegalArgumentException.class, "malformed UTF16 not replaced silently");
        var h = d.history();
        var fault = new GeologicalHistory(h.parent(), h.layers(), h.intrusions(), h.paleoSurfaceY(),
                new GeologicalFrame(List.of(new GeologicalFrame.Fault("fault", 40, 0, 20, 3, .001))), List.of(), List.of());
        rejects(() -> CausalDryDeclarationArchive.write(copy(d, d.epoch(), fault, d.stripping(), d.requiredCapabilities())), IllegalArgumentException.class, "unsupported process never omitted");
    }

    private static void mutationMatrix(CausalDryCompiler.Declaration d) {
        var source = CausalDryDeclarationArchive.write(d);
        int accepted = 0, refused = 0;
        for (int mask : new int[] {1, 128}) for (int offset = 0; offset < source.length; offset++) {
            byte[] altered = source.clone(); altered[offset] ^= (byte) mask;
            CausalDryCompiler.Declaration loaded;
            try { loaded = CausalDryDeclarationArchive.read(altered); }
            catch (IllegalArgumentException expected) { refused++; checks++; continue; }
            check(Arrays.equals(altered, CausalDryDeclarationArchive.write(loaded)), "admitted mutations must preserve all input bits");
            accepted++;
        }
        check(accepted > 0 && refused > 0, "mutation matrix exercises both real input changes and malformed refusal");
        System.out.println("CAUSAL_DRY_ARCHIVE_MUTATION_MATRIX accepted_declarations=" + accepted
                + " refused=" + refused + " automatic_approval=false");
    }

    private static void nonAuthority(CausalDryCompiler.Declaration d) {
        var s = d.stripping();
        var unfunded = copy(d, d.epoch(), d.history(), new CausalDryCompiler.Stripping(s.id(), s.order(), s.rateMetresPerYear(),
                s.years(), s.receiverId(), 1), d.requiredCapabilities());
        var loaded = CausalDryDeclarationArchive.read(CausalDryDeclarationArchive.write(unfunded));
        check(loaded.stripping().receiverCapacityKg() == 1, "archive does not fabricate funding");
        rejects(() -> CausalDryCompiler.compile(loaded), IllegalArgumentException.class, "structural read is not scientific approval");
        var wet = copy(d, d.epoch(), d.history(), d.stripping(), Set.of(CausalDryCompiler.Capability.ROCK,
                CausalDryCompiler.Capability.TERRAIN, CausalDryCompiler.Capability.WATER));
        var wetRead = CausalDryDeclarationArchive.read(CausalDryDeclarationArchive.write(wet));
        check(wetRead.requiredCapabilities().contains(CausalDryCompiler.Capability.WATER), "no selective loss of unsupported capability");
        rejects(() -> CausalDryCompiler.compile(wetRead), IllegalArgumentException.class, "no wet fallback approval");
        var source = CausalDryCompiler.compile(d);
        var changed = CausalDryCompiler.compile(CausalDryDeclarationArchive.read(CausalDryDeclarationArchive.write(
                copy(d, "changed", d.history(), d.stripping(), d.requiredCapabilities()))));
        check(!source.fingerprint().equals(changed.fingerprint()), "valid altered inputs cannot impersonate saved origin");
    }

    private static void cancellation(CausalDryCompiler.Declaration d) {
        var bytes = CausalDryDeclarationArchive.write(d);
        for (int limit : new int[] {0, 3}) {
            var reads = new AtomicInteger();
            rejects(() -> PlanningCancellation.run(() -> reads.incrementAndGet() > limit,
                    () -> CausalDryDeclarationArchive.read(bytes)), PlanningCancellation.Cancelled.class, "read cancellation");
            var writes = new AtomicInteger();
            rejects(() -> PlanningCancellation.run(() -> writes.incrementAndGet() > limit,
                    () -> CausalDryDeclarationArchive.write(d)), PlanningCancellation.Cancelled.class, "write cancellation");
        }
        check(Arrays.equals(bytes, CausalDryDeclarationArchive.write(CausalDryDeclarationArchive.read(bytes))), "cancelled work cannot poison retry");
    }
    private static CausalDryCompiler.Declaration copy(CausalDryCompiler.Declaration d, String epoch,
            GeologicalHistory history, CausalDryCompiler.Stripping stripping, Set<CausalDryCompiler.Capability> capabilities) {
        return new CausalDryCompiler.Declaration(d.seed(), epoch, history, d.historicalSupport(), d.outputDomain(), stripping, capabilities);
    }
    private static byte[] utf8(String text) { return text.getBytes(StandardCharsets.UTF_8); }
    private static int position(byte[] bytes, String text) {
        byte[] match = utf8(text);
        outer: for (int i = 0; i <= bytes.length - match.length; i++) {
            for (int j = 0; j < match.length; j++) if (bytes[i + j] != match[j]) continue outer;
            return i;
        }
        throw new AssertionError("Missing fixture field " + text);
    }
    private static void corruptInt(byte[] bytes, int offset, int value) {
        var altered = bytes.clone(); ByteBuffer.wrap(altered).putInt(offset, value);
        rejects(() -> CausalDryDeclarationArchive.read(altered), IllegalArgumentException.class, "malformed count/header");
    }
    private static void corruptByte(byte[] bytes, int offset, int value) {
        var altered = bytes.clone(); altered[offset] = (byte) value;
        rejects(() -> CausalDryDeclarationArchive.read(altered), IllegalArgumentException.class, "malformed type/model/text");
    }
    private static void check(boolean value, String message) { checks++; if (!value) throw new AssertionError(message); }
    private static void rejects(Runnable action, Class<? extends Throwable> expected, String message) {
        checks++;
        try { action.run(); } catch (Throwable failure) {
            if (expected.isInstance(failure)) return;
            throw new AssertionError(message + ": wrong exception", failure);
        }
        throw new AssertionError(message + ": accepted");
    }
}
