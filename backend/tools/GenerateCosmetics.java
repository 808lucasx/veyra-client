// Generates Veyra's original cape textures and the cosmetics catalog.
// Usage (JDK 17+, from backend/):  java tools/GenerateCosmetics.java static
// Output is deterministic, so re-running only changes files when a design changes.

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;

public class GenerateCosmetics {
    /** Pixels per texel of the vanilla 64x32 cape layout. */
    static final int SCALE = 4;

    record Cape(String id, String name, int[] gradient, boolean diagonal, int mark) {}

    static final List<Cape> CAPES = List.of(
        new Cape("veyra_classic", "Veyra Classic", new int[]{0x7C3AED, 0xA78BFA}, false, 0xF4F4F5),
        new Cape("veyra_midnight", "Midnight", new int[]{0x101016, 0x2E1065}, false, 0xA78BFA),
        new Cape("veyra_aurora", "Aurora", new int[]{0x14B8A6, 0x7C3AED, 0xEC4899}, true, 0xF4F4F5),
        new Cape("veyra_ember", "Ember", new int[]{0x7F1D1D, 0xEA580C, 0xFBBF24}, false, 0x101016),
        new Cape("veyra_frost", "Frost", new int[]{0xE0F2FE, 0x38BDF8}, false, 0x1E3A8A),
        new Cape("veyra_verdant", "Verdant", new int[]{0x052E16, 0x16A34A, 0x86EFAC}, true, 0xF4F4F5),
        new Cape("veyra_sunset", "Sunset", new int[]{0xF97316, 0xDB2777, 0x4C1D95}, false, 0xF4F4F5),
        new Cape("veyra_mono", "Monochrome", new int[]{0x0A0A0A, 0x52525B}, true, 0xFAFAFA)
    );

    public static void main(String[] args) throws Exception {
        Path out = Path.of(args.length > 0 ? args[0] : "static");
        Path capes = Files.createDirectories(out.resolve("cosmetics/capes"));
        List<String> entries = new ArrayList<>();
        for (Cape cape : CAPES) {
            byte[] png = encode(render(cape));
            Files.write(capes.resolve(cape.id + ".png"), png);
            Files.write(capes.resolve(cape.id + "_preview.png"), encode(preview(cape)));
            entries.add(String.format(
                "    {\"id\": \"%s\", \"slot\": \"cape\", \"name\": \"%s\", \"asset\": \"cosmetics/capes/%s.png\", \"preview\": \"cosmetics/capes/%s_preview.png\", \"sha1\": \"%s\"}",
                cape.id, cape.name, cape.id, cape.id, sha1(png)));
        }
        String catalog = "{\n  \"revision\": 1,\n  \"cosmetics\": [\n" + String.join(",\n", entries) + "\n  ]\n}\n";
        Files.writeString(out.resolve("cosmetics/catalog.json"), catalog);
        System.out.println("wrote " + CAPES.size() + " capes");
    }

    static BufferedImage render(Cape cape) {
        BufferedImage img = new BufferedImage(64 * SCALE, 32 * SCALE, BufferedImage.TYPE_INT_ARGB);
        // Cape box: outer face (1,1) 10x16, inner (12,1), sides (0,1)/(11,1), top (1,0), bottom (11,0).
        fillRegion(img, cape, 0, 0, 22, 17, true);
        // Elytra (22,0) 24x22 reuses the cape design.
        fillRegion(img, cape, 22, 0, 24, 22, false);
        return img;
    }

    /** The outer face alone (what other players see), for launcher and UI previews. */
    static BufferedImage preview(Cape cape) {
        BufferedImage tex = render(cape);
        BufferedImage face = tex.getSubimage(SCALE, SCALE, 10 * SCALE, 16 * SCALE);
        int up = 4; // nearest-neighbour upscale keeps edges crisp in the launcher
        BufferedImage out = new BufferedImage(face.getWidth() * up, face.getHeight() * up, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < out.getHeight(); y++)
            for (int x = 0; x < out.getWidth(); x++)
                out.setRGB(x, y, face.getRGB(x / up, y / up));
        return out;
    }

    static void fillRegion(BufferedImage img, Cape cape, int rx, int ry, int rw, int rh, boolean isCape) {
        for (int py = ry * SCALE; py < (ry + rh) * SCALE; py++) {
            for (int px = rx * SCALE; px < (rx + rw) * SCALE; px++) {
                double tx = px / (double) SCALE, ty = py / (double) SCALE;
                // Map each texel to local coordinates of the face it belongs to.
                double u, v;
                if (isCape && tx >= 1 && tx < 11 && ty >= 1) { u = (tx - 1) / 10; v = (ty - 1) / 16; }
                else if (isCape && tx >= 12 && tx < 22 && ty >= 1) { u = 1 - (tx - 12) / 10; v = (ty - 1) / 16; }
                else if (isCape) { u = 0.5; v = Math.max(0, (ty - 1) / 16); }
                else { u = (tx - rx) / rw; v = (ty - ry) / rh; }
                int color = gradient(cape, u, v);
                boolean outerFace = isCape && tx >= 1 && tx < 11 && ty >= 1;
                if (outerFace) color = blend(color, cape.mark, markCoverage(u, v));
                img.setRGB(px, py, 0xFF000000 | color);
            }
        }
    }

    static int gradient(Cape cape, double u, double v) {
        double t = cape.diagonal ? (u * 0.4 + v * 0.6) : v;
        int[] g = cape.gradient;
        double scaled = Math.min(t, 0.9999) * (g.length - 1);
        int i = (int) scaled;
        return lerp(g[i], g[i + 1], scaled - i);
    }

    /** Anti-aliased "V" chevron in the upper half of the outer face. */
    static double markCoverage(double u, double v) {
        double x = u * 10, y = v * 16;
        double d = Math.min(segment(x, y, 2.6, 3.5, 5, 9.5), segment(x, y, 7.4, 3.5, 5, 9.5));
        double halfWidth = 0.6;
        return Math.max(0, Math.min(1, (halfWidth - d) * SCALE + 0.5));
    }

    static double segment(double px, double py, double ax, double ay, double bx, double by) {
        double dx = bx - ax, dy = by - ay;
        double t = Math.max(0, Math.min(1, ((px - ax) * dx + (py - ay) * dy) / (dx * dx + dy * dy)));
        return Math.hypot(px - (ax + t * dx), py - (ay + t * dy));
    }

    static int lerp(int a, int b, double t) {
        int r = (int) Math.round(((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
        int g = (int) Math.round(((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
        int bl = (int) Math.round((a & 255) * (1 - t) + (b & 255) * t);
        return (r << 16) | (g << 8) | bl;
    }

    static int blend(int base, int over, double alpha) {
        return alpha <= 0 ? base : lerp(base, over, alpha);
    }

    static byte[] encode(BufferedImage img) throws Exception {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        ImageIO.write(img, "png", buf);
        return buf.toByteArray();
    }

    static String sha1(byte[] data) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(data));
    }
}
