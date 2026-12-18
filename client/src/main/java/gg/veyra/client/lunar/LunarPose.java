package gg.veyra.client.lunar;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Logger;
import java.util.zip.GZIPInputStream;

/**
 * Draws a cosmetic from its original Lunar definition: which player part it hangs from, its steps, controllers and bones.
 * The math follows the supplied LunarForge cosmetics/render/GeckoCosmetics.java, with state crossfades added.
 *
 * {@link #sample} advances a wearer and writes the pose into their input row, {@link #matrices} places that pose on the player.
 */
public final class LunarPose {
    /** Bits of the armour a wearer has on. */
    public static final int HELMET = 1, CHESTPLATE = 2, LEGGINGS = 4, BOOTS = 8;
    /** Added to the armour bits to draw only what is on one arm, for first person. */
    public static final int ONLY_RIGHT_ARM = 16, ONLY_LEFT_ARM = 32;

    private static final String ROOT = "/assets/veyra/lunar/";
    private static final int MATRIX = LunarRig.MATRIX, CHANNELS = LunarRig.CHANNELS;
    private static final int PART_FLOATS = 12;
    // CosmeticScene's order of player parts
    private static final int HEAD = 1, BODY = 2, RIGHT_ARM = 3, LEFT_ARM = 4, RIGHT_LEG = 5, LEFT_LEG = 6, PLAYER_ROOT = 7;
    private static final float SKIN_SIZE = 64;
    private static final double TICK = 0.05, FRAMES_PER_SECOND = 60;

    private static final class Library {
        static final Map<String, byte[]> PROGRAMS = new HashMap<>();
        static Molang.Expr constants = Molang.ZERO;
        static {
            try (DataInputStream in = new DataInputStream(resource("controllers.bin"))) {
                Molang.loadFunctions(text("functions.molang"));
                constants = Molang.compile(text("constants.molang"));
                byte[] key = new byte[32];
                while (in.available() > 0) {
                    in.readFully(key);
                    StringBuilder hash = new StringBuilder(64);
                    for (byte b : key) hash.append(Character.forDigit((b & 255) >> 4, 16)).append(Character.forDigit(b & 15, 16));
                    int size = in.readInt();
                    if (size <= 0 || size > 2000000) throw new IOException("Invalid animation record");
                    byte[] data = new byte[size];
                    in.readFully(data);
                    PROGRAMS.put(hash.toString(), data);
                }
            } catch (IOException | RuntimeException e) {
                PROGRAMS.clear();
                Logger.getLogger("Veyra").warning("Could not read Lunar animations: " + e);
            }
        }

        private static InputStream resource(String name) throws IOException {
            InputStream in = LunarPose.class.getResourceAsStream(ROOT + name);
            if (in == null) throw new FileNotFoundException(name);
            return new BufferedInputStream(in);
        }

        private static String text(String name) throws IOException {
            try (InputStream in = resource(name)) {
                return new String(in.readAllBytes(), StandardCharsets.UTF_8);
            }
        }
    }

    /** The program of the bundle with this SHA-256, or null if it isn't a Lunar cosmetic. */
    public static LunarPose find(String hash) throws IOException {
        if (hash == null) return null;
        byte[] data = Library.PROGRAMS.get(hash.replace("sha256:", "").toLowerCase(Locale.ROOT));
        if (data == null) return null;
        try (Reader reader = new InputStreamReader(new GZIPInputStream(new ByteArrayInputStream(data)), StandardCharsets.UTF_8)) {
            return new LunarPose(JsonParser.parseReader(reader).getAsJsonObject());
        }
    }

    private static final class State {
        final Molang.Expr condition;
        final GeoAnimation clip;
        final double fade;
        final String easing;

        State(JsonObject from, Map<String, GeoAnimation> clips) {
            clip = clips.get(from.get("anim").getAsString());
            condition = from.has("plays_when") ? Molang.compile(from.get("plays_when").getAsString()) : Molang.constant(1);
            fade = from.has("ticks") ? from.get("ticks").getAsDouble() * TICK : 0;
            easing = from.has("easing") ? from.get("easing").getAsString() : null;
        }
    }

    private static final class Step {
        final char kind;
        final int armor;
        final float x, y, z, angle;

        Step(JsonArray from) {
            kind = from.get(0).getAsString().charAt(0);
            armor = switch (from.get(1).getAsString()) {
                case "helmet" -> HELMET;
                case "chestplate" -> CHESTPLATE;
                case "leggings" -> LEGGINGS;
                case "boots" -> BOOTS;
                default -> 0;
            };
            x = from.get(2).getAsFloat();
            y = from.get(3).getAsFloat();
            z = from.get(4).getAsFloat();
            angle = from.get(5).getAsFloat();
        }

        boolean appliesTo(int worn) { return armor == 0 || (worn & armor) != 0; }

        void apply(float[] m) {
            if (kind == 't') LunarRig.translate(m, 0, x, y, z);
            else if (kind == 's') LunarRig.scale(m, 0, x, y, z);
            else if (kind == 'r') LunarRig.spin(m, angle, x, y, z);
        }
    }

    private final List<List<State>> controllers = new ArrayList<>();
    private final List<Molang.Expr> modelConditions = new ArrayList<>();
    private final List<JsonObject> authored = new ArrayList<>();
    private final Map<String, String> parents = new HashMap<>();
    private final Map<String, Double> options = new HashMap<>();
    /** What particles the cosmetic plays, or null. */
    public final LunarParticles.Effect particles;
    private final Step[] steps;
    private final int part;
    private final boolean mesh, followsArmor, chestplateOffset;
    private final float lift;
    private final float[][] placements = new float[16][];

    /** Seconds of its longest clip, or 0 if it doesn't move. */
    public final float duration;
    public final boolean animated;
    /** Whether part of the texture stands for the wearer's own skin. */
    public final boolean wearsSkin;
    public final boolean shownInEmotes, hiddenByArmor, emissive;
    /** Whether it is worn in place of a cape. */
    public final boolean replacesCape;
    /** Whether the definition asks for it to be drawn on first-person arms, or asks for it not to be. */
    public final boolean firstPerson, thirdPersonOnly;
    /** Body parts, as {@link LunarRig} bits, that the definition hides from the player model. */
    public final int hides;

    private LunarRig rig;
    private int covers;
    private float[] scratch = new float[0];
    private final float[] base = new float[MATRIX];
    private final Map<String, Integer> queryIndex = new HashMap<>();
    private boolean reported;

    private final Map<Long, Player> players = new LinkedHashMap<>(16, .75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<Long, Player> entry) { return size() > 128; }
    };

    public LunarPose(JsonObject program) {
        Map<String, GeoAnimation> clips = GeoAnimation.parse(program);
        float longest = 0;
        boolean moves = false;
        for (JsonElement list : program.getAsJsonArray("controllers")) {
            List<State> states = new ArrayList<>();
            for (JsonElement item : list.getAsJsonArray()) {
                if (!item.getAsJsonObject().has("anim")) continue;
                State state = new State(item.getAsJsonObject(), clips);
                states.add(state);
                if (state.clip == null) continue;
                longest = Math.max(longest, (float) state.clip.length);
                moves |= !state.clip.bones.isEmpty();
            }
            controllers.add(states);
        }
        duration = longest;
        animated = moves;
        if (program.has("models")) {
            for (JsonElement model : program.getAsJsonArray("models")) {
                authored.add(model.getAsJsonObject().getAsJsonObject("geometry"));
                modelConditions.add(Molang.compile(model.getAsJsonObject().get("when").getAsString()));
            }
        }
        if (program.has("parents")) program.getAsJsonObject("parents").entrySet().forEach(e -> parents.put(e.getKey(), e.getValue().getAsString()));
        options.put("option.size", 5d);
        if (program.has("options")) program.getAsJsonObject("options").entrySet().forEach(e -> options.put(e.getKey(), e.getValue().getAsDouble()));
        JsonArray list = program.has("steps") ? program.getAsJsonArray("steps") : new JsonArray();
        steps = new Step[list.size()];
        for (int i = 0; i < steps.length; i++) steps[i] = new Step(list.get(i).getAsJsonArray());
        part = switch (program.has("attached") ? program.get("attached").getAsString() : "NONE") {
            case "HEAD" -> HEAD;
            case "SHOULDER" -> BODY;
            case "RIGHT_ARM" -> RIGHT_ARM;
            case "LEFT_ARM" -> LEFT_ARM;
            case "RIGHT_LEG" -> RIGHT_LEG;
            case "LEFT_LEG" -> LEFT_LEG;
            default -> -1;
        };
        followsArmor = part < 0;
        mesh = flag(program, "mesh", false);
        chestplateOffset = flag(program, "chestplate_offset", false);
        wearsSkin = flag(program, "skin", false);
        shownInEmotes = flag(program, "emote", true);
        hiddenByArmor = flag(program, "hidden_by_armor", false);
        replacesCape = !flag(program, "cape", true);
        particles = program.has("particles") ? LunarParticles.effect(program.get("particles").getAsString()) : null;
        emissive = flag(program, "emissive", false);
        thirdPersonOnly = program.has("first_person") && program.get("first_person").getAsString().equals("NONE");
        firstPerson = program.has("first_person") && !thirdPersonOnly;
        lift = program.has("lift") ? program.get("lift").getAsFloat() : 1.51f;
        int hidden = 0;
        if (program.has("hide")) for (JsonElement name : program.getAsJsonArray("hide")) hidden |= switch (name.getAsString()) {
            case "head" -> LunarRig.HEAD;
            case "body" -> LunarRig.BODY;
            case "right_arm" -> LunarRig.RIGHT_ARM;
            case "left_arm" -> LunarRig.LEFT_ARM;
            case "right_leg" -> LunarRig.RIGHT_LEG;
            case "left_leg" -> LunarRig.LEFT_LEG;
            default -> 0;
        };
        hides = hidden;
    }

    private static boolean flag(JsonObject from, String key, boolean fallback) { return from.has(key) ? from.get(key).getAsBoolean() : fallback; }

    /**
     * Builds the model, from the bundle's geometry unless the program has the authored one.
     *
     * @param frames how many animation frames the texture stacks
     * @param width of the texture in pixels, as {@code height} is of all its frames
     * @param queries what {@link #sample} gets in a row, in order
     */
    public LunarRig shape(String geometry, int frames, int width, int height, String[] queries) {
        List<JsonObject> models = authored.isEmpty() ? List.of(JsonParser.parseString(geometry).getAsJsonObject()) : authored;
        float skinWidth = wearsSkin && width > 0 ? Math.min(1, SKIN_SIZE / width) : 0, skinHeight = height > 0 ? Math.min(1, SKIN_SIZE / height) : 1;
        return bind(new LunarRig(models, parents, frames, followsArmor, skinWidth, skinHeight), queries);
    }

    /** Builds a model without bones. Vertices are in blocks, in the space of the part it hangs from. */
    public LunarRig shape(float[] positions, float[] normals, float[] uvs, String[] queries) {
        return bind(new LunarRig(positions, normals, uvs), queries);
    }

    private LunarRig bind(LunarRig built, String[] queries) {
        rig = built;
        covers = built.covers();
        scratch = new float[built.boneCount() * CHANNELS];
        players.clear();
        queryIndex.clear();
        for (int i = 0; i < queries.length; i++) queryIndex.put(queries[i], i);
        return built;
    }

    /** Body parts, as {@link LunarRig} bits, whose outer skin layer is under this. */
    public int covers() { return covers; }

    /** Whether it is a plain mesh instead of a Bedrock model. */
    public boolean isMesh() { return mesh; }

    /** Floats {@link #sample} writes: the chosen model, then each bone's rotation, position and scale. */
    public int poseFloats() { return 1 + rig.boneCount() * CHANNELS; }

    /** Whether armour on the part this hangs from hides it. */
    public boolean hiddenBy(int armor) { return hiddenByArmor && (armor & (part == HEAD ? HELMET : CHESTPLATE)) != 0; }

    /** Whether it has anything to draw on this arm in first person. */
    public boolean onArm(boolean right) {
        if (part >= 0) return part == (right ? RIGHT_ARM : LEFT_ARM);
        int side = right ? LunarRig.RIGHT_ARM : LunarRig.LEFT_ARM;
        for (int vertex = 0; vertex < rig.vertexBones.length; vertex += 4) if (rig.onPart(rig.vertexBones[vertex], side)) return true;
        return false;
    }

    private final class Player implements Molang.Queries {
        final Molang.Scope scope = new Molang.Scope();
        final State[] active = new State[controllers.size()];
        final double[] started = new double[active.length], reached = new double[active.length];
        final float[] shown = new float[rig.boneCount() * CHANNELS], from = new float[shown.length], target = new float[shown.length];
        // one crossfade per bone and channel
        final double[] fadeStart = new double[rig.boneCount() * 3], fadeLength = new double[fadeStart.length];
        final String[] fadeEasing = new String[fadeStart.length];
        final float[] values = new float[queryIndex.size()];
        int model = -1;
        double now, last = -1;
        boolean preview;

        Player() {
            scope.queries = this;
            scope.vars.putAll(options);
        }

        private double value(String name) {
            Integer at = queryIndex.get(name);
            return at == null ? 0 : values[at];
        }

        @Override public double query(String name) {
            switch (name) {
                case "life_time": return now;
                // previews show what others see in the world, not the poses Lunar has for its own menus
                case "is_in_gui": case "is_in_preview_model": return 0;
                case "ground_speed": {
                    // scripts do their own smoothing
                    double speed = Math.hypot(value("local_x_velocity_smoothed"), value("local_z_velocity_smoothed"));
                    return speed > 0 ? speed : value(name);
                }
                case "ground_speed_smoothed": return value("ground_speed");
                case "is_moving": return query("ground_speed") > 0.01 ? 1 : 0;
                case "absolute_speed": return Math.hypot(query("ground_speed"), value("vertical_speed"));
                case "instant_ground_speed": return query("ground_speed");
                case "is_raining": return value("is_in_rain");
                case "is_under_water": return value("is_in_water");
                case "is_crouching": return value("is_sneaking");
                case "is_running": return value("is_sprinting");
                case "is_elytra_flying": case "is_elytra": return value("is_gliding");
                case "instant_y_velocity": case "local_y_velocity": case "y_velocity": return value("vertical_speed");
                case "local_x_velocity": return value("local_x_velocity_smoothed");
                case "local_z_velocity": return value("local_z_velocity_smoothed");
                case "head_x_rotation": return preview ? 0 : value("target_x_rotation");
                case "head_y_rotation": return preview ? 0 : value("target_y_rotation");
                case "body_y_rotation": return preview ? 0 : value(name);
                case "entity_y_rotation": return preview ? 0 : value("body_y_rotation") + value("target_y_rotation");
                case "distancefromsurface": return value("distance_from_surface");
                default: return value(name);
            }
        }

        void sample(boolean continuous) {
            boolean fresh = last < 0;
            if (fresh) scope.vars.put("context.last_frame", now);
            scope.frames = fresh ? 1 : Math.min(now - last, 1) * FRAMES_PER_SECOND;
            last = now;
            Library.constants.eval(scope);
            chooseModel();
            rig.rest(target);
            for (int i = 0; i < active.length; i++) {
                State state = null;
                for (State candidate : controllers.get(i)) {
                    if (candidate.condition.eval(scope) != 0) {
                        state = candidate;
                        break;
                    }
                }
                GeoAnimation clip = state == null ? null : state.clip, playing = active[i] == null ? null : active[i].clip;
                if (clip != playing) {
                    State timing = state != null ? state : active[i];
                    double seconds = fresh ? 0 : timing.fade;
                    if (seconds > 0) {
                        fade(playing, seconds, timing.easing);
                        fade(clip, seconds, timing.easing);
                    }
                    // a clip holds its first frame until the crossfade into it is over
                    started[i] = continuous && clip != null && clip.loop ? 0 : now + seconds;
                    reached[i] = -1;
                }
                active[i] = state;
                if (clip == null) continue;
                double time = Math.max(0, now - started[i]);
                if (clip.length > 0) time = clip.loop ? time % clip.length : Math.min(time, clip.length);
                scope.clipTime = time;
                clip.fire(scope, reached[i], time);
                reached[i] = time;
                play(clip, time);
            }
            blend();
            System.arraycopy(target, 0, shown, 0, shown.length);
        }

        private void chooseModel() {
            int choice = 0;
            for (int i = 0; i < modelConditions.size(); i++) {
                if (modelConditions.get(i).eval(scope) != 0) {
                    choice = i;
                    break;
                }
            }
            if (choice == model) return;
            model = choice;
            rig.rest(shown);
            Arrays.fill(fadeLength, 0);
        }

        private void fade(GeoAnimation clip, double seconds, String easing) {
            if (clip == null) return;
            for (Map.Entry<String, GeoAnimation.Channel[]> entry : clip.bones.entrySet()) {
                int bone = rig.bone(model, entry.getKey());
                if (bone < 0) continue;
                for (int channel = 0; channel < 3; channel++) {
                    if (entry.getValue()[channel] == null) continue;
                    int group = bone * 3 + channel, at = bone * CHANNELS + channel * 3;
                    fadeStart[group] = now;
                    fadeLength[group] = seconds;
                    fadeEasing[group] = easing;
                    System.arraycopy(shown, at, from, at, 3);
                }
            }
        }

        private void blend() {
            for (int group = 0; group < fadeStart.length; group++) {
                if (fadeLength[group] <= 0) continue;
                double progress = (now - fadeStart[group]) / fadeLength[group];
                if (progress >= 1) {
                    fadeLength[group] = 0;
                    continue;
                }
                float eased = (float) GeoAnimation.Easing.apply(fadeEasing[group], new double[0], progress);
                int at = group * 3;
                for (int k = at; k < at + 3; k++) target[k] = from[k] + (target[k] - from[k]) * eased;
            }
        }

        private void play(GeoAnimation clip, double time) {
            for (Map.Entry<String, GeoAnimation.Channel[]> entry : clip.bones.entrySet()) {
                int bone = rig.bone(model, entry.getKey());
                for (int channel = 0; channel < 3; channel++) {
                    GeoAnimation.Channel track = entry.getValue()[channel];
                    if (track == null) continue;
                    // scripts of bones this model lacks can still set variables others read
                    double[] value = track.eval(scope, time);
                    if (bone < 0) continue;
                    int at = bone * CHANNELS + channel * 3;
                    for (int axis = 0; axis < 3; axis++) {
                        double v = value[axis];
                        if (!Double.isFinite(v)) continue;
                        // Lifetime-driven spins accumulate turns indefinitely. Reduce in double
                        // precision before converting to float so the angle keeps advancing.
                        if (channel == 0) v %= 360.0;
                        else if (Math.abs(v) > 1e6) continue;
                        if (channel == 0) target[at + axis] = rig.turnOf(bone, axis) + (float) Math.toRadians(axis == 2 ? v : -v);
                        else target[at + axis] = (float) v;
                    }
                }
            }
        }
    }

    /**
     * Advances a wearer to {@code now} and writes their pose to {@code input} at {@code to}.
     *
     * @param continuous whether looping clips keep their phase when a state starts again
     */
    public void sample(long id, double now, boolean preview, float[] input, int queries, int to, boolean continuous) {
        Player player = players.get(id);
        // an entity's age can step back a little between passes
        if (player != null && now < player.last && player.last - now < 1) now = player.last;
        if (player == null || now < player.last || now - player.last > 30) {
            player = new Player();
            players.put(id, player);
        }
        if (now != player.last || player.preview != preview) {
            System.arraycopy(input, queries, player.values, 0, player.values.length);
            player.now = now;
            player.preview = preview;
            try {
                player.sample(continuous);
            } catch (RuntimeException invalid) {
                // a failed expression must never escape the render loop
                player.model = Math.max(player.model, 0);
                rig.rest(player.shown);
                if (!reported) {
                    reported = true;
                    Logger.getLogger("Veyra").warning("Invalid Lunar animation: " + invalid);
                }
            }
        }
        input[to] = player.model;
        System.arraycopy(player.shown, 0, input, to + 1, player.shown.length);
    }

    public void forget(long id) { players.remove(id); }

    /**
     * Writes a row-major 3x4 matrix per bone, from the model to the render layer's space.
     *
     * @param parts where {@code input} has the player's parts, each a rest pivot, a pivot, a rotation and a scale
     * @param armor the armour bits, and maybe one of the {@code ONLY} bits
     * @param partCount 8 if the last one is the model's root, or 7 if the layer is already in its space
     */
    public void matrices(float[] input, int parts, int partCount, int pose, int armor, float scale, float[] out, int at) {
        Arrays.fill(base, 0);
        base[0] = base[5] = base[10] = 1;
        if (partCount > PLAYER_ROOT) place(input, parts + PLAYER_ROOT * PART_FLOATS);
        if (part >= 0) place(input, parts + part * PART_FLOATS);
        if (scale != 1) LunarRig.scale(base, 0, scale, scale, scale);
        int worn = armor & 15;
        if (placements[worn] == null) placements[worn] = placement(worn);
        multiply(base, placements[worn]);
        int model = (int) input[pose];
        System.arraycopy(input, pose + 1, scratch, 0, scratch.length);
        if (followsArmor) rig.followArmor(scratch, model, input, parts);
        rig.pose(scratch, model, base, out, at);
        if (armor > 15) keepArm((armor & ONLY_RIGHT_ARM) != 0, out, at);
    }

    private void keepArm(boolean right, float[] out, int at) {
        if (part >= 0 && part == (right ? RIGHT_ARM : LEFT_ARM)) return;
        int side = right ? LunarRig.RIGHT_ARM : LunarRig.LEFT_ARM;
        for (int bone = 0; bone < rig.boneCount(); bone++) {
            if (part >= 0 || !rig.onPart(bone, side)) Arrays.fill(out, at + bone * MATRIX, at + (bone + 1) * MATRIX, 0);
        }
    }

    private void place(float[] input, int at) {
        LunarRig.translate(base, 0, input[at + 3] / 16, input[at + 4] / 16, input[at + 5] / 16);
        LunarRig.turn(base, 0, input[at + 6], input[at + 7], input[at + 8]);
        LunarRig.scale(base, 0, input[at + 9], input[at + 10], input[at + 11]);
    }

    private float[] placement(int armor) {
        float[] m = new float[MATRIX];
        m[0] = m[5] = m[10] = 1;
        if (mesh) {
            // the bundle has the unconditional steps baked in, so undo those first
            float[] plain = m.clone();
            for (Step step : steps) {
                if (step.armor == 0) step.apply(plain);
                if (step.appliesTo(armor)) step.apply(m);
            }
            if (steps.length > 0) multiply(m, inverse(plain));
            return m;
        }
        m[0] = m[5] = -1;
        LunarRig.translate(m, 0, 0, -lift, 0);
        if (chestplateOffset && (armor & CHESTPLATE) != 0) LunarRig.translate(m, 0, 0, .065f, 0);
        for (Step step : steps) if (step.appliesTo(armor)) step.apply(m);
        return m;
    }

    private static void multiply(float[] m, float[] by) {
        for (int row = 0; row < MATRIX; row += 4) {
            float a = m[row], b = m[row + 1], c = m[row + 2], d = m[row + 3];
            for (int i = 0; i < 4; i++) m[row + i] = a * by[i] + b * by[4 + i] + c * by[8 + i];
            m[row + 3] += d;
        }
    }

    private static float[] inverse(float[] m) {
        double a = m[0], b = m[1], c = m[2], d = m[4], e = m[5], f = m[6], g = m[8], h = m[9], i = m[10];
        double det = a * (e * i - f * h) - b * (d * i - f * g) + c * (d * h - e * g);
        if (Math.abs(det) < 1e-12) throw new IllegalArgumentException("A step flattens the model");
        double[] r = {
            (e * i - f * h) / det, (c * h - b * i) / det, (b * f - c * e) / det,
            (f * g - d * i) / det, (a * i - c * g) / det, (c * d - a * f) / det,
            (d * h - e * g) / det, (b * g - a * h) / det, (a * e - b * d) / det,
        };
        float[] out = new float[MATRIX];
        for (int row = 0; row < 3; row++) {
            for (int k = 0; k < 3; k++) out[row * 4 + k] = (float) r[row * 3 + k];
            out[row * 4 + 3] = (float) -(r[row * 3] * m[3] + r[row * 3 + 1] * m[7] + r[row * 3 + 2] * m[11]);
        }
        return out;
    }

    /** Veyra already applies player heading at the root. The model's local yaw
     * adds the arm swing twist. Filter only the aura's private renderer input. */
    public static void stabilizeAura(float[] parts, int body, int leftArm, int rightArm) {
        parts[body + 7] = 0f;
        restArm(parts, leftArm);
        restArm(parts, rightArm);
    }

    private static void restArm(float[] parts, int at) {
        // Each part contains rest pivot, posed pivot, rotation and scale.
        System.arraycopy(parts, at, parts, at + 3, 3);
        Arrays.fill(parts, at + 6, at + 9, 0f);
    }
}
