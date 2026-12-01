// SPDX-License-Identifier: LGPL-3.0-only
package top.mobilegl.plugin.ui

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import top.mobilegl.plugin.selftest.SelfTestResult

@RunWith(AndroidJUnit4::class)
class SelfTestReportSharerTest {
    @Test
    fun reportUriIsReadableJsonFile() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val json = """{"ok":true,"backend":"DirectGLES"}"""
        val uri = createSelfTestReportUri(
            context,
            SelfTestResult(
                ok = true,
                error = null,
                backends = emptyList(),
                rawJson = json,
                finishedAt = System.currentTimeMillis(),
            ),
        )

        assertEquals("application/json", context.contentResolver.getType(uri))
        val sharedText = context.contentResolver.openInputStream(uri)
            ?.bufferedReader()
            ?.use { it.readText() }
        assertEquals(json, sharedText)
    }
}
