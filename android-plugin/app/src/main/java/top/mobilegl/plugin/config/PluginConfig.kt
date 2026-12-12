// SPDX-License-Identifier: LGPL-3.0-only
package top.mobilegl.plugin.config

import org.json.JSONObject

/**
 * User-visible configuration of the MobileGL renderer plugin.
 *
 * The renderer itself consumes MOBILEGL_* and LIBGL_* variables. We persist the UI state as
 * JSON (filesDir/plugin/config.json) and also emit a key=value runtime file that the native
 * ConfigLoader can read from shared storage (see RuntimeConfigWriter).
 */
data class PluginConfig(
    val backend: String = generatedConfigDefaults.getValue(generatedConfigBackendKey),
    val sfpewEnabled: Boolean = false,
    val selfTestLibraryPath: String? = null,
    val activeRendererLibPath: String? = null,
    val activeRendererVersion: String? = null,
    val activeRendererCommit: String? = null,
    val activeRendererSha256: String? = null,
    val env: Map<String, String> = defaultEnv(backend),
) {
    fun toJson(): JSONObject {
        val root = JSONObject()
        root.put("schemaVersion", SCHEMA_VERSION)
        root.put("backend", backend)
        root.put("sfpewEnabled", sfpewEnabled)
        root.put("selfTestLibraryPath", selfTestLibraryPath ?: JSONObject.NULL)
        root.put("activeRendererLibPath", activeRendererLibPath ?: JSONObject.NULL)
        root.put("activeRendererVersion", activeRendererVersion ?: JSONObject.NULL)
        root.put("activeRendererCommit", activeRendererCommit ?: JSONObject.NULL)
        root.put("activeRendererSha256", activeRendererSha256 ?: JSONObject.NULL)
        val envJson = JSONObject()
        env.forEach { (key, value) -> envJson.put(key, value) }
        root.put("env", envJson)
        return root
    }

    companion object {
        const val SCHEMA_VERSION = 1

        fun defaultEnv(backend: String): Map<String, String> = linkedMapOf<String, String>().apply {
            // Materialize the official MobileGL / SimpleFPEWrapper defaults instead of
            // relying on their absence from runtime.conf. This keeps the UI, persisted
            // config and the environment seen by the native loader on the same values.
            putAll(generatedConfigDefaults)
            putAll(generatedLauncherNormalEnv)
            put(generatedConfigBackendKey, backend)
        }

        fun fromJson(
            root: JSONObject,
            defaultBackend: String = generatedConfigDefaults.getValue(generatedConfigBackendKey),
        ): PluginConfig {
            val backend = root.optString("backend", defaultBackend).ifBlank { defaultBackend }
            val envJson = root.optJSONObject("env")
            val env = LinkedHashMap<String, String>()
            if (envJson != null) {
                val keys = envJson.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val value = envJson.optString(key, "")
                    if (key.isNotBlank()) {
                        env[key] = value
                    }
                }
            }
            return PluginConfig(
                backend = backend,
                sfpewEnabled = root.optBoolean("sfpewEnabled", false),
                selfTestLibraryPath = if (root.isNull("selfTestLibraryPath")) null else root.optString("selfTestLibraryPath").ifEmpty { null },
                activeRendererLibPath = if (root.isNull("activeRendererLibPath")) null else root.optString("activeRendererLibPath").ifEmpty { null },
                activeRendererVersion = if (root.isNull("activeRendererVersion")) null else root.optString("activeRendererVersion").ifEmpty { null },
                activeRendererCommit = if (root.isNull("activeRendererCommit")) null else root.optString("activeRendererCommit").ifEmpty { null },
                activeRendererSha256 = if (root.isNull("activeRendererSha256")) null else root.optString("activeRendererSha256").ifEmpty { null },
                env = env.ifEmpty { defaultEnv(backend) },
            )
        }
    }
}
