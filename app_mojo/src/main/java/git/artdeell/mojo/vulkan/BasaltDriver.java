package git.artdeell.mojo.vulkan;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.os.Build;
import android.os.Process;
import git.artdeell.mojo.Logger;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.util.Arrays;

/** Opt-in loader for one inspected Basalt plugin release; never execute arbitrary imported drivers. */
public final class BasaltDriver {
    private static final String PACKAGE = "com.d4urw.basaltdriver";
    private static final String VERSION = "0.2.0";
    private static final String SIGNER = "a40da80a59d170caa950cf15c18c454d47a39b26989d8b640ecd745ba71bf5dc";
    private static final String SHIM = "libvulkan_panvk_shim.so";
    private static final String ICD = "libvulkan_panfrost.so";
    private static final String SHIM_SHA256 = "adfc5435c3b2c768dd56d641e7f563cd22adafc2c408241eb3e52192d84ad369";
    private static final String ICD_SHA256 = "62c2b3f98ca987d5ab50b6f01e2d2c1c5b3ee995fe93666aa5da9415f65c3348";
    private BasaltDriver() {}

    private static boolean supported() {
        return Build.VERSION.SDK_INT >= 28 && Process.is64Bit()
                && Arrays.asList(Build.SUPPORTED_ABIS).contains("arm64-v8a");
    }

    public static boolean available(Context context) {
        if (!supported()) return false;
        try {
            PackageInfo info = context.getPackageManager().getPackageInfo(PACKAGE, 0);
            return VERSION.equals(info.versionName) && info.applicationInfo != null
                    && info.applicationInfo.enabled && info.applicationInfo.nativeLibraryDir != null;
        } catch (Exception e) {
            return false;
        }
    }

    private static String hex(byte[] bytes) {
        StringBuilder out = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            out.append(Character.forDigit((b >> 4) & 15, 16));
            out.append(Character.forDigit(b & 15, 16));
        }
        return out.toString();
    }

    private static File verifiedLibrary(File dir, String name, long size, String expected) throws Exception {
        File file = new File(dir, name).getCanonicalFile();
        if (!dir.equals(file.getParentFile()) || !file.isFile() || !file.canRead() || file.length() != size)
            throw new IOException("Unexpected native library: " + name);
        MessageDigest hash = MessageDigest.getInstance("SHA-256");
        try (FileInputStream input = new FileInputStream(file)) {
            byte[] buffer = new byte[65536];
            int count;
            while ((count = input.read(buffer)) != -1) hash.update(buffer, 0, count);
        }
        if (!expected.equals(hex(hash.digest())))
            throw new IOException("SHA-256 mismatch: " + name);
        return file;
    }

    public static boolean prepare(Context context) {
        try {
            if (!available(context)) throw new IOException("Reviewed Basalt v0.2.0 plugin unavailable");
            PackageInfo info = context.getPackageManager().getPackageInfo(PACKAGE, PackageManager.GET_SIGNING_CERTIFICATES);
            Signature[] signatures = info.signingInfo == null ? null : info.signingInfo.getApkContentsSigners();
            if (signatures == null || signatures.length != 1
                    || !SIGNER.equals(hex(MessageDigest.getInstance("SHA-256").digest(signatures[0].toByteArray()))))
                throw new IOException("Unexpected Basalt signing certificate");
            File dir = new File(info.applicationInfo.nativeLibraryDir).getCanonicalFile();
            File shim = verifiedLibrary(dir, SHIM, 126672L, SHIM_SHA256);
            File icd = verifiedLibrary(dir, ICD, 34850936L, ICD_SHA256);
            Logger.appendToLog("[Basalt] Plugin v0.2.0 and both native library hashes verified.");
            System.loadLibrary("mojoexec");
            if (!nativePrepare(dir.getAbsolutePath(), shim.getAbsolutePath(), icd.getAbsolutePath()))
                throw new IOException("Direct Vulkan shim/extension preflight failed (BasaltVulkan logcat tag)");
            Logger.appendToLog("[Basalt] Loader preflight passed; instance/device/presentation not yet tested.");
            return true;
        } catch (Exception | LinkageError e) {
            Logger.appendToLog("[Basalt] " + e);
            android.util.Log.e("BasaltVulkan", "Cannot prepare reviewed Basalt plugin", e);
            return false;
        }
    }

    private static native boolean nativePrepare(String directory, String shimPath, String icdPath);
}
