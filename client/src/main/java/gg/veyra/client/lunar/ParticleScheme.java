// Ported from mchorse/blockbuster (GPL-3.0), whose particle runtime Lunar embeds.
package gg.veyra.client.lunar;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/** A particle effect in the format of Bedrock Edition. */
final class ParticleScheme {
    enum Shape { NONE, POINT, BOX, SPHERE, DISC }

    final String texture, bone;
    final boolean blend, emissive;
    private final Curve[] curves;

    final Molang.Expr created, updated;
    /** Null unless the emitter lives by it. */
    final Molang.Expr activates, once, active;
    final Molang.Expr expires, sleep;
    /** Null if the emitter has no such rate. */
    final Molang.Expr burst, rate;
    final Molang.Expr most;

    final Shape shape;
    final Molang.Expr[] offset, half, normal;
    /** Null if particles fly away from or towards the centre. */
    final Molang.Expr[] direction;
    final Molang.Expr radius;
    final boolean surface, inwards;

    final boolean localPosition, localRotation, localDirection;
    final Molang.Expr lifetime, spin, spinRate, speed;
    final Molang.Expr[] velocity;
    final boolean dynamic;
    final Molang.Expr[] acceleration, parametric;
    final Molang.Expr drag, spinAcceleration, spinDrag, parametricSpin;

    final boolean collides;
    final Molang.Expr collision;
    final float collisionRadius, bounciness, collisionDrag;
    final double[] plane;

    final Molang.Expr width, height;
    final boolean upright;
    final float textureWidth, textureHeight;
    final Molang.Expr[] uv, uvSize;
    final boolean flipbook, stretch, loop;
    final float stepU, stepV, fps;
    final Molang.Expr frames;

    private final Molang.Expr[] color;
    private final float[] stops;
    private final Molang.Expr[][] gradient;
    private final Molang.Expr gradientAt;

    ParticleScheme(JsonObject json) {
        texture = json.get("texture").getAsString();
        bone = json.has("bone") ? json.get("bone").getAsString() : null;
        blend = json.get("material").getAsString().equals("particles_blend");
        List<Curve> list = new ArrayList<>();
        for (Map.Entry<String, JsonElement> e : part(json, "curves").entrySet()) list.add(new Curve(e.getKey(), e.getValue().getAsJsonObject()));
        curves = list.toArray(new Curve[0]);

        JsonObject parts = json.getAsJsonObject("components");
        emissive = !parts.has("particle_appearance_lighting");
        JsonObject initialization = part(parts, "emitter_initialization");
        created = expression(initialization.get("creation_expression"));
        updated = expression(initialization.get("per_update_expression"));

        JsonObject life = part(parts, "emitter_lifetime_expression"), looping = part(parts, "emitter_lifetime_looping");
        activates = parts.has("emitter_lifetime_expression") ? or(life, "activation_expression", 10) : null;
        expires = expression(life.get("expiration_expression"));
        once = parts.has("emitter_lifetime_once") ? or(part(parts, "emitter_lifetime_once"), "active_time", 10) : null;
        active = parts.has("emitter_lifetime_looping") ? or(looping, "active_time", 10) : null;
        sleep = expression(looping.get("sleep_time"));

        burst = parts.has("emitter_rate_instant") ? or(part(parts, "emitter_rate_instant"), "num_particles", 10) : null;
        JsonObject steady = part(parts, "emitter_rate_steady");
        rate = parts.has("emitter_rate_steady") ? or(steady, "spawn_rate", 1) : null;
        most = or(steady, "max_particles", 50);

        shape = parts.has("emitter_shape_point") ? Shape.POINT : parts.has("emitter_shape_box") ? Shape.BOX
            : parts.has("emitter_shape_sphere") ? Shape.SPHERE : parts.has("emitter_shape_disc") ? Shape.DISC : Shape.NONE;
        JsonObject form = part(parts, "emitter_shape_" + shape.name().toLowerCase(Locale.ROOT));
        offset = orZero(expressions(form.get("offset"), 3));
        half = orZero(expressions(form.get("half_dimensions"), 3));
        normal = normal(form.get("plane_normal"));
        radius = expression(form.get("radius"));
        surface = flag(form, "surface_only");
        direction = expressions(form.get("direction"), 3);
        inwards = direction == null && form.has("direction") && form.get("direction").getAsString().equals("inwards");

        JsonObject space = part(parts, "emitter_local_space");
        localPosition = flag(space, "position");
        localRotation = flag(space, "rotation");
        localDirection = flag(space, "direction");

        lifetime = expression(part(parts, "particle_lifetime_expression").get("max_lifetime"));
        JsonObject turn = part(parts, "particle_initial_spin");
        spin = expression(turn.get("rotation"));
        spinRate = expression(turn.get("rotation_rate"));
        JsonElement start = parts.get("particle_initial_speed");
        velocity = expressions(start, 3);
        speed = start != null && start.isJsonPrimitive() ? expression(start) : null;

        dynamic = parts.has("particle_motion_dynamic");
        JsonObject motion = part(parts, "particle_motion_dynamic");
        acceleration = orZero(expressions(motion.get("linear_acceleration"), 3));
        drag = expression(motion.get("linear_drag_coefficient"));
        spinAcceleration = expression(motion.get("rotation_acceleration"));
        spinDrag = expression(motion.get("rotation_drag_coefficient"));
        JsonObject path = part(parts, "particle_motion_parametric");
        parametric = parts.has("particle_motion_parametric") ? orZero(expressions(path.get("relative_position"), 3)) : null;
        parametricSpin = expression(path.get("rotation"));

        collides = parts.has("particle_motion_collision");
        JsonObject bump = part(parts, "particle_motion_collision");
        collision = or(bump, "enabled", 1);
        collisionRadius = number(bump, "collision_radius", 0.01F);
        bounciness = number(bump, "coefficient_of_restitution", 1);
        collisionDrag = number(bump, "collision_drag", 0);
        JsonElement kill = parts.get("particle_kill_plane");
        plane = kill == null ? null : new double[4];
        for (int i = 0; kill != null && i < 4; i++) plane[i] = kill.getAsJsonArray().get(i).getAsDouble();

        JsonObject billboard = part(parts, "particle_appearance_billboard"), image = part(billboard, "uv"), book = part(image, "flipbook");
        Molang.Expr[] size = pair(billboard.get("size"));
        width = size[0];
        height = size[1];
        String facing = billboard.get("facing_camera_mode").getAsString();
        upright = facing.equals("lookat_y");
        if (!upright && !facing.equals("rotate_xyz")) throw new IllegalArgumentException("Unknown billboard " + facing);
        textureWidth = number(image, "texture_width", 128);
        textureHeight = number(image, "texture_height", 128);
        flipbook = image.has("flipbook");
        uv = pair(book.has("base_UV") ? book.get("base_UV") : image.get("uv"));
        uvSize = pair(book.has("size_UV") ? book.get("size_UV") : image.get("uv_size"));
        JsonArray step = book.has("step_UV") ? book.getAsJsonArray("step_UV") : null;
        stepU = step == null ? 0 : step.get(0).getAsFloat();
        stepV = step == null ? 0 : step.get(1).getAsFloat();
        fps = number(book, "frames_per_second", 0);
        frames = expression(book.get("max_frame"));
        stretch = flag(book, "stretch_to_lifetime");
        loop = flag(book, "loop");

        JsonElement tint = part(parts, "particle_appearance_tinting").get("color");
        if (tint == null || !tint.isJsonObject()) {
            color = color(tint);
            stops = null;
            gradient = null;
            gradientAt = null;
            return;
        }
        TreeMap<Float, Molang.Expr[]> found = new TreeMap<>();
        JsonElement colors = tint.getAsJsonObject().get("gradient");
        if (colors.isJsonObject()) {
            for (Map.Entry<String, JsonElement> e : colors.getAsJsonObject().entrySet()) found.put(Float.parseFloat(e.getKey()), color(e.getValue()));
        } else {
            JsonArray even = colors.getAsJsonArray();
            for (int i = 0; i < even.size(); i++) found.put(i / Math.max(1F, even.size() - 1), color(even.get(i)));
        }
        color = null;
        stops = new float[found.size()];
        gradient = new Molang.Expr[found.size()][];
        int at = 0;
        for (Map.Entry<Float, Molang.Expr[]> e : found.entrySet()) {
            stops[at] = e.getKey();
            gradient[at++] = e.getValue();
        }
        gradientAt = expression(tint.getAsJsonObject().get("interpolant"));
    }

    /** Sets what the curves of the scheme are worth now. */
    void curves(Molang.Scope scope) {
        for (Curve curve : curves) scope.vars.put(curve.variable, curve.value(scope));
    }

    void color(Molang.Scope scope, float[] out) {
        if (gradient == null) {
            for (int i = 0; i < 4; i++) out[i] = (float) color[i].eval(scope);
            return;
        }
        double at = Math.max(0, Math.min(1, gradientAt.eval(scope)));
        int next = 0;
        while (next < stops.length && stops[next] <= at) next++;
        int from = Math.max(0, next - 1);
        for (int i = 0; i < 4; i++) out[i] = (float) gradient[from][i].eval(scope);
        if (next == 0 || next == stops.length) return;
        float part = (float) (at - stops[from]) / (stops[next] - stops[from]);
        for (int i = 0; i < 4; i++) out[i] += ((float) gradient[next][i].eval(scope) - out[i]) * part;
    }

    private static final class Curve {
        final String variable;
        final boolean smooth;
        final Molang.Expr[] nodes;
        final Molang.Expr input, range;

        Curve(String name, JsonObject json) {
            variable = Molang.normalise(name.toLowerCase(Locale.ROOT));
            smooth = json.has("type") && json.get("type").getAsString().equals("catmull_rom");
            JsonArray list = json.getAsJsonArray("nodes");
            nodes = expressions(list, list.size());
            input = expression(json.get("input"));
            range = expression(json.get("horizontal_range"));
        }

        private double node(int index, Molang.Scope scope) {
            return nodes[Math.max(0, Math.min(nodes.length - 1, index))].eval(scope);
        }

        double value(Molang.Scope scope) {
            if (nodes.length < 2) return nodes.length == 0 ? 0 : node(0, scope);
            double at = input.eval(scope) / range.eval(scope);
            if (Double.isNaN(at)) at = 0;
            if (at < 0) at = -(1 + at);
            at = Math.max(0, Math.min(1, at));
            if (!smooth) {
                at *= nodes.length - 1;
                double from = node((int) at, scope);
                return from + (node((int) at + 1, scope) - from) * (at % 1);
            }
            if (nodes.length <= 3) return node(nodes.length - 2, scope);
            at *= nodes.length - 3;
            int index = (int) at + 1;
            double x = at % 1;
            double y0 = node(index - 1, scope), y1 = node(index, scope), y2 = node(index + 1, scope), y3 = node(index + 2, scope);
            double a = -0.5 * y0 + 1.5 * y1 - 1.5 * y2 + 0.5 * y3;
            double b = y0 - 2.5 * y1 + 2 * y2 - 0.5 * y3;
            return ((a * x + b) * x - 0.5 * y0 + 0.5 * y2) * x + y1;
        }
    }

    private static Molang.Expr expression(JsonElement json) {
        if (json == null || !json.isJsonPrimitive()) return Molang.ZERO;
        if (json.getAsJsonPrimitive().isNumber()) return Molang.constant(json.getAsDouble());
        if (json.getAsJsonPrimitive().isBoolean()) return Molang.constant(json.getAsBoolean() ? 1 : 0);
        return Molang.compile(json.getAsString());
    }

    private static Molang.Expr[] expressions(JsonElement json, int count) {
        if (json == null || !json.isJsonArray() || json.getAsJsonArray().size() < count) return null;
        Molang.Expr[] out = new Molang.Expr[count];
        for (int i = 0; i < count; i++) out[i] = expression(json.getAsJsonArray().get(i));
        return out;
    }

    private static Molang.Expr[] normal(JsonElement json) {
        Molang.Expr[] read = expressions(json, 3);
        if (read != null) return read;
        String axis = json == null ? "y" : json.getAsString().toLowerCase(Locale.ROOT);
        return new Molang.Expr[]{
            Molang.constant(axis.equals("x") ? 1 : 0), Molang.constant(axis.equals("x") || axis.equals("z") ? 0 : 1), Molang.constant(axis.equals("z") ? 1 : 0),
        };
    }

    private static JsonObject part(JsonObject parent, String name) {
        JsonElement found = parent.get(name);
        return found != null && found.isJsonObject() ? found.getAsJsonObject() : new JsonObject();
    }

    private static boolean flag(JsonObject json, String key) {
        return json.has(key) && json.get(key).getAsBoolean();
    }

    private static float number(JsonObject json, String key, float missing) {
        return json.has(key) ? json.get(key).getAsFloat() : missing;
    }

    private static Molang.Expr or(JsonObject json, String key, double missing) {
        return json.has(key) ? expression(json.get(key)) : Molang.constant(missing);
    }

    private static Molang.Expr[] orZero(Molang.Expr[] vector) {
        return vector != null ? vector : new Molang.Expr[]{Molang.ZERO, Molang.ZERO, Molang.ZERO};
    }

    private static Molang.Expr[] pair(JsonElement json) {
        Molang.Expr[] read = expressions(json, 2);
        return read != null ? read : new Molang.Expr[]{Molang.ZERO, Molang.ZERO};
    }

    private static Molang.Expr[] color(JsonElement json) {
        Molang.Expr one = Molang.constant(1);
        Molang.Expr[] out = {one, one, one, one};
        if (json == null) return out;
        if (json.isJsonArray()) {
            JsonArray array = json.getAsJsonArray();
            for (int i = 0; i < Math.min(4, array.size()); i++) out[i] = expression(array.get(i));
            return out;
        }
        String hex = json.getAsString();
        if (!hex.matches("#(\\p{XDigit}{2})?\\p{XDigit}{6}")) return out;
        long value = Long.parseLong(hex.substring(1), 16);
        if (hex.length() == 7) value |= 0xFF000000L;
        for (int i = 0; i < 4; i++) out[i] = Molang.constant((value >> (i == 3 ? 24 : 16 - 8 * i) & 255) / 255F);
        return out;
    }
}
