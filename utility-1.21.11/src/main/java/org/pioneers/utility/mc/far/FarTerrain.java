package org.pioneers.utility.mc.far;

import io.netty.buffer.Unpooled;
import java.nio.ByteBuffer;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import org.pioneers.utility.mc.Utility;

/**
 * Takes terrain far beyond the render distance from servers with the FarView plugin and gives it to Voxy. Does nothing
 * without Voxy or on other servers. The reach is Voxy's own render distance, up to what the server allows.
 *
 * <p>The messages are described in the plugin's LodStream. The server says when each chunk was last saved, this asks
 * for the ones that are newer than Voxy's copy. Reading chunks and files happens on a thread of its own.
 */
public final class FarTerrain {
    private static final int VERSION = 1;
    private static final int START = 0, OFFER = 1, CHUNK = 2, SAME = 3;
    private static final int WANTED = 0, ACK = 1;
    private static final int PER_TICK = 12;

    private record Note(int x, int z, int time, int hash) {
    }

    /** One START of the server. It ends when the server sends the next, or when the world or the connection does. */
    private static final class Stream {
        final int id, reach;
        final ClientLevel level;
        final PalettedContainerFactory factory;
        final int sections;
        final FarStore store;
        /** What the server's clock said when ours said this. */
        final long serverTime, startedAt = System.nanoTime();
        final ConcurrentLinkedQueue<FarChunk> ready = new ConcurrentLinkedQueue<>();
        volatile boolean ended;
        /** Worked through, but the server does not know yet. */
        int done;
        int taken;
        /** With Voxy, but maybe still in its queue, so not to be relied on yet. */
        final List<Note> unsure = new ArrayList<>();
        final Object voxy = VoxyLink.instance();

        Stream(int id, int reach, ClientLevel level, FarStore store, long serverTime) {
            this.id = id;
            this.reach = reach;
            this.level = level;
            this.factory = level.palettedContainerFactory();
            this.sections = level.getSectionsCount();
            this.store = store;
            this.serverTime = serverTime;
        }

        int now() {
            return (int) (serverTime + TimeUnit.NANOSECONDS.toSeconds(System.nanoTime() - startedAt));
        }
    }

    private static boolean gameKeepsChunks, unknownVoxy;
    private static ScheduledExecutorService worker;
    private static Stream stream;
    private static int told;
    private static int ticks;

    private FarTerrain() {
    }

    public static void register() {
        FabricLoader loader = FabricLoader.getInstance();
        if (!loader.isModLoaded("voxy")) return;
        // With Bobby, Voxy does not take in chunks as they unload
        gameKeepsChunks = loader.isModLoaded("bobby");
        worker = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "Pioneers far chunks");
            t.setDaemon(true);
            t.setPriority(Thread.MIN_PRIORITY);
            return t;
        });
        FarPayload.register();
        ClientPlayNetworking.registerGlobalReceiver(FarPayload.FAR, (payload, context) -> receive(context.client(), payload.data()));
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> told = 0);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(FarTerrain::end));
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
            end();
            worker.shutdown();
            try {
                worker.awaitTermination(3, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (unknownVoxy) return;
            try {
                tick(mc);
            } catch (LinkageError e) {
                unknownVoxy = true;
                stream = null;
                Utility.LOGGER.warn("this version of Voxy is not known, terrain from FarView servers stays off", e);
            }
        });
        // Voxy has just taken in the real chunk
        ClientChunkEvents.CHUNK_UNLOAD.register((level, chunk) -> {
            Stream s = stream;
            if (s == null || s.level != level || gameKeepsChunks) return;
            s.unsure.add(new Note(chunk.getPos().x, chunk.getPos().z, s.now(), 0));
        });
        worker.scheduleWithFixedDelay(() -> {
            Stream s = stream;
            if (s != null) s.store.flush(false);
        }, 30, 30, TimeUnit.SECONDS);
    }

    /** For the test runner and error reports. */
    public static String describe() {
        Stream s = stream;
        return s == null ? "no far terrain" : "far terrain up to " + s.reach + " chunks, " + s.taken + " taken in, " + s.ready.size() + " waiting, "
                + s.unsure.size() + " not certain";
    }

    private static void tick(Minecraft mc) {
        Stream s = stream;
        if (s != null && s.level != mc.level) {
            end();
            s = null;
        }
        if (mc.level == null || mc.player == null) return;
        if (ticks++ % 20 == 0 && ClientPlayNetworking.canSend(FarPayload.HELLO)) {
            int reach = VoxyLink.reach();
            if (reach != told) {
                told = reach;
                send(FarPayload.HELLO, 16, b -> b.writeVarInt(VERSION).writeVarInt(reach));
            }
        }
        if (s == null) return;
        settle(s);
        for (int i = 0; i < PER_TICK && !s.ready.isEmpty() && !VoxyLink.busy(); i++) {
            FarChunk chunk = s.ready.poll();
            if (VoxyLink.give(s.level, chunk)) {
                s.unsure.add(new Note(chunk.x(), chunk.z(), chunk.time(), chunk.hash()));
                s.taken++;
            }
            s.done++;
        }
        if (s.done >= 16 || s.done > 0 && ticks % 5 == 0) {
            int id = s.id, done = s.done;
            s.done = 0;
            send(FarPayload.WANT, 16, b -> b.writeByte(ACK).writeVarInt(id).writeVarInt(done));
        }
    }

    /** Notes the chunks that Voxy has for certain. The others come again another time. */
    private static void settle(Stream s) {
        if (s.unsure.isEmpty()) return;
        if (VoxyLink.instance() != s.voxy) {
            s.unsure.clear();
        } else if (VoxyLink.idle()) {
            List<Note> sure = List.copyOf(s.unsure);
            s.unsure.clear();
            work(s, () -> {
                for (Note n : sure) {
                    if (n.hash != 0) s.store.put(n.x, n.z, n.time, n.hash);
                    else s.store.seen(n.x, n.z, n.time);
                }
            });
        }
    }

    private static void end() {
        Stream s = stream;
        if (s == null) return;
        stream = null;
        s.ended = true;
        s.ready.clear();
        try {
            worker.execute(() -> s.store.flush(true));
        } catch (RejectedExecutionException stopped) {
            // the game is closing and this was done already
        }
    }

    /** Render thread, in the order the server sent it, so the world is the one the server means. */
    private static void receive(Minecraft mc, byte[] data) {
        FriendlyByteBuf in = new FriendlyByteBuf(Unpooled.wrappedBuffer(data));
        int kind = in.readByte(), id = in.readVarInt();
        if (kind == START) {
            end();
            int version = in.readVarInt();
            UUID world = in.readUUID();
            int reach = in.readVarInt();
            long time = in.readLong();
            Path folder = version != VERSION || reach == 0 || mc.level == null ? null : VoxyLink.folder(mc.level);
            if (folder == null) return;
            stream = new Stream(id, reach, mc.level, new FarStore(folder, world), time);
            Utility.LOGGER.info("this server sends terrain up to {} chunks for Voxy", reach);
            return;
        }
        Stream s = stream;
        if (s == null || s.id != id || s.level != mc.level) return;
        work(s, () -> {
            int x = in.readInt(), z = in.readInt();
            switch (kind) {
                case OFFER -> offer(mc, s, x, z, ByteBuffer.wrap(FarChunk.inflate(in, 4096)));
                case CHUNK -> {
                    int time = in.readInt(), hash = in.readInt();
                    FarChunk chunk;
                    try {
                        chunk = FarChunk.read(x, z, time, hash, in, s.factory, s.sections);
                    } catch (Exception e) {
                        mc.execute(() -> s.done++);
                        throw e;
                    }
                    s.ready.add(chunk);
                }
                case SAME -> {
                    s.store.put(x, z, in.readInt(), 0);
                    mc.execute(() -> s.done++);
                }
                default -> { }
            }
        });
    }

    /** Asks for the chunks of a region that are newer than Voxy's. */
    private static void offer(Minecraft mc, Stream s, int rx, int rz, ByteBuffer times) {
        FarStore.Region have = s.store.region(rx, rz);
        long[] want = new long[16];
        FriendlyByteBuf hashes = new FriendlyByteBuf(Unpooled.buffer());
        for (int i = 0; i < 1024; i++) {
            int saved = (times.get(i) & 255) << 24 | (times.get(1024 + i) & 255) << 16 | (times.get(2048 + i) & 255) << 8 | times.get(3072 + i) & 255;
            // 0: not saved yet, the server may make it
            if (have.times[i] != 0 && saved <= have.times[i]) continue;
            want[i >> 6] |= 1L << i;
            hashes.writeInt(have.hashes[i]);
        }
        mc.execute(() -> {
            if (stream != s) return;
            send(FarPayload.WANT, 4300, b -> {
                b.writeByte(WANTED).writeVarInt(s.id).writeInt(rx).writeInt(rz);
                for (long w : want) b.writeLong(w);
                b.writeBytes(hashes);
            });
        });
    }

    private interface Work {
        void run() throws Exception;
    }

    private static void work(Stream s, Work what) {
        try {
            worker.execute(() -> {
                if (s.ended) return;
                try {
                    what.run();
                } catch (Exception e) {
                    Utility.LOGGER.warn("cannot use far terrain from the server", e);
                }
            });
        } catch (RejectedExecutionException stopped) {
            // the game is closing
        }
    }

    private static void send(net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type<FarPayload> type, int size,
                             Consumer<FriendlyByteBuf> what) {
        if (!ClientPlayNetworking.canSend(type)) return;
        FriendlyByteBuf b = new FriendlyByteBuf(Unpooled.buffer(size));
        what.accept(b);
        byte[] data = new byte[b.readableBytes()];
        b.readBytes(data);
        ClientPlayNetworking.send(new FarPayload(type, data));
    }
}
