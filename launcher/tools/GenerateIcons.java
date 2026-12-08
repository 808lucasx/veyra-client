// Generates the Veyra launcher icon set (original artwork).
// Usage: java tools/GenerateIcons.java packages/veyra_app/icons packages/veyra_app/assets/backgrounds/Veyra.jpg packages/veyra_app/distribution
import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.*;
import javax.imageio.ImageIO;

public class GenerateIcons {
    static final Color PRIMARY = new Color(0xA78BFA), ACCENT = new Color(0x7C3AED);

    /** The Veyra mark in a 26x26 box: chevron plus a diamond above it. */
    static Shape mark() {
        Path2D p = new Path2D.Double();
        p.moveTo(0, 6); p.lineTo(7, 6); p.lineTo(13, 19); p.lineTo(19, 6); p.lineTo(26, 6);
        p.lineTo(16.5, 26); p.lineTo(9.5, 26); p.closePath();
        p.moveTo(10, 2.5); p.lineTo(13, 0); p.lineTo(16, 2.5); p.lineTo(13, 5); p.closePath();
        return p;
    }

    static Graphics2D smooth(BufferedImage img) {
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        return g;
    }

    static void drawMark(Graphics2D g, double size, double cx, double cy, Paint paint) {
        double s = size / 26.0;
        AffineTransform t = new AffineTransform();
        t.translate(cx - 13 * s, cy - 13 * s);
        t.scale(s, s);
        g.setPaint(paint);
        g.fill(t.createTransformedShape(mark()));
    }

    static BufferedImage appIcon(int n) {
        BufferedImage img = new BufferedImage(n, n, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = smooth(img);
        double pad = n * 0.06, side = n - 2 * pad, r = side * 0.45;
        g.setPaint(new GradientPaint((float) pad, (float) pad, PRIMARY, (float) (n - pad), (float) (n - pad), ACCENT));
        g.fill(new RoundRectangle2D.Double(pad, pad, side, side, r, r));
        drawMark(g, side * 0.56, n / 2.0, n / 2.0 + side * 0.01, Color.WHITE);
        g.dispose();
        return img;
    }

    static BufferedImage tray(int n) {
        BufferedImage img = new BufferedImage(n, n, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = smooth(img);
        drawMark(g, n * 0.8, n / 2.0, n / 2.0, Color.BLACK);
        g.dispose();
        return img;
    }

    static byte[] png(BufferedImage img) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }

    static void ico(Path file, int... sizes) throws IOException {
        byte[][] data = new byte[sizes.length][];
        for (int i = 0; i < sizes.length; i++) data[i] = png(appIcon(sizes[i]));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        DataOutputStream d = new DataOutputStream(out);
        d.writeShort(0); d.writeShort(Short.reverseBytes((short) 1)); d.writeShort(Short.reverseBytes((short) sizes.length));
        int offset = 6 + 16 * sizes.length;
        for (int i = 0; i < sizes.length; i++) {
            int s = sizes[i] >= 256 ? 0 : sizes[i];
            d.writeByte(s); d.writeByte(s); d.writeByte(0); d.writeByte(0);
            d.writeShort(Short.reverseBytes((short) 1)); d.writeShort(Short.reverseBytes((short) 32));
            d.writeInt(Integer.reverseBytes(data[i].length)); d.writeInt(Integer.reverseBytes(offset));
            offset += data[i].length;
        }
        for (byte[] b : data) d.write(b);
        Files.write(file, out.toByteArray());
    }

    static void icns(Path file) throws IOException {
        String[] types = {"ic11", "ic12", "ic07", "ic13", "ic08", "ic14", "ic09", "ic10"};
        int[] sizes = {32, 64, 128, 256, 256, 512, 512, 1024};
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        DataOutputStream d = new DataOutputStream(body);
        for (int i = 0; i < types.length; i++) {
            byte[] b = png(appIcon(sizes[i]));
            d.writeBytes(types[i]); d.writeInt(b.length + 8); d.write(b);
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        DataOutputStream o = new DataOutputStream(out);
        o.writeBytes("icns"); o.writeInt(body.size() + 8); o.write(body.toByteArray());
        Files.write(file, out.toByteArray());
    }

    static BufferedImage background(int w, int h) {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = smooth(img);
        g.setPaint(new GradientPaint(0, 0, new Color(0x101016), w, h, new Color(0x1A1030)));
        g.fillRect(0, 0, w, h);
        float[] stops = {0f, 1f};
        Object[][] glows = {{0.78, 0.28, 0.55, new Color(124, 58, 237, 150)}, {0.18, 0.85, 0.45, new Color(167, 139, 250, 90)}, {0.5, 0.5, 0.8, new Color(76, 29, 149, 70)}};
        for (Object[] glow : glows) {
            double cx = (double) glow[0] * w, cy = (double) glow[1] * h, r = (double) glow[2] * w;
            Color c = (Color) glow[3];
            g.setPaint(new RadialGradientPaint(new Point2D.Double(cx, cy), (float) r, stops, new Color[] {c, new Color(c.getRed(), c.getGreen(), c.getBlue(), 0)}));
            g.fill(new Rectangle2D.Double(0, 0, w, h));
        }
        for (int i = 0; i < 7; i++) {
            double size = h * (0.35 + i * 0.22);
            g.setStroke(new BasicStroke((float) (h * 0.004)));
            g.setColor(new Color(167, 139, 250, Math.max(8, 46 - i * 6)));
            double s = size / 26.0, x = w * 0.72 - 13 * s, y = h * 0.42 - 13 * s;
            Path2D v = new Path2D.Double();
            v.moveTo(x, y + 6 * s); v.lineTo(x + 13 * s, y + 26 * s); v.lineTo(x + 26 * s, y + 6 * s);
            g.draw(v);
        }
        g.dispose();
        return img;
    }

    public static void main(String[] args) throws IOException {
        Path dir = Paths.get(args.length > 0 ? args[0] : "packages/veyra_app/icons");
        int[][] pngs = {{32, 0}, {64, 0}, {128, 0}, {256, 1}, {512, 0}};
        for (int[] p : pngs) {
            String name = p[1] == 1 ? "128x128@2x.png" : p[0] + "x" + p[0] + ".png";
            ImageIO.write(appIcon(p[0]), "png", dir.resolve(name).toFile());
        }
        ImageIO.write(appIcon(512), "png", dir.resolve("icon.png").toFile());
        ImageIO.write(appIcon(50), "png", dir.resolve("StoreLogo.png").toFile());
        ImageIO.write(tray(64), "png", dir.resolve("tray.png").toFile());
        ico(dir.resolve("icon.ico"), 16, 24, 32, 48, 64, 128, 256);
        icns(dir.resolve("icon.icns"));
        if (args.length > 1) ImageIO.write(background(1920, 1080), "jpg", Paths.get(args[1]).toFile());
        if (args.length > 2) {
            Path dist = Paths.get(args[2]);
            ImageIO.write(background(600, 400), "png", dist.resolve("dmg-background.png").toFile());
            ImageIO.write(background(1200, 800), "png", dist.resolve("dmg-background@2x.png").toFile());
            ImageIO.write(background(600, 400), "tiff", dist.resolve("dmg-background.tiff").toFile());
        }
        Path assets = dir.resolve("Veyra.icon/Assets");
        Files.createDirectories(assets);
        Files.writeString(assets.resolve("veyra-mark.svg"),
            "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 26 26\"><path fill=\"#FFFFFF\" d=\""
            + "M0 6H7L13 19L19 6H26L16.5 26H9.5Z M10 2.5L13 0L16 2.5L13 5Z\"/></svg>\n");
    }
}
