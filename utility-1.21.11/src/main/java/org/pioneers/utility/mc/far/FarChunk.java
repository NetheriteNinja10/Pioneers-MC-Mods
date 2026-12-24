package org.pioneers.utility.mc.far;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.util.Arrays;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainerFactory;

/** A chunk for Voxy. Light layers that are dark everywhere are null, as Voxy expects it. */
record FarChunk(int x, int z, int time, int hash, LevelChunkSection[] sections, DataLayer[] block, DataLayer[] sky) {
    private static final int LIGHT_FOLLOWS = 16;
    private static final DataLayer[] SAME = new DataLayer[16];

    static {
        for (int i = 1; i < 16; i++) {
            byte[] data = new byte[DataLayer.SIZE];
            Arrays.fill(data, (byte) (i << 4 | i));
            SAME[i] = new DataLayer(data);
        }
    }

    /** From the compressed form: all sections as in a chunk packet, then sky and block light of each. */
    static FarChunk read(int x, int z, int time, int hash, ByteBuf data, PalettedContainerFactory factory, int count) throws DataFormatException {
        FriendlyByteBuf in = new FriendlyByteBuf(Unpooled.wrappedBuffer(inflate(data, 1 << 21)));
        LevelChunkSection[] sections = new LevelChunkSection[count];
        for (int i = 0; i < count; i++) {
            sections[i] = new LevelChunkSection(factory);
            sections[i].read(in);
        }
        DataLayer[] sky = new DataLayer[count], block = new DataLayer[count];
        for (int i = 0; i < count; i++) {
            sky[i] = light(in);
            block[i] = light(in);
        }
        return new FarChunk(x, z, time, hash, sections, block, sky);
    }

    private static DataLayer light(FriendlyByteBuf in) {
        int kind = in.readByte();
        if (kind != LIGHT_FOLLOWS) return SAME[kind & 15];
        byte[] data = new byte[DataLayer.SIZE];
        in.readBytes(data);
        return new DataLayer(data);
    }

    static byte[] inflate(ByteBuf from, int limit) throws DataFormatException {
        byte[] packed = new byte[from.readableBytes()];
        from.readBytes(packed);
        Inflater inflater = new Inflater();
        try {
            inflater.setInput(packed);
            byte[] out = new byte[Math.min(limit, 1 << 16)];
            int n = 0;
            while (true) {
                int got = inflater.inflate(out, n, out.length - n);
                n += got;
                if (inflater.finished()) return Arrays.copyOf(out, n);
                if (n == out.length) {
                    if (n >= limit) throw new DataFormatException("too long");
                    out = Arrays.copyOf(out, Math.min(limit, n * 2));
                } else if (got == 0) throw new DataFormatException("incomplete");
            }
        } finally {
            inflater.end();
        }
    }
}
