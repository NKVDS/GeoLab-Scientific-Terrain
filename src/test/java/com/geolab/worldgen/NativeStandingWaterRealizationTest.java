package com.geolab.worldgen;

import com.geolab.worldgen.exhibit.ApprovedPlanProvider;
import com.geolab.worldgen.exhibit.ExhibitSelection;
import com.geolab.worldgen.exhibit.WorldRecipe;
import com.geolab.worldgen.height.ScientificPlanningLifecycle;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.height.TallWorldWorldMetadata;
import com.geolab.worldgen.metre.MetreValleyNetwork;
import com.geolab.worldgen.metre.NativeMetreColumnSource;
import com.geolab.worldgen.metre.StagedMetreHydrology;
import com.geolab.worldgen.metre.StagedMetrePatch;
import com.geolab.worldgen.v3.GenerationSeedScope;
import com.geolab.worldgen.v3.StaticBasinSolver;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.synth.NormalNoise;

/** Approved staged-pair -> revision-4 density -> real water BlockState write regression.
 * Synthetic basin inputs are NOT proof of production planning or world traversal. */
public final class NativeStandingWaterRealizationTest {
    private static int assertions;

    public static void main(String[] args) {
        var world = new WorldRecipe(1, 19L, "native-water-realization-test", "deps", "criteria",
                "fixture-only", "fixture-parents", -2048, 6144, 1, 1_000_000, 1000,
                List.of(new WorldRecipe.DomainSpec("synthetic-reader-fixture", 5)));
        var ids = world.accountingDomains().getFirst().planIds();
        var bindings = new ArrayList<NativeMetreColumnSource.Binding>();
        Map<String, List<ExhibitSelection.Candidate>> pools = new HashMap<>();
        Map<String, String> witnesses = new HashMap<>();
        for (int i = 0; i < ids.size(); i++) {
            var dry = patch(i * 32);
            var wet = i == 0 ? water(dry) : null;
            var binding = new NativeMetreColumnSource.Binding(ids.get(i), dry, wet);
            bindings.add(binding);
            var relations = wet == null ? Set.of(dry.geometryRelation())
                    : Set.of(dry.geometryRelation(), wet.geometryRelation());
            var outcome = new ExhibitSelection.Outcome(world.selectionRecipe().fingerprint(), i < 2,
                    "fixture", i < 2 ? "fixture-witness/" + binding.planId() : null, Map.of(), relations);
            pools.put(binding.planId(), List.of(new ExhibitSelection.Candidate(
                    "fixture-candidate/" + binding.planId(), binding.planId(), outcome, Set.of())));
            witnesses.put(binding.planId(), wet == null ? dry.witness().toString() : wet.witness().toString());
        }
        var contract = world.selectionContract(pools, Map.of(), 1);
        var provider = ApprovedPlanProvider.approve(world, contract, "fixture-only", witnesses);
        String approval = provider.consume(world, contract).plan().orElseThrow().approvalFingerprint();
        var bridge = ScientificGenerationBridge.bind(TallWorldWorldMetadata.from(TallWorldSpec.scientificBareRock()),
                ScientificPlanningLifecycle.approved(world.fingerprint(), approval), world, contract, provider, bindings);
        if (List.of(args).contains("--approval-only")) {
            var wet = bridge.column(4, 4);
            var staged = bindings.getFirst().hydrology().approvedReader(world, contract, provider, ids.getFirst()).column(4, 4);
            check(wet.waterFirstAirY().isPresent() && wet.waterFirstAirY().equals(staged.waterFirstAirY())
                            && wet.solidTopY() == staged.solidTopY(), "bridge exposes exact approved native water");
            check(bridge.column(36, 4).waterFirstAirY().isEmpty(), "bridge preserves approved dry occupancy");
            blocked("another world seed", () -> bridge.requireSeed(20L));
            provider.publishFailure(world, contract, new ExhibitSelection.Result(
                    ExhibitSelection.Status.INFEASIBLE_FOR_POOL, Map.of(), null, 0, "fixture revoked"), "fixture revocation");
            blocked("FAILED", () -> bridge.column(4, 4));
            System.out.println("NATIVE_STANDING_WATER_BRIDGE_OK assertions=" + assertions
                    + " scope=approved_fixture_bridge_not_density_or_block_writes");
            return;
        }
        // The full block-write probe runs inside a bootstrapped pinned FML
        // runtime; plain Java callers can still execute the approval-only gate.
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var parameters = new NormalNoise.NoiseParameters(-3, 1.0);
        var noise = new DensityFunction.NoiseHolder(Holder.direct(parameters),
                NormalNoise.create(RandomSource.create(19L), parameters));
        var density = GenerationSeedScope.withSeed(19L, () -> new HornPeakDensityFunction(
                "scientific_region", 384, 2800, 4800, 4, .65, Optional.of(noise), 4));
        bridge.bindDensity(density);
        var approved = bridge.column(4, 4);
        check(approved.waterFirstAirY().isPresent(), "wet approved column passes the bridge");
        var mapped = density.column(4, 4);
        check(mapped.surface() == approved.surfaceY() && mapped.waterBottom() == approved.solidTopY()
                        && mapped.waterLevel() == approved.waterFirstAirY().getAsInt(),
                "density adapter preserves exact approved substrate and integer head");
        check(density.scientific() == null && density.terrain() == null && mapped.passages().isEmpty()
                        && mapped.snow() == 0 && !mapped.shoreIce(), "no V3 fallback or invented ice/snow/fractures");
        check(density.compute(new DensityFunction.SinglePointContext(4, approved.solidTopY(), 4)) > 0
                        && density.compute(new DensityFunction.SinglePointContext(4, approved.solidTopY() + 1, 4)) < 0,
                "approved integral solid top is stone, water voxel is negative density");
        FakeLevel fake = new FakeLevel();
        fake.blocks.put(new BlockPos(4, approved.solidTopY(), 4), Blocks.STONE.defaultBlockState());
        AlpineSurfaceFeature.realizeNativeStandingWater(fake.level, 4, 4, approved);
        int count = approved.waterFirstAirY().getAsInt() - approved.solidTopY() - 1;
        check(fake.writes == count, "each and only approved water voxel is written");
        for (int y = approved.solidTopY(); y <= approved.waterFirstAirY().getAsInt(); y++)
            check(fake.at(4, y, 4).is(Blocks.WATER) == approved.waterAt(y), "exact real water occupancy at " + y);
        check(fake.at(4, approved.solidTopY(), 4).is(Blocks.STONE), "substrate is not replaced by water");
        AlpineSurfaceFeature.realizeNativeStandingWater(fake.level, 4, 4, approved);
        check(fake.writes == count, "water realization is idempotent");
        AlpineSurfaceFeature.realizeNativeStandingWater(fake.level, 36, 4, bridge.column(36, 4));
        check(fake.writes == count && !density.column(36, 4).hasWater(), "dry approved column is never flooded");
        var negative = new NativeMetreColumnSource.Column(-1000, -1000, OptionalInt.of(-996), "fixture", approval);
        fake.blocks.put(new BlockPos(-20, -1000, 1), Blocks.STONE.defaultBlockState());
        AlpineSurfaceFeature.realizeNativeStandingWater(fake.level, -20, 1, negative);
        check(fake.at(-20, -999, 1).is(Blocks.WATER) && fake.at(-20, -996, 1).isAir(), "negative-Y head is exact");
        var upper = new NativeMetreColumnSource.Column(6141, 6141, OptionalInt.of(6144), "fixture", approval);
        fake.blocks.put(new BlockPos(-21, 6141, 1), Blocks.STONE.defaultBlockState());
        AlpineSurfaceFeature.realizeNativeStandingWater(fake.level, -21, 1, upper);
        check(fake.at(-21, 6143, 1).is(Blocks.WATER), "first-air at the exclusive world ceiling is valid");
        FakeLevel conflict = new FakeLevel();
        conflict.blocks.put(new BlockPos(4, approved.solidTopY(), 4), Blocks.STONE.defaultBlockState());
        conflict.blocks.put(new BlockPos(4, approved.solidTopY() + 1, 4), Blocks.STONE.defaultBlockState());
        blocked("conflicts", () -> AlpineSurfaceFeature.realizeNativeStandingWater(conflict.level, 4, 4, approved));
        check(conflict.writes == 0, "conflicting solid rock fails before any water write");
        blocked("envelope", () -> AlpineSurfaceFeature.realizeNativeStandingWater(fake.level, 0, 0,
                new NativeMetreColumnSource.Column(6143, 6143, OptionalInt.of(6146), "fixture", approval)));
        provider.publishFailure(world, contract, new ExhibitSelection.Result(
                ExhibitSelection.Status.INFEASIBLE_FOR_POOL, Map.of(), null, 0, "fixture revoked"), "fixture revocation");
        blocked("FAILED", () -> bridge.column(4, 4));
        blocked("FAILED", () -> density.column(4, 4));
        blocked("FAILED", () -> density.compute(new DensityFunction.SinglePointContext(4, 3001, 4)));
        System.out.println("NATIVE_STANDING_WATER_REALIZATION_OK assertions=" + assertions
                + " scope=approved_fixture_density_and_block_writes_not_world_runtime");
    }

    private static final class FakeLevel {
        final Map<BlockPos, BlockState> blocks = new HashMap<>();
        int writes;
        final WorldGenLevel level = (WorldGenLevel) Proxy.newProxyInstance(WorldGenLevel.class.getClassLoader(),
                new Class<?>[] {WorldGenLevel.class}, (proxy, method, arguments) -> switch (method.getName()) {
                    case "getMinY" -> -2048;
                    case "getMaxY" -> 6143;
                    case "getBlockState" -> blocks.getOrDefault(((BlockPos) arguments[0]).immutable(), Blocks.AIR.defaultBlockState());
                    case "setBlock" -> {
                        check(((Integer) arguments[2]) == 2, "chunk-local water writes do not schedule neighbor flow");
                        blocks.put(((BlockPos) arguments[0]).immutable(), (BlockState) arguments[1]);
                        writes++;
                        yield true;
                    }
                    default -> throw new AssertionError("Unexpected world operation: " + method.getName());
                });
        BlockState at(int x, int y, int z) { return blocks.getOrDefault(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState()); }
    }

    private static StagedMetrePatch patch(int minX) {
        String host = "native-water-fixture/" + minX;
        var a = new MetreValleyNetwork.Node("head", new MetreValleyNetwork.Point(-50000, 0), 1500, 1_000_000, .6, .7, 0);
        var b = new MetreValleyNetwork.Node("out", new MetreValleyNetwork.Point(-49000, 0), 1100, 1_000_000, .6, .7, 0);
        var network = new MetreValleyNetwork(List.of(a, b), List.of(new MetreValleyNetwork.Reach("outside", "head", "out",
                List.of(a.position(), b.position()))), MetreValleyNetwork.Settings.prototype(), host);
        return StagedMetrePatch.sample(network, (wx, wz) -> {
            int x = (int) wx - minX, z = (int) wz;
            if (z == 4 && x == 7) return 3008.8;
            if (z == 4 && x == 8) return 3005;
            if (x >= 2 && x <= 6 && z >= 2 && z <= 6) return 3000 + ((x + 2 * z) % 4) * .2;
            return 3012;
        }, host, new StagedMetrePatch.Bounds(minX, 0, 9, 9), 81);
    }

    private static StagedMetreHydrology water(StagedMetrePatch dry) {
        int x = dry.bounds().minX();
        return StagedMetreHydrology.compile(dry, new StagedMetreHydrology.Parent("fixture-basin", "fixture-budget",
                dry.witness().patchFingerprint(), x + 4, 4,
                List.of(new StagedMetreHydrology.Outlet("fixture-outlet", x + 8, 4, dry.stagedHeight(x + 8, 4))),
                new StaticBasinSolver.WaterBudget(12, 0, 2990)), 81);
    }

    private static void blocked(String detail, Runnable action) {
        try { action.run(); throw new AssertionError("Expected rejection containing " + detail); }
        catch (IllegalArgumentException | IllegalStateException expected) {
            check(expected.getMessage().contains(detail), "expected rejection: " + expected);
        }
    }
    private static void check(boolean condition, String detail) {
        assertions++;
        if (!condition) throw new AssertionError(detail);
    }
}
