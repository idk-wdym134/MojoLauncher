# Alpha 1.9 — VirGL Modern capability gates and guarded launcher candidate

Alpha 1.8 CPH2321/API 31: native GLES 4/4, Virpipe GL/GLES 4/11, GL 2.1 and guest GLES 3.1 readback working. Desktop GL 3.0+ still EGL_BAD_MATCH. VTest capsets responded; advertised GLSL 430 is not proof of GL 4.3.

- Instrument the pinned Mesa version.c desktop 3.0–3.3 predicates; log failed individual requirements and negotiated GL limits, without changing capability values.
- Preserve surfaceless tests and add a separate Android EGL matrix requiring pbuffer and window-capable EGL configs. This is not an actual ANativeWindow swap test.
- Add ARM64/API 30+ VirGL Modern experimental renderer entry. Before JVM start, use a separate Android EGL child process and VTest host; require actual desktop core 3.3, instancing API and pixel readback on window-capable config. Fail closed with a message and log, never silently fall back.
- Only after passing, attempt game-side private Mesa desktop EGL through MojoExec and a fresh VTest host. No version overrides. The game-side library namespace, actual native-window swap, complete rendering, performance and abnormal-exit host cleanup are unverified; device testing required. Normal launch cleanup stops host and removes temporary files.
- Existing renderer choices, signing certificate, package ID, instance data and ControlMap unchanged.
- On this Mali result, expect preflight to block until the missing features are resolved. Run Settings → Experimental Settings → VirGL Modern diagnostic and share report.
