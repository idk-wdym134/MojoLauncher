#include <jni.h>
#include <EGL/egl.h>
#include <android/log.h>
#include <dlfcn.h>
#include <stdbool.h>
#include <string.h>

#define TAG "KryptonBridge"
#define EXPORT __attribute__((visibility("default")))

typedef __eglMustCastToProperFunctionPointerType Proc;
typedef Proc (EGLAPIENTRY *EglGetProc)(const char *);
typedef EGLContext (EGLAPIENTRY *EglCreate)(EGLDisplay, EGLConfig, EGLContext, const EGLint *);
typedef EGLBoolean (EGLAPIENTRY *EglDestroy)(EGLDisplay, EGLContext);
typedef EGLBoolean (EGLAPIENTRY *EglCurrent)(EGLDisplay, EGLSurface, EGLSurface, EGLContext);

static void *egl_handle;
static void *gles_handle;
static void *wrapper_handle;
static EglGetProc real_get_proc;
static EglCreate real_create;
static EglDestroy real_destroy;
static EglCurrent real_current;
static bool ready;

static void *system_gles_proc(const char *name) {
    if (!name) return NULL;
    void *proc = gles_handle ? dlsym(gles_handle, name) : NULL;
    if (!proc && real_get_proc) proc = (void *) real_get_proc(name);
    return proc;
}

static Proc wrapper_proc(const char *name) {
    if (!ready || !name) return NULL;
    // Do not let desktop GL requests accidentally resolve to the system GLES driver.
    return (Proc) dlsym(wrapper_handle, name);
}

EXPORT Proc EGLAPIENTRY eglGetProcAddress(const char *name) {
    if (!ready || !name) return NULL;
    if (strcmp(name, "eglGetProcAddress") == 0) return (Proc) eglGetProcAddress;
    if (strncmp(name, "egl", 3) == 0) {
        Proc proc = (Proc) dlsym(egl_handle, name);
        return proc ? proc : real_get_proc(name);
    }
    return wrapper_proc(name);
}

EXPORT EGLContext EGLAPIENTRY eglCreateContext(EGLDisplay display, EGLConfig config,
                                                EGLContext share, const EGLint *attrs) {
    return ready ? real_create(display, config, share, attrs) : EGL_NO_CONTEXT;
}

EXPORT EGLBoolean EGLAPIENTRY eglDestroyContext(EGLDisplay display, EGLContext context) {
    return ready ? real_destroy(display, context) : EGL_FALSE;
}

EXPORT EGLBoolean EGLAPIENTRY eglMakeCurrent(EGLDisplay display, EGLSurface draw,
                                             EGLSurface read, EGLContext context) {
    return ready ? real_current(display, draw, read, context) : EGL_FALSE;
}

EXPORT Proc glXGetProcAddress(const unsigned char *name) {
    return wrapper_proc((const char *) name);
}

EXPORT Proc glXGetProcAddressARB(const unsigned char *name) {
    return wrapper_proc((const char *) name);
}

JNIEXPORT jboolean JNICALL
Java_git_artdeell_mojo_game_renderer_impl_KryptonRenderSpec_nativePrepare(
        JNIEnv *env, jclass clazz, jstring path) {
    (void) clazz;
    if (ready) return JNI_TRUE;
    if (!path || wrapper_handle) return JNI_FALSE;

    egl_handle = dlopen("libEGL.so", RTLD_NOW | RTLD_LOCAL);
    gles_handle = dlopen("libGLESv3.so", RTLD_NOW | RTLD_LOCAL);
    if (!egl_handle || !gles_handle) {
        __android_log_print(ANDROID_LOG_ERROR, TAG, "Cannot load system EGL/GLES3");
        return JNI_FALSE;
    }
    real_get_proc = (EglGetProc) dlsym(egl_handle, "eglGetProcAddress");
    real_create = (EglCreate) dlsym(egl_handle, "eglCreateContext");
    real_destroy = (EglDestroy) dlsym(egl_handle, "eglDestroyContext");
    real_current = (EglCurrent) dlsym(egl_handle, "eglMakeCurrent");
    if (!real_get_proc || !real_create || !real_destroy || !real_current) {
        __android_log_print(ANDROID_LOG_ERROR, TAG, "Required system EGL symbols missing");
        return JNI_FALSE;
    }

    const char *wrapper_path = (*env)->GetStringUTFChars(env, path, NULL);
    if (!wrapper_path) return JNI_FALSE;
    wrapper_handle = dlopen(wrapper_path, RTLD_NOW | RTLD_LOCAL);
    (*env)->ReleaseStringUTFChars(env, path, wrapper_path);
    if (!wrapper_handle) {
        const char *error = dlerror();
        __android_log_print(ANDROID_LOG_ERROR, TAG, "Krypton dlopen failed: %s", error ? error : "unknown");
        return JNI_FALSE;
    }

    if (!dlsym(wrapper_handle, "glGetString") || !dlsym(wrapper_handle, "glGetIntegerv")
            || !dlsym(wrapper_handle, "glGetError")) {
        __android_log_print(ANDROID_LOG_ERROR, TAG, "Required Krypton GL exports missing");
        return JNI_FALSE;
    }

    typedef void (*SetGetProc)(void *(*)(const char *));
    SetGetProc set_getproc = (SetGetProc) dlsym(wrapper_handle, "set_getprocaddress");
    if (set_getproc) set_getproc(system_gles_proc);
    ready = true;
    __android_log_print(ANDROID_LOG_INFO, TAG, "Krypton GL and system EGL bridge ready");
    return JNI_TRUE;
}
