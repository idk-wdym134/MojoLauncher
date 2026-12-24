package git.artdeell.mojo.game.renderer.impl;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.os.Build;
import android.util.Log;

import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Map;

import git.artdeell.mojo.Logger;
import git.artdeell.mojo.R;
import git.artdeell.mojo.game.renderer.def.Renderers;
import git.artdeell.mojo.prefs.LauncherPreferences;
import git.artdeell.mojo.utils.JREUtils;
import git.artdeell.mojoexec.MojoExec;

/** Separately updatable, certificate-pinned LTW renderer. Built-in LTW is unchanged. */
public final class OptimizedLtwRenderSpec extends GLESRenderSpec.LTWRenderSpec {
    private static final String TAG = "ExternalRenderer";
    private static final String PACKAGE = "git.mojo.ltw.optimized";
    // Existing private permanent Experimental release certificate; never accept a debug signer.
    private static final String CERT_SHA256 =
            "587cee24eaf0658dfed21071c0553ad654a4802e7fdc02e6acf2d40532f38172";
    private File nativeLibrary;
    private String pluginVersion;

    @Override public String name() { return "LTW Optimized (external)"; }
    @Override public int displayName() { return R.string.mcl_setting_renderer_ltw_optimized; }
    @Override public String tag() { return Renderers.LTW_OPTIMIZED_RENDERER; }
    @Override public String librarySearchPath() {
        return nativeLibrary == null ? null : nativeLibrary.getParent();
    }

    private static boolean trustedSigner(PackageInfo info) throws Exception {
        Signature[] signers;
        if (Build.VERSION.SDK_INT >= 28) {
            if (info.signingInfo == null) return false;
            signers = info.signingInfo.getApkContentsSigners();
        } else {
            signers = info.signatures;
        }
        if (signers == null || signers.length != 1) return false;
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(signers[0].toByteArray());
        StringBuilder hex = new StringBuilder(64);
        for (byte b : digest) {
            hex.append(Character.forDigit((b >> 4) & 15, 16));
            hex.append(Character.forDigit(b & 15, 16));
        }
        return CERT_SHA256.contentEquals(hex);
    }

    private static boolean arm64Elf(File file) throws Exception {
        if (!file.isFile() || !file.canRead()) return false;
        byte[] h = new byte[20];
        try (DataInputStream in = new DataInputStream(new FileInputStream(file))) {
            in.readFully(h);
        }
        return h[0] == 0x7f && h[1] == 'E' && h[2] == 'L' && h[3] == 'F'
                && h[4] == 2 && h[5] == 1 && h[16] == 3 && h[17] == 0
                && (h[18] & 255) == 183 && h[19] == 0;
    }

    @Override public boolean compatibleDevice(Context context) {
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
                Log.w(TAG, "LTW Optimized rejected: unexpected signer or application state");
                return false;
            }
            File candidate = new File(info.applicationInfo.nativeLibraryDir, library());
            if (!arm64Elf(candidate)) {
                Log.w(TAG, "LTW Optimized ARM64 library is missing or invalid");
                return false;
            }
            nativeLibrary = candidate;
            pluginVersion = info.versionName;
            return true;
        } catch (PackageManager.NameNotFoundException ignored) {
            return false;
        } catch (Exception e) {
            Log.w(TAG, "LTW Optimized discovery failed", e);
            return false;
        }
    }

    @Override public void setupEnvironment(Context context, Map<String, String> envMap) {
        if (!compatibleDevice(context)) {
            throw new IllegalStateException("Trusted LTW Optimized plugin unavailable");
        }
        // Preserve normal LTW provider selection, settings and Minecraft compatibility checks.
        super.setupEnvironment(context, envMap);
        envMap.put("LTW_MULTIDRAW_MODE", LauncherPreferences.PREF_LTW_MULTIDRAW_MODE);
        Logger.appendToLog("[ExternalRenderer] LTW Optimized version=" + pluginVersion
                + " package=" + PACKAGE + " signer=verified");
        Logger.appendToLog("[ExternalRenderer] Native LTW: " + nativeLibrary.getAbsolutePath());
    }

    @Override public boolean setupRenderer() {
        if (nativeLibrary == null) return false;
        // Absolute external path, matching the established external EGL adapter.
        // Do not accidentally resolve the identically named built-in LTW.
        boolean ok = MojoExec.prepareEgl(nativeLibrary.getAbsolutePath(), true, true, 3);
        Logger.appendToLog("[ExternalRenderer] LTW Optimized EGL preload=" + ok);
        return ok;
    }
}
