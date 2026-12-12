// SPDX-License-Identifier: LGPL-3.0-only
package top.mobilegl.plugin.renderer

import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.os.Process
import android.system.Os
import java.io.File

class ProxyIntegrationService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val configPath = intent?.getStringExtra(EXTRA_CONFIG_PATH)
        val statusPath = intent?.getStringExtra(EXTRA_STATUS_PATH)
        val donePath = statusPath?.let { "$it.done" }
        if (donePath == null || configPath.isNullOrBlank() || statusPath.isNullOrBlank()) {
            stopSelf(startId)
            return START_NOT_STICKY
        }

        Thread({
            var error: String? = null
            try {
                File(statusPath).delete()
                File(donePath).delete()
                Os.setenv("MOBILEGL_CONFIG_FILE", configPath, true)
                Os.setenv("MOBILEGL_RENDERER_STATUS_FILE", statusPath, true)
                System.loadLibrary("RendererProxy")
                if (!File(statusPath).isFile) error = "renderer proxy did not write status"
            } catch (failure: Throwable) {
                error = failure.message ?: failure.toString()
            }
            File(donePath).writeText(error ?: "")
            Thread.sleep(500)
            stopSelf(startId)
        }, "MobileGLProxyIntegration").start()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        Process.killProcess(Process.myPid())
    }

    companion object {
        const val EXTRA_CONFIG_PATH = "config_path"
        const val EXTRA_STATUS_PATH = "status_path"
    }
}
