package gg.veyra.client.cosmetics;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import gg.veyra.client.VeyraClient;

import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Veyra cosmetics state: the catalog, who has what equipped, and the downloaded assets.
 *
 * <p>All network work runs on one background daemon thread. The render thread only reads
 * the concurrent maps, and asking for an unknown player queues a batched lookup.
 * Every Veyra cosmetic is free: the backend has no entitlements and the client checks none.
 */
public final class Cosmetics {
    /** A cosmetic whose asset has been downloaded and verified. */
    public record Asset(String id, String sha1, byte[] png) {}

    private record Def(String slot, String assetPath, String sha1) {}

    private record Equipped(Map<String, String> slots, long expiresAt) {}

    private static final long EQUIPPED_TTL_MS = 90_000;
    private static final long RETRY_MS = 30_000;
    private static final long CATALOG_REFRESH_MIN = 10;
    private static final int MAX_BATCH = 200;

    private static final Map<String, Def> catalog = new ConcurrentHashMap<>();
    private static final Map<UUID, Equipped> equipped = new ConcurrentHashMap<>();
    private static final Set<UUID> queued = ConcurrentHashMap.newKeySet();
    private static final Map<String, Asset> assets = new ConcurrentHashMap<>();
    private static final Map<String, Long> assetFailures = new ConcurrentHashMap<>();
    private static final Set<String> downloading = ConcurrentHashMap.newKeySet();

    private static ScheduledExecutorService io;

    private Cosmetics() {}

    public static synchronized void start() {
        if (io != null) return;
        io = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "Veyra Cosmetics");
            t.setDaemon(true);
            t.setPriority(Thread.MIN_PRIORITY);
            return t;
        });
        io.scheduleWithFixedDelay(Cosmetics::refreshCatalog, 0, CATALOG_REFRESH_MIN, TimeUnit.MINUTES);
        io.scheduleWithFixedDelay(Cosmetics::flushLookups, 1, 1, TimeUnit.SECONDS);
    }

    /**
     * The verified asset equipped by {@code player} in {@code slot}, or null.
     * Cheap and non-blocking, safe to call every frame.
     */
    public static Asset equippedAsset(UUID player, String slot) {
        // Only Mojang accounts (UUID v4) can sign in to Veyra; skips NPCs and offline players
        if (player.version() != 4) return null;
        Equipped entry = equipped.get(player);
        long now = System.currentTimeMillis();
        if (entry == null || entry.expiresAt <= now) {
            queued.add(player);
            if (entry == null) return null;
        }
        String id = entry.slots.get(slot);
        if (id == null) return null;
        Asset asset = assets.get(id);
        if (asset == null) requestAsset(id);
        return asset;
    }

    private static void requestAsset(String id) {
        Def def = catalog.get(id);
        if (def == null || io == null) return;
        Long failedAt = assetFailures.get(id);
        if (failedAt != null && System.currentTimeMillis() - failedAt < RETRY_MS) return;
        if (!downloading.add(id)) return;
        io.execute(() -> {
            try {
                byte[] png = VeyraApi.getBytes("/dist/" + def.assetPath);
                if (!def.sha1.equalsIgnoreCase(sha1(png))) {
                    throw new IllegalStateException("checksum mismatch");
                }
                assets.put(id, new Asset(id, def.sha1, png));
                assetFailures.remove(id);
            } catch (Exception e) {
                assetFailures.put(id, System.currentTimeMillis());
                VeyraClient.LOGGER.warn("Could not download cosmetic {}: {}", id, e.toString());
            } finally {
                downloading.remove(id);
            }
        });
    }

    @SuppressWarnings("deprecation") // JsonParser#parse is the only API Gson 2.2.4 (1.8.9) has
    private static void refreshCatalog() {
        try {
            JsonObject root = new JsonParser().parse(VeyraApi.getText("/v1/cosmetics")).getAsJsonObject();
            Map<String, Def> fresh = new HashMap<>();
            for (JsonElement el : root.getAsJsonArray("cosmetics")) {
                JsonObject c = el.getAsJsonObject();
                fresh.put(c.get("id").getAsString(),
                        new Def(c.get("slot").getAsString(), c.get("asset").getAsString(), c.get("sha1").getAsString()));
            }
            // Drop assets whose file changed so they are fetched again
            assets.entrySet().removeIf(e -> {
                Def def = fresh.get(e.getKey());
                return def == null || !def.sha1.equalsIgnoreCase(e.getValue().sha1());
            });
            boolean first = catalog.isEmpty();
            catalog.keySet().retainAll(fresh.keySet());
            catalog.putAll(fresh);
            if (first) VeyraClient.LOGGER.info("Loaded {} Veyra cosmetics", fresh.size());
        } catch (Exception e) {
            VeyraClient.LOGGER.warn("Could not load the Veyra cosmetics catalog: {}", e.toString());
        }
    }

    @SuppressWarnings("deprecation")
    private static void flushLookups() {
        if (queued.isEmpty()) return;
        long now = System.currentTimeMillis();
        if (equipped.size() > 2_000) equipped.values().removeIf(e -> e.expiresAt < now);
        List<UUID> batch = new ArrayList<>(Math.min(queued.size(), MAX_BATCH));
        for (UUID id : queued) {
            if (batch.size() == MAX_BATCH) break;
            batch.add(id);
        }
        batch.forEach(queued::remove);

        try {
            JsonArray uuids = new JsonArray();
            for (UUID id : batch) uuids.add(new com.google.gson.JsonPrimitive(id.toString()));
            JsonObject body = new JsonObject();
            body.add("uuids", uuids);
            JsonObject res = new JsonParser().parse(VeyraApi.postJson("/v1/cosmetics/equipped", body.toString()))
                    .getAsJsonObject();
            for (UUID id : batch) {
                JsonElement loadout = res.get(id.toString().replace("-", ""));
                Map<String, String> slots = Collections.emptyMap();
                if (loadout != null && loadout.isJsonObject()) {
                    slots = new HashMap<>();
                    for (Map.Entry<String, JsonElement> slot : loadout.getAsJsonObject().entrySet()) {
                        slots.put(slot.getKey(), slot.getValue().getAsString());
                    }
                }
                equipped.put(id, new Equipped(slots, now + EQUIPPED_TTL_MS));
            }
        } catch (Exception e) {
            // Keep stale data visible and back off before asking again
            for (UUID id : batch) {
                Equipped old = equipped.get(id);
                equipped.put(id, new Equipped(old == null ? Collections.emptyMap() : old.slots, now + RETRY_MS));
            }
            VeyraClient.LOGGER.warn("Could not look up Veyra cosmetics: {}", e.toString());
        }
    }

    private static String sha1(byte[] data) throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-1").digest(data);
        StringBuilder hex = new StringBuilder(digest.length * 2);
        for (byte b : digest) hex.append(Character.forDigit((b >> 4) & 0xF, 16)).append(Character.forDigit(b & 0xF, 16));
        return hex.toString();
    }
}
