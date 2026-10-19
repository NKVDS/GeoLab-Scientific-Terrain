package com.geolab.qa.materials;

import static com.geolab.worldgen.geology.GeologicalHistory.*;
import static com.geolab.worldgen.geology.GeologicalMaterial.*;

import com.geolab.GeoLab;
import com.geolab.worldgen.DedicatedRockBlockStates;
import com.geolab.worldgen.NativeRockBlockStates;
import com.geolab.worldgen.causal.CausalDryCompiler;
import com.geolab.worldgen.causal.CausalDryNativeSection;
import com.geolab.worldgen.geology.GeologicalFrame;
import com.geolab.worldgen.geology.GeologicalHistory;
import com.geolab.worldgen.geology.GeologicalMaterial;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.io.*;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainerFactory;

/** Accepted causal history -> native palettes, compared with independent point/roof queries. */
final class CausalDryNativeSectionProbe {
    private static int checks;

    static void verify(PalettedContainerFactory factory) throws Exception {
        checks = 0;
        var declaration = fixture();
        var program = CausalDryCompiler.compile(declaration);
        int mixed = 0, air = 0, solid = 0, granite = 0, uniformSolid = 0;
        for (int[] chunk : new int[][]{{-1, 0}, {0, -1}, {6, 0}}) {
            var source = program.realize(chunk[0], chunk[1]);
            check(source.programFingerprint().equals(program.fingerprint()), "Accepted program identity lost");
            rejects(IllegalStateException.class, () -> source.occupancy().withWriteLease(() -> { }),
                    "Detached artifact must retain refusal of live-world writes");
            for (int sectionY : new int[]{-128, 49, 50, 98, 99, 100, 101, 383}) {
                var plan = CausalDryNativeSection.compile(source, sectionY);
                check(plan.programFingerprint().equals(program.fingerprint()), "Section source binding lost");
                check(plan.chunkX() == chunk[0] && plan.chunkZ() == chunk[1] && plan.sectionY() == sectionY,
                        "Absolute native section identity lost");
                rejects(UnsupportedOperationException.class, () -> plan.columns().clear(), "Immutable column ownership");
                rejects(UnsupportedOperationException.class, () -> plan.columns().getFirst().clear(), "Immutable interval ownership");
                int occupied = 0;
                for (var palette : CausalDryNativeSection.Palette.values()) {
                    var result = CausalDryNativeSection.realize(plan, palette, factory);
                    var firstState = result.section().getBlockState(0, 0, 0);
                    boolean uniform = true;
                    occupied = 0;
                    for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                        int worldX = chunk[0] * 16 + x, worldZ = chunk[1] * 16 + z;
                        double roof = 1600 + 240 * Math.sin(2 * Math.PI * (worldX + .5) / 1024)
                                + 80 * Math.sin(2 * Math.PI * ((worldX + .5) * Math.cos(Math.PI / 2)
                                + (worldZ + .5) * Math.sin(Math.PI / 2)) / 2048);
                        int span = 0;
                        for (int y = 0; y < 16; y++) {
                            int worldY = sectionY * 16 + y;
                            while (plan.columns().get(z * 16 + x).get(span).maxYExclusive() <= worldY) span++;
                            var interval = plan.columns().get(z * 16 + x).get(span);
                            var expected = Blocks.AIR.defaultBlockState();
                            if (worldY + .5 < roof) {
                                occupied++;
                                var material = declaration.history().sample(worldX + .5, worldY + .5, worldZ + .5);
                                expected = palette == CausalDryNativeSection.Palette.DEDICATED_ROCKS
                                        ? DedicatedRockBlockStates.state(material) : NativeRockBlockStates.state(material);
                                check(material.equals(interval.material()), "Full origin/properties/orientation lost during clipping");
                                var original = source.rocks().get(z * 16 + x).get(interval.sourceIndex());
                                check(original.minY() <= worldY && original.maxY() >= worldY
                                        && original.material().equals(material), "Incorrect source interval index");
                                if (material.lithology() == Lithology.GRANITIC_INTRUSIVE) granite++;
                            } else check(interval.material() == null && interval.sourceIndex() == -1,
                                    "Proven air must not carry invented geological provenance");
                            check(result.section().getBlockState(x, y, z) == expected, "Native state differs from dense causal oracle");
                            uniform &= expected == firstState;
                        }
                    }
                    counts(result.section(), occupied);
                    binaryRoundtrip(result.section(), factory, occupied);
                    result.section().acquire();
                    result.section().release();
                    if (uniform) {
                        check(result.section().getStates().bitsPerEntry() == 0, "Uniform visual storage must be singleton");
                        if (occupied == 4096) uniformSolid++;
                    }
                    var repeat = CausalDryNativeSection.realize(plan, palette, factory);
                    var before = repeat.section().getBlockState(0, 0, 0);
                    result.section().setBlockState(0, 0, 0, before.isEmpty()
                            ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState());
                    check(repeat.section().getBlockState(0, 0, 0) == before, "Native ownership leaked");
                }
                if (occupied == 0) air++; else if (occupied == 4096) solid++; else mixed++;
            }
            rejects(IllegalArgumentException.class, () -> CausalDryNativeSection.compile(source, -129), "Below envelope");
            rejects(IllegalArgumentException.class, () -> CausalDryNativeSection.compile(source, 384), "Above envelope");
            rejects(IllegalArgumentException.class, () -> CausalDryNativeSection.compile(source, Integer.MAX_VALUE), "Overflow envelope");
            var plan = CausalDryNativeSection.compile(source, 99);
            for (int allowance : new int[]{1, 32, 256, 258, 260}) {
                var checkpoints = new AtomicInteger();
                rejects(PlanningCancellation.Cancelled.class, () -> PlanningCancellation.run(
                        () -> checkpoints.incrementAndGet() > allowance,
                        () -> CausalDryNativeSection.realize(plan, CausalDryNativeSection.Palette.DEDICATED_ROCKS, factory)),
                        "Cancelled native storage must never escape");
                check(!PlanningCancellation.capture().getAsBoolean(), "Cancellation scope leaked");
            }
            if (chunk[0] != 6) {
                var partialWrites = new AtomicInteger();
                rejects(PlanningCancellation.Cancelled.class, () -> PlanningCancellation.run(
                        () -> partialWrites.incrementAndGet() > 500,
                        () -> CausalDryNativeSection.realize(plan, CausalDryNativeSection.Palette.DEDICATED_ROCKS, factory)),
                        "Cancellation during mixed native writes");
            }
            var checkpoints = new AtomicInteger();
            rejects(PlanningCancellation.Cancelled.class, () -> PlanningCancellation.run(
                    () -> checkpoints.incrementAndGet() > 32, () -> CausalDryNativeSection.compile(source, 99)),
                    "Plan compilation cancellation");
            check(CausalDryNativeSection.realize(plan, CausalDryNativeSection.Palette.DEDICATED_ROCKS, factory)
                    .plan() == plan, "Retry after cancellation retains plan");
        }
        check(mixed > 0 && air > 0 && solid > 0 && granite > 0 && uniformSolid > 0,
                "Missing mixed/air/solid/intrusive/uniform positive evidence");
        GeoLab.LOGGER.info("CAUSAL_DRY_NATIVE_SECTION_OK checks={} sections=24 palettes=2 mixed={} air={} solid={} uniform_solid_realizations={} dense_history=true binary_nbt=true cancellation=true production=false light=false full=false save_reopen=false client_rendered=false",
                checks, mixed, air, solid, uniformSolid);
    }

    private static void counts(LevelChunkSection section, int occupied) {
        check(section.hasOnlyAir() == (occupied == 0) && !section.hasFluid() && !section.isRandomlyTicking(), "Dry occupancy counters");
        section.recalcBlockCounts();
        check(section.hasOnlyAir() == (occupied == 0) && !section.hasFluid() && !section.isRandomlyTicking(), "Recount parity");
    }

    private static void binaryRoundtrip(LevelChunkSection section, PalettedContainerFactory factory, int occupied) throws Exception {
        var codec = factory.blockStatesContainerCodec();
        CompoundTag tag = (CompoundTag) codec.encodeStart(NbtOps.INSTANCE, section.getStates()).getOrThrow();
        var bytes = new ByteArrayOutputStream();
        NbtIo.write(tag, new DataOutputStream(bytes));
        var read = NbtIo.read(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())));
        var restored = new LevelChunkSection(codec.parse(NbtOps.INSTANCE, read).getOrThrow(), section.getBiomes());
        counts(restored, occupied);
        for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++)
            check(restored.getBlockState(x, y, z) == section.getBlockState(x, y, z), "Binary native palette roundtrip");
    }

    static CausalDryCompiler.Declaration fixture() {
        var support = new CausalDryCompiler.Domain(-1088, 1088, -576, 576);
        var layers = List.of(layer("lower", -6000, 800, Lithology.SANDSTONE, 0, support.areaSquareMetres()),
                layer("roof", 800, 2000, Lithology.MUDSTONE, 2, support.areaSquareMetres()));
        var box = new Box(-6, 6, -3000, 1600, -512, 512);
        var rock = new GeologicalMaterial("dike", Lithology.GRANITIC_INTRUSIVE, "dike/emplaced-and-cooled",
                new Properties(2650, 0, 1e-10, .85, .18, "qa-granite"), new Structure(1, 0, 0, false, .0001, "qa"), "cooled");
        var dike = new Intrusion("dike", box, new MagmaSupply("magma", box.volume() * 2700, 2400, .71),
                new Accommodation(-6, 6, box.volume() / 2, box.volume() / 2, "prescribed-opening"),
                new Cooling(950, 150, 1e-6, 3.15576e13, 450, "finite-slab"), 10, 11, rock);
        var history = new GeologicalHistory(new Parent("native-qa", Set.of(Background.SEDIMENTARY, Background.INTRUSIVE), false, 32, 0),
                layers, List.of(dike), 2000, new GeologicalFrame(List.of(new GeologicalFrame.Fold("x", 40, 240, 1024, 0),
                new GeologicalFrame.Fold("z", 42, 80, 2048, Math.PI / 2))), List.of(), List.of());
        return new CausalDryCompiler.Declaration(73, "post-stripping", history, support,
                new CausalDryCompiler.Domain(-1024, 1024, -512, 512),
                new CausalDryCompiler.Stripping("strip", 50, .1, 4000, "finite-external", 1e15),
                Set.of(CausalDryCompiler.Capability.ROCK, CausalDryCompiler.Capability.TERRAIN));
    }

    private static Layer layer(String id, double base, double top, Lithology type, int order, double area) {
        double porosity = .04, solids = (top - base) * area * (1 - porosity), cement = solids * .01, source = solids - cement;
        var sedimentation = new Sedimentation(id + "/supply", id + "/cement", source, cement, .38, porosity,
                source / (1 - .38), solids / (1 - porosity), 2650, "qa-basin", order, order + 1);
        var material = new GeologicalMaterial(id, type, id + "/deposition-and-lithification",
                new Properties(2650, porosity, 1e-10, .7, .2, "qa-country"), new Structure(0, 1, 0, false, .0002, "qa"), "unmodified");
        return new Layer(id, base, top, material, sedimentation, area);
    }

    private static void rejects(Class<? extends Throwable> type, Runnable work, String message) {
        checks++;
        try { work.run(); } catch (Throwable failure) {
            if (type.isInstance(failure)) return;
            throw new AssertionError(message, failure);
        }
        throw new AssertionError(message + ": unexpectedly admitted");
    }
    private static void check(boolean value, String message) {
        checks++;
        if (!value) throw new AssertionError(message);
    }
}
