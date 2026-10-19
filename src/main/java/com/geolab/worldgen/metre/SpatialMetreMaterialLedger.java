package com.geolab.worldgen.metre;

import com.geolab.worldgen.v3.MaterialLedger;
import com.geolab.worldgen.exhibit.ExhibitSelection;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.BitSet;
import java.util.Map;
import java.util.TreeMap;

/**
 * Bounded, planning-only material evidence for one frozen metre patch.
 *
 * <p>This is deliberately not a block-realization certificate.  It records
 * an explicit, independently named material observation for every sampled
 * column in the patch.  The dry patch fingerprint and support are part of the
 * ledger identity, so a ledger cannot be moved to another candidate or used
 * after the sampled surface changes.</p>
 */
public final class SpatialMetreMaterialLedger {
    public static final String VERSION = "spatial-metre-material-witness-v3";
    private static final boolean BINDING_FINGERPRINT = Boolean.parseBoolean(
            System.getProperty("geolab.planningMaterialBindingFingerprint", "false"));
    public static boolean bindingFingerprintEnabled() { return BINDING_FINGERPRINT; }

    /** One material class observed in a bounded patch. */
    public record Entry(String materialId, String evidenceId, long columns, long solidVolume) {
        public Entry {
            text(materialId, "material identity");
            text(evidenceId, "material evidence identity");
            if (columns < 1 || solidVolume < 1)
                throw new IllegalArgumentException("Material witness entries must have positive columns and volume");
        }
    }

    /** Sampled final top of a deposit in native metre coordinates, above its frozen dry base. */
    @FunctionalInterface public interface DepositTop { double surfaceY(int x, int z); }

    /** Explicit stable vanilla block proxies; no falling-block or random lithology substitution. */
    public enum DepositMaterial {
        CLAY("minecraft:clay"), COBBLESTONE("minecraft:cobblestone"),
        ANDESITE("minecraft:andesite"), COARSE_DIRT("minecraft:coarse_dirt"), SAND("minecraft:sand"),GRAVEL("minecraft:gravel"),
        STONE("minecraft:stone"),GRANITE("minecraft:granite"),DIORITE("minecraft:diorite"),BASALT("minecraft:basalt"),
        TUFF("minecraft:tuff"),SANDSTONE("minecraft:sandstone"),CALCITE("minecraft:calcite"),DEEPSLATE("minecraft:deepslate"),OBSIDIAN("minecraft:obsidian");
        private final String blockId;
        DepositMaterial(String blockId) { this.blockId = blockId; }
        public String blockId() { return blockId; }
    }

    /** Frozen inclusive deposited block interval, including source and geometry provenance. */
    public record DepositLayer(int minY, int maxY, DepositMaterial material,
                               ExhibitSelection.Resource source, String depositId, String geometryRelation,
                               com.geolab.worldgen.geology.SedimentMaterial sediment) {
        public DepositLayer(int minY,int maxY,DepositMaterial material,ExhibitSelection.Resource source,String depositId,String geometryRelation){this(minY,maxY,material,source,depositId,geometryRelation,null);}
        public DepositLayer {
            if (minY > maxY || material == null || source == null
                    || source.unit() != ExhibitSelection.Unit.SOLID_ROCK_VOLUME)
                throw new IllegalArgumentException("Invalid frozen deposit interval");
            text(depositId, "deposit identity"); text(geometryRelation, "deposit geometry relation");
            if(sediment!=null&&sediment.proxy()!=material)throw new IllegalArgumentException("Deposit proxy contradicts physical evidence");
        }
        @Override public String toString(){String old="DepositLayer[minY="+minY+", maxY="+maxY+", material="+material+", source="+source+", depositId="+depositId+", geometryRelation="+geometryRelation;return old+(sediment==null?"]":", sediment="+sediment.fingerprint()+"]");}
    }

    /** A measured deposit, never a requested amount or a newly invented source credit. */
    public static final class DepositDebit {
        private final String id, dryFingerprint, geometryRelation;
        private final StagedMetrePatch.Bounds support;
        private final StagedMetrePatch substrate;
        private final ExhibitSelection.Resource source;
        private final long bulkCubicMetres, solidCubicMetres;
        private final double voidFraction, maxSurfaceY;
        private final DepositMaterial material;
        private final double[] surfaces;
        private final int[] baseTops;
        private final BitSet occupied;
        private final Map<Integer,com.geolab.worldgen.geology.SedimentMaterial> sediment;

        private DepositDebit(String id, StagedMetrePatch dry, ExhibitSelection.Resource source,
                             long bulk, double porosity, double maxSurfaceY, DepositMaterial material,
                             double[] surfaces, int[] baseTops, BitSet occupied, String geometryFingerprint) {
            this.id = id; this.support = dry.bounds(); this.dryFingerprint = dry.witness().patchFingerprint();
            this.substrate = dry;
            this.source = source; this.bulkCubicMetres = bulk; this.voidFraction = porosity;
            this.solidCubicMetres = MetreErosionInventory.solidDebit(bulk, porosity);
            this.maxSurfaceY = maxSurfaceY; this.material = material;
            this.surfaces = surfaces.clone(); this.baseTops = baseTops.clone();
            this.occupied = (BitSet) occupied.clone();
            this.geometryRelation = "geolab:staged-metre-deposit/" + geometryFingerprint;
            this.sediment=Map.of();
        }
        private DepositDebit(DepositDebit original, StagedMetrePatch dry) {
            this.id = original.id; this.support = dry.bounds(); this.substrate = dry;
            this.dryFingerprint = dry.witness().patchFingerprint();
            this.source = original.source; this.bulkCubicMetres = original.bulkCubicMetres;
            this.solidCubicMetres = original.solidCubicMetres; this.voidFraction = original.voidFraction;
            this.maxSurfaceY = original.maxSurfaceY; this.material = original.material;
            this.surfaces = original.surfaces; this.baseTops = original.baseTops;
            this.occupied = original.occupied; this.geometryRelation = original.geometryRelation;
            this.sediment=original.sediment;
        }
        private DepositDebit(DepositDebit original,Map<Integer,com.geolab.worldgen.geology.SedimentMaterial> sediment){
            this.id=original.id;this.support=original.support;this.substrate=original.substrate;this.dryFingerprint=original.dryFingerprint;
            this.source=original.source;this.bulkCubicMetres=original.bulkCubicMetres;this.solidCubicMetres=original.solidCubicMetres;
            this.voidFraction=original.voidFraction;this.maxSurfaceY=original.maxSurfaceY;this.surfaces=original.surfaces;this.baseTops=original.baseTops;this.occupied=original.occupied;
            this.sediment=java.util.Collections.unmodifiableMap(new TreeMap<>(sediment));this.material=sediment.values().iterator().next().proxy();
            this.geometryRelation="geolab:staged-metre-deposit/"+digest(original.geometryRelation,this.sediment.entrySet().stream().map(e->e.getKey()+"/"+e.getValue().fingerprint()).toList().toString());
        }
        public DepositDebit withSediment(MetreErosionInventory.Source measured,com.geolab.worldgen.geology.SedimentMaterial.Process process,int selectedGrain){
            return withSediment(measured,process,selectedGrain,Map.of());
        }
        public DepositDebit withSediment(MetreErosionInventory.Source measured,com.geolab.worldgen.geology.SedimentMaterial.Process process,int selectedGrain,Map<Integer,com.geolab.worldgen.geology.GeologicalMaterial> allocatedClasts){
            if(measured.geologicalParticles().isEmpty())return this;
            if(!source.equals(measured.resource())||!sediment.isEmpty())throw new IllegalArgumentException("Foreign/repeated deposit source evidence");
            var common=substrate.lineage().orElseThrow().environment();var evidence=new TreeMap<Integer,com.geolab.worldgen.geology.SedimentMaterial>();
            for(int i=occupied.nextSetBit(0);i>=0;i=occupied.nextSetBit(i+1)){int x=support.minX()+i%support.width(),z=support.minZ()+i/support.width();
                evidence.put(i,com.geolab.worldgen.geology.SedimentMaterial.derive(measured,process,selectedGrain,voidFraction,common.sampleAtHeight(x,surfaces[i],z).temperatureC(),x,z,allocatedClasts.get(i)));}
            return new DepositDebit(this,evidence);
        }
        public Map<Integer,com.geolab.worldgen.geology.SedimentMaterial> sedimentEvidence(){return sediment;}
        /** Carry actual source and grain fractions through retention/packing, recomputing the
         * porosity-dependent teaching conductivity. Removed portions are settled separately. */
        public DepositDebit inheritSediment(DepositDebit original){
            if(original.sediment.isEmpty())return this;
            if(!source.equals(original.source)||!support.equals(original.support))throw new IllegalArgumentException("Reworking needs original source/support");
            var evidence=new TreeMap<Integer,com.geolab.worldgen.geology.SedimentMaterial>();
            for(int i=occupied.nextSetBit(0);i>=0;i=occupied.nextSetBit(i+1)){
                var old=original.sediment.get(i);if(old==null)throw new IllegalArgumentException("Reworking creates unevidenced grains");
                double ratio=old.porosity()==0?1:Math.pow(voidFraction/old.porosity(),3)*Math.pow((1-old.porosity())/(1-voidFraction),2);
                evidence.put(i,new com.geolab.worldgen.geology.SedimentMaterial(old.source(),old.process(),old.grains(),old.proxy(),old.semantic(),old.clastUnitId(),voidFraction,
                        old.conductivityMPerS()*ratio,old.temperatureC(),old.poreIceFraction(),old.calibration()+"/repacked"));
            }
            return new DepositDebit(this,evidence);
        }
        public double[] grainDebit(){double[] result=new double[4];if(sediment.isEmpty())return result;
            double total=bulkCubicMetres*(1-voidFraction),reserve=solidCubicMetres-total;
            for(var e:sediment.entrySet()){int i=e.getKey();double solid=((int)Math.floor(surfaces[i])-baseTops[i])*(1-voidFraction);
                for(int grain=0;grain<4;grain++)result[grain]+=(solid+reserve*solid/total)*e.getValue().grains().fraction(grain);}
            return result;
        }
        public Map<String,double[]> componentGrainDebit(){var result=new TreeMap<String,double[]>();if(sediment.isEmpty())return result;
            double total=bulkCubicMetres*(1-voidFraction),rounding=solidCubicMetres/total;
            for(var e:sediment.entrySet()){int i=e.getKey();var physical=e.getValue();double solid=((int)Math.floor(surfaces[i])-baseTops[i])*(1-voidFraction)*rounding;
                if(!physical.clastUnitId().isEmpty()){
                    // One transported clast consumes its unit once, even when the
                    // measured unit retains many weathering/structure states.
                    double[] grain=result.computeIfAbsent(physical.clastUnitId(),k->new double[4]);
                    for(int n=0;n<4;n++)grain[n]+=solid*physical.grains().fraction(n);
                }else for(var member:physical.source().components()){
                    double fraction=member.solidM3()/physical.source().solidM3();
                    if(fraction==0)continue;double[] grain=result.computeIfAbsent(member.rock().unitId(),k->new double[4]);for(int n=0;n<4;n++)grain[n]+=solid*fraction*physical.grains().fraction(n);
                }
            }return result;
        }
        public String id() { return id; }
        public ExhibitSelection.Resource source() { return source; }
        public long bulkCubicMetres() { return bulkCubicMetres; }
        public long solidCubicMetres() { return solidCubicMetres; }
        public double voidFraction() { return voidFraction; }
        public double maxSurfaceY() { return maxSurfaceY; }
        public DepositMaterial material() { return material; }
        public String geometryRelation() { return geometryRelation; }
        private int index(int x, int z) {
            long dx = (long) x - support.minX(), dz = (long) z - support.minZ();
            if (dx < 0 || dz < 0 || dx >= support.width() || dz >= support.depth())
                throw new IllegalArgumentException("Outside frozen deposit support");
            return Math.toIntExact(dz * support.width() + dx);
        }
        private DepositLayer layer(int index) {
            var physical=sediment.get(index);
            return new DepositLayer(Math.addExact(baseTops[index], 1), (int) Math.floor(surfaces[index]),
                    physical==null?material:physical.proxy(), source, id, geometryRelation,physical);
        }
    }

    /**
     * Freeze every metre column's final deposit top and measure actual bulk above the dry base.
     * Debit rounds solid demand up; no source volume is inferred from these measurements.
     */
    public static DepositDebit sampleDeposit(StagedMetrePatch dry, String id, ExhibitSelection.Resource source,
                                            DepositMaterial material, double voidFraction, DepositTop top, int maximumColumns) {
        return sampleDeposit(dry, null, id, source, material, voidFraction, top, maximumColumns);
    }

    /** Freeze only new blocks above the exact existing final surface, retaining the original dry binding. */
    public static DepositDebit sampleDepositOnCurrent(StagedMetrePatch dry, SpatialMetreMaterialLedger current,
            String id, ExhibitSelection.Resource source, DepositMaterial material, double voidFraction,
            DepositTop top, int maximumColumns) {
        Objects.requireNonNull(current, "current material witness");
        if (!current.binds(dry))
            throw new IllegalArgumentException("Incremental deposit needs the exact current dry witness");
        return sampleDeposit(dry, current.deposits.isEmpty() ? null : current,
                id, source, material, voidFraction, top, maximumColumns);
    }

    private static DepositDebit sampleDeposit(StagedMetrePatch dry, SpatialMetreMaterialLedger current,
            String id, ExhibitSelection.Resource source, DepositMaterial material, double voidFraction,
            DepositTop top, int maximumColumns) {
        Objects.requireNonNull(dry, "dry"); text(id, "deposit identity"); Objects.requireNonNull(top, "deposit geometry");
        Objects.requireNonNull(material, "explicit deposit block material");
        if (source == null || source.unit() != ExhibitSelection.Unit.SOLID_ROCK_VOLUME)
            throw new IllegalArgumentException("Deposit must name a solid-rock transport source");
        MetreErosionInventory.solidDebit(0, voidFraction);
        var bounds = dry.bounds();
        long columns = Math.multiplyExact((long) bounds.width(), bounds.depth());
        if (maximumColumns < 1 || columns > maximumColumns || columns > Integer.MAX_VALUE)
            throw new IllegalArgumentException("Deposit measurement budget exhausted");
        List<String> identity = new ArrayList<>(List.of(VERSION, id, dry.witness().patchFingerprint(),
                bounds.toString(), source.sourceId(), source.unit().toString(), material.blockId(), Double.toString(voidFraction)));
        if (current != null) {
            identity.add("incremental-current-surface-v1"); identity.add(current.fingerprint());
        }
        long bulk = 0; double maxSurfaceY = Double.NEGATIVE_INFINITY; BitSet occupied = new BitSet((int) columns);
        double[] surfaces = new double[(int) columns]; int[] baseTops = new int[(int) columns];
        for (int dz = 0; dz < bounds.depth(); dz++) for (int dx = 0; dx < bounds.width(); dx++) {
            int x = bounds.minX() + dx, z = bounds.minZ() + dz;
            double base = current == null ? dry.stagedHeight(x, z) : current.mineralSurfaceY(dry, x, z);
            double surface = top.surfaceY(x, z);
            if (!Double.isFinite(surface) || surface < base
                    || surface < Integer.MIN_VALUE || surface > Integer.MAX_VALUE)
                throw new IllegalArgumentException("Invalid final metre deposit top");
            long thickness = (long) Math.floor(surface) - (long) Math.floor(base);
            bulk = Math.addExact(bulk, thickness);
            maxSurfaceY = Math.max(maxSurfaceY, surface);
            int index = dz * bounds.width() + dx;
            surfaces[index] = surface; baseTops[index] = (int) Math.floor(base);
            if (thickness > 0) occupied.set(index);
            if (current != null) identity.add(Double.toString(base));
            identity.add(Double.toString(surface));
        }
        if (bulk < 1) throw new IllegalArgumentException("Empty measured deposit; use no debit instead");
        return new DepositDebit(id, dry, source, bulk, voidFraction, maxSurfaceY, material,
                surfaces, baseTops, occupied, digest(identity.toArray(String[]::new)));
    }

    private final StagedMetrePatch.Bounds support;
    private final String dryFingerprint;
    private final List<Entry> entries;
    private final List<DepositDebit> deposits;
    private final Map<ExhibitSelection.Resource, Long> demand;
    private final String fingerprint;
    private final com.geolab.worldgen.geology.GeologicalField geology;
    private final com.geolab.worldgen.geology.SeasonalSurfaceCover seasonal;
    private record ColumnDeposit(List<DepositLayer> layers, double surfaceY) {}
    private final Map<Integer, ColumnDeposit> columns;

    /**
     * Creates a complete material witness for {@code support}.  Entries are
     * sorted by material identity; their columns must cover the support once
     * and only once.
     */
    public SpatialMetreMaterialLedger(StagedMetrePatch.Bounds support, String dryFingerprint,
                                      List<Entry> entries) {
        this(support, dryFingerprint, entries, List.of());
    }

    public SpatialMetreMaterialLedger(StagedMetrePatch.Bounds support, String dryFingerprint,
                                      List<Entry> entries, List<DepositDebit> deposits) {
        this(support, dryFingerprint, entries, deposits, null);
    }

    private SpatialMetreMaterialLedger(StagedMetrePatch.Bounds support, String dryFingerprint,
                                      List<Entry> entries, List<DepositDebit> deposits, StagedMetrePatch dry) {
        this.support = Objects.requireNonNull(support, "support");
        this.geology=dry==null?null:dry.lineage().flatMap(l->l.environment().geology()).orElse(null);
        if(geology!=null&&deposits.stream().anyMatch(d->d.sediment.isEmpty()))throw new IllegalArgumentException("Geological deposits require source/grain/physical evidence before settlement");
        com.geolab.worldgen.geology.SedimentMaterial.verify(deposits);
        text(dryFingerprint, "dry geometry fingerprint");
        if (entries == null || entries.isEmpty())
            throw new IllegalArgumentException("Missing bounded material witness entries");
        List<Entry> sorted = new ArrayList<>(entries);
        sorted.sort(Comparator.comparing(Entry::materialId).thenComparing(Entry::evidenceId));
        Set<String> materials = new HashSet<>();
        long covered = 0;
        for (Entry entry : sorted) {
            if (!materials.add(entry.materialId()))
                throw new IllegalArgumentException("Duplicate material identity in bounded witness: " + entry.materialId());
            covered = Math.addExact(covered, entry.columns());
        }
        long expected = Math.multiplyExact((long) support.width(), (long) support.depth());
        if (covered != expected)
            throw new IllegalArgumentException("Material witness must cover every bounded metre column exactly once");
        this.dryFingerprint = dryFingerprint;
        this.entries = List.copyOf(sorted);
        List<DepositDebit> sortedDeposits = new ArrayList<>(List.copyOf(deposits));
        sortedDeposits.sort(Comparator.comparing(DepositDebit::id));
        Set<String> depositIds = new HashSet<>();
        Map<Integer, List<DepositDebit>> byColumn = new TreeMap<>();
        Map<ExhibitSelection.Resource, Long> debits = new TreeMap<>(Comparator.comparing(ExhibitSelection.Resource::sourceId)
                .thenComparing(r -> r.unit().toString()));
        for (DepositDebit deposit : sortedDeposits) {
            if (!depositIds.add(deposit.id) || !support.equals(deposit.support)
                    || !dryFingerprint.equals(deposit.dryFingerprint))
                throw new IllegalArgumentException("Duplicate or unbound deposit geometry");
            for (int index = deposit.occupied.nextSetBit(0); index >= 0;
                    index = deposit.occupied.nextSetBit(index + 1))
                byColumn.computeIfAbsent(index, ignored -> new ArrayList<>()).add(deposit);
            debits.merge(deposit.source, deposit.solidCubicMetres, Math::addExact);
        }
        // The measured substrate, not the lowest submitted deposit, fixes each stack's bottom.
        StagedMetrePatch substrate = dry != null ? dry : sortedDeposits.isEmpty() ? null : sortedDeposits.get(0).substrate;
        if (substrate != null && (!support.equals(substrate.bounds())
                || !dryFingerprint.equals(substrate.witness().patchFingerprint())))
            throw new IllegalArgumentException("Deposit stack needs the exact sampled substrate");
        Map<Integer, ColumnDeposit> frozenColumns = new TreeMap<>();
        for (var column : byColumn.entrySet()) {
            int index = column.getKey();
            var stack = column.getValue();
            stack.sort(Comparator.<DepositDebit>comparingInt(d -> d.baseTops[index]).thenComparing(DepositDebit::id));
            int x = support.minX() + index % support.width(), z = support.minZ() + index / support.width();
            int previousTop = (int) Math.floor(substrate.stagedHeight(x, z));
            var layers = new ArrayList<DepositLayer>();
            double surfaceY = substrate.stagedHeight(x, z);
            for (DepositDebit deposit : stack) {
                if (deposit.baseTops[index] != previousTop)
                    throw new IllegalArgumentException(deposit.baseTops[index] < previousTop
                            ? "Overlapping three-dimensional deposit intervals" : "Gap below measured deposit interval");
                DepositLayer layer = deposit.layer(index);
                layers.add(layer); previousTop = layer.maxY(); surfaceY = deposit.surfaces[index];
            }
            frozenColumns.put(index, new ColumnDeposit(List.copyOf(layers), surfaceY));
        }
        this.columns = Map.copyOf(frozenColumns);
        this.seasonal=geology==null?null:new com.geolab.worldgen.geology.SeasonalSurfaceCover(dry.lineage().orElseThrow().environment(),support,(x,z)->mineralSurfaceY(dry,x,z));
        this.deposits = List.copyOf(sortedDeposits); this.demand = Map.copyOf(debits);
        List<String> identity = new ArrayList<>();
        identity.add(VERSION);
        identity.add(support.toString());
        identity.add(dryFingerprint);
        for (Entry entry : this.entries) {
            identity.add(entry.materialId());
            identity.add(entry.evidenceId());
            identity.add(Long.toString(entry.columns()));
            identity.add(Long.toString(entry.solidVolume()));
        }
        for (DepositDebit deposit : this.deposits) {
            identity.add(deposit.id()); identity.add(deposit.geometryRelation());
            identity.add(deposit.source().sourceId()); identity.add(deposit.source().unit().toString());
            identity.add(Long.toString(deposit.bulkCubicMetres()));
            identity.add(Long.toString(deposit.solidCubicMetres()));
            identity.add(Double.toString(deposit.voidFraction()));
            identity.add(deposit.material().blockId());
        }
        if(geology!=null){identity.add(geology.fingerprint());identity.add(com.geolab.worldgen.geology.SeasonalSurfaceCover.VERSION);identity.add(com.geolab.worldgen.geology.SeasonalSurfaceCover.EPOCH);identity.add(seasonal.fingerprint());}
        this.fingerprint = digest(identity.toArray(String[]::new));
    }

    /** Convenience constructor that binds a witness directly to a sampled patch. */
    public static SpatialMetreMaterialLedger forPatch(StagedMetrePatch dry, List<Entry> entries) {
        Objects.requireNonNull(dry, "dry");
        return new SpatialMetreMaterialLedger(dry.bounds(), dry.witness().patchFingerprint(), entries, List.of(), dry);
    }

    public StagedMetrePatch.Bounds support() { return support; }
    public static SpatialMetreMaterialLedger forPatch(StagedMetrePatch dry, List<Entry> entries, List<DepositDebit> deposits) {
        Objects.requireNonNull(dry, "dry");
        return new SpatialMetreMaterialLedger(dry.bounds(), dry.witness().patchFingerprint(), entries, deposits, dry);
    }

    public String dryFingerprint() { return dryFingerprint; }
    public List<Entry> entries() { return entries; }
    public List<DepositDebit> deposits() { return deposits; }
    public Map<ExhibitSelection.Resource, Long> demand() { return demand; }
    public List<DepositLayer> layersAt(int x, int z) {
        ColumnDeposit column = columns.get(index(x, z));
        return column == null ? List.of() : column.layers();
    }
    public double mineralSurfaceY(StagedMetrePatch dry, int x, int z) {
        if (!binds(dry)) throw new IllegalArgumentException("Final deposit surface needs the exact dry witness");
        ColumnDeposit column = columns.get(index(x, z));
        return column == null ? dry.stagedHeight(x, z) : column.surfaceY();
    }
    public double finalSurfaceY(StagedMetrePatch dry, int x, int z) {
        if (!binds(dry)) throw new IllegalArgumentException("Final seasonal bed needs the exact dry witness");
        return seasonal==null?mineralSurfaceY(dry,x,z):seasonal.surfaceY(x,z);
    }
    public java.util.Optional<com.geolab.worldgen.geology.CryosphereMaterial.Receipt> seasonalAt(int x,int z){
        index(x,z);
        return seasonal==null?java.util.Optional.empty():java.util.Optional.of(seasonal.at(x,z));
    }
    public int snowLayersAt(int x,int z){index(x,z);return seasonal==null?0:seasonal.snowLayers(x,z);}
    public java.util.Optional<com.geolab.worldgen.geology.SeasonalSurfaceCover.Summary> seasonalSummary(){
        return seasonal==null?java.util.Optional.empty():java.util.Optional.of(seasonal.summary());
    }
    public String fingerprint() { return fingerprint; }
    public java.util.Optional<com.geolab.worldgen.geology.GeologicalField> geology(){return java.util.Optional.ofNullable(geology);}
    public String geometryRelation() { return "geolab:staged-metre-material/" + fingerprint; }

    /** True only when this complete ledger belongs to the exact sampled patch. */
    public boolean binds(StagedMetrePatch dry) {
        return dry != null && support.equals(dry.bounds())
                && dryFingerprint.equals(dry.witness().patchFingerprint())
                && java.util.Objects.equals(geology==null?null:geology.fingerprint(),
                    BINDING_FINGERPRINT ? dry.geologicalFingerprint() :
                    dry.lineage().flatMap(l->l.environment().geology()).map(com.geolab.worldgen.geology.GeologicalField::fingerprint).orElse(null));
    }

    /**
     * Rebind measured material to a further substrate cut, without moving any deposited block or source debit.
     * A cut beneath occupied material needs explicit material surgery and cannot use this operation.
     */
    public SpatialMetreMaterialLedger rebindDry(StagedMetrePatch before, StagedMetrePatch after, int maximumColumns) {
        if (!binds(before)) throw new IllegalArgumentException("Material rebind needs the exact prior dry witness");
        if (after == null || !support.equals(after.bounds()))
            throw new IllegalArgumentException("Material rebind cannot change substrate support");
        long count = Math.multiplyExact((long) support.width(), support.depth());
        if (maximumColumns < 1 || count > maximumColumns || count > Integer.MAX_VALUE)
            throw new IllegalArgumentException("Material rebind measurement budget exhausted");
        for (int dz = 0; dz < support.depth(); dz++) for (int dx = 0; dx < support.width(); dx++) {
            int x = support.minX() + dx, z = support.minZ() + dz;
            if (Double.compare(before.stagedHostHeight(x, z), after.stagedHostHeight(x, z)) != 0)
                throw new IllegalArgumentException("Material rebind cannot change original substrate hosts");
            double oldSurface = before.stagedHeight(x, z), newSurface = after.stagedHeight(x, z);
            if (newSurface > oldSurface)
                throw new IllegalArgumentException("Material rebind cannot uplift the dry substrate");
            if (columns.containsKey(dz * support.width() + dx) && Double.compare(oldSurface, newSurface) != 0)
                throw new IllegalArgumentException("Substrate change beneath occupied deposits needs material surgery");
        }
        if (binds(after)) return this;
        List<DepositDebit> rebound = deposits.stream().map(deposit -> new DepositDebit(deposit, after)).toList();
        return forPatch(after, entries, rebound);
    }

    private int index(int x, int z) {
        long dx = (long) x - support.minX(), dz = (long) z - support.minZ();
        if (dx < 0 || dz < 0 || dx >= support.width() || dz >= support.depth())
            throw new IllegalArgumentException("Outside bounded material support");
        return Math.toIntExact(dz * support.width() + dx);
    }

    /** Stable summary carried into the approval witness record. */
    public String summary() {
        return VERSION + "[support=" + support + ",dry=" + dryFingerprint
                + ",fingerprint=" + fingerprint + ",columns=" + coveredColumns() + "]";
    }

    public long coveredColumns() {
        return entries.stream().mapToLong(Entry::columns).sum();
    }

    /**
     * In-place material observations are not mobilized transport stock. This view therefore
     * has zero credits. Only an independently sampled MetreErosionInventory may credit supply.
     */
    public MaterialLedger ledger() {
        return new MaterialLedger();
    }

    @Override public String toString() { return summary(); }

    private static void text(String value, String label) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException("Missing " + label);
    }

    private static String digest(String... values) {
        try {
            MessageDigest hash = MessageDigest.getInstance("SHA-256");
            for (String value : values) {
                byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
                hash.update(ByteBuffer.allocate(4).putInt(bytes.length).array());
                hash.update(bytes);
            }
            return HexFormat.of().formatHex(hash.digest());
        } catch (NoSuchAlgorithmException impossible) {
            throw new AssertionError(impossible);
        }
    }
}
