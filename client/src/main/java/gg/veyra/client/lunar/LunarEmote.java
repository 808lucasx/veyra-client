package gg.veyra.client.lunar;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.logging.Logger;
import java.util.zip.GZIPInputStream;
import org.joml.Matrix4f;

/**
 * An emote of Lunar on its jointed body, whose elbows, knees and waist bend.
 * The bundle of the emote only moves the six rigid parts of the vanilla player.
 * Compiled by tools/compile_emotes.mjs.
 */
public final class LunarEmote {
    public static final int BONE_FLOATS = 12;
    /** The bones that carry what is attached to a part of the player, in the order of LunarRig. */
    public static final int HEAD = 3, CHEST = 2, RIGHT_WRIST = 8, LEFT_WRIST = 5, RIGHT_ANKLE = 11, LEFT_ANKLE = 13;

    private static final int CHANNELS = 9, HEIGHT = 24;
    private static final float STEP = 1 / 20000f, PIXEL = 1 / 16f;
    private static final double FRAMES_PER_SECOND = 20;
    /** Of a prop: its bone, the frame it appears at, the frame of its texture, how many of those there are and the ticks each stays. */
    private static final int PROP_INTS = 5;

    private static final class Library {
        static final Map<String, LunarEmote> EMOTES = new HashMap<>();
        static final Map<String, Integer> BONES = new HashMap<>();
        static int[] parents = {};
        /** In the body, in their parents, and back from the body. */
        static Matrix4f[] binds = {}, rests = {}, inverses = {};
        static Body wide, slim;
        static {
            try (InputStream in = LunarEmote.class.getResourceAsStream("/assets/veyra/lunar/emotes.bin")) {
                if (in == null) throw new FileNotFoundException("emotes.bin");
                Data data = new Data(new GZIPInputStream(in).readAllBytes());
                int bones = data.uint();
                parents = new int[bones];
                binds = new Matrix4f[bones];
                rests = new Matrix4f[bones];
                inverses = new Matrix4f[bones];
                for (int i = 0; i < bones; i++) {
                    BONES.put(new String(data.bytes(data.uint()), StandardCharsets.UTF_8), i);
                    parents[i] = data.uint() - 1;
                    float[] m = new float[16];
                    for (int k = 0; k < 16; k++) m[k] = data.real();
                    Matrix4f rest = new Matrix4f(m[0], m[4], m[8], m[12], m[1], m[5], m[9], m[13], m[2], m[6], m[10], m[14], m[3], m[7], m[11], m[15]);
                    binds[i] = rest;
                    inverses[i] = new Matrix4f(rest).invert();
                    rests[i] = parents[i] < 0 ? rest : new Matrix4f(inverses[parents[i]]).mul(rest);
                }
                wide = new Body(data);
                slim = new Body(data);
                int count = data.uint();
                for (int i = 0; i < count; i++) {
                    byte[] name = data.bytes(data.uint());
                    int duration = data.uint();
                    int flags = data.uint();
                    int[] props = new int[data.uint() * PROP_INTS];
                    for (int k = 0; k < props.length; k++) props[k] = data.uint();
                    EMOTES.put(new String(name, StandardCharsets.UTF_8), new LunarEmote(duration, (flags & 1) != 0, (flags & 2) == 0, props, data.bytes(data.uint())));
                }
            } catch (IOException | RuntimeException e) {
                EMOTES.clear();
                Logger.getLogger("Veyra").warning("Could not read Lunar emotes: " + e);
            }
        }
    }

    private static final class Data {
        final ByteBuffer in;

        Data(byte[] bytes) {
            in = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        }

        int uint() {
            int value = 0;
            for (int shift = 0; ; shift += 7) {
                int next = in.get();
                value |= (next & 127) << shift;
                if (next >= 0) return value;
            }
        }

        int signed() {
            int value = uint();
            return (value & 1) == 0 ? value >>> 1 : -(value >>> 1) - 1;
        }

        float real() {
            return in.getFloat();
        }

        byte[] bytes(int size) {
            byte[] out = new byte[size];
            in.get(out);
            return out;
        }
    }

    /** The mesh of the player, in blocks with Y up and the front at +Z. */
    public static final class Body {
        private final float[] positions, normals, weights;
        private final int[] starts, bones;
        /** Per vertex. */
        public final float[] uvs;
        /** Four vertices per face. */
        public final int[] quads;

        Body(Data data) {
            int vertices = data.uint();
            positions = new float[vertices * 3];
            normals = new float[vertices * 3];
            uvs = new float[vertices * 2];
            starts = new int[vertices + 1];
            int[] boneList = new int[vertices * 4];
            float[] weightList = new float[vertices * 4];
            int at = 0;
            for (int v = 0; v < vertices; v++) {
                for (int i = 0; i < 3; i++) positions[v * 3 + i] = data.real();
                for (int i = 0; i < 2; i++) uvs[v * 2 + i] = data.real();
                for (int i = 0; i < 3; i++) normals[v * 3 + i] = data.real();
                int count = data.uint();
                if (at + count > boneList.length) {
                    boneList = Arrays.copyOf(boneList, boneList.length * 2);
                    weightList = Arrays.copyOf(weightList, weightList.length * 2);
                }
                float total = 0;
                for (int i = 0; i < count; i++) {
                    boneList[at + i] = data.uint();
                    total += weightList[at + i] = data.real();
                }
                for (int i = 0; i < count; i++) weightList[at + i] /= total;
                at += count;
                starts[v + 1] = at;
            }
            bones = Arrays.copyOf(boneList, at);
            weights = Arrays.copyOf(weightList, at);
            quads = new int[data.uint() * 4];
            for (int i = 0; i < quads.length; i++) quads[i] = data.uint();
        }

        public int vertices() {
            return starts.length - 1;
        }

        /** Writes the posed vertices to [points] and [directions], in blocks of the player model with Y down. */
        public void skin(float[] pose, float[] points, float[] directions) {
            for (int v = 0; v < starts.length - 1; v++) {
                float x = positions[v * 3], y = positions[v * 3 + 1], z = positions[v * 3 + 2];
                float nx = normals[v * 3], ny = normals[v * 3 + 1], nz = normals[v * 3 + 2];
                float px = 0, py = 0, pz = 0, dx = 0, dy = 0, dz = 0;
                for (int i = starts[v]; i < starts[v + 1]; i++) {
                    int b = bones[i] * BONE_FLOATS;
                    float w = weights[i];
                    px += w * (pose[b] * x + pose[b + 1] * y + pose[b + 2] * z + pose[b + 3]);
                    py += w * (pose[b + 4] * x + pose[b + 5] * y + pose[b + 6] * z + pose[b + 7]);
                    pz += w * (pose[b + 8] * x + pose[b + 9] * y + pose[b + 10] * z + pose[b + 11]);
                    dx += w * (pose[b] * nx + pose[b + 1] * ny + pose[b + 2] * nz);
                    dy += w * (pose[b + 4] * nx + pose[b + 5] * ny + pose[b + 6] * nz);
                    dz += w * (pose[b + 8] * nx + pose[b + 9] * ny + pose[b + 10] * nz);
                }
                points[v * 3] = px;
                points[v * 3 + 1] = HEIGHT * PIXEL - py;
                points[v * 3 + 2] = -pz;
                float length = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
                float scale = length > 1e-6f ? 1 / length : 0;
                directions[v * 3] = dx * scale;
                directions[v * 3 + 1] = -dy * scale;
                directions[v * 3 + 2] = -dz * scale;
            }
        }
    }

    private final int duration;
    private final boolean looping, cape;
    private final int[] props;
    private byte[] packed;
    /** Per bone and channel: frame, value before and value after of every key. */
    private float[][] tracks;

    private LunarEmote(int duration, boolean looping, boolean cape, int[] props, byte[] packed) {
        this.duration = duration;
        this.looping = looping;
        this.cape = cape;
        this.props = props;
        this.packed = packed;
    }

    /** The emote Lunar calls [name], or null if it has none of that name and length. */
    public static LunarEmote find(String name, float seconds) {
        LunarEmote emote = name == null ? null : Library.EMOTES.get(name);
        return emote != null && Math.abs(emote.duration / FRAMES_PER_SECOND - seconds) < 0.5 / FRAMES_PER_SECOND ? emote : null;
    }

    public static Body body(boolean slim) {
        return slim ? Library.slim : Library.wide;
    }

    /** How long a round takes in ticks. */
    public int duration() {
        return duration;
    }

    public boolean looping() {
        return looping;
    }

    /** Whether the player keeps the cape on. */
    public boolean cape() {
        return cape;
    }

    /** The number of the bone Lunar calls [name], or -1. */
    public static int bone(String name) {
        Integer bone = Library.BONES.get(name);
        return bone == null ? -1 : bone;
    }

    /** Sets [into] to where [bone] is in [pose], in blocks with Y up and the front at +Z. */
    public static Matrix4f bone(float[] pose, int bone, Matrix4f into) {
        int o = bone * BONE_FLOATS;
        into.set(
            pose[o], pose[o + 4], pose[o + 8], 0,
            pose[o + 1], pose[o + 5], pose[o + 9], 0,
            pose[o + 2], pose[o + 6], pose[o + 10], 0,
            pose[o + 3], pose[o + 7], pose[o + 11], 1
        );
        return into.mul(Library.binds[bone]);
    }

    public static int poseFloats() {
        return Library.parents.length * BONE_FLOATS;
    }

    private static final Matrix4f[] WORLD = new Matrix4f[Library.parents.length];
    private static final Matrix4f SKIN = new Matrix4f();
    static {
        for (int i = 0; i < WORLD.length; i++) WORLD[i] = new Matrix4f();
    }

    private float frame(double seconds) {
        double at = Math.max(0, seconds * FRAMES_PER_SECOND);
        return (float) (looping && duration > 0 ? at % duration : Math.min(at, duration));
    }

    /** How many parts the props of the emote have, which its bundle calls prop0, prop1 and so on. */
    public int props() {
        return props.length / PROP_INTS;
    }

    /** Sets [into] to what [pose] does to a part of the props, in blocks with Y up and the front at +Z. False if it is not out [seconds] into the emote. */
    public boolean prop(int part, double seconds, float[] pose, Matrix4f into) {
        int p = part * PROP_INTS, o = props[p] * BONE_FLOATS;
        float frame = frame(seconds);
        if (frame < props[p + 1] || (int) (frame / props[p + 4]) % props[p + 3] != props[p + 2]) return false;
        into.set(
            pose[o], pose[o + 4], pose[o + 8], 0,
            pose[o + 1], pose[o + 5], pose[o + 9], 0,
            pose[o + 2], pose[o + 6], pose[o + 10], 0,
            pose[o + 3], pose[o + 7], pose[o + 11], 1
        );
        return true;
    }

    /** Writes what each bone does to the resting body [seconds] into the emote. */
    public void pose(double seconds, float[] out) {
        float[][] tracks = tracks();
        float frame = frame(seconds);
        for (int bone = 0; bone < Library.parents.length; bone++) {
            Matrix4f world = WORLD[bone];
            int parent = Library.parents[bone], c = bone * CHANNELS;
            if (parent < 0) world.set(Library.rests[bone]);
            else world.set(WORLD[parent]).mul(Library.rests[bone]);
            world.translate(value(tracks[c], frame, 0), value(tracks[c + 1], frame, 0), value(tracks[c + 2], frame, 0))
                .rotateZ(value(tracks[c + 5], frame, 0)).rotateY(value(tracks[c + 4], frame, 0)).rotateX(value(tracks[c + 3], frame, 0))
                .scale(value(tracks[c + 6], frame, 1), value(tracks[c + 7], frame, 1), value(tracks[c + 8], frame, 1));
            Matrix4f m = world.mul(Library.inverses[bone], SKIN);
            int o = bone * BONE_FLOATS;
            out[o] = m.m00();
            out[o + 1] = m.m10();
            out[o + 2] = m.m20();
            out[o + 3] = m.m30();
            out[o + 4] = m.m01();
            out[o + 5] = m.m11();
            out[o + 6] = m.m21();
            out[o + 7] = m.m31();
            out[o + 8] = m.m02();
            out[o + 9] = m.m12();
            out[o + 10] = m.m22();
            out[o + 11] = m.m32();
        }
    }

    /** The matrix of a part of the player model that rests at [x], [y], [z] pixels and is fixed to [bone]. */
    public static Matrix4f part(float[] pose, int bone, float x, float y, float z, Matrix4f into) {
        int o = bone * BONE_FLOATS;
        into.set(
            pose[o], -pose[o + 4], -pose[o + 8], 0,
            -pose[o + 1], pose[o + 5], pose[o + 9], 0,
            -pose[o + 2], pose[o + 6], pose[o + 10], 0,
            pose[o + 1] * HEIGHT + pose[o + 3] * 16, HEIGHT - pose[o + 5] * HEIGHT - pose[o + 7] * 16, -pose[o + 9] * HEIGHT - pose[o + 11] * 16, 1
        );
        return into.translate(x, y, z);
    }

    private float[][] tracks() {
        if (tracks != null) return tracks;
        Data data = new Data(packed);
        float[][] read = new float[Library.parents.length * CHANNELS][];
        for (int i = 0; i < read.length; i++) {
            float[] track = new float[data.uint() * 3];
            int frame = 0, value = 0;
            for (int k = 0; k < track.length; k += 3) {
                int step = data.uint();
                track[k] = frame += step >>> 1;
                track[k + 1] = (value += data.signed()) * STEP;
                if ((step & 1) != 0) value += data.signed();
                track[k + 2] = value * STEP;
            }
            read[i] = track;
        }
        packed = null;
        return tracks = read;
    }

    private static float value(float[] track, float frame, float missing) {
        if (track.length == 0) return missing;
        int low = 0, high = track.length / 3 - 1;
        if (frame >= track[high * 3]) return track[high * 3 + 2];
        while (high - low > 1) {
            int middle = (low + high) >>> 1;
            if (track[middle * 3] <= frame) low = middle;
            else high = middle;
        }
        float from = track[low * 3 + 2], to = track[high * 3 + 1];
        return from + (to - from) * (frame - track[low * 3]) / (track[high * 3] - track[low * 3]);
    }
}
