package git.artdeell.mojo.game.renderer.impl;

import android.content.Context;
import android.system.Os;
import git.artdeell.mojo.Logger;
import git.artdeell.mojo.R;
import git.artdeell.mojo.diagnostics.VirglDiagnosticActivity.GameSession;
import git.artdeell.mojo.game.renderer.RenderSpec;
import git.artdeell.mojo.game.renderer.def.Renderers;
import git.artdeell.mojoexec.MojoExec;
import java.io.File;
import java.util.Map;

/** Experimental Virpipe candidate: fail closed unless isolated Android EGL preflight passes. */
public final class VirglRenderSpec implements RenderSpec, AutoCloseable {
    private GameSession session;
    @Override public String name() { return "VirGL Modern (experimental)"; }
    @Override public int displayName() { return R.string.mcl_setting_renderer_virgl_modern; }
    @Override public String tag() { return Renderers.VIRGL_MODERN_RENDERER; }
    @Override public String library() {
        return session == null ? "libEGL_mesa.so" : new File(session.clientPath(), "libEGL_mesa.so").getAbsolutePath();
    }
    @Override public String librarySearchPath() { return session == null ? null : session.clientPath(); }
    @Override public boolean compatibleDevice(Context context) { return GameSession.available(context); }

    public boolean prepareLaunch(Context context) {
        close();
        try {
            session = GameSession.prepare(context);
            Logger.appendToLog("[VirGL] Android EGL pbuffer preflight passed; window swap not yet validated.");
            return true;
        } catch (Exception e) {
            if (e instanceof InterruptedException) Thread.currentThread().interrupt();
            Logger.appendToLog("[VirGL] preflight blocked launch: " + e);
            return false;
        }
    }
    @Override public void setupEnvironment(Context context, Map<String, String> env) {
        if (session == null) throw new IllegalStateException("VirGL preflight not passed");
        try {
            for (String key : new String[] {"MESA_GL_VERSION_OVERRIDE", "MESA_GLSL_VERSION_OVERRIDE",
                    "MESA_GLES_VERSION_OVERRIDE", "MESA_EXTENSION_OVERRIDE", "MESA_LOADER_DRIVER_OVERRIDE"})
                Os.unsetenv(key);
        } catch (android.system.ErrnoException e) {
            throw new IllegalStateException("Cannot clear GL version overrides", e);
        }
        env.put("EGL_PLATFORM", "android");
        env.put("GALLIUM_DRIVER", "virpipe");
        env.put("LIBGL_ALWAYS_SOFTWARE", "true");
        env.put("MESA_ANDROID_NO_KMS_SWRAST", "1");
        env.put("VTEST_SOCKET_NAME", session.socket());
        env.put("MJ_VIRGL_VERSION_TRACE", "1");
        env.put("EGL_LOG_LEVEL", "debug");
    }
    @Override public boolean setupRenderer() {
        if (session == null) return false;
        try {
            session.start();
            // Use desktop EGL (not GLES or a different renderer), with the private Mesa path.
            boolean ok = MojoExec.prepareEgl(library(), true, false, 0);
            if (!ok) Logger.appendToLog("[VirGL] MojoExec private Mesa EGL loading failed; no fallback.");
            return ok;
        } catch (Exception e) {
            if (e instanceof InterruptedException) Thread.currentThread().interrupt();
            Logger.appendToLog("[VirGL] host / EGL setup failed: " + e);
            return false;
        }
    }
    @Override public void close() {
        if (session != null) {
            session.close();
            session = null;
        }
    }
}
