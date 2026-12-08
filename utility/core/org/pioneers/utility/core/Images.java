package org.pioneers.utility.core;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import org.w3c.dom.Node;

/** PNG, JPG and animated GIF into full ARGB frames. */
public final class Images {
    public record Frame(int[] argb, int millis) {
    }

    public record Animation(int width, int height, List<Frame> frames) {
        public int frameAt(long millis) {
            long total = 0;
            for (Frame f : frames) total += f.millis;
            long t = total == 0 ? 0 : Math.floorMod(millis, total);
            for (int i = 0; i < frames.size(); i++) {
                t -= frames.get(i).millis;
                if (t < 0) return i;
            }
            return 0;
        }
    }

    private static final int MAX_SIDE = 512, MAX_FRAMES = 200;

    private Images() {
    }

    public static Animation load(Path file) throws IOException {
        return load(file, MAX_SIDE, MAX_FRAMES, Long.MAX_VALUE);
    }

    /** Shrinks to fit maxSide, and further if all frames together would pass budget pixels. */
    public static Animation load(Path file, int maxSide, int maxFrames, long budget) throws IOException {
        if (Files.size(file) > 32L << 20) throw new IOException("image larger than 32 MB");
        try (ImageInputStream in = ImageIO.createImageInputStream(file.toFile())) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) throw new IOException("not a PNG, JPG or GIF");
            ImageReader reader = readers.next();
            try {
                reader.setInput(in);
                boolean gif = reader.getFormatName().equalsIgnoreCase("gif");
                int width = reader.getWidth(0), height = reader.getHeight(0);
                if (gif && reader.getStreamMetadata() != null) {
                    Node screen = child(reader.getStreamMetadata().getAsTree("javax_imageio_gif_stream_1.0"),
                            "LogicalScreenDescriptor");
                    if (screen != null) {
                        width = Math.max(width, number(screen, "logicalScreenWidth"));
                        height = Math.max(height, number(screen, "logicalScreenHeight"));
                    }
                }
                if ((long) width * height > 4096L * 4096L) throw new IOException("image dimensions too large");
                int count = gif ? Math.min(reader.getNumImages(true), maxFrames) : 1;
                float shrink = Math.min(1f, maxSide / (float) Math.max(width, height));
                shrink = (float) Math.min(shrink, Math.sqrt(budget / ((double) width * height * count)));
                int w = Math.max(1, Math.round(width * shrink)), h = Math.max(1, Math.round(height * shrink));
                BufferedImage canvas = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
                List<Frame> frames = new ArrayList<>();
                for (int i = 0; i < count; i++) {
                    BufferedImage image = reader.read(i);
                    int left = 0, top = 0, delay = 100;
                    String disposal = "none";
                    if (gif) {
                        Node tree = reader.getImageMetadata(i).getAsTree("javax_imageio_gif_image_1.0");
                        Node at = child(tree, "ImageDescriptor");
                        Node control = child(tree, "GraphicControlExtension");
                        if (at != null) {
                            left = number(at, "imageLeftPosition");
                            top = number(at, "imageTopPosition");
                        }
                        if (control != null) {
                            int hundredths = number(control, "delayTime");
                            delay = hundredths <= 1 ? 100 : hundredths * 10;
                            disposal = control.getAttributes().getNamedItem("disposalMethod").getNodeValue();
                        }
                    }
                    int[] before = disposal.equals("restoreToPrevious")
                            ? canvas.getRGB(0, 0, width, height, null, 0, width) : null;
                    Graphics2D g = canvas.createGraphics();
                    g.drawImage(image, left, top, null);
                    g.dispose();
                    frames.add(new Frame(scaled(canvas, w, h), delay));
                    if (disposal.equals("restoreToBackgroundColor")) {
                        Graphics2D clear = canvas.createGraphics();
                        clear.setBackground(new java.awt.Color(0, 0, 0, 0));
                        clear.clearRect(left, top, image.getWidth(), image.getHeight());
                        clear.dispose();
                    } else if (before != null) {
                        canvas.setRGB(0, 0, width, height, before, 0, width);
                    }
                }
                return new Animation(w, h, frames);
            } finally {
                reader.dispose();
            }
        }
    }

    private static int[] scaled(BufferedImage source, int w, int h) {
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.drawImage(source, 0, 0, w, h, null);
        g.dispose();
        return out.getRGB(0, 0, w, h, null, 0, w);
    }

    private static Node child(Node node, String name) {
        for (Node n = node.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (n.getNodeName().equals(name)) return n;
        }
        return null;
    }

    private static int number(Node node, String attribute) {
        return Integer.parseInt(node.getAttributes().getNamedItem(attribute).getNodeValue());
    }
}
