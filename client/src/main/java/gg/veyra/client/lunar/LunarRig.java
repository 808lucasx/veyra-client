package gg.veyra.client.lunar;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The bones and faces of a Lunar model, adapted from the supplied LunarForge cosmetics/gecko/GeoModel.java.
 * Vertices are in blocks in the model's own space. {@link #pose} turns a pose into one matrix per bone.
 */
public final class LunarRig {
    public static final int HEAD = 1, BODY = 2, RIGHT_ARM = 4, LEFT_ARM = 8, RIGHT_LEG = 16, LEFT_LEG = 32;
    static final int MATRIX = 12;
    /** Rotation in radians, position in pixels, scale. */
    static final int CHANNELS = 9;
    private static final float PIXEL = 1 / 16f;
    /** Blocks. */
    private static final float GAP = .0005f;

    private static final String[] ARMOR = {
        "armorHead", "armorBody", "armorRightArm", "armorLeftArm", "armorRightLeg", "armorRightBoot", "armorLeftLeg", "armorLeftBoot",
    };
    private static final int[] ARMOR_PARTS = {HEAD, BODY, RIGHT_ARM, LEFT_ARM, RIGHT_LEG, RIGHT_LEG, LEFT_LEG, LEFT_LEG};

    private static final class Bone {
        final String name;
        final float[] pivot = new float[3], turn = new float[3];
        final List<float[]> quads = new ArrayList<>();
        int parent = -1, model;
        boolean hidden;
        Bone(String name) { this.name = name; }
    }

    private final List<Bone> bones = new ArrayList<>();
    private final List<Map<String, Integer>> models = new ArrayList<>();
    private final boolean tracksLimbs;
    /** The player parts each bone follows, so one arm can be drawn alone. */
    private final int[] follows;

    public final float[] positions, normals, uvs;
    public final int[] vertexBones;
    /** The first {@code faces - skinFaces} faces use the cosmetic's texture, the rest the wearer's skin. */
    public final int faces, skinFaces;

    /**
     * @param geometries one model, or one for each condition of the program
     * @param parents authored parents of bones that were published with another one
     * @param frames how many animation frames the texture stacks
     * @param skinWidth what share of the texture's width stands for the wearer's skin, from its top left corner, or 0
     * @param skinHeight the same for its height
     */
    LunarRig(List<JsonObject> geometries, Map<String, String> parents, int frames, boolean tracksLimbs, float skinWidth, float skinHeight) {
        this.tracksLimbs = tracksLimbs;
        for (int model = 0; model < geometries.size(); model++) read(geometries.get(model), parents, frames, model);
        follows = follows();
        List<float[]> own = new ArrayList<>(), worn = new ArrayList<>();
        List<Integer> ownBones = new ArrayList<>(), wornBones = new ArrayList<>();
        for (int bone = 0; bone < bones.size(); bone++) {
            if (bones.get(bone).hidden) continue;
            for (float[] quad : bones.get(bone).quads) {
                boolean wearer = skinWidth > 0 && onSkin(quad, skinWidth, skinHeight);
                (wearer ? worn : own).add(wearer ? toSkin(quad, skinWidth, skinHeight) : quad);
                (wearer ? wornBones : ownBones).add(bone);
            }
        }
        skinFaces = worn.size();
        own.addAll(worn);
        ownBones.addAll(wornBones);
        faces = own.size();
        positions = new float[faces * 12];
        normals = new float[faces * 12];
        uvs = new float[faces * 8];
        vertexBones = new int[faces * 4];
        for (int face = 0; face < faces; face++) {
            float[] quad = own.get(face);
            for (int corner = 0; corner < 4; corner++) {
                int vertex = face * 4 + corner;
                System.arraycopy(quad, corner * 5, positions, vertex * 3, 3);
                System.arraycopy(quad, corner * 5 + 3, uvs, vertex * 2, 2);
                System.arraycopy(quad, 20, normals, vertex * 3, 3);
                vertexBones[vertex] = ownBones.get(face);
            }
        }
        separate();
    }

    /** A model without bones whose vertices are already where the player part needs them. */
    LunarRig(float[] positions, float[] normals, float[] uvs) {
        tracksLimbs = false;
        Bone bone = new Bone("mesh");
        bones.add(bone);
        models.add(Map.of(bone.name, 0));
        this.positions = positions;
        this.normals = normals;
        this.uvs = uvs;
        faces = positions.length / 12;
        skinFaces = 0;
        vertexBones = new int[faces * 4];
        follows = new int[1];
        separate();
    }

    /**
     * Moves faces that lie back to back a hair apart. Both sides are drawn, so without a gap the shading of the far
     * one shows through in patches.
     */
    private void separate() {
        Map<String, List<Integer>> seen = new HashMap<>();
        for (int face = 0; face < faces; face++) {
            String[] corners = new String[4];
            for (int corner = 0; corner < 4; corner++) {
                int at = (face * 4 + corner) * 3;
                corners[corner] = Math.round(positions[at] * 4096) + "," + Math.round(positions[at + 1] * 4096) + "," + Math.round(positions[at + 2] * 4096);
            }
            Arrays.sort(corners);
            seen.computeIfAbsent(vertexBones[face * 4] + " " + String.join(" ", corners), key -> new ArrayList<>(2)).add(face);
        }
        for (List<Integer> same : seen.values()) {
            for (int face : same) {
                boolean backed = false;
                for (int other : same) {
                    int a = face * 12, b = other * 12;
                    backed |= normals[a] * normals[b] + normals[a + 1] * normals[b + 1] + normals[a + 2] * normals[b + 2] < 0;
                }
                if (!backed) continue;
                for (int i = face * 12; i < face * 12 + 12; i++) positions[i] += normals[i] * GAP;
            }
        }
    }

    private static boolean onSkin(float[] quad, float width, float height) {
        for (int corner = 0; corner < 4; corner++) {
            if (quad[corner * 5 + 3] > width * 1.001f || quad[corner * 5 + 4] > height * 1.001f) return false;
        }
        return true;
    }

    private static float[] toSkin(float[] quad, float width, float height) {
        float[] out = quad.clone();
        for (int corner = 0; corner < 4; corner++) {
            out[corner * 5 + 3] /= width;
            out[corner * 5 + 4] /= height;
        }
        return out;
    }

    public int boneCount() { return bones.size(); }

    int bone(int model, String name) { return models.get(model).getOrDefault(name, -1); }

    float turnOf(int bone, int axis) { return bones.get(bone).turn[axis]; }

    /** The player parts this model has faces on, of which the skin's outer layer would show through. */
    public int covers() {
        int covered = 0;
        if (tracksLimbs) for (int vertex = 0; vertex < vertexBones.length; vertex += 4) covered |= follows[vertexBones[vertex]];
        return covered;
    }

    public boolean onPart(int bone, int part) { return (follows[bone] & part) != 0; }

    private int[] follows() {
        int[] out = new int[bones.size()];
        for (int i = 0; i < out.length; i++) {
            Bone bone = bones.get(i);
            int part = bone.parent < 0 ? 0 : out[bone.parent];
            for (int k = 0; k < ARMOR.length; k++) if (bone.name.equals(ARMOR[k])) part = ARMOR_PARTS[k];
            out[i] = part;
        }
        return out;
    }

    private void read(JsonObject root, Map<String, String> parents, int frames, int model) {
        JsonObject geometry = null;
        float width = 64, height = 64;
        if (root.has("minecraft:geometry")) {
            geometry = root.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject();
            JsonObject description = geometry.getAsJsonObject("description");
            if (description != null) {
                width = number(description, "texture_width", width);
                height = number(description, "texture_height", height);
            }
        } else {
            for (Map.Entry<String, JsonElement> entry : root.entrySet()) {
                if (entry.getKey().startsWith("geometry.") && entry.getValue().isJsonObject()) {
                    geometry = entry.getValue().getAsJsonObject();
                    width = number(geometry, "texturewidth", width);
                    height = number(geometry, "textureheight", height);
                    break;
                }
            }
        }
        if (geometry == null) throw new IllegalArgumentException("No geometry");
        JsonArray list = geometry.getAsJsonArray("bones");
        boolean mounted = false;
        for (JsonElement element : list) mounted |= element.getAsJsonObject().get("name").getAsString().equals("veyra_mount");
        Map<String, JsonObject> authored = new LinkedHashMap<>();
        Map<String, List<String>> children = new HashMap<>();
        Map<String, String> over = new HashMap<>();
        for (JsonElement element : list) {
            JsonObject bone = element.getAsJsonObject();
            String name = plain(bone.get("name").getAsString(), mounted);
            if (mounted && name.equals("veyra_mount")) continue;
            authored.put(name, bone);
            String parent = parents.get(name);
            if (parent == null && bone.has("parent")) parent = plain(bone.get("parent").getAsString(), mounted);
            over.put(name, parent);
        }
        List<String> roots = new ArrayList<>();
        for (String name : authored.keySet()) {
            String parent = over.get(name);
            if (parent == null || !authored.containsKey(parent) || parent.equals(name)) roots.add(name);
            else children.computeIfAbsent(parent, k -> new ArrayList<>()).add(name);
        }
        Map<String, Integer> index = new HashMap<>();
        models.add(index);
        for (String name : roots) add(name, -1, false, authored, children, index, width, height * frames, model);
    }

    private static String plain(String name, boolean mounted) { return mounted && name.startsWith("v_") ? name.substring(2) : name; }

    private void add(String name, int parent, boolean hidden, Map<String, JsonObject> authored, Map<String, List<String>> children,
                     Map<String, Integer> index, float width, float height, int model) {
        JsonObject source = authored.get(name);
        Bone bone = new Bone(name);
        float[] pivot = vector(source, "pivot"), turn = vector(source, "rotation");
        bone.pivot[0] = -pivot[0]; bone.pivot[1] = pivot[1]; bone.pivot[2] = pivot[2];
        bone.turn[0] = radians(-turn[0]); bone.turn[1] = radians(-turn[1]); bone.turn[2] = radians(turn[2]);
        bone.parent = parent;
        bone.model = model;
        bone.hidden = hidden || source.has("neverRender") && source.get("neverRender").getAsBoolean();
        if (source.has("cubes")) {
            boolean mirror = source.has("mirror") && source.get("mirror").getAsBoolean();
            float inflate = number(source, "inflate", 0);
            for (JsonElement cube : source.getAsJsonArray("cubes")) cube(bone.quads, cube.getAsJsonObject(), width, height, mirror, inflate);
        }
        int at = bones.size();
        index.put(name, at);
        bones.add(bone);
        for (String child : children.getOrDefault(name, List.of())) add(child, at, bone.hidden, authored, children, index, width, height, model);
    }

    private static final String[] FACES = {"west", "east", "north", "south", "up", "down"};
    // corners as x, y, z bits of the cube's far side
    private static final int[][] CORNERS = {{3, 2, 0, 1}, {6, 7, 5, 4}, {2, 6, 4, 0}, {7, 3, 1, 5}, {3, 7, 6, 2}, {0, 4, 5, 1}};
    private static final float[][] NORMALS = {{-1, 0, 0}, {1, 0, 0}, {0, 0, -1}, {0, 0, 1}, {0, 1, 0}, {0, -1, 0}};

    private static void cube(List<float[]> quads, JsonObject cube, float width, float height, boolean boneMirror, float boneInflate) {
        float[] origin = vector(cube, "origin"), size = vector(cube, "size");
        float inflate = number(cube, "inflate", boneInflate);
        boolean mirror = cube.has("mirror") ? cube.get("mirror").getAsBoolean() : boneMirror;
        float[] near = {-(origin[0] + size[0]) - inflate, origin[1] - inflate, origin[2] - inflate};
        float[] far = {-origin[0] + inflate, origin[1] + size[1] + inflate, origin[2] + size[2] + inflate};
        float[][] faces = faces(cube.get("uv"), size);
        float[] pivot = vector(cube, "pivot"), turn = vector(cube, "rotation");
        pivot[0] = -pivot[0];
        float[] angles = {radians(-turn[0]), radians(-turn[1]), radians(turn[2])};
        for (int face = 0; face < 6; face++) {
            float[] uv = faces[face];
            if (uv == null) continue;
            float u0 = uv[0] / width, v0 = uv[1] / height, u1 = (uv[0] + uv[2]) / width, v1 = (uv[1] + uv[3]) / height;
            if (mirror) { float swap = u0; u0 = u1; u1 = swap; }
            float[] quad = new float[23];
            for (int corner = 0; corner < 4; corner++) {
                int bits = CORNERS[face][corner];
                float[] point = {(bits & 4) != 0 ? far[0] : near[0], (bits & 2) != 0 ? far[1] : near[1], (bits & 1) != 0 ? far[2] : near[2]};
                rotate(point, pivot, angles);
                for (int axis = 0; axis < 3; axis++) quad[corner * 5 + axis] = point[axis] * PIXEL;
                quad[corner * 5 + 3] = corner == 0 || corner == 3 ? u1 : u0;
                quad[corner * 5 + 4] = corner < 2 ? v0 : v1;
            }
            if (flat(quad)) continue;
            float[] normal = NORMALS[face].clone();
            if (mirror) normal[0] = -normal[0];
            rotate(normal, new float[3], angles);
            System.arraycopy(normal, 0, quad, 20, 3);
            quads.add(quad);
        }
    }

    private static float[][] faces(JsonElement uv, float[] size) {
        float[][] out = new float[6][];
        if (uv == null) return out;
        if (uv.isJsonArray()) {
            float u = uv.getAsJsonArray().get(0).getAsFloat(), v = uv.getAsJsonArray().get(1).getAsFloat();
            float w = (float) Math.floor(size[0]), h = (float) Math.floor(size[1]), d = (float) Math.floor(size[2]);
            out[0] = new float[]{u + d + w, v + d, d, h};
            out[1] = new float[]{u, v + d, d, h};
            out[2] = new float[]{u + d, v + d, w, h};
            out[3] = new float[]{u + d + w + d, v + d, w, h};
            out[4] = new float[]{u + d, v, w, d};
            out[5] = new float[]{u + d + w, v + d, w, -d};
            return out;
        }
        for (int face = 0; face < 6; face++) {
            JsonObject entry = uv.getAsJsonObject().getAsJsonObject(FACES[face]);
            if (entry == null || !entry.has("uv")) continue;
            JsonArray at = entry.getAsJsonArray("uv"), span = entry.getAsJsonArray("uv_size");
            out[face] = new float[]{
                at.get(0).getAsFloat(), at.get(1).getAsFloat(),
                span == null ? 0 : span.get(0).getAsFloat(), span == null ? 0 : span.get(1).getAsFloat(),
            };
        }
        return out;
    }

    private static boolean flat(float[] quad) {
        float ax = quad[5] - quad[0], ay = quad[6] - quad[1], az = quad[7] - quad[2];
        float bx = quad[15] - quad[0], by = quad[16] - quad[1], bz = quad[17] - quad[2];
        float x = ay * bz - az * by, y = az * bx - ax * bz, z = ax * by - ay * bx;
        return x * x + y * y + z * z < 1e-14f;
    }

    private static void rotate(float[] point, float[] pivot, float[] angles) {
        double x = point[0] - pivot[0], y = point[1] - pivot[1], z = point[2] - pivot[2];
        double c = Math.cos(angles[0]), s = Math.sin(angles[0]), t = y * c - z * s;
        z = y * s + z * c;
        y = t;
        c = Math.cos(angles[1]);
        s = Math.sin(angles[1]);
        t = x * c + z * s;
        z = z * c - x * s;
        x = t;
        c = Math.cos(angles[2]);
        s = Math.sin(angles[2]);
        t = x * c - y * s;
        y = x * s + y * c;
        x = t;
        point[0] = (float) (x + pivot[0]);
        point[1] = (float) (y + pivot[1]);
        point[2] = (float) (z + pivot[2]);
    }

    private static float radians(float degrees) { return (float) Math.toRadians(degrees); }

    private static float number(JsonObject from, String key, float fallback) { return from.has(key) ? from.get(key).getAsFloat() : fallback; }

    private static float[] vector(JsonObject from, String key) {
        if (!from.has(key) || !from.get(key).isJsonArray()) return new float[3];
        JsonArray list = from.getAsJsonArray(key);
        return new float[]{list.get(0).getAsFloat(), list.get(1).getAsFloat(), list.get(2).getAsFloat()};
    }

    /** Resets {@code channels} to the model's rest pose. */
    void rest(float[] channels) {
        for (int bone = 0; bone < bones.size(); bone++) {
            int at = bone * CHANNELS;
            System.arraycopy(bones.get(bone).turn, 0, channels, at, 3);
            Arrays.fill(channels, at + 3, at + 6, 0);
            Arrays.fill(channels, at + 6, at + 9, 1);
        }
    }

    /** Writes a row-major 3x4 matrix per bone. Bones of the models that aren't {@code model} get zeros and draw nothing. */
    void pose(float[] channels, int model, float[] base, float[] out, int at) {
        for (int i = 0; i < bones.size(); i++) {
            Bone bone = bones.get(i);
            int to = at + i * MATRIX;
            if (bone.model != model) {
                Arrays.fill(out, to, to + MATRIX, 0);
                continue;
            }
            if (bone.parent < 0) System.arraycopy(base, 0, out, to, MATRIX);
            else System.arraycopy(out, at + bone.parent * MATRIX, out, to, MATRIX);
            int c = i * CHANNELS;
            float px = bone.pivot[0] * PIXEL, py = bone.pivot[1] * PIXEL, pz = bone.pivot[2] * PIXEL;
            translate(out, to, px - channels[c + 3] * PIXEL, py + channels[c + 4] * PIXEL, pz + channels[c + 5] * PIXEL);
            turn(out, to, channels[c], channels[c + 1], channels[c + 2]);
            scale(out, to, channels[c + 6], channels[c + 7], channels[c + 8]);
            translate(out, to, -px, -py, -pz);
        }
    }

    static void translate(float[] m, int at, float x, float y, float z) {
        for (int row = at; row < at + MATRIX; row += 4) m[row + 3] += m[row] * x + m[row + 1] * y + m[row + 2] * z;
    }

    static void scale(float[] m, int at, float x, float y, float z) {
        for (int row = at; row < at + MATRIX; row += 4) {
            m[row] *= x;
            m[row + 1] *= y;
            m[row + 2] *= z;
        }
    }

    /** Around Z, then Y, then X, as ModelRenderer does. */
    static void turn(float[] m, int at, float x, float y, float z) {
        if (z != 0) plane(m, at, 0, 1, z);
        if (y != 0) plane(m, at, 2, 0, y);
        if (x != 0) plane(m, at, 1, 2, x);
    }

    private static void plane(float[] m, int at, int from, int to, float angle) {
        float c = (float) Math.cos(angle), s = (float) Math.sin(angle);
        for (int row = at; row < at + MATRIX; row += 4) {
            float a = m[row + from], b = m[row + to];
            m[row + from] = a * c + b * s;
            m[row + to] = b * c - a * s;
        }
    }

    static void spin(float[] m, float degrees, float x, float y, float z) {
        float length = (float) Math.sqrt(x * x + y * y + z * z);
        if (length == 0) return;
        x /= length;
        y /= length;
        z /= length;
        double angle = Math.toRadians(degrees);
        float c = (float) Math.cos(angle), s = (float) Math.sin(angle), k = 1 - c;
        float[] r = {
            x * x * k + c, x * y * k - z * s, x * z * k + y * s,
            y * x * k + z * s, y * y * k + c, y * z * k - x * s,
            z * x * k - y * s, z * y * k + x * s, z * z * k + c,
        };
        for (int row = 0; row < MATRIX; row += 4) {
            float a = m[row], b = m[row + 1], d = m[row + 2];
            for (int i = 0; i < 3; i++) m[row + i] = a * r[i] + b * r[i + 3] + d * r[i + 6];
        }
    }

    /** Points the bones named like armour at the player's parts, 12 floats each: rest pivot, pivot, rotation, scale. */
    void followArmor(float[] channels, int model, float[] parts, int at) {
        for (int k = 0; k < ARMOR.length; k++) {
            int bone = bone(model, ARMOR[k]);
            if (bone < 0) continue;
            int part = at + ARMOR_INDEX[k] * 12, c = bone * CHANNELS;
            channels[c] = -parts[part + 6];
            channels[c + 1] = -parts[part + 7];
            channels[c + 2] = parts[part + 8];
            channels[c + 3] = parts[part + 3] + ARMOR_X[k];
            channels[c + 4] = ARMOR_Y[k] - parts[part + 4];
            channels[c + 5] = parts[part + 5];
            for (int axis = 0; axis < 3; axis++) channels[c + 6 + axis] *= parts[part + 9 + axis];
        }
    }

    // into CosmeticScene's parts: hat, head, body, right arm, left arm, right leg, left leg, root
    private static final int[] ARMOR_INDEX = {1, 2, 3, 4, 5, 5, 6, 6};
    private static final float[] ARMOR_X = {0, 0, 5, -5, 2, 2, -2, -2}, ARMOR_Y = {0, 0, 2, 2, 12, 12, 12, 12};
}
