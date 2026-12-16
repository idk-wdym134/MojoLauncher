package git.artdeell.mojo.diagnostics;

import android.app.ActivityManager;
import android.app.Application;
import android.app.ApplicationExitInfo;
import android.content.Context;
import android.os.Build;
import android.os.FileObserver;
import android.os.Process;
import android.util.Log;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Opt-in, app-private, per-process diagnostics. No service, root, ADB or extra permission. */
public final class AdvancedDiagnostics {
    private static final String TAG = "MojoDiagnostics";
    private static final int LIMIT = 512 * 1024;
    private static final int PREVIEW = 24 * 1024;
    private static final String[] LOGS = {
        "launcher.previous.log", "launcher.log", "game.previous.log", "game.log"
    };
    private static volatile Capture active;
    private AdvancedDiagnostics() {}

    private static File dir(Context context) {
        return new File(context.getNoBackupFilesDir(), "advanced-diagnostics");
    }
    private static File marker(Context context) {
        return new File(dir(context), "enabled");
    }
    public static boolean enabled(Context context) {
        return marker(context).isFile();
    }
    public static boolean supported() {
        return Build.VERSION.SDK_INT >= 26;
    }
    public static void setEnabled(Context context, boolean enabled) throws IOException {
        if (enabled) {
            if (!supported()) throw new IOException("Unsupported Android version");
            File directory = dir(context);
            if (!directory.isDirectory() && !directory.mkdirs() && !directory.isDirectory())
                throw new IOException("Could not create diagnostics directory");
            File flag = marker(context);
            if (!flag.createNewFile() && !flag.isFile())
                throw new IOException("Could not enable diagnostics");
            startIfEnabled(context);
        } else {
            File flag = marker(context);
            if (flag.exists() && !flag.delete() && flag.exists())
                throw new IOException("Could not disable diagnostics");
            Capture session = active;
            if (session != null) session.cancel();
        }
    }
    private static String processName(Context context) {
        if (Build.VERSION.SDK_INT >= 28) return Application.getProcessName();
        ActivityManager manager = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
        List<ActivityManager.RunningAppProcessInfo> processes =
                manager == null ? null : manager.getRunningAppProcesses();
        if (processes != null) {
            for (ActivityManager.RunningAppProcessInfo process : processes)
                if (process.pid == Process.myPid()) return process.processName;
        }
        return "";
    }
    public static synchronized void startIfEnabled(Context context) {
        try {
            if (!supported() || !enabled(context) || active != null) return;
            Context app = context.getApplicationContext();
            if (app == null) app = context;
            String name = processName(app);
            String prefix;
            if (name.endsWith(":launcher")) prefix = "launcher";
            else if (name.endsWith(":game")) prefix = "game";
            else return;
            Capture capture = new Capture(app, prefix);
            active = capture;
            Thread worker = new Thread(capture, "mojo-optional-logcat");
            worker.setDaemon(true);
            try { worker.start(); }
            catch (RuntimeException e) { active = null; throw e; }
        } catch (Exception e) {
            // Diagnostic failures must never prevent normal launcher startup.
            Log.w(TAG, "Optional capture unavailable", e);
        }
    }
    public static boolean capturingHere() {
        Capture capture = active;
        return capture != null && !capture.cancelled && capture.child != null;
    }
    public static void memoryEvent(String event) {
        if (capturingHere()) Log.i(TAG, event);
    }

    private static final class Capture implements Runnable {
        final Context context;
        final String prefix;
        volatile boolean cancelled;
        volatile java.lang.Process child;
        Capture(Context context, String prefix) {
            this.context = context;
            this.prefix = prefix;
        }
        void cancel() {
            cancelled = true;
            java.lang.Process p = child;
            if (p != null) p.destroy();
        }
        @Override public void run() {
            FileObserver observer = null;
            try {
                File directory = dir(context);
                observer = new FileObserver(directory.getAbsolutePath(),
                        FileObserver.DELETE | FileObserver.MOVED_FROM) {
                    @Override public void onEvent(int event, String path) {
                        if ("enabled".equals(path) && !enabled(context)) cancel();
                    }
                };
                observer.startWatching();
                if (cancelled || !enabled(context)) return;
                // -T 1 avoids dumping a large old log buffer; --pid restricts output.
                child = new ProcessBuilder("logcat", "-b", "main", "-b", "system",
                        "-b", "crash", "-v", "threadtime", "--pid=" + Process.myPid(),
                        "-T", "1").redirectErrorStream(true).start();
                if (cancelled || !enabled(context)) return;
                File current = new File(directory, prefix + ".log");
                File previous = new File(directory, prefix + ".previous.log");
                try (InputStream in = child.getInputStream();
                     RollingLog out = new RollingLog(current, previous)) {
                    byte[] header = ("\n=== Capture started " + new Date() + " pid="
                            + Process.myPid() + " ===\n").getBytes(StandardCharsets.UTF_8);
                    out.write(header, header.length);
                    byte[] buffer = new byte[8192];
                    int count;
                    while (!cancelled && enabled(context) && (count = in.read(buffer)) != -1) {
                        if (count > 0 && !cancelled && enabled(context)) out.write(buffer, count);
                    }
                }
            } catch (Exception e) {
                if (!cancelled) Log.w(TAG, "Optional Logcat capture ended", e);
            } finally {
                cancel();
                if (observer != null) observer.stopWatching();
                synchronized (AdvancedDiagnostics.class) {
                    if (active == this) active = null;
                }
            }
        }
    }
    private static final class RollingLog implements Closeable {
        final File current, previous;
        OutputStream out;
        long size;
        RollingLog(File current, File previous) throws IOException {
            this.current = current;
            this.previous = previous;
            size = current.length();
            out = new FileOutputStream(current, true);
        }
        void write(byte[] bytes, int count) throws IOException {
            if (size + count > LIMIT) {
                out.close();
                if (previous.exists() && !previous.delete()) throw new IOException("Rotation failed");
                if (current.exists() && !current.renameTo(previous)) throw new IOException("Rotation failed");
                out = new FileOutputStream(current, false);
                size = 0;
            }
            out.write(bytes, 0, count);
            size += count;
        }
        @Override public void close() throws IOException { out.close(); }
    }

    private static String report(Context context) {
        StringBuilder text = new StringBuilder("MojoLauncher Advanced Diagnostics (experimental)\n");
        text.append("Snapshot: ").append(new Date()).append('\n');
        text.append("Android API: ").append(Build.VERSION.SDK_INT).append('\n');
        text.append("Device: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL).append('\n');
        text.append("Capture enabled: ").append(enabled(context)).append('\n');
        text.append("Capture running in this process: ").append(capturingHere()).append('\n');
        ActivityManager manager = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
        if (manager == null) return text.append("ActivityManager unavailable\n").toString();
        try {
            ActivityManager.MemoryInfo info = new ActivityManager.MemoryInfo();
            manager.getMemoryInfo(info);
            text.append("Available system RAM (MiB): ").append(info.availMem / 1048576L)
                .append("\nTotal system RAM (MiB): ").append(info.totalMem / 1048576L)
                .append("\nAndroid lowMemory: ").append(info.lowMemory).append('\n');
        } catch (RuntimeException e) { text.append("Memory snapshot unavailable\n"); }
        text.append("\nPrevious app process exits:\n");
        if (Build.VERSION.SDK_INT >= 30) appendExits(manager, context, text);
        else text.append("Requires Android 11 or later.\n");
        text.append("\nApp-only Logcat is not a full system dump. No exact kill cause is guaranteed.\n");
        return text.toString();
    }
    @android.annotation.TargetApi(30)
    private static void appendExits(ActivityManager manager, Context context, StringBuilder text) {
        try {
            List<ApplicationExitInfo> exits = manager.getHistoricalProcessExitReasons(context.getPackageName(), 0, 12);
            if (exits.isEmpty()) text.append("No exit records returned by Android.\n");
            for (ApplicationExitInfo exit : exits) {
                text.append(new Date(exit.getTimestamp())).append(" | ").append(exit.getProcessName())
                    .append(" | reason=").append(exitReason(exit.getReason()))
                    .append(" (").append(exit.getReason()).append(")")
                    .append(" | status=").append(exit.getStatus())
                    .append(" | PSS KiB=").append(exit.getPss())
                    .append(" | RSS KiB=").append(exit.getRss()).append('\n');
            }
        } catch (RuntimeException e) { text.append("Exit history unavailable.\n"); }
    }
    @android.annotation.TargetApi(30)
    private static String exitReason(int reason) {
        switch (reason) {
            case ApplicationExitInfo.REASON_LOW_MEMORY: return "LOW_MEMORY";
            case ApplicationExitInfo.REASON_CRASH: return "JAVA_CRASH";
            case ApplicationExitInfo.REASON_CRASH_NATIVE: return "NATIVE_CRASH";
            case ApplicationExitInfo.REASON_ANR: return "ANR";
            case ApplicationExitInfo.REASON_SIGNALED: return "SIGNALED";
            case ApplicationExitInfo.REASON_USER_REQUESTED: return "USER_REQUESTED";
            case ApplicationExitInfo.REASON_EXIT_SELF: return "EXIT_SELF";
            case ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE: return "EXCESSIVE_RESOURCE_USAGE";
            default: return "OTHER_OR_UNKNOWN";
        }
    }
    public static String preview(Context context) {
        StringBuilder text = new StringBuilder(report(context));
        for (String name : LOGS) {
            File file = new File(dir(context), name);
            if (!file.isFile()) continue;
            text.append("\n--- ").append(name).append(" (tail) ---\n");
            try (RandomAccessFile in = new RandomAccessFile(file, "r")) {
                long length = in.length();
                int count = (int) Math.min(length, PREVIEW);
                byte[] bytes = new byte[count];
                in.seek(length - count);
                in.readFully(bytes);
                text.append(new String(bytes, StandardCharsets.UTF_8));
            } catch (IOException e) { text.append("Log unavailable or rotating. Refresh again.\n"); }
        }
        return text.toString();
    }
    public static void export(Context context, OutputStream destination) throws IOException {
        try (ZipOutputStream zip = new ZipOutputStream(destination)) {
            zip.putNextEntry(new ZipEntry("diagnostic-report.txt"));
            zip.write(report(context).getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
            byte[] buffer = new byte[8192];
            File mobileGLStatus = new File(context.getFilesDir(), "mobilegl-external/renderer-status.json");
            if (mobileGLStatus.isFile()) {
                try (InputStream in = new FileInputStream(mobileGLStatus)) {
                    zip.putNextEntry(new ZipEntry("mobilegl-renderer-status.json"));
                    int remaining = 65536;
                    while (remaining > 0) {
                        int count = in.read(buffer, 0, Math.min(buffer.length, remaining));
                        if (count == -1) break;
                        zip.write(buffer, 0, count);
                        remaining -= count;
                    }
                    zip.closeEntry();
                } catch (FileNotFoundException ignored) { }
            }
            for (String name : LOGS) {
                File file = new File(dir(context), name);
                if (!file.isFile()) continue;
                InputStream source;
                try { source = new FileInputStream(file); }
                catch (FileNotFoundException e) { continue; } // Rotated during export.
                try (InputStream in = source) {
                    zip.putNextEntry(new ZipEntry(name));
                    int remaining = LIMIT;
                    while (remaining > 0) {
                        int count = in.read(buffer, 0, Math.min(buffer.length, remaining));
                        if (count == -1) break;
                        zip.write(buffer, 0, count);
                        remaining -= count;
                    }
                    zip.closeEntry();
                }
            }
        }
    }
}
