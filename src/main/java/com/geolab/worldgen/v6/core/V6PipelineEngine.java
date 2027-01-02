package com.geolab.worldgen.v6.core;

import com.geolab.worldgen.performance.ByteBudgetSingleFlightCache;
import com.geolab.worldgen.v6.mainbatch.FrozenSituationDomain;
import com.geolab.worldgen.v6.mainbatch.V6MainChecker;
import com.geolab.worldgen.v6.mainbatch.V6FluvialGate;
import com.geolab.worldgen.v6.modules.alpine.GlaciatedAlpineModule;
import com.geolab.worldgen.v6.prebatch.FrozenPreBatchTile;
import com.geolab.worldgen.v6.prebatch.V6PreChecker;
import com.geolab.worldgen.v6.spi.FoundationFieldBus;
import com.geolab.worldgen.v6.spi.V6ColumnProfile;
import com.geolab.worldgen.v6.spi.V6ModuleRegistry;
import java.util.Objects;

/**
 * Thread-safe, out-of-order deterministic V6 Dual-Batch (PG -> PC -> MG -> MC) pipeline coordinator.
 *
 * <p>Manages bounded single-flight caches for {@code 2048m} {@link FrozenPreBatchTile}s and
 * {@code 512m} {@link FrozenSituationDomain}s. Crucially resolves Tier-1 Pre-Batch tiles
 * <em>before</em> entering Tier-2 Main-Batch cache loaders so {@link ByteBudgetSingleFlightCache}
 * never encounters nested ThreadLocal loader recursion.</p>
 */
public final class V6PipelineEngine {
    public static final long PRE_CACHE_BUDGET_BYTES = 16L * 1024L * 1024L;  // 16 MiB (~256 tiles)
    public static final long MAIN_CACHE_BUDGET_BYTES = 48L * 1024L * 1024L; // Includes bounded module-owned caches.

    public record TileCoord(int x, int z) {}
    public record DomainCoord(int x, int z) {}

    static {
        ensureBuiltInModulesRegistered(V6ModuleRegistry.global());
    }

    public static void ensureBuiltInModulesRegistered(V6ModuleRegistry registry) {
        if (registry.find(GlaciatedAlpineModule.ID).isEmpty()) {
            registry.register(new GlaciatedAlpineModule());
        }
    }

    private final V6WorldIdentity identity;
    private final V6ModuleRegistry registry;
    private final ByteBudgetSingleFlightCache<TileCoord, FrozenPreBatchTile> preBatchCache;
    private final ByteBudgetSingleFlightCache<DomainCoord, FrozenSituationDomain> mainDomainCache;

    public V6PipelineEngine(V6WorldIdentity identity, V6ModuleRegistry registry) {
        this.identity = Objects.requireNonNull(identity, "identity");
        this.registry = Objects.requireNonNull(registry, "registry");
        ensureBuiltInModulesRegistered(registry);
        this.preBatchCache = new ByteBudgetSingleFlightCache<>(
                PRE_CACHE_BUDGET_BYTES, 64, false, FrozenPreBatchTile::estimatedBytes);
        this.mainDomainCache = new ByteBudgetSingleFlightCache<>(
                MAIN_CACHE_BUDGET_BYTES, 64, false, FrozenSituationDomain::estimatedBytes);
    }

    public V6WorldIdentity identity() { return identity; }
    public V6ModuleRegistry registry() { return registry; }

    public ByteBudgetSingleFlightCache.Metrics preBatchCacheMetrics() {
        return preBatchCache.metrics();
    }

    public ByteBudgetSingleFlightCache.Metrics mainDomainCacheMetrics() {
        return mainDomainCache.metrics();
    }

    public FrozenPreBatchTile preBatchTileAt(int tileX, int tileZ) {
        TileCoord key = new TileCoord(tileX, tileZ);
        return preBatchCache.get(key, () -> V6PreChecker.generateAndVerifyTile(identity, registry, tileX, tileZ));
    }

    public FrozenPreBatchTile preBatchTileForBlock(int worldX, int worldZ) {
        return preBatchTileAt(
                FrozenPreBatchTile.tileCoordForBlock(worldX),
                FrozenPreBatchTile.tileCoordForBlock(worldZ)
        );
    }

    public FrozenSituationDomain situationDomainAt(int domainX, int domainZ) {
        int centerBlockX = domainX * FrozenSituationDomain.CORE_SIZE_M + FrozenSituationDomain.CORE_SIZE_M / 2;
        int centerBlockZ = domainZ * FrozenSituationDomain.CORE_SIZE_M + FrozenSituationDomain.CORE_SIZE_M / 2;
        // Resolve Tier-1 Pre-Batch tile OUTSIDE mainDomainCache.get() to respect non-recursive single-flight lock
        FrozenPreBatchTile preTile = preBatchTileForBlock(centerBlockX, centerBlockZ);
        DomainCoord key = new DomainCoord(domainX, domainZ);
        return mainDomainCache.get(key,
                () -> V6MainChecker.generateAndVerifyDomain(identity, registry, preTile, domainX, domainZ));
    }

    public FrozenSituationDomain situationDomainForBlock(int worldX, int worldZ) {
        return situationDomainAt(
                FrozenSituationDomain.domainCoordForBlock(worldX),
                FrozenSituationDomain.domainCoordForBlock(worldZ)
        );
    }

    public FoundationFieldBus fieldBusForBlock(int worldX, int worldZ) {
        return preBatchTileForBlock(worldX, worldZ).fieldBus();
    }

    public V6ColumnProfile projectColumn(int worldX, int worldZ) {
        FrozenSituationDomain domain = situationDomainForBlock(worldX, worldZ);
        V6ColumnProfile col = domain.synthesizeColumnAt(worldX, worldZ);
        var expectedProvenance = domain.synthesizer().expectedUpstreamProvenance(
                domain.fieldBus(), worldX, worldZ);
        var report = V6MainChecker.auditSingleColumn(col, expectedProvenance, domain.module());
        if (!report.passed()) {
            throw new IllegalStateException("V6 MainChecker vetoed column (" + worldX + "," + worldZ + "): "
                    + report.violations());
        }
        return col;
    }

    /**
     * Projects and MainChecker-verifies all 256 1m columns of a 16x16 Minecraft chunk.
     * Note: a 16m chunk is aligned with 512m domain boundaries (512 / 16 = 32 chunks), so every
     * chunk falls cleanly inside a single {@link FrozenSituationDomain}.
     */
    public V6ColumnProfile[] projectChunkColumns(int chunkX, int chunkZ) {
        int minBlockX = chunkX << 4;
        int minBlockZ = chunkZ << 4;
        FrozenSituationDomain domain = situationDomainForBlock(minBlockX, minBlockZ);
        V6ColumnProfile[] cols = new V6ColumnProfile[256];
        for (int lz = 0; lz < 16; lz++) {
            int wz = minBlockZ + lz;
            int row = lz << 4;
            for (int lx = 0; lx < 16; lx++) {
                cols[row + lx] = domain.synthesizeColumnAt(minBlockX + lx, wz);
            }
        }
        V6MainChecker.requireValidChunkColumns(cols, domain.module(), (worldX, worldZ) ->
                domain.synthesizer().expectedUpstreamProvenance(domain.fieldBus(), worldX, worldZ));
        if (identity.usesCatchmentJudgment()) V6FluvialGate.chunk(domain,cols);
        return cols;
    }

    public void invalidateCaches() {
        mainDomainCache.invalidateAll();
        preBatchCache.invalidateAll();
    }
}
