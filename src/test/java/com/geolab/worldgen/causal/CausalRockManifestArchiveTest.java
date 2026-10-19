package com.geolab.worldgen.causal;

import com.geolab.worldgen.natural.NaturalSparseParentPlan;
import com.geolab.worldgen.natural.SparseFinalHydrology;
import com.geolab.worldgen.natural.SparseLandscapeEvolution;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

/** Complete scientific-input reconstruction, then actual positive rock/water execution. */
public final class CausalRockManifestArchiveTest {
    private static long checks;
    private static final String REFERENCE_FORMAT = "qa-independent-reference/materials-sediment-cubes-columns-joint-ranges-v6/no-authority";
    private static final CausalRockEvolutionCompiler.CubeLimits CUBES = new CausalRockEvolutionCompiler.CubeLimits(4000, 4_000_000);
    private static final SparseFinalHydrology.Limits WATER = new SparseFinalHydrology.Limits(1000, 4000, 4_000_000, 96, 1e-10, 1800);
    private static final CausalWetCompiler.Exterior LAB = new CausalWetCompiler.Exterior() {
        @Override public String fingerprint() { return "explicit-archive-laboratory-history-wall-v1"; }
        @Override public NaturalSparseParentPlan.BoundaryWitness witness(NaturalSparseParentPlan.BoundaryQuery q) {
            return NaturalSparseParentPlan.BoundaryWitness.divide(q, "Prescribed laboratory boundary, not a natural divide");
        }
    };
    public static void main(String[] args) throws Exception {
        if (args.length != 0) {
            if (args.length != 2) throw new IllegalArgumentException("QA mode requires write/read and one internal file");
            crossJvm(args[0], Path.of(args[1]));
            return;
        }
        var d = CausalRockEvolutionTest.fixture(10_000_000, 10_000_000, 4096);
        var manifest = CausalRockComponentCompiler.Manifest.from(d, Optional.of(WATER));
        var wet = executeRoundtrip(manifest, d.output());
        var dry = executeRoundtrip(CausalRockComponentCompiler.Manifest.from(d, Optional.empty()), d.output());
        check(wet.solids().equals(dry.solids()) && wet.historicalWater().equals(dry.historicalWater()), "final-stage activation must not erase historical physics");
        check(wet.workConsumed() > dry.workConsumed(), "inactive final-water stage actually skips solver work");
        var epochs = List.of(new SparseLandscapeEvolution.Epoch("rain-first", .25, .8,
                        Set.of(SparseLandscapeEvolution.Process.HILLSLOPE_DIFFUSION, SparseLandscapeEvolution.Process.STREAM_EROSION)),
                new SparseLandscapeEvolution.Epoch("rain-second", .75, 1.2, Set.of(SparseLandscapeEvolution.Process.STREAM_EROSION)));
        var varied = new CausalRockComponentCompiler.Manifest(manifest.geology(), "\u6f14\u5316/\u03b1", 17,
                manifest.minimumSourcedY(), manifest.forcing(), new SparseLandscapeEvolution.Plan(epochs, d.evolution().limits()),
                manifest.parentLimits(), manifest.maximumSegments(), manifest.particleLimits(), manifest.finalWater(), manifest.maximumCombinedWork());
        executeRoundtrip(varied, d.output());
        var inputs = CausalRockManifestArchive.Inputs.from(manifest);
        malformed(inputs);
        mutationMatrix(inputs);
        noAuthorityAndFailure(inputs, d.output());
        cancellation(inputs);
        maximumEpochsAndBytes(inputs);
        System.out.println("CAUSAL_ROCK_MANIFEST_ARCHIVE_OK checks=" + checks + " positive_erosion=true positive_water=true"
                + " actual_disk_inputs=true optional_stage_rebuilt=true exterior_serialized=false natural_closure=false"
                + " publication_authority=false world_reopen=false complete_visible_chunks_per_second=UNMEASURED");
    }

    private static void crossJvm(String mode, Path file) throws Exception {
        file = file.toAbsolutePath().normalize();
        if (!file.startsWith(Path.of("build").toAbsolutePath().normalize()))
            throw new IllegalArgumentException("Cross-JVM QA files must stay inside build");
        var proof = file.resolveSibling(file.getFileName() + ".qa-reference");
        if (mode.equals("write")) {
            Files.createDirectories(file.getParent());
            var d = CausalRockEvolutionTest.fixture(10_000_000, 10_000_000, 4096);
            var manifest = CausalRockComponentCompiler.Manifest.from(d, Optional.of(WATER));
            var program = CausalRockComponentCompiler.finish(CausalRockComponentCompiler.prepare(manifest, d.output(), LAB), List.of()).requireComplete();
            Files.write(file, CausalRockManifestArchive.write(CausalRockManifestArchive.Inputs.from(manifest)), java.nio.file.StandardOpenOption.CREATE_NEW);
            try (var out = new java.io.DataOutputStream(Files.newOutputStream(proof, java.nio.file.StandardOpenOption.CREATE_NEW))) {
                out.writeUTF(REFERENCE_FORMAT); out.writeLong(ProcessHandle.current().pid());
                for (String value : reference(manifest, program)) out.writeUTF(value);
            }
            System.out.println("CAUSAL_MANIFEST_CROSS_JVM_WRITTEN pid=" + ProcessHandle.current().pid()
                    + " file=" + file + " bytes=" + Files.size(file) + " executable_exterior_saved=false");
        } else if (mode.equals("read")) {
            check(Files.size(file) <= CausalRockManifestArchive.MAX_BYTES && Files.size(proof) <= 65_536, "cross-process file byte admission");
            byte[] bytes;
            try (var in = Files.newInputStream(file)) { bytes = in.readNBytes(CausalRockManifestArchive.MAX_BYTES + 1); }
            var restored = CausalRockManifestArchive.read(bytes).recompileGeology();
            var support = new com.geolab.worldgen.metre.StagedMetrePatch.Bounds(-48, -48, 64, 64);
            var program = CausalRockComponentCompiler.finish(CausalRockComponentCompiler.prepare(restored, support, LAB), List.of()).requireComplete();
            long writer;
            try (var in = new DataInputStream(Files.newInputStream(proof))) {
                check(in.readUTF().equals(REFERENCE_FORMAT), "independent oracle format");
                writer = in.readLong();
                check(writer != ProcessHandle.current().pid(), "write JVM must have exited before this independent read JVM");
                for (String value : reference(restored, program)) check(value.equals(in.readUTF()), "cross-process actual scientific results differ");
                check(in.read() == -1, "reference trailing data refuses");
            }
            check(program.particles().ledger().detachedSolidM3() > 0 && !program.finalWater().orElseThrow().lakes().isEmpty(), "positive actual physical process after JVM restart");
            check(!program.publicationAuthorized(), "reference hashes do not authorize publication");
            System.out.println("CAUSAL_MANIFEST_CROSS_JVM_REBUILT_OK checks=" + checks + " writer_pid=" + writer
                    + " reader_pid=" + ProcessHandle.current().pid() + " columns=4096 actual_inputs=true actual_evolution=true"
                    + " actual_particles=true actual_final_water=true actual_rock_profiles=true actual_sediment_inventories=true actual_rock_cubes=true actual_rock_columns=true actual_joint_constraints=true explicit_live_exterior=true world_reopen=false");
        } else throw new IllegalArgumentException("Unsupported cross-JVM QA mode");
    }
    private static List<String> reference(CausalRockComponentCompiler.Manifest m, CausalRockComponentCompiler.Program p) throws Exception {
        var digest = java.security.MessageDigest.getInstance("SHA-256");
        var materials = java.security.MessageDigest.getInstance("SHA-256");
        var sediment = java.security.MessageDigest.getInstance("SHA-256");
        var cubes = java.security.MessageDigest.getInstance("SHA-256");
        var columns = java.security.MessageDigest.getInstance("SHA-256");
        var joint = java.security.MessageDigest.getInstance("SHA-256");
        for (int z = -48; z < 16; z++) for (int x = -48; x < 16; x++) {
            digest.update(p.sample(x + .5, z + .5).toString().getBytes(StandardCharsets.UTF_8));
            digest.update((byte) '\n');
            var profile = p.rockProfile(x + .5, z + .5, m.minimumSourcedY(), 4096, n -> { });
            materials.update(profile.toString().getBytes(StandardCharsets.UTF_8));
            materials.update((byte) '\n');
            for (var interval : profile.profile().intervals()) {
                double y = interval.lowY() + (interval.highY() - interval.lowY()) / 2;
                materials.update(p.rockAt(x + .5, y, z + .5).toString().getBytes(StandardCharsets.UTF_8));
                materials.update((byte) '\n');
            }
            sediment.update(sedimentReference(p, x, z).getBytes(StandardCharsets.UTF_8));
            sediment.update((byte) '\n');
            for (int y : cubeElevations(p, x, z)) {
                cubes.update(cubeReference(p, x, y, z).getBytes(StandardCharsets.UTF_8));
                cubes.update((byte) '\n');
            }
            columns.update(columnReference(p, x, z).getBytes(StandardCharsets.UTF_8));
            columns.update((byte) '\n');
            joint.update(jointReference(p, x, z).getBytes(StandardCharsets.UTF_8));
            joint.update((byte) '\n');
        }
        return List.of(m.geology().fingerprint(), p.recipe().fingerprint().hex(), p.parentFingerprint(), p.fingerprint(),
                p.finalGeometryFingerprint(), p.particles().fingerprint(), p.solids().toString(), p.historicalWater().toString(),
                p.finalWater().orElseThrow().fingerprint(), Long.toString(p.workConsumed()), HexFormat.of().formatHex(digest.digest()),
                p.rockQuery().fingerprint(), HexFormat.of().formatHex(materials.digest()),
                p.sedimentQuery().fingerprint(), HexFormat.of().formatHex(sediment.digest()), HexFormat.of().formatHex(cubes.digest()),
                HexFormat.of().formatHex(columns.digest()), HexFormat.of().formatHex(joint.digest()));
    }
    private static String jointReference(CausalRockComponentCompiler.Program p, int x, int z) {
        var prepared = p.jointColumn(x, z, new CausalJointColumnQuery.Limits(4000, 4000, 4_000_000));
        if (prepared.plan().isEmpty()) return prepared.reason() + "/" + prepared.workConsumed();
        var plan = prepared.requireComplete();
        var result = new StringBuilder(plan.fingerprint()).append('/').append(prepared.workConsumed())
                .append('/').append(plan.phaseAccounting()).append('/').append(plan.publicationAuthorized());
        int roof = (int) Math.floor(p.sample(x + .5, z + .5).terrain().bedrockYMetres());
        for (int y : new int[] {999, 1100, roof - 1, roof, roof + 1, roof + 2, 1800}) {
            var cell = plan.cell(y, 100000);
            result.append('/').append(y).append('/').append(cell.reason()).append('/').append(cell.workConsumed())
                    .append('/').append(cell.cell().map(CausalJointColumnQueryTest::reference).orElse("NO_JOINT_CELL"));
            var observed = plan.fluidAirRange(y, y + 16, 100000);
            result.append("/range/").append(observed.reason()).append('/').append(observed.workConsumed());
            observed.range().ifPresent(range -> result.append('/').append(range.executionRecipe()).append('/').append(range.planFingerprint())
                    .append('/').append(range.minY()).append('/').append(range.maxYExclusive()).append('/').append(range.materialResolution())
                    .append('/').append(range.firstCube()).append('/').append(range.publicationAuthorized()));
        }
        return result.toString();
    }
    private static int[] cubeElevations(CausalRockComponentCompiler.Program p, int x, int z) {
        return new int[] {999, 1100, (int) Math.floor(p.sample(x + .5, z + .5).terrain().bedrockYMetres())};
    }
    private static String cubeReference(CausalRockComponentCompiler.Program p, int x, int y, int z) {
        var result = p.rockCube(x, y, z, CUBES);
        return x + "/" + y + "/" + z + "/" + cubeFacts(result);
    }
    private static String columnReference(CausalRockComponentCompiler.Program p, int x, int z) {
        var prepared = p.rockColumn(x, z, CUBES); var column = prepared.requireComplete();
        var result = new StringBuilder(column.fingerprint()).append('/').append(prepared.workConsumed())
                .append('/').append(Double.toHexString(column.conservativeMinimumBedrockY()))
                .append('/').append(Double.toHexString(column.minimumSourcedY()));
        for (int y : cubeElevations(p, x, z)) result.append('/').append(y).append('/').append(cubeFacts(column.cube(y, CUBES.maximumWork())));
        return result.toString();
    }
    private static String cubeFacts(CausalRockEvolutionCompiler.RockCubeOutcome result) {
        String facts = result.cube().map(cube -> {
            var properties = cube.properties();
            return cube.finalGeometryFingerprint() + "/" + cube.queryFingerprint()
                    + "/" + properties.programFingerprint() + "/" + properties.historyFingerprint()
                    + "/" + properties.referenceMaterial() + "/" + properties.normalEnvelope()
                    + "/" + Double.toHexString(cube.rockBulkCubicMetres())
                    + "/" + Double.toHexString(cube.solidCubicMetres()) + "/" + Double.toHexString(cube.massKg())
                    + "/" + properties.continuousNormalIsConstant() + "/" + properties.occupancyProved()
                    + "/" + properties.publicationAuthorized() + "/" + cube.wholeHistoryMassClosureProved()
                    + "/" + cube.publicationAuthorized();
        }).orElse("NO_CUBE");
        return result.reason() + "/" + result.workConsumed() + "/" + facts;
    }
    private static String sedimentReference(CausalRockComponentCompiler.Program p, int x, int z) {
        var inventory = p.sedimentQuery().inventory(x, z, x + 1d, z + 1d,
                new com.geolab.worldgen.natural.SparseFinalSedimentQuery.Limits(4000, 4000, 4_000_000)).requireComplete();
        return inventory.programFingerprint() + "/" + inventory.finalGeometryFingerprint()
                + "/" + Double.toHexString(inventory.coveredAreaSquareMetres())
                + "/" + Double.toHexString(inventory.bulkCubicMetres())
                + "/" + Double.toHexString(inventory.geometricSolidCubicMetres())
                + "/" + Double.toHexString(inventory.sourcedSolidCubicMetres())
                + "/" + Double.toHexString(inventory.sourcedMassKg())
                + "/" + Double.toHexString(inventory.sourceMinusGeometrySolidCubicMetres()) + "/" + inventory.components();
    }

    private static CausalRockComponentCompiler.Program executeRoundtrip(CausalRockComponentCompiler.Manifest source,
            com.geolab.worldgen.metre.StagedMetrePatch.Bounds support) throws Exception {
        var input = CausalRockManifestArchive.Inputs.from(source);
        var encoded = CausalRockManifestArchive.write(input);
        var directory = Files.createTempDirectory(Path.of("build"), "causal-manifest-archive-");
        var file = directory.resolve("manifest.gcrm");
        Files.write(file, encoded, java.nio.file.StandardOpenOption.CREATE_NEW);
        check(Files.size(file) <= CausalRockManifestArchive.MAX_BYTES, "disk archive byte admission");
        byte[] loadedBytes;
        try (var stream = Files.newInputStream(file)) { loadedBytes = stream.readNBytes(CausalRockManifestArchive.MAX_BYTES + 1); }
        check(Arrays.equals(encoded, loadedBytes), "real closed/reopened file roundtrip");
        var restoredInputs = CausalRockManifestArchive.read(loadedBytes);
        check(Arrays.equals(loadedBytes, CausalRockManifestArchive.write(restoredInputs)), "complete exact canonical encoding");
        var restored = restoredInputs.recompileGeology();
        check(source.geology() != restored.geology() && source.geology().declaration().history() != restored.geology().declaration().history(), "independently recompiled real geology, no retained program shortcut");
        check(source.epoch().equals(restored.epoch()) && source.approvalEpoch() == restored.approvalEpoch()
                && source.minimumSourcedY() == restored.minimumSourcedY(), "epoch and source depth");
        check(source.forcing().equals(restored.forcing()), "all climate/packing/constitutive inputs");
        check(source.evolution().equals(restored.evolution()) && source.evolution().fingerprint().equals(restored.evolution().fingerprint()), "all ordered process epochs and solver tolerances");
        check(source.parentLimits().equals(restored.parentLimits()) && source.maximumSegments() == restored.maximumSegments()
                && source.particleLimits().equals(restored.particleLimits()) && source.finalWater().equals(restored.finalWater())
                && source.maximumCombinedWork() == restored.maximumCombinedWork(), "no loss of any limits or stage declaration");
        check(source.recipe(LAB.fingerprint()).fingerprint().equals(restored.recipe(LAB.fingerprint()).fingerprint()), "shared recipe reproduced from actual inputs and live exterior");
        var before = CausalRockComponentCompiler.prepare(source, support, LAB);
        var after = CausalRockComponentCompiler.prepare(restored, support, LAB);
        var a = CausalRockComponentCompiler.finish(before, List.of()).requireComplete();
        var b = CausalRockComponentCompiler.finish(after, List.of()).requireComplete();
        check(before.parent().fingerprint().equals(after.parent().fingerprint()) && a.fingerprint().equals(b.fingerprint()), "actual executed parent and immutable program parity");
        check(a.solids().equals(b.solids()) && a.historicalWater().equals(b.historicalWater())
                && a.particles().equals(b.particles()), "actual solid/mass/history-water ledgers and particles");
        check(a.particles().ledger().detachedSolidM3() > 0 && a.particles().ledger().detachedMassKg() > 0, "real positive sourced incision");
        check(a.workConsumed() == b.workConsumed(), "rebuild cannot reset execution budgets");
        if (source.finalWater().isPresent()) {
            var waterA = a.finalWater().orElseThrow(); var waterB = b.finalWater().orElseThrow();
            check(waterA.fingerprint().equals(waterB.fingerprint()) && waterA.ledger().equals(waterB.ledger()), "actual final-water solve and finite ledger");
            check(!waterB.lakes().isEmpty() && waterB.ledger().retainedFiniteVolumeInputCubicMetres() > 0, "positive actual finite water");
        } else check(b.finalWater().isEmpty(), "unavailable capability is not fabricated dry water");
        for (int z = -48; z < 16; z++) for (int x = -48; x < 16; x++) {
            check(a.sample(x + .5, z + .5).equals(b.sample(x + .5, z + .5)), "every observed metre terrain/water query");
            var profileA = a.rockProfile(x + .5, z + .5, source.minimumSourcedY(), 4096, n -> { });
            var profileB = b.rockProfile(x + .5, z + .5, source.minimumSourcedY(), 4096, n -> { });
            check(profileA.equals(profileB), "reopened actual evolved rock material/orientation profiles");
            check(sedimentReference(a, x, z).equals(sedimentReference(b, x, z)), "reopened raw spatial sediment volumes/mass/source identities");
            for (int y : cubeElevations(a, x, z))
                check(cubeReference(a, x, y, z).equals(cubeReference(b, x, y, z)), "reopened actual admitted/refused whole-cube materials, local mass and normal envelopes");
            check(columnReference(a, x, z).equals(columnReference(b, x, z)), "reopened actual compiled-footprint bounds and per-height results");
            check(jointReference(a, x, z).equals(jointReference(b, x, z)), "reopened actual phase/source/unknown/constraint/budget observations");
            for (var interval : profileA.profile().intervals()) {
                double y = interval.lowY() + (interval.highY() - interval.lowY()) / 2;
                check(a.rockAt(x + .5, y, z + .5).equals(b.rockAt(x + .5, y, z + .5)), "reopened full source material points");
            }
        }
        check(a.realize(-1, -1).equals(b.realize(-1, -1)), "all 256 requested columns");
        Arrays.fill(loadedBytes, (byte) 0);
        check(Arrays.equals(encoded, CausalRockManifestArchive.write(restoredInputs)), "no retained caller buffer");
        rejects(() -> restoredInputs.evolution().epochs().clear(), UnsupportedOperationException.class, "immutable epoch ownership");
        rejects(() -> restoredInputs.evolution().epochs().getFirst().processes().clear(), UnsupportedOperationException.class, "immutable process ownership");
        System.out.println("CAUSAL_MANIFEST_DISK_REBUILD file=" + file.toAbsolutePath() + " bytes=" + encoded.length
                + " columns=4096 final_water=" + source.finalWater().isPresent() + " epochs=" + source.evolution().epochs().size()
                + " explicit_live_exterior=true world_save=false");
        return b;
    }
    private static void malformed(CausalRockManifestArchive.Inputs input) throws Exception {
        var bytes = CausalRockManifestArchive.write(input);
        for (int n = 0; n < bytes.length; n++) {
            var prefix = Arrays.copyOf(bytes, n);
            rejects(() -> CausalRockManifestArchive.read(prefix), IllegalArgumentException.class, "every truncation refuses");
        }
        rejects(() -> CausalRockManifestArchive.read(new byte[CausalRockManifestArchive.MAX_BYTES + 1]), IllegalArgumentException.class, "oversized before owned copy");
        rejects(() -> CausalRockManifestArchive.read(Arrays.copyOf(bytes, bytes.length + 1)), IllegalArgumentException.class, "trailing data");
        corruptInt(bytes, 0, 0); corruptInt(bytes, 4, CausalRockManifestArchive.FORMAT + 1);
        corruptInt(bytes, 4, 1); // Old module-less QA format is not silently reinterpreted.
        corruptInt(bytes, 8, Integer.MAX_VALUE); corruptInt(bytes, 8, -1); corruptInt(bytes, 8, 0); corruptInt(bytes, 8, 14); corruptInt(bytes, 8, 15);
        corruptInt(bytes, 8, 16); corruptInt(bytes, 8, 17);
        int nestedLength = nestedLengthOffset(bytes);
        corruptInt(bytes, nestedLength, CausalDryDeclarationArchive.MAX_BYTES + 1);
        corruptInt(bytes, nestedLength, -1);
        corruptInt(bytes, position(bytes, "finite-rock-rain") - 8, 4097);
        corruptInt(bytes, position(bytes, "finite-rock-rain") - 8, 0);
        corruptInt(bytes, position(bytes, "STREAM_EROSION") - 8, Integer.MAX_VALUE);
        var booleanBad = bytes.clone(); booleanBad[bytes.length - 45] = 2;
        rejects(() -> CausalRockManifestArchive.read(booleanBad), IllegalArgumentException.class, "noncanonical activation");
        var unknown = bytes.clone(); unknown[position(bytes, CausalRockComponentCompiler.EXECUTOR)] = '?';
        rejects(() -> CausalRockManifestArchive.read(unknown), IllegalArgumentException.class, "unknown executor");
        for (String module : List.of(com.geolab.worldgen.geology.GeologicalMaterialQueryProgram.VERSION,
                CausalRockEvolutionCompiler.ROCK_QUERY_VERSION, com.geolab.worldgen.natural.SparseFinalSedimentQuery.VERSION,
                com.geolab.worldgen.geology.GeologicalCubeMaterialQuery.VERSION, CausalRockEvolutionCompiler.ROCK_COLUMN_VERSION,
                com.geolab.worldgen.natural.SparseFinalSedimentQuery.PACKING_VERSION, CausalJointColumnQuery.VERSION)) {
            var changed = bytes.clone(); changed[position(bytes, module)] = '?';
            rejects(() -> CausalRockManifestArchive.read(changed), IllegalArgumentException.class, "unknown material/sediment query executor refuses before recompile");
        }
        var nan = bytes.clone(); ByteBuffer.wrap(nan).putDouble(bytes.length - 16, Double.NaN);
        rejects(() -> CausalRockManifestArchive.read(nan), IllegalArgumentException.class, "nonfinite final-water head");
    }
    private static void mutationMatrix(CausalRockManifestArchive.Inputs input) {
        var source = CausalRockManifestArchive.write(input); int accepted = 0, refused = 0;
        for (int mask : new int[] {1, 128}) for (int offset = 0; offset < source.length; offset++) {
            var altered = source.clone(); altered[offset] ^= (byte) mask;
            CausalRockManifestArchive.Inputs loaded;
            try { loaded = CausalRockManifestArchive.read(altered); }
            catch (IllegalArgumentException expected) { refused++; checks++; continue; }
            check(Arrays.equals(altered, CausalRockManifestArchive.write(loaded)), "readable mutations preserve every input bit");
            accepted++;
        }
        check(accepted > 0 && refused > 0, "both mutation outcomes exercised");
        System.out.println("CAUSAL_MANIFEST_MUTATION_MATRIX accepted_inputs=" + accepted + " refused=" + refused + " automatic_approval=false");
    }
    private static void noAuthorityAndFailure(CausalRockManifestArchive.Inputs input,
            com.geolab.worldgen.metre.StagedMetrePatch.Bounds support) {
        var rebuilt = CausalRockManifestArchive.read(CausalRockManifestArchive.write(input)).recompileGeology();
        var unknown = new CausalWetCompiler.Exterior() {
            @Override public String fingerprint() { return "missing-live-exterior-producer"; }
            @Override public NaturalSparseParentPlan.BoundaryWitness witness(NaturalSparseParentPlan.BoundaryQuery q) {
                return NaturalSparseParentPlan.BoundaryWitness.unknown(q, "Not reconstructed by manifest bytes");
            }
        };
        check(!CausalRockComponentCompiler.finish(CausalRockComponentCompiler.prepare(rebuilt, support, unknown), List.of()).complete(), "saved manifest does not manufacture boundary closure");
        check(!rebuilt.recipe(unknown.fingerprint()).fingerprint().equals(rebuilt.recipe(LAB.fingerprint()).fingerprint()), "actual exterior still participates in recipe identity");
        var limited = changed(input, input.geology(), input.minimumSourcedY(), 1);
        var low = CausalRockManifestArchive.read(CausalRockManifestArchive.write(limited)).recompileGeology();
        var outcome = CausalRockComponentCompiler.finish(CausalRockComponentCompiler.prepare(low, support, LAB), List.of());
        check(!outcome.complete() && outcome.workConsumed() <= 1, "restored insufficient work never becomes approved");
        var invalidDepth = changed(input, input.geology(), 3000, input.maximumCombinedWork());
        var decoded = CausalRockManifestArchive.read(CausalRockManifestArchive.write(invalidDepth));
        rejects(decoded::recompileGeology, IllegalArgumentException.class, "structural decode cannot certify source depth");
        var d = input.geology(); var s = d.stripping();
        var unfunded = new CausalDryCompiler.Declaration(d.seed(), d.epoch(), d.history(), d.historicalSupport(), d.outputDomain(),
                new CausalDryCompiler.Stripping(s.id(), s.order(), s.rateMetresPerYear(), s.years(), s.receiverId(), 1), d.requiredCapabilities());
        var bad = CausalRockManifestArchive.read(CausalRockManifestArchive.write(changed(input, unfunded, input.minimumSourcedY(), input.maximumCombinedWork())));
        rejects(bad::recompileGeology, IllegalArgumentException.class, "nested geology is not approved by successful outer read");
    }
    private static void cancellation(CausalRockManifestArchive.Inputs input) {
        var bytes = CausalRockManifestArchive.write(input);
        cancellationSites(() -> CausalRockManifestArchive.read(bytes), "read cancellation");
        cancellationSites(() -> CausalRockManifestArchive.write(input), "write cancellation");
        cancellationSites(input::recompileGeology, "independent recompile cancellation");
        check(Arrays.equals(bytes, CausalRockManifestArchive.write(CausalRockManifestArchive.read(bytes))), "retry state not poisoned");
    }
    private static void cancellationSites(Supplier<?> work, String message) {
        var observed = new AtomicInteger();
        PlanningCancellation.run(() -> { observed.incrementAndGet(); return false; }, work);
        check(observed.get() >= 4, "actual scoped cancellation sites observed");
        for (int allowance : new int[] {0, observed.get() / 2, observed.get() - 2}) {
            var sites = new AtomicInteger();
            rejects(() -> PlanningCancellation.run(() -> sites.incrementAndGet() > allowance, work),
                    PlanningCancellation.Cancelled.class, message);
        }
    }
    private static void maximumEpochsAndBytes(CausalRockManifestArchive.Inputs input) {
        var epochs = new ArrayList<SparseLandscapeEvolution.Epoch>();
        for (int i = 0; i < 4096; i++) epochs.add(new SparseLandscapeEvolution.Epoch("epoch/" + i, 1, 1,
                Set.of(SparseLandscapeEvolution.Process.HILLSLOPE_DIFFUSION, SparseLandscapeEvolution.Process.STREAM_EROSION)));
        var max = withPlan(input, new SparseLandscapeEvolution.Plan(epochs, input.evolution().limits()));
        check(CausalRockManifestArchive.read(CausalRockManifestArchive.write(max)).evolution().equals(max.evolution()), "all admitted epochs restored, no truncation or reordered activation");
        var large = new ArrayList<SparseLandscapeEvolution.Epoch>();
        for (int i = 0; i < 4096; i++) large.add(new SparseLandscapeEvolution.Epoch("x".repeat(1000) + i, 1, 1,
                Set.of(SparseLandscapeEvolution.Process.STREAM_EROSION)));
        var tooLarge = withPlan(input, new SparseLandscapeEvolution.Plan(large, input.evolution().limits()));
        rejects(() -> CausalRockManifestArchive.write(tooLarge), IllegalArgumentException.class, "bounded output refuses cumulative payload before unbounded growth");
    }
    private static CausalRockManifestArchive.Inputs withPlan(CausalRockManifestArchive.Inputs i, SparseLandscapeEvolution.Plan plan) {
        return new CausalRockManifestArchive.Inputs(i.geology(), i.epoch(), i.approvalEpoch(), i.minimumSourcedY(), i.forcing(), plan,
                i.parentLimits(), i.maximumSegments(), i.particleLimits(), i.finalWater(), i.maximumCombinedWork());
    }
    private static CausalRockManifestArchive.Inputs changed(CausalRockManifestArchive.Inputs i, CausalDryCompiler.Declaration geology, double minimum, long work) {
        return new CausalRockManifestArchive.Inputs(geology, i.epoch(), i.approvalEpoch(), minimum, i.forcing(), i.evolution(),
                i.parentLimits(), i.maximumSegments(), i.particleLimits(), i.finalWater(), work);
    }
    private static int nestedLengthOffset(byte[] bytes) throws Exception {
        try (var in = new DataInputStream(new ByteArrayInputStream(bytes))) {
            in.skipNBytes(8);
            int versions = in.readInt();
            if (versions < 1 || versions > 64) throw new IllegalArgumentException("Invalid QA module table");
            for (int n = 0; n < versions; n++) in.skipNBytes(in.readInt());
            return bytes.length - in.available();
        }
    }
    private static int position(byte[] bytes, String text) {
        byte[] match = text.getBytes(StandardCharsets.UTF_8);
        outer: for (int i = 0; i <= bytes.length - match.length; i++) {
            for (int j = 0; j < match.length; j++) if (bytes[i + j] != match[j]) continue outer;
            return i;
        }
        throw new AssertionError("Missing generated fixture field " + text);
    }
    private static void corruptInt(byte[] bytes, int offset, int value) {
        var altered = bytes.clone(); ByteBuffer.wrap(altered).putInt(offset, value);
        rejects(() -> CausalRockManifestArchive.read(altered), IllegalArgumentException.class, "invalid header/count");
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
