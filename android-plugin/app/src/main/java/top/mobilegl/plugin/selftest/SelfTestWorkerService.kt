// SPDX-License-Identifier: LGPL-3.0-only
package top.mobilegl.plugin.selftest

import android.app.Service
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Process
import android.os.ResultReceiver
import androidx.core.os.BundleCompat
import org.json.JSONObject
import top.mobilegl.plugin.NativeEnv
import top.mobilegl.plugin.PostActivity
import top.mobilegl.plugin.config.PluginConfig
import java.io.File

/**
 * Runs Driver POST in a short-lived worker process.
 *
 * The process is killed after replying so the next request starts with an empty native linker
 * state. This is required when the selected external libMobileGL.so changes between runs.
 */
class SelfTestWorkerService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val receiver = intent?.extras?.let {
            BundleCompat.getParcelable(it, EXTRA_RESULT_RECEIVER, ResultReceiver::class.java)
        }
        val configJson = intent?.getStringExtra(EXTRA_CONFIG_JSON)
        val libraryPath = intent?.getStringExtra(EXTRA_LIBRARY_PATH)
        if (receiver == null || configJson.isNullOrBlank()) {
            receiver?.send(
                RESULT_ERROR,
                Bundle().apply { putString(EXTRA_ERROR, "self-test request is incomplete") },
            )
            finishWorker(startId)
            return START_NOT_STICKY
        }

        Thread({
            val data = Bundle()
            var exitCode = RESULT_ERROR
            try {
                NativeEnv.apply(PluginConfig.fromJson(JSONObject(configJson)))
                val raw = if (libraryPath.isNullOrBlank()) {
                    PostActivity.runDriverPostJson()
                } else {
                    PostActivity.runDriverPostJsonFrom(libraryPath)
                }
                if (raw.isNullOrBlank()) error("Driver POST returned an empty report")
                val dir = File(filesDir, "plugin/selftest").apply { mkdirs() }
                val result = File.createTempFile("worker-", ".json", dir)
                result.writeText(raw)
                data.putString(EXTRA_RESULT_PATH, result.absolutePath)
                exitCode = RESULT_OK
            } catch (failure: Throwable) {
                data.putString(EXTRA_ERROR, failure.message ?: failure.toString())
            }
            receiver.send(exitCode, data)
            finishWorker(startId)
        }, "MobileGLSelfTestWorker").start()
        return START_NOT_STICKY
    }

    private fun finishWorker(startId: Int) {
        stopSelf(startId)
        Handler(Looper.getMainLooper()).postDelayed({
            Process.killProcess(Process.myPid())
        }, PROCESS_EXIT_DELAY_MS)
    }

    companion object {
        const val EXTRA_CONFIG_JSON = "config_json"
        const val EXTRA_LIBRARY_PATH = "library_path"
        const val EXTRA_RESULT_RECEIVER = "result_receiver"
        const val EXTRA_RESULT_PATH = "result_path"
        const val EXTRA_ERROR = "error"
        const val RESULT_OK = 1
        const val RESULT_ERROR = 2
        private const val PROCESS_EXIT_DELAY_MS = 2_000L
    }
}
