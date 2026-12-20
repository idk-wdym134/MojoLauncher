package git.artdeell.mojo.game.renderer.impl;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.os.Build;
import android.util.Log;

import git.artdeell.mojo.Logger;
import git.artdeell.mojo.R;
import git.artdeell.mojo.Tools;
import git.artdeell.mojo.game.renderer.RenderSpec;
import git.artdeell.mojo.game.renderer.def.Renderers;
import git.artdeell.mojo.utils.JREUtils;
import git.artdeell.mojoexec.MojoExec;

import java.io.File;
import java.io.DataInputStream;
import java.io.FileInputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Map;

/**
 * Opt-in adapter for the official, separately installed MobileGlues plugin.
 * No foreign Java code is executed, and no arbitrary native paths are accepted.
 */
public final class MobileGluesRenderSpec implements RenderSpec {
    private static final String TAG = "ExternalRenderer";
    private static final String PACKAGE = "com.fcl.plugin.mobileglues";
    private static final String LIBRARY = "libmobileglues.so";
    // Official fingerprint documented in MobileGL-Dev/MobileGlues-plugin README.
    private static final String CERT_SHA256 =
            "324f4efaff81632373dec9bc714a904b64740249410b551b61805340e42ff5d5";
    private File nativeLibrary;
    private String pluginVersion;

    @Override
    public String name() { return "MobileGlues (external)"; }

    @Override
    public int displayName() { return R.string.mcl_setting_renderer_mobileglues_ext; }

    @Override
    public String tag() { return Renderers.MOBILEGLUES_RENDERER; }

    @Override
    public String library() { return LIBRARY; }

    @Override
    public String librarySearchPath() {
        return nativeLibrary == null ? null : nativeLibrary.getParent();
    }

    private static boolean trustedSigner(PackageInfo info) throws Exception {
        Signature[] signatures;
        if (Build.VERSION.SDK_INT >= 28) {
            if (info.signingInfo == null) return false;
            signatures = info.signingInfo.getApkContentsSigners();
        } else {
            signatures = info.signatures;
        }
        if (signatures == null || signatures.length != 1) return false;
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(signatures[0].toByteArray());
        StringBuilder hex = new StringBuilder(64);
        for (byte b : digest) {
            hex.append(Character.forDigit((b >> 4) & 15, 16));
            hex.append(Character.forDigit(b & 15, 16));
        }
        return CERT_SHA256.contentEquals(hex);
    }

    private static boolean arm64Elf(File file) throws IOException {
        if (!file.isFile() || !file.canRead()) return false;
        byte[] h = new byte[20];
        try (DataInputStream in = new DataInputStream(new FileInputStream(file))) {
            in.readFully(h);
        }
        // ELF magic, ELFCLASS64, little endian, EM_AARCH64 (183).
        return h[0] == 0x7f && h[1] == 'E' && h[2] == 'L' && h[3] == 'F'
                && h[4] == 2 && h[5] == 1 && (h[18] & 255) == 183 && h[19] == 0;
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
                    || info.applicationInfo.nativeLibraryDir == null || !trustedSigner(info)) {
                Log.w(TAG, "MobileGlues package rejected: signer or application state");
                return false;
            }
            File candidate = new File(info.applicationInfo.nativeLibraryDir, LIBRARY);
            if (!arm64Elf(candidate)) {
                Log.w(TAG, "MobileGlues ARM64 native library missing or invalid");
                return false;
            }
            nativeLibrary = candidate;
            pluginVersion = info.versionName;
            return true;
        } catch (PackageManager.NameNotFoundException ignored) {
            return false;
        } catch (Exception e) {
            Log.w(TAG, "MobileGlues discovery failed", e);
            return false;
        }
    }

    @Override
    public void setupEnvironment(Context context, Map<String, String> envMap) {
        if (!compatibleDevice(context)) {
            throw new IllegalStateException("Official MobileGlues plugin is missing or incompatible");
        }
        File directory = new File(Tools.DIR_GAME_HOME, "MobileGlues");
        if ((!directory.isDirectory() && !directory.mkdirs()) || !directory.canWrite()) {
            throw new IllegalStateException("Unable to create MobileGlues config directory");
        }
        // Use isolated writable configuration; do not request all-files access.
        envMap.put("MG_DIR_PATH", directory.getAbsolutePath());
        envMap.put("LIBGL_ES", "3");
        envMap.put("MG_COUNT_LAUNCH", "1");
        Logger.appendToLog("[ExternalRenderer] MobileGlues version=" + pluginVersion
                + " package=" + PACKAGE + " signer=verified");
        Logger.appendToLog("[ExternalRenderer] Native library: " + nativeLibrary.getAbsolutePath());
        Logger.appendToLog("[ExternalRenderer] Config directory: " + directory.getAbsolutePath());
    }

    @Override
    public boolean setupRenderer() {
        if (nativeLibrary == null) return false;
        // Reuse the EGL wrapper route (GLES3) and the external library namespace.
        // A successful preload is not proof of a working game context.
        boolean ok = MojoExec.prepareEgl(nativeLibrary.getAbsolutePath(), true, true, 3);
        Logger.appendToLog("[ExternalRenderer] MobileGlues EGL preload=" + ok);
        return ok;
    }
}
