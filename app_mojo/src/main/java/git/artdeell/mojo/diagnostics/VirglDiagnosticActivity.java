package git.artdeell.mojo.diagnostics;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.graphics.Typeface;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/** Explicit opt-in ARM64 test. Both native programs run as child processes. */
public final class VirglDiagnosticActivity extends AppCompatActivity {
    private static final String ASSET = "virgl-diagnostic/";
    private static final AtomicBoolean RUNNING = new AtomicBoolean(false);
    private static final int LOG_LIMIT = 96 * 1024;
    private Button start, copy, share;
    private TextView output;
    private Thread worker;
    private String report = "No diagnostic run yet.";

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle("VirGL Modern capability diagnostic | Alpha 1.8");
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (12 * getResources().getDisplayMetrics().density);
        page.setPadding(pad, pad, pad, pad);
        TextView info = new TextView(this);
        info.setText("VirGL 1.3.0 + Mesa 26.2.2 / ARM64 / VTest capsets and GL/GLES context matrix.\nClose Minecraft before testing. This does not enable or change the game renderer.");
        page.addView(info);
        start = new Button(this);
        start.setText("Run VirGL capability test");
        start.setOnClickListener(v -> begin());
        page.addView(start);
        copy = new Button(this);
        copy.setText("Copy diagnostic log");
        copy.setOnClickListener(v -> {
            ClipboardManager manager = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (manager != null) {
                manager.setPrimaryClip(ClipData.newPlainText("VirGL diagnostic", report));
                Toast.makeText(this, "Log copied", Toast.LENGTH_SHORT).show();
            }
        });
        page.addView(copy);
        share = new Button(this);
        share.setText("Share diagnostic log");
        share.setOnClickListener(v -> {
            Intent intent = new Intent(Intent.ACTION_SEND);
            intent.setType("text/plain");
            intent.putExtra(Intent.EXTRA_SUBJECT, "VirGL Modern diagnostic");
            intent.putExtra(Intent.EXTRA_TEXT, report);
            startActivity(Intent.createChooser(intent, "Share diagnostic log"));
        });
        page.addView(share);
        ScrollView scroll = new ScrollView(this);
        output = new TextView(this);
        output.setTypeface(Typeface.MONOSPACE);
        output.setTextSize(12);
        output.setTextIsSelectable(true);
        scroll.addView(output);
        page.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(page);
        File previous = new File(getFilesDir(), "virgl-diagnostic-last.txt");
        if (previous.isFile()) {
            try { report = tail(previous, LOG_LIMIT * 5); } catch (IOException ignored) {}
        }
        output.setText(report);
        if (!supported()) {
            start.setEnabled(false);
            output.setText("Requires an ARM64 launcher process on Android API 30 or newer.\n" + report);
        }
    }

    private static boolean supported() {
        return Build.VERSION.SDK_INT >= 30 && android.os.Process.is64Bit()
            && Arrays.asList(Build.SUPPORTED_64_BIT_ABIS).contains("arm64-v8a");
    }
    private void begin() {
        if (!supported()) return;
        if (!RUNNING.compareAndSet(false, true)) {
            Toast.makeText(this, "A VirGL diagnostic is already running", Toast.LENGTH_SHORT).show();
            return;
        }
        start.setEnabled(false);
        copy.setEnabled(false);
        share.setEnabled(false);
        output.setText("Starting isolated VirGL host and Mesa client...");
        worker = new Thread(() -> {
            String result;
            try { result = runDiagnostic(getApplicationContext()); }
            catch (Exception e) { result = "Diagnostic error: " + e; }
            finally { RUNNING.set(false); }
            final String snapshot = result;
            try (FileOutputStream out = new FileOutputStream(new File(getFilesDir(), "virgl-diagnostic-last.txt"))) {
                out.write(snapshot.getBytes(StandardCharsets.UTF_8));
            } catch (IOException ignored) {}
            runOnUiThread(() -> {
                if (isDestroyed() || isFinishing()) return;
                report = snapshot;
                output.setText(report);
                start.setEnabled(true);
                copy.setEnabled(true);
                share.setEnabled(true);
            });
        }, "virgl-diagnostic");
        worker.start();
    }

    private static void extract(Context context, String asset, File file) throws IOException {
        try (InputStream in = context.getAssets().open(ASSET + asset);
             FileOutputStream out = new FileOutputStream(file)) {
            byte[] buffer = new byte[32768];
            int n;
            while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
        }
        if (!file.setReadOnly()) throw new IOException("Cannot make runtime library read-only: " + file);
    }
    private static ProcessBuilder process(File dir, File log, String... args) {
        ProcessBuilder b = new ProcessBuilder(args);
        b.directory(dir);
        b.redirectErrorStream(true);
        b.redirectOutput(log);
        Map<String, String> env = b.environment();
        for (String key : new String[] {"LD_PRELOAD", "LD_AUDIT", "EGL_PLATFORM",
                "GALLIUM_DRIVER", "LIBGL_ALWAYS_SOFTWARE", "MESA_GL_VERSION_OVERRIDE",
                "MESA_GLSL_VERSION_OVERRIDE", "MESA_GLES_VERSION_OVERRIDE", "MESA_EXTENSION_OVERRIDE",
                "MESA_LOADER_DRIVER_OVERRIDE", "VIRGL_DEBUG", "EGL_LOG_LEVEL", "MESA_DEBUG", "VREND_DEBUG",
                "MESA_ANDROID_NO_KMS_SWRAST", "VTEST_SOCKET_NAME"}) env.remove(key);
        env.put("LD_LIBRARY_PATH", dir.getAbsolutePath());
        env.put("TMPDIR", dir.getAbsolutePath());
        return b;
    }
    private static Process startHost(File dir, File log, File exe, String socket)
            throws IOException, InterruptedException {
        ProcessBuilder server = process(dir, log, exe.getAbsolutePath(),
            "--no-fork", "--use-egl-surfaceless", "--use-gles", "--socket-path", socket);
        server.environment().put("EGL_LOG_LEVEL", "debug");
        Process host = server.start();
        try {
            File socketFile = new File(socket);
            for (int i = 0; !socketFile.exists(); i++) {
                if (!host.isAlive()) throw new IOException("VTest host exited before socket: " + host.exitValue());
                if (i >= 100) throw new IOException("VTest socket startup timed out");
                Thread.sleep(100);
            }
            return host;
        } catch (IOException | InterruptedException e) {
            stop(host);
            throw e;
        }
    }

    private static String runDiagnostic(Context context) {
        StringBuilder text = new StringBuilder("Alpha 1.8 | VirGL Modern 1.3.0 + Mesa Virpipe 26.2.2\n")
            .append("Device: ").append(Build.MODEL).append(" / API ").append(Build.VERSION.SDK_INT).append('\n')
            .append("Native GLES and Virpipe context matrix; no version override.\n")
            .append("Mesa rebuilt with GLES2 enabled; actual guest support is tested, not assumed.\n")
            .append("Native EGL probe, independent VTest wire capsets, and actual Mesa negotiation are separate.\n");
        File root = null, hostLog = null, clientLog = null, nativeLog = null, capsLog = null, capsHostLog = null;
        Process host = null, client = null, nativeProbe = null, capsHost = null, capsClient = null;
        try {
            File nativeDir = new File(context.getApplicationInfo().nativeLibraryDir);
            File hostExe = new File(nativeDir, "libmjvirgl_host.so");
            File probe = new File(nativeDir, "libmjvirgl_context.so");
            File capsExe = new File(nativeDir, "libmjvirgl_caps.so");
            if (!hostExe.isFile() || !probe.isFile() || !capsExe.isFile())
                throw new IOException("Diagnostic native executables are missing; use the signed Alpha 1.8 CI APK");
            root = Files.createTempDirectory(context.getCacheDir().toPath(), "vg").toFile();
            File hostDir = new File(root, "h");
            File clientDir = new File(root, "c");
            if (!hostDir.mkdir() || !clientDir.mkdir()) throw new IOException("Cannot create test directories");
            String socket = new File(root, "s").getAbsolutePath();
            if (socket.getBytes(StandardCharsets.UTF_8).length >= 108)
                throw new IOException("Unix socket path too long");
            for (String lib : new String[] {"libvirglrenderer.so.1", "libepoxy.so.0"})
                extract(context, "host/" + lib, new File(hostDir, lib));
            for (String lib : new String[] {"libEGL_mesa.so", "libGLESv2_mesa.so", "libgallium_dri.so", "libdrm.so"})
                extract(context, "client/" + lib, new File(clientDir, lib));
            hostLog = new File(root, "host.log");
            clientLog = new File(root, "client.log");
            nativeLog = new File(root, "native.log");
            capsLog = new File(root, "caps.log");
            capsHostLog = new File(root, "caps-host.log");
            try {
                nativeProbe = process(hostDir, nativeLog, probe.getAbsolutePath(), "native", "libEGL.so").start();
                if (nativeProbe.waitFor(30, TimeUnit.SECONDS))
                    text.append("Native Android EGL probe exit code: ").append(nativeProbe.exitValue()).append('\n');
                else text.append("Native Android EGL probe timed out after 30 seconds; continuing to Virpipe.\n");
            } catch (IOException e) {
                text.append("Native EGL probe could not start: ").append(e).append('\n');
            } finally {
                stop(nativeProbe);
            }
            if (Thread.currentThread().isInterrupted()) throw new InterruptedException();
            // Separate host lifecycle: the legacy capset probe must not alter
            // the Mesa client's negotiated protocol or leave stale contexts.
            String capSocket = new File(root, "q").getAbsolutePath();
            try {
                capsHost = startHost(hostDir, capsHostLog, hostExe, capSocket);
                capsClient = process(hostDir, capsLog, capsExe.getAbsolutePath(), capSocket).start();
                if (capsClient.waitFor(30, TimeUnit.SECONDS))
                    text.append("Independent VTest capset probe exit code: ").append(capsClient.exitValue()).append('\n');
                else text.append("VTest capset probe timed out; continuing to Mesa matrix.\n");
            } catch (IOException e) {
                text.append("Independent VTest capset probe failed: ").append(e).append('\n');
            } finally {
                stop(capsClient);
                stop(capsHost);
            }
            if (Thread.currentThread().isInterrupted()) throw new InterruptedException();
            host = startHost(hostDir, hostLog, hostExe, socket);
            text.append("VTest host socket ready (--use-gles).\n");
            ProcessBuilder test = process(clientDir, clientLog, probe.getAbsolutePath(), "virpipe",
                new File(clientDir, "libEGL_mesa.so").getAbsolutePath());
            test.environment().put("EGL_PLATFORM", "surfaceless");
            test.environment().put("GALLIUM_DRIVER", "virpipe");
            // Route surfaceless Mesa through the Gallium SW loader; virpipe itself
            // forwards to VTest. The native probe rejects softpipe/llvmpipe.
            test.environment().put("LIBGL_ALWAYS_SOFTWARE", "true");
            test.environment().put("VTEST_SOCKET_NAME", socket);
            test.environment().put("EGL_LOG_LEVEL", "debug");
            test.environment().put("MESA_DEBUG", "1");
            client = test.start();
            if (!client.waitFor(90, TimeUnit.SECONDS)) throw new IOException("Mesa context matrix timed out after 90 seconds");
            int exit = client.exitValue();
            String log = tail(clientLog, LOG_LIMIT);
            boolean pass = exit == 0 && log.contains("PASS: Virpipe desktop GL 3.3 core + instancing + render/readback");
            text.append("Client exit code: ").append(exit).append('\n')
                .append(pass ? "RESULT: PASS (off-screen GL 3.3 core only)\n" : "RESULT: GL 3.3 CORE NOT PASSED; see individual cases\n");
        } catch (InterruptedException e) {
            text.append("RESULT: CANCELLED\n");
        } catch (Exception e) {
            text.append("RESULT: FAIL\n").append(e).append('\n');
        } finally {
            stop(client);
            stop(host);
            stop(nativeProbe);
            stop(capsClient);
            stop(capsHost);
            appendLog(text, "Independent VTest wire capsets", capsLog);
            appendLog(text, "VirGL host for capset probe", capsHostLog);
            appendLog(text, "Mesa Virpipe context matrix", clientLog);
            appendLog(text, "Native Android EGL / GLES", nativeLog);
            appendLog(text, "VirGL VTest host", hostLog);
            remove(root);
        }
        return text.toString();
    }
    private static void stop(Process p) {
        if (p == null) return;
        try {
            if (p.isAlive()) {
                p.destroy();
                if (!p.waitFor(2, TimeUnit.SECONDS)) {
                    p.destroyForcibly();
                    p.waitFor(2, TimeUnit.SECONDS);
                }
            }
        } catch (InterruptedException e) {
            p.destroyForcibly();
        }
    }
    private static void appendLog(StringBuilder b, String name, File log) {
        b.append("\n=== ").append(name).append(" ===\n");
        try { b.append(log != null && log.isFile() && log.length() > 0 ? tail(log, LOG_LIMIT) : "(empty or no log)\n"); }
        catch (IOException e) { b.append(e).append('\n'); }
    }
    private static String tail(File file, int cap) throws IOException {
        try (RandomAccessFile in = new RandomAccessFile(file, "r")) {
            long offset = Math.max(0, in.length() - cap);
            in.seek(offset);
            byte[] data = new byte[(int)(in.length() - offset)];
            in.readFully(data);
            return (offset > 0 ? "[earlier log truncated]\n" : "") + new String(data, StandardCharsets.UTF_8);
        }
    }
    private static void remove(File dir) {
        if (dir == null) return;
        File[] children = dir.listFiles();
        if (children != null) for (File file : children) remove(file);
        dir.delete();
    }
    @Override protected void onDestroy() {
        if (worker != null && worker.isAlive()) worker.interrupt();
        super.onDestroy();
    }
}
