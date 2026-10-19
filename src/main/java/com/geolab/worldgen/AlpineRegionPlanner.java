package com.geolab.worldgen;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicLong;

/** Pure planning layer: no chunk access, global world state, IO or MC dependencies. */
public final class AlpineRegionPlanner {
    public static final int REGION_SIZE = 768;
    public static final int MAX_CANDIDATES = 3;
    public static final int DEFAULT_CACHE_CAPACITY = 256;

    public enum Family { HORN, VALLEY, DEBRIS, RIDGE, LAKE }

    public enum Variant {
        INTACT_HORN(Family.HORN), ASYMMETRIC_HORN(Family.HORN), TOOTHED_SUMMIT(Family.HORN), COLLAPSED_SHOULDER(Family.HORN),
        BROAD_TROUGH(Family.VALLEY), ROCK_BAR_STEPS(Family.VALLEY), HANGING_TRIBUTARY(Family.VALLEY), INFILLED_TROUGH(Family.VALLEY),
        SCREE_APRON(Family.DEBRIS), DEBRIS_CONE(Family.DEBRIS), BLOCKFALL(Family.DEBRIS), RELICT_TONGUE(Family.DEBRIS),
        NARROW_ARETE(Family.RIDGE), BRANCHING_CREST(Family.RIDGE), SADDLE_CHAIN(Family.RIDGE), BREACHED_CREST(Family.RIDGE),
        SHALLOW_INFILL(Family.LAKE), BEDROCK_TARN(Family.LAKE), OVERDEEPENED_BASIN(Family.LAKE), DEEP_SLOT(Family.LAKE);

        private final Family family;
        Variant(Family family) { this.family = family; }
        public Family family() { return family; }
    }

    public enum Kind {
        CREST, CIRQUE_CUT, VALLEY, TRIBUTARY, ROCK_BAR,
        COLLAPSE_SCAR, DEBRIS_DEPOSIT, RELICT_DEBRIS_TONGUE,
        GLACIAL_EXCAVATION, SEDIMENT_INFILL, LAKE_BASIN,
        SEEPAGE_LINK, DEBRIS_SEEPAGE_LINK, BLOCK_VOID, SPRING, SHORE_ICE
    }

    public record Point(double x, double y, double z) {
        public double horizontalDistance(Point other) {
            return Math.hypot(x - other.x, z - other.z);
        }
        public boolean finite() {
            return Double.isFinite(x) && Double.isFinite(y) && Double.isFinite(z);
        }
    }

    /** Dimensions are half-width and relief/depth in blocks, never physical SI claims. */
    public record Event(int id, Kind kind, List<Integer> causes, Point start, Point end,
                        double width, double depth) {
        public Event { causes = List.copyOf(causes); }
    }

    public record Latents(double uplift, double incision, double damage,
                          double sediment, double snow, double jointing) {}

    public record Key(int x, int z) {}

    public record Plan(Key key, Variant variant, boolean extreme, Latents latents,
                       double heading, List<Event> events, int attempts, boolean repaired) {
        public Plan { events = List.copyOf(events); }
        public List<Event> events(Kind kind) {
            return events.stream().filter(e -> e.kind() == kind).toList();
        }
    }

    public record Stats(long hits, long compiled, long rejected, long repaired, int cached) {}

    private final long worldSeed;
    private final String profile;
    private final int capacity;
    private final java.util.function.DoubleBinaryOperator foundation;
    private final Object cacheLock = new Object();
    private final LinkedHashMap<Key, Plan> cache = new LinkedHashMap<>(32, 0.75f, true);
    private final Map<Key, CompletableFuture<Plan>> compiling = new HashMap<>();
    private final AtomicLong hits = new AtomicLong(), compiled = new AtomicLong(), rejected = new AtomicLong(), repaired = new AtomicLong();

    public AlpineRegionPlanner(long worldSeed, String profile) {
        this(worldSeed, profile, DEFAULT_CACHE_CAPACITY);
    }

    public AlpineRegionPlanner(long worldSeed, String profile, int capacity) {
        this(worldSeed, profile, capacity, null);
    }

    public AlpineRegionPlanner(long worldSeed, String profile, int capacity, java.util.function.DoubleBinaryOperator foundation) {
        family(profile); // Fail invalid configuration rather than silently changing landscape.
        if (capacity < 1) throw new IllegalArgumentException("cache capacity must be positive");
        this.worldSeed = worldSeed;
        this.profile = profile;
        this.capacity = capacity;
        this.foundation = foundation;
    }

    public Plan atBlock(int x, int z) {
        return plan(Math.floorDiv(x, REGION_SIZE), Math.floorDiv(z, REGION_SIZE));
    }

    /** Compile different keys concurrently while retaining bounded LRU publication. */
    public Plan plan(int x, int z) {
        Key key = new Key(x, z);
        CompletableFuture<Plan> pending;
        boolean owner;
        synchronized (cacheLock) {
            Plan existing = cache.get(key);
            if (existing != null) { hits.incrementAndGet(); return existing; }
            pending = compiling.get(key);
            owner = pending == null;
            if (owner) {
                if (compiling.size() >= capacity)
                    throw new RejectedExecutionException("Alpine regional plan PENDING: in-flight capacity exhausted");
                pending = new CompletableFuture<>();
                compiling.put(key, pending);
            } else hits.incrementAndGet();
        }
        if (owner) {
            try {
                Plan accepted = compile(key);
                synchronized (cacheLock) {
                    cache.put(key, accepted);
                    if (cache.size() > capacity) cache.remove(cache.keySet().iterator().next());
                    compiled.incrementAndGet();
                    compiling.remove(key, pending);
                }
                pending.complete(accepted);
                return accepted;
            } catch (RuntimeException | Error failure) {
                synchronized (cacheLock) { compiling.remove(key, pending); }
                pending.completeExceptionally(failure);
                throw failure;
            }
        }
        try { return pending.join(); }
        catch (CompletionException failure) {
            if (failure.getCause() instanceof RuntimeException runtime) throw runtime;
            if (failure.getCause() instanceof Error error) throw error;
            throw failure;
        }
    }

    public Stats stats() {
        int cached;
        synchronized (cacheLock) { cached = cache.size(); }
        return new Stats(hits.get(), compiled.get(), rejected.get(), repaired.get(), cached);
    }

    /** Exactly four of each 5 x 2 set of plans are extreme, including negative coordinates. */
    public boolean isExtreme(int x, int z) {
        int gx = Math.floorDiv(x, 5), gz = Math.floorDiv(z, 2);
        int slot = Math.floorMod(z, 2) * 5 + Math.floorMod(x, 5);
        int[] permutation = {0, 1, 2, 3, 4, 5, 6, 7, 8, 9};
        SplittableRandom r = random(gx, gz, 0x45585452454d45L);
        for (int i = 9; i > 0; i--) {
            int j = r.nextInt(i + 1);
            int t = permutation[i]; permutation[i] = permutation[j]; permutation[j] = t;
        }
        return permutation[slot] < 4;
    }

    private Plan compile(Key key) {
        Plan last = null;
        for (int attempt = 0; attempt < MAX_CANDIDATES; attempt++) {
            last = candidate(key, attempt);
            if (validate(last).isEmpty()) return last;
            rejected.incrementAndGet();
        }
        Plan fixed = repair(last);
        List<String> failures = validate(fixed);
        if (!failures.isEmpty()) throw new IllegalStateException("invalid repaired region " + key + ": " + failures);
        repaired.incrementAndGet();
        return fixed;
    }

    private Plan candidate(Key key, int attempt) {
        SplittableRandom r = random(key.x(), key.z(), 0x504c414eL + attempt * 97L);
        boolean extreme = isExtreme(key.x(), key.z());
        double uplift = r.nextDouble(0.35, 0.95);
        double incision = r.nextDouble(0.20, 0.92);
        double damage = r.nextDouble(0.10, 0.90);
        // Shared drivers provide correlation, while allowing different histories.
        double sediment = clamp(0.45 * damage + r.nextDouble(0.0, 0.45), 0, 1);
        Latents latent = new Latents(uplift, incision, damage, sediment,
            r.nextDouble(0.15, 0.85), r.nextDouble(0.1, 0.8));
        Family chosen = family(profile);
        if (chosen == null) chosen = Family.values()[r.nextInt(Family.values().length)];
        Variant variant = choose(chosen, latent, r);
        // Nearby regions share the broad orientation, with bounded local deflection.
        double heading = random(Math.floorDiv(key.x(), 4), Math.floorDiv(key.z(), 4), 401).nextDouble(-Math.PI, Math.PI)
            + r.nextDouble(-0.25, 0.25);
        // Vary the footprint and its position within the host region instead of
        // stamping identically sized scenes at every lattice center.
        double footprint = r.nextDouble(extreme ? 0.60 : 0.72, 0.98);
        double offsetRadius = r.nextDouble() * Math.max(0, 360 - (285 * footprint + 82));
        double offsetAngle = r.nextDouble(-Math.PI, Math.PI);
        Frame frame = new Frame(key, heading, footprint, Math.cos(offsetAngle) * offsetRadius, Math.sin(offsetAngle) * offsetRadius);
        List<Event> events = new ArrayList<>();
        double base = 88 + 24 * uplift;
        if (foundation != null) {
            // Plan the valley/lake datum below the existing host massif rather
            // than raising a prefabricated lake platform above arbitrary terrain.
            double hostMinimum = Double.POSITIVE_INFINITY;
            for (double u : new double[]{-140, -40, 60, 160, 240}) {
                for (double v : new double[]{55, 110, 165}) {
                    Point probe = frame.point(u, v, 0);
                    hostMinimum = Math.min(hostMinimum, foundation.applyAsDouble(probe.x(), probe.z()));
                }
            }
            base = Math.max(48, Math.min(base, hostMinimum - 10));
        }
        double summit = base + 80 + 50 * uplift + (extreme ? 25 : 0);
        int crest = add(events, Kind.CREST, List.of(), frame.point(-235, 0, summit), frame.point(205, 0, summit - 24),
            variant == Variant.NARROW_ARETE ? 24 : 40 + 20 * (1 - damage), summit - base);
        int cut = add(events, Kind.CIRQUE_CUT, List.of(crest), frame.point(-130, 80, base + 30), frame.point(-40, 100, base),
            48 + 25 * incision, 30 + 42 * incision);
        int valley = add(events, Kind.VALLEY, List.of(cut), frame.point(-110, 105, base + 22), frame.point(250, 105, base - 16),
            variant == Variant.BROAD_TROUGH ? 82 : 36 + 34 * sediment, 30 + 35 * incision);

        if (variant == Variant.BRANCHING_CREST || chosen == Family.HORN) {
            add(events, Kind.CREST, List.of(crest), frame.point(-70, -160, summit - 50), frame.point(-35, 0, summit), 27, 75);
            add(events, Kind.CIRQUE_CUT, List.of(crest), frame.point(-135, -90, base + 45), frame.point(-35, -105, base + 10), 52, 48);
        }
        if (chosen == Family.HORN) {
            add(events, Kind.CREST, List.of(crest), frame.point(-160, 120, summit - 62), frame.point(-35, 0, summit), 25, 65);
            add(events, Kind.CIRQUE_CUT, List.of(crest), frame.point(-185, -35, base + 32), frame.point(-130, 10, base + 12), 40, 38);
        }
        if (variant == Variant.HANGING_TRIBUTARY) {
            add(events, Kind.TRIBUTARY, List.of(valley), frame.point(40, -140, base + 45), frame.point(90, 105, base + 12), 24, 25);
        }
        if (variant == Variant.ROCK_BAR_STEPS || variant == Variant.SADDLE_CHAIN) {
            add(events, Kind.ROCK_BAR, List.of(valley), frame.point(80, 62, base + 1), frame.point(80, 146, base + 1), 16, 12);
        }

        int deposit = -1;
        boolean collapsed = variant == Variant.COLLAPSED_SHOULDER || variant == Variant.BREACHED_CREST
            || variant == Variant.BLOCKFALL || (damage > 0.65 && extreme);
        if (collapsed) {
            int scar = add(events, Kind.COLLAPSE_SCAR, List.of(crest), frame.point(45, 20, summit - 22),
                frame.point(80, 52, base + 38), 30, extreme ? 38 : 22);
            deposit = add(events, Kind.DEBRIS_DEPOSIT, List.of(scar), frame.point(95, 65, base + 22),
                frame.point(115, 145, base - 5), 36 + 20 * sediment, 12 + 9 * sediment);
            add(events, Kind.BLOCK_VOID, List.of(deposit), frame.point(100, 106, base + 1),
                frame.point(120, 120, base - 2), 3.5, 3);
        } else if (chosen == Family.DEBRIS || variant == Variant.INFILLED_TROUGH) {
            deposit = add(events, Kind.DEBRIS_DEPOSIT, List.of(crest), frame.point(10, 40, base + 42),
                frame.point(95, 115, base + 3), variant == Variant.DEBRIS_CONE ? 32 : 65, 9 + 15 * sediment);
        }
        if (variant == Variant.RELICT_TONGUE) {
            add(events, Kind.RELICT_DEBRIS_TONGUE, List.of(deposit), frame.point(65, 85, base + 12),
                frame.point(225, 106, base - 10), 39, 14);
        }

        boolean lakes = chosen == Family.LAKE || (family(profile) == null && incision > 0.40);
        if (lakes) {
            int count = 2 + r.nextInt(3);
            List<Integer> lakeIds = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                double u = -100 + i * (300.0 / (count - 1));
                double v = 108 + r.nextDouble(-12, 12);
                double water = base + 18 - i * (8 + 5 * incision);
                Point center = frame.point(u, v, water);
                double excavation = 14 + 30 * incision + (extreme ? 20 : 0);
                if (variant == Variant.DEEP_SLOT) excavation += 14;
                if (variant == Variant.SHALLOW_INFILL) excavation *= 0.65;
                double infill = 6 + 15 * sediment + (variant == Variant.SHALLOW_INFILL ? 12 : 0);
                int excavationId = add(events, Kind.GLACIAL_EXCAVATION, List.of(valley), center, center, 32, excavation);
                int infillId = add(events, Kind.SEDIMENT_INFILL, deposit < 0 ? List.of(excavationId) : List.of(excavationId, deposit),
                    center, center, 32, infill);
                double depth = Math.min(clamp(excavation - infill + r.nextDouble(-3, 3), 5, 85), water - 10);
                // Basin widths may fail clearance: that is what speculative validation is for.
                double width = r.nextDouble(24, 58);
                lakeIds.add(add(events, Kind.LAKE_BASIN, List.of(excavationId, infillId), center, center, width, depth));
            }
            for (int i = 1; i < lakeIds.size(); i++) {
                Event a = events.get(lakeIds.get(i - 1)), b = events.get(lakeIds.get(i));
                // Only the reach passing the actual debris footprint may be buried.
                boolean covered = deposit >= 0 && collapsed && canCover(a, b, events.get(deposit));
                List<Integer> causes = covered ? List.of(a.id(), b.id(), deposit) : List.of(a.id(), b.id());
                // This is a logical connectivity request, not a channel axis or width.
                int link = add(events, covered ? Kind.DEBRIS_SEEPAGE_LINK : Kind.SEEPAGE_LINK, causes,
                    a.start(), b.start(), 1, 1);
                if (covered) add(events, Kind.SPRING, List.of(link), b.start(), b.start(), 3, 2);
            }
            for (int lakeId : lakeIds) {
                Event lake = events.get(lakeId);
                add(events, Kind.SHORE_ICE, List.of(lakeId), lake.start(), lake.end(), lake.width(), latent.snow());
            }
        }
        return new Plan(key, variant, extreme, latent, heading, events, attempt + 1, false);
    }

    private static Variant choose(Family family, Latents l, SplittableRandom r) {
        return switch (family) {
            case HORN -> l.damage() > 0.65 ? Variant.COLLAPSED_SHOULDER
                : new Variant[]{Variant.INTACT_HORN, Variant.ASYMMETRIC_HORN, Variant.TOOTHED_SUMMIT}[r.nextInt(3)];
            case VALLEY -> l.sediment() > 0.65 ? Variant.INFILLED_TROUGH
                : new Variant[]{Variant.BROAD_TROUGH, Variant.ROCK_BAR_STEPS, Variant.HANGING_TRIBUTARY}[r.nextInt(3)];
            case DEBRIS -> Variant.values()[Variant.SCREE_APRON.ordinal() + r.nextInt(4)];
            case RIDGE -> l.damage() > 0.65 ? Variant.BREACHED_CREST
                : new Variant[]{Variant.NARROW_ARETE, Variant.BRANCHING_CREST, Variant.SADDLE_CHAIN}[r.nextInt(3)];
            case LAKE -> l.sediment() > 0.60 ? Variant.SHALLOW_INFILL
                : l.incision() > 0.72 ? Variant.DEEP_SLOT
                : l.incision() > 0.50 ? Variant.OVERDEEPENED_BASIN : Variant.BEDROCK_TARN;
        };
    }

    /** Public for offline diagnostics and deliberately malformed-candidate tests. */
    public static List<String> validate(Plan p) {
        List<String> errors = new ArrayList<>();
        if (p == null) return List.of("missing plan");
        if (p.events().size() < 3 || p.events().size() > 64) errors.add("event budget");
        Latents l = p.latents();
        for (double v : new double[]{l.uplift(), l.incision(), l.damage(), l.sediment(), l.snow(), l.jointing()}) {
            if (!Double.isFinite(v) || v < 0 || v > 1) errors.add("invalid latent");
        }
        Map<Integer, Event> preceding = new HashMap<>();
        for (Event e : p.events()) {
            if (preceding.containsKey(e.id())) errors.add("duplicate id " + e.id());
            if (!e.start().finite() || !e.end().finite() || !Double.isFinite(e.width()) || !Double.isFinite(e.depth())
                || e.width() <= 0 || e.depth() <= 0) errors.add("invalid geometry " + e.id());
            for (int cause : e.causes()) if (!preceding.containsKey(cause)) errors.add("noncausal dependency " + e.id());
            Set<Kind> causeKinds = new HashSet<>();
            for (int id : e.causes()) if (preceding.containsKey(id)) causeKinds.add(preceding.get(id).kind());
            Set<Kind> required = switch (e.kind()) {
                case CREST -> Set.of();
                case CIRQUE_CUT, COLLAPSE_SCAR -> Set.of(Kind.CREST);
                case VALLEY -> Set.of(Kind.CIRQUE_CUT);
                case TRIBUTARY, ROCK_BAR, GLACIAL_EXCAVATION -> Set.of(Kind.VALLEY);
                case RELICT_DEBRIS_TONGUE, BLOCK_VOID -> Set.of(Kind.DEBRIS_DEPOSIT);
                case SEDIMENT_INFILL -> Set.of(Kind.GLACIAL_EXCAVATION);
                case LAKE_BASIN -> Set.of(Kind.GLACIAL_EXCAVATION, Kind.SEDIMENT_INFILL);
                case SEEPAGE_LINK, SHORE_ICE -> Set.of(Kind.LAKE_BASIN);
                case DEBRIS_SEEPAGE_LINK -> Set.of(Kind.LAKE_BASIN, Kind.DEBRIS_DEPOSIT);
                case SPRING -> Set.of(Kind.DEBRIS_SEEPAGE_LINK);
                case DEBRIS_DEPOSIT -> Set.of();
            };
            if (!causeKinds.containsAll(required)) errors.add("unsupported " + e.kind() + " " + e.id());
            if (e.kind() == Kind.DEBRIS_DEPOSIT && Collections.disjoint(causeKinds, EnumSet.of(Kind.CREST, Kind.COLLAPSE_SCAR)))
                errors.add("debris without source");
            if (e.kind() == Kind.LAKE_BASIN) {
                if (e.start().y() - e.depth() < 8) errors.add("lake bedrock floor");
                for (Event old : preceding.values()) {
                    if (old.kind() == Kind.LAKE_BASIN && old.start().horizontalDistance(e.start()) < old.width() + e.width() + 10)
                        errors.add("overlapping lake levels");
                }
            }
            if (e.kind() == Kind.SEEPAGE_LINK || e.kind() == Kind.DEBRIS_SEEPAGE_LINK) {
                long lakeCount = e.causes().stream().map(preceding::get).filter(v -> v != null && v.kind() == Kind.LAKE_BASIN).count();
                if (lakeCount != 2 || e.start().y() <= e.end().y()) errors.add("invalid water route");
                if (e.kind() == Kind.DEBRIS_SEEPAGE_LINK && e.causes().size() == 3
                    && preceding.keySet().containsAll(e.causes())
                    && !canCover(preceding.get(e.causes().get(0)), preceding.get(e.causes().get(1)), preceding.get(e.causes().get(2))))
                    errors.add("debris misses exposed water reach");
            }
            double cx = (p.key().x() + 0.5) * REGION_SIZE, cz = (p.key().z() + 0.5) * REGION_SIZE;
            for (Point point : List.of(e.start(), e.end())) {
                // Local footprints, including width, cannot reach a neighboring plan's interior.
                if (Math.hypot(point.x() - cx, point.z() - cz) + e.width() > 360) errors.add("event outside local envelope");
            }
            preceding.put(e.id(), e);
        }
        for (Event scar : p.events(Kind.COLLAPSE_SCAR)) {
            if (p.events(Kind.DEBRIS_DEPOSIT).stream().noneMatch(e -> e.causes().contains(scar.id()))) errors.add("scar without deposit");
        }
        for (Event route : p.events(Kind.DEBRIS_SEEPAGE_LINK)) {
            if (p.events(Kind.SPRING).stream().noneMatch(e -> e.causes().contains(route.id()))) errors.add("covered route without outlet");
        }
        return List.copyOf(errors);
    }

    /** Only shrinks conflicting basins; never drops the family's defining chain. */
    public static Plan repair(Plan p) {
        List<Event> fixed = new ArrayList<>();
        for (Event e : p.events()) {
            double width = e.width(), depth = e.depth();
            if (e.kind() == Kind.LAKE_BASIN) {
                for (Event other : p.events(Kind.LAKE_BASIN)) {
                    if (e.id() != other.id()) width = Math.min(width, (e.start().horizontalDistance(other.start()) - 12) * 0.5);
                }
                depth = Math.min(depth, e.start().y() - 8);
            }
            if (e.kind() == Kind.SHORE_ICE) {
                int parent = e.causes().getFirst();
                width = fixed.stream().filter(v -> v.id() == parent).findFirst().orElseThrow().width();
            }
            fixed.add(new Event(e.id(), e.kind(), e.causes(), e.start(), e.end(), width, depth));
        }
        return new Plan(p.key(), p.variant(), p.extreme(), p.latents(), p.heading(), fixed, p.attempts(), true);
    }

    private record Frame(Key key, double angle, double scale, double offsetX, double offsetZ) {
        Point point(double u, double v, double y) {
            return new Point((key.x() + 0.5) * REGION_SIZE + offsetX + scale * (Math.cos(angle) * u - Math.sin(angle) * v), y,
                (key.z() + 0.5) * REGION_SIZE + offsetZ + scale * (Math.sin(angle) * u + Math.cos(angle) * v));
        }
    }

    /** Require an actual exposed inter-lake reach inside the debris footprint. */
    private static boolean canCover(Event a, Event b, Event debris) {
        double length = a.start().horizontalDistance(b.start());
        double start = a.width() * 1.08 / length, end = 1 - b.width() * 1.08 / length;
        if ((end - start) * length < 12) return false;
        for (int i = 2; i <= 8; i++) {
            double t = start + (end - start) * i / 10;
            double x = a.start().x() + (b.start().x() - a.start().x()) * t;
            double z = a.start().z() + (b.start().z() - a.start().z()) * t;
            double dx = debris.end().x() - debris.start().x(), dz = debris.end().z() - debris.start().z();
            double u = clamp(((x - debris.start().x()) * dx + (z - debris.start().z()) * dz) / (dx * dx + dz * dz), 0, 1);
            double distance = Math.hypot(x - debris.start().x() - dx * u, z - debris.start().z() - dz * u);
            if (distance < debris.width() * 0.50) return true;
        }
        return false;
    }

    private static int add(List<Event> events, Kind kind, List<Integer> causes, Point start, Point end, double width, double depth) {
        int id = events.size();
        events.add(new Event(id, kind, causes, start, end, width, depth));
        return id;
    }

    private SplittableRandom random(int x, int z, long salt) {
        return new SplittableRandom(mix(worldSeed ^ x * 0x9E3779B97F4A7C15L ^ z * 0xC2B2AE3D27D4EB4FL ^ salt));
    }

    public static long mix(long v) {
        v = (v ^ (v >>> 30)) * 0xBF58476D1CE4E5B9L;
        v = (v ^ (v >>> 27)) * 0x94D049BB133111EBL;
        return v ^ (v >>> 31);
    }

    private static double clamp(double v, double lo, double hi) { return Math.max(lo, Math.min(hi, v)); }

    public static Family family(String profile) {
        return switch (profile) {
            case "typical_landscape" -> null;
            case "horn_peak" -> Family.HORN;
            case "u_valley" -> Family.VALLEY;
            case "talus_rock_glacier" -> Family.DEBRIS;
            case "ridge_labyrinth" -> Family.RIDGE;
            case "cirque_lake" -> Family.LAKE;
            default -> throw new IllegalArgumentException("Unknown alpine profile: " + profile);
        };
    }
}
