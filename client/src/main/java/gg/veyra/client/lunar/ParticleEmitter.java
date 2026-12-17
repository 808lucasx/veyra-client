// Ported from mchorse/blockbuster (GPL-3.0), whose particle runtime Lunar embeds.
package gg.veyra.client.lunar;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import org.joml.Matrix4f;

/** Plays a {@link ParticleScheme} at 20 ticks per second. */
final class ParticleEmitter {
    private static final double TICKS = 20;
    private static final double TOO_FAR = 10;

    static final class Particle {
        final double random1 = Math.random(), random2 = Math.random(), random3 = Math.random(), random4 = Math.random();
        int age, lifetime;
        boolean dead;
        /** Set by the renderer to sort with. */
        double distance;
        private boolean localPosition, localRotation, turned, manual;
        double x, y, z, oldX, oldY, oldZ;
        private double startX, startY, startZ;
        float spin, oldSpin;
        private float spinSpeed, spinAcceleration, spinDrag;
        private float speedX = (float) Math.random() - 0.5F, speedY = (float) Math.random() - 0.5F, speedZ = (float) Math.random() - 0.5F;
        private float pushX, pushY, pushZ, drag, surfaceDrag;
        private float factorX = 1, factorY = 1, factorZ = 1;
        /** How the emitter was turned, by rows. */
        private float[] matrix = {1, 0, 0, 0, 1, 0, 0, 0, 1};

        private Particle() {
            float length = (float) Math.sqrt(speedX * speedX + speedY * speedY + speedZ * speedZ);
            if (length == 0) return;
            speedX /= length;
            speedY /= length;
            speedZ /= length;
        }

        double seconds(double partial) {
            return (age + partial) / TICKS;
        }

        private void turn(float[] rotation) {
            if (!localRotation && !localPosition || localPosition && (localRotation || turned)) return;
            turned = true;
            matrix = rotation.clone();
        }

        private void update(float[] rotation, boolean localDirection) {
            oldSpin = spin;
            oldX = x;
            oldY = y;
            oldZ = z;
            turn(rotation);
            if (!manual) advance(rotation, localDirection);
            if (age >= lifetime) dead = true;
            age++;
            pushX = pushY = pushZ = 0;
        }

        private void advance(float[] rotation, boolean localDirection) {
            float slowed = spinSpeed - spinDrag * spinSpeed / 20F;
            spinSpeed = Math.max(Math.min(spinSpeed, 0), Math.min(Math.max(spinSpeed, 0), slowed));
            spinSpeed += spinAcceleration / 20F / 20F;
            spin += spinSpeed;
            if (age == 0 && localDirection) {
                float vx = speedX, vy = speedY, vz = speedZ;
                speedX = rotation[0] * vx + rotation[1] * vy + rotation[2] * vz;
                speedY = rotation[3] * vx + rotation[4] * vy + rotation[5] * vz;
                speedZ = rotation[6] * vx + rotation[7] * vy + rotation[8] * vz;
            }
            // a higher drag only stops the particle
            float kept = Math.max(0, 1 - (drag + surfaceDrag) / 20F);
            speedX = speedX * kept + pushX / 20F;
            speedY = speedY * kept + pushY / 20F;
            speedZ = speedZ * kept + pushZ / 20F;
            float vx = speedX * factorX, vy = speedY * factorY, vz = speedZ * factorZ;
            float[] m = matrix;
            x += (m[0] * vx + m[1] * vy + m[2] * vz) / 20F;
            y += (m[3] * vx + m[4] * vy + m[5] * vz) / 20F;
            z += (m[6] * vx + m[7] * vy + m[8] * vz) / 20F;
        }
    }

    final ParticleScheme scheme;
    final Molang.Scope scope = new Molang.Scope();
    final List<Particle> particles = new ArrayList<>();
    private final float[] rotation = {1, 0, 0, 0, 1, 0, 0, 0, 1};
    private double x, y, z;
    private int age;
    private double spawned, lifetime;
    private boolean running = true, playing;

    ParticleEmitter(ParticleScheme scheme) {
        this.scheme = scheme;
        shuffle();
        start();
        variables(0);
    }

    private void shuffle() {
        for (int i = 1; i <= 4; i++) scope.vars.put("variable.emitter_random_" + i, Math.random());
    }

    private void start() {
        if (playing) return;
        age = 0;
        spawned = 0;
        playing = true;
        scheme.created.eval(scope);
    }

    private void stop() {
        if (!playing) return;
        spawned = 0;
        playing = false;
        shuffle();
    }

    /** Lets the particles in the air live on without new ones. */
    void end() {
        running = false;
    }

    boolean finished() {
        return !running && particles.isEmpty();
    }

    private double seconds(double partial) {
        return (age + partial) / TICKS;
    }

    void variables(double partial) {
        scope.vars.put("variable.emitter_age", seconds(partial));
        scope.vars.put("variable.emitter_lifetime", lifetime);
        scheme.curves(scope);
    }

    void variables(Particle particle, double partial) {
        scope.vars.put("variable.particle_age", particle.seconds(partial));
        scope.vars.put("variable.particle_lifetime", particle.lifetime / TICKS);
        scope.vars.put("variable.particle_random_1", particle.random1);
        scope.vars.put("variable.particle_random_2", particle.random2);
        scope.vars.put("variable.particle_random_3", particle.random3);
        scope.vars.put("variable.particle_random_4", particle.random4);
        scheme.curves(scope);
    }

    /** Moves the emitter to where [m] takes the origin, in blocks of the world. */
    void place(Matrix4f m) {
        x = m.m30();
        y = m.m31();
        z = m.m32();
        column(0, m.m00(), m.m01(), m.m02());
        column(1, m.m10(), m.m11(), m.m12());
        column(2, m.m20(), m.m21(), m.m22());
    }

    private void column(int at, float x, float y, float z) {
        float length = (float) Math.sqrt(x * x + y * y + z * z), by = length == 0 ? 0 : 1 / length;
        rotation[at] = x * by;
        rotation[at + 3] = y * by;
        rotation[at + 6] = z * by;
    }

    void update(LunarParticles.World world) {
        variables(0);
        double now = seconds(0);
        if (scheme.activates != null) {
            if (scheme.activates.eval(scope) != 0) start();
            if (scheme.expires.eval(scope) != 0) stop();
        } else if (scheme.once != null) {
            double time = scheme.once.eval(scope);
            lifetime = (int) (time * TICKS) / TICKS;
            if (now >= time) stop();
        } else if (scheme.active != null) {
            double time = scheme.active.eval(scope), pause = scheme.sleep.eval(scope);
            lifetime = (int) (time * TICKS) / TICKS;
            if (now >= time) stop();
            if (now >= pause) start();
        }
        scheme.updated.eval(scope);
        if (scheme.burst != null && playing && age == 0) {
            variables(0);
            for (int i = 0, count = (int) scheme.burst.eval(scope); i < count; i++) spawn();
        }
        variables(0);
        for (Iterator<Particle> all = particles.iterator(); all.hasNext(); ) {
            Particle particle = all.next();
            particle.update(rotation, scheme.localDirection);
            variables(particle, 0);
            move(particle, world);
            if (particle.dead) all.remove();
        }
        age++;
    }

    /** Keeps up with the steady rate of the scheme. */
    void pour(double partial) {
        if (scheme.rate == null || !playing || !running) return;
        variables(partial);
        long missing = Math.round(seconds(partial) * scheme.rate.eval(scope) - spawned);
        for (long i = 0; i < missing && particles.size() < scheme.most.eval(scope); i++) {
            spawn();
            spawned++;
        }
    }

    private void spawn() {
        if (!running) return;
        Particle p = new Particle();
        variables(p, 0);
        form(p);
        p.lifetime = (int) (scheme.lifetime.eval(scope) * TICKS);
        p.spin = (float) scheme.spin.eval(scope);
        p.spinSpeed = (float) scheme.spinRate.eval(scope) / 20;
        if (scheme.velocity != null) {
            p.speedX = (float) scheme.velocity[0].eval(scope);
            p.speedY = (float) scheme.velocity[1].eval(scope);
            p.speedZ = (float) scheme.velocity[2].eval(scope);
        } else if (scheme.speed != null) {
            float speed = (float) scheme.speed.eval(scope);
            p.speedX *= speed;
            p.speedY *= speed;
            p.speedZ *= speed;
        }
        p.localPosition = scheme.localPosition;
        p.localRotation = scheme.localRotation;
        p.turn(rotation);
        p.startX = p.x;
        p.startY = p.y;
        p.startZ = p.z;
        if (scheme.parametric != null) {
            p.manual = true;
            follow(p);
        }
        if (p.localPosition && !p.localRotation) {
            float[] m = p.matrix;
            double px = p.x, py = p.y, pz = p.z;
            p.x = m[0] * px + m[1] * py + m[2] * pz;
            p.y = m[3] * px + m[4] * py + m[5] * pz;
            p.z = m[6] * px + m[7] * py + m[8] * pz;
        }
        if (!p.localPosition || !p.localRotation) {
            p.x += x;
            p.y += y;
            p.z += z;
            p.startX += x;
            p.startY += y;
            p.startZ += z;
        }
        p.oldX = p.x;
        p.oldY = p.y;
        p.oldZ = p.z;
        p.oldSpin = p.spin;
        particles.add(p);
    }

    /** Where the particle starts and which way it goes. */
    private void form(Particle p) {
        double x = 0, y = 0, z = 0;
        switch (scheme.shape) {
            case NONE: return;
            case BOX: {
                float w = (float) scheme.half[0].eval(scope), h = (float) scheme.half[1].eval(scope), d = (float) scheme.half[2].eval(scope);
                x = (Math.random() * 2 - 1) * w;
                y = (Math.random() * 2 - 1) * h;
                z = (Math.random() * 2 - 1) * d;
                if (!scheme.surface) break;
                switch ((int) (Math.random() * 6)) {
                    case 0: x = w; break;
                    case 1: x = -w; break;
                    case 2: y = h; break;
                    case 3: y = -h; break;
                    case 4: z = d; break;
                    default: z = -d;
                }
                break;
            }
            case SPHERE: {
                x = Math.random() * 2 - 1;
                y = Math.random() * 2 - 1;
                z = Math.random() * 2 - 1;
                double by = radius() / Math.sqrt(x * x + y * y + z * z);
                x *= by;
                y *= by;
                z *= by;
                break;
            }
            case DISC: {
                double px = Math.random() - 0.5, pz = Math.random() - 0.5, by = radius() / Math.sqrt(px * px + pz * pz);
                px *= by;
                pz *= by;
                // turned by the quaternion (normal, 1)
                double nx = scheme.normal[0].eval(scope), ny = scheme.normal[1].eval(scope), nz = scheme.normal[2].eval(scope);
                double half = Math.sqrt(0.5), unit = half / Math.sqrt(nx * nx + ny * ny + nz * nz);
                nx *= unit;
                ny *= unit;
                nz *= unit;
                x = (1 - 2 * ny * ny - 2 * nz * nz) * px + 2 * (nx * nz + half * ny) * pz;
                y = 2 * (nx * ny + half * nz) * px + 2 * (ny * nz - half * nx) * pz;
                z = 2 * (nx * nz - half * ny) * px + (1 - 2 * nx * nx - 2 * ny * ny) * pz;
                break;
            }
            default:
        }
        p.x = scheme.offset[0].eval(scope) + x;
        p.y = scheme.offset[1].eval(scope) + y;
        p.z = scheme.offset[2].eval(scope) + z;
        if (scheme.direction != null) {
            x = scheme.direction[0].eval(scope);
            y = scheme.direction[1].eval(scope);
            z = scheme.direction[2].eval(scope);
        } else if (scheme.shape == ParticleScheme.Shape.POINT) return;
        double length = Math.sqrt(x * x + y * y + z * z), by = length == 0 ? 0 : (scheme.inwards ? -1 : 1) / length;
        p.speedX = (float) (x * by);
        p.speedY = (float) (y * by);
        p.speedZ = (float) (z * by);
    }

    private double radius() {
        return scheme.radius.eval(scope) * (scheme.surface ? 1 : Math.random());
    }

    private void follow(Particle p) {
        double px = scheme.parametric[0].eval(scope), py = scheme.parametric[1].eval(scope), pz = scheme.parametric[2].eval(scope);
        float[] m = p.matrix;
        p.x = p.startX + m[0] * px + m[1] * py + m[2] * pz;
        p.y = p.startY + m[3] * px + m[4] * py + m[5] * pz;
        p.z = p.startZ + m[6] * px + m[7] * py + m[8] * pz;
        p.spin = (float) scheme.parametricSpin.eval(scope);
    }

    private void move(Particle p, LunarParticles.World world) {
        if (scheme.dynamic) {
            p.pushX += (float) scheme.acceleration[0].eval(scope);
            p.pushY += (float) scheme.acceleration[1].eval(scope);
            p.pushZ += (float) scheme.acceleration[2].eval(scope);
            p.drag = (float) scheme.drag.eval(scope);
            p.spinAcceleration += (float) scheme.spinAcceleration.eval(scope) / 20F;
            p.spinDrag = (float) scheme.spinDrag.eval(scope);
        }
        if (scheme.parametric != null) follow(p);
        if (scheme.collides && world != null && !p.manual && scheme.collision.eval(scope) != 0) collide(p, world);
        if (scheme.plane == null || p.dead) return;
        double before = side(p, p.oldX, p.oldY, p.oldZ), after = side(p, p.x, p.y, p.z);
        if (before > 0 && after < 0 || before < 0 && after > 0) p.dead = true;
    }

    /** Which side of the plane that kills particles a point is on. */
    private double side(Particle p, double px, double py, double pz) {
        double[] plane = scheme.plane;
        double by = p.localPosition ? 0 : 1;
        return plane[0] * (px - x * by) + plane[1] * (py - y * by) + plane[2] * (pz - z * by) + plane[3];
    }

    /** Where a point of [p] is in the world. */
    void locate(Particle p, double px, double py, double pz, double[] out) {
        if (p.localPosition && p.localRotation) {
            float[] m = rotation;
            out[0] = x + m[0] * px + m[1] * py + m[2] * pz;
            out[1] = y + m[3] * px + m[4] * py + m[5] * pz;
            out[2] = z + m[6] * px + m[7] * py + m[8] * pz;
            return;
        }
        out[0] = px;
        out[1] = py;
        out[2] = pz;
    }

    private static final double[] FROM = new double[3], MOTION = new double[3];

    private void collide(Particle p, LunarParticles.World world) {
        locate(p, p.oldX, p.oldY, p.oldZ, FROM);
        locate(p, p.x, p.y, p.z, MOTION);
        for (int i = 0; i < 3; i++) {
            MOTION[i] -= FROM[i];
            if (Math.abs(MOTION[i]) > TOO_FAR) return;
        }
        double mx = MOTION[0], my = MOTION[1], mz = MOTION[2];
        if (!world.move(FROM[0], FROM[1], FROM[2], scheme.collisionRadius, MOTION)) return;
        if (MOTION[0] == mx && MOTION[1] == my && MOTION[2] == mz) return;
        p.localPosition = false;
        p.oldX = FROM[0];
        p.oldY = FROM[1];
        p.oldZ = FROM[2];
        if (MOTION[0] != mx) p.factorX *= -scheme.bounciness;
        if (MOTION[1] != my) p.factorY *= -scheme.bounciness;
        if (MOTION[2] != mz) p.factorZ *= -scheme.bounciness;
        p.x = FROM[0] + MOTION[0];
        p.y = FROM[1] + MOTION[1];
        p.z = FROM[2] + MOTION[2];
        p.surfaceDrag = scheme.collisionDrag;
    }
}
