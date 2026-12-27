package com.justnpcx.starveil.feature.ssh.ui.terminal

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = android.app.Application::class)
class TerminalGuideStoreTest {

    @Test
    fun `guide starts visible and dismissal sticks`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = TerminalGuideStore(context)
        assertFalse(store.dismissed())
        store.dismiss()
        assertTrue(store.dismissed())
        assertTrue(TerminalGuideStore(context).dismissed())
    }
}
