/* Alpha 1.7: isolated EGL context and pixel-readback matrix.
 * No system EGL/GL linkage: select the actual EGL implementation at runtime. */
#include <EGL/egl.h>
#include <EGL/eglext.h>
#include <GLES3/gl3.h>
#include <dlfcn.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <strings.h>

#ifndef GL_CONTEXT_PROFILE_MASK
#define GL_CONTEXT_PROFILE_MASK 0x9126
#endif
#ifndef EGL_OPENGL_ES3_BIT_KHR
#define EGL_OPENGL_ES3_BIT_KHR 0x0040
#endif

struct egl_api {
    PFNEGLGETDISPLAYPROC GetDisplay;
    PFNEGLINITIALIZEPROC Initialize;
    PFNEGLGETERRORPROC GetError;
    PFNEGLQUERYSTRINGPROC QueryString;
    PFNEGLGETCONFIGSPROC GetConfigs;
    PFNEGLGETCONFIGATTRIBPROC GetConfigAttrib;
    PFNEGLBINDAPIPROC BindAPI;
    PFNEGLCHOOSECONFIGPROC ChooseConfig;
    PFNEGLCREATEPBUFFERSURFACEPROC CreatePbufferSurface;
    PFNEGLCREATECONTEXTPROC CreateContext;
    PFNEGLMAKECURRENTPROC MakeCurrent;
    PFNEGLGETPROCADDRESSPROC GetProcAddress;
    PFNEGLDESTROYCONTEXTPROC DestroyContext;
    PFNEGLDESTROYSURFACEPROC DestroySurface;
    PFNEGLTERMINATEPROC Terminate;
};

struct test_case {
    const char *label;
    int es, major, minor, profile, target;
};
static const struct test_case cases[] = {
    {"GL 2.1", 0, 2, 1, 0, 0},
    {"GL 3.0", 0, 3, 0, 0, 0},
    {"GL 3.1", 0, 3, 1, 0, 0},
    {"GL 3.2 Core", 0, 3, 2, EGL_CONTEXT_OPENGL_CORE_PROFILE_BIT_KHR, 0},
    {"GL 3.2 Compatibility", 0, 3, 2, EGL_CONTEXT_OPENGL_COMPATIBILITY_PROFILE_BIT_KHR, 0},
    {"GL 3.3 Core", 0, 3, 3, EGL_CONTEXT_OPENGL_CORE_PROFILE_BIT_KHR, 1},
    {"GL 3.3 Compatibility", 0, 3, 3, EGL_CONTEXT_OPENGL_COMPATIBILITY_PROFILE_BIT_KHR, 0},
    {"GLES 2.0", 1, 2, 0, 0, 0},
    {"GLES 3.0", 1, 3, 0, 0, 0},
    {"GLES 3.1", 1, 3, 1, 0, 0},
    {"GLES 3.2", 1, 3, 2, 0, 0}
};

static const char *safe(const char *s) { return s ? s : "(null)"; }
static int extension(const char *list, const char *name) {
    if (!list) return 0;
    size_t n = strlen(name);
    const char *p = list;
    while ((p = strstr(p, name))) {
        if ((p == list || p[-1] == ' ') && (p[n] == '\0' || p[n] == ' ')) return 1;
        p += n;
    }
    return 0;
}
static int software(const char *s) {
    return s && (strcasestr(s, "llvmpipe") || strcasestr(s, "softpipe")
        || strcasestr(s, "swrast") || strcasestr(s, "swiftshader")
        || strcasestr(s, "software rasterizer"));
}
static void *gl_symbol(struct egl_api *e, void *lib, const char *name) {
    void *p = (void *)e->GetProcAddress(name);
    return p ? p : dlsym(lib, name);
}

#define EGL_LOAD(field, type) do { \
    e.field = (type)dlsym(lib, "egl" #field); \
    if (!e.field) { printf("Missing EGL symbol egl%s\n", #field); dlclose(lib); return 2; } \
} while (0)
#define GL_REQUIRE(type, name) type name = (type)gl_symbol(e, lib, #name); \
    if (!name) { printf("Missing GL symbol %s\n", #name); goto done; }

static int run_case(struct egl_api *e, void *lib, EGLDisplay d,
                    const char *egl_ext, int modern, int guest, int android_window,
                    const struct test_case *t) {
    EGLSurface s = EGL_NO_SURFACE;
    EGLContext ctx = EGL_NO_CONTEXT;
    EGLConfig cfg = NULL;
    EGLint count = 0, id = -1, renderable = 0, surface = 0;
    int ok = 0, current = 0;
    const EGLenum api = t->es ? EGL_OPENGL_ES_API : EGL_OPENGL_API;
    EGLint bit = t->es ? (t->major >= 3 ? EGL_OPENGL_ES3_BIT_KHR : EGL_OPENGL_ES2_BIT) : EGL_OPENGL_BIT;
    EGLint surface_bits = EGL_PBUFFER_BIT | (android_window ? EGL_WINDOW_BIT : 0);
    EGLint preferred[] = {EGL_SURFACE_TYPE, surface_bits, EGL_RENDERABLE_TYPE, bit,
        EGL_RED_SIZE, 8, EGL_GREEN_SIZE, 8, EGL_BLUE_SIZE, 8, EGL_ALPHA_SIZE, 8, EGL_NONE};
    EGLint minimal[] = {EGL_SURFACE_TYPE, surface_bits, EGL_RENDERABLE_TYPE, bit, EGL_NONE};
    const EGLint pb[] = {EGL_WIDTH, 32, EGL_HEIGHT, 32, EGL_NONE};
    EGLint attrs[9], n = 0;
    printf("\n=== %s ===\n", t->label);
    if (!e->BindAPI(api)) {
        printf("eglBindAPI failed: 0x%04x\n", e->GetError());
        goto done;
    }
    if (!e->ChooseConfig(d, preferred, &cfg, 1, &count)) {
        printf("eglChooseConfig RGBA8 failed: 0x%04x\n", e->GetError());
        count = 0;
    }
    if (!count) {
        printf("No RGBA8 pbuffer config; trying minimal config\n");
        if (!e->ChooseConfig(d, minimal, &cfg, 1, &count)) {
            printf("eglChooseConfig minimal failed: 0x%04x\n", e->GetError());
            goto done;
        }
        if (!count) { puts("UNAVAILABLE: no matching EGL config"); goto done; }
    }
    e->GetConfigAttrib(d, cfg, EGL_CONFIG_ID, &id);
    e->GetConfigAttrib(d, cfg, EGL_RENDERABLE_TYPE, &renderable);
    e->GetConfigAttrib(d, cfg, EGL_SURFACE_TYPE, &surface);
    printf("EGL_CONFIG_ID=%d RENDERABLE=0x%x SURFACE=0x%x\n", id, renderable, surface);
    if (android_window && !(surface & EGL_WINDOW_BIT)) {
        puts("UNAVAILABLE: Android window-capable config missing");
        goto done;
    }
    s = e->CreatePbufferSurface(d, cfg, pb);
    if (s == EGL_NO_SURFACE)
        printf("eglCreatePbufferSurface failed: 0x%04x\n", e->GetError());
    else puts("eglCreatePbufferSurface OK");

    if (modern) {
        attrs[n++] = EGL_CONTEXT_MAJOR_VERSION_KHR; attrs[n++] = t->major;
        attrs[n++] = EGL_CONTEXT_MINOR_VERSION_KHR; attrs[n++] = t->minor;
        if (t->profile) {
            attrs[n++] = EGL_CONTEXT_OPENGL_PROFILE_MASK_KHR;
            attrs[n++] = t->profile;
        }
    } else if (t->es && t->minor == 0) {
        attrs[n++] = EGL_CONTEXT_CLIENT_VERSION; attrs[n++] = t->major;
    } else {
        puts("UNAVAILABLE: EGL 1.5 / EGL_KHR_create_context required for exact request");
        goto done;
    }
    attrs[n] = EGL_NONE;
    ctx = e->CreateContext(d, cfg, EGL_NO_CONTEXT, attrs);
    if (ctx == EGL_NO_CONTEXT) {
        printf("eglCreateContext failed: 0x%04x\n", e->GetError());
        goto done;
    }
    puts("eglCreateContext OK");
    if (s == EGL_NO_SURFACE && !extension(egl_ext, "EGL_KHR_surfaceless_context")) {
        puts("CONTEXT ONLY: pbuffer unavailable and surfaceless context not advertised");
        goto done;
    }
    if (!e->MakeCurrent(d, s, s, ctx)) {
        printf("eglMakeCurrent failed: 0x%04x\n", e->GetError());
        goto done;
    }
    current = 1;
    puts("eglMakeCurrent OK");
    GL_REQUIRE(PFNGLGETSTRINGPROC, glGetString)
    GL_REQUIRE(PFNGLGETERRORPROC, glGetError)
    GL_REQUIRE(PFNGLGETINTEGERVPROC, glGetIntegerv)
    const char *vendor = (const char *)glGetString(GL_VENDOR);
    const char *renderer = (const char *)glGetString(GL_RENDERER);
    const char *version = (const char *)glGetString(GL_VERSION);
    printf("GL_VENDOR=%s\nGL_RENDERER=%s\nGL_VERSION=%s\nGLSL=%s\n", safe(vendor),
        safe(renderer), safe(version), safe((const char *)glGetString(GL_SHADING_LANGUAGE_VERSION)));
    int actual_major = 0, actual_minor = 0;
    const char *v = version;
    if (v && t->es && !strncmp(v, "OpenGL ES ", 10)) v += 10;
    if (!v || sscanf(v, "%d.%d", &actual_major, &actual_minor) != 2 ||
        actual_major < t->major || (actual_major == t->major && actual_minor < t->minor)) {
        puts("Returned GL version lower than requested or unparseable"); goto done;
    }
    if (t->profile) {
        GLint mask = 0;
        glGetIntegerv(GL_CONTEXT_PROFILE_MASK, &mask);
        GLenum error = glGetError();
        printf("GL_CONTEXT_PROFILE_MASK=0x%x (error=0x%x)\n", mask, error);
        if (error != GL_NO_ERROR || !(mask & t->profile)) goto done;
    }
    if (!renderer || software(renderer) ||
        (guest && !strcasestr(renderer, "virgl") && !strcasestr(renderer, "virpipe"))) {
        puts("Unexpected or software renderer; not a hardware/Virpipe pass");
        goto done;
    }
    /* Core GL disallows glGetString(GL_EXTENSIONS); use indexed enumeration. */
    const char *wanted[] = {"GL_ARB_instanced_arrays", "GL_ARB_draw_instanced",
        "GL_ARB_vertex_array_object", "GL_ARB_framebuffer_object",
        "GL_ARB_texture_storage", "GL_EXT_texture_storage", "GL_KHR_debug",
        "GL_ARB_uniform_buffer_object", "GL_ARB_depth_buffer_float",
        "GL_ARB_texture_compression_rgtc", "GL_EXT_framebuffer_sRGB",
        "GL_NV_conditional_render", "GL_ARB_texture_multisample",
        "GL_ARB_depth_clamp", "GL_ARB_blend_func_extended", "GL_ARB_timer_query",
        "GL_EXT_texture_compression_s3tc", "GL_EXT_texture_compression_rgtc"};
    int present[sizeof(wanted)/sizeof(wanted[0])] = {0};
    PFNGLGETSTRINGIPROC get_indexed = (PFNGLGETSTRINGIPROC)gl_symbol(e, lib, "glGetStringi");
    if (actual_major >= 3 && get_indexed) {
        GLint total = 0;
        glGetIntegerv(GL_NUM_EXTENSIONS, &total);
        printf("GL_NUM_EXTENSIONS=%d\n", total);
        if (total > 0 && total <= 8192) {
            for (GLint i = 0; i < total; ++i) {
                const char *name = (const char *)get_indexed(GL_EXTENSIONS, (GLuint)i);
                if (!name) continue;
                for (size_t k = 0; k < sizeof(wanted)/sizeof(wanted[0]); ++k)
                    if (!strcmp(name, wanted[k])) present[k] = 1;
            }
        }
    } else if (actual_major < 3) {
        const char *list = (const char *)glGetString(GL_EXTENSIONS);
        for (size_t k = 0; k < sizeof(wanted)/sizeof(wanted[0]); ++k)
            present[k] = extension(list, wanted[k]);
    }
    for (size_t k = 0; k < sizeof(wanted)/sizeof(wanted[0]); ++k)
        printf("%s=%s\n", wanted[k], present[k] ? "yes" : "not reported");
    GLenum query_error = glGetError();
    if (query_error != GL_NO_ERROR) printf("GL capability query error=0x%x\n", query_error);
    if (s == EGL_NO_SURFACE) {
        puts("CONTEXT ONLY: current without pbuffer; no render/readback validation");
        goto done;
    }
    if (t->target) {
        GL_REQUIRE(PFNGLGENVERTEXARRAYSPROC, glGenVertexArrays)
        GL_REQUIRE(PFNGLBINDVERTEXARRAYPROC, glBindVertexArray)
        GL_REQUIRE(PFNGLDELETEVERTEXARRAYSPROC, glDeleteVertexArrays)
        GL_REQUIRE(PFNGLVERTEXATTRIBDIVISORPROC, glVertexAttribDivisor)
        GLuint vao = 0;
        glGenVertexArrays(1, &vao);
        glBindVertexArray(vao);
        glVertexAttribDivisor(0, 1);
        GLenum err = glGetError();
        glDeleteVertexArrays(1, &vao);
        printf("Instancing probe error=0x%x\n", err);
        if (!vao || err != GL_NO_ERROR) goto done;
    }
    GL_REQUIRE(PFNGLCLEARCOLORPROC, glClearColor)
    GL_REQUIRE(PFNGLCLEARPROC, glClear)
    GL_REQUIRE(PFNGLREADPIXELSPROC, glReadPixels)
    unsigned char pixel[4] = {0, 0, 0, 0};
    glClearColor(1, 0, 0, 1);
    glClear(GL_COLOR_BUFFER_BIT);
    glReadPixels(16, 16, 1, 1, GL_RGBA, GL_UNSIGNED_BYTE, pixel);
    GLenum err = glGetError();
    printf("Readback RGBA=%u,%u,%u,%u; error=0x%x\n",
        pixel[0], pixel[1], pixel[2], pixel[3], err);
    if (err != GL_NO_ERROR || pixel[0] < 250 || pixel[1] > 5 || pixel[2] > 5 || pixel[3] < 250)
        goto done;
    ok = 1;
done:
    if (current) e->MakeCurrent(d, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT);
    if (ctx != EGL_NO_CONTEXT) e->DestroyContext(d, ctx);
    if (s != EGL_NO_SURFACE) e->DestroySurface(d, s);
    printf("CASE %s: %s\n", t->label, ok ? "PASS" : "NOT PASSED");
    return ok;
}

int main(int argc, char **argv) {
    setvbuf(stdout, NULL, _IONBF, 0);
    setvbuf(stderr, NULL, _IONBF, 0);
    if (argc != 3 || (strcmp(argv[1], "native") && strcmp(argv[1], "virpipe") && strcmp(argv[1], "virpipe-android"))) {
        fprintf(stderr, "usage: %s native|virpipe|virpipe-android EGL_LIBRARY\n", argv[0]); return 2;
    }
    int android_window = !strcmp(argv[1], "virpipe-android");
    int guest = !strcmp(argv[1], "virpipe") || android_window;
    printf("MODE=%s EGL_LIBRARY=%s\n", argv[1], argv[2]);
    void *lib = dlopen(argv[2], RTLD_NOW | RTLD_LOCAL);
    if (!lib) { printf("dlopen failed: %s\n", dlerror()); return 2; }
    struct egl_api e;
    EGL_LOAD(GetDisplay, PFNEGLGETDISPLAYPROC);
    EGL_LOAD(Initialize, PFNEGLINITIALIZEPROC);
    EGL_LOAD(GetError, PFNEGLGETERRORPROC);
    EGL_LOAD(QueryString, PFNEGLQUERYSTRINGPROC);
    EGL_LOAD(GetConfigs, PFNEGLGETCONFIGSPROC);
    EGL_LOAD(GetConfigAttrib, PFNEGLGETCONFIGATTRIBPROC);
    EGL_LOAD(BindAPI, PFNEGLBINDAPIPROC);
    EGL_LOAD(ChooseConfig, PFNEGLCHOOSECONFIGPROC);
    EGL_LOAD(CreatePbufferSurface, PFNEGLCREATEPBUFFERSURFACEPROC);
    EGL_LOAD(CreateContext, PFNEGLCREATECONTEXTPROC);
    EGL_LOAD(MakeCurrent, PFNEGLMAKECURRENTPROC);
    EGL_LOAD(GetProcAddress, PFNEGLGETPROCADDRESSPROC);
    EGL_LOAD(DestroyContext, PFNEGLDESTROYCONTEXTPROC);
    EGL_LOAD(DestroySurface, PFNEGLDESTROYSURFACEPROC);
    EGL_LOAD(Terminate, PFNEGLTERMINATEPROC);
    EGLDisplay d = EGL_NO_DISPLAY;
    if (guest && !android_window) {
        PFNEGLGETPLATFORMDISPLAYEXTPROC p =
            (PFNEGLGETPLATFORMDISPLAYEXTPROC)e.GetProcAddress("eglGetPlatformDisplayEXT");
        if (p) {
            d = p(EGL_PLATFORM_SURFACELESS_MESA, EGL_DEFAULT_DISPLAY, NULL);
            if (d == EGL_NO_DISPLAY) printf("Surfaceless platform failed: 0x%04x\n", e.GetError());
        }
    }
    if (d == EGL_NO_DISPLAY) d = e.GetDisplay(EGL_DEFAULT_DISPLAY);
    EGLint major = 0, minor = 0, total = 0;
    if (d == EGL_NO_DISPLAY || !e.Initialize(d, &major, &minor)) {
        printf("eglInitialize failed: 0x%04x\n", e.GetError());
        dlclose(lib); return 2;
    }
    const char *ext = e.QueryString(d, EGL_EXTENSIONS);
    e.GetConfigs(d, NULL, 0, &total);
    printf("EGL %d.%d\nEGL_VENDOR=%s\nEGL_CLIENT_APIS=%s\nEGL_CONFIG_COUNT=%d\nEGL_EXTENSIONS=%s\n",
        major, minor, safe(e.QueryString(d, EGL_VENDOR)),
        safe(e.QueryString(d, EGL_CLIENT_APIS)), total, safe(ext));
    int modern = major > 1 || (major == 1 && minor >= 5) || extension(ext, "EGL_KHR_create_context");
    int passed = 0, attempted = 0, target = 0;
    for (size_t i = 0; i < sizeof(cases)/sizeof(cases[0]); ++i) {
        if (!guest && !cases[i].es) continue;
        int ok = run_case(&e, lib, d, ext, modern, guest, android_window, &cases[i]);
        ++attempted;
        passed += ok;
        if (cases[i].target) target = ok;
    }
    printf("MATRIX: %d/%d cases passed\n", passed, attempted);
    e.Terminate(d);
    dlclose(lib);
    if (guest) {
        if (android_window && target) puts("PASS: Android EGL window-capable config (pbuffer tested; no actual window swap)");
        puts(target ? "PASS: Virpipe desktop GL 3.3 core + instancing + render/readback"
                    : "TARGET: Virpipe desktop GL 3.3 core not passed");
        return target ? 0 : 1;
    }
    return passed ? 0 : 1;
}
