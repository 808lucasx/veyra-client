package gg.veyra.client.lunar;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.*;
import java.util.logging.Logger;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.GZIPInputStream;
import org.polyfrost.plusrenderer.Renderer;

/** LunarForge controller semantics, with pose channels passed to plusrenderer as per-wearer queries. */
public final class LunarPose {
    private static final String ROOT = "/assets/veyra/lunar/";
    private static final String[] CHANNELS = {"rotation","position","scale"};
    private static final class Library {
        static final Map<String,byte[]> PACKS = new HashMap<>();
        static Molang.Expr constants = Molang.ZERO;
        static {
            try (DataInputStream in = new DataInputStream(resource("controllers.bin"))) {
                Molang.loadFunctions(text("functions.molang"));
                constants = Molang.compile(text("constants.molang"));
                byte[] key = new byte[32];
                while (in.available() > 0) {
                    in.readFully(key);
                    StringBuilder hash = new StringBuilder(64);
                    for (byte b : key) hash.append(Character.forDigit((b & 255) >> 4,16)).append(Character.forDigit(b & 15,16));
                    int size = in.readInt();
                    if (size <= 0 || size > 2000000) throw new IOException("Invalid animation record");
                    byte[] data = new byte[size];
                    in.readFully(data);
                    PACKS.put(hash.toString(), data);
                }
            } catch (IOException | RuntimeException e) {
                PACKS.clear();
                Logger.getLogger("Veyra").warning("Could not read Lunar animations: "+e);
            }
        }
        private static InputStream resource(String name) throws IOException {
            InputStream in = LunarPose.class.getResourceAsStream(ROOT + name);
            if (in == null) throw new FileNotFoundException(name);
            return new BufferedInputStream(in);
        }
        private static String text(String name) throws IOException {
            try (InputStream in = resource(name)) {
                return new String(in.readAllBytes(),StandardCharsets.UTF_8);
            }
        }
    }

    /** LunarForge attaches the entire shoulder model to bipedBody, including its internal rig. */
    public static void loadShoulder(Renderer renderer, int slot, String geometry, int width, int height) {
        JsonObject model = JsonParser.parseString(geometry).getAsJsonObject();
        boolean changed = false;
        for (JsonElement element : model.getAsJsonArray("minecraft:geometry")) {
            JsonArray bones = element.getAsJsonObject().getAsJsonArray("bones");
            Set<String> names = new HashSet<>();
            for (JsonElement entry : bones) names.add(entry.getAsJsonObject().get("name").getAsString());
            for (JsonElement entry : bones) {
                JsonObject bone = entry.getAsJsonObject();
                // Imported player-part parents override the anchor. Keep all pet-to-pet joints.
                if (bone.has("parent") && !names.contains(bone.get("parent").getAsString())) {
                    bone.remove("parent");
                    changed = true;
                }
            }
        }
        renderer.loadCosmetic(slot, changed ? model.toString() : geometry, "shoulder", "body", width, height);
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

    public static LunarPose find(String hash) throws IOException {
        if (hash == null) return null;
        byte[] data = Library.PACKS.get(hash.replace("sha256:","").toLowerCase(Locale.ROOT));
        if (data == null) return null;
        try (Reader reader = new InputStreamReader(new GZIPInputStream(new ByteArrayInputStream(data)),StandardCharsets.UTF_8)) {
            return new LunarPose(JsonParser.parseReader(reader).getAsJsonObject());
        }
    }

    private static final class State {
        final Molang.Expr condition;
        final GeoAnimation clip;
        State(JsonObject def, Map<String,GeoAnimation> clips) {
            clip = clips.get(def.get("anim").getAsString());
            condition = def.has("plays_when") ? Molang.compile(def.get("plays_when").getAsString()) : Molang.constant(1);
        }
    }
    private final List<List<State>> controllers = new ArrayList<>();
    private final Map<String,int[]> offsets = new LinkedHashMap<>();
    private final Map<Long,Player> players = new LinkedHashMap<Long,Player>(16,.75f,true) {
        @Override protected boolean removeEldestEntry(Map.Entry<Long,Player> e) { return size()>128; }
    };
    public final String geometry;
    public final String animation;
    public final float duration;
    private int size;
    private boolean reported;

    public LunarPose(JsonObject program) {
        geometry = program.has("geometry") ? program.get("geometry").toString() : null;
        Map<String,GeoAnimation> clips = GeoAnimation.parse(program);
        float length = 0;
        for (JsonElement list : program.getAsJsonArray("controllers")) {
            List<State> states = new ArrayList<>();
            for (JsonElement item : list.getAsJsonArray()) {
                if (!item.getAsJsonObject().has("anim")) continue;
                State state = new State(item.getAsJsonObject(), clips);
                states.add(state);
                if (state.clip == null) continue;
                length = Math.max(length,(float)state.clip.length);
                state.clip.bones.forEach((name,channels) -> {
                    int[] ids = offsets.computeIfAbsent(name,k -> new int[]{-1,-1,-1});
                    for (int i=0;i<3;i++) if (channels[i]!=null && ids[i]<0) {
                        ids[i]=size;
                        size+=3;
                    }
                });
            }
            controllers.add(states);
        }
        if (size==0 || size>8192) throw new IllegalArgumentException("Invalid channel count "+size);
        duration=length;
        JsonObject bones=new JsonObject();
        if (program.has("mount") && program.get("mount").isJsonObject()) bones.add("veyra_mount",program.get("mount"));
        offsets.forEach((name,ids) -> {
            JsonObject bone = new JsonObject();
            for(int i=0;i<3;i++) if(ids[i]>=0) {
                JsonArray vector = new JsonArray();
                for(int j=0;j<3;j++) vector.add((i==2?"1+":"")+"query."+key(ids[i]+j));
                bone.add(CHANNELS[i],vector);
            }
            bones.add(name,bone);
        });
        JsonObject clip=new JsonObject(), animations=new JsonObject(), root=new JsonObject();
        clip.addProperty("loop",true);
        clip.add("bones",bones);
        animations.add("main",clip);
        root.addProperty("format_version","1.8.0");
        root.add("animations",animations);
        animation=root.toString();
    }

    private static String key(int i) {return "lf_"+i;}
    public int[] bind(Renderer renderer) {
        int[] ids=new int[size];
        for(int i=0;i<size;i++) {
            ids[i]=renderer.queryId(key(i));
            if(ids[i]<0) throw new IllegalArgumentException("Missing pose query");
        }
        return ids;
    }

    private final class Player implements Molang.Queries {
        final Molang.Scope scope = new Molang.Scope();
        final GeoAnimation[] active = new GeoAnimation[controllers.size()];
        final double[] started = new double[active.length];
        final float[] pose = new float[size];
        final Map<String,Double> values = new HashMap<>();
        double last = -1;
        Player() {
            scope.queries=this;
            scope.vars.put("option.size",5d);
        }
        @Override public double query(String name) {
            switch(name) {
                case "is_moving": return query("ground_speed")>0.01?1:0;
                case "absolute_speed": return Math.hypot(query("ground_speed"),query("vertical_speed"));
                case "instant_ground_speed": return Math.hypot(query("local_x_velocity"),query("local_z_velocity"));
                case "is_raining": name="is_in_rain";break;
                case "is_under_water": name="is_in_water";break;
                case "is_crouching": name="is_sneaking";break;
                case "is_running": name="is_sprinting";break;
                case "is_elytra_flying": name="is_gliding";break;
                case "instant_y_velocity": case "local_y_velocity": case "y_velocity": name="vertical_speed";break;
                case "local_x_velocity": name="local_x_velocity_smoothed";break;
                case "local_z_velocity": name="local_z_velocity_smoothed";break;
                case "head_x_rotation": name="target_x_rotation";break;
                case "head_y_rotation": name="target_y_rotation";break;
                case "ground_speed_smoothed": name="ground_speed";break;
                case "is_in_preview_model": name="is_in_gui";break;
            }
            return values.getOrDefault(name,0d);
        }
        void sample(double now, boolean continuous) {
            if(last<0) scope.vars.put("context.last_frame",now);
            last=now;
            Arrays.fill(pose,0f);
            Library.constants.eval(scope);
            for(int i=0;i<active.length;i++) {
                GeoAnimation clip=null;
                for(State s:controllers.get(i)) {
                    if(s.condition.eval(scope)!=0) { clip=s.clip;break; }
                }
                if(clip==null) continue;
                if(active[i]!=clip) {
                    // Looping aura effects keep their phase across preview slot changes,
                    // off-screen eviction and switches between the ground and flight rigs.
                    started[i]=continuous && clip.loop ? 0 : now;
                    active[i]=clip;
                }
                double t=now-started[i];
                if(clip.length>0) t=clip.loop?t%clip.length:Math.min(t,clip.length);
                scope.clipTime=t;
                for(Map.Entry<String,GeoAnimation.Channel[]> entry:clip.bones.entrySet()) {
                    int[] ids=offsets.get(entry.getKey());
                    GeoAnimation.Channel[] channels=entry.getValue();
                    for(int j=0;j<3;j++) if(channels[j]!=null) {
                        double[] vector=channels[j].eval(scope,t);
                        for(int axis=0;axis<3;axis++) {
                            double value=vector[axis]-(j==2?1:0);
                            if(Double.isFinite(value) && Math.abs(value)<1e6) pose[ids[j]+axis]=(float)value;
                        }
                    }
                }
            }
        }
    }

    public void write(long id,double now,boolean preview,String[] names,int[] sources,int[] target,float[] input,int base) {
        write(id,now,preview,names,sources,target,input,base,false);
    }

    public void write(long id,double now,boolean preview,String[] names,int[] sources,int[] target,float[] input,int base,boolean continuous) {
        Player player=players.get(id);
        if(player==null || now<player.last || now-player.last>30) {
            player=new Player();
            players.put(id,player);
        }
        if(now!=player.last || (continuous && player.query("is_in_gui")!=(preview?1d:0d))) {
            for(int i=0;i<names.length;i++) player.values.put(names[i],(double)input[base+sources[i]]);
            player.values.put("life_time",now);
            player.values.put("is_in_gui",preview?1d:0d);
            if(preview) {
                player.values.put("is_on_ground",1d);
                player.values.put("body_y_rotation",0d);
                player.values.put("target_x_rotation",0d);
                player.values.put("target_y_rotation",0d);
            }
            try {
                player.sample(now,continuous);
            } catch (RuntimeException invalid) {
                // A failed expression must never escape the render loop.
                Arrays.fill(player.pose,0f);
                if (!reported) {
                    reported=true;
                    Logger.getLogger("Veyra").warning("Invalid Lunar animation: "+invalid);
                }
            }
        }
        for(int i=0;i<size;i++) input[base+target[i]]=player.pose[i];
    }
}
