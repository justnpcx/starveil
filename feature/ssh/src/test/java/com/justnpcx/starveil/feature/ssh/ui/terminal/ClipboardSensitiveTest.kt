package com.justnpcx.starveil.feature.ssh.ui.terminal

import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.ui.util.readClipboardRawText
import com.justnpcx.starveil.core.ui.util.writeClipboard
import com.justnpcx.starveil.core.ui.util.writeSensitiveClipboard
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = android.app.Application::class)
class ClipboardSensitiveTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val manager: ClipboardManager get() = context.getSystemService(ClipboardManager::class.java)

    @Test
    fun `sensitive clipboard sets marker and clears after 60 seconds`() {
        writeSensitiveClipboard(context, "secret output", "Starveil terminal")
        val clip = manager.primaryClip
        assertNotNull(clip)
        assertTrue(
            clip!!.description.extras?.getBoolean(ClipDescription.EXTRA_IS_SENSITIVE) == true,
        )
        assertEquals("secret output", readClipboardRawText(context))
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(59))
        assertNotNull(manager.primaryClip)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        assertNull(manager.primaryClip)
    }

    @Test
    fun `auto clear does not wipe different clipboard content`() {
        writeSensitiveClipboard(context, "first", "Starveil terminal")
        writeClipboard(context, "second", "other")
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(61))
        assertEquals("second", readClipboardRawText(context))
        val clip = manager.primaryClip!!
        assertFalse(clip.description.extras?.getBoolean(ClipDescription.EXTRA_IS_SENSITIVE) == true)
    }

    @Test
    fun `raw clipboard read preserves whitespace and newlines`() {
        writeClipboard(context, "  line1\nline2\n", "test")
        assertEquals("  line1\nline2\n", readClipboardRawText(context))
    }
}
