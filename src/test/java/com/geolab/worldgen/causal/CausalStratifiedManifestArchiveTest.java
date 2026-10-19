package com.geolab.worldgen.causal;

import com.geolab.worldgen.natural.NaturalSparseParentPlan;
import com.geolab.worldgen.natural.SparseFinalHydrology;
import com.geolab.worldgen.natural.SparseRockProvenance;
import com.geolab.worldgen.natural.SparseSedimentStratigraphy;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

/** Input-format dispatch, not saved executable exterior or player-world reopen. */
public final class CausalStratifiedManifestArchiveTest {
    private static long checks;
    private static final SparseSedimentStratigraphy.Limits STRATA = new SparseSedimentStratigraphy.Limits(1000, 100000, 4000, 4_000_000);
    private static final SparseFinalHydrology.Limits WATER = new SparseFinalHydrology.Limits(1000, 4000, 4_000_000, 96, 1e-10, 1800);
    private static final AtomicInteger WITNESSES = new AtomicInteger();
    private static final CausalWetCompiler.Exterior LAB = new CausalWetCompiler.Exterior() {
        @Override public String fingerprint() { return "stratified-manifest-prescribed-finite-exterior-v1"; }
        @Override public NaturalSparseParentPlan.BoundaryWitness witness(NaturalSparseParentPlan.BoundaryQuery q) {
            WITNESSES.incrementAndGet();
            return NaturalSparseParentPlan.BoundaryWitness.divide(q, "Finite QA history wall, not natural closure");
        }
    };
    private static CausalRockManifestArchive.Inputs fixture(boolean wet) {
        var d = CausalRockEvolutionTest.fixture(10_000_000, 1, 4096);
        return CausalRockManifestArchive.Inputs.surfaceStratified(CausalRockComponentCompiler.Manifest.from(d,
                wet ? Optional.of(WATER) : Optional.empty()), STRATA);
    }
    private static CausalRockComponentCompiler.Program rebuild(CausalRockManifestArchive.Inputs inputs) {
        return CausalRockComponentCompiler.finish(inputs.prepare(CausalRockEvolutionTest.fixture(10_000_000, 1, 4096).output(), LAB), List.of()).requireComplete();
    }
    public static void main(String[] args) throws Exception {
        if (args.length == 2) {
            var file = Path.of(args[1]);
            if (args[0].equals("write")) {
                var inputs = fixture(true); byte[] bytes = CausalRockManifestArchive.write(inputs); var p = rebuild(inputs);
                Files.createDirectories(file.getParent()); Files.write(file, bytes);
                Files.writeString(Path.of(file + ".expected"), ProcessHandle.current().pid() + "\n" + snapshot(p), StandardCharsets.UTF_8);
                System.out.println("STRATIFIED_MANIFEST_CROSS_JVM_WRITTEN pid=" + ProcessHandle.current().pid() + " bytes=" + bytes.length + " format=3 executable_exterior_saved=false");
                return;
            }
            if (args[0].equals("read")) {
                var expected = Files.readString(Path.of(file + ".expected"), StandardCharsets.UTF_8); int newline = expected.indexOf('\n');
                long writer = Long.parseLong(expected.substring(0, newline)); check(writer != ProcessHandle.current().pid(), "distinct writer/reader JVMs");
                var decoded = CausalRockManifestArchive.read(Files.readAllBytes(file)); var p = rebuild(decoded);
                check(expected.substring(newline + 1).equals(snapshot(p)), "independently rebuilt actual layer/source/slice/water/view results");
                check(p.recipe().algorithmVersion().equals(CausalRockComponentCompiler.STRATIFIED_MODEL) && p.sedimentStratigraphy().isPresent(), "persisted selection dispatches actual new operator");
                System.out.println("STRATIFIED_MANIFEST_CROSS_JVM_REBUILT_OK checks=" + checks + " writer_pid=" + writer + " reader_pid=" + ProcessHandle.current().pid()
                        + " actual_layers=true source_queries=true final_water=true explicit_live_exterior=true player_world_reopen=false publication=false");
                return;
            }
            throw new IllegalArgumentException("Expected write/read mode");
        }
        byte[] wet = null;
        for (boolean water : new boolean[] {false, true}) {
            var original = fixture(water); byte[] encoded = CausalRockManifestArchive.write(original);
            check(ByteBuffer.wrap(encoded).getInt(4) == CausalRockManifestArchive.STRATIFIED_FORMAT, "new selected law has explicit format3");
            int before = WITNESSES.get(); var decoded = CausalRockManifestArchive.read(encoded);
            check(before == WITNESSES.get(), "decode does not consult exterior or solve physics");
            check(Arrays.equals(encoded, CausalRockManifestArchive.write(decoded)), "canonical full input roundtrip");
            check(decoded.geology().history().fingerprint().equals(original.geology().history().fingerprint())
                    && decoded.stratigraphyLimits().equals(original.stratigraphyLimits()) && decoded.evolution().equals(original.evolution())
                    && decoded.finalWater().equals(original.finalWater()), "actual scientific input identities and selected capabilities restored");
            rejects(IllegalStateException.class, decoded::recompileGeology, "selected input cannot silently return legacy-only manifest dispatch");
            var a = rebuild(original); var b = rebuild(decoded);
            check(a.fingerprint().equals(b.fingerprint()) && snapshot(a).equals(snapshot(b)), "same actual selected law/queries before and after decode");
            check(b.finalWater().isPresent() == water && b.sedimentStratigraphy().isPresent() && b.particles().ledger().finalSedimentSolidM3() > 0, "optional water and positive sourced layers restored");
            var directory = Files.createTempDirectory(Path.of("build"), "stratified-input-roundtrip-"); var file = directory.resolve("manifest.gcrm");
            Files.write(file, encoded); check(Arrays.equals(encoded, Files.readAllBytes(file)), "disk input bytes preserved");
            check(snapshot(rebuild(CausalRockManifestArchive.read(Files.readAllBytes(file)))).equals(snapshot(a)), "actual disk-input rebuild parity");
            var changed = new CausalRockManifestArchive.Inputs(original.geology(), original.epoch(), original.approvalEpoch(), original.minimumSourcedY(), original.forcing(),
                    original.evolution(), original.parentLimits(), original.maximumSegments(), new SparseRockProvenance.Limits(999, 999), original.finalWater(), original.maximumCombinedWork(), original.stratigraphyLimits());
            check(changed.equals(original) && Arrays.equals(encoded, CausalRockManifestArchive.write(changed)), "unused legacy allowance is canonicalized out of selected input");
            if (water) wet = encoded;
        }
        var legacyD = CausalRockEvolutionTest.fixture(10_000_000, 10_000_000, 4096);
        var legacy = CausalRockManifestArchive.Inputs.from(CausalRockComponentCompiler.Manifest.from(legacyD, Optional.of(WATER)));
        var old = CausalRockManifestArchive.write(legacy);
        check(ByteBuffer.wrap(old).getInt(4) == 2 && CausalRockManifestArchive.read(old).stratigraphyLimits().isEmpty(), "old format2 selection unchanged");
        check(CausalRockComponentCompiler.finish(legacy.prepare(legacyD.output(), LAB), List.of()).requireComplete().sedimentStratigraphy().isEmpty(), "old archive dispatch stays homogeneous law");
        byte[] encoded = wet; var header = ByteBuffer.wrap(encoded); int offset = 12;
        for (int i = 0; i < header.getInt(8); i++) { int length = header.getInt(offset); offset += 4 + length; }
        for (int i = 0; i < offset; i++) {
            var changed = encoded.clone(); changed[i] ^= 1;
            rejects(IllegalArgumentException.class, () -> CausalRockManifestArchive.read(changed), "foreign header/module refuses");
        }
        for (int i = 0; i < encoded.length; i++) {
            var truncated = Arrays.copyOf(encoded, i);
            rejects(IllegalArgumentException.class, () -> CausalRockManifestArchive.read(truncated), "every truncation refuses");
        }
        var trailing = Arrays.copyOf(encoded, encoded.length + 1);
        rejects(IllegalArgumentException.class, () -> CausalRockManifestArchive.read(trailing), "trailing data refuses");
        rejects(IllegalArgumentException.class, () -> CausalRockManifestArchive.read(new byte[CausalRockManifestArchive.MAX_BYTES + 1]), "byte admission before parsing");
        var changed = encoded.clone(); ByteBuffer.wrap(changed).putInt(4, 2);
        rejects(IllegalArgumentException.class, () -> CausalRockManifestArchive.read(changed), "format3 cannot be downgraded by header rewrite");
        rejects(PlanningCancellation.Cancelled.class, () -> PlanningCancellation.run(() -> true, () -> CausalRockManifestArchive.read(encoded)), "read cancellation");
        check(Arrays.equals(encoded, CausalRockManifestArchive.write(CausalRockManifestArchive.read(encoded))), "failed input/cancellation does not mutate next decode");
        System.out.println("CAUSAL_STRATIFIED_MANIFEST_ARCHIVE_OK checks=" + checks + " format3=true format2_unchanged=true actual_source_dispatch=true disk_inputs=true exterior_saved=false player_world_reopen=false publication=false full_visible_chunks_per_second=UNMEASURED");
    }
    private static String snapshot(CausalRockComponentCompiler.Program p) {
        var out = new StringBuilder("qa-stratified-snapshot-v1/no-authority\n").append(p.fingerprint()).append('\n').append(p.recipe().fingerprint()).append('\n');
        var strata = p.sedimentStratigraphy().orElseThrow(); out.append(strata.fingerprint()).append('\n').append(strata.ledger()).append('\n');
        for (var c : strata.columns().values()) {
            out.append(c.nodeId()).append('/').append(Double.toHexString(c.bedrockY())).append('/').append(Double.toHexString(c.representedSurfaceY())).append('/').append(c.layers()).append('\n');
            if (!c.layers().isEmpty()) out.append(strata.slice(c.nodeId(), c.bedrockY(), c.representedSurfaceY(),
                    new SparseSedimentStratigraphy.QueryLimits(100000, 4000, 1000000)).requireComplete()).append('\n');
        }
        out.append(p.particles()).append('\n').append(p.sedimentQuery().fingerprint()).append('\n');
        out.append(p.finalWater().map(SparseFinalHydrology.Result::ledger)).append('\n');
        for (int z = -3; z < 1; z++) for (int x = -3; x < 1; x++) out.append(p.realize(x, z)).append('\n');
        check(!p.publicationAuthorized() && !strata.lateralInterpolationResolved(), "QA snapshot grants no spatial/native authority");
        return out.toString();
    }
    private static void check(boolean condition, String message) { checks++; if (!condition) throw new AssertionError(message); }
    private static void rejects(Class<? extends Throwable> type, Runnable action, String message) {
        try { action.run(); throw new AssertionError(message); } catch (Throwable t) { if (!type.isInstance(t)) throw t; checks++; }
    }
}
