# Alpha 1.8: VirGL capability diagnostic

Alpha 1.7 on CPH2321/API 31 passed native GLES 4/4 and Virpipe desktop GL 2.1 only (1/11). GL 3.0+ failed in eglCreateContext with EGL_BAD_MATCH. Guest GLES was disabled at Mesa build time.

- Same pinned virglrenderer 1.3.0 and Mesa 26.2.2 source commits; host logs actual GL version, epoxy detection, returned capset fields and GLSL level without changing them.
- Rebuild Mesa with GLES2 enabled and private GLES library suffix. A new VTest socket probe requests legacy VIRGL and VIRGL2 capsets and reports actual wire replies. Its host is separate from the Mesa context matrix host.
- Enable guest EGL debug output. Preserve the Alpha 1.7 context, instancing, and pixel readback tests and target criteria. No overrides.
- CI builds both native artifacts in the same workflow run before the APK job; checks SHA-256 sidecars and verifies packaged bytes. This is a same-run integrity check, not an external signature or a fixed binary hash. Source pins remain unchanged.
- Keep the package ID, permanent signing certificate, ControlMap, existing renderers and Minecraft launch unchanged. No runtime renderer integration. Close Minecraft before running Settings → Experimental Settings → VirGL Modern diagnostic → Run VirGL capability test.

Off-screen PASS is necessary, not sufficient for actual Minecraft use. Device-side testing is required.
