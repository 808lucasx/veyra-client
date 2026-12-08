// Publishes built Veyra mod jars as launcher bundles into the backend's static dir.
// Usage (from client/): java tools/MakeBundles.java build/libs/<version> ../backend/static https://89.144.42.173/veyra
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.regex.*;
import java.util.zip.*;

public class MakeBundles {
    static final String LOADER_VERSION = "0.19.5";
    /** Mod target -> launcher Minecraft version where they differ (26.1 ships as 26.1.2). */
    static final Map<String, String> MC_ALIASES = Map.of("26.1", "26.1.2");

    public static void main(String[] args) throws Exception {
        Path libs = Paths.get(args[0]), statik = Paths.get(args[1]);
        String base = args[2].replaceAll("/+$", "");
        Path mods = Files.createDirectories(statik.resolve("launcher/mods"));
        Path stable = Files.createDirectories(statik.resolve("launcher/bundles/stable"));
        Pattern jarName = Pattern.compile("veyra-(.+)\\+(.+)\\.jar");
        Map<String, Map<String, List<Map<String, String>>>> versions = new TreeMap<>();

        try (DirectoryStream<Path> jars = Files.newDirectoryStream(libs, "veyra-*.jar")) {
            for (Path jar : jars) {
                Matcher m = jarName.matcher(jar.getFileName().toString());
                if (!m.matches()) continue;
                String modVersion = m.group(1), target = m.group(2);
                String mc = MC_ALIASES.getOrDefault(target, target);
                String loader = target.equals("1.8.9") ? "ornithe" : "fabric";
                byte[] bytes = Files.readAllBytes(jar);
                Files.write(mods.resolve(jar.getFileName()), bytes);

                String index = "{\n"
                    + "  \"formatVersion\": 1,\n  \"game\": \"minecraft\",\n"
                    + "  \"versionId\": \"" + modVersion + "\",\n"
                    + "  \"name\": \"Veyra Client " + mc + " " + cap(loader) + " [Veyra]\",\n"
                    + "  \"category\": \"Veyra\",\n  \"enabled\": true,\n"
                    + "  \"dependencies\": {\"minecraft\": \"" + mc + "\", \""
                    + (loader.equals("fabric") ? "fabric-loader" : "ornithe") + "\": \"" + LOADER_VERSION + "\"},\n"
                    + "  \"files\": [{\n"
                    + "    \"path\": \"mods/" + jar.getFileName() + "\",\n"
                    + "    \"hashes\": {\"sha1\": \"" + hex("SHA-1", bytes) + "\", \"sha512\": \"" + hex("SHA-512", bytes) + "\"},\n"
                    + "    \"downloads\": [\"" + base + "/dist/launcher/mods/" + jar.getFileName() + "\"],\n"
                    + "    \"fileSize\": " + bytes.length + ",\n"
                    + "    \"enabled\": true,\n    \"hidden\": true,\n    \"id\": \"veyra\",\n"
                    + "    \"overrides\": {\"name\": \"Veyra Client\", \"description\": \"Free Veyra cosmetics, visible to every Veyra player.\", \"authors\": [\"Veyra contributors\"]}\n"
                    + "  }]\n}\n";

                String packName = "veyra-" + mc + "-" + loader + ".mrpack";
                ByteArrayOutputStream zipped = new ByteArrayOutputStream();
                try (ZipOutputStream zip = new ZipOutputStream(zipped)) {
                    ZipEntry entry = new ZipEntry("modrinth.index.json");
                    entry.setTime(0); // reproducible archives keep the same sha1
                    zip.putNextEntry(entry);
                    zip.write(index.getBytes(StandardCharsets.UTF_8));
                    zip.closeEntry();
                }
                byte[] pack = zipped.toByteArray();
                Files.write(stable.resolve(packName), pack);
                versions.computeIfAbsent(mc, k -> new TreeMap<>()).computeIfAbsent(loader, k -> new ArrayList<>())
                    .add(Map.of("path", "/launcher/bundles/stable/" + packName, "sha1", hex("SHA-1", pack)));
                System.out.println(packName);
            }
        }

        StringBuilder meta = new StringBuilder("{\n  \"versions\": {");
        String sep = "\n";
        for (var mc : versions.entrySet()) {
            meta.append(sep).append("    \"").append(mc.getKey()).append("\": {");
            String lsep = "\n";
            for (var loader : mc.getValue().entrySet()) {
                meta.append(lsep).append("      \"").append(loader.getKey()).append("\": [");
                String esep = "";
                for (var e : loader.getValue()) {
                    meta.append(esep).append("{\"path\": \"").append(e.get("path")).append("\", \"sha1\": \"").append(e.get("sha1")).append("\"}");
                    esep = ", ";
                }
                meta.append("]");
                lsep = ",\n";
            }
            meta.append("\n    }");
            sep = ",\n";
        }
        meta.append("\n  }\n}\n");
        for (String channel : List.of("stable", "nightly")) {
            Files.writeString(Files.createDirectories(statik.resolve("launcher/bundles/" + channel)).resolve("metadata.json"), meta);
        }
    }

    static String cap(String s) { return Character.toUpperCase(s.charAt(0)) + s.substring(1); }

    static String hex(String algorithm, byte[] data) throws Exception {
        StringBuilder sb = new StringBuilder();
        for (byte b : MessageDigest.getInstance(algorithm).digest(data)) sb.append(String.format("%02x", b));
        return sb.toString();
    }
}
