/* Device-side, standalone Virpipe EGL smoke test. No system GL symbols linked. */
#include <EGL/egl.h>
#include <EGL/eglext.h>
#include <GLES3/gl3.h>
#include <dlfcn.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <strings.h>

#define EGL_LOAD(T, N) T N = (T)dlsym(lib, #N); if (!(N)) { fprintf(stderr, "Missing EGL symbol %s\n", #N); return 1; }
#define GL_LOAD(T, N) T N = (T)eglGetProcAddress(#N); if (!(N)) { fprintf(stderr, "Missing GL symbol %s\n", #N); goto cleanup; }

int main(int argc, char **argv) {
    if (argc != 2) {
        fprintf(stderr, "usage: %s /absolute/path/libEGL_mesa.so\n", argv[0]);
        return 2;
    }
    void *lib = dlopen(argv[1], RTLD_NOW | RTLD_LOCAL);
    if (!lib) {
        fprintf(stderr, "Mesa dlopen: %s\n", dlerror());
        return 1;
    }
    EGL_LOAD(PFNEGLGETDISPLAYPROC, eglGetDisplay)
    EGL_LOAD(PFNEGLINITIALIZEPROC, eglInitialize)
    EGL_LOAD(PFNEGLGETERRORPROC, eglGetError)
    EGL_LOAD(PFNEGLBINDAPIPROC, eglBindAPI)
    EGL_LOAD(PFNEGLCHOOSECONFIGPROC, eglChooseConfig)
    EGL_LOAD(PFNEGLCREATEPBUFFERSURFACEPROC, eglCreatePbufferSurface)
    EGL_LOAD(PFNEGLCREATECONTEXTPROC, eglCreateContext)
    EGL_LOAD(PFNEGLMAKECURRENTPROC, eglMakeCurrent)
    EGL_LOAD(PFNEGLGETPROCADDRESSPROC, eglGetProcAddress)
    EGL_LOAD(PFNEGLDESTROYCONTEXTPROC, eglDestroyContext)
    EGL_LOAD(PFNEGLDESTROYSURFACEPROC, eglDestroySurface)
    EGL_LOAD(PFNEGLTERMINATEPROC, eglTerminate)
    EGLDisplay d = EGL_NO_DISPLAY;
    EGLSurface s = EGL_NO_SURFACE;
    EGLContext ctx = EGL_NO_CONTEXT;
    int result = 1;
    EGLint major, minor, count;
    EGLConfig config;
    const EGLint cfg[] = { EGL_SURFACE_TYPE, EGL_PBUFFER_BIT, EGL_RENDERABLE_TYPE,
        EGL_OPENGL_BIT, EGL_RED_SIZE, 8, EGL_GREEN_SIZE, 8, EGL_BLUE_SIZE, 8,
        EGL_ALPHA_SIZE, 8, EGL_NONE };
    const EGLint pb[] = { EGL_WIDTH, 32, EGL_HEIGHT, 32, EGL_NONE };
    const EGLint ca[] = { EGL_CONTEXT_MAJOR_VERSION_KHR, 3,
        EGL_CONTEXT_MINOR_VERSION_KHR, 3, EGL_CONTEXT_OPENGL_PROFILE_MASK_KHR,
        EGL_CONTEXT_OPENGL_CORE_PROFILE_BIT_KHR, EGL_NONE };
    PFNEGLGETPLATFORMDISPLAYEXTPROC platform =
        (PFNEGLGETPLATFORMDISPLAYEXTPROC)eglGetProcAddress("eglGetPlatformDisplayEXT");
    d = platform ? platform(EGL_PLATFORM_SURFACELESS_MESA, EGL_DEFAULT_DISPLAY, NULL)
                 : eglGetDisplay(EGL_DEFAULT_DISPLAY);
    if (d == EGL_NO_DISPLAY || !eglInitialize(d, &major, &minor)) {
        fprintf(stderr, "eglInitialize failed: 0x%x\n", eglGetError());
        goto cleanup;
    }
    printf("EGL %d.%d\n", major, minor);
    if (!eglBindAPI(EGL_OPENGL_API) || !eglChooseConfig(d, cfg, &config, 1, &count) || !count) {
        fprintf(stderr, "Desktop OpenGL EGL config unavailable: 0x%x\n", eglGetError());
        goto cleanup;
    }
    s = eglCreatePbufferSurface(d, config, pb);
    ctx = eglCreateContext(d, config, EGL_NO_CONTEXT, ca);
    if (s == EGL_NO_SURFACE || ctx == EGL_NO_CONTEXT ||
        !eglMakeCurrent(d, s, s, ctx)) {
        fprintf(stderr, "OpenGL 3.3 core context failed: 0x%x\n", eglGetError());
        goto cleanup;
    }
    GL_LOAD(PFNGLGETSTRINGPROC, glGetString)
    GL_LOAD(PFNGLGETERRORPROC, glGetError)
    GL_LOAD(PFNGLCLEARCOLORPROC, glClearColor)
    GL_LOAD(PFNGLCLEARPROC, glClear)
    GL_LOAD(PFNGLREADPIXELSPROC, glReadPixels)
    GL_LOAD(PFNGLGENVERTEXARRAYSPROC, glGenVertexArrays)
    GL_LOAD(PFNGLBINDVERTEXARRAYPROC, glBindVertexArray)
    GL_LOAD(PFNGLDELETEVERTEXARRAYSPROC, glDeleteVertexArrays)
    GL_LOAD(PFNGLVERTEXATTRIBDIVISORPROC, glVertexAttribDivisor)
    const char *vendor = (const char *)glGetString(GL_VENDOR);
    const char *renderer = (const char *)glGetString(GL_RENDERER);
    const char *version = (const char *)glGetString(GL_VERSION);
    printf("GL_VENDOR=%s\nGL_RENDERER=%s\nGL_VERSION=%s\n",
           vendor ? vendor : "NULL", renderer ? renderer : "NULL", version ? version : "NULL");
    if (!renderer || (!strcasestr(renderer, "virgl") && !strcasestr(renderer, "virpipe"))) {
        fprintf(stderr, "Unexpected renderer; no software fallback accepted\n");
        goto cleanup;
    }
    GLuint vao = 0;
    glGenVertexArrays(1, &vao);
    glBindVertexArray(vao);
    glVertexAttribDivisor(0, 1);
    GLenum err = glGetError();
    glDeleteVertexArrays(1, &vao);
    if (err != GL_NO_ERROR) {
        fprintf(stderr, "Instancing probe failed: 0x%x\n", err);
        goto cleanup;
    }
    unsigned char pixel[4] = {0,0,0,0};
    glClearColor(1.0f, 0.0f, 0.0f, 1.0f);
    glClear(GL_COLOR_BUFFER_BIT);
    glReadPixels(16, 16, 1, 1, GL_RGBA, GL_UNSIGNED_BYTE, pixel);
    err = glGetError();
    printf("Readback RGBA=%u,%u,%u,%u; error=0x%x\n", pixel[0],pixel[1],pixel[2],pixel[3],err);
    if (err != GL_NO_ERROR || pixel[0] < 250 || pixel[1] > 5 || pixel[2] > 5 || pixel[3] < 250) {
        fprintf(stderr, "VTest render/readback mismatch\n");
        goto cleanup;
    }
    puts("PASS: Virpipe desktop GL 3.3 + instancing + render/readback");
    result = 0;
cleanup:
    if (d != EGL_NO_DISPLAY) {
        eglMakeCurrent(d, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT);
        if (ctx != EGL_NO_CONTEXT) eglDestroyContext(d, ctx);
        if (s != EGL_NO_SURFACE) eglDestroySurface(d, s);
        eglTerminate(d);
    }
    dlclose(lib);
    return result;
}
