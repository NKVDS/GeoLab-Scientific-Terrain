package com.geolab.worldgen.metre;

import com.geolab.worldgen.exhibit.ApprovedPlanProvider;
import com.geolab.worldgen.exhibit.ExhibitSelection;
import com.geolab.worldgen.exhibit.WorldRecipe;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.OptionalInt;

/**
 * Stage-only read adapter for a complete, explicitly selected finite plan set.
 * Actual patch supports locate columns; no coordinate hash, role assignment,
 * old terrain fallback, height/water adjustment, material or snow fabrication.
 * Frozen substrate, explicitly funded deposit intervals and optional standing water,
 * NOT proof of production parent planning, spatial 3:2, snow or player traversal.
 * Every lookup rechecks the existing approved reader; arrays already retain geometry,
 * so no duplicate whole-domain per-column object cache is maintained.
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
                         List<SpatialMetreMaterialLedger.DepositLayer> deposits) {
        public Column {
            if (!Double.isFinite(surfaceY) || Math.floor(surfaceY) != solidTopY
                    || waterFirstAirY == null || planId == null || approvalFingerprint == null)
                throw new IllegalArgumentException("Invalid selected column snapshot");
            if (waterFirstAirY.isPresent() && (long) waterFirstAirY.getAsInt() <= (long) solidTopY + 1)
                throw new IllegalArgumentException("Standing water must fit above the frozen substrate");
            deposits = List.copyOf(deposits);
            long priorTop = substrateTopY;
            for (var deposit : deposits) {
                if ((long) deposit.minY() != priorTop + 1)
                    throw new IllegalArgumentException("Deposited intervals must join the frozen substrate without gaps or overlaps");
                priorTop = deposit.maxY();
            }
            if (priorTop != solidTopY || (!deposits.isEmpty() && waterFirstAirY.isPresent()))
                throw new IllegalArgumentException("Final material top differs or intersects approved standing water");
        }
        public Column(double surfaceY, int solidTopY, OptionalInt waterFirstAirY, String planId, String approvalFingerprint) {
            this(surfaceY, solidTopY, waterFirstAirY, planId, approvalFingerprint, solidTopY, List.of());
        }

        /** Positive at every approved solid block, negative at the first water/air block. */
        public double density(double blockY) { return solidTopY + 0.5 - blockY; }

        /** Exact integer occupancy, without rounding the solved head a second time. */
        public boolean waterAt(int blockY) {
            return waterFirstAirY.isPresent() && blockY > solidTopY
                    && blockY < waterFirstAirY.getAsInt();
        }
    }

    private record Bound(Binding binding, StagedMetrePatch.Reader dryReader,
                         StagedMetreHydrology.Reader wetReader) {}
    private final ApprovedPlanProvider provider;
    private final List<Bound> bindings;
    private final String approvalFingerprint;

    private NativeMetreColumnSource(ApprovedPlanProvider provider, List<Bound> bindings, String fingerprint) {
        this.provider = provider;
        this.bindings = List.copyOf(bindings);
        this.approvalFingerprint = fingerprint;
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
        synchronized (provider) {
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
                    if (binding.hydrology() != null) {
                        var b = binding.dry().bounds();
                        for (int dz = 0; dz < b.depth(); dz++) for (int dx = 0; dx < b.width(); dx++) {
                            int x = b.minX() + dx, z = b.minZ() + dz;
                            if (!material.layersAt(x, z).isEmpty() && binding.hydrology().stagedColumn(x, z).waterFirstAirY().isPresent())
                                throw new IllegalArgumentException("Deposit intersects approved standing water");
                        }
                    }
                }
                // Combined water approval intentionally has a combined witness,
                // not StagedMetrePatch.Reader's dry-only witness summary.
                var dryReader = binding.hydrology() == null
                        ? binding.dry().approvedReader(world, contract, provider, binding.planId()) : null;
                var wetReader = binding.hydrology() == null ? null
                        : binding.hydrology().approvedReader(world, contract, provider, binding.planId());
                readers.add(new Bound(binding, dryReader, wetReader));
            }
            return new NativeMetreColumnSource(provider, readers, approved.approvalFingerprint());
        }
    }

    public String approvalFingerprint() { return approvalFingerprint; }

    /** Full integer coordinates; outside any real selected support is an error. */
    public Column column(int x, int z) {
        synchronized (provider) {
            for (Bound bound : bindings) {
                if (!contains(bound.binding().dry().bounds(), x, z)) continue;
                // Read through live approval before returning any frozen geometry.
                final double surface;
                final int top;
                final OptionalInt water;
                if (bound.wetReader() != null) {
                    var wet = bound.wetReader().column(x, z);
                    surface = bound.binding().hydrology().dry().stagedHeight(x, z);
                    top = wet.solidTopY();
                    water = wet.waterFirstAirY();
                } else {
                    surface = bound.dryReader().height(x, z);
                    top = Math.toIntExact((long) Math.floor(surface));
                    water = OptionalInt.empty();
                }
                var material = bound.binding().materials();
                var deposits = material == null ? List.<SpatialMetreMaterialLedger.DepositLayer>of() : material.layersAt(x, z);
                double finalSurface = material == null ? surface : material.finalSurfaceY(bound.binding().dry(), x, z);
                return new Column(finalSurface, (int) Math.floor(finalSurface), water, bound.binding().planId(),
                        approvalFingerprint, top, deposits);
            }
            throw new IllegalArgumentException("Outside selected actual support; no legacy fallback");
        }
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
