/* Optional Basalt loader path. Compiled into MojoExec to cover its existing
 * Vulkan consumers; the unmodified upstream route remains the default. */
#define VK_NO_PROTOTYPES
#include <vulkan/vulkan.h>
#include <jni.h>
#include <android/log.h>
#include <dlfcn.h>
#include <pthread.h>
#include <stdbool.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

struct android_namespace_t;
extern struct android_namespace_t *linker_ns_load(const char *, const char *);
extern void *linker_ns_dlopen(struct android_namespace_t *, const char *, int);
extern void *mojoexec_acq_vulkan_handle_standard(void);

static pthread_mutex_t basalt_lock = PTHREAD_MUTEX_INITIALIZER;
static bool requested = false;
static bool ready = false;
static bool acquisition_logged = false;
static struct android_namespace_t *basalt_ns;
static char *basalt_path;
static void *pinned_shim;

static void report(const char *message) {
    __android_log_print(ANDROID_LOG_INFO, "BasaltVulkan", "%s", message);
    fprintf(stderr, "[Basalt] %s\n", message);
    fflush(stderr);
}

static void report_dl_error(const char *prefix) {
    const char *error = dlerror();
    __android_log_print(ANDROID_LOG_ERROR, "BasaltVulkan", "%s: %s", prefix, error ? error : "unknown");
    fprintf(stderr, "[Basalt] %s: %s\n", prefix, error ? error : "unknown");
    fflush(stderr);
}

static bool check_shim(void *handle) {
    PFN_vkGetInstanceProcAddr gipa = (PFN_vkGetInstanceProcAddr)dlsym(handle, "vkGetInstanceProcAddr");
    if (!gipa || !dlsym(handle, "vkGetDeviceProcAddr")) {
        report("Missing Vulkan loader entry points.");
        return false;
    }
    if (!gipa(VK_NULL_HANDLE, "vkCreateInstance")) {
        report("Shim could not resolve vkCreateInstance from ICD.");
        return false;
    }
    PFN_vkEnumerateInstanceExtensionProperties enumerate =
        (PFN_vkEnumerateInstanceExtensionProperties)gipa(VK_NULL_HANDLE, "vkEnumerateInstanceExtensionProperties");
    if (!enumerate) {
        report("ICD instance extension enumeration unavailable.");
        return false;
    }
    uint32_t count = 0;
    VkResult result = enumerate(NULL, &count, NULL);
    if (result != VK_SUCCESS || count == 0 || count > 4096) {
        report("ICD instance extension count invalid.");
        return false;
    }
    VkExtensionProperties *extensions = calloc(count, sizeof(*extensions));
    if (!extensions) return false;
    result = enumerate(NULL, &count, extensions);
    bool surface = false, android_surface = false;
    if (result == VK_SUCCESS) {
        for (uint32_t i = 0; i < count; i++) {
            if (!strcmp(extensions[i].extensionName, "VK_KHR_surface")) surface = true;
            if (!strcmp(extensions[i].extensionName, "VK_KHR_android_surface")) android_surface = true;
        }
    }
    free(extensions);
    if (!surface || !android_surface) {
        report("Shim does not advertise required surface extensions.");
        return false;
    }
    PFN_vkEnumerateInstanceVersion version =
        (PFN_vkEnumerateInstanceVersion)gipa(VK_NULL_HANDLE, "vkEnumerateInstanceVersion");
    uint32_t api = VK_API_VERSION_1_0;
    if (version && version(&api) == VK_SUCCESS) {
        char message[100];
        snprintf(message, sizeof(message), "Loader advertises Vulkan %u.%u.%u (not GPU capability).",
                VK_VERSION_MAJOR(api), VK_VERSION_MINOR(api), VK_VERSION_PATCH(api));
        report(message);
    }
    report("Shim and instance extension enumeration passed; no Vulkan instance/device created.");
    return true;
}

JNIEXPORT jboolean JNICALL
Java_git_artdeell_mojo_vulkan_BasaltDriver_nativePrepare(JNIEnv *env, jclass cls,
        jstring directory, jstring shim, jstring icd) {
    (void)cls;
    pthread_mutex_lock(&basalt_lock);
    if (requested) {
        jboolean result = ready ? JNI_TRUE : JNI_FALSE;
        pthread_mutex_unlock(&basalt_lock);
        return result;
    }
    requested = true;
    const char *dir = (*env)->GetStringUTFChars(env, directory, NULL);
    const char *shim_path = (*env)->GetStringUTFChars(env, shim, NULL);
    const char *icd_path = (*env)->GetStringUTFChars(env, icd, NULL);
    if (!dir || !shim_path || !icd_path) goto done;
    if (setenv("PANVK_ICD_PATH", icd_path, 1) != 0) {
        report("Cannot set verified PanVK ICD path.");
        goto done;
    }
    /* Disable optional per-call profiling overhead; keep errors visible. */
    setenv("PANVK_SHIM_PROF", "0", 1);
    unsetenv("PANVK_SHIM_QUIET");
    basalt_path = strdup(shim_path);
    if (!basalt_path) goto done;
    basalt_ns = linker_ns_load(dir, "mojoexec-basalt");
    if (!basalt_ns) {
        report("Unable to create Basalt namespace.");
        goto done;
    }
    pinned_shim = linker_ns_dlopen(basalt_ns, basalt_path, RTLD_LOCAL | RTLD_NOW);
    if (!pinned_shim) {
        report_dl_error("Cannot load Basalt shim");
        goto done;
    }
    if (!check_shim(pinned_shim)) goto done;
    ready = true;
done:
    if (icd_path) (*env)->ReleaseStringUTFChars(env, icd, icd_path);
    if (shim_path) (*env)->ReleaseStringUTFChars(env, shim, shim_path);
    if (dir) (*env)->ReleaseStringUTFChars(env, directory, dir);
    pthread_mutex_unlock(&basalt_lock);
    return ready ? JNI_TRUE : JNI_FALSE;
}

void *mojoexec_acq_vulkan_handle(void) {
    pthread_mutex_lock(&basalt_lock);
    if (!requested) {
        pthread_mutex_unlock(&basalt_lock);
        return mojoexec_acq_vulkan_handle_standard();
    }
    if (!ready) {
        pthread_mutex_unlock(&basalt_lock);
        report("Basalt requested but unavailable; refusing system-driver fallback.");
        return NULL;
    }
    /* Retain the preflight handle for process lifetime. Each existing consumer
     * receives a fresh dlopen reference and may close its own reference. */
    void *handle = linker_ns_dlopen(basalt_ns, basalt_path, RTLD_LOCAL | RTLD_NOW);
    if (!handle) report_dl_error("Basalt consumer acquisition failed (no fallback)");
    else if (!acquisition_logged) {
        acquisition_logged = true;
        report("MojoExec Vulkan consumer acquired the Basalt shim.");
    }
    pthread_mutex_unlock(&basalt_lock);
    return handle;
}
