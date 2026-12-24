package org.pioneers.utility.mc.far;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.pioneers.utility.mc.Utility;

/**
 * Which chunks Voxy has, and how old they are, so that a server never sends them twice. One small file for 32 x 32
 * chunks. Used by one thread only.
 */
final class FarStore {
    private static final int BYTES = 16 + 1024 * 8;

    static final class Region {
        /** Seconds since 1970 on the server's clock, and the server's checksum (0 if the chunk came from the game). */
        final int[] times = new int[1024], hashes = new int[1024];
        private boolean dirty;
        private byte[] pending;
    }

    private final Path folder;
    private final UUID world;
    private final Map<Long, Region> regions = new HashMap<>();

    FarStore(Path folder, UUID world) {
        this.folder = folder;
        this.world = world;
    }

    Region region(int rx, int rz) {
        return regions.computeIfAbsent(key(rx, rz), k -> load(rx, rz));
    }

    void put(int x, int z, int time, int hash) {
        Region r = region(x >> 5, z >> 5);
        int i = (z & 31) << 5 | x & 31;
        r.times[i] = time;
        if (hash != 0) r.hashes[i] = hash;
        r.dirty = true;
    }

    /** The chunk came from the game itself: up to date, but with a checksum nobody knows. */
    void seen(int x, int z, int time) {
        region(x >> 5, z >> 5).hashes[(z & 31) << 5 | x & 31] = 0;
        put(x, z, time, 0);
    }

    /**
     * Writes what was noted before the last call. Voxy writes its own files a little later than it gets the chunks, so
     * after a crash this must rather know too little than too much.
     */
    void flush(boolean all) {
        regions.forEach((key, r) -> {
            byte[] now = r.dirty ? bytes(r) : null;
            r.dirty = false;
            byte[] write = all && now != null ? now : r.pending;
            r.pending = all ? null : now;
            if (write != null) save((int) (key >> 32), (int) (long) key, write);
        });
    }

    private static long key(int rx, int rz) {
        return (long) rx << 32 | rz & 0xffffffffL;
    }

    private Path file(int rx, int rz) {
        return folder.resolve(rx + "." + rz + ".bin");
    }

    private byte[] bytes(Region r) {
        ByteBuffer b = ByteBuffer.allocate(BYTES).putLong(world.getMostSignificantBits()).putLong(world.getLeastSignificantBits());
        for (int t : r.times) b.putInt(t);
        for (int h : r.hashes) b.putInt(h);
        return b.array();
    }

    private void save(int rx, int rz, byte[] data) {
        try {
            Files.createDirectories(folder);
            Path temp = folder.resolve(rx + "." + rz + ".tmp");
            Files.write(temp, data);
            Files.move(temp, file(rx, rz), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            Utility.LOGGER.warn("cannot save the list of far chunks", e);
        }
    }

    private Region load(int rx, int rz) {
        Region r = new Region();
        try {
            ByteBuffer b = ByteBuffer.wrap(Files.readAllBytes(file(rx, rz)));
            // A world that was made anew under the same address has nothing to do with the old one
            if (b.remaining() != BYTES || b.getLong() != world.getMostSignificantBits() || b.getLong() != world.getLeastSignificantBits()) return r;
            for (int i = 0; i < 1024; i++) r.times[i] = b.getInt();
            for (int i = 0; i < 1024; i++) r.hashes[i] = b.getInt();
        } catch (NoSuchFileException e) {
            // nothing from there yet
        } catch (IOException e) {
            Utility.LOGGER.warn("cannot read the list of far chunks", e);
        }
        return r;
    }
}
