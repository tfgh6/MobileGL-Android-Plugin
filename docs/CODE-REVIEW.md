# Code review / cleanup notes

## Current shape

- `PluginApp.kt` (~757 lines) owns theme, navigation, home tab, info tab and shared UI.
- `ConfigScreen.kt` now renders the option schema from `ConfigOptions.kt`.
- `SettingsTab.kt` (~190 lines) duplicates row/toggle patterns.
- `build.gradle` embeds the complete RendererPlugin-v2 JSON builder.
- `ExternalLibraryRepository` validates, hashes and scans imported `.so` files with bounded
  streaming buffers.
- The unfinished driver-pack UI/repository has been removed; Settings exposes only external
  libraries while driver self-test remains available from the Info page.
- Driver POST runs in a short-lived `:selftest` process so the selected external library is
  the first MobileGL loaded by that process.

## Recommended next refactors (priority order)

1. Split `PluginApp.kt` into `AppNavigation.kt`, `HomeTab.kt`, `InfoTab.kt`,
   `Theme.kt` and `UiComponents.kt`. Navigation and page bodies should not share a file.
2. Make the settings tab use the same option schema as `ConfigScreen.kt`.
3. Move the v2 renderer JSON to a dedicated Gradle file/template so
   `app/build.gradle` only wires prebuilt libs, signing and flavors.
4. Move UI strings to `strings.xml`; keep only technical logs in code.
5. Expand instrumentation coverage to config editing and library import.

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
- App/navigation bar heights are measured at runtime; page content no longer depends on
  hard-coded 64dp/80dp values.
- Driver POST runs in a disposable `:selftest` process, avoiding stale JNI/So symbol
  resolution after switching external MobileGL builds.
- Raw runtime.conf edits are merged back into `PluginConfig` before JSON persistence, so a
  later Settings save cannot overwrite them with stale in-memory values.
- Runtime files use temporary-file replacement, and private fallback writes are explicitly
  reported as backup-only because the launcher process cannot read app-private storage.
- The top app bar now exposes a real back control, and unused legacy driver/ICD fields were
  removed from the persisted config.
- Added Compose instrumentation tests for the config page and external-library round trip.
- Added [CONFIGURATION-AUDIT.md](CONFIGURATION-AUDIT.md), which maps each UI key to the
  exact MobileGL/SimpleFPEWrapper read site and classifies its performance cost.
- Page switches now cross-fade without translating the page or changing its measured
  position, eliminating the bottom-page jump before a return transition.
- Driver POST results now backfill external-library version/commit metadata, including
  already-active imports with legacy metadata.
- Bundled native payloads were refreshed to official MobileGL `c2b6105` and SimpleFPEWrapper
  `e78ea33`; the MobileGL server companion is packaged as well.
