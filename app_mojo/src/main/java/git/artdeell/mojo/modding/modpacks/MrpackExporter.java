package git.artdeell.mojo.modding.modpacks;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Locale;
import java.util.UUID;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Creates a local-transfer Modrinth archive without downloading or updating mods.
 */
public final class MrpackExporter {
    private MrpackExporter() {}

    private static final Gson GSON = new Gson();
    private static final String ID_PATTERN = "[A-Za-z0-9][A-Za-z0-9._+-]{0,127}";

    public static JsonObject readDependencies(File versionsDirectory, String versionId) throws IOException {
        if (versionId == null || !versionId.matches(ID_PATTERN))
            throw new IOException("Select an installed modded Minecraft version first.");

        File versions = versionsDirectory.getCanonicalFile();
        File version = new File(new File(versions, versionId), versionId + ".json");
        if (!version.getCanonicalFile().equals(version))
            throw new IOException("Invalid version metadata path.");

        JsonObject metadata;
        try (Reader reader = new InputStreamReader(new FileInputStream(version), StandardCharsets.UTF_8)) {
            metadata = GSON.fromJson(reader, JsonObject.class);
        } catch (JsonParseException e) {
            throw new IOException("Invalid Minecraft version metadata.", e);
        }
        if (metadata == null) throw new IOException("Missing Minecraft version metadata.");
        String minecraft = string(metadata, "inheritsFrom");
        if (minecraft == null || !minecraft.matches(ID_PATTERN))
            throw new IOException("Only installed Fabric, Quilt, Forge and NeoForge profiles are supported.");

        String loader = null;
        String loaderVersion = null;
        JsonArray libraries = metadata.getAsJsonArray("libraries");
        if (libraries != null) {
            for (JsonElement library : libraries) {
                if (!library.isJsonObject()) continue;
                String coordinate = string(library.getAsJsonObject(), "name");
                if (coordinate == null) continue;
                String[] parts = coordinate.split(":");
                if (parts.length < 3) continue;
                String key = parts[0] + ":" + parts[1];
                String candidate = null;
                String value = parts[2];
                switch (key) {
                    case "net.fabricmc:fabric-loader":
                        candidate = "fabric-loader";
                        break;
                    case "org.quiltmc:quilt-loader":
                        candidate = "quilt-loader";
                        break;
                    case "net.neoforged:neoforge":
                        candidate = "neoforge";
                        break;
                    case "net.minecraftforge:forge":
                        candidate = "forge";
                        if (value.startsWith(minecraft + "-"))
                            value = value.substring(minecraft.length() + 1);
                        break;
                }
                if (candidate == null) continue;
                // Quilt can include the Fabric loader as a compatibility library.
                if ("quilt-loader".equals(loader) && "fabric-loader".equals(candidate))
                    continue;
                if (loader != null && !loader.equals(candidate) &&
                        !("fabric-loader".equals(loader) && "quilt-loader".equals(candidate)))
                    throw new IOException("Conflicting loader versions.");
                if (candidate.equals(loader) && !value.equals(loaderVersion))
                    throw new IOException("Conflicting loader versions.");
                loader = candidate;
                loaderVersion = value;
            }
        }

        // Modern Forge/NeoForge profiles can omit the loader artifact from libraries.
        if (loader == null) {
            if (versionId.startsWith("neoforge-")) {
                loader = "neoforge";
                loaderVersion = versionId.substring("neoforge-".length());
            } else if (versionId.startsWith(minecraft + "-forge-")) {
                loader = "forge";
                loaderVersion = versionId.substring((minecraft + "-forge-").length());
            }
        }
        if (loaderVersion == null || !loaderVersion.matches(ID_PATTERN))
            throw new IOException("Unable to determine a supported mod loader version.");

        JsonObject dependencies = new JsonObject();
        dependencies.addProperty("minecraft", minecraft);
        dependencies.addProperty(loader, loaderVersion);
        return dependencies;
    }

    private static String string(JsonObject object, String key) {
        JsonElement value = object.get(key);
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()
                ? value.getAsString() : null;
    }

    public static void write(File gameDirectory, String name, JsonObject dependencies,
                             boolean includeConfig, boolean includePacks, OutputStream output) throws IOException {
        File root = gameDirectory.getCanonicalFile();
        if (!root.isDirectory()) throw new IOException("Instance directory does not exist.");
        JsonObject index = new JsonObject();
        index.addProperty("formatVersion", 1);
        index.addProperty("game", "minecraft");
        index.addProperty("versionId", UUID.randomUUID().toString());
        index.addProperty("name", name == null || name.trim().isEmpty() ? "My modpack" : name.trim());
        index.add("dependencies", dependencies);
        index.add("files", new JsonArray());

        try (ZipOutputStream zip = new ZipOutputStream(output)) {
            zip.setLevel(Deflater.BEST_SPEED);
            zip.putNextEntry(new ZipEntry("modrinth.index.json"));
            zip.write(GSON.toJson(index).getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
            byte[] buffer = new byte[32768];
            addDirectory(zip, root, new File(root, "mods"), "mods", buffer, 0);
            if (includeConfig) {
                addDirectory(zip, root, new File(root, "config"), "config", buffer, 0);
                addDirectory(zip, root, new File(root, "defaultconfigs"), "defaultconfigs", buffer, 0);
            }
            if (includePacks) {
                addDirectory(zip, root, new File(root, "resourcepacks"), "resourcepacks", buffer, 0);
                addDirectory(zip, root, new File(root, "shaderpacks"), "shaderpacks", buffer, 0);
            }
        }
    }

    private static void addDirectory(ZipOutputStream zip, File root, File directory,
                                     String relative, byte[] buffer, int depth) throws IOException {
        if (!directory.exists()) return;
        if (depth > 32 || !directory.isDirectory() || !safe(root, directory))
            throw new IOException("Unsafe directory: " + relative);
        File[] entries = directory.listFiles();
        if (entries == null) throw new IOException("Cannot read " + relative);
        Arrays.sort(entries, (first, second) -> first.getName().compareTo(second.getName()));
        for (File file : entries) {
            String fileName = file.getName();
            String path = relative + "/" + fileName;
            if (fileName.startsWith(".") || fileName.indexOf('\\') >= 0 ||
                    fileName.indexOf(':') >= 0 || !safe(root, file)) continue;
            if ((path.startsWith("config/") || path.startsWith("defaultconfigs/"))
                    && privateName(fileName)) continue;
            if (file.isDirectory()) {
                addDirectory(zip, root, file, path, buffer, depth + 1);
                continue;
            }
            if (!file.isFile() || !includeFile(path)) continue;
            zip.putNextEntry(new ZipEntry("overrides/" + path));
            try (FileInputStream input = new FileInputStream(file)) {
                int read;
                while ((read = input.read(buffer)) != -1) zip.write(buffer, 0, read);
            }
            zip.closeEntry();
        }
    }

    private static boolean safe(File root, File file) throws IOException {
        File canonical = file.getCanonicalFile();
        return canonical.equals(file) && canonical.getPath().startsWith(root.getPath() + File.separator);
    }

    private static boolean privateName(String fileName) {
        String name = fileName.toLowerCase(Locale.ROOT);
        return name.contains("token") || name.contains("secret") || name.contains("password")
                || name.contains("credential") || name.contains("api-key") || name.contains("apikey")
                || name.contains("api_key") || name.startsWith("mrdot")
                || name.endsWith(".pem") || name.endsWith(".key");
    }

    private static boolean includeFile(String path) {
        String lower = path.toLowerCase(Locale.ROOT);
        if (lower.startsWith("mods/")) return lower.endsWith(".jar");
        if (lower.startsWith("config/") || lower.startsWith("defaultconfigs/"))
            return lower.endsWith(".json") || lower.endsWith(".json5") || lower.endsWith(".toml")
                    || lower.endsWith(".cfg") || lower.endsWith(".conf") || lower.endsWith(".properties")
                    || lower.endsWith(".yaml") || lower.endsWith(".yml") || lower.endsWith(".txt");
        // Include zip packs and unpacked packs, but never exported archives or disabled packs.
        return !lower.endsWith(".disabled") && !lower.endsWith(".mrpack");
    }
}
