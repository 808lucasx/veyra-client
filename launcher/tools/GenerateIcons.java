// Generates the Veyra launcher icon set (original artwork).
// Run from launcher with no arguments to refresh the launcher, client and site.
// To generate only the launcher set and optional backgrounds: java tools/GenerateIcons.java packages/veyra_app/icons packages/veyra_app/assets/backgrounds/Veyra.jpg packages/veyra_app/distribution
import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.*;
import javax.imageio.ImageIO;

public class GenerateIcons {
    // Each contour is shared by the monochrome SVGs and the platform raster icons.
    static final int[][] MARK = {
        {1, 5, 8, 6, 16, 19, 24, 6, 31, 5, 19, 28, 16, 30, 13, 28},
        {16, 1, 18, 5, 21, 7, 18, 9, 16, 13, 14, 9, 11, 7, 14, 5}
    };
    static final int[][] WORD = {
        {0, 0, 6, 0, 11, 13, 16, 0, 22, 0, 14, 20, 8, 20},
        {25, 0, 43, 0, 41, 5, 30, 5, 30, 8, 40, 8, 40, 12, 30, 12, 30, 15, 43, 15, 43, 20, 25, 20},
        {45, 0, 51, 0, 56, 8, 61, 0, 67, 0, 59, 13, 59, 20, 53, 20, 53, 13},
        {70, 0, 85, 0, 89, 4, 89, 10, 85, 14, 89, 20, 82, 20, 78, 14, 75, 14, 75, 20, 70, 20},
        {75, 5, 75, 9, 82, 9, 84, 8, 84, 6, 82, 5},
        {91, 20, 99, 0, 105, 0, 113, 20, 107, 20, 106, 17, 98, 17, 97, 20},
        {100, 12, 104, 12, 102, 6}
    };

    static Path2D shape(int[]... contours) {
        Path2D p = new Path2D.Double(Path2D.WIND_EVEN_ODD);
        for (int[] points : contours) {
            p.moveTo(points[0], points[1]);
            for (int i = 2; i < points.length; i += 2) p.lineTo(points[i], points[i + 1]);
            p.closePath();
        }
        return p;
    }

    static String path(int[][] contours, int dx, int dy) {
        StringBuilder d = new StringBuilder();
        for (int[] points : contours) {
            for (int i = 0; i < points.length; i += 2)
                d.append(i == 0 ? 'M' : 'L').append(points[i] + dx).append(' ').append(points[i + 1] + dy);
            d.append('Z');
        }
        return "<path fill-rule=\"evenodd\" d=\"" + d + "\"/>";
    }

    static void svg(Path file, int w, int h, String viewBox, String fill, String body) throws IOException {
        Files.writeString(file, "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"" + w + "\" height=\"" + h
            + "\" viewBox=\"" + viewBox + "\" fill=\"" + fill + "\">\n  " + body + "\n</svg>\n");
    }

    static Graphics2D smooth(BufferedImage img) {
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        return g;
    }

    static BufferedImage appIcon(int n) {
        BufferedImage img = new BufferedImage(n, n, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = smooth(img);
        g.scale(n / 100.0, n / 100.0);
        Shape tile = new RoundRectangle2D.Double(3, 3, 94, 94, 45, 45);
        g.setPaint(new LinearGradientPaint(22, 2, 72, 98, new float[]{0, .48f, 1},
                new Color[]{new Color(0xAB80FF), new Color(0x7837EB), new Color(0x4213A3)}));
        g.fill(tile);
        if (n >= 32) {
            g.setStroke(new BasicStroke(1.5f));
            g.setPaint(new GradientPaint(50, 3, new Color(0x80FFFFFF, true), 50, 95, new Color(0x18251472, true)));
            g.draw(tile);
        }
        g.translate(10, 11);
        g.scale(2.5, 2.5);
        if (n >= 32) {
            g.translate(0, .8);
            g.setColor(new Color(0x40210771, true));
            g.fill(shape(MARK));
            g.translate(0, -.8);
        }
        g.setColor(Color.WHITE);
        g.fill(shape(MARK));
        if (n >= 32) {
            g.setPaint(new GradientPaint(8, 7, Color.WHITE, 16, 24, new Color(0xCAB9FF)));
            g.fill(shape(new int[]{1, 5, 8, 6, 16, 19, 13, 28}));
        }
        g.dispose();
        return img;
    }

    static BufferedImage mono(int w, int h, int[][] contours, Color fill) {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = smooth(img);
        g.scale(w / (contours == MARK ? 32.0 : 113.0), h / (contours == MARK ? 32.0 : 20.0));
        g.setColor(fill);
        g.fill(shape(contours));
        g.dispose();
        return img;
    }

    static void branding(Path app) throws IOException {
        String mark = path(MARK, 0, 0);
        String word = path(WORD, 0, 0);
        Path assets = app.resolve("assets");
        svg(assets.resolve("logo.svg"), 152, 32, "0 0 152 32", "currentColor", mark + "\n  " + path(WORD, 39, 6));
        svg(assets.resolve("icons/icon-logo.svg"), 80, 80, "0 0 32 32", "currentColor", mark);
        svg(assets.resolve("icons/pixel/icon-logo.svg"), 16, 16, "0 0 16 16", "currentColor",
            "<path d=\"M0 3H4V4H5V6H6V8H7V10H9V8H10V6H11V4H12V3H16V4H15V6H14V8H13V10H12V12H11V14H10V15H6V14H5V12H4V10H3V8H2V6H1V4H0Z"
            + "M7 1H9V2H10V3H11V4H10V5H9V6H7V5H6V4H5V3H6V2H7Z\"/>");

        Path resources = Paths.get("../client/src/main/resources");
        if (Files.isDirectory(resources)) {
            Path root = resources.resolve("assets/veyra");
            ImageIO.write(appIcon(1024), "png", resources.resolve("icon.png").toFile());
            svg(root.resolve("mainmenu/logo.svg"), 144, 144, "0 0 32 32", "white", mark);
            svg(root.resolve("mainmenu/footer-logo.svg"), 25, 25, "0 0 32 32", "white", mark);
            svg(root.resolve("modicons/veyra.svg"), 128, 128, "0 0 32 32", "white", mark);
            svg(root.resolve("brand/veyra.svg"), 113, 20, "0 0 113 20", "white", word);
            for (int size : new int[]{64, 128, 256})
                ImageIO.write(mono(size, size, MARK, Color.WHITE), "png", root.resolve("startup/mark_" + size + ".png").toFile());
            for (int h : new int[]{54, 108, 216})
                ImageIO.write(mono(Math.round(h * 113f / 20), h, WORD, Color.WHITE), "png", root.resolve("startup/word_" + h + ".png").toFile());
        }

        Path site = Paths.get("../website");
        if (Files.isDirectory(site)) {
            svg(site.resolve("assets/mark.svg"), 32, 32, "0 0 32 32", "white", mark);
            svg(site.resolve("favicon.svg"), 32, 32, "0 0 40 40", "white",
                "<defs><linearGradient id=\"v\" x2=\".45\" y2=\"1\"><stop stop-color=\"#ab80ff\"/><stop offset=\"1\" stop-color=\"#5417c9\"/></linearGradient></defs>\n"
                + "  <rect width=\"40\" height=\"40\" rx=\"10\" fill=\"url(#v)\"/>\n  " + path(MARK, 4, 4));
        }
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
        ImageIO.write(mono(64, 64, MARK, Color.BLACK), "png", dir.resolve("tray.png").toFile());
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
        svg(assets.resolve("veyra-mark.svg"), 180, 180, "0 0 32 32", "white", path(MARK, 0, 0));
        if (args.length == 0) branding(dir.getParent());
    }
}
