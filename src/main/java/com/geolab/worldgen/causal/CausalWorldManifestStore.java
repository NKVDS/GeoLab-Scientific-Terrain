package com.geolab.worldgen.causal;

import com.geolab.worldgen.performance.PlanningCancellation;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.*;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import static java.nio.file.StandardOpenOption.*;

/** Exclusive saved-world execution identity. Existing worlds cannot acquire a
 * causal identity from current UI defaults or from an experimental fill flag.
 * The lease is held for the world lifetime, including its final save/drain. */
public final class CausalWorldManifestStore {
    public static final String FILE = "geolab-causal-world.gcw";
    private static final String LOCK = ".geolab-causal-world.lock";
    private CausalWorldManifestStore() { }

    public static final class Lease implements AutoCloseable {
        private final Path directory;
        private final CausalWorldManifest manifest;
        private final FileChannel channel;
        private final FileLock lock;
        private final AtomicBoolean closed = new AtomicBoolean();
        private Lease(Path directory, CausalWorldManifest manifest, FileChannel channel, FileLock lock) {
            this.directory = directory; this.manifest = manifest; this.channel = channel; this.lock = lock;
        }
        public CausalWorldManifest manifest() { requireOpen(); return manifest; }
        public Path directory() { requireOpen(); return directory; }
        public boolean isOpen() { return !closed.get() && lock.isValid(); }
        public void requireMatches(CausalWorldManifest expected) {
            requireOpen();
            if (!manifest.fingerprint().equals(Objects.requireNonNull(expected).fingerprint()))
                throw new IllegalArgumentException("Saved causal world differs from requested execution");
        }
        public void requireOpen() {
            if (!isOpen()) throw new IllegalStateException("Causal world is closed");
        }
        @Override public void close() throws IOException {
            if (!closed.compareAndSet(false, true)) return;
            try { lock.release(); } finally { channel.close(); }
        }
    }

    /** Only an explicitly new isolated world may receive its first manifest. */
    public static Lease createNewWorld(Path directory, CausalWorldManifest manifest) throws IOException {
        Objects.requireNonNull(manifest); PlanningCancellation.checkpoint();
        var owner = acquire(directory, true);
        try {
            if (Files.exists(owner.directory.resolve("level.dat"), LinkOption.NOFOLLOW_LINKS)
                    || Files.exists(owner.directory.resolve("level.dat_old"), LinkOption.NOFOLLOW_LINKS)
                    || Files.exists(owner.directory.resolve(FILE), LinkOption.NOFOLLOW_LINKS))
                throw new FileAlreadyExistsException("New causal identity cannot replace an existing world");
            byte[] bytes = manifest.write();
            Path pending = Files.createTempFile(owner.directory, ".causal-manifest-", ".pending");
            try {
                try (var output = FileChannel.open(pending, WRITE, TRUNCATE_EXISTING)) {
                    ByteBuffer buffer = ByteBuffer.wrap(bytes);
                    while (buffer.hasRemaining()) {
                        PlanningCancellation.checkpoint(); output.write(buffer);
                    }
                    output.force(true);
                }
                PlanningCancellation.checkpoint();
                // The exclusive world lock serializes compliant creators. No replace option is used.
                Files.move(pending, owner.directory.resolve(FILE), StandardCopyOption.ATOMIC_MOVE);
                forceDirectory(owner.directory);
            } finally { Files.deleteIfExists(pending); }
            return new Lease(owner.directory, manifest, owner.channel, owner.lock);
        } catch (Throwable failure) {
            owner.close(failure); throw failure;
        }
    }

    /** The saved input is authoritative. No compile/default supplier is called on reopen. */
    public static Lease openExistingWorld(Path directory) throws IOException {
        PlanningCancellation.checkpoint(); var owner = acquire(directory, false);
        try {
            Path file = owner.directory.resolve(FILE);
            if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS))
                throw new IOException("Saved causal world manifest missing or redirected");
            long length = Files.size(file);
            if (length < 16 || length > CausalWorldManifest.MAX_BYTES)
                throw new IOException("Saved causal manifest exceeds input allowance");
            byte[] bytes;
            try (var input = Files.newInputStream(file, READ, LinkOption.NOFOLLOW_LINKS)) {
                // Bound the read itself, even if a foreign writer grows the file after size admission.
                bytes = input.readNBytes(CausalWorldManifest.MAX_BYTES + 1);
            }
            var manifest = CausalWorldManifest.read(bytes); PlanningCancellation.checkpoint();
            return new Lease(owner.directory, manifest, owner.channel, owner.lock);
        } catch (Throwable failure) {
            owner.close(failure); throw failure;
        }
    }

    public static Lease openExistingWorld(Path directory, CausalWorldManifest expected) throws IOException {
        Objects.requireNonNull(expected); var lease = openExistingWorld(directory);
        try { lease.requireMatches(expected); return lease; }
        catch (Throwable failure) {
            try { lease.close(); } catch (Throwable closing) { failure.addSuppressed(closing); }
            throw failure;
        }
    }

    private record LockOwner(Path directory, FileChannel channel, FileLock lock) {
        void close(Throwable failure) {
            try { lock.release(); } catch (Throwable closing) { failure.addSuppressed(closing); }
            try { channel.close(); } catch (Throwable closing) { failure.addSuppressed(closing); }
        }
    }
    private static LockOwner acquire(Path requested, boolean create) throws IOException {
        Objects.requireNonNull(requested);
        Path directory = requested.toAbsolutePath().normalize();
        if (create) Files.createDirectories(directory);
        if (!Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS) || !directory.equals(directory.toRealPath()))
            throw new IOException("Causal world directory missing or redirected");
        Path lockPath = directory.resolve(LOCK);
        var channel = FileChannel.open(lockPath, CREATE, WRITE, LinkOption.NOFOLLOW_LINKS);
        try {
            var lock = channel.tryLock();
            if (lock == null) throw new IOException("Causal world already has an execution owner");
            return new LockOwner(directory, channel, lock);
        } catch (OverlappingFileLockException busy) {
            channel.close(); throw new IOException("Causal world already has an execution owner", busy);
        } catch (Throwable failure) {
            try { channel.close(); } catch (Throwable closing) { failure.addSuppressed(closing); }
            throw failure;
        }
    }
    private static void forceDirectory(Path directory) throws IOException {
        // POSIX needs the directory entry durably flushed as well as the file contents.
        // Windows does not expose directory FileChannels; its atomic rename is retained.
        if (!System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).startsWith("windows"))
            try (var channel = FileChannel.open(directory, READ)) { channel.force(true); }
    }
}
