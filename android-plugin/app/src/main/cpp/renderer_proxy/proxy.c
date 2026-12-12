// SPDX-License-Identifier: LGPL-3.0-only
// Runtime renderer dispatcher: reads /sdcard/MobileGL/runtime.conf and forwards
// every EGL/GL entry point either to SimpleFPEWrapper (and its MobileGL backend)
// or directly to a user-selected libMobileGL.so. Imported libraries are mapped
// through memfd so they do not need to live in the APK's nativeLibraryDir.
#define _GNU_SOURCE
#include <android/log.h>
#include <android/dlext.h>
#include <dlfcn.h>
#include <errno.h>
#include <fcntl.h>
#include <limits.h>
#include <stdint.h>
#include <stdarg.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <strings.h>
#include <sys/stat.h>
#include <sys/syscall.h>
#include <time.h>
#include <unistd.h>

#include "proxy_symbols.h"
#include "sha256.h"

#define TAG "RendererProxy"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, TAG, __VA_ARGS__)
#define MAX_RENDERER_BYTES (128L * 1024L * 1024L)
#define DEFAULT_STATUS_PATH "/sdcard/MobileGL/renderer-status.json"

// Never abort the whole game for one unwrapped extension: return 0 instead.
// EGL init paths are always resolved; this only guards optional Desktop-GL
// entry points that the backend may not implement.
static uintptr_t proxy_missing(void) {
    return 0;
}

static char g_lib_dir[PATH_MAX];
static int g_sfpew_backend_fd = -1;
static char g_status_path[PATH_MAX];
static char g_status_error[512];

// Some applications probe GL_MAX_TEXTURE_SIZE before the backend has filled
// in its dynamic limits. MobileGL then returns 0 and the caller falls back to
// 16384; keep the probe useful by clamping only the zero case.
static void (*g_real_glGetIntegerv)(uint32_t pname, int32_t *data);
static void proxy_glGetIntegerv(uint32_t pname, int32_t *data) {
    if (g_real_glGetIntegerv) g_real_glGetIntegerv(pname, data);
    if (data && pname == 0x0D33 /* GL_MAX_TEXTURE_SIZE */ && *data <= 0) {
        *data = 16384;
        LOGE("GL_MAX_TEXTURE_SIZE probe returned 0; clamped to 16384");
    }
}


static const char *sibling_path(const char *name, char *out, size_t out_len) {
    if (g_lib_dir[0] && name[0] != '/') {
        snprintf(out, out_len, "%s/%s", g_lib_dir, name);
        return out;
    }
    snprintf(out, out_len, "%s", name);
    return out;
}

static void *dlopen_sibling(const char *name) {
    void *handle = dlopen(name, RTLD_NOW | RTLD_LOCAL);
    if (handle) return handle;
    if (g_lib_dir[0] && name[0] != '/') {
        char path[PATH_MAX];
        snprintf(path, sizeof(path), "%s/%s", g_lib_dir, name);
        handle = dlopen(path, RTLD_NOW | RTLD_LOCAL);
        if (handle) return handle;
    }
    return NULL;
}

static int essential_proxy_symbol(const char *name) {
    static const char *const essential[] = {
        "eglGetDisplay",
        "eglInitialize",
        "eglChooseConfig",
        "eglCreateContext",
        "eglCreateWindowSurface",
        "eglMakeCurrent",
        "eglGetProcAddress",
        "glGetString",
    };
    for (unsigned i = 0; i < sizeof(essential) / sizeof(essential[0]); ++i) {
        if (strcmp(name, essential[i]) == 0) return 1;
    }
    return 0;
}

static void trim(char *s) {
    if (!s) return;
    size_t n = strlen(s);
    while (n > 0 && (s[n - 1] == '\n' || s[n - 1] == '\r' || s[n - 1] == ' ' || s[n - 1] == '\t')) s[--n] = 0;
    char *p = s;
    while (*p == ' ' || *p == '\t') p++;
    if (p != s) memmove(s, p, strlen(p) + 1);
}

static int truthy(const char *value) {
    if (!value || !value[0]) return 0;
    return strcmp(value, "0") != 0 && strcasecmp(value, "false") != 0;
}

static int renderer_env_key(const char *key) {
    return strncmp(key, "MOBILEGL_", 9) == 0 ||
           strncmp(key, "SFPEW_", 6) == 0 ||
           strcmp(key, "LIBGL_ES") == 0 ||
           strcmp(key, "POJAV_RENDERER") == 0;
}

static void record_status_error(const char *format, ...) {
    if (g_status_error[0]) return;
    va_list args;
    va_start(args, format);
    vsnprintf(g_status_error, sizeof(g_status_error), format, args);
    va_end(args);
    LOGE("%s", g_status_error);
}

static void write_json_string(FILE *file, const char *value) {
    fputc('"', file);
    if (value) {
        for (const unsigned char *cursor = (const unsigned char *)value; *cursor; ++cursor) {
            switch (*cursor) {
                case '"': fputs("\\\"", file); break;
                case '\\': fputs("\\\\", file); break;
                case '\b': fputs("\\b", file); break;
                case '\f': fputs("\\f", file); break;
                case '\n': fputs("\\n", file); break;
                case '\r': fputs("\\r", file); break;
                case '\t': fputs("\\t", file); break;
                default:
                    if (*cursor < 0x20) {
                        fprintf(file, "\\u%04x", *cursor);
                    } else {
                        fputc(*cursor, file);
                    }
            }
        }
    }
    fputc('"', file);
}

static void write_renderer_status(
        const char *mode,
        const char *requested_library,
        const char *expected_sha256,
        const char *resolved_kind,
        const char *resolved_library,
        int external_selected,
        int external_loaded,
        int fallback_used,
        int loaded,
        unsigned missing_symbols
) {
    const char *path = g_status_path[0] ? g_status_path : DEFAULT_STATUS_PATH;
    char temporary[PATH_MAX + 64];
    snprintf(
        temporary,
        sizeof(temporary),
        "%s.%d.tmp",
        path,
        (int)getpid()
    );
    FILE *file = fopen(temporary, "w");
    if (!file) {
        LOGE("cannot write renderer status %s: %s", temporary, strerror(errno));
        return;
    }
    fputs("{\n  \"schemaVersion\": 1,\n", file);
    fprintf(file, "  \"writtenAt\": %lld,\n", (long long)time(NULL));
    fprintf(file, "  \"processId\": %d,\n", (int)getpid());
    fputs("  \"requestedMode\": ", file);
    write_json_string(file, mode);
    fputs(",\n  \"requestedLibrary\": ", file);
    write_json_string(file, requested_library[0] ? requested_library : NULL);
    fputs(",\n  \"expectedSha256\": ", file);
    write_json_string(file, expected_sha256[0] ? expected_sha256 : NULL);
    fputs(",\n  \"resolvedLibraryKind\": ", file);
    write_json_string(file, resolved_kind);
    fputs(",\n  \"resolvedLibrary\": ", file);
    write_json_string(file, resolved_library);
    fprintf(file, ",\n  \"externalSelected\": %s", external_selected ? "true" : "false");
    fprintf(file, ",\n  \"externalLoaded\": %s", external_loaded ? "true" : "false");
    fprintf(file, ",\n  \"fallbackUsed\": %s", fallback_used ? "true" : "false");
    fprintf(file, ",\n  \"loaded\": %s", loaded ? "true" : "false");
    fprintf(file, ",\n  \"missingSymbols\": %u", missing_symbols);
    fputs(",\n  \"error\": ", file);
    write_json_string(file, g_status_error[0] ? g_status_error : NULL);
    fputs("\n}\n", file);
    fclose(file);
    if (rename(temporary, path) != 0) {
        file = fopen(path, "w");
        if (file) {
            FILE *source = fopen(temporary, "r");
            if (source) {
                char buffer[4096];
                size_t read;
                while ((read = fread(buffer, 1, sizeof(buffer), source)) > 0) {
                    fwrite(buffer, 1, read, file);
                }
                fclose(source);
            }
            fclose(file);
        }
        unlink(temporary);
    }
}

static int read_config(
        char *mode,
        size_t mode_len,
        char *so,
        size_t so_len,
        char *sha256,
        size_t sha256_len,
        char *allow_fallback,
        size_t allow_fallback_len
) {
    mode[0] = 0;
    so[0] = 0;
    sha256[0] = 0;
    allow_fallback[0] = 0;
    // Environment is the fallback used when the plugin-managed file is not
    // readable from the game process (launcher without storage permission).
    const char *env_mode = getenv("RENDERER_MODE");
    if (env_mode && env_mode[0]) snprintf(mode, mode_len, "%s", env_mode);
    const char *env_enabled = getenv("SFPEW_ENABLED");
    if (env_enabled && env_enabled[0]) snprintf(mode, mode_len, "%s", truthy(env_enabled) ? "sfpew" : "direct");
    const char *env_so = getenv("RENDERER_SO");
    if (env_so && env_so[0]) snprintf(so, so_len, "%s", env_so);
    const char *env_sha256 = getenv("RENDERER_SHA256");
    if (env_sha256 && env_sha256[0]) snprintf(sha256, sha256_len, "%s", env_sha256);
    const char *env_allow_fallback = getenv("RENDERER_ALLOW_FALLBACK");
    if (env_allow_fallback && env_allow_fallback[0]) {
        snprintf(allow_fallback, allow_fallback_len, "%s", env_allow_fallback);
    }
    const char *env = getenv("MOBILEGL_CONFIG_FILE");
    const char *path = (env && env[0]) ? env : "/sdcard/MobileGL/runtime.conf";
    FILE *file = fopen(path, "r");
    if (!file) {
        LOGE("cannot read %s, using env/defaults", path);
        if (!mode[0]) snprintf(mode, mode_len, "direct");
        return 0;
    }
    char line[1024];
    while (fgets(line, sizeof(line), file)) {
        trim(line);
        if (!line[0] || line[0] == '#') continue;
        char *eq = strchr(line, '=');
        if (!eq) continue;
        *eq = 0;
        trim(line);
        char *value = eq + 1;
        trim(value);
        if (strcmp(line, "RENDERER_MODE") == 0) {
            snprintf(mode, mode_len, "%s", value);
        } else if (strcmp(line, "RENDERER_SO") == 0) {
            snprintf(so, so_len, "%s", value);
        } else if (strcmp(line, "RENDERER_SHA256") == 0) {
            snprintf(sha256, sha256_len, "%s", value);
        } else if (strcmp(line, "RENDERER_ALLOW_FALLBACK") == 0) {
            snprintf(allow_fallback, allow_fallback_len, "%s", value);
        } else if (strcmp(line, "SFPEW_ENABLED") == 0) {
            snprintf(mode, mode_len, "%s", truthy(value) ? "sfpew" : "direct");
        } else if (strncmp(line, "RENDERER_", 9) != 0 && renderer_env_key(line)) {
            // Propagate the plugin-managed file into the process env so both
            // SFPEW and MobileGL read the exact same configuration.
            setenv(line, value, 1);
        }
    }
    fclose(file);
    // A present config file must opt in explicitly. A missing file keeps the
    // historical default (load SFPEW), which is what shipped builds relied on.
    if (!mode[0]) snprintf(mode, mode_len, "direct");
    LOGI(
        "config %s: RENDERER_MODE=%s RENDERER_SO=%s sha256=%s fallback=%s",
        path,
        mode,
        so[0] ? so : "(bundled)",
        sha256[0] ? sha256 : "(unchecked)",
        truthy(allow_fallback) ? "allowed" : "fail-closed"
    );
    return 1;
}

static int valid_aarch64_shared_object(const unsigned char *header, size_t length) {
    if (length < 64) return 0;
    if (header[0] != 0x7f || header[1] != 'E' || header[2] != 'L' || header[3] != 'F') return 0;
    if (header[4] != 2 /* ELFCLASS64 */ || header[5] != 1 /* little endian */) return 0;
    unsigned type = header[16] | (header[17] << 8);
    unsigned machine = header[18] | (header[19] << 8);
#if defined(__aarch64__)
    const unsigned expected_machine = 0xb7; /* EM_AARCH64 */
#elif defined(__x86_64__)
    const unsigned expected_machine = 0x3e; /* EM_X86_64 */
#else
#error "RendererProxy supports only arm64-v8a and x86_64"
#endif
    return type == 3 /* ET_DYN */ && machine == expected_machine;
}

// Copy a renderer into an anonymous file. Shared storage is commonly mounted noexec, so
// both direct and lazy SFPEW backends must be mapped from a validated memfd instead.
static int memfd_copy_renderer(const char *path, const char *expected_sha256) {
    int in = open(path, O_RDONLY | O_CLOEXEC);
    if (in < 0) {
        LOGE("cannot open renderer %s: %s", path, strerror(errno));
        return -1;
    }
    struct stat st;
    if (fstat(in, &st) != 0 || !S_ISREG(st.st_mode) || st.st_size <= 64 ||
        st.st_size > MAX_RENDERER_BYTES) {
        LOGE("renderer is not a bounded regular file: %s", path);
        close(in);
        return -1;
    }
    int fd = (int)syscall(__NR_memfd_create, "renderer", 0x0001 /* MFD_CLOEXEC */);
    if (fd < 0) {
        LOGE("memfd_create failed for %s: %s", path, strerror(errno));
        close(in);
        return -1;
    }
    unsigned char elf_header[64];
    size_t elf_header_size = 0;
    long total = 0;
    mgl_sha256_ctx sha;
    uint8_t digest[32];
    char actual_sha256[65];
    mgl_sha256_init(&sha);
    char buffer[64 * 1024];
    ssize_t n;
    while (1) {
        n = read(in, buffer, sizeof(buffer));
        if (n == 0) break;
        if (n < 0) {
            if (errno == EINTR) continue;
            LOGE("cannot read renderer %s: %s", path, strerror(errno));
            close(in);
            close(fd);
            return -1;
        }
        total += n;
        mgl_sha256_update(&sha, (const uint8_t *)buffer, (size_t)n);
        if (total > MAX_RENDERER_BYTES) {
            LOGE("renderer exceeds %ld MiB: %s", MAX_RENDERER_BYTES / 1024 / 1024, path);
            close(in);
            close(fd);
            return -1;
        }
        if (elf_header_size < sizeof(elf_header)) {
            size_t copy = (size_t)n;
            if (copy > sizeof(elf_header) - elf_header_size) {
                copy = sizeof(elf_header) - elf_header_size;
            }
            memcpy(elf_header + elf_header_size, buffer, copy);
            elf_header_size += copy;
        }
        ssize_t off = 0;
        while (off < n) {
            ssize_t written = write(fd, buffer + off, (size_t)(n - off));
            if (written < 0 && errno == EINTR) continue;
            if (written <= 0) {
                LOGE("cannot write renderer memfd for %s: %s", path, strerror(errno));
                close(in);
                close(fd);
                return -1;
            }
            off += written;
        }
    }
    close(in);
    mgl_sha256_final(&sha, digest);
    mgl_sha256_hex(digest, actual_sha256);
    if (!valid_aarch64_shared_object(elf_header, elf_header_size)) {
        LOGE("renderer is not an AArch64 ELF shared object: %s", path);
        close(fd);
        return -1;
    }
    if (expected_sha256[0] && strcasecmp(actual_sha256, expected_sha256) != 0) {
        LOGE(
            "renderer SHA-256 mismatch for %s: expected %s, got %s",
            path,
            expected_sha256,
            actual_sha256
        );
        close(fd);
        return -1;
    }
    return fd;
}

static void *memfd_load(const char *path, const char *expected_sha256) {
    int fd = memfd_copy_renderer(path, expected_sha256);
    if (fd < 0) return NULL;
    android_dlextinfo info = {
        .flags = ANDROID_DLEXT_USE_LIBRARY_FD,
        .library_fd = fd,
    };
    void *handle = android_dlopen_ext(
        "libMobileGL.so",
        RTLD_NOW | RTLD_LOCAL,
        &info
    );
    if (!handle) {
        const char *reason = dlerror();
        LOGE("memfd android_dlopen_ext failed for %s: %s", path, reason ? reason : "unknown error");
    }
    // The mapped library keeps its own reference; closing the fd is fine.
    close(fd);
    return handle;
}

__attribute__((constructor)) static void init_renderer_proxy(void) {
    const char *configured_status = getenv("MOBILEGL_RENDERER_STATUS_FILE");
    snprintf(
        g_status_path,
        sizeof(g_status_path),
        "%s",
        configured_status && configured_status[0] ? configured_status : DEFAULT_STATUS_PATH
    );
    Dl_info self_info;
    if (dladdr((void *)&init_renderer_proxy, &self_info) && self_info.dli_fname) {
        snprintf(g_lib_dir, sizeof(g_lib_dir), "%s", self_info.dli_fname);
        char *slash = strrchr(g_lib_dir, '/');
        if (slash) *slash = 0;
    }
    if (!g_lib_dir[0]) snprintf(g_lib_dir, sizeof(g_lib_dir), "/data/app");
    LOGI("proxy library dir: %s", g_lib_dir);
    char mode[16];
    char so[512];
    char sha256[65];
    char allow_fallback[8];
    int file_ok = read_config(
        mode,
        sizeof(mode),
        so,
        sizeof(so),
        sha256,
        sizeof(sha256),
        allow_fallback,
        sizeof(allow_fallback)
    );

    void *target = NULL;
    void *direct = NULL;
    int external_selected = so[0] != 0;
    int external_loaded = 0;
    int fallback_used = 0;
    int fallback_allowed = truthy(allow_fallback);
    char resolved_kind[32] = "none";
    char resolved_path[PATH_MAX] = "";
    // New MobileGL builds read KEY=value files natively through this variable.
    if (!getenv("MOBILEGL_CONFIG_FILE")) setenv("MOBILEGL_CONFIG_FILE", "/sdcard/MobileGL/runtime.conf", 0);
    if (strcmp(mode, "sfpew") == 0) {
        // SFPEW branch: load the wrapper by an absolute sibling path. The game
        // process does not put the plugin APK's lib dir on the default linker
        // search path, so dlopen("libSfpew_real.so") alone fails there.
        char sfpew_path[PATH_MAX];
        sibling_path("libSfpew_real.so", sfpew_path, sizeof(sfpew_path));
        target = dlopen(sfpew_path, RTLD_NOW | RTLD_LOCAL);
        if (!target) {
            target = dlopen("libSfpew_real.so", RTLD_NOW | RTLD_LOCAL);
        }
        if (!target) {
            const char *reason = dlerror();
            record_status_error(
                "SFPEW wrapper could not be loaded: %s",
                reason ? reason : "unknown error"
            );
        }
        char backend_path[PATH_MAX];
        int backend_ready = 1;
        if (so[0] && strchr(so, '/')) {
            g_sfpew_backend_fd = memfd_copy_renderer(so, sha256);
            if (g_sfpew_backend_fd >= 0) {
                snprintf(
                    backend_path,
                    sizeof(backend_path),
                    "/proc/self/fd/%d",
                    g_sfpew_backend_fd
                );
                external_loaded = 1;
            } else {
                record_status_error("Selected SFPEW backend failed validation or loading");
                backend_ready = 0;
            }
        } else if (so[0]) {
            sibling_path(so, backend_path, sizeof(backend_path));
            external_loaded = 1;
        } else {
            sibling_path("libMobileGL.so", backend_path, sizeof(backend_path));
        }

        if (target && backend_ready) {
            setenv("SFPEW_EGL", backend_path, 1);
            LOGI("SFPEW enabled: %s loaded, backend=%s", sfpew_path, backend_path);
            snprintf(resolved_kind, sizeof(resolved_kind), "%s",
                     external_loaded ? "external" : "bundled");
            snprintf(resolved_path, sizeof(resolved_path), "%s", backend_path);
            direct = dlopen_sibling("libMobileGL.so");
            if (!direct) {
                const char *reason = dlerror();
                LOGI("bundled symbol fallback unavailable: %s", reason ? reason : "unknown error");
            }
        } else {
            if (target) {
                dlclose(target);
                target = NULL;
            }
            if (g_sfpew_backend_fd >= 0) {
                close(g_sfpew_backend_fd);
                g_sfpew_backend_fd = -1;
            }
            if (fallback_allowed) {
                record_status_error("SFPEW setup failed; explicit fallback to bundled MobileGL");
                target = dlopen_sibling("libMobileGL.so");
                direct = target;
                fallback_used = 1;
                if (target) {
                    snprintf(resolved_kind, sizeof(resolved_kind), "bundled");
                    sibling_path("libMobileGL.so", resolved_path, sizeof(resolved_path));
                }
            }
        }
    } else {
        // Direct branch: do not touch libSfpew_real.so at all.
        LOGI("SFPEW disabled (config=%s): loading MobileGL directly", file_ok ? "file" : "default");
        if (so[0]) {
            char direct_path[PATH_MAX];
            sibling_path(so, direct_path, sizeof(direct_path));
            target = strchr(so, '/') ? memfd_load(so, sha256) : dlopen_sibling(so);
            if (target) {
                external_loaded = 1;
                snprintf(resolved_kind, sizeof(resolved_kind), "external");
                snprintf(resolved_path, sizeof(resolved_path), "%s", direct_path);
                LOGI("direct renderer loaded: %s", direct_path);
            } else {
                record_status_error("Selected external renderer could not be loaded");
            }
        }
        if (!target && external_selected && !fallback_allowed) {
            // Keep the proxy fail-closed. The game must not silently run a different
            // renderer than the one selected in the plugin UI.
            direct = NULL;
        } else if (!target) {
            if (external_selected && fallback_allowed) {
                record_status_error("External renderer failed; explicit fallback to bundled MobileGL");
                fallback_used = 1;
            }
            target = dlopen_sibling("libMobileGL.so");
            if (target) {
                snprintf(resolved_kind, sizeof(resolved_kind), "bundled");
                sibling_path("libMobileGL.so", resolved_path, sizeof(resolved_path));
                LOGI("direct renderer loaded: bundled libMobileGL.so");
            } else {
                const char *reason = dlerror();
                record_status_error(
                    "Bundled MobileGL could not be loaded: %s",
                    reason ? reason : "unknown error"
                );
            }
            direct = target;
        } else {
            direct = target;
        }
    }

    unsigned missing = 0;
    unsigned essential_missing = 0;
    for (unsigned i = 0; i < g_proxy_symbol_count; ++i) {
        void *fn = target ? dlsym(target, g_proxy_symbols[i].name) : NULL;
        if (!fn && direct && direct != target) fn = dlsym(direct, g_proxy_symbols[i].name);
        if (!fn) {
            if (missing < 8) LOGE("symbol not found in backend: %s", g_proxy_symbols[i].name);
            ++missing;
            if (essential_proxy_symbol(g_proxy_symbols[i].name)) {
                ++essential_missing;
                record_status_error(
                    "essential renderer symbol missing: %s",
                    g_proxy_symbols[i].name
                );
            }
            *g_proxy_symbols[i].slot = (void *)proxy_missing;
        } else if (strcmp(g_proxy_symbols[i].name, "glGetIntegerv") == 0) {
            g_real_glGetIntegerv = (void (*)(uint32_t, int32_t *))fn;
            *g_proxy_symbols[i].slot = (void *)proxy_glGetIntegerv;
        } else {
            *g_proxy_symbols[i].slot = fn;
        }
    }
    write_renderer_status(
        mode,
        so,
        sha256,
        resolved_kind,
        resolved_path,
        external_selected,
        external_loaded,
        fallback_used,
        target != NULL && essential_missing == 0,
        missing
    );
    LOGI("renderer proxy ready: mode=%s target=%p missing=%u/%u", mode, target, missing, g_proxy_symbol_count);
}
