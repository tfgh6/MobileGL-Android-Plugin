# Code review / cleanup notes

## Current shape

- `PluginApp.kt` owns app-level state and navigation; page bodies live in dedicated files.
- `ConfigScreen.kt` now renders the option schema from `ConfigOptions.kt`.
- `SettingsTab.kt` still duplicates a small subset of the full option schema.
- `build.gradle` embeds the complete RendererPlugin-v2 JSON builder.
- `ExternalLibraryRepository` validates, hashes and scans imported `.so` files with bounded
  streaming buffers.
- The unfinished driver-pack UI/repository has been removed; Settings exposes only external
  libraries while driver self-test remains available from the Info page.
- Driver POST runs in a short-lived `:selftest` process so the selected external library is
  the first MobileGL loaded by that process.

## Recommended next refactors (priority order)

1. Make the settings tab use the same option schema as `ConfigScreen.kt`.
2. Move the v2 renderer JSON to a dedicated Gradle file/template so
   `app/build.gradle` only wires prebuilt libs, signing and flavors.
3. Move UI strings to `strings.xml`; keep only technical logs in code.
4. Expand instrumentation coverage to config editing and launcher-readable library import.
## Done in this cleanup

- Runtime config no longer writes duplicate `MOBILEGL_BACKEND_TYPE` lines.
- Removed the diagnostic `mobilegl.rendererLib` build switch and temporary APK.
- Proxy clamps a zero `GL_MAX_TEXTURE_SIZE` probe to 16384.
- Version scanner now pairs `MobileGL <version>` with the nearest `GIT@<commit>`.
- Config rows are data-driven and rendered once per option type.
- Imported `.so` validation and version scanning stream the file instead of using `readBytes()`.
- Added JVM tests for JSON round-trip, runtime.conf parsing, option uniqueness and the
  streaming version/signature scanner.
- External libraries can be selected in batches, receive unique storage names and retain
  validation/import metadata across app restarts.
- Navigation keeps the MobileGlues 2.0 hierarchy transition (page slide, top-bar and
  bottom-bar vertical motion) while per-page saveable state preserves the previous scroll
  position. Scaffold owns the safe-area padding; overlay app/navigation bars opt out of
  their default window insets so they cannot resize or cover the page content.
- Overlay navigation still reserves fixed top/bottom spacing; replacing those constants with
  measured app-bar heights remains pending.
- Driver POST runs in a disposable `:selftest` process, avoiding stale JNI/So symbol
  resolution after switching external MobileGL builds.
- Raw runtime.conf edits are merged back into `PluginConfig` before JSON persistence, so a
  later Settings save cannot overwrite them with stale in-memory values.
- Runtime files use temporary-file replacement, and private fallback writes are explicitly
  reported as backup-only because the launcher process cannot read app-private storage.
- Prebuilt paths are normalized against the project root and validated per ABI before
  packaging; CI verifies the generated APK contains every required native library.
- External renderers are copied to shared storage and SHA-256 checked again immediately
  before activation. A private-only library can no longer be marked as active.
- Configuration persistence is serialized, and asynchronous self-test enrichment applies
  only to the currently active library instead of restoring an old configuration snapshot.
- Startup external-library scanning, runtime config writes, cached report loading and the
  editable config read now run off the main thread.
- Manual self-test results feed back into the app-level report state.
- Driver POST requests are serialized, and coroutine timeout/cancellation tears down the
  dedicated worker process so a retry cannot overlap a stale native test.
- `libRendererProxy.so` is compiled from the checked-in C/assembly sources during the APK
  build; the prebuilt renderer payload is filtered so no stale proxy binary is packaged.
- Runtime key/value emission rejects multiline, NUL-containing and malformed entries, and
  numeric preference fields accept non-negative integers only.
- UI options, default values, runtime.conf templates and launcher JSON now derive from
  `android-plugin/config/config-schema.json`; the checked-in proxy binary was removed.
- Home and device-details graphics versions now come exclusively from Driver POST. The
  separate system EGL probe was removed, and only numeric GLES/Vulkan versions are shown.
- The top app bar now exposes a real back control, and unused legacy driver/ICD fields were
  removed from the persisted config.
- Added Compose instrumentation tests for the config page and external-library round trip.
- Added [CONFIGURATION-AUDIT.md](CONFIGURATION-AUDIT.md), which maps each UI key to the
  exact MobileGL/SimpleFPEWrapper read site and classifies its performance cost.
- Page switches now cross-fade without translating the page or changing its measured
  position, eliminating the bottom-page jump before a return transition.
- Driver POST results now backfill external-library version/commit metadata, including
  already-active imports with legacy metadata.
- Bundled native payloads were rebuilt from MobileGL `7a04609` and SimpleFPEWrapper `566fb5f`
  with 16 KB ELF alignment; the MobileGL server companion is packaged as well.
- Android 8-10 now use the legacy runtime storage permission flow; Android 11+ keeps the
  all-files access flow.
- Driver POST cache files now carry a library SHA-256, path and configuration fingerprint.
  Changing the renderer or its configuration invalidates the displayed result.
- Configuration changes now enqueue a cancellable Driver POST request after a 600 ms
  debounce; the repository mutex keeps first-launch, configuration and external-library
  self-tests serialized.
- External renderers are mapped through a validated, size-bounded memfd in both direct and
  SFPEW modes, avoiding the Android shared-storage `dlopen` restriction.
- The renderer proxy links with 16 KB ELF alignment, and its generated pointer table is
  explicitly 8-byte aligned.
- Build-marker scanning keeps a bounded number of candidates and no longer performs an
  unbounded version/commit Cartesian product.
- Renderer initialization now writes `renderer-status.json`, the Home tab displays the real
  game-process result, and external-library failures are fail-closed unless fallback is
  explicitly enabled.
- The proxy trampoline generator is checked in and CI verifies both arm64 and x86_64 output
  against the generated sources.
- Release packaging requires a production signing key unless the migration-only compatibility
  switch is explicitly passed.
- The plugin now targets Android 17 / API 37 and uses AGP 9.5 with Gradle 9.6.
- APK file naming now uses the AGP `androidComponents` Variant API, removing the
  deprecated `applicationVariants` compatibility switch. Debug and Release share the
  `top.mobilegl.plugin.ui` application ID and produce `MobileGL_UI_Debug.apk` and
  `MobileGL_UI.apk` respectively.
