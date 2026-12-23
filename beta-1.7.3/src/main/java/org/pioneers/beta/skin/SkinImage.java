package org.pioneers.beta.skin;

import java.awt.image.BufferedImage;

/** Brings a skin to the 64x64 layout the player model is mapped for, as modern Minecraft does. */
public final class SkinImage {
    private SkinImage() {
    }

    public static BufferedImage convert(BufferedImage source) {
        int w = source.getWidth();
        int h = source.getHeight();
        if (w < 64 || h < 32) return null;
        boolean legacy = h * 2 == w;
        BufferedImage out = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        int scale = Math.max(1, w / 64);
        for (int y = 0; y < (legacy ? 32 : 64); y++) {
            for (int x = 0; x < 64; x++) out.setRGB(x, y, source.getRGB(x * scale, Math.min(y * scale, h - 1)));
        }
        if (legacy) {
            // the left leg and arm are the right ones seen in a mirror
            mirror(out, 4, 16, 16, 32, 4, 4);
            mirror(out, 8, 16, 16, 32, 4, 4);
            mirror(out, 0, 20, 24, 32, 4, 12);
            mirror(out, 4, 20, 16, 32, 4, 12);
            mirror(out, 8, 20, 8, 32, 4, 12);
            mirror(out, 12, 20, 16, 32, 4, 12);
            mirror(out, 44, 16, -8, 32, 4, 4);
            mirror(out, 48, 16, -8, 32, 4, 4);
            mirror(out, 40, 20, 0, 32, 4, 12);
            mirror(out, 44, 20, -8, 32, 4, 12);
            mirror(out, 48, 20, -16, 32, 4, 12);
            mirror(out, 52, 20, -8, 32, 4, 12);
            // old skins painted an unused hat solid; it would cover the face
            clearIfSolid(out, 32, 0, 64, 32);
        }
        opaque(out, 0, 0, 32, 16);
        opaque(out, 0, 16, 64, 32);
        opaque(out, 16, 48, 48, 64);
        return out;
    }

    private static void mirror(BufferedImage image, int x, int y, int dx, int dy, int w, int h) {
        for (int i = 0; i < w; i++) {
            for (int j = 0; j < h; j++) image.setRGB(x + dx + (w - 1 - i), y + dy + j, image.getRGB(x + i, y + j));
        }
    }

    private static void clearIfSolid(BufferedImage image, int x1, int y1, int x2, int y2) {
        for (int x = x1; x < x2; x++) {
            for (int y = y1; y < y2; y++) if ((image.getRGB(x, y) >>> 24) < 128) return;
        }
        for (int x = x1; x < x2; x++) {
            for (int y = y1; y < y2; y++) image.setRGB(x, y, image.getRGB(x, y) & 0xFFFFFF);
        }
    }

    private static void opaque(BufferedImage image, int x1, int y1, int x2, int y2) {
        for (int x = x1; x < x2; x++) {
            for (int y = y1; y < y2; y++) image.setRGB(x, y, image.getRGB(x, y) | 0xFF000000);
        }
    }
}
