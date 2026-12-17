package gg.veyra.client.lunar;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;
import java.util.zip.GZIPInputStream;
import org.joml.Matrix4f;
import org.polyfrost.plusrenderer.Renderer;

/** The particles of a Lunar emote or cosmetic around one player. The schemes are compiled by tools/compile_particles.mjs. */
public final class LunarParticles {
    private static final double TICKS = 20;
    private static final int CATCH_UP = 20;
    /** How large a billboard of size 1 is. */
    private static final float BILLBOARD = 2.25F;
    private static final float CUTOUT = 0.1F;
    private static final String DIRT = "minecraft:textures/blocks/dirt.png";
    private static final String[] GRASS = {
        "minecraft:textures/blocks/grass_top.png", "minecraft:textures/blocks/grass_side.png",
        "minecraft:textures/blocks/grass_side_overlay.png", DIRT,
    };

    /** Where the bones of the player are. */
    public interface Bones {
        /** Sets [into] to the matrix from [bone], as {@link LunarEmote#bone} numbers them, to the world in blocks. */
        void place(int bone, Matrix4f into);
    }

    /** What particles bounce off. */
    public interface World {
        /** Shortens the [motion] of a cube of half size [radius] around a point to where it can go. Returns false if the area isn't loaded. */
        boolean move(double x, double y, double z, double radius, double[] motion);
    }

    /** A texture that quads refer to by its place in {@link #TEXTURES}. */
    public static final class Texture {
        /** As the scheme names it. */
        public final String name;
        /** Whether it is drawn without blending. */
        public final boolean cutout;

        private Texture(String name, boolean cutout) {
            this.name = name;
            this.cutout = cutout;
        }
    }

    public static final List<Texture> TEXTURES = new ArrayList<>();

    private static int texture(String name, boolean cutout) {
        for (int i = 0; i < TEXTURES.size(); i++) if (TEXTURES.get(i).name.equals(name) && TEXTURES.get(i).cutout == cutout) return i;
        TEXTURES.add(new Texture(name, cutout));
        return TEXTURES.size() - 1;
    }

    /** What an emote or cosmetic plays. */
    public static final class Effect {
        private final Part[] parts;
        /** Started anew each tick, next to those that still run. */
        private final Part stream;

        private Effect(Part[] parts, Part stream) {
            this.parts = parts;
            this.stream = stream;
        }
    }

    private static final Map<String, Effect> EFFECTS = new HashMap<>(), EMOTES = new HashMap<>();
    static {
        try (InputStream in = LunarParticles.class.getResourceAsStream("/assets/veyra/lunar/particles.bin")) {
            if (in == null) throw new FileNotFoundException("particles.bin");
            @SuppressWarnings("deprecation")
            JsonObject json = new JsonParser().parse(new InputStreamReader(new GZIPInputStream(in), StandardCharsets.UTF_8)).getAsJsonObject();
            Map<String, ParticleScheme> schemes = new HashMap<>();
            for (Map.Entry<String, JsonElement> e : json.getAsJsonObject("schemes").entrySet()) schemes.put(e.getKey(), new ParticleScheme(e.getValue().getAsJsonObject()));
            for (Map.Entry<String, JsonElement> e : json.getAsJsonObject("effects").entrySet()) {
                List<Part> parts = new ArrayList<>();
                for (JsonElement part : e.getValue().getAsJsonArray()) parts.add(new Part(part.getAsJsonObject(), schemes));
                EFFECTS.put(e.getKey(), new Effect(parts.toArray(new Part[0]), null));
            }
            for (Map.Entry<String, JsonElement> e : json.getAsJsonObject("emotes").entrySet()) {
                JsonObject emote = e.getValue().getAsJsonObject();
                Effect effect = emote.has("effect") ? EFFECTS.get(emote.get("effect").getAsString()) : new Effect(new Part[0], null);
                if (emote.has("stream")) effect = new Effect(effect.parts, new Part(schemes.get(emote.get("stream").getAsString())));
                EMOTES.put(e.getKey(), effect);
            }
        } catch (IOException | RuntimeException e) {
            EFFECTS.clear();
            EMOTES.clear();
            Logger.getLogger("Veyra").warning("Could not read Lunar particles: " + e);
        }
    }

    /** What the emote Lunar calls [name] plays, or null. */
    public static Effect emote(String name) {
        return name == null ? null : EMOTES.get(name);
    }

    /** The effect of a cosmetic, or null. */
    public static Effect effect(String name) {
        return name == null ? null : EFFECTS.get(name);
    }

    /** One emitter or block of an effect and when it is there. */
    private static final class Part {
        final ParticleScheme scheme;
        final int bone, start, end;
        /** In ticks, for a block. */
        final int fadeIn, fadeOut;
        final int texture;
        /** The textures of a block: top, sides, what is drawn over the sides, bottom. Null for an emitter. */
        final int[] faces;
        final Matrix4f transform = new Matrix4f();

        Part(ParticleScheme stream) {
            scheme = stream;
            faces = null;
            texture = texture(scheme.texture, !scheme.blend);
            bone = bone(stream.bone);
            start = fadeIn = fadeOut = 0;
            end = Integer.MAX_VALUE;
        }

        Part(JsonObject json, Map<String, ParticleScheme> schemes) {
            scheme = json.has("scheme") ? schemes.get(json.get("scheme").getAsString()) : null;
            if (scheme == null) {
                texture = -1;
                faces = new int[4];
                boolean grass = json.get("block").getAsString().equals("grass");
                for (int i = 0; i < 4; i++) faces[i] = grass ? texture(GRASS[i], true) : i == 2 ? -1 : texture(DIRT, true);
            } else {
                texture = texture(scheme.texture, !scheme.blend);
                faces = null;
            }
            bone = bone(json.get("bone").getAsString());
            start = json.get("start").getAsInt();
            end = start + json.get("length").getAsInt();
            JsonArray fade = json.getAsJsonArray("fade");
            fadeIn = fade == null ? 0 : fade.get(0).getAsInt();
            fadeOut = fade == null ? 0 : fade.get(1).getAsInt();
            float[] t = vector(json, "translate", 0), r = vector(json, "rotation", 0), s = vector(json, "scale", 1);
            transform.translate(t[0], t[1], t[2])
                .rotateX((float) Math.toRadians(r[0])).rotateY((float) Math.toRadians(r[1])).rotateZ((float) Math.toRadians(r[2]))
                .scale(s[0], s[1], s[2]);
        }

        /** How much of its size it has [time] ticks into the effect. */
        float size(double time) {
            if (time < start + fadeIn) return (float) Math.max(0, (time - start) / fadeIn);
            return time > end - fadeOut ? (float) Math.max(0, (end - time) / fadeOut) : 1;
        }

        private static int bone(String name) {
            int bone = LunarEmote.bone(name);
            if (bone < 0) throw new IllegalArgumentException("No bone " + name);
            return bone;
        }

        private static float[] vector(JsonObject json, String key, float missing) {
            if (!json.has(key)) return new float[]{missing, missing, missing};
            JsonArray array = json.getAsJsonArray(key);
            return new float[]{array.get(0).getAsFloat(), array.get(1).getAsFloat(), array.get(2).getAsFloat()};
        }
    }

    /** A part that is there now. [emitter] is null for a block. */
    private static final class Present {
        final Part part;
        final ParticleEmitter emitter;

        Present(Part part, Bones bones) {
            this.part = part;
            emitter = part.scheme == null ? null : new ParticleEmitter(part.scheme);
            place(bones);
        }

        void place(Bones bones) {
            if (emitter != null) emitter.place(matrix(part, bones));
        }
    }

    private Effect effect;
    /** Per part of the effect, null while it isn't there. */
    private Present[] present = {};
    private final List<Present> streams = new ArrayList<>(), ending = new ArrayList<>();
    private int tick = -1, time;
    private double partial, seconds = Double.NaN;

    private float[] quads = new float[0];
    private int count;
    private boolean mirrored;

    private static final Matrix4f PLACE = new Matrix4f();
    private static final float[] COLOR = new float[4];
    private static final double[] AT = new double[3];

    private static Matrix4f matrix(Part part, Bones bones) {
        bones.place(part.bone, PLACE);
        return PLACE.mul(part.transform);
    }

    /** Whether nothing plays and no particle is left. */
    public boolean finished() {
        return effect == null && ending.isEmpty();
    }

    /**
     * Plays [next] at [ticks], of which one round takes [cycle] unless that is 0.
     * With [restart] its emitters start again each round. [now] is any clock in seconds.
     */
    public void play(Effect next, double ticks, int cycle, boolean restart, double now, Bones bones, World world) {
        seconds = now;
        int at = (int) Math.floor(ticks);
        if (next != effect || at < tick) {
            end();
            effect = next;
            present = new Present[next.parts.length];
            tick = at <= CATCH_UP ? -1 : at - 1;
        }
        if (at - tick > CATCH_UP) tick = at - 1;
        partial = ticks - at;
        for (Present part : present) if (part != null) part.place(bones);
        for (Present stream : streams) stream.place(bones);
        while (tick < at) {
            tick++;
            time = cycle > 0 ? tick % cycle : tick;
            if (restart && time == 0 && tick > 0) stopParts();
            step(bones);
            update(world);
        }
        for (Present part : present) if (part != null && part.emitter != null) part.emitter.pour(partial);
        for (Present stream : streams) stream.emitter.pour(partial);
    }

    /** Lets what is in the air live on once nothing plays any more. */
    public void fade(double now, World world) {
        end();
        if (Double.isNaN(seconds)) seconds = now;
        partial += Math.max(0, Math.min(1, now - seconds)) * TICKS;
        seconds = now;
        for (; partial >= 1; partial--) update(world);
    }

    private void end() {
        stopParts();
        effect = null;
        tick = -1;
    }

    private void stopParts() {
        for (int i = 0; i < present.length; i++) {
            if (present[i] != null) stop(present[i]);
            present[i] = null;
        }
        for (Present stream : streams) stop(stream);
        streams.clear();
    }

    private void stop(Present part) {
        if (part.emitter == null) return;
        part.emitter.end();
        if (!part.emitter.finished()) ending.add(part);
    }

    private void step(Bones bones) {
        for (int i = 0; i < effect.parts.length; i++) {
            Part part = effect.parts[i];
            boolean shown = time >= part.start && time < part.end;
            if (present[i] != null && !shown && present[i].emitter != null) present[i].emitter.end();
            if (present[i] != null && (present[i].emitter == null ? !shown : present[i].emitter.finished())) present[i] = null;
            if (shown && present[i] == null) present[i] = new Present(part, bones);
        }
        if (effect.stream != null && time > 0) streams.add(new Present(effect.stream, bones));
    }

    private void update(World world) {
        for (Present part : present) if (part != null && part.emitter != null) part.emitter.update(world);
        for (Present stream : streams) stream.emitter.update(world);
        for (Iterator<Present> all = ending.iterator(); all.hasNext(); ) {
            Present part = all.next();
            part.emitter.update(world);
            if (part.emitter.finished()) all.remove();
        }
    }

    public float[] quads() {
        return quads;
    }

    public int count() {
        return count;
    }

    /**
     * Builds the quads as {@link Renderer} lays them out, relative to the camera at [x], [y], [z].
     * [view] has its right and up vectors from [right] on. [bones] are only needed while an effect plays.
     * [grass] is the colour of grass. The quads face the camera, unless they are to be drawn [mirrored].
     */
    public void build(double x, double y, double z, float[] view, int right, Bones bones, int grass, boolean mirrored) {
        this.mirrored = mirrored;
        count = 0;
        for (Present part : present) {
            if (part == null) continue;
            if (part.emitter != null) draw(part, x, y, z, view, right);
            else if (bones != null) block(part.part.faces, matrix(part.part, bones).scale(part.part.size(time + partial)), x, y, z, grass);
        }
        for (Present stream : streams) draw(stream, x, y, z, view, right);
        for (Present part : ending) draw(part, x, y, z, view, right);
    }

    private int quad(int texture, boolean emissive, float r, float g, float b, float a) {
        int at = count++ * Renderer.QUAD_FLOATS;
        if (at + Renderer.QUAD_FLOATS > quads.length) quads = Arrays.copyOf(quads, Math.max(64 * Renderer.QUAD_FLOATS, quads.length * 2));
        quads[at + Renderer.QUAD_TEXTURE] = texture;
        quads[at + Renderer.QUAD_BLEND] = 0;
        quads[at + Renderer.QUAD_COLOR] = r;
        quads[at + Renderer.QUAD_COLOR + 1] = g;
        quads[at + Renderer.QUAD_COLOR + 2] = b;
        quads[at + Renderer.QUAD_COLOR + 3] = a;
        quads[at + Renderer.QUAD_FLAGS] = emissive ? Renderer.QUAD_FLAG_EMISSIVE : 0;
        return at + Renderer.QUAD_CORNERS;
    }

    /** Sets a corner of the quad at [quad], of which [index] counts clockwise for the camera. */
    private void corner(int quad, int index, double x, double y, double z, float u, float v) {
        int at = quad + (mirrored ? index : 3 - index) * Renderer.CORNER_FLOATS;
        quads[at] = (float) x;
        quads[at + 1] = (float) y;
        quads[at + 2] = (float) z;
        quads[at + 3] = u;
        quads[at + 4] = v;
    }

    private void draw(Present present, double cameraX, double cameraY, double cameraZ, float[] view, int o) {
        ParticleEmitter emitter = present.emitter;
        ParticleScheme scheme = emitter.scheme;
        Molang.Scope scope = emitter.scope;
        List<ParticleEmitter.Particle> particles = emitter.particles;
        if (particles.isEmpty()) return;
        emitter.variables(partial);
        for (ParticleEmitter.Particle p : particles) {
            emitter.locate(p, p.x, p.y, p.z, AT);
            double dx = AT[0] - cameraX, dy = AT[1] - cameraY, dz = AT[2] - cameraZ;
            p.distance = dx * dx + dy * dy + dz * dz;
        }
        particles.sort((a, b) -> Double.compare(b.distance, a.distance));
        for (ParticleEmitter.Particle p : particles) {
            emitter.variables(p, partial);
            scheme.color(scope, COLOR);
            float width = (float) scheme.width.eval(scope) * BILLBOARD / 2, height = (float) scheme.height.eval(scope) * BILLBOARD / 2;
            if (width == 0 || height == 0 || COLOR[3] <= (scheme.blend ? 0 : CUTOUT)) continue;
            float u = (float) scheme.uv[0].eval(scope), v = (float) scheme.uv[1].eval(scope);
            float uSize = (float) scheme.uvSize[0].eval(scope), vSize = (float) scheme.uvSize[1].eval(scope);
            if (scheme.flipbook) {
                int last = (int) scheme.frames.eval(scope);
                int index = (int) (scheme.stretch ? p.lifetime <= 0 ? 0 : (p.age + partial) / p.lifetime * last : p.seconds(partial) * scheme.fps);
                if (scheme.loop && last != 0) index %= last;
                index = Math.min(index, last);
                u += scheme.stepU * index;
                v += scheme.stepV * index;
            }
            emitter.locate(p, p.oldX + (p.x - p.oldX) * partial, p.oldY + (p.y - p.oldY) * partial, p.oldZ + (p.z - p.oldZ) * partial, AT);
            double x = AT[0] - cameraX, y = AT[1] - cameraY, z = AT[2] - cameraZ;
            double rightX = view[o], rightY = view[o + 1], rightZ = view[o + 2], downX = -view[o + 3], downY = -view[o + 4], downZ = -view[o + 5];
            if (scheme.upright) {
                double level = Math.sqrt(x * x + z * z);
                if (level < 1e-6) continue;
                rightX = -z / level;
                rightY = downX = downZ = 0;
                rightZ = x / level;
                downY = 1;
            }
            double angle = Math.toRadians(p.oldSpin + (p.spin - p.oldSpin) * partial), cos = Math.cos(angle), sin = Math.sin(angle);
            int at = quad(present.part.texture, scheme.emissive, COLOR[0], COLOR[1], COLOR[2], scheme.blend ? COLOR[3] : 1);
            for (int c = 0; c < 4; c++) {
                boolean right = c == 1 || c == 2, down = c >= 2;
                float w = right ? width : -width, h = down ? height : -height;
                double a = w * cos - h * sin, b = w * sin + h * cos;
                corner(at, c, x + rightX * a + downX * b, y + rightY * a + downY * b, z + rightZ * a + downZ * b,
                    (right ? u + uSize : u) / scheme.textureWidth, (down ? v + vSize : v) / scheme.textureHeight);
            }
        }
    }

    /** Where each face of a block looks, where its texture runs to the right and down, and its shade. */
    private static final float[][] FACES = {
        {0, 1, 0, 1, 0, 0, 0, 0, 1, 1}, {0, -1, 0, 1, 0, 0, 0, 0, -1, 0.5F},
        {0, 0, -1, -1, 0, 0, 0, -1, 0, 0.8F}, {0, 0, 1, 1, 0, 0, 0, -1, 0, 0.8F},
        {-1, 0, 0, 0, 0, 1, 0, -1, 0, 0.6F}, {1, 0, 0, 0, 0, -1, 0, -1, 0, 0.6F},
    };

    private void block(int[] textures, Matrix4f m, double cameraX, double cameraY, double cameraZ, int grass) {
        boolean covered = textures[2] >= 0;
        for (int f = 0; f < 6; f++) {
            // not every version tests effects against each other's depth, so only what faces the camera is drawn
            float[] to = FACES[f];
            double nx = m.m00() * to[0] + m.m10() * to[1] + m.m20() * to[2], ny = m.m01() * to[0] + m.m11() * to[1] + m.m21() * to[2];
            double nz = m.m02() * to[0] + m.m12() * to[1] + m.m22() * to[2];
            double x = m.m10() / 2 + nx / 2 + m.m30() - cameraX, y = m.m11() / 2 + ny / 2 + m.m31() - cameraY, z = m.m12() / 2 + nz / 2 + m.m32() - cameraZ;
            if (nx * x + ny * y + nz * z >= 0) continue;
            face(m, FACES[f], textures[f == 0 ? 0 : f == 1 ? 3 : 1], covered && f == 0 ? grass : -1, 0.5F, cameraX, cameraY, cameraZ);
            if (covered && f > 1) face(m, FACES[f], textures[2], grass, 0.5005F, cameraX, cameraY, cameraZ);
        }
    }

    private void face(Matrix4f m, float[] f, int texture, int tint, float depth, double cameraX, double cameraY, double cameraZ) {
        float shade = f[9] / 255;
        int at = quad(texture, false, (tint >> 16 & 255) * shade, (tint >> 8 & 255) * shade, (tint & 255) * shade, 1);
        for (int c = 0; c < 4; c++) {
            float u = c == 1 || c == 2 ? 1 : 0, v = c >= 2 ? 1 : 0;
            float x = f[0] * depth + f[3] * (u - 0.5F) + f[6] * (v - 0.5F);
            float y = 0.5F + f[1] * depth + f[4] * (u - 0.5F) + f[7] * (v - 0.5F);
            float z = f[2] * depth + f[5] * (u - 0.5F) + f[8] * (v - 0.5F);
            corner(at, c, m.m00() * x + m.m10() * y + m.m20() * z + m.m30() - cameraX,
                m.m01() * x + m.m11() * y + m.m21() * z + m.m31() - cameraY,
                m.m02() * x + m.m12() * y + m.m22() * z + m.m32() - cameraZ, u, v);
        }
    }
}
