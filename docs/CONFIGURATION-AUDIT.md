# Configuration audit

Audited against the bundled MobileGL core
`7a04609972a2886a55eab98e358f738dc37706ef` (`26.12-dev`) and the bundled
SimpleFPEWrapper `566fb5f1eafea84af5ede4938de87b886862b076` on 2026-12-12.

## Verification method

- Each MobileGL key was searched for a `QueryEnv*` or `getenv()` read in the exact core
  commit, not merely for an accepted `MOBILEGL_` prefix.
- SFPEW keys were checked against both the bundled native library strings and the upstream
  SimpleFPEWrapper read sites.
- `RENDERER_MODE` and `RENDERER_SO` are consumed by this project's `libRendererProxy.so`.
- UI controls now distinguish booleans, tri-state `Auto|ForceOn|ForceOff` settings and
  bounded integer values.

## Performance scale

The ratings describe code-path cost, not a guaranteed FPS change. Actual impact depends on
GPU, driver and scene. A normal game frame should keep diagnostic options off.

| Key | Default | Effect | Performance impact |
| --- | --- | --- | --- |
| `MOBILEGL_DISABLE_TIMERQUERY` | `0` | Disables GPU timer queries | Neutral to small gain; profiling is lost |
| `MOBILEGL_SUBGROUP_EMULATION` | `Auto` | Native subgroup or 32-lane emulation | `ForceOn` adds shader/workgroup cost; `Auto` is best |
| `MOBILEGL_COHERENT_AS_FLUSH` | `0` | Compatibility for apps that skip explicit flush | May avoid flush overhead, but can reorder visibility |
| `MOBILEGL_RELAXED_SEMANTICS` | `0` | Relaxes strict core-profile checks | Usually neutral |
| `MOBILEGL_DISABLE_LARGE_BUFFER_ADOPTION` | `0` | Disables persistent-map adoption for >=16 MiB arenas | Can increase RAM use and copies; leave off |
| `MOBILEGL_ASYNC_SHADER_COMPILE` | `Auto` (on) | Background shader compilation | Reduces shader-compile stalls; costs worker CPU |
| `MOBILEGL_ASYNC_SHADER_COMPILE_THREADS` | `0` (auto) | Compile worker count | Too many workers compete with the game |
| `MOBILEGL_FRAMES_IN_FLIGHT` | `3` | CPU/GPU frame queuing | Higher values reduce stalls but add latency and memory |
| `MOBILEGL_GPU_HANG_BUDGET_MS` | `2000` | Hang watchdog threshold | Normally neutral; `0` disables detection |
| `MOBILEGL_SHADER_CACHE` | `Auto` (on) | Reuses GLSL/SPIR-V translations | Improves reload and first-use cost; consumes memory |
| `MOBILEGL_ENABLE_SPIRV_VALIDATION` | `0` | Validates generated SPIR-V | Significant shader-compilation cost; diagnostics only |
| `MOBILEGL_PIPE_STATS` | `0` | Pipeline counters and periodic summaries | Runtime instrumentation overhead; diagnostics only |
| `MOBILEGL_FPS_LOG` | `0` | Logs frame rate every ~2 seconds | Negligible when on, off by default |
| `MOBILEGL_PIPE_STATS_PERIOD` | `120` | Stats summary cadence | Only matters while stats are enabled |
| `MOBILEGL_BACKEND_TYPE` | Flavor default | Selects DirectGLES or DirectVulkan | Scene/device dependent |
| `MOBILEGL_MAGMA_R11G11B10F_FALLBACK` | `0` | R11G11B10F compatibility format | Can add conversion cost when enabled |
| `MOBILEGL_MAGMA_EXTRA_SWAPCHAIN_IMAGES` | `0` | Extra swapchain buffers | Smoother presentation, more color/depth memory |
| `MOBILEGL_MAGMA_SPLIT_SLICE_COPIES` | `Auto` | Per-slice copy workaround | `ForceOn` adds copy calls; `Auto` probes |
| `MOBILEGL_MAGMA_PASS_CACHE` | `Auto` (on) | Cross-frame pass cache | Keep on for performance |
| `MOBILEGL_MAGMA_REEMIT_STATE_AFTER_DISCARD` | `Auto` | Restores state after discard draws | Forced on adds state commands; `Auto` is best |
| `MOBILEGL_MAGMA_DISABLE_BLENDED_DEPTH_WRITE` | `Auto` | Driver quirk override | Compatibility-oriented; performance impact is secondary |
| `MOBILEGL_MAGMA_E5_RAW_READS` | `Auto` | Raw E5 transfer-read probe/route | Forced-on shader route can be slower |
| `MOBILEGL_ESPRYT_ENABLE_TEXTURE_VIEW` | `0` | Advertises texture view support | Feature toggle; no expected direct gain |
| `MOBILEGL_ESPRYT_USE_ANGLE` | `0` | Uses ANGLE as GLES implementation | Usually extra translation overhead; compatibility dependent |
| `MOBILEGL_ESPRYT_DISABLE_UPLOAD_RING` | `0` | Immediate uploads instead of ring | Can cause CPU stalls, especially on Mali |
| `MOBILEGL_ESPRYT_AVOID_SAMPLER_MIPMAP_MIN_FILTER` | `0` | Mip-filter/driver workaround | Correctness-oriented; filtering behavior changes |
| `MOBILEGL_ESPRYT_VAO_SHADOW` | `Auto` (on) | Avoids repeated VAO state emission | Keep on for CPU performance |
| `MOBILEGL_ESPRYT_DEFER_GEOMETRY_EMITS` | `Auto` | Geometry-write ordering workaround | Small shader transform cost only when needed |
| `MOBILEGL_PIPE_INDEX_MIRROR_MB` | `64` | Server-side index mirror budget | Higher avoids staging but uses RAM |
| `SFPEW_ENABLED` | `0` | Proxy selects SFPEW or direct MobileGL | SFPEW adds wrapper cost; needed for old Minecraft |
| `SFPEW_EGL` | `libMobileGL.so` | SFPEW backend library | Backend choice, not direct overhead |
| `SFPEW_RELAXED_CONTEXT` | `0` | Trusts one context per thread | Can remove context-query overhead; unsafe if violated |
| `SFPEW_NO_MULTIDRAWARRAYS` | `0` | Avoids the array multi-draw path | May disable batching; compatibility workaround |
| `SFPEW_MANUAL_MIPGEN` | `1` | Repairs stale mip chains with blits | Adds mip-generation work; fixes stale high levels |
| `RENDERER_MODE` | `direct` | Proxy selects direct or SFPEW path | Direct avoids wrapper overhead |
| `RENDERER_SO` | unset | Proxy-selected external renderer | Depends on selected library |

## Findings and corrections

- Removed `MOBILEGL_DISABLE_SUBGROUP`; it has no read site. Replaced with supported
  `MOBILEGL_SUBGROUP_EMULATION`.
- Corrected `MOBILEGL_VULKAN_R11G11B10F_FALLBACK` to
  `MOBILEGL_MAGMA_R11G11B10F_FALLBACK`.
- Removed deprecated duplicate `MOBILEGL_MAGMA_FRAMESINFLIGHT`; use
  `MOBILEGL_FRAMES_IN_FLIGHT`.
- Removed `SFPEW_NO_LIST_BATCH`; the bundled wrapper has no read site.
- Removed the presence-only diagnostic `MOBILEGL_DISABLE_TEXTURE_VIEW` from the normal UI;
  setting it to `0` still disabled the extension because the loader checks only presence.
- Changed Auto-enabled core features to tri-state selectors so the UI no longer writes `0`
  and silently disables them.
- Changed the extra swapchain image count from a boolean switch to a bounded integer field.
- Display the actual core defaults for integer fields instead of showing blank values.

No universal FPS claim is made. The safe default profile keeps diagnostics off and leaves
Auto-enabled caches/emulation in `Auto`.
