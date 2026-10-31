package com.geolab.client;

import com.geolab.GeoLab;
import com.geolab.client.model.ScientificClientLightPayload;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.height.lighting.ScientificBlockLightPipeline;
import io.netty.buffer.Unpooled;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Collections;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderOwner;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.network.protocol.game.ClientboundLightUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundLightUpdatePacketData;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.lighting.LevelLightEngine;

/** Transformed redirects/native apply on allocated-fields fixtures; no live client world. */
public final class ScientificClientLightPayloadRuntimeProbe {
    private static int assertions;
    private ScientificClientLightPayloadRuntimeProbe() {}
    public record Result(int assertions, long fullPacketDataBytes, long capturedDataBytes) {}

    public static Result run() throws Exception {
        if (!Boolean.getBoolean("geolab.tallClientClassProbe"))
            throw new IllegalStateException("Light payload fixture requires isolated client datagen");
        assertions = 0;
        verifyGates();
        for (boolean combined : new boolean[] {false, true}) {
            for (int index : new int[] {0, 1, 256, 513}) {
                for (int state = 0; state < 4; state++) {
                    BitSet dataMask = new BitSet();
                    BitSet emptyMask = new BitSet();
                    if ((state & 1) != 0) dataMask.set(index);
                    if ((state & 2) != 0) emptyMask.set(index);
                    List<byte[]> updates = dataMask.isEmpty() ? List.of() : List.of(full());
                    verifyAction(packetData(dataMask, emptyMask, updates, dataMask, emptyMask, updates), combined, true);
                }
            }
        }
        BitSet mixedMask = new BitSet();
        mixedMask.set(0); mixedMask.set(256); mixedMask.set(513);
        byte[] roof = full();
        for (int i = 0; i < 1024; i++) roof[i] = 0;
        ClientboundLightUpdatePacketData mixed = packetData(mixedMask, new BitSet(),
                List.of(full(), new byte[2048], roof), mixedMask, new BitSet(), List.of(roof, full(), new byte[2048]));
        verifyAction(mixed, false, true);
        verifyAction(mixed, true, true);
        verifyAction(mixed, true, false);
        ScientificClientLightPayload mixedPayload = ScientificClientLightPayload.capture(mixed);
        require(retainedBytes(mixedPayload, forbidden(mixed, null)) == 8192, "Four private mixed/zero arrays retained exactly");

        // The same captured packet remains reusable after queued engine layers are mutated.
        Fixture mutation = fixture(true, true, Level.OVERWORLD);
        mixedPayload.apply(-2, 3, mutation.cache.engine, true, mutation::setSectionDirtyWithNeighbors);
        mutation.cache.engine.layers.get(0).data.set(1, 1, 1, 0);
        mutation.cache.engine.layers.clear(); mutation.events.clear();
        mixedPayload.apply(-2, 3, mutation.cache.engine, true, mutation::setSectionDirtyWithNeighbors);
        require(mutation.cache.engine.layers.get(0).data.get(1, 1, 1) == 15, "Engine write cannot mutate private queued snapshot");

        verifyFifoAndReplacement(roof);
        BitSet all = new BitSet(); all.set(1, 513);
        List<byte[]> fullUpdates = new ArrayList<>();
        for (int i = 0; i < 512; i++) fullUpdates.add(full());
        ClientboundLightUpdatePacketData fullPacket = packetData(all, new BitSet(), fullUpdates, new BitSet(), all, List.of());
        Fixture queued = fixture(true, true, Level.OVERWORLD);
        ClientPacketListener listener = listener(queued);
        Object packet = packet(fullPacket, false);
        redirect(listener, queued, () -> { throw new AssertionError("Native packet action retained"); }, packet, false);
        Runnable action = queue(queued).peekFirst();
        ScientificClientLightPayload payload = capturedPayload(action, listener, forbidden(fullPacket, packet));
        long retained = retainedBytes(payload, forbidden(fullPacket, packet));
        require(retained == 0, "512 FF sections retain no byte arrays before queue consumption");
        require(queue(queued).size() == 1 && queued.events.isEmpty(), "Capture does not apply queued data eagerly");
        GeoLab.LOGGER.info("GEOLAB_CLIENT_LIGHT_PAYLOAD_PROBE_OK assertions={} full_packet_data_bytes={} captured_data_bytes={} "
                        + "both_redirects_invoked=true ordinary_action_identity=true private_payload_graph=true "
                        + "wire_unchanged=true masks_layer_order_rebuild_enable=true fifo=true native_return_hooks=true "
                        + "mixed_roof_packet=true combined_chunk_absent=true scope=allocated_native_classes_fixture "
                        + "synthetic_full_sky_sections=512 full_handler=false live_world=false live_flight=unverified",
                assertions, 512L * 2048, retained);
        return new Result(assertions, 512L * 2048, retained);
    }

    private static void verifyGates() throws Exception {
        ClientboundLightUpdatePacketData data = packetData(new BitSet(), new BitSet(), List.of(), new BitSet(), new BitSet(), List.of());
        for (Fixture level : new Fixture[] {fixture(false, false, Level.OVERWORLD), fixture(false, true, Level.OVERWORLD),
                fixture(true, false, Level.OVERWORLD), fixture(true, true, Level.NETHER)}) {
            require(!ScientificBlockLightPipeline.scientific(level), "Ordinary identity/bounds/dimension gate");
            ClientPacketListener listener = listener(level);
            for (boolean combined : new boolean[] {false, true}) {
                Runnable original = () -> {};
                redirect(listener, level, original, packet(data, combined), combined);
                require(queue(level).removeFirst() == original, "Ordinary redirect retains exact Runnable identity");
            }
        }
        Fixture scientific = fixture(true, true, Level.OVERWORLD);
        require(ScientificBlockLightPipeline.scientific(scientific), "Exact scientific gate admitted");
        BitSet one = new BitSet(); one.set(0);
        ClientboundLightUpdatePacketData malformed = packetData(one, new BitSet(), List.of(new byte[2047]), new BitSet(), new BitSet(), List.of());
        require(ScientificClientLightPayload.capture(malformed) == null, "Malformed payload preserves native deferred validation");
        for (boolean combined : new boolean[] {false, true}) {
            Runnable original = () -> {};
            redirect(listener(scientific), scientific, original, packet(malformed, combined), combined);
            require(queue(scientific).removeFirst() == original, "Malformed redirect retains exact native action");
        }
    }

    private static void verifyAction(ClientboundLightUpdatePacketData data, boolean combined, boolean chunkPresent) throws Exception {
        byte[] before = wire(data);
        ClientboundLightUpdatePacketData oracleData = readData(before);
        Fixture actual = fixture(true, true, Level.OVERWORLD);
        Fixture oracle = fixture(true, true, Level.OVERWORLD);
        if (!chunkPresent) { actual.cache.chunk = null; oracle.cache.chunk = null; }
        ClientPacketListener listener = listener(actual);
        Object packet = packet(data, combined);
        Runnable original = () -> { throw new AssertionError("Scientific redirect used native action"); };
        redirect(listener, actual, original, packet, combined);
        Runnable action = queue(actual).removeFirst();
        require(action != original, "Scientific action replaced");
        Set<Object> forbidden = forbidden(data, packet); forbidden.add(original);
        ScientificClientLightPayload payload = capturedPayload(action, listener, forbidden);
        retainedBytes(payload, forbidden);
        require(Arrays.equals(before, wire(payload.nativeData(-2, 3, actual.cache.engine))),
                "Native consumption data preserves the entire serialized packet");
        require(Arrays.equals(before, wire(data)), "Capture leaves wire payload and masks untouched");
        require(nativeReturns(listener) == 0, "Capture does not notify native RETURN hooks early");
        verifySodiumLightStatus(actual, false);
        action.run();
        require(nativeReturns(listener) == 1, "Scientific queued action must invoke native RETURN hooks exactly once");
        verifySodiumLightStatus(actual, true);
        nativeApply(listener(oracle), oracleData, combined, oracle);
        verifySodiumLightStatus(oracle, true);
        compare(actual, oracle);
    }

    private static int nativeReturns(ClientPacketListener listener) throws Exception {
        Field counter = ClientPacketListener.class.getDeclaredField("geolabqa$nativeLightReturns");
        counter.setAccessible(true);
        return counter.getInt(listener);
    }

    private static void verifyFifoAndReplacement(byte[] roof) throws Exception {
        BitSet mask = new BitSet(); mask.set(256);
        ClientboundLightUpdatePacketData first = packetData(mask, new BitSet(), List.of(full()), new BitSet(), new BitSet(), List.of());
        ClientboundLightUpdatePacketData second = packetData(mask, new BitSet(), List.of(roof), new BitSet(), new BitSet(), List.of());
        Fixture level = fixture(true, true, Level.OVERWORLD);
        ClientPacketListener listener = listener(level);
        redirect(listener, level, () -> {}, packet(first, true), true);
        redirect(listener, level, () -> {}, packet(second, false), false);
        // Source mutation after enqueue cannot affect either queued payload.
        first.getSkyUpdates().get(0)[0] = 0;
        first.getSkyYMask().clear(); second.getSkyUpdates().get(0)[0] = (byte) 0xff;
        queue(level).removeFirst().run();
        require(level.cache.engine.layers.get(0).data.get(0, 0, 0) == 15, "First queued full snapshot survives packet mutation");
        queue(level).removeFirst().run();
        require(level.cache.engine.layers.get(1).data.get(0, 0, 0) == 0, "FIFO shade snapshot follows original full snapshot");
        level.cache.chunk = null;
        redirect(listener, level, () -> {}, packet(second, true), true);
        int before = level.events.size(); queue(level).removeFirst().run();
        require(level.events.subList(before, level.events.size()).stream().noneMatch(e -> e.startsWith("status:") || e.startsWith("range:")),
                "Combined action after unload keeps native absent-chunk branch");
    }

    private static void compare(Fixture actual, Fixture oracle) {
        require(actual.events.equals(oracle.events), "Exact native layer/rebuild/enable/chunk-status sequence");
        require(actual.cache.engine.layers.size() == oracle.cache.engine.layers.size(), "Same mask consumption count");
        for (int i = 0; i < actual.cache.engine.layers.size(); i++) {
            DataLayer a = actual.cache.engine.layers.get(i).data;
            DataLayer b = oracle.cache.engine.layers.get(i).data;
            require(a.isEmpty() == b.isEmpty(), "Native empty classification");
            for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) {
                require(a.get(x, y, z) == b.get(x, y, z), "Full nibble differential");
            }
        }
    }

    private static void nativeApply(ClientPacketListener listener, ClientboundLightUpdatePacketData data, boolean combined, Fixture level) throws Exception {
        Method apply = ClientPacketListener.class.getDeclaredMethod("applyLightData", int.class, int.class,
                ClientboundLightUpdatePacketData.class, boolean.class);
        apply.setAccessible(true); apply.invoke(listener, -2, 3, data, !combined);
        if (combined && level.cache.chunk != null) {
            Method enable = ClientPacketListener.class.getDeclaredMethod("enableChunkLight", LevelChunk.class, int.class, int.class);
            enable.setAccessible(true); enable.invoke(listener, level.cache.chunk, -2, 3);
        }
    }

    private static void redirect(ClientPacketListener listener, Fixture level, Runnable original, Object packet, boolean combined) throws Exception {
        String name = combined ? "geolab$captureCombinedLight" : "geolab$captureStandaloneLight";
        Method found = null;
        for (Method method : ClientPacketListener.class.getDeclaredMethods()) {
            if (method.getName().contains(name) && method.getParameterCount() == 3) found = method;
        }
        require(found != null, "Both redirect methods actually merged into ClientPacketListener");
        found.setAccessible(true); found.invoke(listener, level, original, packet);
    }

    private static ScientificClientLightPayload capturedPayload(Runnable action, Object listener, Set<Object> forbidden) throws Exception {
        ScientificClientLightPayload payload = null;
        for (Field field : action.getClass().getDeclaredFields()) {
            if (Modifier.isStatic(field.getModifiers())) continue;
            field.setAccessible(true); Object value = field.get(action);
            require(!forbidden.contains(value), "Queued lambda cannot reference native action/packet/data/bytes");
            if (value instanceof ScientificClientLightPayload found) payload = found;
            else require(value == listener || value instanceof Integer || value instanceof Boolean, "Lambda capture whitelist");
        }
        require(payload != null, "Lambda directly captures private payload"); return payload;
    }

    private static long retainedBytes(Object root, Set<Object> forbidden) throws Exception {
        Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        Deque<Object> pending = new ArrayDeque<>(); pending.add(root); long bytes = 0;
        while (!pending.isEmpty()) {
            Object node = pending.removeFirst(); if (!seen.add(node)) continue;
            require(!forbidden.contains(node), "Private payload object graph excludes all original packet objects");
            if (node instanceof byte[] array) { bytes += array.length; continue; }
            if (node instanceof Object[] array) { for (Object child : array) if (child != null) pending.add(child); continue; }
            if (node instanceof BitSet) continue;
            for (Class<?> type = node.getClass(); type != Object.class; type = type.getSuperclass()) {
                for (Field field : type.getDeclaredFields()) {
                    if (Modifier.isStatic(field.getModifiers()) || field.getType().isPrimitive()) continue;
                    field.setAccessible(true); Object child = field.get(node); if (child != null) pending.add(child);
                }
            }
        }
        return bytes;
    }

    private static Set<Object> forbidden(ClientboundLightUpdatePacketData data, Object packet) {
        Set<Object> objects = Collections.newSetFromMap(new IdentityHashMap<>());
        objects.add(data); if (packet != null) objects.add(packet);
        objects.add(data.getSkyYMask()); objects.add(data.getBlockYMask());
        objects.add(data.getEmptySkyYMask()); objects.add(data.getEmptyBlockYMask());
        objects.add(data.getSkyUpdates()); objects.add(data.getBlockUpdates());
        objects.addAll(data.getSkyUpdates()); objects.addAll(data.getBlockUpdates()); return objects;
    }

    private static Object packet(ClientboundLightUpdatePacketData data, boolean combined) throws Exception {
        Object packet = combined ? allocate(ClientboundLevelChunkWithLightPacket.class) : allocate(ClientboundLightUpdatePacket.class);
        set(packet, "x", -2); set(packet, "z", 3); set(packet, "lightData", data); return packet;
    }

    private static ClientboundLightUpdatePacketData packetData(BitSet sky, BitSet emptySky, List<byte[]> skyUpdates,
            BitSet block, BitSet emptyBlock, List<byte[]> blockUpdates) throws Exception {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            buffer.writeBitSet(sky); buffer.writeBitSet(block); buffer.writeBitSet(emptySky); buffer.writeBitSet(emptyBlock);
            buffer.writeCollection(skyUpdates, (out, bytes) -> out.writeByteArray(bytes));
            buffer.writeCollection(blockUpdates, (out, bytes) -> out.writeByteArray(bytes));
            return new ClientboundLightUpdatePacketData(buffer, -2, 3);
        } finally { buffer.release(); }
    }

    private static byte[] wire(ClientboundLightUpdatePacketData data) {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        try { data.write(buffer); byte[] bytes = new byte[buffer.readableBytes()]; buffer.getBytes(buffer.readerIndex(), bytes); return bytes; }
        finally { buffer.release(); }
    }
    private static ClientboundLightUpdatePacketData readData(byte[] bytes) {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.wrappedBuffer(bytes));
        try { return new ClientboundLightUpdatePacketData(buffer, -2, 3); } finally { buffer.release(); }
    }
    private static byte[] full() { byte[] bytes = new byte[2048]; Arrays.fill(bytes, (byte) 0xff); return bytes; }
    private static ClientPacketListener listener(Fixture level) throws Exception {
        ClientPacketListener listener = allocate(ClientPacketListener.class); set(listener, "level", level); return listener;
    }
    private static Fixture fixture(boolean identity, boolean tall, ResourceKey<Level> dimension) throws Exception {
        Fixture level = allocate(Fixture.class); level.tall = tall; level.key = dimension;
        level.type = Holder.Reference.createStandAlone(new HolderOwner<DimensionType>() {}, ResourceKey.create(Registries.DIMENSION_TYPE,
                Identifier.fromNamespaceAndPath(identity ? "geolab" : "minecraft", identity ? "scientific_tall_overworld" : "overworld")));
        level.events = new ArrayList<>(); set(level, "lightUpdateQueue", new ArrayDeque<Runnable>());
        level.cache = allocate(Cache.class); level.cache.engine = allocate(Engine.class); level.cache.engine.events = level.events;
        level.cache.engine.layers = new ArrayList<>(); level.cache.chunk = allocate(Chunk.class);
        Section section = allocate(Section.class); Section empty = allocate(Section.class); empty.empty = true;
        level.cache.chunk.sections = new LevelChunkSection[] {section, empty, section};
        initializeSodiumTracker(level);
        return level;
    }
    private static void initializeSodiumTracker(Fixture level) throws Exception {
        Method getter = sodiumTrackerGetter();
        if (getter == null) return;
        Class<?> trackerType = getter.getReturnType();
        require(trackerType.getName().equals("net.caffeinemc.mods.sodium.client.render.chunk.map.ChunkTracker"),
                "Loaded Sodium tracker must match the inspected fixture contract");
        List<Field> fields = Arrays.stream(ClientLevel.class.getDeclaredFields())
                .filter(field -> !Modifier.isStatic(field.getModifiers()) && field.getType() == trackerType).toList();
        require(fields.size() == 1, "Exactly one real Sodium tracker field must be initialized");
        Field field = fields.getFirst();
        field.setAccessible(true);
        require(field.get(level) == null, "Allocated fixture bypasses Sodium field initialization");
        // Unsafe bypasses Sodium's field initializer; restore its real, CPU-only constructor.
        Object tracker = trackerType.getConstructor().newInstance();
        field.set(level, tracker);
        require(getter.invoke(level) == tracker, "Real Sodium accessor returns the fixture-owned tracker");
    }
    private static Method sodiumTrackerGetter() throws NoSuchMethodException {
        try { return ClientLevel.class.getMethod("sodium$getTracker"); }
        catch (NoSuchMethodException absent) { return null; }
    }
    private static void verifySodiumLightStatus(Fixture level, boolean applied) throws Exception {
        Method getter = sodiumTrackerGetter();
        if (getter == null) return;
        Object tracker = getter.invoke(level);
        Field field = tracker.getClass().getDeclaredField("chunkStatus");
        field.setAccessible(true);
        var statuses = (java.util.Map<?, ?>) field.get(tracker);
        Object value = statuses.get(ChunkPos.pack(-2, 3));
        int flags = value == null ? 0 : ((Number) value).intValue();
        require(flags == (applied ? 2 : 0),
                "Real Sodium light RETURN hook records light readiness only after native application");
    }
    @SuppressWarnings("unchecked")
    private static Deque<Runnable> queue(Fixture level) throws Exception {
        Field field = ClientLevel.class.getDeclaredField("lightUpdateQueue"); field.setAccessible(true); return (Deque<Runnable>) field.get(level);
    }
    @SuppressWarnings("unchecked")
    private static <T> T allocate(Class<T> type) throws Exception {
        Field singleton = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe"); singleton.setAccessible(true);
        Object unsafe = singleton.get(null); return (T) unsafe.getClass().getMethod("allocateInstance", Class.class).invoke(unsafe, type);
    }
    private static void set(Object target, String name, Object value) throws Exception {
        for (Class<?> type = target.getClass(); type != null; type = type.getSuperclass()) {
            try { Field field = type.getDeclaredField(name); field.setAccessible(true); field.set(target, value); return; }
            catch (NoSuchFieldException absent) { }
        }
        throw new NoSuchFieldException(name);
    }
    private static void require(boolean condition, String message) {
        assertions++; if (!condition) throw new IllegalStateException(message);
    }
    private record Layer(DataLayer data) {}
    private static final class Engine extends LevelLightEngine {
        private List<String> events; private List<Layer> layers;
        private Engine() { super(null, false, false); throw new AssertionError(); }
        @Override public int getLightSectionCount() { return 514; }
        @Override public int getMinLightSection() { return -129; }
        @Override public void queueSectionData(LightLayer layer, SectionPos pos, DataLayer data) {
            events.add("queue:" + layer + ":" + pos.x() + ":" + pos.y() + ":" + pos.z()); layers.add(new Layer(data));
        }
        @Override public void setLightEnabled(ChunkPos pos, boolean enable) { events.add("enabled:" + pos.x() + ":" + pos.z() + ":" + enable); }
        @Override public void updateSectionStatus(SectionPos pos, boolean empty) { events.add("status:" + pos.y() + ":" + empty); }
    }
    private static final class Cache extends ClientChunkCache {
        private Engine engine; private Chunk chunk;
        private Cache() { super(null, 0); throw new AssertionError(); }
        @Override public LevelLightEngine getLightEngine() { return engine; }
        @Override public LevelChunk getChunk(int x, int z, ChunkStatus status, boolean load) { return chunk; }
    }
    private static final class Chunk extends LevelChunk {
        private LevelChunkSection[] sections;
        private Chunk() { super((Level) null, new ChunkPos(-2, 3)); throw new AssertionError(); }
        @Override public LevelChunkSection[] getSections() { return sections; }
        @Override public ChunkPos getPos() { return new ChunkPos(-2, 3); }
    }
    private static final class Section extends LevelChunkSection {
        private boolean empty;
        private Section() { super((PalettedContainerFactory) null); throw new AssertionError(); }
        @Override public boolean hasOnlyAir() { return empty; }
    }
    private static final class Fixture extends ClientLevel {
        private boolean tall; private ResourceKey<Level> key; private Holder<DimensionType> type;
        private Cache cache; private List<String> events;
        private Fixture() { super(null, null, null, null, 0, 0, null, false, 0L, 0); throw new AssertionError(); }
        @Override public ResourceKey<Level> dimension() { return key; }
        @Override public Holder<DimensionType> dimensionTypeRegistration() { return type; }
        @Override public int getMinY() { return tall ? TallWorldSpec.MIN_Y : -64; }
        @Override public int getHeight() { return tall ? TallWorldSpec.HEIGHT : 384; }
        @Override public ClientChunkCache getChunkSource() { return cache; }
        @Override public void setSectionDirtyWithNeighbors(int x, int y, int z) { events.add("dirty:" + x + ":" + y + ":" + z); }
        @Override public void setSectionRangeDirty(int x0, int y0, int z0, int x1, int y1, int z1) {
            events.add("range:" + x0 + ":" + y0 + ":" + z0 + ":" + x1 + ":" + y1 + ":" + z1);
        }
    }
}
