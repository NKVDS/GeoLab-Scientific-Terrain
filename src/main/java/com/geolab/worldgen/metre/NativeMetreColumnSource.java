package com.geolab.worldgen.metre;

import com.geolab.worldgen.exhibit.ApprovedPlanProvider;
import com.geolab.worldgen.exhibit.ApprovedPlan;
import com.geolab.worldgen.exhibit.ExhibitSelection;
import com.geolab.worldgen.exhibit.WorldRecipe;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.OptionalInt;
import com.geolab.worldgen.performance.ByteBudgetSingleFlightCache;
import com.geolab.worldgen.performance.MetreSupportIndex;

/**
 * Stage-only read adapter for a complete, explicitly selected finite plan set.
 * Actual patch supports locate columns; no coordinate hash, role assignment,
 * old terrain fallback, height/water adjustment, material or snow fabrication.
 * Frozen substrate, explicitly funded deposit intervals and optional standing water,
 * NOT proof of production parent planning, spatial 3:2, snow or player traversal.
 * Every lookup rechecks the live approval epoch. A byte-bounded chunk cache retains
 * only recently used immutable 256-column snapshots, not a whole-domain object map.
 * A returned value is a snapshot, not permission for later world writes.
 */
public final class NativeMetreColumnSource {
    /** Null hydrology means substrate only, not proof of an approved dry basin. */
    public record Binding(String planId, StagedMetrePatch dry, StagedMetreHydrology hydrology,
                          SpatialMetreMaterialLedger materials, List<MetreErosionInventory.Source> erosionSources) {
        public Binding {
            if (planId == null || planId.isBlank() || dry == null)
                throw new IllegalArgumentException("Missing named substrate binding");
            if (hydrology != null && (!dry.bounds().equals(hydrology.dry().bounds())
                    || !dry.witness().patchFingerprint().equals(hydrology.dry().witness().patchFingerprint())))
                throw new IllegalArgumentException("Hydrology must match the exact dry support and fingerprint");
            if (materials != null && !materials.binds(dry))
                throw new IllegalArgumentException("Material layers must match the exact dry support and fingerprint");
            if(hydrology!=null)hydrology.requireMaterials(materials);
            erosionSources = List.copyOf(erosionSources);
        }
        public Binding(String planId, StagedMetrePatch dry, StagedMetreHydrology hydrology) {
            this(planId, dry, hydrology, null, List.of());
        }
        public Binding(String planId, StagedMetrePatch dry) { this(planId, dry, null); }
        public Binding(String planId, StagedMetrePatch dry, StagedMetreHydrology hydrology, SpatialMetreMaterialLedger materials) {
            this(planId, dry, hydrology, materials, List.of());
        }
    }

    /** Water occupies solidTopY+1 through waterFirstAirY-1, when present. */
    public record Column(double surfaceY, int solidTopY, OptionalInt waterFirstAirY,
                         String planId, String approvalFingerprint, int substrateTopY,
                         List<SpatialMetreMaterialLedger.DepositLayer> deposits, int topWaterLevel,
                         List<com.geolab.worldgen.geology.GeologicalHistory.RockInterval> rocks,
                         com.geolab.worldgen.geology.CryosphereMaterial.Receipt seasonal) {
        public Column(double surfaceY,int solidTopY,OptionalInt waterFirstAirY,String planId,String approvalFingerprint,int substrateTopY,List<SpatialMetreMaterialLedger.DepositLayer> deposits,int topWaterLevel,List<com.geolab.worldgen.geology.GeologicalHistory.RockInterval> rocks){
            this(surfaceY,solidTopY,waterFirstAirY,planId,approvalFingerprint,substrateTopY,deposits,topWaterLevel,rocks,null);
        }
        public Column(double surfaceY,int solidTopY,OptionalInt waterFirstAirY,String planId,String approvalFingerprint,int substrateTopY,List<SpatialMetreMaterialLedger.DepositLayer> deposits,int topWaterLevel){
            this(surfaceY,solidTopY,waterFirstAirY,planId,approvalFingerprint,substrateTopY,deposits,topWaterLevel,List.of());
        }
        public Column(double surfaceY,int solidTopY,OptionalInt waterFirstAirY,String planId,String approvalFingerprint,int substrateTopY,List<SpatialMetreMaterialLedger.DepositLayer> deposits){
            this(surfaceY,solidTopY,waterFirstAirY,planId,approvalFingerprint,substrateTopY,deposits,0);
        }
        public Column {
            if (!Double.isFinite(surfaceY) || Math.floor(surfaceY) != solidTopY
                    || waterFirstAirY == null || planId == null || approvalFingerprint == null)
                throw new IllegalArgumentException("Invalid selected column snapshot");
            if (waterFirstAirY.isPresent() && (long) waterFirstAirY.getAsInt() <= (long) solidTopY + 1)
                throw new IllegalArgumentException("Standing water must fit above the frozen substrate");
            if(topWaterLevel<0||topWaterLevel>7||waterFirstAirY.isEmpty()&&topWaterLevel!=0)throw new IllegalArgumentException("Invalid vanilla water level");
            deposits = List.copyOf(deposits);
            rocks=List.copyOf(rocks);
            for(int i=0;i<rocks.size();i++)if(rocks.get(i).maxY()>substrateTopY
                    ||i>0&&(long)rocks.get(i-1).maxY()+1!=rocks.get(i).minY())
                throw new IllegalArgumentException("Geological intervals are not a contiguous frozen substrate");
            if(!rocks.isEmpty()&&rocks.get(rocks.size()-1).maxY()!=substrateTopY)throw new IllegalArgumentException("Geology lost the exposed substrate");
            long priorTop = substrateTopY;
            for (var deposit : deposits) {
                if ((long) deposit.minY() != priorTop + 1)
                    throw new IllegalArgumentException("Deposited intervals must join the frozen substrate without gaps or overlaps");
                priorTop = deposit.maxY();
            }
            int snow=seasonal==null?0:seasonal.snowLayers();
            if (priorTop+(snow==0?0:1) != solidTopY
                    ||snow>0&&(waterFirstAirY.isPresent()||Double.compare(surfaceY,priorTop+1+snow/8d)!=0))
                throw new IllegalArgumentException("Final mineral/snow top differs or intersects liquid standing water");
        }
        public Column(double surfaceY, int solidTopY, OptionalInt waterFirstAirY, String planId, String approvalFingerprint) {
            this(surfaceY, solidTopY, waterFirstAirY, planId, approvalFingerprint, solidTopY, List.of());
        }

        public int snowLayers(){return seasonal==null?0:seasonal.snowLayers();}

        /** Positive at every approved occupied block, negative at the first water/air block. */
        public double density(double blockY) { return solidTopY + 0.5 - blockY; }

        /** Exact integer occupancy, without rounding the solved head a second time. */
        public boolean waterAt(int blockY) {
            return waterFirstAirY.isPresent() && blockY > solidTopY
                    && blockY < waterFirstAirY.getAsInt();
        }
        public int waterLevelAt(int blockY) {
            if(!waterAt(blockY))throw new IllegalArgumentException("Not an approved water block");
            return blockY==waterFirstAirY.getAsInt()-1?topWaterLevel:0;
        }
        public com.geolab.worldgen.geology.GeologicalMaterial rockAt(int y) {
            if(rocks.isEmpty())throw new IllegalStateException("Legacy substrate has no geological declaration");
            int low=0,high=rocks.size()-1;
            while(low<=high){int mid=(low+high)>>>1;var r=rocks.get(mid);if(y<r.minY())high=mid-1;else if(y>r.maxY())low=mid+1;else return r.material();}
            throw new IllegalArgumentException("Outside frozen geological substrate");
        }
        /** Preserve legacy level-zero observation identities. V2 partial states
         * append their additional value rather than silently rehashing V1. */
        @Override public String toString() {
            String prefix="Column[surfaceY="+surfaceY+", solidTopY="+solidTopY+", waterFirstAirY="+waterFirstAirY+", planId="+planId+", approvalFingerprint="+approvalFingerprint+", substrateTopY="+substrateTopY+", deposits="+deposits;
            return prefix+(topWaterLevel==0?"":", topWaterLevel="+topWaterLevel)+(rocks.isEmpty()?"":", rocks="+rocks)+(seasonal==null?"":", seasonal="+seasonal)+"]";
        }
    }

    private record Bound(Binding binding) {}
    private final ApprovedPlanProvider provider;
    private final ApprovedPlan approved;
    private final List<Bound> bindings;
    /** Immutable lookup index; ordinals point back into the input binding order. */
    private final MetreSupportIndex supportIndex;
    private final String approvalFingerprint;
    private final ApprovedPlanProvider.ApprovalHandle approvalHandle;
    private final WorldRecipe world;
    private record ChunkKey(NativeMetreColumnSource source, String world, String selection,
                            String contract, long epoch, int x, int z) {}
    public static final long CHUNK_CACHE_BYTES = 8L * 1024 * 1024;
    private final ByteBudgetSingleFlightCache<ChunkKey, ChunkColumnSnapshot> chunks =
            new ByteBudgetSingleFlightCache<>(CHUNK_CACHE_BYTES, 256, false, ChunkColumnSnapshot::retainedBytes);

    private NativeMetreColumnSource(ApprovedPlanProvider provider, ApprovedPlan approved,
                                    List<Bound> bindings, String fingerprint, WorldRecipe world) {
        this.provider = provider;
        this.approved = approved;
        this.bindings = List.copyOf(bindings);
        this.supportIndex = new MetreSupportIndex(this.bindings.stream()
                .map(bound -> bound.binding().dry().bounds()).toList());
        this.approvalFingerprint = fingerprint;
        this.approvalHandle = provider.bindApproval(approved);
        this.world = world;
    }

    /** Validate ALL identities/supports/readers atomically before returning a source. */
    public static NativeMetreColumnSource bind(WorldRecipe world, ExhibitSelection.Contract contract,
                                              ApprovedPlanProvider provider, List<Binding> bindings) {
        if (world == null || contract == null || provider == null || bindings == null || bindings.isEmpty())
            throw new IllegalArgumentException("Missing finite selected-plan binding context");
        List<Binding> frozen = List.copyOf(bindings);
        var identities = new HashSet<String>();
        for (Binding binding : frozen)
            if (!identities.add(binding.planId())) throw new IllegalArgumentException("Duplicate selected plan binding");
        return provider.withApprovalRead(() -> {
            var read = provider.consume(world, contract);
            if (read.status() != ApprovedPlanProvider.ReadStatus.APPROVED)
                throw new IllegalStateException("Native metre source blocked: " + read.status() + " " + read.detail());
            var approved = read.plan().orElseThrow();
            if (!identities.equals(approved.selected().keySet()))
                throw new IllegalArgumentException("Selected plan identity set must be covered exactly");
            var recipe = world.selectionRecipe();
            if (recipe.modelMetresPerBlock() != 1)
                throw new IllegalArgumentException("Native metre source requires one model metre per block");
            for (int i = 0; i < frozen.size(); i++) {
                var dry = frozen.get(i).dry();
                if (dry.witness().minSurface() < recipe.minY() || dry.witness().maxSurface() >= recipe.maxYExclusive())
                    throw new IllegalArgumentException("Substrate support exceeds the approved recipe envelope");
                for (int j = 0; j < i; j++)
                    if (overlaps(dry.bounds(), frozen.get(j).dry().bounds()))
                        throw new IllegalArgumentException("Selected actual spatial supports overlap");
            }
            var readers = new ArrayList<Bound>();
            for (Binding binding : frozen) {
                var outcome = approved.candidateFor(binding.planId()).outcome();
                var record = approved.witnessRecords().get(binding.planId());
                if (record == null) throw new IllegalStateException("Approved witness is missing for selected binding");
                if (binding.hydrology() == null) {
                    if (!outcome.relations().contains(binding.dry().geometryRelation()))
                        throw new IllegalStateException("Approved candidate has another staging geometry");
                    if (!record.summary().equals(binding.dry().witness().toString()))
                        throw new IllegalStateException("Approved witness does not describe the sampled columns");
                } else {
                    if (!outcome.relations().contains(binding.dry().geometryRelation())
                            || !outcome.relations().contains(binding.hydrology().geometryRelation()))
                        throw new IllegalStateException("Approved candidate has another dry/water geometry");
                    if (!record.summary().equals(binding.hydrology().witness().toString()))
                        throw new IllegalStateException("Approved witness does not describe this final dry/water pair");
                }
                if (binding.materials() == null && !outcome.demand().isEmpty())
                    throw new IllegalArgumentException("Funded material demand has no frozen material binding");
                if (binding.materials() != null) {
                    var material = binding.materials();
                    if (!outcome.relations().contains(material.geometryRelation()) || !outcome.demand().equals(material.demand()))
                        throw new IllegalArgumentException("Material geometry or debit differs from the approved candidate");
                    var measured = binding.erosionSources().isEmpty() ? null : new MetreErosionInventory(binding.erosionSources());
                    for (var deposit : material.deposits()) {
                        if (deposit.maxSurfaceY() >= recipe.maxYExclusive()
                                || !outcome.relations().contains(deposit.geometryRelation()))
                            throw new IllegalArgumentException("Deposit geometry differs from the approved candidate or envelope");
                        if (measured == null || !measured.supplies().containsKey(deposit.source())
                                || !measured.supplies().get(deposit.source()).equals(contract.supplies().get(deposit.source())))
                            throw new IllegalArgumentException("Deposit has no independently measured erosion stock");
                    }
                    for (var origin : binding.erosionSources()) {
                        if (!outcome.relations().contains(origin.geometryRelation()))
                            throw new IllegalArgumentException("Measured erosion source geometry is absent from approval");
                    }
                    if(binding.hydrology()!=null)binding.hydrology().requireMaterials(material);
                    if(material.geology().isPresent()&&!outcome.relations().contains(material.geology().orElseThrow().geometryRelation()))
                        throw new IllegalArgumentException("Geological result absent from approval");

                }
                readers.add(new Bound(binding));
            }
            return new NativeMetreColumnSource(provider, approved, readers, approved.approvalFingerprint(), world);
        });
    }

    public String approvalFingerprint() { return approvalFingerprint; }
    public long approvalEpoch() { return approvalHandle.epoch(); }

    void requireApproval(String expected) {
        requireCurrentApproval();
        if (!approvalFingerprint.equals(expected))
            throw new IllegalStateException("Native metre source belongs to another approval");
    }

    /** Full integer coordinates; outside any real selected support is an error. */
    public Column column(int x, int z) {
        requireCurrentApproval();
        Column column = frozenColumn(x, z);
        requireCurrentApproval();
        if (column == null) throw new IllegalArgumentException("Outside selected actual support; no legacy fallback");
        return column;
    }

    private Column frozenColumn(int x, int z) {
        int ordinal = supportIndex.find(x, z);
        if (ordinal >= 0) {
            var binding = bindings.get(ordinal).binding();
            double surface = binding.dry().stagedHeight(x, z);
            int top = Math.toIntExact((long) Math.floor(surface));
            OptionalInt water;
            int waterLevel=0;
            if (binding.hydrology() != null) {
                var wet = binding.hydrology().stagedColumn(x, z);
                water = wet.waterFirstAirY();
                waterLevel=wet.topWaterLevel();
            } else {
                water = OptionalInt.empty();
            }
            var material = binding.materials();
            var deposits = material == null ? List.<SpatialMetreMaterialLedger.DepositLayer>of() : material.layersAt(x, z);
            double finalSurface = material == null ? surface : material.finalSurfaceY(binding.dry(), x, z);
            var rocks=material==null||material.geology().isEmpty()?List.<com.geolab.worldgen.geology.GeologicalHistory.RockInterval>of():
                    material.geology().orElseThrow().column(x,z,world.selectionRecipe().minY(),top);
            return new Column(finalSurface, (int) Math.floor(finalSurface), water, binding.planId(),
                    approvalFingerprint, top, deposits, waterLevel,rocks,material==null?null:material.seasonalAt(x,z).orElse(null));
        }
        return null;
    }

    private void requireCurrentApproval() {
        try { approvalHandle.requireCurrent(); }
        catch (IllegalStateException revoked) {
            invalidateDerivedCaches();
            throw revoked;
        }
    }

    public ChunkColumnSnapshot chunkSnapshot(int chunkX, int chunkZ) {
        long generation = chunks.generation();
        requireCurrentApproval();
        var key = new ChunkKey(this, approvalHandle.worldFingerprint(), approvalHandle.selectionFingerprint(),
                approvalHandle.contractFingerprint(), approvalHandle.epoch(), chunkX, chunkZ);
        var snapshot = chunks.get(key, generation, () -> {
            int minX = Math.toIntExact((long) chunkX * 16), minZ = Math.toIntExact((long) chunkZ * 16);
            var values = new Column[256];
            for (int dz = 0; dz < 16; dz++) for (int dx = 0; dx < 16; dx++)
                values[dz * 16 + dx] = frozenColumn(Math.addExact(minX, dx), Math.addExact(minZ, dz));
            requireCurrentApproval();
            return new ChunkColumnSnapshot(this, approvalHandle, world.fingerprint(), chunkX, chunkZ,
                    world.selectionRecipe().minY(), world.selectionRecipe().maxYExclusive(), values);
        });
        requireCurrentApproval();
        requireLiveSnapshot(snapshot);
        return snapshot;
    }

    /** No planning or future wait; revoked preparations retain their active work slots. */
    public void invalidateDerivedCaches() { chunks.invalidateAll(); }

    public void withWriteLease(Runnable writes) {
        try { approvalHandle.withWriteLease(writes); }
        catch (IllegalStateException failure) {
            requireCurrentApproval();
            throw failure;
        }
    }
    public void requireOwnSnapshot(ChunkColumnSnapshot snapshot) {
        requireCurrentApproval();
        if (snapshot == null || !snapshot.belongsTo(this))
            throw new IllegalStateException("Chunk snapshot belongs to another source/recipe/approval epoch");
        requireLiveSnapshot(snapshot);
    }
    private void requireLiveSnapshot(ChunkColumnSnapshot snapshot) {
        try { snapshot.requireLive(); }
        catch (IllegalStateException revoked) {
            invalidateDerivedCaches();
            throw revoked;
        }
    }
    public long cachedChunkBytes() { return chunks.retainedBytes(); }

    /** Conservative retained-weight estimate, not a JVM heap measurement. */
    public long retainedBytesEstimate() {
        long bytes = CHUNK_CACHE_BYTES;
        for (var bound : bindings) {
            var binding = bound.binding();
            long columns = (long) binding.dry().bounds().width() * binding.dry().bounds().depth();
            long perColumn = 128 + (binding.hydrology() == null ? 0 : 16)
                    + (binding.materials() == null ? 0 : 16L * binding.materials().deposits().size());
            bytes = Math.addExact(bytes, Math.addExact(1024L * 1024, Math.multiplyExact(columns, perColumn)));
        }
        return bytes;
    }

    private static boolean contains(StagedMetrePatch.Bounds b, int x, int z) {
        long dx = (long) x - b.minX(), dz = (long) z - b.minZ();
        return dx >= 0 && dz >= 0 && dx < b.width() && dz < b.depth();
    }
    private static boolean overlaps(StagedMetrePatch.Bounds a, StagedMetrePatch.Bounds b) {
        return a.minX() < (long) b.minX() + b.width() && b.minX() < (long) a.minX() + a.width()
                && a.minZ() < (long) b.minZ() + b.depth() && b.minZ() < (long) a.minZ() + a.depth();
    }
}
