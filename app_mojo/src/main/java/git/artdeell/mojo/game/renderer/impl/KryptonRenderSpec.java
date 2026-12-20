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

import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Map;

/** Adapter for the separately installed Krypton Wrapper Release 0.4.5. */
public final class KryptonRenderSpec implements RenderSpec {
    private static final String TAG = "ExternalRenderer";
    private static final String PACKAGE = "com.bzlzhh.plugin.ngg";
    private static final String PAYLOAD = "libng_gl4es.so";
    private static final String BRIDGE = "libmojokrypton.so";
    private static final String CERT_SHA256 = "21e122fe00230096880e5fe29cf25ac6643771cc880ca87ebcce100a4a969050";
    private static final String LIB_SHA256 = "17c2a727475f6d22c3ae475fb9f371a1d3a692e88c226889547c547aa067f6ca";

    private File nativeLibrary;
    private File configDir;
    private String pluginVersion;

    @Override public String name() { return "Krypton Wrapper (external)"; }
    @Override public int displayName() { return R.string.mcl_setting_renderer_krypton_ext; }
    @Override public String tag() { return Renderers.KRYPTON_RENDERER; }
    @Override public String library() { return BRIDGE; }

    private static String hex(byte[] bytes) {
        StringBuilder out = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            out.append(Character.forDigit((b >> 4) & 15, 16));
            out.append(Character.forDigit(b & 15, 16));
        }
        return out.toString();
    }

    private static boolean trustedSigner(PackageInfo info) throws Exception {
        Signature[] signatures;
        if (Build.VERSION.SDK_INT >= 28) {
            if (info.signingInfo == null) return false;
            signatures = info.signingInfo.getApkContentsSigners();
        } else {
            signatures = info.signatures;
        }
        return signatures != null && signatures.length == 1
                && CERT_SHA256.equals(hex(MessageDigest.getInstance("SHA-256").digest(signatures[0].toByteArray())));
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
            byte[] buffer = new byte[32768];
            int count;
            while ((count = in.read(buffer)) != -1) digest.update(buffer, 0, count);
        }
        return hex(digest.digest());
    }

    @Override
    public boolean compatibleDevice(Context context) {
        nativeLibrary = null;
        pluginVersion = null;
        if (Build.VERSION.SDK_INT < 26 || !android.os.Process.is64Bit()
                || !Arrays.asList(Build.SUPPORTED_ABIS).contains("arm64-v8a")
                || JREUtils.getDetectedVersion() < 3
                || !new File(Tools.NATIVE_LIB_DIR, BRIDGE).isFile()) return false;
        try {
            int flags = Build.VERSION.SDK_INT >= 28
                    ? PackageManager.GET_SIGNING_CERTIFICATES : PackageManager.GET_SIGNATURES;
            PackageInfo info = context.getPackageManager().getPackageInfo(PACKAGE, flags);
            if (info.applicationInfo == null || !info.applicationInfo.enabled
                    || info.applicationInfo.nativeLibraryDir == null || !trustedSigner(info)) {
                Log.w(TAG, "Krypton package rejected: signer or application state");
                return false;
            }
            File candidate = new File(info.applicationInfo.nativeLibraryDir, PAYLOAD);
            if (!arm64Elf(candidate)) return false;
            nativeLibrary = candidate;
            pluginVersion = info.versionName;
            return true;
        } catch (PackageManager.NameNotFoundException ignored) {
            return false;
        } catch (Exception e) {
            Log.w(TAG, "Krypton discovery failed", e);
            return false;
        }
    }

    public boolean prepareLaunch(Context context) {
        configDir = null;
        try {
            if (!compatibleDevice(context)) throw new IOException("Krypton ARM64 plugin is missing or incompatible");
            if (!LIB_SHA256.equals(hashFile(nativeLibrary)))
                throw new IOException("Unrecognized Krypton native library; use the supported Release 0.4.5 APK");
            File directory = new File(Tools.DIR_GAME_HOME, "Krypton");
            if ((!directory.isDirectory() && !directory.mkdirs()) || !directory.canWrite())
                throw new IOException("Unable to create Krypton config directory");
            configDir = directory;
            Logger.appendToLog("[ExternalRenderer] Krypton verified version=" + pluginVersion
                    + " native=" + nativeLibrary.getAbsolutePath());
            Logger.appendToLog("[ExternalRenderer] Krypton config/log directory=" + configDir.getAbsolutePath());
            return true;
        } catch (Exception e) {
            Logger.appendToLog("[ExternalRenderer] Krypton unavailable: " + e);
            Log.w(TAG, "Krypton preparation failed", e);
            return false;
        }
    }

    @Override
    public void setupEnvironment(Context context, Map<String, String> envMap) {
        if (nativeLibrary == null || configDir == null) throw new IllegalStateException("Krypton launch not prepared");
        // Settings from the Release 0.4.5 APK manifest, with the system GLES provider.
        envMap.put("LIBGL_USE_MC_COLOR", "1");
        envMap.put("LIBGL_GL", "31");
        envMap.put("LIBGL_ES", "3");
        envMap.put("LIBGL_NORMALIZE", "1");
        envMap.put("LIBGL_NOERROR", "1");
        envMap.put("LIBGL_EGL", "libEGL.so");
        envMap.put("LIBGL_GLES", "libGLESv3.so");
        envMap.put("POJAV_RENDERER", "opengles3");
        envMap.put("NGG_DIR_PATH", configDir.getAbsolutePath());
    }

    private static native boolean nativePrepare(String wrapperPath);

    @Override
    public boolean setupRenderer() {
        if (nativeLibrary == null || configDir == null) return false;
        try {
            System.loadLibrary("mojokrypton");
            if (!nativePrepare(nativeLibrary.getAbsolutePath())) {
                Logger.appendToLog("[ExternalRenderer] Krypton native bridge initialization failed; inspect logcat");
                return false;
            }
            boolean ok = MojoExec.prepareEgl(new File(Tools.NATIVE_LIB_DIR, BRIDGE).getAbsolutePath(), false, true, 3);
            Logger.appendToLog("[ExternalRenderer] Krypton EGL bridge preload=" + ok);
            return ok;
        } catch (UnsatisfiedLinkError | SecurityException e) {
            Logger.appendToLog("[ExternalRenderer] Krypton native load failed: " + e);
            Log.w(TAG, "Krypton native load failed", e);
            return false;
        }
    }
}
