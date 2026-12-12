import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import javax.imageio.ImageIO;

/**
 * Writes original test bundles for the dev cosmetic check, one per format feature. Their colours say which way each
 * part should face: red is the front, blue the back, yellow the wearer's right and green the wearer's left.
 * Usage: java MakeBundles.java <folder>
 */
public class MakeBundles {
    private static final Color[] SWATCHES = {Color.RED, Color.BLUE, Color.YELLOW, Color.GREEN, Color.WHITE, Color.MAGENTA};

    public static void main(String[] args) throws IOException {
        Path out = Path.of(args[0]);
        hat(out.resolve("obj_hat"));
        wings(out.resolve("obj_wings"));
        glove(out.resolve("obj_glove"));
        cape(out.resolve("meta_cape"));
        states(out.resolve("state_hat"));
        limbs(out.resolve("obj_boots"), 0.12, 0.0, 0.45, true);
        limbs(out.resolve("obj_shoulder"), -0.375, 1.5, 1.8, false);
        sheet(out.resolve("obj_sheet"));
        pet(out.resolve("obj_pet"));
        emote(out.resolve("obj_emote"));
        objStates(out.resolve("obj_states"));
        cubes(out.resolve("geo_pet"), out.resolve("geo_emote"));
        write(out.resolve("obj_broken/model.obj"), "v 0 0 0\nf 1 2 3\n");
        swatches(out.resolve("obj_broken/texture.png"));
    }

    /** A four-sided pyramid, which Bedrock cubes can't make. No layout file, so it uses a Blockbench export's defaults. */
    private static void hat(Path dir) throws IOException {
        StringBuilder obj = new StringBuilder(coordinates());
        double r = 0.35;
        double base = 2.0;
        // Blockbench's north, where a player looks, is -Z, and the wearer's right is +X
        obj.append(point(-r, base, -r)).append(point(r, base, -r)).append(point(r, base, r)).append(point(-r, base, r)).append(point(0, 2.7, 0));
        obj.append("o hat\n").append(face(0, 2, 1, 5)).append(face(1, 4, 3, 5)).append(face(2, 3, 2, 5)).append(face(3, 1, 4, 5));
        obj.append(face(4, 1, 2, 3, 4));
        write(dir.resolve("model.obj"), obj.toString());
        swatches(dir.resolve("texture.png"));
    }

    /** Two triangles on their own bones that flap with the wearer's steps. */
    private static void wings(Path dir) throws IOException {
        StringBuilder obj = new StringBuilder(coordinates());
        obj.append("o right_wing\n").append(point(0.1, 1.4, 0.16)).append(point(1.1, 1.9, 0.16)).append(point(0.1, 0.8, 0.16)).append(face(2, 3, 2, 1));
        obj.append("o left_wing\n").append(point(-0.1, 1.4, 0.16)).append(point(-1.1, 1.9, 0.16)).append(point(-0.1, 0.8, 0.16)).append(face(3, 4, 5, 6));
        write(dir.resolve("model.obj"), obj.toString());
        write(dir.resolve("mesh.json"), """
            {"bones": {"right_wing": {"pivot": [1.6, 20, 2.5]}, "left_wing": {"pivot": [-1.6, 20, 2.5]}}}
            """);
        write(dir.resolve("wings.animation.json"), """
            {"format_version": "1.8.0", "animations": {"animation.wings.walk": {"loop": true, "bones": {
                "right_wing": {"rotation": [0, 0, "50 * math.min(query.modified_move_speed, 1)"]},
                "left_wing": {"rotation": [0, 0, "-50 * math.min(query.modified_move_speed, 1)"]}}}}}
            """);
        swatches(dir.resolve("texture.png"));
    }

    /** A diamond around the right hand. */
    private static void glove(Path dir) throws IOException {
        StringBuilder obj = new StringBuilder(coordinates());
        double x = 0.375;
        double y = 0.8;
        obj.append(point(x, y, -0.3)).append(point(x + 0.3, y, 0)).append(point(x, y, 0.3)).append(point(x - 0.3, y, 0));
        obj.append(point(x, y + 0.3, 0)).append(point(x, y - 0.3, 0));
        int[] ring = {1, 2, 3, 4};
        for (int i = 0; i < 4; i++) {
            int next = ring[(i + 1) % 4];
            obj.append(face(5, next, ring[i], 5)).append(face(4, ring[i], next, 6));
        }
        write(dir.resolve("model.obj"), obj.toString());
        swatches(dir.resolve("texture.png"));
    }

    /** Three numbered frames that play 1, 3, 2, one second each. */
    private static void cape(Path dir) throws IOException {
        BufferedImage sheet = new BufferedImage(64, 96, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = sheet.createGraphics();
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));
        Color[] colors = {new Color(170, 30, 30), new Color(30, 120, 30), new Color(30, 30, 170)};
        for (int i = 0; i < 3; i++) {
            g.setColor(colors[i]);
            g.fillRect(0, i * 32, 64, 32);
            g.setColor(Color.WHITE);
            g.drawString(String.valueOf(i + 1), 3, i * 32 + 13);
        }
        g.dispose();
        png(dir.resolve("cape.png"), sheet);
        write(dir.resolve("cape.png.mcmeta"), """
            {"animation": {"frametime": 20, "width": 64, "height": 32, "frames": [0, 2, 1]}}
            """);
    }

    /** A cube whose place tells the controller's state: above the head, on the left when sneaking, on the right when sprinting. */
    private static void states(Path dir) throws IOException {
        write(dir.resolve("manifest.json"), """
            {"format": 1, "kind": "item", "id": "state_hat", "requires": ["controllers"], "geometry": "hat",
             "textures": [{"id": "hat"}], "animations": ["hat"], "animationControllers": ["hat"],
             "controllers": ["controller.animation.hat.mood"], "attach": {"rig": "player", "bone": "head"}}
            """);
        write(dir.resolve("models/hat.geo.json"), """
            {"format_version": "1.12.0", "minecraft:geometry": [{
             "description": {"identifier": "geometry.hat", "texture_width": 16, "texture_height": 16},
             "bones": [{"name": "cube", "pivot": [0, 34, 0], "cubes": [{"origin": [-2, 34, -2], "size": [4, 4, 4], "uv": [0, 0]}]}]}]}
            """);
        write(dir.resolve("animations/hat.animation.json"), """
            {"format_version": "1.8.0", "animations": {
             "animation.hat.idle": {"loop": true, "animation_length": 1, "bones": {"cube": {"position": [0, 0, 0]}}},
             "animation.hat.sneak": {"loop": true, "animation_length": 1, "bones": {"cube": {"position": [10, -6, 0]}}},
             "animation.hat.sprint": {"loop": true, "animation_length": 1, "bones": {"cube": {"position": [-10, -6, 0]}}}}}
            """);
        write(dir.resolve("animation_controllers/hat.animation_controllers.json"), """
            {"format_version": "1.10.0", "animation_controllers": {"controller.animation.hat.mood": {"initial_state": "idle", "states": {
             "idle": {"animations": ["idle"], "transitions": [{"sneak": "query.is_sneaking"}, {"sprint": "query.is_sprinting"}]},
             "sneak": {"animations": ["sneak"], "transitions": [{"idle": "!query.is_sneaking"}]},
             "sprint": {"animations": ["sprint"], "transitions": [{"idle": "!query.is_sprinting"}]}}}}}
            """);
        BufferedImage texture = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int i = 0; i < 256; i++) texture.setRGB(i % 16, i / 16, (i % 16 + i / 16) % 2 == 0 ? 0xFFFF8800 : 0xFFFFCC66);
        png(dir.resolve("textures/hat.png"), texture);
    }

    /** One object of pyramids at x, and at -x when paired: yellow belongs on the right limb, green on the left. */
    private static void limbs(Path dir, double x, double base, double top, boolean paired) throws IOException {
        StringBuilder obj = new StringBuilder(coordinates()).append("o limbs\n").append(pyramid(x, base, top, 0.17, 0, x > 0 ? 2 : 3));
        if (paired) obj.append(pyramid(-x, base, top, 0.17, 5, x > 0 ? 3 : 2));
        write(dir.resolve("model.obj"), obj.toString());
        swatches(dir.resolve("texture.png"));
    }

    /** A hat whose texture steps through red, green and blue, with a white tip that stays lit at night. */
    private static void sheet(Path dir) throws IOException {
        StringBuilder obj = new StringBuilder("vt 0.25 0.5\nvt 0.75 0.5\n");
        obj.append("o hat\n").append(pyramid(0, 2.0, 2.4, 0.35, 0, 0));
        obj.append("o tip_glow\n").append(pyramid(0, 2.45, 2.8, 0.2, 5, 1));
        write(dir.resolve("model.obj"), obj.toString());
        write(dir.resolve("mesh.json"), "{\"texture_size\": [16, 16]}");
        BufferedImage image = new BufferedImage(16, 48, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        for (int i = 0; i < 3; i++) {
            g.setColor(new Color[] {Color.RED, Color.GREEN, Color.BLUE}[i]);
            g.fillRect(0, i * 16, 8, 16);
            g.setColor(Color.WHITE);
            g.fillRect(8, i * 16, 8, 16);
        }
        g.dispose();
        png(dir.resolve("texture.png"), image);
    }

    /** A pyramid body with a spinning crown, red to the front. Its glow layer lights the yellow side. */
    private static void pet(Path dir) throws IOException {
        StringBuilder obj = new StringBuilder(coordinates());
        obj.append("o body\n").append(pyramid(0, 0, 0.6, 0.3, 0, -1));
        obj.append("o crown\n").append(pyramid(0, 0.7, 0.9, 0.12, 5, 5));
        write(dir.resolve("pet.obj"), obj.toString());
        write(dir.resolve("mesh.json"), "{\"bones\": {\"crown\": {\"pivot\": [0, 11, 0]}}}");
        write(dir.resolve("pet.json"), "{\"archetype\": \"walking\"}");
        write(dir.resolve("pet.animation.json"), """
            {"format_version": "1.8.0", "animations": {"animation.pet.idle": {"loop": true, "animation_length": 2, "bones": {
                "crown": {"rotation": {"0.0": [0, 0, 0], "2.0": [0, 360, 0]}}}}}}
            """);
        swatches(dir.resolve("pet.png"));
        BufferedImage glow = new BufferedImage(64, 16, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = glow.createGraphics();
        g.setColor(Color.YELLOW);
        g.fillRect(16, 0, 8, 16);
        g.dispose();
        png(dir.resolve("pet_glow.png"), glow);
    }

    /** Raises the right arm with a magenta spike in its hand, and shows a white one over the head. */
    private static void emote(Path dir) throws IOException {
        StringBuilder obj = new StringBuilder(coordinates());
        obj.append("o spike\n").append(pyramid(0.375, 0.75, 0.0, 0.12, 0, 5));
        obj.append("o halo\n").append(pyramid(0, 2.3, 2.6, 0.2, 5, 4));
        write(dir.resolve("models/props.obj"), obj.toString());
        write(dir.resolve("mesh.json"), """
            {"bones": {"spike": {"parent": "rightArm", "pivot": [6, 12, 0]}, "halo": {"parent": "head", "pivot": [0, 36, 0]}}}
            """);
        write(dir.resolve("manifest.json"), """
            {"format": 1, "kind": "emote", "id": "obj_emote", "geometry": "props", "textures": [{"id": "props"}], "animations": ["raise"]}
            """);
        write(dir.resolve("animations/raise.animation.json"), """
            {"format_version": "1.8.0", "animations": {"raise": {"loop": true, "animation_length": 2, "bones": {
                "rightArm": {"rotation": [0, 0, 120]}, "halo": {"rotation": {"0.0": [0, 0, 0], "2.0": [0, 360, 0]}}}}}}
            """);
        swatches(dir.resolve("textures/props.png"));
    }

    /** The same pet and emote kinds from Bedrock cubes, which must not change when the OBJ code does. */
    private static void cubes(Path pet, Path emote) throws IOException {
        String geometry = """
            {"format_version": "1.12.0", "minecraft:geometry": [{
             "description": {"identifier": "geometry.cube", "texture_width": 64, "texture_height": 16},
             "bones": [{"name": "cube", %s"pivot": [%d, %d, 0], "cubes": [{"origin": [%d, %d, -2], "size": [4, 4, 4], "uv": {
              "north": {"uv": [0, 0], "uv_size": [8, 8]}, "south": {"uv": [8, 0], "uv_size": [8, 8]},
              "east": {"uv": [24, 0], "uv_size": [8, 8]}, "west": {"uv": [16, 0], "uv_size": [8, 8]}, "up": {"uv": [32, 0], "uv_size": [8, 8]}}}]}]}]}
            """;
        write(pet.resolve("pet.geo.json"), geometry.formatted("", 0, 0, -2, 0));
        write(pet.resolve("pet.json"), "{\"archetype\": \"walking\"}");
        swatches(pet.resolve("pet.png"));
        emote(emote);
        Files.delete(emote.resolve("models/props.obj"));
        Files.delete(emote.resolve("mesh.json"));
        write(emote.resolve("models/props.geo.json"), geometry.formatted("\"parent\": \"rightArm\", ", -6, 12, -8, 6));
    }

    /** state_hat with an OBJ in place of its cube. */

    private static void objStates(Path dir) throws IOException {
        states(dir);
        Files.delete(dir.resolve("models/hat.geo.json"));
        write(dir.resolve("mesh.json"), "{\"bones\": {\"cube\": {}}}");
        write(dir.resolve("models/hat.obj"), "vt 0.5 0.5\no cube\n" + pyramid(0, 2.15, 2.45, 0.15, 0, 0));
    }

    /** Four sides and a base. A negative swatch gives each side the colour of the way it faces. */
    private static String pyramid(double x, double base, double top, double r, int points, int swatch) {
        int a = points + 1, b = points + 2, c = points + 3, d = points + 4, tip = points + 5;
        boolean sides = swatch < 0;
        return point(x - r, base, -r) + point(x + r, base, -r) + point(x + r, base, r) + point(x - r, base, r) + point(x, top, 0)
            + face(sides ? 0 : swatch, b, a, tip) + face(sides ? 1 : swatch, d, c, tip) + face(sides ? 2 : swatch, c, b, tip)
            + face(sides ? 3 : swatch, a, d, tip) + face(sides ? 4 : swatch, a, b, c, d);
    }

    /** One UV per swatch, at its middle. */

    private static String coordinates() {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < SWATCHES.length; i++) out.append(String.format(Locale.ROOT, "vt %.5f 0.5%n", (i * 8 + 4) / 64.0));
        return out.toString();
    }

    private static String point(double x, double y, double z) {
        return String.format(Locale.ROOT, "v %.5f %.5f %.5f%n", x, y, z);
    }

    private static String face(int swatch, int... points) {
        StringBuilder out = new StringBuilder("f");
        for (int point : points) out.append(' ').append(point).append('/').append(swatch + 1);
        return out.append('\n').toString();
    }

    private static void swatches(Path file) throws IOException {
        BufferedImage image = new BufferedImage(64, 16, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        for (int i = 0; i < SWATCHES.length; i++) {
            g.setColor(SWATCHES[i]);
            g.fillRect(i * 8, 0, 8, 16);
        }
        g.dispose();
        png(file, image);
    }

    private static void png(Path file, BufferedImage image) throws IOException {
        Files.createDirectories(file.getParent());
        ImageIO.write(image, "png", file.toFile());
    }

    private static void write(Path file, String text) throws IOException {
        Files.createDirectories(file.getParent());
        Files.writeString(file, text);
    }
}
