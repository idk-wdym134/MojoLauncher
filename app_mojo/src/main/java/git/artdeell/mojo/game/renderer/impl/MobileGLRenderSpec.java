package git.artdeell.mojo.game.renderer.impl;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.DocumentsContract;
import android.util.Log;

import git.artdeell.mojo.Logger;
import git.artdeell.mojo.R;
import git.artdeell.mojo.game.renderer.RenderSpec;
import git.artdeell.mojo.game.renderer.def.Renderers;
import git.artdeell.mojo.utils.JREUtils;
import git.artdeell.mojoexec.MojoExec;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

/** Opt-in MobileGL UI adapter. Only the reviewed English Edition native payload is accepted. */
public final class MobileGLRenderSpec implements RenderSpec {
    public static final String PACKAGE = "top.mobilegl.plugin.ui";
    private static final String LIBRARY = "libRendererProxy.so";
    private static final String TAG = "ExternalRenderer";
    // MobileGL's debug signing key is public; the certificate alone is NOT a trust boundary.
    // Pin every native payload from English Edition CI run 49763138964, artifact 16983080767.
    private static final String CERT_SHA256 = "c8ef5e480ca49aa1ecd4ff0cbee07339a2f8ce49445c58ab665540ed4c6259cc";
    private static final String[] LIBS = {LIBRARY, "libMobileGL.so", "libMobileGLServer.so", "libSfpew_real.so"};
    private static final String[] HASHES = {
        "35ab9c45b5830537835f4f6c591ac77f8bde7b8142fdf1ff618825d4c97fbdf0",
        "a3e8af971b1204aa421455625d4770f692346396221861a501a9d6ef5cf05944",
        "e4fb8aad1de99fc79e16975a6e6e88a28c55380a58694220aa472bb6b48f335c",
        "b42327feb46a2fc3ade577b5f2efee6ce9edd65bedd469115187a7e5b73e5b53"
    };
    private static final String PREFS = "mobilegl_external";
    private static final String FOLDER = "config_folder";
    private static final int MAX_CONFIG = 65536;
    private File nativeLibrary;
    private String pluginVersion;
    private Map<String, String> config;
    private File configSnapshot;
    private String launchError;

    @Override public String name() { return "MobileGL (external)"; }
    @Override public int displayName() { return R.string.mcl_setting_renderer_mobilegl_ext; }
    @Override public String tag() { return Renderers.MOBILEGL_RENDERER; }
    @Override public String library() { return LIBRARY; }
    @Override public String librarySearchPath() {
        return nativeLibrary == null ? null : nativeLibrary.getParent();
    }

    private static String hex(byte[] bytes) {
        StringBuilder result = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            result.append(Character.forDigit((b >> 4) & 15, 16));
            result.append(Character.forDigit(b & 15, 16));
        }
        return result.toString();
    }

    private static boolean expectedSigner(PackageInfo info) throws Exception {
        Signature[] signatures;
        if (Build.VERSION.SDK_INT >= 28) {
            if (info.signingInfo == null) return false;
            signatures = info.signingInfo.getApkContentsSigners();
        } else {
            signatures = info.signatures;
        }
        return signatures != null && signatures.length == 1 &&
                CERT_SHA256.equals(hex(MessageDigest.getInstance("SHA-256").digest(signatures[0].toByteArray())));
    }

    private static boolean arm64Elf(File file) throws IOException {
        if (!file.isFile() || !file.canRead()) return false;
        byte[] h = new byte[20];
        try (DataInputStream in = new DataInputStream(new FileInputStream(file))) {
            in.readFully(h);
        }
        return h[0] == 0x7f && h[1] == 'E' && h[2] == 'L' && h[3] == 'F'
                && h[4] == 2 && h[5] == 1 && (h[18] & 255) == 183 && h[19] == 0;
    }

    private static String hashFile(File file) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (InputStream in = new FileInputStream(file)) {
            byte[] buf = new byte[32768];
            int count;
            while ((count = in.read(buf)) != -1) digest.update(buf, 0, count);
        }
        return hex(digest.digest());
    }

    @Override
    public boolean compatibleDevice(Context context) {
        nativeLibrary = null;
        pluginVersion = null;
        if (Build.VERSION.SDK_INT < 26 || !android.os.Process.is64Bit()
                || !Arrays.asList(Build.SUPPORTED_ABIS).contains("arm64-v8a")
                || JREUtils.getDetectedVersion() < 3) return false;
        try {
            int flags = Build.VERSION.SDK_INT >= 28
                    ? PackageManager.GET_SIGNING_CERTIFICATES : PackageManager.GET_SIGNATURES;
            PackageInfo info = context.getPackageManager().getPackageInfo(PACKAGE, flags);
            if (info.applicationInfo == null || !info.applicationInfo.enabled
                    || info.applicationInfo.nativeLibraryDir == null || !expectedSigner(info)) {
                Log.w(TAG, "MobileGL package rejected: unexpected signer or application state");
                return false;
            }
            File dir = new File(info.applicationInfo.nativeLibraryDir);
            for (String lib : LIBS) if (!arm64Elf(new File(dir, lib))) return false;
            nativeLibrary = new File(dir, LIBRARY);
            pluginVersion = info.versionName;
            return true;
        } catch (PackageManager.NameNotFoundException ignored) {
            return false;
        } catch (Exception e) {
            Log.w(TAG, "MobileGL discovery failed", e);
            return false;
        }
    }

    private static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** Persist a read-only Storage Access Framework tree grant; no all-files permission. */
    public static void rememberFolder(Context context, Uri uri, int flags) throws IOException {
        if (uri == null || (flags & Intent.FLAG_GRANT_READ_URI_PERMISSION) == 0)
            throw new IOException("Read access was not granted");
        // Limit this grant to the actual shared MobileGL directory.
        if (!DocumentsContract.isTreeUri(uri)
                || !"com.android.externalstorage.documents".equals(uri.getAuthority())
                || !"primary:MobileGL".equals(DocumentsContract.getTreeDocumentId(uri))) {
            throw new IOException("Select the MobileGL folder in internal storage");
        }
        context.getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try (InputStream in = openFromTree(context, uri)) {
            if (in == null) throw new IOException("runtime.conf missing; open MobileGL UI and save settings first");
            readBounded(in);
        }
        if (!preferences(context).edit().putString(FOLDER, uri.toString()).commit())
            throw new IOException("Could not save folder access");
    }

    private static InputStream openFromTree(Context context, Uri tree) throws IOException {
        String treeId = DocumentsContract.getTreeDocumentId(tree);
        Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, treeId);
        String[] projection = {DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME};
        try (Cursor cursor = context.getContentResolver().query(children, projection, null, null, null)) {
            if (cursor != null) {
                while (cursor.moveToNext()) {
                    if ("runtime.conf".equals(cursor.getString(1))) {
                        Uri document = DocumentsContract.buildDocumentUriUsingTree(tree, cursor.getString(0));
                        return context.getContentResolver().openInputStream(document);
                    }
                }
            }
        }
        throw new IOException("runtime.conf not found in MobileGL folder");
    }

    private static String readBounded(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int count;
        while ((count = in.read(buffer)) != -1) {
            if (out.size() + count > MAX_CONFIG) throw new IOException("MobileGL config exceeds 64 KiB");
            out.write(buffer, 0, count);
        }
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }

    private static String readConfig(Context context) throws IOException {
        String uri = preferences(context).getString(FOLDER, null);
        if (uri != null) {
            try (InputStream in = openFromTree(context, Uri.parse(uri))) {
                if (in == null) throw new IOException("Cannot read MobileGL configuration");
                return readBounded(in);
            }
        }
        File file = new File(Environment.getExternalStorageDirectory(), "MobileGL/runtime.conf");
        if (file.isFile() && file.canRead()) {
            try (InputStream in = new FileInputStream(file)) { return readBounded(in); }
        }
        throw new IOException("Link the MobileGL folder in MJLauncher settings");
    }

    private static Map<String, String> defaults() {
        Map<String, String> values = new LinkedHashMap<>();
        values.put("MOBILEGL_DISABLE_TIMERQUERY", "0");
        values.put("MOBILEGL_SUBGROUP_EMULATION", "Auto");
        values.put("MOBILEGL_COHERENT_AS_FLUSH", "0");
        values.put("MOBILEGL_RELAXED_SEMANTICS", "0");
        values.put("MOBILEGL_DISABLE_LARGE_BUFFER_ADOPTION", "0");
        values.put("MOBILEGL_ASYNC_SHADER_COMPILE", "Auto");
        values.put("MOBILEGL_ASYNC_SHADER_COMPILE_THREADS", "0");
        values.put("MOBILEGL_FRAMES_IN_FLIGHT", "3");
        values.put("MOBILEGL_GPU_HANG_BUDGET_MS", "2000");
        values.put("MOBILEGL_SHADER_CACHE", "Auto");
        values.put("MOBILEGL_ENABLE_SPIRV_VALIDATION", "0");
        values.put("MOBILEGL_PIPE_STATS", "0");
        values.put("MOBILEGL_FPS_LOG", "0");
        values.put("MOBILEGL_PIPE_STATS_PERIOD", "120");
        values.put("MOBILEGL_BACKEND_TYPE", "DirectVulkan");
        values.put("MOBILEGL_MAGMA_R11G11B10F_FALLBACK", "0");
        values.put("MOBILEGL_MAGMA_EXTRA_SWAPCHAIN_IMAGES", "0");
        values.put("MOBILEGL_MAGMA_SPLIT_SLICE_COPIES", "Auto");
        values.put("MOBILEGL_MAGMA_PASS_CACHE", "Auto");
        values.put("MOBILEGL_MAGMA_REEMIT_STATE_AFTER_DISCARD", "Auto");
        values.put("MOBILEGL_MAGMA_DISABLE_BLENDED_DEPTH_WRITE", "Auto");
        values.put("MOBILEGL_MAGMA_E5_RAW_READS", "Auto");
        values.put("MOBILEGL_ESPRYT_ENABLE_TEXTURE_VIEW", "0");
        values.put("MOBILEGL_ESPRYT_USE_ANGLE", "0");
        values.put("MOBILEGL_ESPRYT_DISABLE_UPLOAD_RING", "0");
        values.put("MOBILEGL_ESPRYT_AVOID_SAMPLER_MIPMAP_MIN_FILTER", "0");
        values.put("MOBILEGL_ESPRYT_VAO_SHADOW", "Auto");
        values.put("MOBILEGL_ESPRYT_DEFER_GEOMETRY_EMITS", "Auto");
        values.put("MOBILEGL_PIPE_INDEX_MIRROR_MB", "64");
        values.put("SFPEW_EGL", "libMobileGL.so");
        values.put("SFPEW_RELAXED_CONTEXT", "0");
        values.put("SFPEW_NO_MULTIDRAWARRAYS", "0");
        values.put("SFPEW_MANUAL_MIPGEN", "1");
        return values;
    }

    private static boolean validValue(String key, String value) {
        switch (key) {
            case "MOBILEGL_DISABLE_TIMERQUERY": return value.equals("0") || value.equals("1");
            case "MOBILEGL_SUBGROUP_EMULATION": return value.equals("Auto") || value.equals("ForceOn") || value.equals("ForceOff");
            case "MOBILEGL_COHERENT_AS_FLUSH": return value.equals("0") || value.equals("1");
            case "MOBILEGL_RELAXED_SEMANTICS": return value.equals("0") || value.equals("1");
            case "MOBILEGL_DISABLE_LARGE_BUFFER_ADOPTION": return value.equals("0") || value.equals("1");
            case "MOBILEGL_ASYNC_SHADER_COMPILE": return value.equals("Auto") || value.equals("ForceOn") || value.equals("ForceOff");
            case "MOBILEGL_ASYNC_SHADER_COMPILE_THREADS": return value.matches("[0-9]{1,9}");
            case "MOBILEGL_FRAMES_IN_FLIGHT": return value.matches("[0-9]{1,9}");
            case "MOBILEGL_GPU_HANG_BUDGET_MS": return value.matches("[0-9]{1,9}");
            case "MOBILEGL_SHADER_CACHE": return value.equals("Auto") || value.equals("ForceOn") || value.equals("ForceOff");
            case "MOBILEGL_ENABLE_SPIRV_VALIDATION": return value.equals("0") || value.equals("1");
            case "MOBILEGL_PIPE_STATS": return value.equals("0") || value.equals("1");
            case "MOBILEGL_FPS_LOG": return value.equals("0") || value.equals("1");
            case "MOBILEGL_PIPE_STATS_PERIOD": return value.matches("[0-9]{1,9}");
            case "MOBILEGL_BACKEND_TYPE": return value.equals("DirectVulkan") || value.equals("DirectGLES");
            case "MOBILEGL_MAGMA_R11G11B10F_FALLBACK": return value.equals("0") || value.equals("1");
            case "MOBILEGL_MAGMA_EXTRA_SWAPCHAIN_IMAGES": return value.matches("[0-9]{1,9}");
            case "MOBILEGL_MAGMA_SPLIT_SLICE_COPIES": return value.equals("Auto") || value.equals("ForceOn") || value.equals("ForceOff");
            case "MOBILEGL_MAGMA_PASS_CACHE": return value.equals("Auto") || value.equals("ForceOn") || value.equals("ForceOff");
            case "MOBILEGL_MAGMA_REEMIT_STATE_AFTER_DISCARD": return value.equals("Auto") || value.equals("ForceOn") || value.equals("ForceOff");
            case "MOBILEGL_MAGMA_DISABLE_BLENDED_DEPTH_WRITE": return value.equals("Auto") || value.equals("ForceOn") || value.equals("ForceOff");
            case "MOBILEGL_MAGMA_E5_RAW_READS": return value.equals("Auto") || value.equals("ForceOn") || value.equals("ForceOff");
            case "MOBILEGL_ESPRYT_ENABLE_TEXTURE_VIEW": return value.equals("0") || value.equals("1");
            case "MOBILEGL_ESPRYT_USE_ANGLE": return value.equals("0") || value.equals("1");
            case "MOBILEGL_ESPRYT_DISABLE_UPLOAD_RING": return value.equals("0") || value.equals("1");
            case "MOBILEGL_ESPRYT_AVOID_SAMPLER_MIPMAP_MIN_FILTER": return value.equals("0") || value.equals("1");
            case "MOBILEGL_ESPRYT_VAO_SHADOW": return value.equals("Auto") || value.equals("ForceOn") || value.equals("ForceOff");
            case "MOBILEGL_ESPRYT_DEFER_GEOMETRY_EMITS": return value.equals("Auto") || value.equals("ForceOn") || value.equals("ForceOff");
            case "MOBILEGL_PIPE_INDEX_MIRROR_MB": return value.matches("[0-9]{1,9}");
            case "SFPEW_EGL": return value.equals("libMobileGL.so") || value.equals("libEGL.so");
            case "SFPEW_RELAXED_CONTEXT": return value.equals("0") || value.equals("1");
            case "SFPEW_NO_MULTIDRAWARRAYS": return value.equals("0") || value.equals("1");
            case "SFPEW_MANUAL_MIPGEN": return value.equals("0") || value.equals("1");
            default: return false;
        }
    }

    // Keep plugin-defined options only. Never propagate arbitrary file paths or environment keys.
    static Map<String, String> parseConfig(String text) throws IOException {
        Map<String, String> values = defaults();
        boolean hasBackend = false;
        String mode = "direct";
        for (String line : text.split("\\r?\\n")) {
            line = line.trim();
            if (line.isEmpty() || line.startsWith("#")) continue;
            int separator = line.indexOf('=');
            if (separator < 1) continue;
            String key = line.substring(0, separator).trim();
            String value = line.substring(separator + 1).trim();
            if ("RENDERER_SO".equals(key) && !value.isEmpty())
                throw new IOException("Imported MobileGL libraries are not supported in this build");
            if ("RENDERER_MODE".equals(key)) {
                if (!"direct".equals(value) && !"sfpew".equals(value))
                    throw new IOException("Unsupported renderer mode");
                mode = value;
            }
            if (!values.containsKey(key)) continue;
            if (!validValue(key, value)) throw new IOException("Invalid MobileGL option: " + key);
            values.put(key, value);
            if ("MOBILEGL_BACKEND_TYPE".equals(key)) hasBackend = true;
        }
        if (!hasBackend) throw new IOException("Missing MobileGL backend; save settings in MobileGL UI");
        values.put("RENDERER_MODE", mode);
        values.put("SFPEW_ENABLED", "sfpew".equals(mode) ? "1" : "0");
        values.put("RENDERER_SO", "");
        values.put("RENDERER_SHA256", "");
        values.put("RENDERER_ALLOW_FALLBACK", "0");
        values.put("LIBGL_ES", "3");
        values.put("POJAV_RENDERER", "opengles3");
        return values;
    }

    public boolean prepareLaunch(Context context) {
        config = null;
        configSnapshot = null;
        launchError = null;
        try {
            if (!compatibleDevice(context)) throw new IOException("MobileGL English Edition ARM64 plugin missing or incompatible");
            File dir = nativeLibrary.getParentFile();
            for (int i = 0; i < LIBS.length; i++) {
                if (!HASHES[i].equals(hashFile(new File(dir, LIBS[i]))))
                    throw new IOException("Unrecognized MobileGL native payload: " + LIBS[i]);
            }
            config = parseConfig(readConfig(context));
            // Use a private, validated snapshot so shared-file changes cannot alter native loading mid-launch.
            File privateDir = new File(context.getFilesDir(), "mobilegl-external");
            if (!privateDir.isDirectory() && !privateDir.mkdirs()) throw new IOException("Cannot create MobileGL runtime directory");
            File snapshot = new File(privateDir, "runtime.conf");
            try (FileOutputStream out = new FileOutputStream(snapshot)) {
                for (Map.Entry<String, String> entry : config.entrySet()) {
                    out.write((entry.getKey() + "=" + entry.getValue() + "\n").getBytes(StandardCharsets.UTF_8));
                }
            }
            configSnapshot = snapshot;
            Logger.appendToLog("[ExternalRenderer] MobileGL verified version=" + pluginVersion
                    + " backend=" + config.get("MOBILEGL_BACKEND_TYPE")
                    + " ANGLE=" + config.get("MOBILEGL_ESPRYT_USE_ANGLE")
                    + " mode=" + config.get("RENDERER_MODE"));
            return true;
        } catch (Exception e) {
            launchError = e.getMessage() == null ? e.toString() : e.getMessage();
            Logger.appendToLog("[ExternalRenderer] MobileGL unavailable: " + launchError);
            Log.w(TAG, "MobileGL setup failed", e);
            return false;
        }
    }

    public boolean wrapperEnabled() { return config != null && "sfpew".equals(config.get("RENDERER_MODE")); }
    public String launchError() { return launchError; }

    @Override
    public void setupEnvironment(Context context, Map<String, String> envMap) {
        if (configSnapshot == null || config == null) throw new IllegalStateException("MobileGL launch not prepared");
        envMap.putAll(config);
        envMap.put("MOBILEGL_CONFIG_FILE", configSnapshot.getAbsolutePath());
        envMap.put("MOBILEGL_RENDERER_STATUS_FILE", new File(configSnapshot.getParentFile(), "renderer-status.json").getAbsolutePath());
        Logger.appendToLog("[ExternalRenderer] MobileGL native proxy: " + nativeLibrary.getAbsolutePath());
    }

    @Override
    public boolean setupRenderer() {
        if (nativeLibrary == null || configSnapshot == null) return false;
        boolean ok = MojoExec.prepareEgl(nativeLibrary.getAbsolutePath(), true, true, 3);
        Logger.appendToLog("[ExternalRenderer] MobileGL EGL preload=" + ok);
        return ok;
    }
}
