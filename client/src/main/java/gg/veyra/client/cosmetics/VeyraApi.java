package gg.veyra.client.cosmetics;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/** Minimal HTTP access to the public Veyra backend endpoints the client needs. */
final class VeyraApi {
    private static final String DEFAULT_BASE = "https://89.144.42.173/veyra";
    private static final Duration TIMEOUT = Duration.ofSeconds(15);

    /** Overridable for development, e.g. {@code -Dveyra.api=http://127.0.0.1:8795}. */
    static final String BASE = trimSlash(System.getProperty("veyra.api",
            System.getenv().getOrDefault("VEYRA_API_URL", DEFAULT_BASE)));

    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(TIMEOUT)
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    private VeyraApi() {}

    static String getText(String path) throws IOException, InterruptedException {
        return new String(send(request(path).GET().build()), java.nio.charset.StandardCharsets.UTF_8);
    }

    static byte[] getBytes(String path) throws IOException, InterruptedException {
        return send(request(path).GET().build());
    }

    static String postJson(String path, String json) throws IOException, InterruptedException {
        HttpRequest req = request(path)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json))
                .build();
        return new String(send(req), java.nio.charset.StandardCharsets.UTF_8);
    }

    private static HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create(BASE + path))
                .timeout(TIMEOUT)
                .header("User-Agent", "VeyraClient");
    }

    private static byte[] send(HttpRequest req) throws IOException, InterruptedException {
        HttpResponse<byte[]> res = HTTP.send(req, HttpResponse.BodyHandlers.ofByteArray());
        if (res.statusCode() / 100 != 2) {
            throw new IOException(req.method() + " " + req.uri().getPath() + " -> HTTP " + res.statusCode());
        }
        return res.body();
    }

    private static String trimSlash(String url) {
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }
}
